package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyscore.api.client.ScreenVignette;
import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// EL AIRE BAJO EL AGUA, sin ningún indicador: se SIENTE. Cuanto menos queda, más se cierra una viñeta negra hacia el centro; pasada la mitad la cámara empieza
// a temblar, y el corazón se acelera (Heartbeat). Al sacar la cabeza, todo se va en un momento. Con la opción apagada vuelven las burbujas de Minecraft
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class LowAir {
    // La parte de aire gastada a la que empieza la viñeta, y a la que empieza el temblor
    private static final float DARK_FROM = 0.15f;
    private static final float SHAKE_FROM = 0.5f;
    private static final float MAX_DEGREES = 0.9f;

    // Lo que se ve (va detrás de lo que falta de verdad, para que no salte)
    private static float shown;
    private static long lastNanos;

    private LowAir() {
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        // (debajo de todo el HUD, como la viñeta roja)
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "low_air"), LowAir::render);
    }

    private static boolean enabled() {
        return Config.SPEC.isLoaded() && Config.LOW_AIR_EFFECTS.get();
    }

    // El aire gastado, de 0 (lleno) a 1 (ahogándose). Con la cabeza fuera se respira: 0
    private static float spent() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !enabled() || !player.isAlive() || player.isCreative() || player.isSpectator() || !player.isEyeInFluid(FluidTags.WATER)) {
            return 0.0f;
        }
        return 1.0f - Mth.clamp(player.getAirSupply() / (float) Math.max(1, player.getMaxAirSupply()), 0.0f, 1.0f);
    }

    private static float from(float start) {
        return Mth.clamp((shown - start) / (1.0f - start), 0.0f, 1.0f);
    }

    // Cuánto peligro hay por falta de aire (Heartbeat): desde la mitad
    static float danger() {
        float t = from(SHAKE_FROM);
        return t * t * (3.0f - 2.0f * t);
    }

    @SubscribeEvent
    static void hideBubbles(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.AIR_LEVEL) && enabled()) {
            event.setCanceled(true);
        }
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.0f : Math.min(0.1f, (now - lastNanos) / 1.0e9f);
        lastNanos = now;
        float target = spent();
        shown += (target - shown) * Math.min(1.0f, dt * (target > shown ? 2.0f : 4.0f));
        float dark = from(DARK_FROM);
        if (dark <= 0.0f || Minecraft.getInstance().options.hideGui) {
            return;
        }
        // Late con el corazón cuando queda poco. Nunca se cierra del todo: queda un hueco en el centro para encontrar la salida
        float beat = Mth.sin(Heartbeat.phase() * Mth.TWO_PI) * 0.04f * danger();
        ScreenVignette.draw(g, 0x000000, Mth.clamp(0.35f + 0.65f * (float) Math.sqrt(dark), 0.0f, 1.0f) * Math.min(1.0f, dark * 6.0f), Mth.lerp(dark, 0.72f, 0.06f) + beat);
        // (y de poco aire en adelante, un segundo velo que oscurece los bordes del todo)
        ScreenVignette.draw(g, 0x000000, danger(), Mth.lerp(danger(), 0.6f, 0.14f) + beat);
    }

    // El temblor: un tiritar rápido encima de un mareo lento, más fuerte cuanto menos aire
    @SubscribeEvent
    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float power = from(SHAKE_FROM) * MAX_DEGREES * Config.LOW_AIR_SHAKE.get().floatValue();
        if (power <= 0.001f || Minecraft.getInstance().isPaused()) {
            return;
        }
        double t = Util.getMillis() / 1000.0;
        event.setYaw(event.getYaw() + power * (float) (0.45 * Math.sin(t * 41.0) + 0.3 * Math.sin(t * 57.3 + 1.7)));
        event.setPitch(event.getPitch() + power * (float) (0.45 * Math.sin(t * 46.7 + 0.6) + 0.3 * Math.sin(t * 63.1 + 2.9)));
        event.setRoll(event.getRoll() + power * (float) (1.6 * Math.sin(t * 1.9) + 0.35 * Math.sin(t * 37.0)));
    }
}
