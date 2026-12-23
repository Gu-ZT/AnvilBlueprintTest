package dev.anvilcraft.blueprinttest;

import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/// 渲染线程只读取提取好的几何体，不访问世界或玩家附件。
record PreviewOutline(Vec3 position, VoxelShape shape, int color) {
}
