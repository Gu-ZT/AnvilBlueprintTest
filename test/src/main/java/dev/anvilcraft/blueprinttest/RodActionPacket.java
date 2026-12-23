package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/// 绑定投影版本，防止过期确认写入刚移动或旋转后的区域。
record RodActionPacket(Identifier actionId, int revision) implements IServerboundPacket {
    static final Type<RodActionPacket> TYPE = new Type<>(AnvilBlueprintTest.id("rod_action"));
    static final StreamCodec<ByteBuf, RodActionPacket> STREAM_CODEC = StreamCodec.composite(
        Identifier.STREAM_CODEC, RodActionPacket::actionId,
        ByteBufCodecs.VAR_INT, RodActionPacket::revision,
        RodActionPacket::new
    );

    @Override
    public void handleOnServer(Player player) {
        if (player instanceof ServerPlayer server && player.getMainHandItem().is(AnvilBlueprintTest.ROD.get())
            && BlueprintSession.authorized(server)) {
            server.getData(AnvilBlueprintTest.SESSION).act(server, this);
        }
    }

    @Override
    public Type<RodActionPacket> type() {
        return TYPE;
    }
}
