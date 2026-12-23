package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.blueprint.BlueprintFiles;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

record BlueprintCommandTarget(CommandSourceStack source, ServerPlayer player, ItemStack disk, BlueprintFiles files) {
}
