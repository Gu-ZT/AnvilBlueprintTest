package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.ticks.TickPriority;

/// 可跨世界还原的计划刻，保存相对延迟，不依赖目标世界的时间。
///
/// @param pos 局部坐标
/// @param type 待更新方块或流体的注册名
/// @param delay 剩余游戏刻数
/// @param priority 同刻优先级
/// @param fluid 是否为流体更新
/// @param order 同优先级的原始次序
public record BlueprintTick(BlockPos pos, Identifier type, int delay, TickPriority priority, boolean fluid, long order) {
    /// 拒绝无效的计划刻类型和负延迟。
    public BlueprintTick {
        pos = pos.immutable();
        var registry = fluid ? BuiltInRegistries.FLUID : BuiltInRegistries.BLOCK;
        if (delay < 0 || !registry.containsKey(type)) {
            throw new IllegalArgumentException("无效的计划刻：" + type + " @ " + pos);
        }
    }
}
