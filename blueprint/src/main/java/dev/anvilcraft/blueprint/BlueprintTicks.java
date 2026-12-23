package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.LevelChunkTicks;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/// 只迁移选中格的计划刻；扩展多方块结构时不采集相邻空洞中的更新。
final class BlueprintTicks {
    private BlueprintTicks() {
    }

    static List<BlueprintTick> capture(ServerLevel level, BoundingBox box, Set<BlockPos> selected, BlockPos origin) {
        var result = new ArrayList<BlueprintTick>();
        long now = level.getGameTime();
        box.intersectingChunks().forEach(chunkPos -> {
            var chunk = level.getChunkAt(chunkPos.getWorldPosition());
            var blocks = (LevelChunkTicks<Block>) chunk.getBlockTicks();
            var fluids = (LevelChunkTicks<Fluid>) chunk.getFluidTicks();
            blocks.getAll().filter(tick -> selected.contains(tick.pos())).forEach(tick -> result.add(new BlueprintTick(
                tick.pos().subtract(origin), BuiltInRegistries.BLOCK.getKey(tick.type()),
                Math.clamp(tick.triggerTick() - now, 0, Integer.MAX_VALUE), tick.priority(), false, tick.subTickOrder())));
            fluids.getAll().filter(tick -> selected.contains(tick.pos())).forEach(tick -> result.add(new BlueprintTick(
                tick.pos().subtract(origin), BuiltInRegistries.FLUID.getKey(tick.type()),
                Math.clamp(tick.triggerTick() - now, 0, Integer.MAX_VALUE), tick.priority(), true, tick.subTickOrder())));
        });
        return result;
    }

    static void schedule(ServerLevel level, BlueprintPlan plan, Set<BlockPos> placed) {
        for (var tick : plan.blueprint().ticks()) {
            var target = plan.placement().world(tick.pos());
            if (!placed.contains(target)) {
                continue;
            }
            if (tick.fluid()) {
                var fluid = level.getFluidState(target).getType();
                if (tick.type().equals(BuiltInRegistries.FLUID.getKey(fluid))) {
                    level.scheduleTick(target, fluid, tick.delay(), tick.priority());
                }
            } else {
                var block = level.getBlockState(target).getBlock();
                if (tick.type().equals(BuiltInRegistries.BLOCK.getKey(block))) {
                    level.scheduleTick(target, block, tick.delay(), tick.priority());
                }
            }
        }
    }
}
