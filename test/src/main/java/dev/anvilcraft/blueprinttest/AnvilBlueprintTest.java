package dev.anvilcraft.blueprinttest;

import net.minecraft.resources.Identifier;
import net.neoforged.fml.common.Mod;

/// 蓝图库的游戏测试入口，物品注册和玩家交互均由此模组负责。
@Mod(AnvilBlueprintTest.ID)
public final class AnvilBlueprintTest {
    static final String ID = "anvilblueprinttest";

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }
}
