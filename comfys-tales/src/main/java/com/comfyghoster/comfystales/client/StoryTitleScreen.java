package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfystales.Race;
import com.comfyghoster.comfystales.Races;
import com.comfyghoster.comfystales.client.intro.IntroFrames;
import com.comfyghoster.comfystales.client.intro.IntroScreen;

import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.ChatOptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.storage.LevelStorageException;
import net.minecraft.world.level.storage.LevelSummary;
import net.neoforged.neoforge.client.gui.ModListScreen;

// El menú principal estilo "modo historia": pantalla completa con aire de cinemática.
// - fondo: el bosque de fantasía (ForestBackdrop), con barras de cine arriba y abajo
// - a la izquierda: el título y la lista de opciones en texto (sin botones de piedra); la primera es "Continuar historia" y
//   abre tu último mundo
// - a la derecha: tu personaje, GRANDE, con la raza que tuviste la última vez (como en la selección de raza). Se gira
//   arrastrando con el clic izquierdo
// Al abrirse, todo aparece poco a poco: fundido desde negro, entran las barras, sale el título y van apareciendo las opciones.
// Hace lo mismo que el menú de Minecraft (mundos, multijugador, opciones, mods, salir) y lo sustituye al abrirlo (TitleScreenHook).
public class StoryTitleScreen extends Screen {
    private static final int GOLD = 0xE9C873;
    private static final int TEXT = 0xE9E6DA;
    private static final int TEXT_DIM = 0xB5B4A6;
    private static final int MOSS_DARK = 0x2E4A1E;
    private static final int MOSS = 0x3F6A2A;
    private static final int MOSS_LIGHT = 0x4F7F33;

    // El fondo es el panorama "menu" (cambiable con /comfystales panorama menu o grabando la intro): PanoramaBackdrop.menu()
    private final RacePreview preview = new RacePreview();
    private final List<Item> items = new ArrayList<>();
    private final Race race;

    private long openedAt;
    private long lastFrame;
    private int selected;
    // Tu último mundo (se busca al abrir; null = aún no se sabe o no hay ninguno)
    private volatile LevelSummary lastWorld;
    private float accentR = 0xE2;
    private float accentG = 0xB6;
    private float accentB = 0x5A;

    // Dónde ha quedado cada cosa en este fotograma (para el ratón)
    private int menuX, menuTop, itemH;
    private float centerX, feetY, blockPx;

    private record Item(String key, Runnable action) {
    }

    // MAIN = el menú principal; OPTIONS = los ajustes (sustituyen a la pantalla de Opciones de Minecraft, TitleScreenHook)
    public enum Mode { MAIN, OPTIONS }

    private final Mode mode;
    // A dónde se vuelve al salir de los ajustes (la pantalla que los abrió)
    private final Screen parent;
    // Los ajustes "clásicos" (la pantalla de Opciones de Minecraft, con paquetes de recursos, dificultad, créditos...) no se
    // sustituyen cuando se abren desde aquí
    private static boolean openingVanillaOptions;

    // Lo que deja la intro (IntroScreen) al acabar: el menú sigue desde ella sin fundido desde negro, y si era una intro grabada, su
    // último fotograma se desvanece poco a poco sobre el panorama mientras aparecen el título y las opciones
    private static boolean pendingIntro;
    private static IntroFrames pendingFrames;
    private boolean fromIntro;
    private IntroFrames handoffFrames;
    private static final float HANDOFF_SECONDS = 1.8f;

    public static void continueFromIntro(IntroFrames lastFrame) {
        if (pendingFrames != null) {
            pendingFrames.close();
        }
        pendingIntro = true;
        pendingFrames = lastFrame;
    }

    // Abre la pantalla de Opciones de Minecraft de siempre (paquetes de recursos, dificultad, créditos...) sin que se sustituya
    public static void openClassicOptions(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        openingVanillaOptions = true;
        mc.setScreen(new OptionsScreen(parent, mc.options));
    }

    private void drawIntroHandoff(GuiGraphics g, int w, int h, float t) {
        if (handoffFrames == null) {
            return;
        }
        float alpha = 1.0f - smooth(t / HANDOFF_SECONDS);
        if (alpha <= 0.0f) {
            handoffFrames.close();
            handoffFrames = null;
            return;
        }
        IntroScreen.drawCover(g, handoffFrames.texture(), handoffFrames.width(), handoffFrames.height(), w, h, alpha);
    }

    @Override
    public void removed() {
        if (handoffFrames != null) {
            handoffFrames.close();
            handoffFrames = null;
        }
        super.removed();
    }

    public StoryTitleScreen() {
        this(Mode.MAIN, null);
    }

    public StoryTitleScreen(Mode mode, Screen parent) {
        super(Component.translatable(mode == Mode.MAIN ? "menu.comfystales.title_top" : "menu.comfystales.options_top"));
        this.mode = mode;
        this.parent = parent;
        Race known = Races.byId(TalesClientConfig.lastRace());
        this.race = known != null ? known : Races.HUMAN;
        int accent = race == Races.ELF ? 0x6BD97A : 0xE2B65A;
        accentR = (accent >> 16) & 255;
        accentG = (accent >> 8) & 255;
        accentB = accent & 255;
    }

    @Override
    protected void init() {
        if (openedAt == 0L) {
            openedAt = Util.getMillis();
            if (pendingIntro && mode == Mode.MAIN) {
                fromIntro = true;
                handoffFrames = pendingFrames;
                pendingIntro = false;
                pendingFrames = null;
            }
            if (mode == Mode.MAIN) {
                findLastWorld();
            }
        }
        // Mira un poco hacia la izquierda, hacia el menú
        preview.targetYaw = LOOK_YAW;
        preview.yaw = LOOK_YAW;
        buildItems();
    }

    // Hacia dónde mira el personaje (grados): de ESPALDAS y en diagonal, mirando hacia la izquierda de la pantalla (el lado del
    // menú). OJO: de espaldas el sentido se invierte respecto a de frente. Con -148 miraba a la DERECHA (comprobado en capturas),
    // así que va con +148. 180 = de espaldas, 90 = de perfil mirando a la izquierda, 148 = de espaldas girado hacia la izquierda
    private static final float LOOK_YAW = 148.0f;

    private void buildItems() {
        Minecraft mc = Minecraft.getInstance();
        items.clear();
        if (mode == Mode.OPTIONS) {
            // Los ajustes: cada opción abre la pantalla de siempre de Minecraft (con su volver a esta lista)
            items.add(new Item("opt_sound", () -> mc.setScreen(new SoundOptionsScreen(this, mc.options))));
            items.add(new Item("opt_video", () -> mc.setScreen(new VideoSettingsScreen(this, mc, mc.options))));
            items.add(new Item("opt_controls", () -> mc.setScreen(new ControlsScreen(this, mc.options))));
            items.add(new Item("opt_language", () -> mc.setScreen(new LanguageSelectScreen(this, mc.options, mc.getLanguageManager()))));
            items.add(new Item("opt_chat", () -> mc.setScreen(new ChatOptionsScreen(this, mc.options))));
            items.add(new Item("opt_access", () -> mc.setScreen(new AccessibilityOptionsScreen(this, mc.options))));
            items.add(new Item("opt_skin", () -> mc.setScreen(new SkinCustomizationScreen(this, mc.options))));
            // Los ajustes de los mods Comfy's (la pantalla de Comfy's HUD, por reflexión: si no está instalado, no sale)
            if (net.neoforged.fml.ModList.get().isLoaded("comfyshud")) {
                items.add(new Item("opt_comfys", () -> {
                    Screen screen = comfysSettings();
                    if (screen != null) {
                        mc.setScreen(screen);
                    }
                }));
            }
            items.add(new Item("opt_classic", () -> {
                openingVanillaOptions = true;
                mc.setScreen(new OptionsScreen(this, mc.options));
            }));
            items.add(new Item("opt_back", this::onClose));
            selected = Mth.clamp(selected, 0, items.size() - 1);
            return;
        }
        items.add(new Item("continue", this::continueStory));
        items.add(new Item("new", () -> CreateWorldScreen.openFresh(mc, this)));
        items.add(new Item("worlds", () -> mc.setScreen(new SelectWorldScreen(this))));
        items.add(new Item("multiplayer", () -> mc.setScreen(mc.options.skipMultiplayerWarning
                ? new JoinMultiplayerScreen(this) : new SafetyScreen(this))));
        items.add(new Item("options", () -> mc.setScreen(new OptionsScreen(this, mc.options))));
        items.add(new Item("mods", () -> mc.setScreen(new ModListScreen(this))));
        items.add(new Item("quit", mc::stop));
        selected = Mth.clamp(selected, 0, items.size() - 1);
    }

    // La pantalla de ajustes de los mods Comfy's (de Comfy's HUD), abierta en la pestaña de Animaciones; null si Pack no está
    private Screen comfysSettings() {
        try {
            return (Screen) Class.forName("com.comfyghoster.comfyshud.client.settings.SettingsScreen").getConstructor(Screen.class)
                    .newInstance(this);
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            return null;
        }
    }

    // Busca el mundo que jugaste más recientemente, sin bloquear el juego
    private void findLastWorld() {
        Minecraft mc = Minecraft.getInstance();
        try {
            mc.getLevelSource().loadLevelSummaries(mc.getLevelSource().findLevelCandidates()).thenAccept(summaries -> {
                LevelSummary best = null;
                for (LevelSummary summary : summaries) {
                    if (summary.isDisabled() || summary.isLocked() || !summary.primaryActionActive()) {
                        continue;
                    }
                    if (best == null || summary.getLastPlayed() > best.getLastPlayed()) {
                        best = summary;
                    }
                }
                lastWorld = best;
            });
        } catch (LevelStorageException e) {
            lastWorld = null;
        }
    }

    // "Continuar historia": abre el último mundo; si no hay ninguno, abre la pantalla de crear uno
    private void continueStory() {
        Minecraft mc = Minecraft.getInstance();
        LevelSummary world = lastWorld;
        if (world == null) {
            CreateWorldScreen.openFresh(mc, this);
            return;
        }
        mc.createWorldOpenFlows().openWorld(world.getLevelId(), () -> mc.setScreen(this));
    }

    // El menú principal no se cierra con Esc cuando no hay mundo (es el menú de inicio); los ajustes sí (vuelven a donde estabas).
    // Con un mundo cargado, Esc SIEMPRE sale: así nunca te quedas atrapado en esta pantalla
    @Override
    public boolean shouldCloseOnEsc() {
        return mode == Mode.OPTIONS || Minecraft.getInstance().level != null;
    }

    @Override
    public void onClose() {
        Minecraft mc = Minecraft.getInstance();
        if (mode == Mode.OPTIONS) {
            // Si la pantalla de origen ya no sirve (nula o es esta misma), con mundo se vuelve al juego
            mc.setScreen(parent == this ? null : parent);
        } else if (mc.level != null) {
            mc.setScreen(null);
        }
    }

    // Esc se atiende aquí de forma explícita, antes de cualquier otra cosa
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && shouldCloseOnEsc()) {
            onClose();
            return true;
        }
        return handleMenuKey(keyCode, scanCode, modifiers);
    }

    // ¿Se está abriendo la pantalla de Opciones clásica desde los ajustes? (entonces TitleScreenHook no la sustituye). Se gasta
    // al preguntar
    static boolean consumeVanillaOptionsFlag() {
        boolean was = openingVanillaOptions;
        openingVanillaOptions = false;
        return was;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Dibujo

    private int barH() {
        return Math.max(12, Math.round(height * 0.07f));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        float dt = lastFrame == 0L ? 0.0f : Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        float t = (now - openedAt) / 1000.0f;
        int w = width;
        int h = height;
        int bar = barH();

        // Colocación: el personaje a la derecha; el título y el menú a la izquierda. Todo se reparte de modo que nada toque las
        // barras negras: abajo queda un margen (BOTTOM_GAP) y arriba otro, y el menú se ajusta al hueco que dejan el título
        // y ese margen
        int gap = Math.max(10, Math.round(h * 0.05f));
        // El personaje SOLO del torso para arriba, de espaldas: las caderas quedan justo bajo el borde de la barra negra de abajo (las
        // piernas se pierden bajo ella, que se dibuja ENCIMA del personaje) y la cabeza queda lejos de la barra de arriba. Del
        // modelo: caderas a 0,75 bloques de los pies y coronilla a 2,0 (1,25 bloques sobre las caderas; 1,32 con margen para el
        // sombrero, la inclinación de la vista y el balanceo)
        int topMargin = bar + Math.max(16, Math.round(h * 0.075f));
        float hipY = h - bar + Math.round(h * 0.012f);
        blockPx = Math.min((hipY - topMargin) / 1.42f, w * 0.4f);
        feetY = hipY + 0.75f * blockPx;
        // Un poco más a la derecha que antes: el texto de créditos va en el centro de la pantalla y no debe montarse con la capa
        centerX = w * 0.79f;
        menuX = Math.max(22, Math.round(w * 0.075f));
        int titleBottom = titleBottom(h, bar);
        int available = (h - bar - gap) - (titleBottom + 8);
        itemH = Mth.clamp(available / items.size(), 13, Math.round(h * 0.062f));
        menuTop = titleBottom + 8 + Math.max(0, (available - itemH * items.size()) / 2);

        preview.elfLook = race == Races.ELF;
        preview.showPedestal = false;
        // De pie y de espaldas (ya no sentado en la roca); el manto del elfo es tela con físicas movida por el viento. El viento
        // sopla hacia el lado izquierdo del personaje y su espalda (en pantalla, hacia la derecha y hacia nosotros)
        preview.sitting = false;
        preview.windyCape = true;
        // Sin las orejas de elfo en el menú principal (solo la capa)
        preview.showEars = false;
        preview.preview = null;
        preview.update(dt);

        // Con un mundo cargado (ajustes desde el menú de pausa) no hay panorama ni personaje: solo el mundo oscurecido
        boolean inWorld = Minecraft.getInstance().level != null;
        if (inWorld) {
            g.fillGradient(0, 0, w, h, 0xB4101410, 0xD0101410);
        } else {
            PanoramaBackdrop.menu().render(g, w, h, t, dt);
            drawIntroHandoff(g, w, h, t);
        }
        int rgb = (Math.round(accentR) << 16) | (Math.round(accentG) << 8) | Math.round(accentB);
        // Velo NEGRO desde abajo y a la izquierda (donde va el texto), sin desenfocar nada. Antes era del color de la raza (verde o
        // dorado) y al usuario no le gustaba: la viñeta va siempre en negro
        g.fillGradient(0, Math.round(h * 0.55f), w, h, 0x00000000, 0x38000000);
        g.fillGradient(0, Math.round(h * 0.62f), w, h, 0x00000000, 0x80000000);
        int shade = Math.round(w * 0.52f);
        for (int x = 0; x < shade; x++) {
            float f = 1.0f - x / (float) shade;
            g.fill(x, 0, x + 1, h, Math.round(0xA0 * f) << 24);
        }
        if (!inWorld) {
            // El personaje de espaldas (ya sin el resplandor de color detrás)
            preview.render(g, centerX, feetY, blockPx, 150.0f);
        }

        drawTitle(g, t, rgb);
        drawMenu(g, mouseX, mouseY, t, rgb);
        // Las barras (y el texto de abajo) van POR ENCIMA del personaje, que se dibuja en 3D más cerca de la pantalla: sin esto el
        // cuerpo taparía la barra negra de abajo
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 2000.0f);
        drawBars(g, t, bar);
        g.pose().popPose();

        // Fundido desde negro (encima de todo)
        float fade = fromIntro ? 1.0f : Mth.clamp(t / 1.1f, 0.0f, 1.0f);
        if (fade < 1.0f) {
            g.pose().pushPose();
            g.pose().translate(0.0f, 0.0f, 2400.0f);
            g.fill(0, 0, w, h, Math.round((1.0f - fade * fade) * 255.0f) << 24);
            g.pose().popPose();
        }
    }

    // El título: una línea pequeña y una palabra enorme, con un brillo dorado y una línea fina debajo
    private void drawTitle(GuiGraphics g, float t, int rgb) {
        float alpha = Mth.clamp((t - 0.6f) / 1.0f, 0.0f, 1.0f);
        if (alpha <= 0.0f) {
            return;
        }
        int bar = barH();
        float slide = (1.0f - alpha) * 10.0f;
        int y = Math.round(height * 0.14f) + bar / 2;
        Component top = Component.translatable(mode == Mode.MAIN ? "menu.comfystales.title_top" : "menu.comfystales.options_top");
        g.drawString(font, top.copy().withStyle(s -> s.withBold(true)), menuX + 2 - Math.round(slide), y, argb(alpha, GOLD), true);
        float s = titleScale(height);
        g.pose().pushPose();
        g.pose().translate(menuX - slide, y + 12, 0.0f);
        g.pose().scale(s, s, 1.0f);
        g.drawString(font, Component.translatable(mode == Mode.MAIN ? "menu.comfystales.title_main" : "menu.comfystales.options_main"), 0, 0, argb(alpha, 0xFFFFFF), true);
        g.pose().popPose();
        int lineY = y + 12 + Math.round(8 * s) + 8;
        int lineW = Math.round(width * 0.30f);
        for (int i = 0; i < lineW; i++) {
            float f = 1.0f - i / (float) lineW;
            g.fill(menuX + i, lineY, menuX + i + 1, lineY + 1, (Math.max(4, Math.round(f * 0xA0 * alpha)) << 24) | 0xFFFFFF);
        }
        g.fill(menuX, lineY - 1, menuX + 5, lineY + 2, argb(alpha, rgb));
        g.drawString(font, Component.translatable(mode == Mode.MAIN ? "menu.comfystales.tagline" : "menu.comfystales.options_tagline"), menuX + 1, lineY + 6, argb(alpha * 0.9f, TEXT_DIM), true);
    }

    // Tamaño de la palabra grande del título y dónde acaba todo el bloque del título (con su frase), para repartir el menú
    private static float titleScale(int h) {
        return Math.max(2.0f, h / 78.0f);
    }

    private int titleBottom(int h, int bar) {
        int y = Math.round(h * 0.14f) + bar / 2;
        int lineY = y + 12 + Math.round(8 * titleScale(h)) + 8;
        return lineY + 6 + 9;
    }

    // Tamaño de las letras del menú: algo más pequeñas que antes
    private float textScale() {
        return Mth.clamp(height / 255.0f, 1.0f, 1.5f);
    }

    private static int argb(float alpha, int rgb) {
        return (Math.max(5, Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255.0f)) << 24) | (rgb & 0xFFFFFF);
    }

    // La lista de opciones: texto grande; la elegida se ilumina, con una flechita y una línea del color de la raza
    private void drawMenu(GuiGraphics g, int mouseX, int mouseY, float t, int rgb) {
        float textScale = textScale();
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            // Van apareciendo una detrás de otra
            float appear = Mth.clamp((t - 1.0f - i * 0.09f) / 0.5f, 0.0f, 1.0f);
            if (appear <= 0.0f) {
                continue;
            }
            float eased = 1.0f - (1.0f - appear) * (1.0f - appear);
            int y = menuTop + i * itemH;
            int x = menuX + Math.round((1.0f - eased) * -14.0f);
            Component label = Component.translatable("menu.comfystales." + item.key());
            int textW = Math.round(font.width(label) * textScale);
            boolean hovered = mouseX >= menuX - 8 && mouseX < menuX + Math.max(textW, Math.round(width * 0.22f)) + 8
                    && mouseY >= y - 3 && mouseY < y + itemH - 3;
            boolean isSelected = i == selected;
            if (hovered && !isSelected) {
                selected = i;
                isSelected = true;
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.4f));
            }
            int color = isSelected ? 0xFFFFFF : TEXT_DIM;
            if (isSelected) {
                // Línea del color de la raza bajo la opción y flecha a su izquierda
                int lineW = textW + 6;
                for (int k = 0; k < lineW; k++) {
                    float f = 1.0f - k / (float) lineW;
                    g.fill(x + k, y + Math.round(8 * textScale) + 3, x + k + 1, y + Math.round(8 * textScale) + 4,
                            (Math.max(4, Math.round(f * 0xC0 * eased)) << 24) | rgb);
                }
                int ax = x - 11 + Math.round((Mth.sin(t * 5.0f) + 1.0f) * 1.2f);
                int ay = y + Math.round(4 * textScale);
                for (int c = 0; c < 4; c++) {
                    g.fill(ax + c, ay - 3 + c, ax + c + 1, ay + 4 - c, argb(eased, rgb));
                }
            }
            g.pose().pushPose();
            g.pose().translate(x, y, 0.0f);
            g.pose().scale(textScale, textScale, 1.0f);
            g.drawString(font, label, 0, 0, argb(eased, color), true);
            g.pose().popPose();
            // Bajo "Continuar historia": el mundo que se abrirá
            if (item.key().equals("continue")) {
                LevelSummary world = lastWorld;
                if (world != null) {
                    // Solo hasta donde empieza la roca: si el nombre es largo, se acorta con puntos suspensivos
                    int startX = x + textW + 8;
                    int room = Math.round(centerX - blockPx * 1.3f) - startX;
                    String name = world.getLevelName();
                    if (font.width(name) > room) {
                        name = room > 24 ? font.plainSubstrByWidth(name, room - font.width("...")) + "..." : "";
                    }
                    if (!name.isEmpty()) {
                        g.drawString(font, name, startX, y + Math.round(4 * textScale) - 4, argb(eased * 0.85f, GOLD), true);
                    }
                }
            }
        }
    }

    private void drawBars(GuiGraphics g, float t, int bar) {
        float open = Mth.clamp(t / 0.9f, 0.0f, 1.0f);
        float ease = 1.0f - (1.0f - open) * (1.0f - open) * (1.0f - open);
        int shown = Math.round(bar * ease);
        g.fill(0, 0, width, shown, 0xFF000000);
        g.fill(0, height - shown, width, height, 0xFF000000);
        if (ease > 0.7f) {
            int ty = height - bar + (bar - 8) / 2;
            g.drawString(font, "Minecraft " + SharedConstants.getCurrentVersion().getName() + "  ·  NeoForge", 10, ty, 0xFF8E8F85, false);
        }
        drawCredit(g, t, bar);
    }

    // "Un modpack de ComfyGhoster": en el CENTRO, un poco por encima de la barra negra de abajo (ya no dentro de ella), que
    // aparece y desaparece muy despacio, una y otra vez
    private void drawCredit(GuiGraphics g, float t, int bar) {
        float alpha = creditAlpha(t);
        if (alpha <= 0.0f) {
            return;
        }
        Component credit = Component.translatable("menu.comfystales.credit");
        float scale = Mth.clamp(height / 430.0f, 1.0f, 1.6f);
        int textW = Math.round(font.width(credit) * scale);
        int x = Math.round((width - textW) / 2.0f);
        int y = height - bar - Math.round(height * 0.035f) - Math.round(9 * scale);
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, credit, 0, 0, argb(alpha * 0.9f, 0xE9E6DA), true);
        g.pose().popPose();
    }

    // Opacidad del texto de créditos: empieza a los 2 s y repite un ciclo de 5 s (antes 9 s: ahora más rápido): sale (1,5 s), se queda
    // (1,75 s), se va (1,5 s) y descansa (0,25 s)
    private static float creditAlpha(float t) {
        if (t < 2.0f) {
            return 0.0f;
        }
        float c = ((t - 2.0f) % CREDIT_CYCLE_SECONDS) / CREDIT_CYCLE_SECONDS;
        if (c < 0.30f) {
            return smooth(c / 0.30f);
        }
        if (c < 0.655f) {
            return 1.0f;
        }
        if (c < 0.955f) {
            return 1.0f - smooth((c - 0.655f) / 0.30f);
        }
        return 0.0f;
    }

    // Duración de cada vuelta de la animación del texto de créditos (segundos)
    private static final float CREDIT_CYCLE_SECONDS = 5.0f;

    private static float smooth(float x) {
        float c = Mth.clamp(x, 0.0f, 1.0f);
        return c * c * (3.0f - 2.0f * c);
    }

    // Sombra suave bajo la roca (sin aro ni dibujo: solo oscurece un poco el suelo para que no flote)
    private void drawShadow(GuiGraphics g) {
        float rx = blockPx * 1.9f;
        float ry = rx * 0.17f;
        float cy = feetY + blockPx * 0.06f;
        for (int i = 0; i < 6; i++) {
            float f = 1.0f - i / 6.0f;
            ellipse(g, centerX, cy, rx * (0.55f + 0.45f * f), ry * (0.55f + 0.45f * f), 0x16000000);
        }
    }

    private static void ellipse(GuiGraphics g, float cx, float cy, float rx, float ry, int color) {
        int ri = Math.round(ry);
        for (int dy = -ri; dy <= ri; dy++) {
            float tt = ry <= 0 ? 0 : dy / ry;
            float half = rx * (float) Math.sqrt(Math.max(0.0f, 1.0f - tt * tt));
            g.fill(Math.round(cx - half), Math.round(cy) + dy, Math.round(cx + half), Math.round(cy) + dy + 1, color);
        }
    }

    private static void ring(GuiGraphics g, float cx, float cy, float rx, float ry, int color) {
        int ri = Math.round(ry);
        float innerRx = rx - 2.0f;
        float innerRy = ry - 1.5f;
        for (int dy = -ri; dy <= ri; dy++) {
            float tt = ry <= 0 ? 0 : dy / ry;
            int outer = Math.round(rx * (float) Math.sqrt(Math.max(0.0f, 1.0f - tt * tt)));
            int inner = 0;
            if (Math.abs(dy) < innerRy) {
                float ti = dy / innerRy;
                inner = Math.round(innerRx * (float) Math.sqrt(Math.max(0.0f, 1.0f - ti * ti)));
            }
            int y = Math.round(cy) + dy;
            if (inner <= 0) {
                g.fill(Math.round(cx) - outer, y, Math.round(cx) + outer, y + 1, color);
            } else {
                g.fill(Math.round(cx) - outer, y, Math.round(cx) - inner, y + 1, color);
                g.fill(Math.round(cx) + inner, y, Math.round(cx) + outer, y + 1, color);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ratón y teclado

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            float textScale = textScale();
            for (int i = 0; i < items.size(); i++) {
                int y = menuTop + i * itemH;
                Component label = Component.translatable("menu.comfystales." + items.get(i).key());
                int textW = Math.round(font.width(label) * textScale);
                if (mouseX >= menuX - 8 && mouseX < menuX + Math.max(textW, Math.round(width * 0.22f)) + 8 && mouseY >= y - 3 && mouseY < y + itemH - 3) {
                    activate(i);
                    return true;
                }
            }
            // Mantener el clic sobre el personaje = girarlo
            if (mouseX > width * 0.5f) {
                preview.dragging = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void activate(int index) {
        selected = index;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
        items.get(index).action().run();
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (preview.dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            preview.yaw -= (float) dragX * 1.4f;
            preview.targetYaw = preview.yaw;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (preview.dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            preview.dragging = false;
            // Al soltar, vuelve a mirar hacia el menú
            preview.targetYaw = preview.nearest(LOOK_YAW);
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private boolean handleMenuKey(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_S) {
            selected = (selected + 1) % items.size();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_W) {
            selected = (selected + items.size() - 1) % items.size();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE) {
            activate(selected);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
