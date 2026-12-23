package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

/// 蓝图中的一格方块。方块实体数据与来源世界隔离，编辑多方块结构时保留原部件。
///
/// @param pos 局部坐标
/// @param state 方块状态
/// @param data 可选的方块实体标签
/// @param replacedPart 被单独替换的部件原状态
public record BlueprintBlock(BlockPos pos, BlockState state, Optional<CompoundTag> data, Optional<BlockState> replacedPart) {
    /// 固定坐标并复制传入的标签，允许调用者复用扫描游标。
    public BlueprintBlock {
        pos = pos.immutable();
        data = data.map(CompoundTag::copy);
        if (data.isPresent() && !state.hasBlockEntity()) {
            throw new IllegalArgumentException("普通方块不能携带方块实体：" + pos);
        }
    }

    /// 创建不带方块实体和替换记录的方块。
    ///
    /// @param pos 局部坐标
    /// @param state 方块状态
    public BlueprintBlock(BlockPos pos, BlockState state) {
        this(pos, state, Optional.empty(), Optional.empty());
    }

    /// 返回可直接交给游戏加载的副本。
    ///
    /// @return 独立的方块实体标签
    @Override
    public Optional<CompoundTag> data() {
        return this.data.map(CompoundTag::copy);
    }
}
