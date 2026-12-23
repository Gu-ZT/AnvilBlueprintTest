package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.blueprint.BlueprintPlacement;
import dev.anvilcraft.blueprint.BlueprintPlan;
import dev.anvilcraft.blueprint.BlueprintUndo;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.util.HashSet;
import java.util.UUID;

/// 每位玩家只持有一个待确认计划和一份撤销凭据，不写入玩家存档。
final class BlueprintSession {
    private @Nullable PendingPlacement pending;
    private @Nullable BlueprintUndo undo;
    private int revision;
    private int nextScan;

    static boolean authorized(ServerPlayer player) {
        if (player.isAlive() && player.canUseGameMasterBlocks()) {
            return true;
        }
        BlueprintFeedback.send(player, "permission", 0, 0, true);
        return false;
    }

    boolean beginScan(ServerPlayer player) {
        int tick = player.level().getServer().getTickCount();
        if (tick < this.nextScan) {
            return false;
        }
        this.nextScan = tick + 5;
        return true;
    }

    void cancel() {
        this.pending = null;
    }

    void preview(ServerPlayer player, BlockPos anchor) {
        try {
            UUID disk = StructureDiskItem.id(player.getOffhandItem());
            var current = this.pending;
            if (current != null && current.matches(player)) {
                var transform = current.plan().placement();
                var moved = new BlueprintPlacement(anchor, transform.rotation(), transform.mirror());
                this.publish(player, disk, new BlueprintPlan(current.plan().blueprint(), moved));
            } else {
                var blueprint = StructureDiskItem.read(player, disk);
                var placement = new BlueprintPlacement(anchor, Rotation.NONE, Mirror.NONE);
                this.publish(player, disk, new BlueprintPlan(blueprint, placement));
            }
        } catch (IOException | IllegalArgumentException exception) {
            this.cancel();
            BlueprintFeedback.send(player, "cancelled", 0, 0, true);
            BlueprintFeedback.error(player, exception);
        }
    }

    private static void checkAccess(ServerPlayer player, BlueprintPlan plan) {
        if (!player.position().closerThan(Vec3.atCenterOf(plan.placement().anchor()), 32)) {
            throw new IllegalArgumentException("距离蓝图锚点太远");
        }
        plan.bounds().forAllCorners(pos -> {
            if (!player.level().mayInteract(player, pos)) {
                throw new IllegalArgumentException("无法操作该区域");
            }
        });
    }

    private void publish(ServerPlayer player, UUID disk, BlueprintPlan plan) {
        checkAccess(player, plan);
        var level = player.level();
        var blocked = new HashSet<>(plan.obstructions(level));
        var cells = plan.projection(level).entrySet().stream()
            .map(entry -> new PreviewCell(entry.getKey(), entry.getValue(), blocked.contains(entry.getKey()))).toList();
        var entities = plan.blueprint().entities().stream().map(entity -> plan.placement().world(entity.pos())).toList();
        this.revision++;
        var dimension = level.dimension().identifier();
        this.pending = new PendingPlacement(dimension, disk, this.revision, plan);
        var preview = new PreviewPacket(dimension, disk, this.revision, plan.placement().anchor(), cells, entities);
        PacketDistributor.sendToPlayer(player, preview);
        if (blocked.isEmpty()) {
            BlueprintFeedback.send(player, "preview", cells.size(), entities.size(), false);
        } else {
            BlueprintFeedback.send(player, "blocked", blocked.size(), 0, false);
        }
    }

    void act(ServerPlayer player, RodActionPacket packet) {
        try {
            if (packet.action() == RodAction.UNDO) {
                boolean restored = this.undo != null && this.undo.undo(player.level());
                if (restored) {
                    this.undo = null;
                    this.cancel();
                }
                BlueprintFeedback.send(player, restored ? "undo" : "conflict", 0, 0, restored);
                return;
            }
            var current = this.pending;
            if (current == null || current.revision() != packet.revision()) {
                return;
            }
            if (!current.matches(player) || packet.action() == RodAction.CANCEL) {
                this.cancel();
                BlueprintFeedback.send(player, "cancelled", 0, 0, true);
                return;
            }
            var plan = current.plan();
            checkAccess(player, plan);
            if (packet.action() == RodAction.CONFIRM) {
                this.confirm(player, current);
                return;
            }
            var old = plan.placement();
            var rotation = old.rotation();
            var mirror = old.mirror();
            if (packet.action() == RodAction.ROTATE) {
                rotation = rotation.getRotated(Rotation.CLOCKWISE_90);
            } else {
                mirror = mirror == Mirror.NONE ? Mirror.FRONT_BACK : Mirror.NONE;
            }
            var transformed = new BlueprintPlacement(old.anchor(), rotation, mirror);
            this.publish(player, current.disk(), new BlueprintPlan(plan.blueprint(), transformed));
        } catch (IllegalStateException | IllegalArgumentException exception) {
            BlueprintFeedback.error(player, exception);
        }
    }

    private void confirm(ServerPlayer player, PendingPlacement current) {
        var plan = current.plan();
        if (!plan.obstructions(player.level()).isEmpty()) {
            this.publish(player, current.disk(), plan);
            return;
        }
        this.undo = plan.place(player.level());
        this.cancel();
        BlueprintFeedback.send(player, "placed", plan.blueprint().blocks().size(), plan.blueprint().entities().size(), true);
    }
}
