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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;

/// 使用副手磁盘和当前存档中的交换目录，不从客户端接受蓝图字节或任意文件路径。
@EventBusSubscriber(modid = AnvilBlueprintTest.ID)
public enum BlueprintCommand {
    LOAD,
    SAVE,
    INFO,
    REPLACE,
    REPLACE_ALL;

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var block = Commands.argument("block", BlockStateArgument.block())
            .executes(REPLACE::execute).then(Commands.literal("all").executes(REPLACE_ALL::execute));
        var coordinate = IntegerArgument.integer(0, Blueprint.MAX_AXIS - 1);
        var pos = Commands.argument("x", coordinate).then(Commands.argument("y", coordinate)
            .then(Commands.argument("z", coordinate).then(block)));
        event.getDispatcher().register(Commands.literal("blueprint")
            .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
            .then(Commands.literal("info").executes(INFO::execute))
            .then(Commands.literal("load").then(Commands.argument("file", StringArgument.string()).executes(LOAD::execute)))
            .then(Commands.literal("save").then(Commands.argument("file", StringArgument.string()).executes(SAVE::execute)))
            .then(Commands.literal("replace").then(pos)));
    }

    private int execute(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        var player = source.getPlayerOrException();
        var disk = player.getOffhandItem();
        if (!player.isCreative() || !disk.is(AnvilBlueprintTest.DISK.get())) {
            source.sendFailure(Component.translatable("message.anvilblueprinttest.disk_required"));
            return 0;
        }
        try {
            var files = StructureDiskItem.exchange(player);
            if (this == LOAD) {
                StructureDiskItem.save(player, disk, files.read(StringArgument.getString(context, "file")));
                return 1;
            }
            var blueprint = StructureDiskItem.read(player, StructureDiskItem.id(disk));
            switch (this) {
                case SAVE -> {
                    var name = StringArgument.getString(context, "file");
                    files.write(name, blueprint);
                    source.sendSuccess(() -> Component.translatable("message.anvilblueprinttest.exported", name), false);
                }
                case INFO -> describe(source, blueprint);
                case REPLACE, REPLACE_ALL -> {
                    var selected = new BlockPos(IntegerArgument.getInteger(context, "x"),
                        IntegerArgument.getInteger(context, "y"), IntegerArgument.getInteger(context, "z"));
                    var state = BlockStateArgument.getBlock(context, "block").getState();
                    StructureDiskItem.save(player, disk, blueprint.replace(selected, state, this == REPLACE_ALL));
                }
                default -> throw new IllegalStateException("未知的蓝图操作：" + this);
            }
            return 1;
        } catch (FileAlreadyExistsException exists) {
            source.sendFailure(Component.translatable("message.anvilblueprinttest.exists"));
        } catch (IOException | IllegalArgumentException exception) {
            source.sendFailure(Component.literal(String.valueOf(exception.getMessage())));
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
}
