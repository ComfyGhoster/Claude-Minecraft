package com.comfyghoster.comfystales.client.intro;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.client.PanoramaBackdrop;
import com.comfyghoster.comfystales.client.StoryTitleScreen;
import com.comfyghoster.comfystales.client.TalesClientConfig;
import com.comfyghoster.comfystales.client.ui.TalesUi;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;

// La INTRO de Comfy's Tales. Al abrir el juego, Minecraft enseña su pantalla de carga con el logo de Mojang Studios; cuando se
// desvanece, en vez de ir directo al menú se ve esto:
// - si has grabado tu intro (/comfystales intro grabar, IntroRecorder): el vuelo de cámara por tu mundo (por ejemplo, saliendo de
//   una cueva hasta el sitio del menú), reproducido fotograma a fotograma como un vídeo
// - si no: la intro de serie, la salida de una cueva: todo negro, se abre la boca de la cueva y la cámara sale hacia el panorama
//   del menú, girando y abriendo el campo de visión
// En los dos casos acaba EXACTAMENTE en la vista del panorama del menú, y el menú principal (StoryTitleScreen) sigue desde ahí: el
// fondo continúa moviéndose y van apareciendo el título y las opciones. Cualquier tecla o clic la salta.
public class IntroScreen extends Screen {
    // Segundos en negro antes de empezar (mientras se leen los primeros fotogramas)
    private static final float BLACK = 0.5f;
    private static final float FADE_IN = 0.9f;
    // Duración de la intro de serie
    private static final float BUILT_IN = 5.5f;
    // Duración del preludio: las letras de "Mojang Studios" sobre negro, antes de la intro
    private static final float PRELUDE = 4.2f;

    private static boolean playedThisSession;

    // ¿Toca intro al abrir el juego? Solo la primera vez que se abre el menú en cada partida, si está activada y si Reimagined
    // Intro no está (si no, saldrían dos intros seguidas)
    public static boolean claimStartup() {
        if (playedThisSession) {
            return false;
        }
        playedThisSession = true;
        return TalesClientConfig.intro() && !ModList.get().isLoaded("reimagined_intro");
    }

    private final boolean replay;
    private final Screen back;
    private IntroFrames frames;
    private boolean triedFrames;
    private long start;
    private long createdAt;
    private long lastFrame;
    private boolean leaving;

    // replay = se vuelve a ver desde los ajustes (al acabar se vuelve a donde estabas si hay un mundo abierto)
    public IntroScreen(boolean replay) {
        super(Component.translatable("menu.comfystales.intro"));
        this.replay = replay;
        this.back = Minecraft.getInstance().screen;
    }

    @Override
    protected void init() {
        if (!triedFrames) {
            triedFrames = true;
            frames = IntroFrames.open();
            createdAt = Util.getMillis();
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        float dt = lastFrame == 0L ? 0.0f : Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        // Mientras se ve la pantalla de carga de Minecraft (el logo de Mojang Studios), esperar en negro
        if (mc.getOverlay() != null) {
            g.fill(0, 0, width, height, 0xFF000000);
            return;
        }
        if (start == 0L && StudioLetters.handoffTime >= 0.0f) {
            // Venimos de la pantalla de carga de Tales con las letras ya en pantalla: el preludio sigue justo desde ahí
            float done = Math.min(StudioLetters.handoffTime, 3.0f);
            StudioLetters.motesShift = StudioLetters.handoffTime - done;
            StudioLetters.handoffTime = -1.0f;
            start = now - Math.round(done * 1000.0f);
        }
        if (start == 0L) {
            // Que estén leídos los primeros fotogramas (como mucho 2 segundos)
            if (frames != null && !frames.primed() && now - createdAt < 2000L) {
                g.fill(0, 0, width, height, 0xFF000000);
                return;
            }
            start = now;
        }
        float t = (now - start) / 1000.0f - PRELUDE;
        if (t < 0.0f) {
            g.fill(0, 0, width, height, 0xFF000000);
            drawStudio(g, t + PRELUDE);
            return;
        }
        if (frames != null) {
            // OJO: el negro de fondo solo aquí. Dibujado antes del panorama 3D (la intro de serie) lo taparía: el panorama no
            // pasaría la prueba de profundidad contra lo que ya hay en pantalla
            g.fill(0, 0, width, height, 0xFF000000);
            renderRecorded(g, t);
        } else {
            renderBuiltIn(g, t, dt);
        }
        // "Pulsa cualquier tecla para saltar", discreto, abajo a la derecha
        float hint = Mth.clamp((t - 1.5f) / 1.0f, 0.0f, 1.0f) * 0.55f;
        if (hint > 0.0f && !leaving) {
            Component text = Component.translatable("menu.comfystales.intro_skip");
            g.drawString(font, text, width - font.width(text) - 10, height - 16, TalesUi.argb(hint, TalesUi.TEXT_DIM), true);
        }
    }

    private void renderRecorded(GuiGraphics g, float t) {
        float ft = t - BLACK;
        if (ft < 0.0f) {
            return;
        }
        int index = (int) (ft * frames.fps());
        frames.show(index);
        if (frames.hasFrame()) {
            drawCover(g, frames.texture(), frames.width(), frames.height(), width, height, TalesUi.smooth(ft / FADE_IN));
        }
        if (ft >= frames.seconds()) {
            finish();
        }
    }

    // La salida de la cueva: la boca de roca se abre desde un punto de luz, la cámara sale girando y el campo de visión se abre
    // hasta quedar igual que el del menú
    private void renderBuiltIn(GuiGraphics g, float t, float dt) {
        float p = Mth.clamp(t / BUILT_IN, 0.0f, 1.0f);
        float e = p * p * (3.0f - 2.0f * p);
        float rest = 1.0f - e;
        float yaw = -48.0f * rest * rest;
        float pitch = 9.0f * rest * rest;
        float fov = (float) Math.toRadians(32.0 + 53.0 * e);
        PanoramaBackdrop.menu().renderView(g, width, height, yaw, pitch, fov, t, dt);
        // La boca de la cueva: negro fuera de un óvalo de borde rocoso que crece; justo en el borde, roca oscura
        float open = TalesUi.smooth((t - 0.2f) / (BUILT_IN * 0.85f));
        float diag = (float) Math.sqrt(width * width + height * height);
        float rx = diag * (0.03f + 0.95f * open * open);
        float ry = rx * 0.62f;
        float cx = width * 0.5f;
        float cy = height * (0.52f + 0.06f * rest);
        for (int y = 0; y < height; y++) {
            float dy = (y - cy) / ry;
            float noise = 1.0f + 0.07f * Mth.sin(y * 0.21f) + 0.05f * Mth.sin(y * 0.057f + 1.3f) + 0.03f * Mth.sin(y * 0.93f);
            float half = Math.abs(dy) >= 1.0f ? 0.0f : rx * (float) Math.sqrt(1.0f - dy * dy) * noise;
            int left = Math.round(cx - half);
            int right = Math.round(cx + half);
            int rock = Math.round(6 + 10 * rest);
            if (half <= 0.0f) {
                g.fill(0, y, width, y + 1, 0xFF000000);
                continue;
            }
            g.fill(0, y, Math.max(0, left - rock), y + 1, 0xFF000000);
            g.fill(Math.min(width, right + rock), y, width, y + 1, 0xFF000000);
            g.fill(Math.max(0, left - rock), y, Math.max(0, left), y + 1, 0xFF120D09);
            g.fill(Math.min(width, right), y, Math.min(width, right + rock), y + 1, 0xFF120D09);
        }
        // Al principio todo está en penumbra (dentro de la cueva) y se va aclarando
        float dark = Mth.clamp(1.0f - t / (BUILT_IN * 0.7f), 0.0f, 1.0f);
        if (dark > 0.0f) {
            g.fill(0, 0, width, height, TalesUi.argb(dark * dark * 0.85f, 0x000000));
        }
        if (p >= 1.0f) {
            finish();
        }
    }

    // Dibuja una imagen llenando la pantalla sin deformarla (recortando lo que sobre), con transparencia
    public static void drawCover(GuiGraphics g, ResourceLocation texture, int texW, int texH, int w, int h, float alpha) {
        if (alpha <= 0.0f || texW <= 0 || texH <= 0) {
            return;
        }
        float screenAspect = w / (float) h;
        float texAspect = texW / (float) texH;
        int uW = texW;
        int vH = texH;
        if (texAspect > screenAspect) {
            uW = Math.round(texH * screenAspect);
        } else {
            vH = Math.round(texW / screenAspect);
        }
        int u = (texW - uW) / 2;
        int v = (texH - vH) / 2;
        RenderSystem.enableBlend();
        g.setColor(1.0f, 1.0f, 1.0f, Mth.clamp(alpha, 0.0f, 1.0f));
        g.blit(texture, 0, 0, w, h, u, v, uW, vH, texW, texH);
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    private void finish() {
        if (leaving) {
            return;
        }
        leaving = true;
        Minecraft mc = Minecraft.getInstance();
        IntroFrames handoff = frames != null && frames.hasFrame() ? frames : null;
        if (handoff == null && frames != null) {
            frames.close();
        }
        frames = null;
        if (replay && mc.level != null) {
            if (handoff != null) {
                handoff.close();
            }
            mc.setScreen(back);
            return;
        }
        // El menú principal sigue desde el último fotograma (o desde la vista del panorama, en la intro de serie)
        StoryTitleScreen.continueFromIntro(handoff);
        mc.setScreen(new StoryTitleScreen());
    }

    // El preludio: "MOJANG" en letras grandes que aparecen una a una (subiendo un poco, con un brillo cálido alrededor), una línea
    // fina que se abre desde el centro, "STUDIOS" debajo con las letras muy separadas, un destello que cruza las letras y unas motas
    // de luz que suben despacio. Al final todo se desvanece agrandándose un poco
    private void drawStudio(GuiGraphics g, float t) {
        float out = 1.0f - TalesUi.smooth((t - (PRELUDE - 0.9f)) / 0.8f);
        if (out > 0.0f) {
            StudioLetters.draw(g, width, height, t, out);
        }
    }

    // Una tecla o clic: durante el preludio salta a la intro; durante la intro, la salta entera
    private void skip() {
        if (start == 0L) {
            return;
        }
        long now = Util.getMillis();
        ComfysTales.LOGGER.info("Intro skipped at {} s", (now - start) / 1000.0f);
        if ((now - start) / 1000.0f < PRELUDE) {
            start = now - Math.round(PRELUDE * 1000.0f);
        } else {
            finish();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        skip();
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        skip();
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void removed() {
        if (frames != null) {
            frames.close();
            frames = null;
        }
        super.removed();
    }
}
