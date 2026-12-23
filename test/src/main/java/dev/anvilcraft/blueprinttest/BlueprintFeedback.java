package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.lib.v2.rpc.RPC;
import dev.anvilcraft.lib.v2.rpc.RemoteCallable;
import dev.anvilcraft.lib.v2.rpc.RpcTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/// 服务端通过铁砧库 RPC 通知当前玩家操作结果和投影生命周期。
public final class BlueprintFeedback {
    private BlueprintFeedback() {
    }

    static void send(ServerPlayer player, String status, int blocks, int entities, boolean clear) {
        RPC.call(RpcTarget.player(player), BlueprintFeedback::display, status, blocks, entities, clear);
    }

    static void error(ServerPlayer player, Exception exception) {
        player.sendSystemMessage(Component.literal(String.valueOf(exception.getMessage())));
    }

    @RemoteCallable(validator = ClientboundValidator.class)
    public static void display(String status, int blocks, int entities, boolean clear) {
        var client = Minecraft.getInstance();
        if (client.player != null && clear) {
            client.player.removeData(AnvilBlueprintTest.PREVIEW);
        }
        client.gui.hud.setOverlayMessage(Component.translatable("message.anvilblueprinttest." + status, blocks, entities), false);
    }
}
