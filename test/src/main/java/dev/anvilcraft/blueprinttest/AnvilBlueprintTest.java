package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.lib.v2.network.register.NetworkRegistrar;
import dev.anvilcraft.lib.v2.registrum.Registrum;
import dev.anvilcraft.lib.v2.registrum.util.entry.BlockEntry;
import dev.anvilcraft.lib.v2.registrum.util.entry.ItemEntry;
import dev.anvilcraft.lib.v2.registrum.util.entry.data.AttachmentEntry;
import dev.anvilcraft.lib.v2.registrum.util.entry.data.DataComponentEntry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.Optional;
import java.util.UUID;

/// 蓝图库的游戏测试入口。注册、网络和临时玩家数据均由铁砧库接入。
@Mod(AnvilBlueprintTest.ID)
public final class AnvilBlueprintTest {
    static final String ID = "anvilblueprinttest";
    private static final Registrum REGISTRUM = Registrum.create(ID).defaultCreativeTab(CreativeModeTabs.TOOLS_AND_UTILITIES);
    static final DataComponentEntry<UUID> DISK_ID = REGISTRUM.<UUID>dataComponent("disk_id")
        .persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC).register();
    static final ItemEntry<StructureDiskItem> DISK = REGISTRUM.item("structure_disk", StructureDiskItem::new).register();
    static final ItemEntry<BuildingRodItem> ROD = REGISTRUM.item("building_rod", BuildingRodItem::new).register();
    static final BlockEntry<MarkerBlock> MARKER = REGISTRUM.block("marker", MarkerBlock::new).simpleItem().register();
    static final AttachmentEntry<BlueprintSession> SESSION = REGISTRUM.attachment("session", BlueprintSession::new).register();
    static final AttachmentEntry<Optional<PreviewPacket>> PREVIEW = REGISTRUM
        .<Optional<PreviewPacket>>attachment("preview", Optional::empty).register();

    /// 注册蓝图测试模组的 GameTest 与网络负载。
    ///
    /// @param bus 模组事件总线
    public AnvilBlueprintTest(IEventBus bus) {
        BlueprintGameTests.register(REGISTRUM, bus);
        bus.addListener((RegisterPayloadHandlersEvent event) -> NetworkRegistrar.register(event.registrar("1"), ID));
    }

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }
}
