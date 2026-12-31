package com.comfyghoster.comfyshud.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// La barra de brújula de arriba de la pantalla (siempre visible): puntos cardinales, los demás jugadores (su cara) y tu
// último punto de muerte (una calavera), cada uno con su distancia. Muestra 180° (90 a cada lado de hacia donde miras).
// Las barras de jefe se bajan un poco para que no se pisen con ella
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class CompassHud {
    private static final ResourceLocation BAR = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "hud_bar");
    private static final ResourceLocation MARKER = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "hud_marker");
    private static final ResourceLocation SKULL = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "hud_skull");
    private static final int HEIGHT = 16;
    // Lo mínimo que mide la brújula al estrecharse, y lo que se separa de los elementos de los lados
    private static final int MIN_WIDTH = 100;
    private static final int GAP = 6;
    private static final float HALF_SPAN = 90.0f;
    private static final int GOLD = 0xE9C46A;
    private static final int TEAL = 0x8FF3E6;

    // Rumbos de Minecraft: 0 = sur, 90 = oeste, 180 = norte, 270 = este
    private static final String[] DIRECTIONS = { "s", "sw", "w", "nw", "n", "ne", "e", "se" };

    private record Marker(float rel, double distance, AbstractClientPlayer player) {
    }

    private CompassHud() {
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "compass"), CompassHud::render);
    }

    private static boolean visible() {
        Minecraft mc = Minecraft.getInstance();
        return Config.SHOW_COMPASS_HUD.get() && mc.player != null && !mc.options.hideGui;
    }

    // Prioridad mínima: si otro mod cancela las barras de jefe, aquí ni llegamos (y no se descuadra el dibujo)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void beforeBossBars(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.BOSS_OVERLAY) && Minecraft.getInstance().player != null) {
            // Las barras de jefe (182 de ancho, centradas; su nombre empieza en la fila 3) van debajo de lo que haya arriba en el centro
            GuiGraphics g = event.getGuiGraphics();
            float under = HudLayout.topOccupied(g, g.guiWidth() / 2.0f - 91, g.guiWidth() / 2.0f + 91);
            g.pose().pushPose();
            g.pose().translate(0.0f, Math.max(HudMargin.top() - 3, under + 6), 0.0f);
            shifted = true;
        }
    }

    private static boolean shifted;

    @SubscribeEvent
    static void afterBossBars(RenderGuiLayerEvent.Post event) {
        if (event.getName().equals(VanillaGuiLayers.BOSS_OVERLAY) && shifted) {
            shifted = false;
            event.getGuiGraphics().pose().popPose();
        }
    }

    private static void render(GuiGraphics g, DeltaTracker deltaTracker) {
        if (!visible()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        Font font = mc.font;
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        int width = Math.min(Config.COMPASS_HUD_WIDTH.get(), g.guiWidth() - 40);
        HudLayout.Box box = HudLayout.locate(g, HudLayout.Element.COMPASS, width, HEIGHT, 1.0f);
        if (!HudLayout.isCustom(HudLayout.Element.COMPASS)) {
            // En su sitio de siempre: que no pise lo que tenga a los lados. Se estrecha y, si ni así cabe, baja
            float middle = g.guiWidth() / 2.0f;
            float room = box.width() / 2.0f;
            float under = 0.0f;
            for (HudLayout.Element element : HudLayout.Element.values()) {
                HudLayout.Box other = element == HudLayout.Element.COMPASS ? null : HudLayout.taken(element);
                if (other != null && other.y() < box.bottom() && other.bottom() > box.y()) {
                    room = Math.min(room, (other.x() + other.width() / 2.0f < middle ? middle - other.right() : other.x() - middle) - GAP);
                    under = Math.max(under, other.bottom());
                }
            }
            if (room >= MIN_WIDTH / 2 * box.scale()) {
                width = Math.min(width, (int) (room * 2.0f / box.scale()));
                box = HudLayout.locate(g, HudLayout.Element.COMPASS, width, HEIGHT, 1.0f);
            } else {
                box = new HudLayout.Box(box.x(), under + GAP, box.width(), box.height(), box.scale());
            }
        }
        HudLayout.begin(g, HudLayout.Element.COMPASS, box);
        int center = width / 2;
        float half = width / 2.0f;
        float yaw = me.getViewYRot(partial);

        RenderSystem.enableBlend();
        g.blitSprite(BAR, center - width / 2, 0, width, HEIGHT);
        g.blitSprite(MARKER, center - 3, 0, 7, 4);

        // Rayitas cada 15° y letras en los puntos cardinales (las intermedias más pequeñas)
        for (int deg = 0; deg < 360; deg += 15) {
            float rel = Mth.wrapDegrees(deg - yaw);
            if (Math.abs(rel) > HALF_SPAN) {
                continue;
            }
            float x = center + rel / HALF_SPAN * half;
            int alpha = edgeAlpha(rel);
            if (alpha < 8) {
                continue;
            }
            if (deg % 45 == 0) {
                String key = DIRECTIONS[deg / 45];
                Component label = Component.translatable("comfyshud.compass." + key);
                boolean main = deg % 90 == 0;
                int color = (alpha << 24) | (key.equals("n") ? TEAL : GOLD);
                PoseStack pose = g.pose();
                pose.pushPose();
                float s = main ? 1.0f : 0.75f;
                pose.translate(x, (main ? 4.0f : 5.0f), 0.0f);
                pose.scale(s, s, 1.0f);
                g.drawString(font, label, -font.width(label) / 2, 0, color, true);
                pose.popPose();
            } else {
                int tick = Math.round(x);
                g.fill(tick, HEIGHT - 5, tick + 1, HEIGHT - 2, ((alpha * 2 / 3) << 24) | GOLD);
            }
        }

        // Jugadores y calavera, de lejos a cerca (los cercanos encima)
        List<Marker> markers = new ArrayList<>();
        for (AbstractClientPlayer other : mc.level.players()) {
            if (other != me && !other.isSpectator() && !other.isInvisibleTo(me)) {
                markers.add(new Marker(relativeYaw(me, other.getX(), other.getZ(), yaw), me.distanceTo(other), other));
            }
        }
        Optional<GlobalPos> death = me.getLastDeathLocation();
        if (death.isPresent() && death.get().dimension() == mc.level.dimension()) {
            GlobalPos pos = death.get();
            double dx = pos.pos().getX() + 0.5 - me.getX();
            double dz = pos.pos().getZ() + 0.5 - me.getZ();
            markers.add(new Marker(relativeYaw(me, pos.pos().getX() + 0.5, pos.pos().getZ() + 0.5, yaw),
                    Math.sqrt(dx * dx + dz * dz), null));
        }
        markers.sort(Comparator.comparingDouble(Marker::distance).reversed());
        for (Marker marker : markers) {
            if (Math.abs(marker.rel()) > HALF_SPAN) {
                continue;
            }
            int alpha = edgeAlpha(marker.rel());
            if (alpha < 8) {
                continue;
            }
            int x = Math.round(center + marker.rel() / HALF_SPAN * half);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha / 255.0f);
            if (marker.player() != null) {
                PlayerFaceRenderer.draw(g, marker.player().getSkin(), x - 4, 4, 8);
            } else {
                g.blitSprite(SKULL, x - 4, 3, 9, 9);
            }
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            // Distancia debajo de la barra, pequeña
            String text = Math.round(marker.distance()) + "m";
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(x, HEIGHT + 1.0f, 0.0f);
            pose.scale(0.75f, 0.75f, 1.0f);
            g.drawString(font, text, -font.width(text) / 2, 0, (alpha << 24) | 0xFFFFFF, true);
            pose.popPose();
        }
        HudLayout.end(g);
    }

    // Ángulo (grados, -180 a 180) entre hacia donde miras y un punto: 0 = justo delante, negativo = a la izquierda
    private static float relativeYaw(LocalPlayer me, double x, double z, float yaw) {
        float target = (float) (Mth.atan2(z - me.getZ(), x - me.getX()) * Mth.RAD_TO_DEG) - 90.0f;
        return Mth.wrapDegrees(target - yaw);
    }

    // Se desvanece al llegar a los extremos de la barra
    private static int edgeAlpha(float rel) {
        float t = Mth.clamp((Math.abs(rel) / HALF_SPAN - 0.7f) / 0.3f, 0.0f, 1.0f);
        return Math.round(255 * (1.0f - t * t * (3.0f - 2.0f * t)));
    }
}
