package dev.anvilcraft.blueprinttest;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

class BlueprintNetworkTest {
    @Test
    void previewAndInputRoundTrip() {
        var cell = new PreviewCell(new BlockPos(20, 70, -8), AnvilBlueprintTest.MARKER.get().defaultBlockState(), true);
        var packet = new PreviewPacket(Identifier.withDefaultNamespace("overworld"), UUID.randomUUID(), 9,
            cell.pos(), List.of(cell), List.of(Vec3.atCenterOf(cell.pos().above())));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            PreviewPacket.STREAM_CODEC.encode(buffer, packet);
            Assertions.assertEquals(packet, PreviewPacket.STREAM_CODEC.decode(buffer));
            for (var action : RodActionRegistry.all()) {
                var request = new RodActionPacket(action.id(), packet.revision());
                RodActionPacket.STREAM_CODEC.encode(buffer, request);
                Assertions.assertEquals(request, RodActionPacket.STREAM_CODEC.decode(buffer));
            }
            Assertions.assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test
    void unknownActionIdRoundTripIsStable() {
        var request = new RodActionPacket(Identifier.fromNamespaceAndPath("example", "rod_action/future"), 12);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            RodActionPacket.STREAM_CODEC.encode(buffer, request);
            Assertions.assertEquals(request, RodActionPacket.STREAM_CODEC.decode(buffer));
            Assertions.assertNull(RodActionRegistry.get(request.actionId()));
        } finally {
            buffer.release();
        }
    }
}
