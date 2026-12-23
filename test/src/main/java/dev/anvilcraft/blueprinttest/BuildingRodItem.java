package dev.anvilcraft.blueprinttest;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

/// 锚点由原版受距离限制的点击给出，按键包只传操作，不接受任意目标坐标。
final class BuildingRodItem extends Item {
    BuildingRodItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (context.getHand() != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (context.getPlayer() instanceof ServerPlayer player && BlueprintSession.authorized(player)) {
            var session = player.getData(AnvilBlueprintTest.SESSION);
            if (context.isSecondaryUseActive()) {
                session.cancel();
                BlueprintFeedback.send(player, "cancelled", 0, 0, true);
            } else {
                session.preview(player, context.getClickedPos().relative(context.getClickedFace()));
            }
        }
        return InteractionResult.SUCCESS;
    }
}
