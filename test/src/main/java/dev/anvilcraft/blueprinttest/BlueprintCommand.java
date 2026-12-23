package dev.anvilcraft.blueprinttest;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.anvilcraft.blueprint.Blueprint;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;

/// 使用副手磁盘和当前存档中的交换目录，不从客户端接受蓝图字节或任意文件路径。
@EventBusSubscriber(modid = AnvilBlueprintTest.ID)
public final class BlueprintCommand {
    private BlueprintCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var block = Commands.argument("block", BlockStateArgument.block())
            .executes(BlueprintCommandRegistry.REPLACE::execute)
            .then(Commands.literal("all").executes(BlueprintCommandRegistry.REPLACE_ALL::execute));
        var coordinate = IntegerArgument.integer(0, Blueprint.MAX_AXIS - 1);
        var pos = Commands.argument("x", coordinate).then(Commands.argument("y", coordinate)
            .then(Commands.argument("z", coordinate).then(block)));
        event.getDispatcher().register(Commands.literal("blueprint")
            .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
            .then(Commands.literal("info").executes(BlueprintCommandRegistry.INFO::execute))
            .then(Commands.literal("load")
                .then(Commands.argument("file", StringArgument.string()).executes(BlueprintCommandRegistry.LOAD::execute)))
            .then(Commands.literal("save")
                .then(Commands.argument("file", StringArgument.string()).executes(BlueprintCommandRegistry.SAVE::execute)))
            .then(Commands.literal("replace").then(pos)));
    }

    static int load(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var target = target(context);
        if (target == null) {
            return 0;
        }
        try {
            var file = StringArgument.getString(context, "file");
            StructureDiskItem.save(target.player(), target.disk(), target.files().read(file));
            return 1;
        } catch (FileAlreadyExistsException exists) {
            target.source().sendFailure(Component.translatable("message.anvilblueprinttest.exists"));
        } catch (IOException | IllegalArgumentException exception) {
            sendFailure(target.source(), exception);
        }
        return 0;
    }

    static int save(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var target = target(context);
        if (target == null) {
            return 0;
        }
        try {
            var blueprint = StructureDiskItem.read(target.player(), StructureDiskItem.id(target.disk()));
            var name = StringArgument.getString(context, "file");
            target.files().write(name, blueprint);
            target.source().sendSuccess(() -> Component.translatable("message.anvilblueprinttest.exported", name), false);
            return 1;
        } catch (FileAlreadyExistsException exists) {
            target.source().sendFailure(Component.translatable("message.anvilblueprinttest.exists"));
        } catch (IOException | IllegalArgumentException exception) {
            sendFailure(target.source(), exception);
        }
        return 0;
    }

    static int info(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var target = target(context);
        if (target == null) {
            return 0;
        }
        try {
            var blueprint = StructureDiskItem.read(target.player(), StructureDiskItem.id(target.disk()));
            describe(target.source(), blueprint);
            return 1;
        } catch (IOException | IllegalArgumentException exception) {
            sendFailure(target.source(), exception);
        }
        return 0;
    }

    static int replace(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return replace(context, false);
    }

    static int replaceAll(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return replace(context, true);
    }

    private static int replace(CommandContext<CommandSourceStack> context, boolean all) throws CommandSyntaxException {
        var target = target(context);
        if (target == null) {
            return 0;
        }
        try {
            var blueprint = StructureDiskItem.read(target.player(), StructureDiskItem.id(target.disk()));
            var selected = new BlockPos(IntegerArgument.getInteger(context, "x"),
                IntegerArgument.getInteger(context, "y"), IntegerArgument.getInteger(context, "z"));
            var state = BlockStateArgument.getBlock(context, "block").getState();
            StructureDiskItem.save(target.player(), target.disk(), blueprint.replace(selected, state, all));
            return 1;
        } catch (IOException | IllegalArgumentException exception) {
            sendFailure(target.source(), exception);
        }
        return 0;
    }

    private static void describe(CommandSourceStack source, Blueprint blueprint) {
        var counts = blueprint.counts();
        source.sendSuccess(() -> Component.translatable("message.anvilblueprinttest.info", blueprint.size().toShortString(),
            blueprint.blocks().size(), blueprint.entities().size(), blueprint.ticks().size(), counts.size()), false);
        counts.entrySet().stream().limit(12).forEach(entry -> source.sendSuccess(() -> Component.literal(
            entry.getValue() + " × " + entry.getKey()), false));
    }

    private static void sendFailure(CommandSourceStack source, Exception exception) {
        source.sendFailure(Component.literal(String.valueOf(exception.getMessage())));
    }

    private static BlueprintCommandTarget target(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        var player = source.getPlayerOrException();
        var disk = player.getOffhandItem();
        if (!player.isCreative() || !disk.is(AnvilBlueprintTest.DISK.get())) {
            source.sendFailure(Component.translatable("message.anvilblueprinttest.disk_required"));
            return null;
        }
        return new BlueprintCommandTarget(source, player, disk, StructureDiskItem.exchange(player));
    }
}
