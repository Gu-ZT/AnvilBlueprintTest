package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.datafix.PackedBitStorage;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.TickPriority;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/// 按各区域的最小角归一化负尺寸，所有区域共享同一坐标系和条目预算。
final class Litematica {
    private final List<BlueprintBlock> blocks = new ArrayList<>();
    private final List<BlueprintEntity> entities = new ArrayList<>();
    private final List<BlueprintTick> ticks = new ArrayList<>();
    private final Set<BlockPos> seen = new HashSet<>();

    static Blueprint read(CompoundTag regions) {
        if (regions.isEmpty() || regions.size() > Blueprint.MAX_CELLS) {
            throw new IllegalArgumentException("Litematica 区域数无效");
        }
        var boxes = regions.values().stream().map(BlueprintNbt::compound).map(Litematica::bounds).toList();
        var total = BoundingBox.encapsulatingBoxes(boxes).orElseThrow();
        BlockPos size = size(total);
        var result = new Litematica();
        for (var value : regions.values()) {
            var region = BlueprintNbt.compound(value);
            var box = bounds(region);
            var offset = new BlockPos(box.minX() - total.minX(), box.minY() - total.minY(), box.minZ() - total.minZ());
            result.addRegion(region, offset, size(box));
        }
        return new Blueprint(size, result.blocks, result.entities, result.ticks, 0);
    }

    private static BoundingBox bounds(CompoundTag region) {
        var first = point(BlueprintNbt.compound(region, "Position"));
        var extent = point(BlueprintNbt.compound(region, "Size"));
        Blueprint.checkSize(new BlockPos(Math.abs(extent.getX()), Math.abs(extent.getY()), Math.abs(extent.getZ())));
        var last = new BlockPos(end(first.getX(), extent.getX()), end(first.getY(), extent.getY()), end(first.getZ(), extent.getZ()));
        return BoundingBox.fromCorners(first, last);
    }

    private static int end(int start, int length) {
        long last = (long) start + length - Integer.signum(length);
        if (last < Integer.MIN_VALUE || last > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Litematica 区域坐标溢出");
        }
        return (int) last;
    }

    private static BlockPos size(BoundingBox box) {
        var size = new BlockPos(box.getXSpan(), box.getYSpan(), box.getZSpan());
        Blueprint.checkSize(size);
        return size;
    }

    private static BlockPos point(CompoundTag tag) {
        return new BlockPos(BlueprintNbt.integer(tag, "x"), BlueprintNbt.integer(tag, "y"), BlueprintNbt.integer(tag, "z"));
    }

    private void addRegion(CompoundTag region, BlockPos offset, BlockPos size) {
        var palette = BlueprintNbt.palette(region.getListOrEmpty("BlockStatePalette"));
        int bits = Math.max(2, Mth.ceillog2(palette.size()));
        int volume = Blueprint.volume(size);
        long[] packed = region.getLongArray("BlockStates").orElseThrow(() -> new IllegalArgumentException("缺少 BlockStates"));
        var storage = new PackedBitStorage(bits, volume, packed);
        var tiles = new HashMap<BlockPos, CompoundTag>();
        for (var value : BlueprintNbt.list(region, "TileEntities", volume)) {
            var data = BlueprintNbt.compound(value).copy();
            final var pos = point(data);
            data.remove("x");
            data.remove("y");
            data.remove("z");
            if (tiles.put(pos, data) != null) {
                throw new IllegalArgumentException("重复的方块实体：" + pos);
            }
        }
        for (int index = 0; index < volume; index++) {
            int row = index / size.getX();
            var local = new BlockPos(index % size.getX(), row / size.getZ(), row % size.getZ());
            var pos = offset.offset(local);
            if (!this.seen.add(pos)) {
                throw new IllegalArgumentException("Litematica 区域重叠：" + pos);
            }
            int state = storage.get(index);
            if (state >= palette.size()) {
                throw new IllegalArgumentException("Litematica 状态索引越界：" + state);
            }
            if (!palette.get(state).isAir()) {
                this.blocks.add(new BlueprintBlock(pos, palette.get(state), Optional.ofNullable(tiles.remove(local)), Optional.empty()));
            }
        }
        if (!tiles.isEmpty()) {
            throw new IllegalArgumentException("存在未匹配的方块实体");
        }
        for (var value : BlueprintNbt.list(region, "Entities", Blueprint.MAX_CELLS - this.entities.size())) {
            var data = BlueprintNbt.compound(value);
            Vec3 pos = BlueprintNbt.vector(data, "Pos").add(Vec3.atLowerCornerOf(offset));
            this.entities.add(new BlueprintEntity(pos, BlockPos.containing(pos), data));
        }
        this.addTicks(region, offset, false);
        this.addTicks(region, offset, true);
    }

    private void addTicks(CompoundTag region, BlockPos offset, boolean fluid) {
        String group = fluid ? "PendingFluidTicks" : "PendingBlockTicks";
        String key = fluid ? "Fluid" : "Block";
        for (var value : BlueprintNbt.list(region, group, Blueprint.MAX_TICKS - this.ticks.size())) {
            var tag = BlueprintNbt.compound(value);
            var type = BlueprintNbt.identifier(tag.getStringOr(key, ""));
            int delay = Math.clamp(tag.getLongOr("Time", 0L), 0, Integer.MAX_VALUE);
            var priority = TickPriority.byValue(tag.getIntOr("Priority", 0));
            this.ticks.add(new BlueprintTick(offset.offset(point(tag)), type, delay, priority, fluid, tag.getLongOr("SubTick", 0L)));
        }
    }
}
