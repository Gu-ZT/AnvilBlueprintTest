package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// 一次无覆盖放置。宿主负责权限和材料策略，计划负责预览、障碍复核、提交与失败回滚。
///
/// @param blueprint 经过验证的快照
/// @param placement 放置锚点和变换
public record BlueprintPlan(Blueprint blueprint, BlueprintPlacement placement) {
    /// 取得包含蓝图空白区域的世界包围盒。
    ///
    /// @return 供距离、领地或权限检查使用的边界
    public BoundingBox bounds() {
        return this.placement.bounds(this.blueprint.size());
    }

    /// 计算将写入的世界位置和朝向，不暴露方块实体或容器数据。
    ///
    /// @param level 目标服务端世界
    /// @return 以世界坐标为键的非空气状态
    public Map<BlockPos, BlockState> projection(ServerLevel level) {
        BlueprintCapture.requireAvailable(level, this.bounds());
        Map<BlockPos, BlockState> result = new LinkedHashMap<>();
        for (var block : this.blueprint.blocks()) {
            if (!block.state().isAir()) {
                result.put(this.placement.world(block.pos()), this.placement.transform(level, block));
            }
        }
        return Collections.unmodifiableMap(result);
    }

    /// 找出非空气格及与放置形状相交的阻挡实体所在格。
    ///
    /// @param level 目标服务端世界
    /// @return 当前不可写入的世界坐标，不保证后续提交时仍然相同
    public List<BlockPos> obstructions(ServerLevel level) {
        return this.projection(level).entrySet().stream()
            .filter(entry -> blocked(level, entry.getKey(), entry.getValue())).map(Map.Entry::getKey).toList();
    }

    private static boolean blocked(ServerLevel level, BlockPos pos, BlockState state) {
        return !level.getBlockState(pos).isAir() || !level.isUnobstructed(state, pos, CollisionContext.empty());
    }

    /// 重新检查全部目标后写入。先构建整组方块，再加载方块实体、生成实体并恢复计划刻。
    ///
    /// @param level 目标服务端世界；只应提交来自可信来源的快照
    /// @return 仅能用于本次放置的一次性撤销凭据
    /// @throws IllegalStateException 目标被阻挡或世界拒绝变更时抛出
    public BlueprintUndo place(ServerLevel level) {
        var states = this.projection(level);
        if (states.isEmpty() && this.blueprint.entities().isEmpty()) {
            throw new IllegalStateException("不能放置空蓝图");
        }
        states.forEach((pos, state) -> {
            if (blocked(level, pos, state)) {
                throw new IllegalStateException("蓝图被阻挡：" + pos);
            }
        });
        var undo = new BlueprintUndo(level, this.bounds(), states.keySet());
        try {
            states.forEach((pos, state) -> {
                if (!level.setBlock(pos, state, Block.UPDATE_SKIP_ALL_SIDEEFFECTS)) {
                    throw new IllegalStateException("无法放置方块：" + pos);
                }
            });
            for (var block : this.blueprint.blocks()) {
                block.data().ifPresent(data -> loadBlockEntity(level, this.placement.world(block.pos()), data));
            }
            BlueprintEntities.spawn(level, this, undo.spawned());
            BlueprintTicks.schedule(level, this, states.keySet());
            undo.finish(level, states);
            return undo;
        } catch (RuntimeException failure) {
            undo.restore(level);
            throw failure;
        }
    }

    private static void loadBlockEntity(ServerLevel level, BlockPos pos, CompoundTag data) {
        var entity = level.getBlockEntity(pos);
        if (entity == null || !BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()).toString().equals(data.getStringOr("id", ""))) {
            throw new IllegalArgumentException("方块实体与方块不匹配：" + pos);
        }
        entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
        entity.setChanged();
    }
}
