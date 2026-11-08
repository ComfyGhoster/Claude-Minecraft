package com.comfyghoster.comfystales.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

// Las raíces enredadas en los pies de los enraizados (Raíces del Elfo): unas cuantas raíces alrededor que salen del suelo
// y se curvan hacia las piernas. Crecen al empezar y se hunden al terminar. El servidor avisa a quien ve a la criatura
// (RacePayloads.Rooted) con cuánto dura. La textura es la corteza del abeto de Minecraft.
public final class RootsRenderer {
    private static final ResourceLocation BARK = ResourceLocation.withDefaultNamespace("textures/block/spruce_log.png");
    private static final int GROW_TICKS = 5;
    private static final int SINK_TICKS = 6;

    // Entidad -> {tick en que empezó, tick en que acaba} (ticks propios del cliente)
    private static final Map<Integer, int[]> ROOTED = new HashMap<>();
    private static int clientTicks;
    private static ModelPart root;

    private RootsRenderer() {
    }

    public static void onRooted(int entityId, int ticks) {
        ROOTED.put(entityId, new int[] {clientTicks, clientTicks + ticks});
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().isPaused()) {
            return;
        }
        clientTicks++;
        ROOTED.values().removeIf(times -> clientTicks > times[1]);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ROOTED.clear();
    }

    // Una raíz: un trozo tumbado en el suelo hacia fuera y tres que suben curvándose hacia dentro, cada vez más finos.
    // Medidas en píxeles con la Y hacia abajo; "dentro" (hacia la criatura) es -Z
    private static ModelPart root() {
        if (root == null) {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition base = mesh.getRoot().addOrReplaceChild("ground", CubeListBuilder.create().texOffs(0, 0)
                    .addBox(-1.0f, -1.0f, 0.0f, 2, 1, 4), PartPose.offset(0.0f, 0.0f, 0.5f));
            PartDefinition first = base.addOrReplaceChild("first", CubeListBuilder.create().texOffs(0, 5)
                    .addBox(-1.0f, -5.0f, -1.0f, 2, 5, 2), PartPose.offsetAndRotation(0.0f, 0.0f, 0.5f, 0.35f, 0.0f, 0.0f));
            PartDefinition second = first.addOrReplaceChild("second", CubeListBuilder.create().texOffs(8, 5)
                    .addBox(-0.75f, -4.0f, -0.75f, 1.5f, 4, 1.5f), PartPose.offsetAndRotation(0.0f, -5.0f, 0.0f, 0.45f, 0.0f, 0.0f));
            second.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(8, 11)
                    .addBox(-0.5f, -3.0f, -0.5f, 1, 3, 1), PartPose.offsetAndRotation(0.0f, -4.0f, 0.0f, 0.55f, 0.0f, 0.0f));
            root = LayerDefinition.create(mesh, 16, 16).bakeRoot();
        }
        return root;
    }

    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity entity = event.getEntity();
        int[] times = ROOTED.get(entity.getId());
        if (times == null || entity.isInvisible()) {
            return;
        }
        float partial = event.getPartialTick();
        float elapsed = clientTicks - times[0] + partial;
        float left = times[1] - clientTicks - partial;
        float grow = Mth.clamp(Math.min(elapsed / GROW_TICKS, left / SINK_TICKS), 0.0f, 1.0f);
        if (grow <= 0.0f) {
            return;
        }
        float width = entity.getBbWidth();
        float radius = width * 0.5f + 0.1f;
        float size = Mth.clamp(width / 0.6f, 0.8f, 2.5f);
        int count = width > 1.5f ? 8 : 6;
        PoseStack pose = event.getPoseStack();
        VertexConsumer consumer = event.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(BARK));
        ModelPart model = root();
        for (int i = 0; i < count; i++) {
            pose.pushPose();
            // Repartidas alrededor (con un poco de desorden), hacia fuera hasta el borde de la criatura
            pose.mulPose(Axis.YP.rotationDegrees(i * 360.0f / count + (i * 37 % 20)));
            pose.translate(0.0f, 0.0f, radius);
            // A medidas de modelo (Y hacia abajo); crecen desde el suelo
            pose.mulPose(Axis.ZP.rotationDegrees(180.0f));
            pose.scale(size, size * grow, size);
            model.render(pose, consumer, event.getPackedLight(), OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }
}
