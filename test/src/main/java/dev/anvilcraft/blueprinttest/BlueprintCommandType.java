package dev.anvilcraft.blueprinttest;

import java.util.Objects;

/// 可扩展的蓝图命令定义。
final class BlueprintCommandType {
    private final String name;
    private final BlueprintCommandHandler handler;

    BlueprintCommandType(String name, BlueprintCommandHandler handler) {
        this.name = Objects.requireNonNull(name, "name");
        this.handler = Objects.requireNonNull(handler, "handler");
    }

    String name() {
        return this.name;
    }

    int execute(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context)
        throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return this.handler.execute(context);
    }
}
