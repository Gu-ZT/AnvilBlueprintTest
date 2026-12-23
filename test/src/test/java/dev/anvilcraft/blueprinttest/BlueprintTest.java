package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.blueprint.Blueprint;
import dev.anvilcraft.blueprint.BlueprintBlock;
import dev.anvilcraft.blueprint.BlueprintEntity;
import dev.anvilcraft.blueprint.BlueprintFiles;
import dev.anvilcraft.blueprint.BlueprintNbt;
import dev.anvilcraft.blueprint.BlueprintPlacement;
import dev.anvilcraft.blueprint.BlueprintTick;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.PackedBitStorage;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.TickPriority;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

class BlueprintTest {
    private static Blueprint fixture() {
        var data = new CompoundTag();
        data.putString("id", "minecraft:barrel");
        var barrel = new BlueprintBlock(BlockPos.ZERO, Blocks.BARREL.defaultBlockState(), Optional.of(data), Optional.empty());
        var tick = new BlueprintTick(BlockPos.ZERO, Identifier.withDefaultNamespace("barrel"), 10, TickPriority.LOW, false, 3);
        var entity = new CompoundTag();
        entity.putString("id", "minecraft:armor_stand");
        var stand = new BlueprintEntity(new Vec3(1.5, 0, 0.5), BlockPos.ZERO.east(), entity);
        return new Blueprint(new BlockPos(2, 1, 1), List.of(barrel), List.of(stand), List.of(tick), 42);
    }

    @Test
    void filesStayInsideDirectoryAndNeverOverwrite(@TempDir Path path) throws IOException {
        var files = new BlueprintFiles(path);
        var original = fixture();
        files.write("仓库.nbt", original);
        Assertions.assertThrows(FileAlreadyExistsException.class, () -> files.write("仓库.nbt", original));
        Assertions.assertThrows(IOException.class, () -> files.read("../仓库.nbt"));
        Assertions.assertThrows(IOException.class, () -> files.write("a/b.nbt", original));
        Assertions.assertEquals(original, files.read("仓库.nbt"));
    }

    @Test
    void loadsUncompressedLegacyPaletteAndRejectsTruncatedData(@TempDir Path path) throws IOException {
        var tag = BlueprintNbt.write(fixture());
        var state = tag.getListOrEmpty("palette").getCompoundOrEmpty(0);
        state.put("Name", state.remove("id"));
        state.put("Properties", state.remove("properties"));
        var file = path.resolve("legacy.nbt");
        NbtIo.write(tag, file);
        var files = new BlueprintFiles(path);
        Assertions.assertEquals(fixture(), files.read("legacy.nbt"));
        Files.write(file, new byte[]{10, 0, 0, 3, 0, 1, 65});
        Assertions.assertThrows(IOException.class, () -> files.read("legacy.nbt"));
    }

    @Test
    void editDoesNotMutateTheSource() {
        var original = fixture();
        original.blocks().getFirst().data().orElseThrow().remove("id");
        var edited = original.replace(BlockPos.ZERO, Blocks.STONE.defaultBlockState(), false);
        Assertions.assertTrue(edited.ticks().isEmpty());
        Assertions.assertTrue(edited.blocks().getFirst().data().isEmpty());
        Assertions.assertEquals(fixture(), original);
        Assertions.assertEquals(original.entities(), edited.entities());
    }

    @Test
    void rejectsInvalidPaletteAndCoordinates() {
        var tag = BlueprintNbt.write(fixture());
        var blocks = tag.getListOrEmpty("blocks");
        var block = blocks.getCompoundOrEmpty(0);
        block.putInt("state", -1);
        Assertions.assertThrows(IllegalArgumentException.class, () -> BlueprintNbt.read(tag));
        block.putInt("state", 0);
        blocks.add(block.copy());
        Assertions.assertThrows(IllegalArgumentException.class, () -> BlueprintNbt.read(tag));
        blocks.remove(1);
        block.put("pos", tag.get("size"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> BlueprintNbt.read(tag));
    }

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
        regions.put("duplicate", region.copy());
        Assertions.assertThrows(IllegalArgumentException.class, () -> BlueprintNbt.read(root));
    }

    private static CompoundTag coordinates(int x, int y, int z) {
        var result = new CompoundTag();
        result.putInt("x", x);
        result.putInt("y", y);
        result.putInt("z", z);
        return result;
    }
}
