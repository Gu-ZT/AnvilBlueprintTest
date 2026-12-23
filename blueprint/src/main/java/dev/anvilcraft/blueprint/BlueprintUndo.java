package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.ScheduledTick;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/// 仅记录一次放置涉及的格子和新实体。撤销前核对整组状态，防止覆盖后续编辑或吞掉容器物品。
public final class BlueprintUndo {
    private final ServerLevel source;
    private final BoundingBox bounds;
    private final Map<BlockPos, BlockState> before = new LinkedHashMap<>();
    private final Map<BlockPos, BlockState> after = new HashMap<>();
    private final Map<BlockPos, CompoundTag> data = new HashMap<>();
    private final List<ScheduledTick<Block>> blocks = new ArrayList<>();
    private final List<ScheduledTick<Fluid>> fluids = new ArrayList<>();
    private final List<UUID> entities = new ArrayList<>();
    private boolean used;

    BlueprintUndo(ServerLevel level, BoundingBox bounds, Set<BlockPos> positions) {
        this.source = level;
        this.bounds = bounds;
        positions.forEach(pos -> this.before.put(pos, level.getBlockState(pos)));
        bounds.intersectingChunks().forEach(chunkPos -> {
            var chunk = level.getChunkAt(chunkPos.getWorldPosition());
            var blockTicks = (LevelChunkTicks<Block>) chunk.getBlockTicks();
            var fluidTicks = (LevelChunkTicks<Fluid>) chunk.getFluidTicks();
            blockTicks.getAll().filter(tick -> positions.contains(tick.pos())).forEach(this.blocks::add);
            fluidTicks.getAll().filter(tick -> positions.contains(tick.pos())).forEach(this.fluids::add);
        });
    }

    List<UUID> spawned() {
        return this.entities;
    }

    void finish(ServerLevel level, Map<BlockPos, BlockState> states) {
        states.forEach((pos, state) -> {
            if (!level.getBlockState(pos).equals(state)) {
                throw new IllegalStateException("放置中方块发生变化：" + pos);
            }
            this.after.put(pos, state);
            BlueprintCapture.blockData(level, pos).ifPresent(tag -> this.data.put(pos, tag));
            level.sendBlockUpdated(pos, this.before.get(pos), state, Block.UPDATE_CLIENTS);
        });
    }

    /// 在原世界撤销，不会强制加载区块。所有检查均在首次改动之前完成。
    ///
    /// @param level 放置时的服务端世界
    /// @return 撤销成功返回 `true`；已使用、维度错误、实体丢失或方块内容被修改时返回 `false`
    /// @throws IllegalArgumentException 目标越界或尚未加载时抛出
    public boolean undo(ServerLevel level) {
        if (this.used || this.source != level) {
            return false;
        }
        BlueprintCapture.requireAvailable(level, this.bounds);
        for (var entry : this.after.entrySet()) {
            var pos = entry.getKey();
            if (!level.getBlockState(pos).equals(entry.getValue())) {
                return false;
            }
            if (entry.getValue().hasBlockEntity()
                && !BlueprintCapture.blockData(level, pos).equals(Optional.ofNullable(this.data.get(pos)))) {
                return false;
            }
        }
        if (this.entities.stream().anyMatch(id -> level.getEntity(id) == null)) {
            return false;
        }
        this.restore(level);
        return true;
    }

    void restore(ServerLevel level) {
        this.used = true;
        for (var id : this.entities) {
            var entity = level.getEntity(id);
            if (entity != null) {
                entity.discard();
            }
        }
        this.before.forEach((pos, state) -> {
            var current = level.getBlockState(pos);
            if (!current.equals(state)) {
                level.setBlock(pos, state, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
                level.sendBlockUpdated(pos, current, state, Block.UPDATE_CLIENTS);
            }
            var cell = new BoundingBox(pos);
            level.getBlockTicks().clearArea(cell);
            level.getFluidTicks().clearArea(cell);
        });
        this.blocks.forEach(level.getBlockTicks()::schedule);
        this.fluids.forEach(level.getFluidTicks()::schedule);
    }
}
