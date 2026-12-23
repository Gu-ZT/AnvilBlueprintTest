package dev.anvilcraft.blueprinttest;

import com.mojang.authlib.GameProfile;
import dev.anvilcraft.blueprint.Blueprint;
import dev.anvilcraft.blueprint.BlueprintBlock;
import dev.anvilcraft.blueprint.BlueprintCapture;
import dev.anvilcraft.blueprint.BlueprintNbt;
import dev.anvilcraft.blueprint.BlueprintPlacement;
import dev.anvilcraft.blueprint.BlueprintPlan;
import dev.anvilcraft.lib.v2.registrum.Registrum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/// 用独立空结构在真实服务端验证跨格放置、回滚和实体生命周期。
final class BlueprintGameTests {
    private static final BlockPos SOURCE = new BlockPos(2, 2, 2);
    private static final BlockPos TARGET = new BlockPos(7, 2, 6);

    private BlueprintGameTests() {
    }

    static void register(Registrum registrum, IEventBus bus) {
        Map<String, Consumer<GameTestHelper>> cases = Map.of(
            "container_rotation", BlueprintGameTests::containerRotation,
            "obstruction", BlueprintGameTests::obstruction,
            "door_pair", BlueprintGameTests::doorPair,
            "entity_copy", BlueprintGameTests::entityCopy,
            "scheduled_ticks", BlueprintGameTests::scheduledTicks,
            "disk_session", BlueprintGameTests::diskSession,
            "file_commands", BlueprintGameTests::fileCommands,
            "rollback", BlueprintGameTests::rollback
        );
        cases.forEach((name, test) -> registrum.simple(name, Registries.TEST_FUNCTION, () -> test));
        bus.addListener((RegisterGameTestsEvent event) -> {
            var environment = event.registerEnvironment(AnvilBlueprintTest.id("blueprints"));
            var data = new TestData<>(environment, AnvilBlueprintTest.id("empty"), 80, 0, true);
            for (String name : cases.keySet()) {
                var id = AnvilBlueprintTest.id(name);
                event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), data));
            }
        });
    }

    private static BlueprintPlan scan(GameTestHelper test, BlockPos end) {
        var blueprint = BlueprintCapture.capture(test.getLevel(), test.absolutePos(end), test.absolutePos(SOURCE));
        var placement = new BlueprintPlacement(test.absolutePos(TARGET), Rotation.CLOCKWISE_90, Mirror.FRONT_BACK);
        return new BlueprintPlan(BlueprintNbt.read(BlueprintNbt.write(blueprint)), placement);
    }

    private static void containerRotation(GameTestHelper test) {
        test.setBlock(SOURCE, Blocks.BARREL, Direction.EAST);
        var barrel = test.getBlockEntity(SOURCE, BarrelBlockEntity.class);
        barrel.setItem(0, new ItemStack(Items.DIAMOND, 3));
        var plan = scan(test, SOURCE);
        final var undo = plan.place(test.getLevel());
        test.assertBlockProperty(TARGET, BarrelBlock.FACING, Direction.NORTH);
        var copy = test.getBlockEntity(TARGET, BarrelBlockEntity.class);
        test.assertTrue(copy.getItem(0).is(Items.DIAMOND) && copy.getItem(0).getCount() == 3, "容器内容丢失");
        copy.setItem(1, new ItemStack(Items.IRON_INGOT));
        test.assertFalse(undo.undo(test.getLevel()), "禁止撤销已经编辑过的容器");
        test.assertTrue(barrel.getItem(1).isEmpty(), "副本污染来源容器");
        test.succeed();
    }

    private static void obstruction(GameTestHelper test) {
        test.setBlock(SOURCE, Blocks.STONE);
        test.setBlock(SOURCE.east(), Blocks.GOLD_BLOCK);
        var plan = scan(test, SOURCE.east());
        test.assertTrue(plan.obstructions(test.getLevel()).isEmpty(), "首次预览应可放置");
        test.setBlock(TARGET.north(), Blocks.DIRT);
        test.assertTrue(plan.obstructions(test.getLevel()).equals(List.of(test.absolutePos(TARGET.north()))), "障碍位置错误");
        try {
            plan.place(test.getLevel());
            test.fail("确认时必须重新检测障碍");
        } catch (IllegalStateException expected) {
            test.assertBlockPresent(Blocks.AIR, TARGET);
            test.assertBlockPresent(Blocks.DIRT, TARGET.north());
        }
        test.succeed();
    }

    private static void doorPair(GameTestHelper test) {
        var lower = Blocks.OAK_DOOR.defaultBlockState();
        test.setBlock(SOURCE.below(), Blocks.STONE);
        test.setBlock(TARGET.below(), Blocks.STONE);
        test.setBlock(SOURCE, lower, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
        test.setBlock(SOURCE.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
        var plan = scan(test, SOURCE);
        final var undo = plan.place(test.getLevel());
        test.assertBlockProperty(TARGET.above(), DoorBlock.HALF, DoubleBlockHalf.UPPER);
        test.assertTrue(undo.undo(test.getLevel()), "整组撤销失败");
        test.assertFalse(undo.undo(test.getLevel()), "撤销凭据只能使用一次");
        test.assertBlockPresent(Blocks.AIR, TARGET.above());
        test.assertBlockPresent(Blocks.AIR, TARGET);
        test.succeed();
    }

    private static void entityCopy(GameTestHelper test) {
        var stand = test.spawn(EntityTypes.ARMOR_STAND, SOURCE);
        var plan = scan(test, SOURCE);
        final var undo = plan.place(test.getLevel());
        test.assertEntityPresent(EntityTypes.ARMOR_STAND, TARGET);
        test.assertTrue(undo.undo(test.getLevel()), "实体撤销失败");
        test.assertEntityNotPresent(EntityTypes.ARMOR_STAND, TARGET);
        test.assertEntityInstancePresent(stand, SOURCE);
        test.succeed();
    }

    private static void scheduledTicks(GameTestHelper test) {
        var level = test.getLevel();
        test.setBlock(SOURCE, Blocks.STONE);
        test.setBlock(SOURCE.east(), Blocks.WATER, Block.UPDATE_SKIP_ALL_SIDEEFFECTS);
        level.scheduleTick(test.absolutePos(SOURCE), Blocks.STONE, 25);
        level.scheduleTick(test.absolutePos(SOURCE.east()), Fluids.WATER, 24);
        var undo = scan(test, SOURCE.east()).place(level);
        var block = test.absolutePos(TARGET);
        var water = test.absolutePos(TARGET.north());
        test.assertTrue(level.getBlockTicks().hasScheduledTick(block, Blocks.STONE), "缺少方块计划刻");
        test.assertTrue(level.getFluidTicks().hasScheduledTick(water, Fluids.WATER), "缺少流体计划刻");
        test.assertTrue(undo.undo(level), "撤销计划刻失败");
        test.assertFalse(level.getBlockTicks().hasScheduledTick(block, Blocks.STONE), "残留方块计划刻");
        test.assertFalse(level.getFluidTicks().hasScheduledTick(water, Fluids.WATER), "残留流体计划刻");
        test.succeed();
    }

    private static void diskSession(GameTestHelper test) {
        var level = test.getLevel();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "BlueprintTest"));
        player.snapTo(Vec3.atCenterOf(test.absolutePos(SOURCE)));
        var disk = new ItemStack(AnvilBlueprintTest.DISK.get());
        player.setItemInHand(InteractionHand.OFF_HAND, disk);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AnvilBlueprintTest.ROD.get()));
        test.setBlock(SOURCE, AnvilBlueprintTest.MARKER.get(), Direction.NORTH);
        var blueprint = scan(test, SOURCE).blueprint();
        try {
            StructureDiskItem.save(player, disk, blueprint);
        } catch (IOException exception) {
            throw new IllegalStateException("测试磁盘写入失败", exception);
        }
        var session = player.getData(AnvilBlueprintTest.SESSION);
        session.preview(player, test.absolutePos(TARGET));
        session.act(player, new RodActionPacket(RodActionRegistry.ROTATE.id(), 1));
        session.act(player, new RodActionPacket(RodActionRegistry.CONFIRM.id(), 1));
        test.assertBlockPresent(Blocks.AIR, TARGET);
        session.act(player, new RodActionPacket(RodActionRegistry.CONFIRM.id(), 2));
        test.assertBlockProperty(TARGET, MarkerBlock.FACING, Direction.EAST);
        session.act(player, new RodActionPacket(RodActionRegistry.UNDO.id(), 0));
        test.assertBlockPresent(Blocks.AIR, TARGET);
        test.succeed();
    }

    private static void fileCommands(GameTestHelper test) {
        var level = test.getLevel();
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "BlueprintFile"));
        player.setGameMode(GameType.CREATIVE);
        var disk = new ItemStack(AnvilBlueprintTest.DISK.get());
        player.setItemInHand(InteractionHand.OFF_HAND, disk);
        test.setBlock(SOURCE, Blocks.STONE);
        test.setBlock(SOURCE.east(), Blocks.STONE);
        var original = scan(test, SOURCE.east()).blueprint();
        try {
            StructureDiskItem.save(player, disk, original);
            var commands = level.getServer().getCommands();
            var context = player.createCommandSourceStack().withPermission(PermissionSet.ALL_PERMISSIONS);
            var name = UUID.randomUUID() + ".nbt";
            commands.performPrefixedCommand(context, "blueprint save " + name);
            commands.performPrefixedCommand(context, "blueprint replace 0 0 0 minecraft:gold_block all");
            var edited = StructureDiskItem.read(player, StructureDiskItem.id(disk));
            test.assertTrue(edited.counts().equals(Map.of(Blocks.GOLD_BLOCK.defaultBlockState(), 2)), "批量替换失败");
            commands.performPrefixedCommand(context, "blueprint load " + name);
            test.assertTrue(original.equals(StructureDiskItem.read(player, StructureDiskItem.id(disk))), "磁盘导入内容不一致");
        } catch (IOException exception) {
            throw new IllegalStateException("蓝图文件命令测试失败", exception);
        }
        test.succeed();
    }

    private static void rollback(GameTestHelper test) {
        var wrong = new CompoundTag();
        wrong.putString("id", "minecraft:chest");
        var stone = new BlueprintBlock(BlockPos.ZERO, Blocks.STONE.defaultBlockState());
        var bad = new BlueprintBlock(BlockPos.ZERO.east(), Blocks.BARREL.defaultBlockState(), Optional.of(wrong), Optional.empty());
        var blueprint = new Blueprint(new BlockPos(2, 1, 1), List.of(stone, bad), List.of(), List.of(), 0);
        var placement = new BlueprintPlacement(test.absolutePos(TARGET), Rotation.NONE, Mirror.NONE);
        try {
            new BlueprintPlan(blueprint, placement).place(test.getLevel());
            test.fail("不匹配的方块实体应阻止提交");
        } catch (IllegalArgumentException expected) {
            test.assertBlockPresent(Blocks.AIR, TARGET);
            test.assertBlockPresent(Blocks.AIR, TARGET.east());
        }
        test.succeed();
    }
}

