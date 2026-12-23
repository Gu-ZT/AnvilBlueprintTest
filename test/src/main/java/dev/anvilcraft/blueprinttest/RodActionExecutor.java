package dev.anvilcraft.blueprinttest;

import net.minecraft.server.level.ServerPlayer;

@FunctionalInterface
interface RodActionExecutor {
    void execute(BlueprintSession session, ServerPlayer player, RodActionPacket packet);
}
