package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.blueprint.BlueprintPlan;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/// 确认操作只能使用服务端已预览且与当前磁盘一致的计划。
record PendingPlacement(Identifier dimension, UUID disk, int revision, BlueprintPlan plan) {
    boolean matches(ServerPlayer player) {
        return player.level().dimension().identifier().equals(this.dimension)
            && player.getOffhandItem().is(AnvilBlueprintTest.DISK.get())
            && this.disk.equals(player.getOffhandItem().get(AnvilBlueprintTest.DISK_ID.get()));
    }
}
