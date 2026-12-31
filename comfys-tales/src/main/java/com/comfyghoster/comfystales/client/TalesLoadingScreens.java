package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.client.ui.TalesUi;
import com.comfyghoster.comfystales.mixin.LevelLoadingScreenAccessor;
import com.comfyghoster.comfystales.mixin.ProgressScreenAccessor;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

// Las pantallas de espera de Minecraft con la estética del menú principal: "Generando mundo", "Preparando el mundo" (con lo que
// lleva generado), "Cargando terreno" (al entrar en un mundo o cruzar un portal), "Guardando"... Se ve el panorama del menú, el
// personaje de espaldas a la derecha, el título a la izquierda con una línea de progreso fina y, abajo, frases que van cambiando.
// Las pantallas originales siguen haciendo su trabajo (esperar, cerrarse solas...): solo se cambia lo que se dibuja.
public final class TalesLoadingScreens {
    private static final int TIPS = 8;

    private static Screen current;
    private static long openedAt;
    private static long lastDrawn;
    private static long lastFrame;
    private static float shownProgress;

    private TalesLoadingScreens() {
    }

    // ¿Es una de las pantallas de espera que se cambian?
    private static boolean handles(Screen screen) {
        return screen instanceof LevelLoadingScreen || screen instanceof ReceivingLevelScreen || screen instanceof GenericMessageScreen
                || screen instanceof ProgressScreen;
    }


    // La entrada al mundo: mientras se entra en un mundo (desde el menú), al cerrarse la última pantalla de carga se abre
    // WorldEntryScreen, que tapa hasta que el terreno está dibujado y luego cruza el portal
    private static boolean entering;
    private static boolean pendingEntry;

    // ¿Está Tales haciendo la entrada al mundo (va a abrir, o tiene abierta, la pantalla del portal)? Lo pregunta Comfy's
    // Cinematics y Comfy's Camera (por reflexión: NO renombrar). Deja de estarlo en cuanto el destello lo tapa todo: ahí Cinematics empieza su
    // animación (y sigue ella el destello) o Camera pone su vista, sin que se vea el cambio
    public static boolean entryActive() {
        return pendingEntry || Minecraft.getInstance().screen instanceof com.comfyghoster.comfystales.client.loading.WorldEntryScreen entry && !entry.covered();
    }

    @SubscribeEvent
    public static void onOpening(ScreenEvent.Opening event) {
        Screen next = event.getNewScreen();
        boolean loading = handles(next) || next instanceof net.minecraft.client.gui.screens.ConnectScreen;
        if (loading && Minecraft.getInstance().level == null) {
            entering = true;
        } else if (!loading && !(next instanceof com.comfyghoster.comfystales.client.loading.WorldEntryScreen)) {
            entering = false;
            pendingEntry = false;
        }
    }

    @SubscribeEvent
    public static void onClosing(ScreenEvent.Closing event) {
        if (entering && handles(event.getScreen()) && TalesClientConfig.loadingScreens()) {
            pendingEntry = true;
        }
    }

    // Justo antes de dibujar el siguiente fotograma: si ya no hay pantalla y el mundo está, se pone la de entrada (así no llega a
    // verse ni un fotograma del mundo a medio cargar)
    @SubscribeEvent
    public static void onFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
        if (!pendingEntry) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null && mc.level != null && mc.player != null) {
            pendingEntry = false;
            entering = false;
            mc.setScreen(new com.comfyghoster.comfystales.client.loading.WorldEntryScreen());
        } else if (mc.screen != null && !handles(mc.screen)) {
            pendingEntry = false;
        }
    }
    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Pre event) {
        Screen screen = event.getScreen();
        if (!handles(screen) || !TalesClientConfig.loadingScreens()) {
            return;
        }
        event.setCanceled(true);
        draw(event.getGuiGraphics(), screen);
    }

    private static void draw(GuiGraphics g, Screen screen) {
        DevMenuTest.loadingFrame(screen.getClass().getSimpleName());
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        long now = Util.getMillis();
        // Al pasar de una pantalla de espera a otra (por ejemplo, de "Generando mundo" a "Preparando el mundo") no se repite la
        // entrada: parece una sola pantalla
        if (screen != current) {
            if (now - lastDrawn > 600L) {
                openedAt = now;
                shownProgress = 0.0f;
            }
            current = screen;
        }
        float dt = lastFrame == 0L ? 0.0f : Math.min(0.1f, (now - lastFrame) / 1000.0f);
        int w = screen.width;
        int h = screen.height;

        // Qué pone: título grande, subtítulo y progreso (-1 si no se sabe)
        Component main;
        Component sub;
        float progress = -1.0f;
        if (screen instanceof LevelLoadingScreen loading) {
            main = Component.translatable("menu.comfystales.load_world");
            sub = Component.translatable("menu.comfystales.load_world_sub");
            progress = Mth.clamp(((LevelLoadingScreenAccessor) loading).comfystales$progress().getProgress() / 100.0f, 0.0f, 1.0f);
        } else if (screen instanceof ReceivingLevelScreen) {
            main = Component.translatable("menu.comfystales.load_terrain");
            sub = Component.translatable("menu.comfystales.load_terrain_sub");
        } else if (screen instanceof ProgressScreen progressScreen) {
            ProgressScreenAccessor data = (ProgressScreenAccessor) progressScreen;
            Component header = data.comfystales$header();
            Component stage = data.comfystales$stage();
            main = header != null && !header.getString().isBlank() ? header : Component.translatable("menu.comfystales.load_wait");
            sub = stage != null ? stage : Component.empty();
            if (data.comfystales$progress() > 0) {
                progress = data.comfystales$progress() / 100.0f;
            }
        } else {
            Component title = screen.getTitle();
            String key = title.getContents() instanceof TranslatableContents tc ? tc.getKey() : "";
            if (key.startsWith("createWorld.preparing")) {
                main = Component.translatable("menu.comfystales.load_generate");
                sub = Component.translatable("menu.comfystales.load_generate_sub");
            } else if (key.equals("menu.savingLevel") || key.equals("menu.saving")) {
                main = Component.translatable("menu.comfystales.load_save");
                sub = Component.translatable("menu.comfystales.load_save_sub");
            } else {
                main = Component.translatable("menu.comfystales.load_wait");
                sub = title;
            }
        }
        if (progress >= 0.0f) {
            shownProgress = Math.max(shownProgress, Mth.lerp(Math.min(1.0f, dt * 6.0f), shownProgress, progress));
        }
        drawScene(g, w, h, main, sub, progress < 0.0f ? -1.0f : shownProgress, 1.0f, 0.0f);
    }

    // Sigue la escena de carga desde otra pantalla (la de entrada al mundo, WorldEntryScreen) sin cortes: mismo fondo, mismo
    // personaje y mismos textos. ui = 1 todo visible, 0 sin textos ni personaje; warp = cruzando el portal (0..1)
    public static void continueScene(GuiGraphics g, int w, int h, float ui, float warp) {
        long now = Util.getMillis();
        if (now - lastDrawn > 600L) {
            openedAt = now - 1000L;
        }
        current = null;
        drawScene(g, w, h, Component.translatable("menu.comfystales.load_terrain"),
                Component.translatable("menu.comfystales.load_terrain_sub"), -1.0f, ui, warp);
    }

    private static void drawScene(GuiGraphics g, int w, int h, Component main, Component sub, float progress, float ui, float warp) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        long now = Util.getMillis();
        lastDrawn = now;
        float dt = lastFrame == 0L ? 0.0f : Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        float t = (now - openedAt) / 1000.0f;
        int rgb = TalesUi.accent();

        // Fondo: el del portal del End
        com.comfyghoster.comfystales.client.loading.EndPortalBackdrop.draw(g, w, h, 1.0f, warp);

        // En el centro, SOLO el título (sin personaje ni más textos), grande, apareciendo con una pequeña subida. Detrás, una
        // sombra suave para que se lea sobre las estrellas
        float appear = TalesUi.smooth(t / 0.7f) * ui;
        if (appear > 0.0f) {
            float scale = Math.min(3.0f, Math.max(1.5f, (w * 0.5f) / Math.max(1, font.width(main))));
            int textW = Math.round(font.width(main) * scale);
            int cy = Math.round(h * 0.46f);
            int shadeW = textW / 2 + Math.round(40 * scale);
            for (int i = 0; i < shadeW; i += 2) {
                float f = 1.0f - i / (float) shadeW;
                int col = TalesUi.argb(appear * 0.45f * f * f, 0x000000);
                int hh = Math.round(16 * scale);
                g.fillGradient(w / 2 + i, cy - hh, w / 2 + i + 2, cy, 0x00000000, col);
                g.fillGradient(w / 2 + i, cy, w / 2 + i + 2, cy + hh, col, 0x00000000);
                g.fillGradient(w / 2 - i - 2, cy - hh, w / 2 - i, cy, 0x00000000, col);
                g.fillGradient(w / 2 - i - 2, cy, w / 2 - i, cy + hh, col, 0x00000000);
            }
            float rise = (1.0f - TalesUi.easeOut(t / 0.7f)) * 6.0f;
            g.pose().pushPose();
            g.pose().translate(w / 2.0f - textW / 2.0f, cy - 4.0f * scale + rise, 0.0f);
            g.pose().scale(scale, scale, 1.0f);
            g.drawString(font, main, 0, 0, TalesUi.argb(appear, 0xFFFFFF), true);
            g.pose().popPose();
        }

        // Abajo: la línea de carga, centrada
        float lineAppear = TalesUi.smooth((t - 0.3f) / 0.6f) * ui;
        int lineW = Math.round(w * 0.4f);
        int lineY = h - Math.max(18, Math.round(h * 0.08f));
        drawProgress(g, font, (w - lineW) / 2, lineY, lineW, progress < 0.0f ? -1.0f : shownProgress, t, lineAppear, rgb);
    }

    // La línea de progreso: fina, del color de la raza, con el porcentaje a la derecha. Si no se sabe cuánto falta, un destello
    // va y viene por la línea
    private static void drawProgress(GuiGraphics g, Font font, int x, int y, int w, float progress, float t, float alpha, int rgb) {
        if (alpha <= 0.0f) {
            return;
        }
        g.fill(x, y, x + w, y + 1, TalesUi.argb(alpha * 0.22f, 0xFFFFFF));
        if (progress >= 0.0f) {
            int filled = Math.round(w * progress);
            for (int i = 0; i < filled; i++) {
                float f = 0.4f + 0.6f * (i / (float) Math.max(1, filled));
                g.fill(x + i, y, x + i + 1, y + 1, TalesUi.argb(alpha * f, rgb));
            }
            float pulse = 0.6f + 0.4f * Mth.sin(t * 5.0f);
            g.fill(x + filled - 1, y - 1, x + filled + 1, y + 2, TalesUi.argb(alpha * pulse, 0xFFFFFF));
        } else {
            // Un trozo de luz que recorre la línea de un lado a otro, suavemente
            float pos = (Mth.sin(t * 1.6f) * 0.5f + 0.5f);
            int seg = Math.max(12, w / 5);
            int cx = x + Math.round((w - seg) * pos) + seg / 2;
            for (int i = 0; i < seg / 2; i++) {
                float f = 1.0f - i / (float) (seg / 2);
                int col = TalesUi.argb(alpha * f, rgb);
                g.fill(cx + i, y, cx + i + 1, y + 1, col);
                g.fill(cx - i - 1, y, cx - i, y + 1, col);
            }
        }
    }

    private static Component fit(Font font, Component text, int room) {
        if (font.width(text) <= room) {
            return text;
        }
        return Component.literal(font.plainSubstrByWidth(text.getString(), Math.max(0, room - font.width("..."))) + "...");
    }
}
