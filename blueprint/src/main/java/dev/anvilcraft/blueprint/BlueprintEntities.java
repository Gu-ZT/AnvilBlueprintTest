package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/// 每次放置生成新的实体标识，只在本次生成的实体之间重建骑乘关系。
final class BlueprintEntities {
    private BlueprintEntities() {
    }

    static void spawn(ServerLevel level, BlueprintPlan plan, List<UUID> spawned) {
        Map<UUID, Entity> originals = new HashMap<>();
        Map<Entity, UUID> mounts = new LinkedHashMap<>();
        for (var source : plan.blueprint().entities()) {
            var data = source.data();
            final var original = data.read("UUID", UUIDUtil.CODEC);
            data.remove("UUID");
            var placement = plan.placement();
            var pos = placement.world(source.pos());
            data.store("Pos", Vec3.CODEC, pos);
            if (data.contains("block_pos")) {
                data.store("block_pos", BlockPos.CODEC, placement.world(source.blockPos()));
            }
            var input = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data);
            var request = new EntitySpawnRequest(EntitySpawnReason.STRUCTURE, false);
            var entity = EntityType.create(input, level, request)
                .orElseThrow(() -> new IllegalStateException("无法创建蓝图实体：" + source.pos()));
            float yaw = entity.mirror(placement.mirror()) + entity.rotate(placement.rotation()) - entity.getYRot();
            entity.snapTo(pos, yaw, entity.getXRot());
            entity.setYBodyRot(yaw);
            entity.setYHeadRot(yaw);
            if (!level.addFreshEntity(entity)) {
                throw new IllegalStateException("无法放置蓝图实体：" + pos);
            }
            spawned.add(entity.getUUID());
            original.ifPresent(id -> originals.put(id, entity));
            data.read(BlueprintCapture.VEHICLE, UUIDUtil.CODEC).ifPresent(id -> mounts.put(entity, id));
        }
        mounts.forEach((passenger, id) -> {
            var vehicle = originals.get(id);
            if (vehicle != null && !passenger.startRiding(vehicle, true, false)) {
                throw new IllegalStateException("无法恢复蓝图实体骑乘关系");
            }
        });
    }
}
