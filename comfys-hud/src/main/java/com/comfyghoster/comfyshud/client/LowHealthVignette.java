package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

// VIÑETA ROJA CON POCA VIDA: un borde rojo oscuro alrededor de la pantalla que aparece al bajar de la mitad de la vida y se hace más
// intenso cuanto menos queda. Con muy poca vida late como un corazón (más rápido cuanto peor estás) y, al recibir un golpe, da un
// destello. Aparece y desaparece poco a poco (al curarte se va suave). Nunca tapa el centro de la pantalla
public final class LowHealthVignette {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID,
            "textures/gui/low_health_vignette.png");
    // Por debajo de esta parte de la vida empieza a verse; a esta otra, al máximo
    private static final float START = 0.5f;
    private static final float FULL = 0.15f;

    // La intensidad que se ve (va detrás de la buscada, para que no salte) y la del último fotograma
    private static float shown;
    private static long lastNanos;
    private static float flash;
    private static int lastHurtTime;

    private LowHealthVignette() {
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        // Debajo de TODO el HUD: la barra, los corazones y demás quedan encima de la viñeta, sin teñirse
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "low_health_vignette"),
                LowHealthVignette::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.0f : Math.min(0.1f, (now - lastNanos) / 1.0e9f);
        lastNanos = now;
        float target = 0.0f;
        if (player != null && Config.SPEC.isLoaded() && Config.LOW_HEALTH_VIGNETTE.get() && !player.isCreative() && !player.isSpectator()
                && player.isAlive() && !mc.options.hideGui) {
            target = danger(player);
            // Golpe recibido: un destello rojo (aunque tengas bastante vida, más suave)
            if (player.hurtTime > 0 && player.hurtTime > lastHurtTime) {
                flash = Math.max(flash, 0.35f + 0.4f * target);
            }
            lastHurtTime = player.hurtTime;
        }
        // Sube deprisa (al perder vida se nota enseguida) y baja despacio (al curarte se va suave)
        float speed = target > shown ? 3.0f : 0.8f;
        shown += (target - shown) * Math.min(1.0f, dt * speed);
        flash = Math.max(0.0f, flash - dt * 1.6f);
        if (shown < 0.005f && flash < 0.005f) {
            return;
        }
        // Latido: con poca vida, la viñeta "respira" al MISMO ritmo que el latido que se oye (Heartbeat lleva el reloj: de 60 a 115
        // pulsaciones por minuto según lo mal que estés). Doble golpe del corazón (pum-pum, el segundo cuando suena el "dub") y una pausa
        float beatPhase = Heartbeat.phase();
        float beat = pulse(beatPhase, 0.0f) + 0.6f * pulse(beatPhase, Heartbeat.dubPhase());
        float alpha = Mth.clamp((0.35f + 0.65f * shown) * Math.min(1.0f, shown * 3.0f) * (0.88f + 0.22f * beat * shown) + flash * 0.6f, 0.0f, 1.0f);
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        graphics.setColor(1.0f, 1.0f, 1.0f, alpha);
        // (con mucho peligro la viñeta además se cierra un poco hacia el centro)
        int grow = Math.round(Math.min(width, height) * 0.06f * shown * (0.6f + 0.4f * beat));
        graphics.blit(TEXTURE, -grow, -grow, width + grow * 2, height + grow * 2, 0.0f, 0.0f, 256, 256, 256, 256);
        graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    // Cuánto peligro hay por la vida que falta: 0 por encima de la mitad de la vida, 1 al 15 % o menos (con una curva suave entre
    // medias). Lo usan la viñeta y el latido (Heartbeat), así empiezan y terminan a la vez
    public static float danger(LocalPlayer player) {
        float health = player.getHealth() / Math.max(1.0f, player.getMaxHealth());
        float t = Mth.clamp((START - health) / (START - FULL), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    // Un golpe corto y suave que empieza en "at" (fase del latido de 0 a 1)
    private static float pulse(float phase, float at) {
        float x = (phase - at) / 0.12f;
        if (x < 0.0f || x > 1.0f) {
            return 0.0f;
        }
        return Mth.sin(x * Mth.PI);
    }
}
