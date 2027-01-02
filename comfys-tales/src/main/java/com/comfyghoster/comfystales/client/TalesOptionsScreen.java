package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.client.gallery.GalleryScreen;
import com.comfyghoster.comfystales.client.intro.IntroScreen;
import com.comfyghoster.comfystales.client.ui.ModLookup;
import com.comfyghoster.comfystales.client.ui.TalesSkin;
import com.comfyghoster.comfystales.client.ui.TalesUi;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.resources.language.LanguageManager;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.CommonLinks;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforgespi.language.IModInfo;

// Los AJUSTES de Comfy's Tales: sustituyen a la pantalla de Opciones de Minecraft (TitleScreenHook) y a sus subpantallas.
// - a la izquierda: el título ("Cuentos de Comfy / Ajustes") y las categorías, en texto como el menú principal
// - a la derecha: un panel con las opciones de la categoría elegida, que se desplaza con la rueda del ratón
// Cada opción es el MISMO botón o deslizador de Minecraft (así guarda y aplica igual que siempre), dibujado con la piel de Tales
// (TalesSkin). Las teclas, el idioma, la apariencia y la lista de mods se hacen aquí mismo con el mismo estilo.
// "Más opciones" reúne los ajustes de los demás mods y, si se abre desde el menú de pausa, los botones que esos mods habían metido
// en la pausa (con icono o sin nombre), ahora con un nombre que se entiende (TalesPause).
public class TalesOptionsScreen extends Screen implements TalesSkin.Skinned {
    public enum Category {
        SOUND("opt_sound"), VIDEO("opt_video"), CONTROLS("opt_controls"), KEYS("opt_keys"), LANGUAGE("opt_language"), CHAT("opt_chat"),
        ACCESS("opt_access"), SKIN("opt_skin"), TALES("opt_tales"), GALLERY("opt_gallery"), COMFYS("opt_comfys"), MORE("opt_more"), BACK("opt_back");

        final String key;

        Category(String key) {
            this.key = key;
        }

        Component label() {
            return Component.translatable("menu.comfystales." + key);
        }
    }

    private static final int ROW_H = 22;

    private final Screen parent;
    private final List<AbstractWidget> pauseWidgets;
    private final List<Category> menu = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private Category category;
    private EditBox search;
    private String searchText = "";

    private long openedAt;
    private long switchedAt;
    private long lastFrame;
    private float scroll;
    private float scrollTarget;
    private int contentHeight;
    private Category hovered;
    private boolean draggingScroll;

    // Dónde ha quedado cada cosa (para el ratón)
    private int menuX, menuTop, itemH, panelX, panelY, panelW, panelH, viewTop, viewBottom;
    private float textScale;

    // Teclas: la que se está cambiando y las pulsadas (como en la pantalla de teclas de NeoForge, con Ctrl/Mayús/Alt)
    private KeyMapping selectedKey;
    // La tecla bajo el ratón (para el recuadro de "quién más usa esta tecla") y cuándo se armó el "restablecer todas"
    private KeyMapping hoveredKey;
    private long resetAllArmedAt;
    // Solo para las pruebas: escribir en el buscador y enseñar el recuadro de una tecla sin mover el ratón
    private KeyMapping devHover;

    void devSearch(String text) {
        if (search != null) {
            search.setValue(text);
        }
    }

    void devHover(KeyMapping key) {
        devHover = key;
    }

    // Un clic de verdad en una entrada de la izquierda
    public void devClickMenu(Category c) {
        mouseClicked(menuX + 5, menuTop + menu.indexOf(c) * itemH + 3, 0);
    }

    void devArmResetAll() {
        resetAllArmedAt = Util.getMillis();
        scrollTarget = maxScroll();
    }
    private InputConstants.Key lastPressedKey = InputConstants.UNKNOWN;
    private InputConstants.Key lastPressedModifier = InputConstants.UNKNOWN;
    private boolean keyHeld;
    private boolean modifierHeld;

    private int oldGuiScale;
    private int oldMipmaps;

    public TalesOptionsScreen(Screen parent) {
        this(parent, Category.SOUND, List.of());
    }

    // pauseWidgets: los botones de otros mods que había en el menú de pausa (vacío si no se viene de la pausa)
    public TalesOptionsScreen(Screen parent, Category initial, List<AbstractWidget> pauseWidgets) {
        super(Component.translatable("menu.comfystales.options_main"));
        this.parent = parent;
        this.category = initial;
        this.pauseWidgets = pauseWidgets;
    }

    // (cada vez que se pone, no solo la primera: si no, tras cambiar los mipmaps, cada visita a otra pantalla recargaba todas las texturas)
    @Override
    public void added() {
        super.added();
        oldMipmaps = Minecraft.getInstance().options.mipmapLevels().get();
    }

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        if (openedAt == 0L) {
            openedAt = Util.getMillis();
            switchedAt = openedAt;
            oldGuiScale = mc.options.guiScale().get();
        }
        menu.clear();
        for (Category c : Category.values()) {
            if (c == Category.COMFYS && !ModList.get().isLoaded("comfyshud")) {
                continue;
            }
            // (desde la pausa, la galería tiene ya su sitio en el primer menú)
            if (c == Category.GALLERY && parent instanceof net.minecraft.client.gui.screens.PauseScreen) {
                continue;
            }
            menu.add(c);
        }
        layout();
        rebuild();
    }

    private void layout() {
        int bar = TalesUi.barHeight(height);
        textScale = Mth.clamp(height / 300.0f, 0.85f, 1.25f);
        menuX = Math.max(18, Math.round(width * 0.06f));
        panelX = Math.max(menuX + Math.round(118 * textScale), Math.round(width * 0.34f));
        panelW = width - panelX - Math.max(14, Math.round(width * 0.05f));
        panelY = bar + 8;
        panelH = height - 2 * bar - 16;
        int headerBottom = headerY() + 12 + Math.round(8 * titleScale()) + 8 + 15;
        int available = height - bar - 8 - (headerBottom + 6);
        itemH = Mth.clamp(available / menu.size(), 10, Math.round(17 * textScale));
        menuTop = headerBottom + 6;
        viewTop = panelY + 30 + (category == Category.MORE || category == Category.KEYS ? 22 : 0);
        viewBottom = panelY + panelH - 6;
    }

    private int headerY() {
        return TalesUi.barHeight(height) + Math.round(height * 0.05f);
    }

    // La palabra grande del título, encogida si no cabe en el hueco de la izquierda (antes del panel)
    private float fitTitle() {
        boolean more = category == Category.MORE && (!pauseWidgets.isEmpty() || parent instanceof net.minecraft.client.gui.screens.PauseScreen);
        int textW = font.width(Component.translatable(more ? "menu.comfystales.more_main" : "menu.comfystales.options_main"));
        return Math.min(titleScale(), Math.max(1.0f, (panelX - menuX - 14) / (float) Math.max(1, textW)));
    }

    // Un texto recortado con puntos suspensivos si no cabe en "room" píxeles
    static Component fit(Font font, Component text, int room) {
        if (font.width(text) <= room) {
            return text;
        }
        return Component.literal(font.plainSubstrByWidth(text.getString(), Math.max(0, room - font.width("..."))) + "...");
    }

    private float titleScale() {
        return Mth.clamp(height / 110.0f, 1.6f, 3.2f);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Las filas de cada categoría

    private void rebuild() {
        for (Row row : rows) {
            for (AbstractWidget widget : row.widgets()) {
                removeWidget(widget);
            }
        }
        rows.clear();
        if (search != null) {
            removeWidget(search);
            search = null;
        }
        layout();
        Minecraft mc = Minecraft.getInstance();
        Options o = mc.options;
        switch (category) {
            case SOUND -> {
                option(o.getSoundSourceOptionInstance(SoundSource.MASTER));
                header("sound_sources");
                for (SoundSource source : SoundSource.values()) {
                    if (source != SoundSource.MASTER) {
                        option(o.getSoundSourceOptionInstance(source));
                    }
                }
                header("sound_more");
                option(o.showSubtitles());
                option(o.directionalAudio());
                option(o.soundDevice());
            }
            case VIDEO -> {
                header("video_screen");
                option(o.fullscreen());
                option(o.guiScale());
                option(o.framerateLimit());
                option(o.enableVsync());
                option(o.gamma());
                option(o.fov());
                header("video_world");
                option(o.renderDistance());
                option(o.simulationDistance());
                option(o.graphicsMode());
                option(o.ambientOcclusion());
                option(o.cloudStatus());
                option(o.particles());
                option(o.entityShadows());
                option(o.biomeBlendRadius());
                option(o.entityDistanceScaling());
                option(o.mipmapLevels());
                option(o.prioritizeChunkUpdates());
                header("video_effects");
                option(o.bobView());
                option(o.screenEffectScale());
                option(o.fovEffectScale());
                option(o.attackIndicator());
                option(o.glintSpeed());
                option(o.glintStrength());
                option(o.showAutosaveIndicator());
                option(o.menuBackgroundBlurriness());
                header("video_advanced");
                action("video_more", "video_more_sub", () -> mc.setScreen(new VideoSettingsScreen(this, mc, o)));
            }
            case CONTROLS -> {
                // (las teclas, lo primero: es lo que más se busca aquí)
                header("controls_keys");
                action("opt_keys", "keys_sub", () -> switchTo(Category.KEYS));
                header("controls_mouse");
                option(o.sensitivity());
                option(o.invertYMouse());
                option(o.mouseWheelSensitivity());
                option(o.discreteMouseScroll());
                option(o.rawMouseInput());
                header("controls_move");
                option(o.toggleCrouch());
                option(o.toggleSprint());
                option(o.autoJump());
                option(o.operatorItemsTab());
            }
            case KEYS -> buildKeys(o);
            case LANGUAGE -> buildLanguages(mc, o);
            case CHAT -> {
                option(o.chatVisibility());
                option(o.chatColors());
                option(o.chatLinks());
                option(o.chatLinksPrompt());
                option(o.chatOpacity());
                option(o.textBackgroundOpacity());
                option(o.chatScale());
                option(o.chatLineSpacing());
                option(o.chatDelay());
                option(o.chatWidth());
                option(o.chatHeightFocused());
                option(o.chatHeightUnfocused());
                option(o.narrator());
                option(o.autoSuggestions());
                option(o.hideMatchedNames());
                option(o.reducedDebugInfo());
                option(o.onlyShowSecureChat());
            }
            case ACCESS -> {
                option(o.narrator());
                option(o.showSubtitles());
                option(o.highContrast());
                option(o.autoJump());
                option(o.menuBackgroundBlurriness());
                option(o.textBackgroundOpacity());
                option(o.backgroundForChatOnly());
                option(o.notificationDisplayTime());
                option(o.bobView());
                option(o.toggleCrouch());
                option(o.toggleSprint());
                option(o.screenEffectScale());
                option(o.fovEffectScale());
                option(o.darknessEffectScale());
                option(o.damageTiltStrength());
                option(o.glintSpeed());
                option(o.glintStrength());
                option(o.hideLightningFlash());
                option(o.darkMojangStudiosBackground());
                option(o.panoramaSpeed());
                option(o.hideSplashTexts());
                option(o.narratorHotkey());
            }
            case SKIN -> {
                header("skin_parts");
                for (PlayerModelPart part : PlayerModelPart.values()) {
                    CycleButton<Boolean> toggle = CycleButton.onOffBuilder(o.isModelPartEnabled(part))
                            .create(0, 0, 10, 20, part.getName(), (button, value) -> o.toggleModelPart(part, value));
                    rows.add(new WidgetRow(part.getName(), toggle));
                }
                header("skin_hand");
                option(o.mainHand());
            }
            case TALES -> {
                header("tales_menu");
                talesToggle(TalesClientConfig.INTRO, "tales_intro");
                talesToggle(TalesClientConfig.LOADING, "tales_loading");
                talesToggle(TalesClientConfig.STORY_MENU, "tales_story_menu");
                action("tales_replay", "tales_replay_sub", () -> mc.setScreen(new IntroScreen(true)));
                header("tales_game");
                talesToggle(TalesClientConfig.SHOW_ABILITY_HUD, "tales_ability_hud");
                talesToggle(TalesClientConfig.FACES, "tales_faces");
                talesToggle(TalesClientConfig.DEER_STEP_ANIMATION, "tales_deer_step");
                talesToggle(TalesClientConfig.ABILITY_ANIMATION, "tales_ability_anim");
                talesToggle(TalesClientConfig.UNDERWEAR_BODY, "tales_underwear");
            }
            case MORE -> buildMore(mc);
            default -> {
            }
        }
        scrollTarget = Mth.clamp(scrollTarget, 0.0f, maxScroll());
        scroll = Mth.clamp(scroll, 0.0f, maxScroll());
    }

    private void option(OptionInstance<?> option) {
        AbstractWidget widget = option.createButton(Minecraft.getInstance().options, 0, 0, 10);
        rows.add(new WidgetRow(Component.literal(option.toString()), widget));
    }

    private void header(String key) {
        rows.add(new HeaderRow(Component.translatable("menu.comfystales." + key)));
    }

    private void action(String key, String subKey, Runnable run) {
        rows.add(new ButtonRow(new RowButton(Component.translatable("menu.comfystales." + key),
                subKey == null ? null : Component.translatable("menu.comfystales." + subKey), null, run)));
    }

    // Un interruptor de una opción del archivo de config de Tales (se guarda al momento)
    private void talesToggle(ModConfigSpec.BooleanValue value, String key) {
        Component label = Component.translatable("menu.comfystales." + key);
        boolean current = TalesClientConfig.SPEC.isLoaded() ? value.get() : value.getDefault();
        CycleButton<Boolean> toggle = CycleButton.onOffBuilder(current).create(0, 0, 10, 20, label, (button, on) -> {
            if (TalesClientConfig.SPEC.isLoaded()) {
                value.set(on);
                TalesClientConfig.SPEC.save();
            }
        });
        toggle.setTooltip(Tooltip.create(Component.translatable("menu.comfystales." + key + "_tip")));
        rows.add(new WidgetRow(label, toggle));
    }

    private void buildKeys(Options o) {
        makeSearch("keys_search");
        String filter = searchText.toLowerCase(Locale.ROOT).trim();
        KeyMapping[] keys = Arrays.copyOf(o.keyMappings, o.keyMappings.length);
        Arrays.sort(keys);
        String last = null;
        for (KeyMapping key : keys) {
            // El buscador mira el nombre de la acción, su grupo, la tecla puesta y el mod que la añade
            if (!filter.isEmpty()) {
                String text = Component.translatable(key.getName()).getString() + " " + Component.translatable(key.getCategory()).getString() + " "
                        + key.getTranslatedKeyMessage().getString() + " " + modOfKey(key);
                if (!text.toLowerCase(Locale.ROOT).contains(filter)) {
                    continue;
                }
            }
            if (!key.getCategory().equals(last)) {
                last = key.getCategory();
                rows.add(new HeaderRow(Component.translatable(last)));
            }
            rows.add(new KeyRow(key));
        }
        if (rows.isEmpty()) {
            header("keys_nothing");
        }
        // Restablecer TODAS: al final, pequeño y con confirmación (hay que pulsar dos veces), para no hacerlo sin querer
        if (filter.isEmpty()) {
            rows.add(new ResetAllRow(o));
        }
    }

    // La caja del buscador (sin borde: una línea debajo), en Más y en Teclas
    private void makeSearch(String hintKey) {
        search = new EditBox(font, panelX + 12, panelY + 28, panelW - 36, 16, Component.translatable("menu.comfystales." + hintKey));
        search.setHint(Component.translatable("menu.comfystales." + hintKey).withStyle(ChatFormatting.DARK_GRAY));
        search.setBordered(false);
        search.setValue(searchText);
        search.setResponder(text -> {
            if (!text.equals(searchText)) {
                searchText = text;
                scrollTarget = 0.0f;
                rebuildKeepSearch();
            }
        });
        addWidget(search);
    }

    // ¿Qué mod añade esta acción? Por su clase (si el mod la hizo propia), por su nombre ("key.<mod>.algo") o por su grupo
    // ("key.categories.<mod>"); si no, es de Minecraft
    static String modOfKey(KeyMapping key) {
        String byClass = key.getClass() != KeyMapping.class ? ModLookup.modName(key.getClass()) : null;
        if (byClass != null) {
            return byClass;
        }
        for (String id : new String[] { key.getName(), key.getCategory() }) {
            for (String part : id.split("[.:_]")) {
                if (part.length() > 2 && !part.equals("key") && !part.equals("keys") && !part.equals("categories") && !part.equals("category")
                        && !part.equals("minecraft")) {
                    Optional<? extends ModContainer> mod = ModList.get().getModContainerById(part);
                    if (mod.isPresent()) {
                        return mod.get().getModInfo().getDisplayName();
                    }
                }
            }
        }
        return "Minecraft";
    }

    private void buildLanguages(Minecraft mc, Options o) {
        option(o.forceUnicodeFont());
        option(o.japaneseGlyphVariants());
        header("language_list");
        LanguageManager manager = mc.getLanguageManager();
        String selected = manager.getSelected();
        manager.getLanguages().forEach((code, info) -> {
            RowButton button = new RowButton(info.toComponent(), Component.literal(code), null, () -> {
                if (!code.equals(manager.getSelected())) {
                    manager.setSelected(code);
                    o.languageCode = code;
                    mc.reloadResourcePacks();
                    o.save();
                }
            });
            button.selected = code.equals(selected);
            rows.add(new ButtonRow(button));
        });
    }

    private void buildMore(Minecraft mc) {
        makeSearch("more_search");
        String filter = searchText.toLowerCase(Locale.ROOT).trim();

        if (filter.isEmpty()) {
            action("more_classic", "more_classic_sub", () -> StoryTitleScreen.openClassicOptions(this));
            // Lo que el menú principal y la pausa de Tales no enseñan: Realms, los botones que otros mods ponen en el menú de Minecraft e informar de fallos
            if (mc.level == null && TalesClientConfig.storyMenu()) {
                action("more_classic_title", "more_classic_title_sub", StoryTitleScreen::openClassicTitle);
            }
            action("more_bugs", "more_bugs_sub", () -> ConfirmLinkScreen.confirmLinkNow(this, CommonLinks.SNAPSHOT_BUGS_FEEDBACK));
        }
        // Los botones de otros mods que estaban en el menú de pausa, ahora con nombre
        List<ButtonRow> buttons = new ArrayList<>();
        for (AbstractWidget widget : pauseWidgets) {
            Component name = TalesPause.nameOf(widget);
            String mod = TalesPause.modOf(widget);
            Component sub = mod != null ? Component.translatable("menu.comfystales.from_mod", mod) : null;
            if (!matches(filter, name.getString(), mod)) {
                continue;
            }
            buttons.add(new ButtonRow(new RowButton(name, sub, TalesPause.hasText(widget) ? null : widget, () -> TalesPause.activate(widget, this))));
        }
        if (!buttons.isEmpty()) {
            header("more_pause_buttons");
            rows.addAll(buttons);
        }
        // Los ajustes de cada mod que tiene pantalla de ajustes
        List<ButtonRow> configs = new ArrayList<>();
        List<IModInfo> mods = new ArrayList<>(ModList.get().getMods());
        mods.sort(Comparator.comparing(info -> info.getDisplayName().toLowerCase(Locale.ROOT)));
        for (IModInfo info : mods) {
            Optional<IConfigScreenFactory> factory;
            try {
                factory = IConfigScreenFactory.getForMod(info);
            } catch (RuntimeException e) {
                continue;
            }
            if (factory.isEmpty() || !matches(filter, info.getDisplayName(), info.getModId())) {
                continue;
            }
            Optional<? extends ModContainer> container = ModList.get().getModContainerById(info.getModId());
            if (container.isEmpty()) {
                continue;
            }
            IConfigScreenFactory f = factory.get();
            ModContainer c = container.get();
            configs.add(new ButtonRow(new RowButton(Component.literal(info.getDisplayName()),
                    Component.literal(info.getModId() + "  ·  " + info.getVersion()), null, () -> {
                        try {
                            mc.setScreen(f.createScreen(c, this));
                        } catch (RuntimeException e) {
                            ComfysTales.LOGGER.warn("Could not open the settings of {}", info.getModId(), e);
                        }
                    })));
        }
        if (!configs.isEmpty()) {
            header("more_mod_settings");
            rows.addAll(configs);
        }
        if (rows.isEmpty()) {
            header("more_nothing");
        }
    }

    private static boolean matches(String filter, String name, String extra) {
        if (filter.isEmpty()) {
            return true;
        }
        return name.toLowerCase(Locale.ROOT).contains(filter) || (extra != null && extra.toLowerCase(Locale.ROOT).contains(filter));
    }

    // Al escribir en el buscador: rehace la lista sin perder la caja de texto (ni el foco)
    private void rebuildKeepSearch() {
        EditBox keep = search;
        search = null;
        for (Row row : rows) {
            for (AbstractWidget widget : row.widgets()) {
                removeWidget(widget);
            }
        }
        rows.clear();
        removeWidget(keep);
        if (category == Category.KEYS) {
            buildKeys(Minecraft.getInstance().options);
        } else {
            buildMore(Minecraft.getInstance());
        }
        removeWidget(search);
        search = keep;
        addWidget(search);
        setFocused(search);
        scroll = 0.0f;
    }

    private void switchTo(Category next) {
        if (next == Category.BACK) {
            onClose();
            return;
        }
        // La galería de capturas es una pantalla aparte (con su ventana estilo Bedrock)
        if (next == Category.GALLERY) {
            Minecraft.getInstance().setScreen(new GalleryScreen(this));
            return;
        }
        if (next == Category.COMFYS) {
            Screen screen = comfysSettings();
            if (screen != null) {
                Minecraft.getInstance().setScreen(screen);
            }
            return;
        }
        if (next == category) {
            return;
        }
        selectedKey = null;
        category = next;
        scroll = 0.0f;
        scrollTarget = 0.0f;
        searchText = "";
        switchedAt = Util.getMillis();
        rebuild();
    }

    private Screen comfysSettings() {
        try {
            return (Screen) Class.forName("com.comfyghoster.comfyshud.client.settings.SettingsScreen").getConstructor(Screen.class)
                    .newInstance(this);
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            return null;
        }
    }

    private float maxScroll() {
        int total = 0;
        for (Row row : rows) {
            total += row.height();
        }
        contentHeight = total;
        return Math.max(0, total - (viewBottom - viewTop));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Dibujo

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Lo dibujo yo en render (sin el desenfoque de Minecraft)
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        float dt = lastFrame == 0L ? 0.0f : Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        float t = (now - openedAt) / 1000.0f;
        float time = TalesUi.seconds();
        int rgb = TalesUi.accent();
        applyLiveChanges(mc);

        // Fondo: el panorama del menú si no hay mundo; con mundo, el juego oscurecido
        if (mc.level == null) {
            PanoramaBackdrop.menu().render(g, width, height, (now % 10000000L) / 1000.0f, dt);
            g.fillGradient(0, 0, width, height, 0x30000000, 0x90000000);
        } else {
            g.fillGradient(0, 0, width, height, 0xA8101410, 0xD0101410);
        }
        TalesUi.sideShade(g, width, height, 0.45f, 0xB0);
        g.fillGradient(0, Math.round(height * 0.6f), width, height, 0x00000000, 0x50000000);

        float appear = TalesUi.smooth(t / 0.6f);
        boolean fromPause = !pauseWidgets.isEmpty() || parent instanceof net.minecraft.client.gui.screens.PauseScreen;
        TalesUi.header(g, font, menuX, headerY(), Component.translatable("menu.comfystales.options_top"),
                Component.translatable(category == Category.MORE && fromPause ? "menu.comfystales.more_main" : "menu.comfystales.options_main"),
                null, fitTitle(), appear, rgb, Math.round(width * 0.22f));
        drawMenu(g, mouseX, mouseY, t, time, rgb);
        hoveredKey = null;
        drawPanel(g, mouseX, mouseY, partialTick, t, rgb);
        if (devHover != null) {
            hoveredKey = devHover;
            mouseX = panelX + panelW / 3;
            mouseY = viewTop + 40;
        }
        if (hoveredKey != null && selectedKey == null) {
            drawKeyUsers(g, hoveredKey, mouseX, mouseY);
        }

        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 400.0f);
        TalesUi.bars(g, width, height, t / 0.5f);
        if (selectedKey != null) {
            Component hint = Component.translatable("menu.comfystales.keys_press");
            g.drawString(font, hint, (width - font.width(hint)) / 2, height - TalesUi.barHeight(height) + (TalesUi.barHeight(height) - 8) / 2,
                    0xFF000000 | TalesUi.GOLD, true);
        }
        g.pose().popPose();
    }

    private void drawMenu(GuiGraphics g, int mouseX, int mouseY, float t, float time, int rgb) {
        Category over = null;
        for (int i = 0; i < menu.size(); i++) {
            Category c = menu.get(i);
            float appear = Mth.clamp((t - 0.15f - i * 0.04f) / 0.35f, 0.0f, 1.0f);
            if (appear <= 0.0f) {
                continue;
            }
            float eased = TalesUi.easeOut(appear);
            int y = menuTop + i * itemH;
            int x = menuX + Math.round((1.0f - eased) * -12.0f);
            boolean isOver = inMenuItem(mouseX, mouseY, i);
            if (isOver) {
                over = c;
            }
            boolean on = c == category || isOver;
            TalesUi.menuItem(g, font, com.comfyghoster.comfystales.client.ui.MenuIcon.of(c.key), c.label(), x, y, textScale, itemH, on, isOver,
                    eased * (c == category || isOver ? 1.0f : 0.85f), c == category ? rgb : 0xFFFFFF, time);
        }
        if (over != null && over != hovered) {
            TalesUi.hover();
        }
        hovered = over;
    }

    private boolean inMenuItem(double mouseX, double mouseY, int index) {
        int y = menuTop + index * itemH;
        return mouseX >= menuX - 10 && mouseX < panelX - 8 && mouseY >= y - 2 && mouseY < y + itemH - 2;
    }

    private void drawPanel(GuiGraphics g, int mouseX, int mouseY, float partialTick, float t, int rgb) {
        float appear = TalesUi.easeOut((t - 0.1f) / 0.45f);
        if (appear <= 0.0f) {
            return;
        }
        float sinceSwitch = (Util.getMillis() - switchedAt) / 1000.0f;
        float sw = TalesUi.easeOut(sinceSwitch / 0.26f);
        // Sin caja: solo una sombra suave que entra desde la derecha, para que las letras se lean sobre el fondo
        TalesUi.rightShade(g, panelX - Math.round(width * 0.08f), width, height, Math.round(0x9A * appear));
        // Título de la categoría (entra deslizándose) con su línea fina y el punto del color de la raza, como el título de la izquierda
        int titleSlide = Math.round((1.0f - sw) * 14.0f);
        g.pose().pushPose();
        g.pose().translate(panelX + 12 + titleSlide, panelY + 9, 0.0f);
        g.pose().scale(1.5f, 1.5f, 1.0f);
        g.drawString(font, category.label(), 0, 0, TalesUi.argb(sw * appear, 0xFFFFFF), true);
        g.pose().popPose();
        TalesUi.fadeLine(g, panelX + 12, panelY + 24, Math.round(panelW * 0.6f), sw * appear * 0.7f, 0xFFFFFF);
        g.fill(panelX + 12, panelY + 23, panelX + 17, panelY + 26, TalesUi.argb(sw * appear, rgb));
        Component sub = Component.translatable("menu.comfystales." + category.key + "_desc");
        int subX = panelX + 12 + Math.round(font.width(category.label()) * 1.5f) + 10;
        if (subX + font.width(sub) < panelX + panelW - 10) {
            g.drawString(font, sub, subX, panelY + 13, TalesUi.argb(sw * appear * 0.8f, TalesUi.TEXT_DIM), true);
        }
        if (search != null) {
            search.setX(panelX + 12);
            search.setY(panelY + 28);
            search.setWidth(panelW - 36);
            search.render(g, mouseX, mouseY, partialTick);
            // Sin caja: una línea debajo (del color de la raza mientras se escribe)
            TalesUi.fadeLine(g, panelX + 10, panelY + 39, panelW - 36, search.isFocused() ? 1.0f : 0.5f, search.isFocused() ? rgb : 0xFFFFFF);
        }

        // Las filas, recortadas a la zona visible
        scroll = Mth.lerp(0.35f, scroll, scrollTarget);
        if (Math.abs(scroll - scrollTarget) < 0.5f) {
            scroll = scrollTarget;
        }
        int rowX = panelX + 12;
        int rowW = panelW - 30;
        g.enableScissor(panelX + 1, viewTop, panelX + panelW - 1, viewBottom);
        int y = viewTop - Math.round(scroll);
        boolean mouseInView = mouseX >= panelX && mouseX < panelX + panelW && mouseY >= viewTop && mouseY < viewBottom;
        int index = 0;
        for (Row row : rows) {
            int h = row.height();
            boolean shown = y + h > viewTop && y < viewBottom;
            // Al cambiar de categoría, las filas entran una detrás de otra, deslizándose desde la derecha
            float rowAppear = TalesUi.easeOut((sinceSwitch - Math.min(index, 14) * 0.03f) / 0.3f);
            int rowSlide = Math.round((1.0f - rowAppear) * 18.0f);
            row.place(rowX + rowSlide, y, rowW, shown);
            if (shown) {
                row.render(g, rowX + rowSlide, y, rowW, mouseInView ? mouseX : -1000, mouseInView ? mouseY : -1000, partialTick,
                        rowAppear * appear);
            }
            y += h;
            index++;
        }
        g.disableScissor();
        // La barra de desplazamiento: una línea fina
        float max = maxScroll();
        if (max > 0.0f) {
            int trackX = panelX + panelW - 7;
            int trackH = viewBottom - viewTop;
            int thumbH = Math.max(16, Math.round(trackH * (trackH / (float) contentHeight)));
            int thumbY = viewTop + Math.round((trackH - thumbH) * (scroll / max));
            g.fill(trackX, viewTop, trackX + 1, viewBottom, 0x24FFFFFF);
            g.fill(trackX - 1, thumbY, trackX + 2, thumbY + thumbH, TalesUi.argb(0.85f, rgb));
        }
    }

    // Lo que hay que aplicar al momento al cambiar ciertas opciones (como hace la pantalla de vídeo de Minecraft)
    private void applyLiveChanges(Minecraft mc) {
        int scale = mc.options.guiScale().get();
        if (scale != oldGuiScale && GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            oldGuiScale = scale;
            mc.resizeDisplay();
        }
    }

    @Override
    public void removed() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.mipmapLevels().get() != oldMipmaps) {
            mc.updateMaxMipLevel(mc.options.mipmapLevels().get());
            mc.delayTextureReload();
        }
        mc.options.save();
        super.removed();
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ratón y teclado

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (selectedKey != null) {
            // Un botón del ratón también se puede asignar a una tecla
            Minecraft.getInstance().options.setKey(selectedKey, InputConstants.Type.MOUSE.getOrCreate(button));
            finishBinding();
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            for (int i = 0; i < menu.size(); i++) {
                if (inMenuItem(mouseX, mouseY, i)) {
                    TalesUi.click();
                    switchTo(menu.get(i));
                    return true;
                }
            }
            // La barra de desplazamiento
            if (maxScroll() > 0.0f && mouseX >= panelX + panelW - 12 && mouseX < panelX + panelW && mouseY >= viewTop && mouseY < viewBottom) {
                draggingScroll = true;
                scrollFromMouse(mouseY);
                return true;
            }
        }
        boolean inView = mouseX >= panelX && mouseX < panelX + panelW && mouseY >= viewTop && mouseY < viewBottom;
        if (search != null && search.isMouseOver(mouseX, mouseY)) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (!inView) {
            setFocused(null);
            return false;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void scrollFromMouse(double mouseY) {
        float max = maxScroll();
        float f = (float) ((mouseY - viewTop) / (double) (viewBottom - viewTop));
        scrollTarget = Mth.clamp(f * max, 0.0f, max);
        scroll = scrollTarget;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScroll) {
            scrollFromMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScroll = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= panelX && mouseX < panelX + panelW && mouseY >= panelY && mouseY < panelY + panelH) {
            // Primero, por si el ratón está sobre un deslizador u otro control que use la rueda
            scrollTarget = Mth.clamp(scrollTarget - (float) scrollY * ROW_H * 1.5f, 0.0f, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (selectedKey != null) {
            InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
            if (lastPressedModifier == InputConstants.UNKNOWN && KeyModifier.isKeyCodeModifier(key)) {
                lastPressedModifier = key;
                modifierHeld = true;
            } else {
                lastPressedKey = key;
                keyHeld = true;
            }
            return true;
        }
        if (search == null || !search.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP) {
                int i = Math.max(0, menu.indexOf(category));
                int step = keyCode == GLFW.GLFW_KEY_DOWN ? 1 : -1;
                int next = i + step;
                // (las que abren otra pantalla se saltan: con las flechas solo se cambia de categoría)
                while (next >= 0 && next < menu.size() && (menu.get(next) == Category.GALLERY || menu.get(next) == Category.COMFYS)) {
                    next += step;
                }
                if (next >= 0 && next < menu.size() && menu.get(next) != Category.BACK) {
                    switchTo(menu.get(next));
                    return true;
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // Igual que la pantalla de teclas de NeoForge: la tecla se asigna al SOLTARLA, para poder combinar Ctrl/Mayús/Alt + tecla.
    // Esc deja la acción sin tecla
    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (selectedKey == null || (Minecraft.ON_OSX && scanCode == 63)) {
            return super.keyReleased(keyCode, scanCode, modifiers);
        }
        Options options = Minecraft.getInstance().options;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            selectedKey.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN);
            options.setKey(selectedKey, InputConstants.UNKNOWN);
        } else {
            InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
            if (lastPressedKey.equals(key)) {
                keyHeld = false;
            } else if (lastPressedModifier.equals(key)) {
                modifierHeld = false;
            }
            if (keyHeld || modifierHeld) {
                return true;
            }
            if (!lastPressedKey.equals(InputConstants.UNKNOWN)) {
                selectedKey.setKeyModifierAndCode(KeyModifier.getKeyModifier(lastPressedModifier), lastPressedKey);
                options.setKey(selectedKey, lastPressedKey);
            } else {
                selectedKey.setKeyModifierAndCode(KeyModifier.NONE, lastPressedModifier);
                options.setKey(selectedKey, lastPressedModifier);
            }
        }
        finishBinding();
        return true;
    }

    private void finishBinding() {
        selectedKey = null;
        lastPressedKey = InputConstants.UNKNOWN;
        lastPressedModifier = InputConstants.UNKNOWN;
        keyHeld = false;
        modifierHeld = false;
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return selectedKey == null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Las filas

    private abstract static class Row {
        int height() {
            return ROW_H;
        }

        List<AbstractWidget> widgets() {
            return List.of();
        }

        // Coloca los controles de la fila (y los esconde si la fila no se ve, para que no reciban clics)
        void place(int x, int y, int w, boolean shown) {
        }

        abstract void render(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, float partialTick, float alpha);
    }

    // El título de un grupo de opciones
    private final class HeaderRow extends Row {
        private final Component text;

        HeaderRow(Component text) {
            this.text = text;
        }

        @Override
        int height() {
            return 18;
        }

        @Override
        void render(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, float partialTick, float alpha) {
            g.drawString(font, text.copy().withStyle(s -> s.withBold(true)), x, y + 6, TalesUi.argb(alpha, TalesUi.GOLD), true);
            int tw = font.width(text) + 6;
            TalesUi.fadeLine(g, x + tw, y + 10, Math.max(0, w - tw), alpha * 0.5f, 0xFFFFFF);
        }
    }

    // Una opción: su nombre a la izquierda y el control de Minecraft (con la piel de Tales) a la derecha
    private final class WidgetRow extends Row {
        private final Component label;
        private final AbstractWidget widget;

        WidgetRow(Component label, AbstractWidget widget) {
            this.label = label;
            this.widget = widget;
            TalesSkin.caption(widget, label.getString());
            addWidget(widget);
        }

        @Override
        List<AbstractWidget> widgets() {
            return List.of(widget);
        }

        @Override
        void place(int x, int y, int w, boolean shown) {
            int split = Math.round(w * 0.5f);
            widget.setX(x + split);
            widget.setY(y + 1);
            widget.setWidth(w - split);
            widget.setHeight(20);
            widget.visible = shown;
        }

        @Override
        void render(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, float partialTick, float alpha) {
            int split = Math.round(w * 0.5f);
            boolean hot = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + ROW_H;
            if (hot) {
                // Sin recuadro: una línea fina del color de la raza bajo la fila
                TalesUi.fadeLine(g, x, y + ROW_H - 1, w, 0.8f, TalesUi.accent());
            }
            Component text = label;
            if (font.width(text) > split - 10) {
                text = Component.literal(font.plainSubstrByWidth(label.getString(), split - 10 - font.width("...")) + "...");
            }
            g.drawString(font, text, x + 2, y + 7, TalesUi.argb(alpha, hot ? 0xFFFFFF : TalesUi.TEXT), true);
            widget.render(g, mouseX, mouseY, partialTick);
        }
    }

    // Una fila que es un botón entero (abrir otra pantalla, un idioma, un mod...)
    private final class ButtonRow extends Row {
        private final RowButton button;

        ButtonRow(RowButton button) {
            this.button = button;
            addWidget(button);
        }

        @Override
        int height() {
            return button.sub != null ? 28 : 24;
        }

        @Override
        List<AbstractWidget> widgets() {
            return List.of(button);
        }

        @Override
        void place(int x, int y, int w, boolean shown) {
            button.setX(x);
            button.setY(y + 2);
            button.setWidth(w);
            button.setHeight(height() - 4);
            button.visible = shown;
        }

        @Override
        void render(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, float partialTick, float alpha) {
            button.render(g, mouseX, mouseY, partialTick);
        }
    }

    // Una acción y su tecla: botón con la tecla (rojo si choca con otra) y botón para volver a la de siempre
    private final class KeyRow extends Row {
        private final KeyMapping key;
        private final Component label;
        private final Button keyButton;
        private final Button resetButton;

        KeyRow(KeyMapping key) {
            this.key = key;
            this.label = Component.translatable(key.getName());
            keyButton = Button.builder(key.getTranslatedKeyMessage(), b -> {
                selectedKey = key;
                lastPressedKey = InputConstants.UNKNOWN;
                lastPressedModifier = InputConstants.UNKNOWN;
            }).build();
            resetButton = Button.builder(Component.translatable("menu.comfystales.keys_reset"), b -> {
                key.setToDefault();
                KeyMapping.resetMapping();
                Minecraft.getInstance().options.save();
            }).build();
            resetButton.setTooltip(Tooltip.create(Component.translatable("menu.comfystales.keys_reset_tip")));
            addWidget(keyButton);
            addWidget(resetButton);
        }

        @Override
        List<AbstractWidget> widgets() {
            return List.of(keyButton, resetButton);
        }

        @Override
        void place(int x, int y, int w, boolean shown) {
            int split = Math.round(w * 0.5f);
            int resetW = 44;
            keyButton.setX(x + split);
            keyButton.setY(y + 1);
            keyButton.setWidth(w - split - resetW - 4);
            resetButton.setX(x + w - resetW);
            resetButton.setY(y + 1);
            resetButton.setWidth(resetW);
            keyButton.visible = shown;
            resetButton.visible = shown;
            resetButton.active = !key.isDefault();
        }

        @Override
        void render(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, float partialTick, float alpha) {
            int split = Math.round(w * 0.5f);
            boolean hot = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + ROW_H;
            if (hot) {
                // Sin recuadro: una línea fina del color de la raza bajo la fila
                TalesUi.fadeLine(g, x, y + ROW_H - 1, w, 0.8f, TalesUi.accent());
            }
            if (hot) {
                hoveredKey = key;
            }
            boolean conflict = false;
            if (!key.isUnbound()) {
                for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
                    if (other != key && key.same(other)) {
                        conflict = true;
                        break;
                    }
                }
            }
            Component text = label;
            if (font.width(text) > split - 10) {
                text = Component.literal(font.plainSubstrByWidth(label.getString(), split - 10 - font.width("...")) + "...");
            }
            g.drawString(font, text, x + 2, y + 7, TalesUi.argb(alpha, conflict ? TalesUi.RED : hot ? 0xFFFFFF : TalesUi.TEXT), true);
            Component keyText = key.getTranslatedKeyMessage();
            if (selectedKey == key) {
                keyText = Component.literal("> ").append(keyText.copy().withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
                        .append(" <").withStyle(ChatFormatting.YELLOW);
            } else if (conflict) {
                keyText = keyText.copy().withStyle(ChatFormatting.RED);
            }
            keyButton.setMessage(keyText);
            keyButton.render(g, mouseX, mouseY, partialTick);
            resetButton.render(g, mouseX, mouseY, partialTick);
        }
    }

    // El recuadro al pasar el ratón por una acción: su tecla y TODAS las acciones (y de qué mod son) que usan esa misma tecla,
    // para ver los choques de un vistazo
    private void drawKeyUsers(GuiGraphics g, KeyMapping key, int mouseX, int mouseY) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(key.getName()).withStyle(ChatFormatting.WHITE));
        lines.add(Component.translatable("menu.comfystales.keys_mod", modOfKey(key)).withStyle(ChatFormatting.GRAY));
        if (key.isUnbound()) {
            lines.add(Component.translatable("menu.comfystales.keys_unbound").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            lines.add(Component.translatable("menu.comfystales.keys_key", key.getTranslatedKeyMessage()).withStyle(ChatFormatting.GOLD));
            List<KeyMapping> others = new ArrayList<>();
            for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
                if (other != key && key.same(other)) {
                    others.add(other);
                }
            }
            if (others.isEmpty()) {
                lines.add(Component.translatable("menu.comfystales.keys_free").withStyle(ChatFormatting.GREEN));
            } else {
                lines.add(Component.translatable("menu.comfystales.keys_shared").withStyle(ChatFormatting.RED));
                for (KeyMapping other : others) {
                    lines.add(Component.literal(" • ").append(Component.translatable(other.getName())).append(Component.literal("  (" + modOfKey(other) + ")")
                            .withStyle(ChatFormatting.GRAY)).withStyle(ChatFormatting.WHITE));
                }
            }
        }
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 300.0f);
        g.renderComponentTooltip(font, lines, mouseX, mouseY);
        g.pose().popPose();
    }

    // "Restablecer todas las teclas": un texto pequeño y apagado al final de la lista. El primer clic lo ARMA (se pone rojo y pide
    // confirmación); solo un segundo clic en los 4 segundos siguientes devuelve todas las teclas a las de siempre
    private final class ResetAllRow extends Row {
        private final Options options;
        private final Button button;

        ResetAllRow(Options options) {
            this.options = options;
            button = Button.builder(Component.empty(), b -> {
                long now = Util.getMillis();
                if (now - resetAllArmedAt < 4000L) {
                    resetAllArmedAt = 0L;
                    for (KeyMapping key : options.keyMappings) {
                        key.setToDefault();
                    }
                    KeyMapping.resetMapping();
                    options.save();
                } else {
                    resetAllArmedAt = now;
                }
            }).build();
            addWidget(button);
        }

        @Override
        int height() {
            return 30;
        }

        @Override
        List<AbstractWidget> widgets() {
            return List.of(button);
        }

        @Override
        void place(int x, int y, int w, boolean shown) {
            Component text = message();
            int bw = font.width(text) + 8;
            button.setX(x + w - bw);
            button.setY(y + 12);
            button.setWidth(bw);
            button.setHeight(14);
            button.visible = shown;
        }

        private Component message() {
            boolean armed = Util.getMillis() - resetAllArmedAt < 4000L;
            return Component.translatable(armed ? "menu.comfystales.keys_reset_all_confirm" : "menu.comfystales.keys_reset_all");
        }

        @Override
        void render(GuiGraphics g, int x, int y, int w, int mouseX, int mouseY, float partialTick, float alpha) {
            boolean armed = Util.getMillis() - resetAllArmedAt < 4000L;
            boolean hot = button.isMouseOver(mouseX, mouseY);
            Component text = message();
            int tx = button.getX() + 4;
            int color = armed ? TalesUi.RED : hot ? TalesUi.TEXT : TalesUi.TEXT_DIM;
            // Sin botón visible: solo el texto pequeño (subrayado al pasar el ratón)
            g.drawString(font, hot || armed ? text.copy().withStyle(ChatFormatting.UNDERLINE) : text, tx, button.getY() + 3,
                    TalesUi.argb(alpha * (armed || hot ? 1.0f : 0.55f), color), false);
        }
    }

    // Un botón de fila con título a la izquierda, una línea pequeña debajo y, si lo hay, un icono (el botón original de otro mod,
    // dibujado en pequeño)
    static final class RowButton extends AbstractButton {
        final Component sub;
        private final AbstractWidget icon;
        private final Runnable action;
        boolean selected;
        private float glow;

        RowButton(Component title, Component sub, AbstractWidget icon, Runnable action) {
            super(0, 0, 10, 20, title);
            this.sub = sub;
            this.icon = icon;
            this.action = action;
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            Minecraft mc = Minecraft.getInstance();
            Font font = mc.font;
            int rgb = TalesUi.accent();
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            boolean hot = active && isHoveredOrFocused();
            // Sin caja, como las opciones de la izquierda: al pasar el ratón (o si está elegida) sale una flechita del color de la
            // raza, el texto se desliza un poco y aparece una línea fina debajo que se apaga hacia la derecha
            float target = hot || selected ? 1.0f : 0.0f;
            glow += (target - glow) * 0.25f;
            int push = Math.round(glow * 5.0f);
            if (glow > 0.02f) {
                TalesUi.arrow(g, x + push - 4, y + h / 2, true, TalesUi.argb(glow, rgb));
                TalesUi.fadeLine(g, x + push, y + h - 2, w - push - 6, glow * (hot ? 1.0f : 0.6f), rgb);
            } else {
                TalesUi.fadeLine(g, x, y + h - 2, w / 2, 0.18f, 0xFFFFFF);
            }
            x += push;
            int textX = x + 6;
            if (icon != null) {
                drawIcon(g, x + 7, y + (h - 16) / 2, partialTick);
                textX = x + 29;
            }
            int titleY = sub != null ? y + 4 : y + (h - 8) / 2;
            int room = x + w - textX - 18;
            g.drawString(font, fit(font, getMessage(), room), textX, titleY, 0xFF000000 | (hot ? 0xFFFFFF : TalesUi.TEXT), true);
            if (sub != null) {
                g.drawString(font, fit(font, sub, room), textX, titleY + 11, 0xFF000000 | TalesUi.TEXT_DIM, false);
            }
            if (selected) {
                Component mark = Component.translatable("menu.comfystales.selected");
                g.drawString(font, mark, x + w - font.width(mark) - 8, y + (h - 8) / 2, 0xFF000000 | rgb, true);
            } else if (hot) {
                g.drawString(font, ">", x + w - 12, y + (h - 8) / 2, 0xFF000000 | rgb, true);
            }
        }

        // El botón original, encogido a 16 x 16 píxeles (sin ratón encima, para que salga en reposo)
        private void drawIcon(GuiGraphics g, int x, int y, float partialTick) {
            int iw = Math.max(1, icon.getWidth());
            int ih = Math.max(1, icon.getHeight());
            float s = Math.min(1.0f, Math.min(16.0f / iw, 16.0f / ih));
            boolean wasVisible = icon.visible;
            try {
                icon.visible = true;
                g.pose().pushPose();
                g.pose().translate(x + (16 - iw * s) / 2.0f, y + (16 - ih * s) / 2.0f, 0.0f);
                g.pose().scale(s, s, 1.0f);
                g.pose().translate(-icon.getX(), -icon.getY(), 0.0f);
                icon.render(g, -10000, -10000, partialTick);
            } catch (RuntimeException e) {
                // Si el dibujo del otro mod falla fuera de su pantalla, se queda sin icono
            } finally {
                g.pose().popPose();
                icon.visible = wasVisible;
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    // El texto de una línea de ayuda (para los nombres sacados de la ayuda de un botón)
    static String plain(FormattedCharSequence sequence) {
        StringBuilder builder = new StringBuilder();
        sequence.accept((index, style, codePoint) -> {
            builder.appendCodePoint(codePoint);
            return true;
        });
        return builder.toString();
    }
}
