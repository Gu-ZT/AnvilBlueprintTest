package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.blueprint.Blueprint;
import dev.anvilcraft.blueprint.BlueprintCapture;
import dev.anvilcraft.blueprint.BlueprintFiles;
import dev.anvilcraft.lib.v2.space_select.SpaceSelectItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.util.UUID;

/// 磁盘仅携带世界内的文件编号，方块实体、容器物品和实体存档都留在服务端。
final class StructureDiskItem extends Item implements SpaceSelectItem {
    StructureDiskItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var player = context.getPlayer();
        if (player == null || context.getHand() != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (context.getLevel().isClientSide()) {
            if (context.isSecondaryUseActive()) {
                this.cancel(player);
            } else {
                this.select(player, context.getClickedPos());
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void onCreateDistrict(Player player, ItemStack disk, BlockPos start, BlockPos end) {
        if (!(player instanceof ServerPlayer server) || disk != player.getMainHandItem() || !BlueprintSession.authorized(server)) {
            return;
        }
        if (!server.position().closerThan(Vec3.atCenterOf(start), 32) || !server.position().closerThan(Vec3.atCenterOf(end), 32)
            || !server.level().mayInteract(server, start) || !server.level().mayInteract(server, end)) {
            BlueprintFeedback.send(server, "range", 0, 0, true);
            return;
        }
        if (!server.getData(AnvilBlueprintTest.SESSION).beginScan(server)) {
            return;
        }
        try {
            var snapshot = BlueprintCapture.capture(server.level(), start, end);
            save(server, disk, snapshot);
        } catch (IllegalArgumentException | IOException exception) {
            BlueprintFeedback.error(server, exception);
        }
    }

    static BlueprintFiles exchange(ServerPlayer player) {
        var path = player.level().getServer().getWorldPath(LevelResource.ROOT).resolve("blueprints");
        return new BlueprintFiles(path);
    }

    private static BlueprintFiles storage(ServerPlayer player) {
        return new BlueprintFiles(exchange(player).directory().resolve("disks"));
    }

    static UUID id(ItemStack disk) {
        UUID id = disk.get(AnvilBlueprintTest.DISK_ID.get());
        if (!disk.is(AnvilBlueprintTest.DISK.get()) || id == null) {
            throw new IllegalArgumentException("请在副手放入已写入的结构磁盘");
        }
        return id;
    }

    static Blueprint read(ServerPlayer player, UUID id) throws IOException {
        return storage(player).read(id + ".nbt");
    }

    static void save(ServerPlayer player, ItemStack disk, Blueprint blueprint) throws IOException {
        if (!disk.is(AnvilBlueprintTest.DISK.get())) {
            throw new IllegalArgumentException("副手需要结构磁盘");
        }
        if (blueprint.blocks().isEmpty() && blueprint.entities().isEmpty()) {
            throw new IllegalArgumentException("选区中没有可保存的内容");
        }
        UUID id = UUID.randomUUID();
        storage(player).write(id + ".nbt", blueprint);
        disk.set(AnvilBlueprintTest.DISK_ID.get(), id);
        var size = blueprint.size();
        disk.set(DataComponents.ITEM_NAME, Component.translatable("item.anvilblueprinttest.written_disk",
            size.getX(), size.getY(), size.getZ()));
        player.getData(AnvilBlueprintTest.SESSION).cancel();
        BlueprintFeedback.send(player, "saved", blueprint.blocks().size(), blueprint.entities().size(), true);
    }
}
