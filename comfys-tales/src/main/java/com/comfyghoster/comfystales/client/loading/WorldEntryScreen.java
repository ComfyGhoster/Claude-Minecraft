package com.comfyghoster.comfystales.client.loading;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.client.TalesLoadingScreens;
import com.comfyghoster.comfystales.client.ui.TalesUi;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

// La entrada al mundo. Cuando Minecraft ya ha cargado el mundo y quitaría la pantalla de carga, esta la sigue tapando (con el
// mismo fondo de portal del End, sin cortes) hasta que el terreno de alrededor está DIBUJADO y estable: así no se ven los chunks
// apareciendo. Entonces se cruza el portal: las estrellas salen disparadas hacia ti estirándose, se abren ondas desde el centro, la
// luz lo llena todo en un destello y, del destello, sale el mundo ya cargado con un pequeño acercamiento de cámara que se asienta.
// Con el destello tapándolo TODO se decide qué se verá (EntryView): Comfy's Cinematics cierra esta pantalla y sigue ella el destello sobre su
// animación, o se pone la vista que tenías. Antes se veía un momento la primera persona y luego la cámara saltaba (2026-12-31).
// El juego no se pausa mientras tanto (el mundo sigue cargando detrás); lo que no se puede es moverse hasta que acaba.
public class WorldEntryScreen extends Screen {
    // Segundos: cruzar el portal hasta el destello completo, y del destello al mundo
    private static final float WARP = 1.0f;
    private static final float REVEAL = 1.1f;
    // Milisegundos con el destello a tope: lo justo para poner la vista, o más si Comfy's Cinematics va a relevarlo
    private static final long HOLD = 120L;
    private static final long HOLD_CINEMATIC = 500L;
    // Como mucho se espera esto al terreno (por si nunca llega a estar "terminado", por ejemplo con mods que lo cambian)
    private static final float MAX_WAIT = 25.0f;
    private static final float MIN_WAIT = 0.8f;

    // Cuándo se cruzó el portal (para el acercamiento de cámara, que sigue un poco después de cerrar esta pantalla)
    private static long warpStartedAt = -1L;
    private static long revealStartedAt = -1L;

    private final long openedAt = Util.getMillis();
    private int stableFrames;
    private long warpStart = -1L;
    private long coveredAt = -1L;
    private long revealStart = -1L;

    public WorldEntryScreen() {
        super(Component.translatable("menu.comfystales.load_terrain"));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        float waited = (now - openedAt) / 1000.0f;
        if (warpStart < 0L) {
            TalesLoadingScreens.continueScene(g, width, height, 1.0f, 0.0f);
            // ¿Terreno listo? La cola de chunks por dibujar vacía durante un rato seguido (con Sodium, esto pregunta a Sodium)
            boolean ready = mc.player != null && mc.level != null && mc.levelRenderer.hasRenderedAllSections();
            stableFrames = ready && waited >= MIN_WAIT ? stableFrames + 1 : 0;
            if (stableFrames >= 20 || waited >= MAX_WAIT) {
                warpStart = now;
                warpStartedAt = now;
                revealStartedAt = -1L;
                ComfysTales.LOGGER.info("World ready after {} s, entering", waited);
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PORTAL_TRAVEL, 1.6f, 0.18f));
            }
            g.flush();
            com.comfyghoster.comfystales.client.DevMenuTest.loadingFrame("entry-wait", 300L);
            return;
        }
        float w = (now - warpStart) / 1000.0f;
        float ui = 1.0f - TalesUi.smooth(w / 0.3f);
        if (w < WARP) {
            TalesLoadingScreens.continueScene(g, width, height, ui, Mth.clamp(w / WARP, 0.0f, 1.0f));
            // El destello llega al final del cruce
            float flash = TalesUi.smooth((w - WARP * 0.62f) / (WARP * 0.38f));
            g.fill(0, 0, width, height, TalesUi.argb(flash, 0xF2FFFB));
        } else if (revealStart < 0L) {
            g.fill(0, 0, width, height, 0xFFF2FFFB);
            if (coveredAt < 0L) {
                coveredAt = now;
                EntryView.restore();
            } else if (now - coveredAt >= (EntryView.cinematicWaiting() ? HOLD_CINEMATIC : HOLD)) {
                revealStart = now;
                revealStartedAt = now;
            }
        } else {
            // Del destello sale el mundo
            float reveal = (now - revealStart) / 1000.0f / REVEAL;
            float flash = 1.0f - TalesUi.smooth(reveal);
            g.fill(0, 0, width, height, TalesUi.argb(flash, 0xF2FFFB));
            if (reveal >= 0.85f) {
                onClose();
            }
        }
        g.flush();
        com.comfyghoster.comfystales.client.DevMenuTest.loadingFrame("entry-warp", 250L, 550L, 800L, 1150L, 1600L);
    }

    // ¿El destello ya lo tapa todo? Desde aquí, lo que haya debajo puede cambiar sin que se vea
    public boolean covered() {
        return coveredAt >= 0L;
    }

    // Si la cierran antes de enseñar el mundo (Comfy's Cinematics), tampoco hay acercamiento de cámara
    @Override
    public void removed() {
        if (revealStart < 0L) {
            warpStartedAt = -1L;
        }
    }

    // El acercamiento de cámara: al salir del destello se ve el mundo un poco más abierto y se va cerrando hasta lo normal, como
    // si llegaras volando hacia delante
    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (warpStartedAt < 0L) {
            return;
        }
        // (mientras el destello está a tope, el tiempo se queda parado en WARP)
        float w = Math.min(WARP, (Util.getMillis() - warpStartedAt) / 1000.0f);
        if (revealStartedAt >= 0L) {
            w = WARP + (Util.getMillis() - revealStartedAt) / 1000.0f;
        }
        float end = WARP + REVEAL + 0.5f;
        if (w >= end) {
            warpStartedAt = -1L;
            return;
        }
        float kick;
        if (w < WARP) {
            kick = 1.0f + 0.35f * TalesUi.smooth(w / WARP);
        } else {
            kick = 1.0f + 0.35f * (1.0f - TalesUi.easeOut((w - WARP) / (end - WARP)));
        }
        event.setFOV(event.getFOV() * kick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
