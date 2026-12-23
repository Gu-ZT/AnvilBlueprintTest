package dev.anvilcraft.blueprinttest;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/// 只有位置、外观和遮挡标记可以离开服务端。
record PreviewCell(BlockPos pos, BlockState state, boolean blocked) {
    static final StreamCodec<RegistryFriendlyByteBuf, PreviewCell> STREAM_CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, PreviewCell::pos,
        Block.BLOCK_STATE_REGISTRY_STREAM_CODEC, PreviewCell::state,
        ByteBufCodecs.BOOL, PreviewCell::blocked,
        PreviewCell::new
    );
}
