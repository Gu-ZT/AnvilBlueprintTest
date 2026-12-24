package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.blueprint.BlueprintBlock;
import dev.anvilcraft.blueprint.BlueprintNbt;
import dev.anvilcraft.blueprint.BlueprintPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.util.datafix.PackedBitStorage;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;

class BlueprintTest {
    @Test
    void transformsKeepEntitiesInTheirBlock() {
        var local = new BlockPos(3, 2, 5);
        for (var rotation : Rotation.values()) {
            for (var mirror : Mirror.values()) {
                var placement = new BlueprintPlacement(new BlockPos(-13, 70, 4), rotation, mirror);
                var world = placement.world(local);
                Assertions.assertEquals(world, BlockPos.containing(placement.world(new Vec3(3.2, 2.7, 5.3))));
                Assertions.assertTrue(placement.bounds(new BlockPos(4, 3, 6)).isInside(world));
            }
        }
    }

    @Test
    void importsSignedLitematicaRegionAcrossLongBoundary() {
        var region = new CompoundTag();
        region.put("Position", coordinates(-2, 0, 1));
        region.put("Size", coordinates(-11, 1, 2));
        var palette = new ListTag();
        for (String name : List.of("air", "stone", "dirt", "glass", "gold_block")) {
            var state = new CompoundTag();
            state.putString("Name", "minecraft:" + name);
            palette.add(state);
        }
        region.put("BlockStatePalette", palette);
        var packed = new PackedBitStorage(3, 22);
        packed.set(21, 4);
        region.putLongArray("BlockStates", packed.getRaw());
        var regions = new CompoundTag();
        regions.put("main", region);
        var root = new CompoundTag();
        root.put("Regions", regions);
        var result = BlueprintNbt.read(root);
        Assertions.assertEquals(new BlockPos(11, 1, 2), result.size());
        var gold = new BlueprintBlock(new BlockPos(10, 0, 1), Blocks.GOLD_BLOCK.defaultBlockState());
        Assertions.assertEquals(List.of(gold), result.blocks());
    }

    private static CompoundTag coordinates(int x, int y, int z) {
        var result = new CompoundTag();
        result.putInt("x", x);
        result.putInt("y", y);
        result.putInt("z", z);
        return result;
    }
}
