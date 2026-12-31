package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FencingFxPayload;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

// La ESGRIMA y el PARRY en tu pantalla (lo que manda Fencing / Parry / Openings desde el servidor):
//  - el destello del aviso del parry en el arma del enemigo o en la flecha (ClashFx.cue)
//  - las animaciones: la hoja que para el golpe, el desvío del parry, el retroceso del que fue parado y el tambaleo del que queda abierto
//    (a jugadores y a mobs, con las mismas animaciones; en primera persona salen solas: van en la capa de golpes)
//  - la pausa de impacto y la sacudida del parry
//  - el indicador de la guardia del rival: un escudito monocromo encima de la mira que se agrieta con cada choque, late cuando está a
//    punto de romperse y se parte en pedazos al romperse
public final class FencingClient {
    // El indicador: de quién es, cuánto le queda (0..1), cuándo se actualizó y cuándo se rompió
    private static int poiseEntity = -1;
    private static float poise = 1.0f;
    private static float shownPoise = 1.0f;
    private static long poiseAt = Long.MIN_VALUE / 2;
    private static long brokeAt = Long.MIN_VALUE / 2;

    private FencingClient() {
    }

    public static void onPayload(FencingFxPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Entity a = mc.level.getEntity(payload.a());
        Entity b = payload.b() >= 0 ? mc.level.getEntity(payload.b()) : null;
        switch (payload.kind()) {
            case FencingFxPayload.CUE -> ClashFx.cue(payload.a(), payload.value());
            case FencingFxPayload.BLOCK -> {
                if (a != null && !BladeLockClient.isLocked(a.getId())) {
                    play(a, BladeAnimations.block(), 1, BladeAnimations.BLOCK_LENGTH);
                }
                if (mc.player != null && (a == mc.player || b == mc.player)) {
                    CameraShake.kick(1);
                }
                if (b == mc.player) {
                    setPoise(payload.a(), payload.value());
                }
            }
            case FencingFxPayload.DEFLECT -> {
                if (a != null) {
                    play(a, BladeAnimations.deflect(), 0, BladeAnimations.DEFLECT_LENGTH);
                    HitStop.freeze(a.getId(), payload.value());
                }
                if (b instanceof net.minecraft.world.entity.LivingEntity) {
                    play(b, DuelClient.recoil(), 0, 10);
                    HitStop.freeze(b.getId(), payload.value());
                }
                if (mc.player != null && (a == mc.player || b == mc.player)) {
                    CameraShake.kick(3);
                    HitImpactFrame.trigger(2);
                }
            }
            // El parry BUENO: el mismo desvío de la hoja, pero el atacante solo retrocede un poco, la pausa es corta y la sacudida pequeña
            // (sin el fotograma de impacto del perfecto)
            case FencingFxPayload.DEFLECT_GOOD -> {
                if (a != null) {
                    play(a, BladeAnimations.deflect(), 0, BladeAnimations.DEFLECT_LENGTH);
                    HitStop.freeze(a.getId(), payload.value());
                }
                if (b instanceof net.minecraft.world.entity.LivingEntity) {
                    play(b, DuelClient.recoil(), 1, 7);
                    HitStop.freeze(b.getId(), payload.value());
                }
                if (mc.player != null && (a == mc.player || b == mc.player)) {
                    CameraShake.kick(2);
                }
            }
            // (el escudito del rival ya no se parte con cualquier apertura: si la guardia se rompió, el servidor manda POISE 0; tras un
            // parry que no la rompe, lo que le queda)
            case FencingFxPayload.OPEN -> {
                if (a != null && !BladeLockClient.isLocked(a.getId())) {
                    play(a, BladeAnimations.staggered(), 2, BladeAnimations.STAGGER_LENGTH);
                }
            }
            // (la de tu propia hoja no: esa la enseñan tus escuditos de cargas de parry, ParryChargesHud)
            case FencingFxPayload.POISE -> {
                if (mc.player == null || payload.a() != mc.player.getId()) {
                    setPoise(payload.a(), payload.value());
                }
            }
            default -> {
            }
        }
    }

    private static void setPoise(int entity, int percent) {
        long now = System.currentTimeMillis();
        if (entity != poiseEntity) {
            shownPoise = 1.0f;
        }
        poiseEntity = entity;
        poise = Mth.clamp(percent / 100.0f, 0.0f, 1.0f);
        poiseAt = now;
        if (percent <= 0) {
            brokeAt = now;
            poise = 1.0f;
        }
    }

    // La animación a un jugador (capa de golpes de Combat) o a un mob (Mob Player Animator)
    static void play(Entity entity, KeyframeAnimation animation, int fade, int length) {
        if (entity instanceof AbstractClientPlayer player) {
            FistAnimator.playClash(player, animation, fade, length);
        } else if (entity instanceof Mob mob && MobAnimator.available() && Config.MOB_DUEL_POSES.get()) {
            MobAnimator.play(mob, animation, fade);
        }
    }

    // El indicador de la guardia del rival, encima de la mira: un escudito monocromo que se agrieta (ShieldIcon)
    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || !Config.FENCING_GUARD_INDICATOR.get() || poiseEntity < 0 || BladeLockClient.eventActive()) {
            return;
        }
        long now = System.currentTimeMillis();
        long since = now - poiseAt;
        long sinceBreak = now - brokeAt;
        if (since > 2600L && sinceBreak > 700L) {
            return;
        }
        float fade = since < 2200L ? 1.0f : 1.0f - (since - 2200L) / 400.0f;
        fade = Math.max(fade, sinceBreak < 700L ? 1.0f : 0.0f);
        shownPoise += (poise - shownPoise) * 0.25f;
        // Encima de la mira (tus cargas de parry van debajo): el mismo escudito monocromo, de la familia de los círculos del dash
        int x = (g.guiWidth() - 15) / 2 + 7 - ShieldIcon.W / 2;
        int y = (g.guiHeight() - 15) / 2 + 7 - 10 - ShieldIcon.H + 1;
        if (sinceBreak < 700L) {
            // Rota: un parpadeo rojo (el único color, como alerta) y el escudo se parte en dos mitades que caen y se apagan
            float t = sinceBreak / 700.0f;
            float alpha = (1.0f - t) * fade;
            float red = ((sinceBreak / 70L) % 2L == 0L ? 1.0f : 0.45f) * (1.0f - t);
            int drop = Math.round(8.0f * t * t);
            int spread = Math.round(3.0f * t);
            int mid = x + ShieldIcon.W / 2;
            g.enableScissor(0, 0, mid, g.guiHeight());
            ShieldIcon.draw(g, x - spread, y + drop, 1.0f, 1, 3, 0.0f, 0.0f, red, alpha);
            g.disableScissor();
            g.enableScissor(mid, 0, g.guiWidth(), g.guiHeight());
            ShieldIcon.draw(g, x + spread, y + drop + 1, 1.0f, 1, 3, 0.0f, 0.0f, red, alpha);
            g.disableScissor();
            return;
        }
        float p = Mth.clamp(shownPoise, 0.0f, 1.0f);
        // Se va agrietando según se gasta; casi rota, late (más claro y más oscuro, sin color)
        int cracks = p > 0.8f ? 0 : p > 0.55f ? 1 : p > 0.3f ? 2 : 3;
        float pulse = p <= 0.34f ? 0.5f + 0.5f * Mth.sin(now / 70.0f) : 0.0f;
        ShieldIcon.draw(g, x, y, 1.0f, 1, cracks, pulse, 0.0f, 0.0f, fade * (p <= 0.34f ? 0.75f + 0.25f * pulse : 1.0f));
    }

    static int argb(float alpha, int r, int g, int b) {
        int a = Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255.0f);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
