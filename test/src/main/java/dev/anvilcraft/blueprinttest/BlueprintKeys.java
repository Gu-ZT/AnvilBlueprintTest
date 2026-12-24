package dev.anvilcraft.blueprinttest;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.Map;

/// 仅在手持建筑杖时消费蓝图动作，按键可在控制设置中修改。
@EventBusSubscriber(modid = AnvilBlueprintTest.ID, value = Dist.CLIENT)
public final class BlueprintKeys {
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(AnvilBlueprintTest.id("blueprint"));
    private static final Map<RodActionType, KeyMapping> KEYS = Map.of(
        RodActionRegistry.ROTATE, key("rotate", InputConstants.KEY_R),
        RodActionRegistry.MIRROR, key("mirror", InputConstants.KEY_M),
        RodActionRegistry.CONFIRM, key("confirm", InputConstants.KEY_RETURN),
        RodActionRegistry.CANCEL, key("cancel", InputConstants.KEY_X),
        RodActionRegistry.UNDO, key("undo", InputConstants.KEY_U)
    );

    private BlueprintKeys() {
    }

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.anvilblueprinttest." + name, InputConstants.Type.KEYBOARD, code, CATEGORY);
    }

    /// 注册蓝图操作按键分类与默认按键绑定。
    ///
    /// @param event 按键映射注册事件
    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        KEYS.values().forEach(event::register);
    }

    /// 在客户端刻末尾轮询蓝图按键并向服务端发送操作请求。
    ///
    /// @param event 客户端后置刻事件
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        var player = client.player;
        KEYS.forEach((action, key) -> {
            while (key.consumeClick()) {
                if (player == null || client.gui.screen() != null || !player.getMainHandItem().is(AnvilBlueprintTest.ROD.get())) {
                    continue;
                }
                var preview = player.getData(AnvilBlueprintTest.PREVIEW);
                if (!action.requiresPending() || preview.isPresent()) {
                    int revision = preview.map(PreviewPacket::revision).orElse(0);
                    ClientPacketDistributor.sendToServer(new RodActionPacket(action.id(), revision));
                }
            }
        });
    }
}
