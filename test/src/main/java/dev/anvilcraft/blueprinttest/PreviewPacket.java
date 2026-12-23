package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.lib.v2.network.packet.IClientboundPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/// 绑定维度、磁盘和放置版本的只读预览，解码前限制条目数。
record PreviewPacket(Identifier dimension, UUID disk, int revision, BlockPos anchor, List<PreviewCell> cells, List<Vec3> entities)
    implements IClientboundPacket {
    static final Type<PreviewPacket> TYPE = new Type<>(AnvilBlueprintTest.id("preview"));
    static final StreamCodec<RegistryFriendlyByteBuf, PreviewPacket> STREAM_CODEC = StreamCodec.composite(
        Identifier.STREAM_CODEC, PreviewPacket::dimension,
        UUIDUtil.STREAM_CODEC, PreviewPacket::disk,
        ByteBufCodecs.VAR_INT, PreviewPacket::revision,
        BlockPos.STREAM_CODEC, PreviewPacket::anchor,
        PreviewCell.STREAM_CODEC.apply(ByteBufCodecs.list(4096)), PreviewPacket::cells,
        Vec3.STREAM_CODEC.apply(ByteBufCodecs.list(4096)), PreviewPacket::entities,
        PreviewPacket::new
    );

    @Override
    public void handleOnClient(Player player) {
        player.setData(AnvilBlueprintTest.PREVIEW, Optional.of(this));
    }

    @Override
    public Type<PreviewPacket> type() {
        return TYPE;
    }
}
