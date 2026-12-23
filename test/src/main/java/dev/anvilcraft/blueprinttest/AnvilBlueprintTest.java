package dev.anvilcraft.blueprinttest;

import dev.anvilcraft.lib.v2.registrum.Registrum;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/// 蓝图库的游戏测试入口，物品注册和玩家交互均由此模组负责。
@Mod(AnvilBlueprintTest.ID)
public final class AnvilBlueprintTest {
    static final String ID = "anvilblueprinttest";

    public AnvilBlueprintTest(IEventBus bus) {
        var registrum = Registrum.create(ID);
        BlueprintGameTests.register(registrum, bus);
    }

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }
}
