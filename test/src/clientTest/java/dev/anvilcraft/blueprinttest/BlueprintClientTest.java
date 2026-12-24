package dev.anvilcraft.blueprinttest;

import com.mojang.logging.LogUtils;
import dev.anvilcraft.blueprint.Blueprint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Objects;
import java.util.Queue;
import java.util.UUID;

/// 在真实客户端和集成服务器中执行蓝图命令、选区、预览、旋转、放置和撤销流程。
@Mod(value = AnvilBlueprintTest.ID, dist = Dist.CLIENT)
public final class BlueprintClientTest {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final String world = "Blueprint-" + UUID.randomUUID();
    private final String exportFile = "client-command-" + UUID.randomUUID() + ".nbt";
    private final Queue<BlueprintClientStep> steps = new ArrayDeque<>();
    private BlockPos origin = BlockPos.ZERO;
    private BlockPos source = BlockPos.ZERO;
    private BlockPos target = BlockPos.ZERO;
    private Blueprint original;
    private int diskSlot = -1;
    private int rodSlot = -1;
    private int ticks;
    private int rotationRevision;

    /// 启用客户端集成测试属性时注册客户端刻监听。
    public BlueprintClientTest() {
        if (Boolean.getBoolean("anvilblueprinttest.clientTest")) {
            NeoForge.EVENT_BUS.addListener(this::tick);
        }
    }

    private void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (this.steps.isEmpty()) {
            if (!client.isRunning() || client.gui.overlay() != null || !client.isGameLoadFinished()) {
                return;
            }
            this.plan(client);
        }
        var step = this.steps.element();
        if (this.ticks++ == 0) {
            LOGGER.info("[BlueprintTest] 开始：{}", step.name());
            step.action().run();
        } else if (this.ticks >= 4 && step.complete().getAsBoolean()) {
            LOGGER.info("[BlueprintTest] 通过：{}", step.name());
            this.steps.remove();
            this.ticks = 0;
            if (this.steps.isEmpty()) {
                LOGGER.info("BLUEPRINT_CLIENT_TEST_PASS {}", this.world);
                client.stop();
            }
        } else if (this.ticks > 900) {
            LOGGER.error("[BlueprintTest] 超时：{}，位置：{}，预览：{}", step.name(), this.playerPosition(), this.previewRevision());
            client.stop();
        }
    }

    private void plan(Minecraft client) {
        this.step("创建独立超平坦世界", () -> {
            client.options.pauseOnLostFocus = false;
            var difficulty = new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false);
            var settings = new LevelSettings(this.world, GameType.CREATIVE, difficulty, true, WorldDataConfiguration.DEFAULT);
            client.createWorldOpenFlows().createFreshLevel(this.world, settings, new WorldOptions(26, false, false),
                registries -> registries.lookupOrThrow(Registries.WORLD_PRESET)
                    .getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
        }, this::inWorld);
        this.step("获取蓝图测试物品", () -> command("function anvilblueprinttest:kit"), () -> {
            this.diskSlot = findItem(AnvilBlueprintTest.DISK.get());
            this.rodSlot = findItem(AnvilBlueprintTest.ROD.get());
            return this.diskSlot >= 0 && this.rodSlot >= 0;
        });
        this.step("搭建带实体的源结构", () -> {
            this.origin = player().blockPosition();
            this.source = this.origin.offset(4, 0, 4);
            this.target = this.origin.offset(-4, 0, 4);
            command(setBlock(this.source, "minecraft:stone"));
            command(setBlock(this.source.east(), "minecraft:stone"));
            command(setBlock(this.source.above(), "anvilblueprinttest:marker[facing=north]"));
            command("summon minecraft:armor_stand " + center(this.source));
            command(setBlock(this.target, "minecraft:stone"));
        }, () -> player().level().getBlockState(this.source).is(Blocks.STONE)
            && player().level().getBlockState(this.source.east()).is(Blocks.STONE)
            && player().level().getBlockState(this.source.above()).is(AnvilBlueprintTest.MARKER.get()));
        this.step("通过铁砧库选区写入磁盘", () -> {
            use(this.diskSlot, this.source);
            use(this.diskSlot, this.source.east().above());
        }, this::writtenDiskInMainHand);
        this.step("将磁盘切换到副手", () -> command("item replace entity @s weapon.offhand from entity @s hotbar." + this.diskSlot),
            this::writtenDiskInOffhand);
        this.step("执行蓝图 info 命令", () -> command("blueprint info"), this::writtenDiskInOffhand);
        this.step("执行蓝图 save 命令", () -> command("blueprint save " + this.exportFile), this::exportedFileExists);
        this.step("执行批量替换命令", () -> command("blueprint replace 0 0 0 minecraft:gold_block all"), this::hasGoldReplacement);
        this.step("执行蓝图 load 命令", () -> command("blueprint load " + this.exportFile), this::restoredOriginal);
        this.step("准备建筑杖", () -> command("item replace entity @s weapon.mainhand with anvilblueprinttest:building_rod"),
            () -> player().getMainHandItem().is(AnvilBlueprintTest.ROD.get()));
        this.step("创建服务端预览", () -> useRod(this.target), () -> this.previewRevision() > 0);
        this.step("通过网络注册表旋转预览", () -> {
            this.rotationRevision = this.previewRevision();
            sendAction(RodActionRegistry.ROTATE, this.rotationRevision);
        }, () -> this.previewRevision() > this.rotationRevision);
        this.step("确认放置蓝图", () -> sendAction(RodActionRegistry.CONFIRM, this.previewRevision()),
            () -> this.hasPlacedMarker() && this.hasPlacedEntity());
        this.step("通过网络动作撤销放置", () -> sendAction(RodActionRegistry.UNDO, 0),
            () -> !this.hasPlacedMarker() && !this.hasPlacedEntity());
    }

    private void step(String name, Runnable action, java.util.function.BooleanSupplier complete) {
        this.steps.add(new BlueprintClientStep(name, action, complete));
    }

    private static LocalPlayer player() {
        return Objects.requireNonNull(Minecraft.getInstance().player);
    }

    private static MultiPlayerGameMode gameMode() {
        return Objects.requireNonNull(Minecraft.getInstance().gameMode);
    }

    private static MinecraftServer server() {
        return Objects.requireNonNull(Minecraft.getInstance().getSingleplayerServer());
    }

    private static ServerPlayer serverPlayer() {
        return Objects.requireNonNull(server().getPlayerList().getPlayer(player().getUUID()));
    }

    private boolean inWorld() {
        var client = Minecraft.getInstance();
        return client.hasSingleplayerServer() && client.player != null && client.level != null && client.gameMode != null
            && client.gui.screen() == null && player().isCreative() && player().onGround();
    }

    private static void command(String text) {
        player().connection.sendCommand(text);
    }

    private static void use(int slot, BlockPos pos) {
        player().getInventory().setSelectedSlot(slot);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos.above()), Direction.UP, pos, false);
        gameMode().useItemOn(player(), InteractionHand.MAIN_HAND, hit);
    }

    private static void useRod(BlockPos pos) {
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos.above()), Direction.UP, pos, false);
        gameMode().useItemOn(player(), InteractionHand.MAIN_HAND, hit);
    }

    private static void sendAction(RodActionType action, int revision) {
        ClientPacketDistributor.sendToServer(new RodActionPacket(action.id(), revision));
    }

    private static int findItem(Item item) {
        var inventory = player().getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).is(item)) {
                return slot;
            }
        }
        return -1;
    }

    private boolean writtenDiskInMainHand() {
        var disk = serverPlayer().getMainHandItem();
        if (!disk.is(AnvilBlueprintTest.DISK.get()) || !disk.has(AnvilBlueprintTest.DISK_ID.get())) {
            return false;
        }
        if (this.original == null) {
            this.original = this.read(disk);
        }
        return this.original != null;
    }

    private boolean writtenDiskInOffhand() {
        var disk = serverPlayer().getOffhandItem();
        return disk.is(AnvilBlueprintTest.DISK.get()) && disk.has(AnvilBlueprintTest.DISK_ID.get());
    }

    private boolean exportedFileExists() {
        return this.exportedFile().toFile().isFile();
    }

    private boolean hasGoldReplacement() {
        var blueprint = this.read(serverPlayer().getOffhandItem());
        return blueprint != null && blueprint.counts().getOrDefault(Blocks.GOLD_BLOCK.defaultBlockState(), 0) >= 2;
    }

    private boolean restoredOriginal() {
        var blueprint = this.read(serverPlayer().getOffhandItem());
        return blueprint != null && blueprint.equals(this.original);
    }

    private boolean hasPlacedMarker() {
        var level = player().level();
        for (int x = this.target.getX() - 3; x <= this.target.getX() + 3; x++) {
            for (int y = this.target.getY(); y <= this.target.getY() + 4; y++) {
                for (int z = this.target.getZ() - 3; z <= this.target.getZ() + 3; z++) {
                    if (level.getBlockState(new BlockPos(x, y, z)).is(AnvilBlueprintTest.MARKER.get())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean hasPlacedEntity() {
        var bounds = new AABB(this.target.getX() - 3, this.target.getY(), this.target.getZ() - 3,
            this.target.getX() + 4, this.target.getY() + 5, this.target.getZ() + 4);
        return !player().level().getEntitiesOfClass(ArmorStand.class, bounds).isEmpty();
    }

    private int previewRevision() {
        return player().getData(AnvilBlueprintTest.PREVIEW).map(PreviewPacket::revision).orElse(0);
    }

    private Blueprint read(ItemStack disk) {
        try {
            return StructureDiskItem.read(serverPlayer(), StructureDiskItem.id(disk));
        } catch (IOException | IllegalArgumentException exception) {
            LOGGER.error("读取客户端测试蓝图失败", exception);
            return null;
        }
    }

    private Path exportedFile() {
        return server().getWorldPath(LevelResource.ROOT).resolve("blueprints").resolve(this.exportFile);
    }

    private static String setBlock(BlockPos pos, String block) {
        return "setblock " + pos(pos) + " " + block;
    }

    private static String center(BlockPos pos) {
        return (pos.getX() + 0.5) + " " + (pos.getY() + 1.0) + " " + (pos.getZ() + 0.5);
    }

    private static String pos(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private String playerPosition() {
        return Minecraft.getInstance().player == null ? "<none>" : player().blockPosition().toShortString();
    }
}
