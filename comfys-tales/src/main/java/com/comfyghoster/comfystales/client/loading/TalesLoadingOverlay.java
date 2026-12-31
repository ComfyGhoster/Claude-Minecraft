package com.comfyghoster.comfystales.client.loading;

import java.util.Optional;
import java.util.function.Consumer;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.client.TalesClientConfig;
import com.comfyghoster.comfystales.client.intro.IntroScreen;
import com.comfyghoster.comfystales.client.intro.StudioLetters;
import com.comfyghoster.comfystales.client.ui.TalesUi;
import com.comfyghoster.comfystales.mixin.LoadingOverlayAccessor;
import com.comfyghoster.comfystales.mixin.NeoForgeLoadingOverlayAccessor;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;
import net.neoforged.fml.earlydisplay.DisplayWindow;
import net.neoforged.fml.loading.progress.ProgressMeter;
import net.neoforged.neoforge.client.loading.NeoForgeLoadingOverlay;

// La pantalla de carga de Comfy's Tales. Sustituye a la de NeoForge ("cargando mods", con el logo rojo de Mojang) y a la de Minecraft
// al recargar recursos: fondo negro, las letras de "MOJANG STUDIOS" montándose pieza a pieza (las mismas del preludio de la intro) y
// una línea fina dorada que se va llenando con lo que lleva cargado.
// Al acabar la primera carga, si toca intro, se pasa a ella SIN CORTE: la intro sigue con las letras ya montadas.
// Lo de cargar (y lo que se hace al acabar) es lo mismo que en la pantalla original: solo cambia lo que se ve.
// OJO: durante la primera carga aún no están cargadas las letras de Minecraft (la fuente), por eso aquí no se escribe texto: las
// letras de "MOJANG STUDIOS" son formas dibujadas.
public class TalesLoadingOverlay extends LoadingOverlay {
    private final Minecraft minecraft;
    private final ReloadInstance reload;
    private final Consumer<Optional<Throwable>> onFinish;
    private final boolean fadeIn;
    // De NeoForge (solo en la primera carga): la ventana de carga temprana y su barra, que hay que cerrar al acabar
    private final DisplayWindow displayWindow;
    private final ProgressMeter progressMeter;
    private float progress;
    private long openedAt;
    private long finishedAt = -1L;

    private TalesLoadingOverlay(Minecraft mc, ReloadInstance reload, Consumer<Optional<Throwable>> onFinish, boolean fadeIn,
            DisplayWindow displayWindow, ProgressMeter progressMeter) {
        super(mc, reload, onFinish, fadeIn);
        this.minecraft = mc;
        this.reload = reload;
        this.onFinish = onFinish;
        this.fadeIn = fadeIn;
        this.displayWindow = displayWindow;
        this.progressMeter = progressMeter;
    }

    // Lo llama el mixin de Minecraft.setOverlay: si es una pantalla de carga de Minecraft o NeoForge, devuelve la nuestra con sus datos
    public static Overlay replace(Minecraft mc, Overlay overlay) {
        if (!(overlay instanceof LoadingOverlay) || overlay instanceof TalesLoadingOverlay || !enabled()) {
            return overlay;
        }
        try {
            LoadingOverlayAccessor data = (LoadingOverlayAccessor) overlay;
            DisplayWindow window = null;
            ProgressMeter meter = null;
            if (overlay instanceof NeoForgeLoadingOverlay) {
                NeoForgeLoadingOverlayAccessor neo = (NeoForgeLoadingOverlayAccessor) overlay;
                window = neo.comfystales$displayWindow();
                meter = neo.comfystales$progressMeter();
                // Que la ventana de carga temprana (la de antes de que exista la de Minecraft) también tenga el fondo negro la
                // próxima vez: es la opción de Minecraft "Logo de Mojang monocromo", que esa ventana lee al abrir el juego
                if (!mc.options.darkMojangStudiosBackground().get()) {
                    mc.options.darkMojangStudiosBackground().set(true);
                    mc.options.save();
                }
            }
            return new TalesLoadingOverlay(mc, data.comfystales$reload(), data.comfystales$onFinish(), data.comfystales$fadeIn(), window, meter);
        } catch (RuntimeException e) {
            ComfysTales.LOGGER.warn("Could not replace the loading screen, keeping the original", e);
            return overlay;
        }
    }

    private static boolean enabled() {
        // Reimagined Intro tiene su propia versión de esta pantalla: si está, no se toca
        if (ModList.get() != null && ModList.get().isLoaded("reimagined_intro")) {
            return false;
        }
        try {
            return TalesClientConfig.loadingScreens();
        } catch (RuntimeException e) {
            return true;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        com.comfyghoster.comfystales.client.DevMenuTest.loadingFrame(fadeIn ? "reload" : "game", 350L, 500L, 650L, 900L, 1300L, 2200L);
        long now = Util.getMillis();
        if (openedAt == 0L) {
            openedAt = now;
        }
        float t = (now - openedAt) / 1000.0f;
        int w = g.guiWidth();
        int h = g.guiHeight();
        progress = Mth.clamp(progress * 0.95f + reload.getActualProgress() * 0.05f, 0.0f, 1.0f);
        if (progressMeter != null) {
            progressMeter.setAbsolute(Mth.ceil(progress * 1000));
        }
        float fadeInAlpha = fadeIn ? TalesUi.smooth(t / 0.5f) : 1.0f;
        float out = finishedAt < 0L ? 0.0f : (now - finishedAt) / 1000.0f;
        float alpha = fadeInAlpha * (1.0f - TalesUi.smooth(out / 0.8f));

        // Detrás, mientras aparece o desaparece, la pantalla que haya
        if (alpha < 1.0f && minecraft.screen != null) {
            minecraft.screen.render(g, 0, 0, partialTick);
        }
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 1000.0f);
        g.fill(0, 0, w, h, TalesUi.argb(alpha, 0x000000));
        StudioLetters.draw(g, w, h, t, alpha);
        drawProgress(g, w, h, t, alpha * (1.0f - TalesUi.smooth(out / 0.3f)));
        g.pose().popPose();

        if (out >= 0.8f) {
            close();
            return;
        }
        if (finishedAt < 0L && reload.isDone() && (!fadeIn || t >= 0.6f)) {
            finishedAt = now;
            try {
                reload.checkExceptions();
                onFinish.accept(Optional.empty());
            } catch (Throwable throwable) {
                onFinish.accept(Optional.of(throwable));
            }
            if (minecraft.screen != null) {
                minecraft.screen.init(minecraft, w, h);
            }
            // Primera carga y toca intro: la intro sigue desde aquí, con las letras ya montadas
            if (!fadeIn && minecraft.screen instanceof IntroScreen) {
                StudioLetters.handoff(t);
                close();
            }
        }
    }

    private void close() {
        if (progressMeter != null) {
            progressMeter.complete();
        }
        minecraft.setOverlay(null);
        if (displayWindow != null) {
            displayWindow.close();
        }
    }

    // La línea de progreso: fina, dorada, con un punto brillante en la punta, bajo las letras
    private void drawProgress(GuiGraphics g, int w, int h, float t, float alpha) {
        float appear = TalesUi.smooth((t - 0.8f) / 0.8f) * alpha;
        if (appear <= 0.0f) {
            return;
        }
        int half = Math.round(w * 0.16f);
        int y = Math.round(h * 0.74f);
        int left = w / 2 - half;
        g.fill(left, y, left + half * 2, y + 1, TalesUi.argb(appear * 0.18f, 0xFFFFFF));
        int filled = Math.round(half * 2 * progress);
        for (int i = 0; i < filled; i++) {
            float f = 0.35f + 0.65f * (i / (float) Math.max(1, filled));
            g.fill(left + i, y, left + i + 1, y + 1, TalesUi.argb(appear * f, 0xE9C873));
        }
        float pulse = 0.6f + 0.4f * Mth.sin(t * 5.0f);
        g.fill(left + filled - 1, y - 1, left + filled + 1, y + 2, TalesUi.argb(appear * pulse, 0xFFF1C8));
    }
}
