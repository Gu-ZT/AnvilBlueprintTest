package dev.anvilcraft.blueprinttest;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;

@FunctionalInterface
interface BlueprintCommandHandler {
    int execute(CommandContext<CommandSourceStack> context) throws CommandSyntaxException;
}
