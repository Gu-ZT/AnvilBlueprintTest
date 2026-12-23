package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/// 与物品和玩家无关的不可变蓝图。方块按 `Y、Z、X` 排序，调色板只在导出时构造。
///
/// @param size 三个方向的格数，均包含两个端点
/// @param blocks 不重复的局部方块
/// @param entities 不含玩家的实体列表
/// @param ticks 相对计划刻
/// @param capturedAt 来源世界的游戏时间，未知时为 `0`
public record Blueprint(
    BlockPos size,
    List<BlueprintBlock> blocks,
    List<BlueprintEntity> entities,
    List<BlueprintTick> ticks,
    long capturedAt
) {
    /// 铁砧工艺结构磁盘允许的最大边长。
    public static final int MAX_AXIS = 16;
    static final int MAX_CELLS = MAX_AXIS * MAX_AXIS * MAX_AXIS;
    static final int MAX_TICKS = 32768;

    /// 检查快照边界并固定所有集合。
    ///
    /// @throws IllegalArgumentException 尺寸、条目数量、坐标或重复格不符合约束时抛出
    public Blueprint {
        size = size.immutable();
        checkSize(size);
        if (blocks.size() > volume(size) || entities.size() > MAX_CELLS || ticks.size() > MAX_TICKS) {
            throw new IllegalArgumentException("蓝图条目过多");
        }
        var bounds = BoundingBox.fromCorners(BlockPos.ZERO, size.offset(-1, -1, -1));
        var positions = new HashSet<BlockPos>();
        for (var block : blocks) {
            if (!bounds.isInside(block.pos()) || !positions.add(block.pos())) {
                throw new IllegalArgumentException("蓝图方块越界或重复：" + block.pos());
            }
        }
        AABB area = AABB.of(bounds);
        for (var entity : entities) {
            if (!bounds.isInside(entity.blockPos()) || !area.contains(entity.pos())) {
                throw new IllegalArgumentException("蓝图实体越界：" + entity.pos());
            }
        }
        for (var tick : ticks) {
            if (!bounds.isInside(tick.pos())) {
                throw new IllegalArgumentException("蓝图计划刻越界：" + tick.pos());
            }
        }
        blocks = blocks.stream().sorted(Comparator.comparing(BlueprintBlock::pos)).toList();
        entities = entities.stream().sorted(Comparator.comparingDouble((BlueprintEntity entry) -> entry.pos().y)
            .thenComparingDouble(entry -> entry.pos().z).thenComparingDouble(entry -> entry.pos().x)).toList();
        ticks = ticks.stream().sorted(Comparator.comparingLong(BlueprintTick::order)).toList();
    }

    static void checkSize(BlockPos size) {
        if (size.getX() < 1 || size.getY() < 1 || size.getZ() < 1
            || size.getX() > MAX_AXIS || size.getY() > MAX_AXIS || size.getZ() > MAX_AXIS) {
            throw new IllegalArgumentException("蓝图各边须为 1 至 " + MAX_AXIS + " 格：" + size);
        }
    }

    static int volume(BlockPos size) {
        return size.getX() * size.getY() * size.getZ();
    }

    /// 统计各完整方块状态占用的格数，不折算为生存模式物品消耗。
    ///
    /// @return 按首次出现顺序排列的非空气状态清单
    public Map<BlockState, Integer> counts() {
        Map<BlockState, Integer> result = new LinkedHashMap<>();
        for (var block : this.blocks) {
            if (!block.state().isAir()) {
                result.merge(block.state(), 1, Integer::sum);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    /// 替换指定格或所有完全相同的状态。移除变更格的方块实体和计划刻，不修改原蓝图。
    ///
    /// @param selected 被选中的局部格
    /// @param replacement 新状态，空气表示删除
    /// @param all 是否同时替换其他相同状态的格子
    /// @return 编辑后的蓝图
    /// @throws IllegalArgumentException 选中位置无方块条目时抛出
    public Blueprint replace(BlockPos selected, BlockState replacement, boolean all) {
        var original = this.blocks.stream().filter(cell -> cell.pos().equals(selected)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("未找到选中的蓝图方块：" + selected));
        if (original.state().equals(replacement)) {
            return this;
        }
        var updated = new ArrayList<BlueprintBlock>();
        var changed = new HashSet<BlockPos>();
        for (var cell : this.blocks) {
            if (!cell.pos().equals(selected) && (!all || !cell.state().equals(original.state()))) {
                updated.add(cell);
                continue;
            }
            changed.add(cell.pos());
            var part = cell.replacedPart().orElse(cell.state());
            Optional<BlockState> previous = Optional.empty();
            if (!part.equals(replacement) && (part.getBlock() instanceof BedBlock || part.getBlock() instanceof DoorBlock
                || part.getBlock() instanceof DoublePlantBlock)) {
                previous = Optional.of(part);
            }
            if (!replacement.isAir() || previous.isPresent()) {
                updated.add(new BlueprintBlock(cell.pos(), replacement, Optional.empty(), previous));
            }
        }
        var remaining = this.ticks.stream().filter(tick -> !changed.contains(tick.pos())).toList();
        return new Blueprint(this.size, updated, this.entities, remaining, this.capturedAt);
    }
}
