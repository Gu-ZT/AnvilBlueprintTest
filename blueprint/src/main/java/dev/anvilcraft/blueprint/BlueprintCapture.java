package dev.anvilcraft.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/// 在服务端扫描一个包含两端的长方体，忽略空气和玩家，不加载额外区块。
public final class BlueprintCapture {
    static final String VEHICLE = "anvilcraft:vehicle";

    private BlueprintCapture() {
    }

    /// 采集方块、方块实体、实体与计划刻。跨边界的门、床、双格植物和大箱子只补入相连部件。
    ///
    /// @param level 来源世界，须在其服务端线程调用
    /// @param first 任意一个角
    /// @param last 对角
    /// @return 相对扩展后最小角的蓝图
    /// @throws IllegalArgumentException 选区越界、超限、未加载或多方块结构不完整时抛出
    public static Blueprint capture(ServerLevel level, BlockPos first, BlockPos last) {
        var area = BoundingBox.fromCorners(first, last);
        requireAvailable(level, area);
        Set<BlockPos> positions = new HashSet<>();
        for (var cursor : BlockPos.betweenClosed(first, last)) {
            var state = level.getBlockState(cursor);
            if (state.isAir()) {
                continue;
            }
            positions.add(cursor.immutable());
            partner(cursor, state).ifPresent(other -> {
                if (!level.isLoaded(other) || !level.getWorldBorder().isWithinBounds(other)
                    || !level.getBlockState(other).is(state.getBlock())
                    || !partner(other, level.getBlockState(other)).filter(cursor::equals).isPresent()) {
                    throw new IllegalArgumentException("缺少相邻部件：" + other);
                }
                positions.add(other);
            });
        }
        var complete = BoundingBox.encapsulating(area, BoundingBox.encapsulatingPositions(positions).orElse(area));
        requireAvailable(level, complete);
        var origin = new BlockPos(complete.minX(), complete.minY(), complete.minZ());
        var blocks = positions.stream().map(pos -> new BlueprintBlock(pos.subtract(origin), level.getBlockState(pos),
            blockData(level, pos), Optional.empty())).toList();
        var entities = entities(level, AABB.of(area), origin);
        var ticks = BlueprintTicks.capture(level, complete, positions, origin);
        return new Blueprint(size(complete), blocks, entities, ticks, level.getGameTime());
    }

    private static BlockPos size(BoundingBox area) {
        return new BlockPos(area.getXSpan(), area.getYSpan(), area.getZSpan());
    }

    static void requireAvailable(ServerLevel level, BoundingBox area) {
        Blueprint.checkSize(size(area));
        if (!level.getServer().isSameThread()) {
            throw new IllegalStateException("蓝图操作必须在服务端线程执行");
        }
        area.forAllCorners(pos -> {
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.isLoaded(pos)) {
                throw new IllegalArgumentException("选区越界或区块未加载：" + pos);
            }
        });
    }

    private static Optional<BlockPos> partner(BlockPos pos, BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            boolean lower = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
            return Optional.of(lower ? pos.above() : pos.below());
        }
        if (state.getBlock() instanceof AbstractBedBlock) {
            return Optional.of(pos.relative(AbstractBedBlock.getConnectedDirection(state)));
        }
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            return Optional.of(pos.relative(ChestBlock.getConnectedDirection(state)));
        }
        return Optional.empty();
    }

    static Optional<CompoundTag> blockData(ServerLevel level, BlockPos pos) {
        var entity = level.getBlockEntity(pos);
        if (entity == null) {
            return Optional.empty();
        }
        var data = entity.saveWithFullMetadata(level.registryAccess());
        data.remove("x");
        data.remove("y");
        data.remove("z");
        return Optional.of(data);
    }

    private static List<BlueprintEntity> entities(ServerLevel level, AABB area, BlockPos origin) {
        var result = new ArrayList<BlueprintEntity>();
        for (var entity : level.getEntitiesOfClass(Entity.class, area, candidate -> !(candidate instanceof Player))) {
            if (!area.contains(entity.position()) || !entity.getType().canSerialize()) {
                continue;
            }
            var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            if (!entity.saveAsPassenger(output)) {
                continue;
            }
            var tag = output.buildResult();
            var vehicle = entity.getVehicle();
            if (vehicle != null && area.contains(vehicle.position())) {
                tag.store(VEHICLE, UUIDUtil.CODEC, vehicle.getUUID());
            }
            var local = entity.position().subtract(Vec3.atLowerCornerOf(origin));
            var attached = entity instanceof Painting painting ? painting.getPos() : entity.blockPosition();
            result.add(new BlueprintEntity(local, attached.subtract(origin), tag));
        }
        return result;
    }
}
