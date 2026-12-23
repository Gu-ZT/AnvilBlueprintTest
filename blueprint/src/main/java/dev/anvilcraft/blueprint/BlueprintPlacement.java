package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;

/// 预览、碰撞检测和实际放置共用的坐标系。围绕局部零格先镜像，再旋转，最后平移。
///
/// @param anchor 局部零格对应的世界坐标
/// @param rotation 水平旋转
/// @param mirror 镜像轴
public record BlueprintPlacement(BlockPos anchor, Rotation rotation, Mirror mirror) {
    /// 固定锚点，避免输入游标移动时改变已确认的放置位置。
    public BlueprintPlacement {
        anchor = anchor.immutable();
    }

    /// 将方块、附着格或计划刻移到世界坐标。
    ///
    /// @param local 蓝图局部格
    /// @return 放置位置
    public BlockPos world(BlockPos local) {
        return StructureTemplate.transform(local, this.mirror, this.rotation, BlockPos.ZERO).offset(this.anchor);
    }

    /// 按原版结构语义变换格内小数坐标。
    ///
    /// @param local 实体的局部位置
    /// @return 变换后的世界位置
    public Vec3 world(Vec3 local) {
        return StructureTemplate.transform(local, this.mirror, this.rotation, BlockPos.ZERO).add(Vec3.atLowerCornerOf(this.anchor));
    }

    /// 按照与坐标相同的顺序变换方块朝向。
    ///
    /// @param level 目标世界
    /// @param block 待放置的蓝图格
    /// @return 用于预览与放置的状态
    public BlockState transform(LevelAccessor level, BlueprintBlock block) {
        return block.state().mirror(this.mirror).rotate(level, this.world(block.pos()), this.rotation);
    }

    /// 计算完整选区边界，包含没有方块的边缘格。
    ///
    /// @param size 蓝图尺寸
    /// @return 包含两端的世界包围盒
    public BoundingBox bounds(BlockPos size) {
        Blueprint.checkSize(size);
        return BoundingBox.fromCorners(this.anchor, this.world(size.offset(-1, -1, -1)));
    }
}
