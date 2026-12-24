package dev.anvilcraft.blueprinttest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/// 青色为可放置格，红色为障碍，紫色为实体，金色标出锚点与标记方块正面。
@EventBusSubscriber(modid = AnvilBlueprintTest.ID, value = Dist.CLIENT)
public final class BlueprintRenderer {
    private static final ContextKey<List<PreviewOutline>> SHAPES = new ContextKey<>(AnvilBlueprintTest.id("shapes"));
    private static final VoxelShape CROSS = Shapes.box(-0.125, -0.125, -0.125, 0.125, 0.125, 0.125);
    private static final VoxelShape ENTITY = Shapes.box(-0.25, 0, -0.25, 0.25, 0.75, 0.25);
    private static @Nullable PreviewPacket last;
    private static List<PreviewOutline> outlines = List.of();

    private BlueprintRenderer() {
    }

    private static @Nullable PreviewPacket visible() {
        var player = Minecraft.getInstance().player;
        if (player == null || !player.getMainHandItem().is(AnvilBlueprintTest.ROD.get())) {
            return null;
        }
        var packet = player.getData(AnvilBlueprintTest.PREVIEW).orElse(null);
        if (packet == null || !packet.dimension().equals(player.level().dimension().identifier())
            || !packet.disk().equals(player.getOffhandItem().get(AnvilBlueprintTest.DISK_ID.get()))) {
            return null;
        }
        return packet;
    }

    /// 提取当前可见蓝图预览的轮廓形状并写入渲染状态。
    ///
    /// @param event 世界渲染状态提取事件
    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event) {
        var packet = visible();
        if (packet != last) {
            last = packet;
            outlines = packet == null ? List.of() : shapes(event, packet);
        }
        event.getRenderState().setRenderData(SHAPES, outlines);
    }

    private static List<PreviewOutline> shapes(ExtractLevelRenderStateEvent event, PreviewPacket packet) {
        var result = new ArrayList<PreviewOutline>();
        result.add(new PreviewOutline(Vec3.atCenterOf(packet.anchor()), CROSS, 0xFFFFC44D));
        for (var cell : packet.cells()) {
            var shape = cell.state().getShape(event.getLevel(), cell.pos());
            var pos = Vec3.atLowerCornerOf(cell.pos());
            int color = cell.blocked() ? 0xFFFF4949 : 0xFF41E6E2;
            result.add(new PreviewOutline(pos, shape.isEmpty() ? Shapes.block() : shape, color));
            if (cell.state().is(AnvilBlueprintTest.MARKER.get())) {
                var face = cell.state().getValue(MarkerBlock.FACING);
                result.add(new PreviewOutline(Vec3.atCenterOf(cell.pos()).relative(face, 0.5), CROSS, 0xFFFFC44D));
            }
        }
        packet.entities().forEach(pos -> result.add(new PreviewOutline(pos, ENTITY, 0xFFCB80FF)));
        return List.copyOf(result);
    }

    /// 将提取出的蓝图预览轮廓提交到自定义几何渲染队列。
    ///
    /// @param event 自定义几何提交事件
    @SubscribeEvent
    public static void submit(SubmitCustomGeometryEvent event) {
        var state = event.getLevelRenderState();
        var shapes = state.getRenderData(SHAPES);
        if (shapes == null || shapes.isEmpty()) {
            return;
        }
        var poses = event.getPoseStack();
        for (var outline : shapes) {
            poses.pushPose();
            try {
                var relative = outline.position().subtract(state.cameraRenderState.pos);
                poses.translate(relative.x, relative.y, relative.z);
                event.getSubmitNodeCollector().submitShapeOutline(poses, outline.shape(), RenderTypes.lines(), outline.color(), 2f, true);
            } finally {
                poses.popPose();
            }
        }
    }
}
