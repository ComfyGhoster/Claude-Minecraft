package com.comfyghoster.comfyshud.client.settings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.ModConfigSpec;

// La pantalla de ajustes de los mods Comfy's, con estilo de Minecraft Bedrock: barra de título arriba y barra de
// estado abajo, botones planos con borde oscuro y relieve (se hunden al pulsarlos), interruptores "I / O" con el verde de Bedrock y títulos
// en mayúsculas gruesas. Con modo claro y modo noche (botón del sol / la luna, arriba): se guarda en la config de Comfy's HUD
// - a la izquierda, las pestañas (con icono y cuántas opciones tiene): "Animaciones" (las de todos los mods juntas) y una por cada mod
// - arriba a la derecha, un buscador (busca en todos los mods a la vez)
// - cada opción: nombre y explicación corta debajo; interruptor (sí/no), deslizador (números) o botón que va cambiando (listas de valores),
//   y un botoncito para volver al valor de siempre. Al dejar el ratón sobre el nombre, la explicación entera
// Con animaciones (la ventana aparece creciendo y se va encogiendo, el contenido entra deslizándose al cambiar de pestaña, el marcador de la
// pestaña elegida se desliza, las bolitas de los interruptores corren, todo se ilumina poco a poco al pasar el ratón y el desplazamiento es
// suave) y sonidos (abrir, cerrar, pasar de pestaña, pulsar, interruptores, deslizadores y un "tic" muy suave al pasar el ratón).
// Lee y cambia la configuración con la API de NeoForge (ConfigAccess): los otros mods no tienen que saber nada de esta pantalla. Se guarda
// al cerrar. Se abre desde el botón "Config" de cualquier mod Comfy's en la lista de mods y desde los ajustes del menú de Comfy's Tales
public class SettingsScreen extends Screen {
    // ---- Colores: dos temas, claro y oscuro (modo noche), los dos con el verde de Bedrock. Al cambiar de uno a otro, los colores se
    // mezclan poco a poco (transición). "T" es el tema de este fotograma
    record Theme(int outline, int window, int panel, int bar, int barLine, int button, int buttonHover, int buttonShadow, int disabledFace,
            int disabledShadow, int accent, int accentHover, int accentShadow, int accentSoft, int accentText, int tabHover, int rowHover,
            int note, int header, int text, int subtext, int disabled, int separator, int restart, int toggleOff, int toggleOnDisabled,
            int track, int trackDisabled, int scrollTrack, int searchFace, int searchHover, int searchShadow, int glyphOff, int highlight) {
        static Theme lerp(Theme a, Theme b, float t) {
            return new Theme(lerpColor(a.outline, b.outline, t), lerpColor(a.window, b.window, t), lerpColor(a.panel, b.panel, t),
                    lerpColor(a.bar, b.bar, t), lerpColor(a.barLine, b.barLine, t), lerpColor(a.button, b.button, t),
                    lerpColor(a.buttonHover, b.buttonHover, t), lerpColor(a.buttonShadow, b.buttonShadow, t),
                    lerpColor(a.disabledFace, b.disabledFace, t), lerpColor(a.disabledShadow, b.disabledShadow, t),
                    lerpColor(a.accent, b.accent, t), lerpColor(a.accentHover, b.accentHover, t), lerpColor(a.accentShadow, b.accentShadow, t),
                    lerpColor(a.accentSoft, b.accentSoft, t), lerpColor(a.accentText, b.accentText, t), lerpColor(a.tabHover, b.tabHover, t),
                    lerpColor(a.rowHover, b.rowHover, t), lerpColor(a.note, b.note, t), lerpColor(a.header, b.header, t),
                    lerpColor(a.text, b.text, t), lerpColor(a.subtext, b.subtext, t), lerpColor(a.disabled, b.disabled, t),
                    lerpColor(a.separator, b.separator, t), lerpColor(a.restart, b.restart, t), lerpColor(a.toggleOff, b.toggleOff, t),
                    lerpColor(a.toggleOnDisabled, b.toggleOnDisabled, t), lerpColor(a.track, b.track, t),
                    lerpColor(a.trackDisabled, b.trackDisabled, t), lerpColor(a.scrollTrack, b.scrollTrack, t),
                    lerpColor(a.searchFace, b.searchFace, t), lerpColor(a.searchHover, b.searchHover, t),
                    lerpColor(a.searchShadow, b.searchShadow, t), lerpColor(a.glyphOff, b.glyphOff, t), lerpColor(a.highlight, b.highlight, t));
        }
    }

    // Claro: piedra cálida con un punto de verde, no blanco puro, para que no canse la vista (la misma paleta en Mod Menu, HUD y Monitor)
    private static final Theme LIGHT = new Theme(0xFF23261F, 0xFFB4B8AB, 0xFFCACDC1, 0xFFBFC3B6, 0xFF8C9184, 0xFFD8DACF, 0xFFE4E6DB,
            0xFF8A8F81, 0xFFBABEB1, 0xFF9EA395, 0xFF3C8527, 0xFF4B9C34, 0xFF1D4D13, 0xFFB2CF9F, 0xFF22561A, 0xFFBBC0B1, 0xFFBDCDAF,
            0xFFBCCBAE, 0xFF383C33, 0xFF20231D, 0xFF4A4F45, 0xFF7F8577, 0xFFADB2A4, 0xFF6E4000, 0xFFBDC1B4, 0xFF8FB07F, 0xFF55594F,
            0xFF858A7C, 0xFFB4B8AB, 0xFFD5D8CC, 0xFFDEE0D5, 0xFFADB1A4, 0xFF585D52, 0x48FFFFFF);
    // Oscuro (modo noche): grises casi negros, botones gris oscuro con sombra negra y el mismo verde
    private static final Theme DARK = new Theme(0xFF0C0C0D, 0xFF262728, 0xFF323334, 0xFF3B3C3D, 0xFF161617, 0xFF4A4B4D, 0xFF5B5C5E,
            0xFF1F2021, 0xFF3A3B3C, 0xFF262728, 0xFF3C8527, 0xFF4B9C34, 0xFF1D4D13, 0xFF2E4727, 0xFF8FD16E, 0xFF3D3E40, 0xFF34432F,
            0xFF2F3D2A, 0xFFD9DADC, 0xFFF2F2F2, 0xFFB1B2B5, 0xFF6A6B6E, 0xFF434446, 0xFFE3A53C, 0xFF242526, 0xFF3F5A37, 0xFF161617,
            0xFF2A2B2C, 0xFF2A2B2C, 0xFF1F2021, 0xFF27292A, 0xFF151516, 0xFF9C9DA0, 0x30FFFFFF);
    private static Theme T = LIGHT;
    // 0 = claro, 1 = oscuro (se desliza entre los dos al cambiar)
    private float themeT = -1.0f;

    // ---- Medidas
    private static final int TAB_H = 26;
    private static final int ROW_H = 28;
    private static final int HEADER_H = 24;
    private static final int CONTROL_W = 120;
    private static final int TOGGLE_W = 30;
    private static final int TOGGLE_H = 14;
    private static final int DONE_W = 90;
    private static final int DONE_H = 20;

    // ---- Tiempos de las animaciones (milisegundos)
    private static final float OPEN_MS = 260.0f;
    private static final float CLOSE_MS = 150.0f;
    private static final float SECTION_MS = 200.0f;
    private static final float TOOLTIP_DELAY_MS = 450.0f;

    // ---- El contenido: secciones (pestañas) con filas
    sealed interface Row permits Header, Note, Option, ModSwitch, HudEditorRow {
    }

    // El botón que abre el editor del HUD (HudEditorScreen), al principio de la pestaña de Comfy's HUD
    record HudEditorRow() implements Row {
    }

    // El interruptor para desactivar el mod entero (solo con Comfy's Mod Menu, ver ModToggle), al principio de la pestaña de cada mod
    record ModSwitch(String modId) implements Row {
    }

    record Header(Component text) implements Row {
    }

    record Note(Component text) implements Row {
    }

    // label/description: los de la sección de Animaciones van escritos a mano (en tu idioma); en las de cada mod, los del propio archivo
    record Option(ConfigAccess.Entry entry, Component label, String description) implements Row {
        String key() {
            return entry.modId() + ":" + entry.dotted();
        }
    }

    record Section(String id, Component title, List<Row> rows, ItemStack icon, int options) {
    }

    private final Screen parent;
    private final List<Section> sections = new ArrayList<>();
    private int selected;
    private EditBox search;
    private List<Row> rows = List.of();
    private double scroll;
    private double scrollTarget;
    // Lo que la pantalla RECUERDA de una vez a otra (mientras el juego siga abierto): la última pestaña y hasta dónde bajaste en cada una.
    // "static": son de la clase, no de cada pantalla, así que siguen ahí aunque la pantalla se cierre y se cree otra nueva
    private static String lastSection;
    // El tamaño de la ventana (en unidades de la interfaz) y cuánto se encoge para caber con la escala de interfaz elegida (1 = entera)
    private static final int WINDOW_W = 560;
    private static final int WINDOW_H = 340;
    private float fit = 1.0f;
    // ¿Ya se había montado esta pantalla? (init se repite al cambiar el tamaño de la ventana)
    private boolean initialized;
    private static final java.util.Map<String, Double> LAST_SCROLL = new java.util.HashMap<>();
    private int tabScroll;
    // Deslizador que se está arrastrando (null si ninguno)
    private Option dragging;
    // La opción de lista de valores (enum) que tiene el ratón encima: con las flechas izquierda/derecha del teclado se cambia su valor
    private Option hoveredEnum;
    // Ancho de cada zona de flecha (anterior / siguiente) a los lados del botón de lista de valores
    private static final int ENUM_ARROW_W = 16;
    private boolean needsGameRestart;
    private boolean needsWorldRestart;
    // Opciones cambiadas desde que se abrió (para la barra de estado)
    private final java.util.Set<String> changed = new java.util.HashSet<>();

    // ---- Animaciones
    private final long openedAt = Util.getMillis();
    private long closingAt = -1;
    private long sectionChangedAt = Long.MIN_VALUE / 2;
    private long lastFrame = Util.getMillis();
    private float dt;
    private float tabMarkerY = Float.NaN;
    private final Map<String, Float> hoverAnim = new HashMap<>();
    private final Map<String, Float> knobAnim = new HashMap<>();
    private String pressedKey;
    private long pressedAt;
    // Lo que hay bajo el ratón (para el "tic" al pasar por encima y el retraso de la explicación)
    private String hoverKey;
    private long lastHoverSound;
    private String tooltipKey;
    private long tooltipSince;
    private long lastSliderSound;

    // ---- Medidas (se calculan en init)
    private int left;
    private int top;
    private int right;
    private int bottom;
    private int tabsLeft;
    private int tabsRight;
    private int tabsTop;
    private int tabsBottom;
    private int contentLeft;
    private int contentRight;
    private int contentTop;
    private int contentBottom;
    private int listLeft;
    private int listRight;
    private int listTop;
    private int listBottom;
    private int footerTop;

    // Sin pestaña pedida (la tecla de los ajustes, I): se abre donde lo dejaste la última vez. La PRIMERA vez tras abrir el juego
    // (lastSection aún vacío) se abre siempre en Comfy's Atmosphere (petición del usuario). Si Atmosphere no está instalado, en la primera pestaña
    public SettingsScreen(Screen parent) {
        this(parent, lastSection != null ? lastSection : "comfysatmosphere");
    }

    // startAt: la pestaña con la que se abre ("animations" o el id de un mod)
    public SettingsScreen(Screen parent, String startAt) {
        this(parent, startAt, false);
    }

    // single = true: el MENÚ INDIVIDUAL de un mod (el botón "Ajustes" de la lista de mods): la misma pantalla, escala y diseño que la
    // tecla de los ajustes, pero solo con la pestaña de ese mod
    public SettingsScreen(Screen parent, String startAt, boolean single) {
        super(Component.translatable("comfyshud.settings.title"));
        this.parent = parent;
        for (String modId : ConfigAccess.comfyMods()) {
            if (single && !modId.equals(startAt)) {
                continue;
            }
            List<Row> modRows = modRows(modId);
            if (modId.equals(com.comfyghoster.comfyshud.ComfysHud.MODID)) {
                modRows.add(0, new HudEditorRow());
            } else if (ModToggle.available() && !modId.equals(ModToggle.MOD_MENU)) {
                // (solo con Comfy's Mod Menu, que es quien apaga los mods; a sí mismo no se puede apagar)
                modRows.add(0, new ModSwitch(modId));
            }
            if (!modRows.isEmpty()) {
                sections.add(section(modId, Component.literal(ConfigAccess.displayName(modId)), modRows));
            }
        }
        // Las animaciones, justo detras de Atmosphere (que va la primera: ConfigAccess.comfyMods)
        if (!single) {
            int at = !sections.isEmpty() && sections.get(0).id().equals("comfysatmosphere") ? 1 : 0;
            sections.add(at, section("animations", Component.translatable("comfyshud.settings.animations"), AnimationCatalog.rows()));
        }
        // Los mods Comfy's desactivados: una pestaña con solo su interruptor, para poder volver a activarlos
        for (String modId : ModToggle.disabledMods()) {
            if (single && !modId.equals(startAt)) {
                continue;
            }
            List<Row> off = new ArrayList<>();
            off.add(new ModSwitch(modId));
            off.add(new Note(Component.translatable("comfyshud.settings.mod_disabled_note")));
            sections.add(section(modId, Component.literal(ConfigAccess.displayName(modId)), off));
        }
        // (el menú de un mod sin opciones, o que no está: una pestaña que lo dice. Sin ninguna, la pantalla no se puede dibujar)
        if (sections.isEmpty()) {
            sections.add(section(startAt, Component.literal(ConfigAccess.displayName(startAt)),
                    List.of(new Note(Component.translatable("comfyshud.settings.no_options")))));
        }
        for (int i = 0; i < sections.size(); i++) {
            if (sections.get(i).id().equals(startAt)) {
                selected = i;
            }
        }
        sound(SoundEvents.UI_TOAST_IN, 1.25f, 0.45f);
    }

    private static Section section(String id, Component title, List<Row> rows) {
        int options = 0;
        for (Row row : rows) {
            if (row instanceof Option) {
                options++;
            }
        }
        return new Section(id, title, rows, new ItemStack(iconOf(id)), options);
    }

    // El icono de cada pestaña (un objeto que recuerda al mod)
    private static Item iconOf(String id) {
        return switch (id) {
            case "animations" -> Items.ARMOR_STAND;
            case "comfyscombat" -> Items.IRON_SWORD;
            case "comfysmovements" -> Items.FEATHER;
            case "comfyscompanions" -> Items.POPPY;
            case "comfysvoice" -> Items.NOTE_BLOCK;
            case "comfysthoughts" -> Items.WRITABLE_BOOK;
            case "comfystales" -> Items.ENCHANTED_BOOK;
            case "comfyscinematics" -> Items.SPYGLASS;
            case "comfyscaptions" -> Items.NAME_TAG;
            case "comfyscritters" -> Items.RABBIT_FOOT;
            case "comfysmelodies" -> Items.MUSIC_DISC_CAT;
            case "comfyspanorama" -> Items.MAP;
            case "comfysquietchat" -> Items.PAPER;
            case "comfysscarymonsters" -> Items.ZOMBIE_HEAD;
            case "comfysvegetation" -> Items.OAK_SAPLING;
            case "comfysworkshop" -> Items.CRAFTING_TABLE;
            case "comfyshud" -> Items.BUNDLE;
            case "comfysatmosphere" -> Items.SUNFLOWER;
            case "comfysclimate" -> Items.CAMPFIRE;
            case "comfyscore" -> Items.BONE;
            default -> Items.BOOK;
        };
    }

    // Todas las opciones de un mod: primero las de tu pantalla, luego las del juego y las de este mundo, con un título por cada grupo del
    // archivo
    private static List<Row> modRows(String modId) {
        List<Row> out = new ArrayList<>();
        net.neoforged.fml.config.ModConfig.Type lastType = null;
        String lastGroup = "";
        for (ConfigAccess.Entry entry : ConfigAccess.entriesOf(modId)) {
            if (entry.type() != lastType) {
                lastType = entry.type();
                lastGroup = "";
                out.add(new Header(Component.translatable(lastType == net.neoforged.fml.config.ModConfig.Type.CLIENT
                        ? "comfyshud.settings.client" : lastType == net.neoforged.fml.config.ModConfig.Type.SERVER
                                ? "comfyshud.settings.server" : "comfyshud.settings.common")));
            }
            String group = entry.path().size() > 1 ? String.join(" · ", entry.path().subList(0, entry.path().size() - 1)) : "";
            if (!group.equals(lastGroup)) {
                lastGroup = group;
                if (!group.isEmpty()) {
                    // El título del grupo: el traducido si el mod lo trae ("<mod>.configuration.<grupo>"); si no, su nombre del archivo
                    String groupKey = modId + ".configuration." + String.join(".", entry.path().subList(0, entry.path().size() - 1));
                    out.add(new Header(net.minecraft.client.resources.language.I18n.exists(groupKey) ? Component.translatable(groupKey)
                            : Component.literal(ConfigAccess.humanize(group))));
                }
            }
            out.add(new Option(entry, ConfigAccess.label(entry), ConfigAccess.description(entry)));
        }
        return out;
    }

    @Override
    protected void init() {
        // (si se vuelve a montar, por ejemplo al cambiar el tamaño de la ventana, se guarda antes dónde estabas; la primera vez no, que
        // aún no has bajado nada y se borraría lo recordado)
        if (initialized) {
            remember();
        }
        // La ventana se diseña siempre a su tamaño (WINDOW_W x WINDOW_H) y, si con la escala de interfaz del juego no cabe en la pantalla, se
        // encoge ENTERA, en proporción (fit), en vez de apretujar las pestañas y las opciones
        int w = WINDOW_W;
        int h = WINDOW_H;
        fit = fitScale();
        left = (width - w) / 2;
        top = (height - h) / 2;
        right = left + w;
        bottom = top + h;
        footerTop = bottom - 30;
        int tabW = Mth.clamp(w * 30 / 100, 112, 150);
        tabsLeft = left + 8;
        tabsRight = tabsLeft + tabW;
        tabsTop = top + 34;
        tabsBottom = footerTop - 6;
        contentLeft = tabsRight + 8;
        contentRight = right - 8;
        contentTop = top + 34;
        contentBottom = footerTop - 6;
        listLeft = contentLeft + 6;
        listRight = contentRight - 6;
        listTop = contentTop + 36;
        listBottom = contentBottom - 4;
        String query = search == null ? "" : search.getValue();
        int searchW = Math.min(170, w * 34 / 100);
        // (sin borde propio: el cuadro lo dibujamos nosotros, al estilo Bedrock)
        search = new EditBox(font, right - 8 - searchW + 18, top + 9, searchW - 22, 12, Component.translatable("comfyshud.settings.search"));
        search.setBordered(false);
        // (sin sombra: sobre el fondo claro las letras se veían dobles)
        search.setTextShadow(false);
        search.setValue(query);
        search.setResponder(text -> refresh());
        // (se dibuja a mano, dentro de la animación de la ventana; aquí solo recibe el teclado y el ratón)
        addWidget(search);
        refresh();
        restoreScroll();
        initialized = true;
    }

    // Apunta la pestaña en la que estás y hasta dónde has bajado en ella (no mientras buscas: eso no es una pestaña)
    private void remember() {
        if (sections.isEmpty() || selected >= sections.size()) {
            return;
        }
        lastSection = sections.get(selected).id();
        if (rows != null && !searching()) {
            LAST_SCROLL.put(lastSection, scrollTarget);
        }
    }

    // Vuelve a bajar hasta donde lo dejaste en esta pestaña (si ahora es más corta, se ajusta sola al dibujar)
    private void restoreScroll() {
        if (!searching()) {
            double remembered = LAST_SCROLL.getOrDefault(sections.get(selected).id(), 0.0);
            scroll = remembered;
            scrollTarget = remembered;
        }
    }

    private int searchBoxLeft() {
        return search.getX() - 18;
    }

    private int searchBoxRight() {
        return search.getX() + search.getWidth() + 4;
    }

    private void refresh() {
        String query = search == null ? "" : normalize(search.getValue().trim());
        if (query.isEmpty()) {
            rows = sections.get(selected).rows();
        } else {
            // Busca en todas las pestañas a la vez, sin repetir: las de Animaciones (con nombre y explicación en tu idioma) salen primero y
            // ya no se repiten en la de su mod
            List<Row> found = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (Section section : sections) {
                boolean headerAdded = false;
                for (Row row : section.rows()) {
                    if (row instanceof Option option && matches(option, query) && seen.add(option.key())) {
                        if (!headerAdded) {
                            found.add(new Header(section.title()));
                            headerAdded = true;
                        }
                        found.add(option);
                    }
                }
            }
            if (found.isEmpty()) {
                found.add(new Note(Component.translatable("comfyshud.settings.no_results")));
            }
            rows = found;
        }
        scroll = 0.0;
        scrollTarget = 0.0;
    }

    private boolean searching() {
        return search != null && !search.getValue().isBlank();
    }

    private static boolean matches(Option option, String query) {
        return normalize(option.label().getString()).contains(query) || normalize(option.entry().key()).contains(query)
                || normalize(option.description()).contains(query);
    }

    private static String normalize(String text) {
        return java.text.Normalizer.normalize(text.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    // ---- Medidas de las filas

    private int heightOf(Row row) {
        return switch (row) {
            case Header h -> HEADER_H;
            case Note n -> font.split(n.text(), listRight - listLeft - 16).size() * 10 + 12;
            case Option o -> ROW_H;
            case HudEditorRow e -> ROW_H;
            case ModSwitch m -> ROW_H + 12;
        };
    }

    private int contentHeight() {
        int total = 0;
        for (Row row : rows) {
            total += heightOf(row);
        }
        return total + 4;
    }

    private double maxScroll() {
        return Math.max(0, contentHeight() - (listBottom - listTop));
    }

    private int visibleTabs() {
        return Math.max(1, (tabsBottom - tabsTop - 4) / TAB_H);
    }

    private int controlRight() {
        return listRight - 8;
    }

    private int controlLeft() {
        return controlRight() - CONTROL_W;
    }

    // Dónde va el botoncito de "volver al valor de siempre" (a la izquierda del control, que es más estrecho si es un interruptor)
    private int resetX(Object value) {
        return value instanceof Boolean ? controlRight() - TOGGLE_W - 22 : controlLeft() - 20;
    }

    private int doneX() {
        return right - 8 - DONE_W;
    }

    private int doneY() {
        return footerTop + 5;
    }

    // ---- Animaciones

    private static float clamp01(float v) {
        return Mth.clamp(v, 0.0f, 1.0f);
    }

    private static float easeOut(float t) {
        float q = 1.0f - t;
        return 1.0f - q * q * q;
    }

    // Se pasa un poco y vuelve (la ventana "rebota" al aparecer)
    private static float easeOutBack(float t) {
        float c1 = 1.4f;
        float c3 = c1 + 1.0f;
        float q = t - 1.0f;
        return 1.0f + c3 * q * q * q + c1 * q * q;
    }

    private float openProgress() {
        return clamp01((Util.getMillis() - openedAt) / OPEN_MS);
    }

    private float closeProgress() {
        return closingAt < 0 ? 0.0f : clamp01((Util.getMillis() - closingAt) / CLOSE_MS);
    }

    private float windowScale() {
        float open = 0.9f + 0.1f * easeOutBack(openProgress());
        return open * (1.0f - 0.06f * easeOut(closeProgress())) * fit;
    }

    // Cuánto hay que encoger la ventana para que quepa (con un margen de 8 a cada lado). Se redondea para que cada píxel de la ventana
    // caiga en píxeles enteros de la pantalla: así el texto se ve nítido, como en la pantalla del inventario
    private float fitScale() {
        float wanted = Math.min(1.0f, Math.min((width - 16) / (float) WINDOW_W, (height - 16) / (float) WINDOW_H));
        if (wanted >= 1.0f || minecraft == null) {
            return 1.0f;
        }
        double gui = minecraft.getWindow().getGuiScale();
        float rounded = (float) (Math.max(1.0, Math.round(wanted * gui)) / gui);
        if (rounded > wanted + 0.01f) {
            rounded = (float) (Math.max(1.0, Math.floor(wanted * gui)) / gui);
        }
        return Math.min(1.0f, rounded);
    }

    private float windowAlpha() {
        return clamp01(openProgress() * 1.8f) * (1.0f - closeProgress());
    }

    // Va acercando un valor animado (0 a 1) a su objetivo; "seconds" = lo que tarda en recorrerlo entero
    private float approach(Map<String, Float> map, String key, float target, float seconds) {
        float current = map.getOrDefault(key, target);
        float step = dt / seconds;
        current = current < target ? Math.min(target, current + step) : Math.max(target, current - step);
        map.put(key, current);
        return current;
    }

    private float hover(String key, boolean over) {
        return approach(hoverAnim, key, over ? 1.0f : 0.0f, 0.12f);
    }

    // Lo hundido que está un botón recién pulsado (1 al pulsar, vuelve a 0 en 0,15 s)
    private float pressed(String key) {
        if (!key.equals(pressedKey)) {
            return 0.0f;
        }
        return 1.0f - clamp01((Util.getMillis() - pressedAt) / 150.0f);
    }

    private void press(String key) {
        pressedKey = key;
        pressedAt = Util.getMillis();
    }

    // Pasa el ratón (en la pantalla) a las medidas de la ventana sin escalar (mientras crece o se encoge)
    private double unscaleX(double mouseX) {
        float cx = (left + right) / 2.0f;
        return cx + (mouseX - cx) / windowScale();
    }

    private double unscaleY(double mouseY) {
        float cy = (top + bottom) / 2.0f;
        return cy + (mouseY - cy) / windowScale();
    }

    // ---- Dibujo

    @Override
    public void render(GuiGraphics graphics, int screenMouseX, int screenMouseY, float partialTick) {
        long now = Util.getMillis();
        dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        // El tema: se desliza hacia el elegido (claro u oscuro) en 0,3 s, mezclando los colores
        float themeTarget = com.comfyghoster.comfyshud.Config.SETTINGS_DARK_MODE.get() ? 1.0f : 0.0f;
        themeT = themeT < 0.0f ? themeTarget
                : themeT < themeTarget ? Math.min(themeTarget, themeT + dt / 0.3f) : Math.max(themeTarget, themeT - dt / 0.3f);
        T = Theme.lerp(LIGHT, DARK, themeT * themeT * (3.0f - 2.0f * themeT));
        renderBackground(graphics, screenMouseX, screenMouseY, partialTick);
        int mouseX = (int) Math.floor(unscaleX(screenMouseX));
        int mouseY = (int) Math.floor(unscaleY(screenMouseY));
        float alpha = windowAlpha();
        float scale = windowScale();
        float cx = (left + right) / 2.0f;
        float cy = (top + bottom) / 2.0f;
        String hoveredInteractive = null;

        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy, 0.0f);
        graphics.pose().scale(scale, scale, 1.0f);
        graphics.pose().translate(-cx, -cy, 0.0f);
        graphics.setColor(1.0f, 1.0f, 1.0f, alpha);

        drawWindow(graphics);
        boolean overTheme = drawTitleBar(graphics, mouseX, mouseY, partialTick);
        String tab = renderTabs(graphics, mouseX, mouseY, alpha);
        hoveredEnum = null;
        ContentHit content = renderContent(graphics, mouseX, mouseY);
        boolean overDone = renderFooter(graphics, mouseX, mouseY);

        graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        graphics.pose().popPose();

        if (tab != null) {
            hoveredInteractive = tab;
        } else if (overTheme) {
            hoveredInteractive = "theme";
            if (closingAt < 0) {
                graphics.renderTooltip(font, Component.translatable(darkMode() ? "comfyshud.settings.theme_light"
                        : "comfyshud.settings.theme_dark"), screenMouseX, screenMouseY);
            }
        } else if (overDone) {
            hoveredInteractive = "done";
        } else if (content.control() != null) {
            hoveredInteractive = content.control();
        }
        hoverTick(hoveredInteractive);

        // La explicación entera de la opción, al dejar el ratón un momento sobre su nombre
        String key = content.label() != null ? content.label().key() : null;
        if (key == null || !key.equals(tooltipKey)) {
            tooltipKey = key;
            tooltipSince = now;
        }
        if (content.label() != null && dragging == null && closingAt < 0 && now - tooltipSince > TOOLTIP_DELAY_MS) {
            renderOptionTooltip(graphics, content.label(), screenMouseX, screenMouseY);
        }
        if (closingAt >= 0 && closeProgress() >= 1.0f) {
            finishClose();
        }
    }

    // Un "tic" muy suave al pasar el ratón por algo que se puede pulsar (una vez al entrar, no mientras sigue encima)
    private void hoverTick(String key) {
        if (key != null && !key.equals(hoverKey) && Util.getMillis() - lastHoverSound > 40 && openProgress() >= 1.0f && closingAt < 0) {
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.9f, 0.07f);
            lastHoverSound = Util.getMillis();
        }
        hoverKey = key;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        // Oscurece un poco lo de detrás (aparece y se va con la ventana)
        int dim = Math.round(0x70 * windowAlpha());
        graphics.fill(0, 0, width, height, dim << 24 | 0x0E0B16);
    }

    // La ventana: borde oscuro, fondo lavanda, una sombra debajo, y las dos columnas
    private void drawWindow(GuiGraphics g) {
        Round.fill(g, left + 3, top + 4, right + 3, bottom + 4, 5, 0x55000000);
        Round.fill(g, left - 1, top - 1, right + 1, bottom + 1, 5, T.outline());
        Round.fill(g, left, top, right, bottom, 4, T.window());
        // Barras de arriba y abajo
        Round.top(g, left, top, right, top + 26, 4, T.bar());
        g.fill(left, top + 26, right, top + 27, T.barLine());
        Round.bottom(g, left, footerTop, right, bottom, 4, T.bar());
        g.fill(left, footerTop - 1, right, footerTop, T.barLine());
        // Columnas (con su borde)
        panel(g, tabsLeft, tabsTop, tabsRight, tabsBottom);
        panel(g, contentLeft, contentTop, contentRight, contentBottom);
    }

    private static void panel(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Round.fill(g, x0 - 1, y0 - 1, x1 + 1, y1 + 1, 3, T.barLine());
        Round.fill(g, x0, y0, x1, y1, 2, T.panel());
    }

    // El botón del modo claro / noche (a la izquierda del buscador): un sol en modo claro, una luna en modo noche
    private int themeX() {
        return searchBoxLeft() - 28;
    }

    private boolean overThemeButton(double mouseX, double mouseY) {
        return mouseX >= themeX() && mouseX < themeX() + 22 && mouseY >= top + 3 && mouseY < top + 22;
    }

    private static boolean darkMode() {
        return com.comfyghoster.comfyshud.Config.SETTINGS_DARK_MODE.get();
    }

    private void toggleTheme() {
        boolean dark = !darkMode();
        com.comfyghoster.comfyshud.Config.SETTINGS_DARK_MODE.set(dark);
        com.comfyghoster.comfyshud.Config.SETTINGS_DARK_MODE.save();
        press("theme");
        sound(SoundEvents.UI_BUTTON_CLICK.value(), dark ? 0.8f : 1.3f, 0.5f);
        sound(SoundEvents.AMETHYST_BLOCK_CHIME, dark ? 0.7f : 1.4f, 0.6f);
    }

    // Arriba: una rayita verde, el título en mayúsculas gruesas, el botón de modo claro / noche y el buscador. Devuelve si el ratón está
    // sobre el botón del modo
    private boolean drawTitleBar(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(left + 8, top + 7, left + 11, top + 20, T.accent());
        int titleRoom = themeX() - 8 - (left + 16);
        String titleText = title.getString().toUpperCase(Locale.ROOT);
        float titleScale = font.width(Component.literal(titleText).withStyle(ChatFormatting.BOLD)) * 1.25f <= titleRoom ? 1.25f : 1.0f;
        heading(g, titleText, left + 16, top + (titleScale > 1.0f ? 9 : 10), titleScale, T.text());
        // Sol / luna (la luna gira un poco al aparecer: la transición entre modos)
        boolean overTheme = overThemeButton(mouseX, mouseY);
        float sink = pressed("theme");
        drawButton(g, themeX(), top + 3, 22, 19, hover("theme", overTheme), sink, false, true);
        int iy = top + 7 + Math.round(2 * sink);
        float night = themeT * themeT * (3.0f - 2.0f * themeT);
        if (night < 0.5f) {
            drawIcon(g, SUN, themeX() + 7, iy, withAlpha(0xFFF2B51F, 1.0f - night * 2.0f));
        } else {
            drawIcon(g, MOON, themeX() + 8, iy, withAlpha(0xFFC9D6FF, night * 2.0f - 1.0f));
        }
        // (el texto del buscador y su pista siguen el tema)
        search.setTextColor(T.text());
        search.setHint(Component.translatable("comfyshud.settings.search").withStyle(s -> s.withColor(T.subtext() & 0xFFFFFF)));
        // El cuadro del buscador (blanco con borde oscuro y una sombrita dentro arriba), con su lupa
        int x0 = searchBoxLeft();
        int x1 = searchBoxRight();
        int y0 = top + 5;
        int y1 = top + 21;
        boolean focused = search.isFocused();
        float h = hover("search", mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1);
        Round.fill(g, x0, y0, x1, y1, 2, focused ? T.accent() : T.outline());
        Round.fill(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, 1, lerpColor(T.searchFace(), T.searchHover(), h));
        g.fill(x0 + 1 + 1, y0 + 1, x1 - 1 - 1, y0 + 2, T.searchShadow());
        if (focused) {
            g.fill(x0 + 1 + 1, y1 - 2, x1 - 1 - 1, y1 - 1, T.accentSoft());
        }
        drawIcon(g, MAGNIFIER, x0 + 5, y0 + 4, focused ? T.accent() : T.subtext());
        search.render(g, mouseX, mouseY, partialTick);
        return overTheme;
    }

    // Texto en mayúsculas y negrita, a la escala que se pida (los títulos)
    private void heading(GuiGraphics g, String text, int x, int y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, Component.literal(text.toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD), 0, 0, color, false);
        g.pose().popPose();
    }

    // Las pestañas: icono, nombre y cuántas opciones tiene. El marcador de la elegida se desliza de una a otra. Devuelve la pestaña bajo el
    // ratón (para el "tic")
    private String renderTabs(GuiGraphics g, int mouseX, int mouseY, float alpha) {
        int visible = visibleTabs();
        tabScroll = Mth.clamp(tabScroll, 0, Math.max(0, sections.size() - visible));
        int x0 = tabsLeft + 3;
        int x1 = tabsRight - 3;
        int y0 = tabsTop + 3;
        boolean searching = searching();
        String hovered = null;
        clip(g, tabsLeft, tabsTop + 1, tabsRight, tabsBottom - 1);
        // El marcador de la pestaña elegida (lavanda con borde morado), que se desliza
        float target = y0 + (selected - tabScroll) * TAB_H;
        tabMarkerY = Float.isNaN(tabMarkerY) ? target : tabMarkerY + (target - tabMarkerY) * Math.min(1.0f, dt * 16.0f);
        float marker = approach(hoverAnim, "tab-marker", searching ? 0.0f : 1.0f, 0.15f);
        if (marker > 0.01f) {
            int my = Math.round(tabMarkerY);
            Round.fill(g, x0, my, x1, my + TAB_H - 2, 2, withAlpha(T.accent(), marker));
            Round.fill(g, x0 + 1, my + 1, x1 - 1, my + TAB_H - 3, 1, withAlpha(T.accentSoft(), marker));
            g.fill(x0 + 1, my + 1, x0 + 3, my + TAB_H - 3, withAlpha(T.accent(), marker));
        }
        for (int i = tabScroll; i < sections.size() && i < tabScroll + visible; i++) {
            Section section = sections.get(i);
            int y = y0 + (i - tabScroll) * TAB_H;
            boolean over = mouseX >= x0 && mouseX < x1 && mouseY >= y && mouseY < y + TAB_H - 2 && mouseY < tabsBottom;
            float h = hover("tab:" + i, over && (i != selected || searching));
            if (h > 0.01f) {
                Round.fill(g, x0, y, x1, y + TAB_H - 2, 2, withAlpha(T.tabHover(), h));
            }
            if (over) {
                hovered = "tab:" + i;
            }
            boolean sel = i == selected && !searching;
            // (los objetos no se pueden hacer transparentes: salen cuando la ventana ya es casi opaca)
            if (alpha > 0.9f) {
                g.renderItem(section.icon(), x0 + 6, y + 4);
            }
            int textX = x0 + 27;
            int room = x1 - textX - 3;
            // (un nombre que no cabe se encoge un poco, como mucho al 75 %, en vez de cortarse)
            String title = section.title().getString();
            float fit = Mth.clamp(room / (float) Math.max(1, font.width(title)), 0.75f, 1.0f);
            g.pose().pushPose();
            g.pose().translate(textX, y + 4 + (1.0f - fit) * 4.0f, 0.0f);
            g.pose().scale(fit, fit, 1.0f);
            g.drawString(font, font.plainSubstrByWidth(title, Mth.ceil(room / fit)), 0, 0, sel ? T.accentText() : T.text(), false);
            g.pose().popPose();
            Component count = Component.translatable("comfyshud.settings.options_count", section.options());
            g.drawString(font, font.plainSubstrByWidth(count.getString(), room), textX, y + 14, T.subtext(), false);
            if (i == 0) {
                // (una rayita separa Animaciones de los mods)
                g.fill(x0 + 4, y + TAB_H - 1, x1 - 4, y + TAB_H, T.separator());
            }
        }
        g.disableScissor();
        // Barra de las pestañas, si no caben
        if (sections.size() > visible) {
            int track = tabsBottom - tabsTop - 6;
            int knob = Math.max(14, track * visible / sections.size());
            int ky = tabsTop + 3 + (track - knob) * tabScroll / Math.max(1, sections.size() - visible);
            g.fill(tabsRight - 3, ky, tabsRight - 1, ky + knob, T.buttonShadow());
        }
        return hovered;
    }

    // Lo que hay bajo el ratón en la lista: la opción cuyo nombre se señala (para su explicación) y el control que se puede pulsar
    private record ContentHit(Option label, String control) {
    }

    private ContentHit renderContent(GuiGraphics g, int mouseX, int mouseY) {
        // El título de la pestaña (grande, en mayúsculas gruesas) y debajo cuántas opciones tiene
        float section = easeOut(clamp01((Util.getMillis() - sectionChangedAt) / SECTION_MS));
        int shift = Math.round((1.0f - section) * 14.0f);
        Component heading;
        Component sub;
        if (searching()) {
            int found = 0;
            for (Row row : rows) {
                if (row instanceof Option) {
                    found++;
                }
            }
            heading = Component.translatable("comfyshud.settings.results");
            sub = Component.translatable("comfyshud.settings.options_count", found);
        } else {
            Section current = sections.get(selected);
            heading = current.title();
            sub = Component.translatable("comfyshud.settings.options_count", current.options());
        }
        clip(g, contentLeft, contentTop, contentRight, contentBottom);
        String headingText = heading.getString();
        float headingScale = 1.5f;
        int room = (int) ((listRight - listLeft - 4) / headingScale);
        if (font.width(Component.literal(headingText.toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD)) > room) {
            headingScale = 1.0f;
        }
        heading(g, headingText, listLeft + 2 + shift, contentTop + 7, headingScale, T.text());
        g.drawString(font, sub, listLeft + 2 + shift, contentTop + 22, T.subtext(), false);
        g.fill(listLeft, listTop - 3, listRight, listTop - 2, T.separator());
        g.disableScissor();

        // Desplazamiento suave
        scrollTarget = Mth.clamp(scrollTarget, 0.0, maxScroll());
        scroll += (scrollTarget - scroll) * Math.min(1.0, dt * 15.0);
        if (Math.abs(scrollTarget - scroll) < 0.3) {
            scroll = scrollTarget;
        }

        Option label = null;
        String control = null;
        clip(g, listLeft, listTop, listRight, listBottom);
        int y = listTop - (int) Math.round(scroll);
        for (Row row : rows) {
            int h = heightOf(row);
            if (y + h >= listTop && y <= listBottom) {
                switch (row) {
                    case Header header -> {
                        heading(g, header.text().getString(), listLeft + 4 + shift, y + 9, 1.0f, T.header());
                        g.fill(listLeft + 4, y + 20, listRight - 6, y + 21, T.separator());
                    }
                    case Note note -> {
                        // Una nota: cuadro lavanda con una rayita morada a la izquierda
                        g.fill(listLeft + 2 + shift, y + 3, listRight - 6, y + h - 3, T.note());
                        g.fill(listLeft + 2 + shift, y + 3, listLeft + 4 + shift, y + h - 3, T.accent());
                        int ly = y + 6;
                        for (FormattedCharSequence line : font.split(note.text(), listRight - listLeft - 16)) {
                            g.drawString(font, line, listLeft + 9 + shift, ly, T.header(), false);
                            ly += 10;
                        }
                    }
                    case ModSwitch sw -> {
                        boolean inside = mouseY >= Math.max(y, listTop) && mouseY < Math.min(y + h, listBottom) && mouseX >= listLeft
                                && mouseX < listRight - 4;
                        String hit = renderModSwitch(g, sw, y, h, mouseX, mouseY, inside, shift);
                        if (inside && hit != null) {
                            control = hit;
                        }
                    }
                    case HudEditorRow editor -> {
                        boolean inside = mouseY >= Math.max(y, listTop) && mouseY < Math.min(y + h, listBottom) && mouseX >= listLeft
                                && mouseX < listRight - 4;
                        if (renderHudEditorRow(g, y, mouseX, inside, shift)) {
                            control = "hud_editor";
                        }
                    }
                    case Option option -> {
                        boolean inside = mouseY >= Math.max(y, listTop) && mouseY < Math.min(y + h, listBottom) && mouseX >= listLeft
                                && mouseX < listRight - 4;
                        String hit = renderOption(g, option, y, mouseX, mouseY, inside, shift);
                        if (inside) {
                            if (hit != null) {
                                control = hit;
                            } else if (mouseX < resetX(ConfigAccess.get(option.entry())) - 2) {
                                label = option;
                            }
                        }
                    }
                }
            }
            y += h;
        }
        // Al cambiar de pestaña, el contenido aparece: un velo del color del panel que se desvanece
        if (section < 1.0f) {
            g.fill(listLeft, listTop, listRight, listBottom, withAlpha(T.panel(), 1.0f - section));
        }
        g.disableScissor();

        // La barra de desplazamiento (estilo Bedrock: un botón alargado)
        double max = maxScroll();
        if (max > 0) {
            int track = listBottom - listTop;
            int knob = Math.max(18, (int) (track * (track / (double) (track + max))));
            int ky = listTop + (int) ((track - knob) * (scroll / max));
            g.fill(listRight - 4, listTop, listRight, listBottom, T.scrollTrack());
            g.fill(listRight - 4, ky, listRight, ky + knob, T.outline());
            g.fill(listRight - 3, ky + 1, listRight - 1, ky + knob - 1, T.buttonShadow());
        }
        return new ContentHit(label, control);
    }

    // La fila del editor del HUD: su botón solo funciona dentro de una partida (hace falta ver el HUD)
    private boolean renderHudEditorRow(GuiGraphics g, int y, int mouseX, boolean inside, int shift) {
        boolean enabled = minecraft.player != null;
        int bx = controlLeft() + 18;
        int bw = controlRight() - bx;
        boolean over = inside && enabled && mouseX >= bx;
        int textX = listLeft + 8 + shift;
        int room = bx - 6 - textX;
        g.drawString(font, font.plainSubstrByWidth(Component.translatable("comfyshud.hud_editor.title").getString(), room), textX, y + 5,
                T.text(), false);
        String desc = Component.translatable(enabled ? "comfyshud.hud_editor.desc" : "comfyshud.hud_editor.need_world").getString();
        g.drawString(font, font.plainSubstrByWidth(desc, room), textX, y + 16, T.subtext(), false);
        g.fill(listLeft + 6, y + ROW_H - 1, listRight - 10, y + ROW_H, T.separator());
        drawButton(g, bx, y + 5, bw, 18, hover("hud_editor", over), pressed("hud_editor"), true, enabled);
        Component text = Component.translatable("comfyshud.hud_editor.open");
        g.drawString(font, text, bx + (bw - font.width(text)) / 2, y + 9, enabled ? 0xFFFFFFFF : T.disabled(), false);
        return over;
    }

    static int textColor() {
        return T.text();
    }

    // El interruptor del mod entero: "Mod activado", debajo la explicación y, en ROJO, que hace falta reiniciar el juego
    private String renderModSwitch(GuiGraphics g, ModSwitch sw, int y, int h, int mouseX, int mouseY, boolean inside, int shift) {
        boolean known = ModToggle.canToggle(sw.modId());
        boolean on = !known || ModToggle.isOn(sw.modId());
        // (si otro mod encendido lo necesita, no se puede apagar: se dice cuál)
        List<String> neededBy = known && on ? ModToggle.neededBy(sw.modId()) : List.of();
        boolean editable = known && neededBy.isEmpty();
        String key = "mod:" + sw.modId();
        float hv = hover("row:" + key, inside);
        if (hv > 0.01f) {
            Round.fill(g, listLeft + 2, y + 1, listRight - 6, y + h - 1, 2, withAlpha(T.accent(), hv));
            Round.fill(g, listLeft + 3, y + 2, listRight - 7, y + h - 2, 1, withAlpha(T.rowHover(), hv));
        } else {
            g.fill(listLeft + 6, y + h - 1, listRight - 10, y + h, T.separator());
        }
        int textX = listLeft + 8 + shift;
        int room = controlRight() - TOGGLE_W - 8 - textX;
        g.drawString(font, font.plainSubstrByWidth(Component.translatable("comfyshud.settings.mod_enabled").getString(), room), textX, y + 5,
                editable ? T.text() : T.disabled(), false);
        String desc = (!neededBy.isEmpty() ? Component.translatable("comfyshud.settings.mod_needed", String.join(", ", neededBy))
                : Component.translatable(editable ? "comfyshud.settings.mod_enabled.desc" : "comfyshud.settings.mod_dev")).getString();
        g.drawString(font, font.plainSubstrByWidth(desc, room), textX, y + 16, editable ? T.subtext() : T.disabled(), false);
        // (en rojo: siempre hace falta reiniciar; más intenso si ya lo has cambiado)
        boolean changed = editable && ModToggle.changedSinceStart(sw.modId());
        String warn = Component.translatable(changed ? "comfyshud.settings.mod_restart_now" : "comfyshud.settings.mod_restart").getString();
        g.drawString(font, font.plainSubstrByWidth(warn, room), textX, y + 27, changed ? 0xFFFF4040 : 0xFFD04848, false);
        int cy = y + (h - TOGGLE_H) / 2;
        int tx = controlRight() - TOGGLE_W;
        boolean over = inside && mouseX >= tx - 2 && mouseX < tx + TOGGLE_W + 2 && mouseY >= cy - 2 && mouseY < cy + TOGGLE_H + 2;
        float knob = approach(knobAnim, key, on ? 1.0f : 0.0f, 0.14f);
        drawToggle(g, tx, cy, knob, editable, hover("toggle:" + key, over && editable));
        return over && editable ? "toggle:" + key : null;
    }

    // Una opción: nombre, su explicación corta debajo y su control a la derecha. Devuelve el control bajo el ratón, si hay alguno
    private String renderOption(GuiGraphics g, Option option, int y, int mouseX, int mouseY, boolean inside, int shift) {
        ConfigAccess.Entry entry = option.entry();
        boolean editable = ConfigAccess.editable(entry);
        Object value = ConfigAccess.get(entry);
        String key = option.key();
        // Al pasar el ratón: fondo lavanda con borde morado (como la fila elegida de la referencia), que aparece poco a poco
        float h = hover("row:" + key, inside);
        if (h > 0.01f) {
            Round.fill(g, listLeft + 2, y + 1, listRight - 6, y + ROW_H - 1, 2, withAlpha(T.accent(), h));
            Round.fill(g, listLeft + 3, y + 2, listRight - 7, y + ROW_H - 2, 1, withAlpha(T.rowHover(), h));
        } else {
            g.fill(listLeft + 6, y + ROW_H - 1, listRight - 10, y + ROW_H, T.separator());
        }
        int textX = listLeft + 8 + shift;
        int maxLabel = resetX(value) - 6 - textX;
        String full = option.label().getString();
        String label = font.width(full) <= maxLabel ? full : font.plainSubstrByWidth(full, maxLabel - font.width("...")) + "...";
        g.drawString(font, label, textX, y + 5, editable ? T.text() : T.disabled(), false);
        if (entry.valueSpec().restartType() != ModConfigSpec.RestartType.NONE) {
            // (se aplica al reiniciar: un asterisco ámbar; la explicación sale al dejar el ratón encima)
            g.drawString(font, "*", textX + 2 + font.width(label), y + 5, T.restart(), false);
        }
        String description = option.description().isBlank() ? valueSummary(value) : firstLine(option.description());
        String shown = font.width(description) <= maxLabel ? description
                : font.plainSubstrByWidth(description, maxLabel - font.width("...")) + "...";
        g.drawString(font, shown, textX, y + 16, editable ? T.subtext() : T.disabled(), false);

        String hit = null;
        int cy = y + (ROW_H - TOGGLE_H) / 2;
        if (value instanceof Boolean on) {
            int tx = controlRight() - TOGGLE_W;
            boolean over = inside && mouseX >= tx - 2 && mouseX < tx + TOGGLE_W + 2 && mouseY >= cy - 2 && mouseY < cy + TOGGLE_H + 2;
            float knob = approach(knobAnim, key, on ? 1.0f : 0.0f, 0.14f);
            drawToggle(g, tx, cy, knob, editable, hover("toggle:" + key, over && editable));
            if (over && editable) {
                hit = "toggle:" + key;
            }
        } else if (value instanceof Number number && rangeOf(entry) != null) {
            boolean over = inside && mouseX >= sliderLeft() - 2 && mouseX < controlRight() + 2;
            drawSlider(g, entry, number, cy, editable, hover("slider:" + key, (over && editable) || dragging == option));
            if (over && editable) {
                hit = "slider:" + key;
            }
        } else if (value instanceof Enum<?> e) {
            int bx = controlLeft() + 18;
            int bw = controlRight() - bx;
            boolean over = inside && mouseX >= bx && mouseX < bx + bw && mouseY >= y + 5 && mouseY < y + 23;
            String bkey = "enum:" + key;
            // Tres zonas: la flecha de la izquierda (valor anterior), el centro y la flecha de la derecha (siguiente)
            boolean overPrev = over && mouseX < bx + ENUM_ARROW_W;
            boolean overNext = over && mouseX >= bx + bw - ENUM_ARROW_W;
            if (inside && editable) {
                hoveredEnum = option;
            }
            float press = Math.max(pressed(bkey), Math.max(pressed("enum-prev:" + key), pressed("enum-next:" + key)));
            drawButton(g, bx, y + 5, bw, 18, hover(bkey, over && editable), press, false, editable);
            // El nombre del valor: primero el que trae el propio mod para esa opción ("<mod>.configuration.<opción>.<valor>"), luego
            // el común de los ajustes ("comfyshud.settings.enum.<valor>") y, si no hay ninguno, el nombre puesto bonito
            String valueName = e.name().toLowerCase(Locale.ROOT);
            String modKey = entry.modId() + ".configuration." + entry.key() + "." + valueName;
            String enumKey = "comfyshud.settings.enum." + valueName;
            String text = net.minecraft.client.resources.language.I18n.exists(modKey) ? net.minecraft.client.resources.language.I18n.get(modKey)
                    : net.minecraft.client.resources.language.I18n.exists(enumKey) ? net.minecraft.client.resources.language.I18n.get(enumKey)
                    : ConfigAccess.humanize(valueName);
            int sink = Math.round(2 * press);
            String valueText = font.plainSubstrByWidth(text, bw - 2 * ENUM_ARROW_W - 4);
            g.drawString(font, valueText, bx + bw / 2 - font.width(valueText) / 2, y + 9 + sink, editable ? T.text() : T.disabled(), false);
            // Las dos flechas (◀ anterior, ▶ siguiente), dibujadas con píxeles: verdes, más claras y un poco más hacia fuera con el
            // ratón encima. Una rayita fina las separa del nombre del valor. Pulsar en el centro sigue pasando al siguiente (y el
            // botón derecho, al anterior)
            float hp = hover("enum-prev:" + key, overPrev && editable);
            float hn = hover("enum-next:" + key, overNext && editable);
            int acy = y + 13 + sink;
            int sep = withAlpha(editable ? T.buttonShadow() : T.disabledShadow(), 0.8f);
            g.fill(bx + ENUM_ARROW_W, y + 9 + sink, bx + ENUM_ARROW_W + 1, y + 18 + sink, sep);
            g.fill(bx + bw - ENUM_ARROW_W - 1, y + 9 + sink, bx + bw - ENUM_ARROW_W, y + 18 + sink, sep);
            enumArrow(g, bx + 5 - Math.round(hp), acy, false, !editable ? T.disabled() : lerpColor(T.accent(), T.accentHover(), hp));
            enumArrow(g, bx + bw - 9 + Math.round(hn), acy, true, !editable ? T.disabled() : lerpColor(T.accent(), T.accentHover(), hn));
            if (over && editable) {
                hit = overPrev ? "enum-prev:" + key : overNext ? "enum-next:" + key : bkey;
            }
        } else {
            // Texto, listas o números sin rango: se cambian en el archivo
            String text = font.plainSubstrByWidth(Component.translatable("comfyshud.settings.in_file").getString(), CONTROL_W);
            g.drawString(font, text, controlRight() - font.width(text), y + 10, T.disabled(), false);
            return null;
        }
        // El botoncito para volver al valor de siempre (aparece al cambiarla)
        float shownReset = approach(hoverAnim, "reset-shown:" + key, editable && !ConfigAccess.isDefault(entry) ? 1.0f : 0.0f, 0.12f);
        if (shownReset > 0.01f) {
            int rx = resetX(value);
            int ry = y + 6;
            boolean over = inside && mouseX >= rx && mouseX < rx + 16 && mouseY >= ry && mouseY < ry + 16;
            String rkey = "reset:" + key;
            g.setColor(1.0f, 1.0f, 1.0f, shownReset * windowAlpha());
            drawButton(g, rx, ry, 16, 16, hover(rkey, over), pressed(rkey), false, true);
            drawIcon(g, RESET_ICON, rx + 4, ry + 3 + Math.round(2 * pressed(rkey)), over ? T.accent() : T.subtext());
            g.setColor(1.0f, 1.0f, 1.0f, windowAlpha());
            if (over && shownReset > 0.5f) {
                hit = rkey;
            }
        }
        return hit;
    }

    private static String firstLine(String text) {
        int cut = text.indexOf('\n');
        return cut >= 0 ? text.substring(0, cut) : text;
    }

    private String valueSummary(Object value) {
        if (value instanceof Boolean on) {
            return Component.translatable(on ? "options.on" : "options.off").getString();
        }
        return value instanceof Number number ? format(number) : "";
    }

    // ---- Controles (dibujados a mano, al estilo Bedrock)

    // Un botón: borde oscuro, cara blanca (o morada si es el principal) y un borde de relieve más oscuro abajo. Al pulsarlo se hunde (pierde
    // el relieve y la cara baja); al pasar el ratón se aclara
    static void drawButton(GuiGraphics g, int x, int y, int w, int h, float hover, float press, boolean primary, boolean enabled) {
        int face = !enabled ? T.disabledFace() : primary ? lerpColor(T.accent(), T.accentHover(), hover) : lerpColor(T.button(), T.buttonHover(), hover);
        int shadow = !enabled ? T.disabledShadow() : primary ? T.accentShadow() : T.buttonShadow();
        int lip = 2 - Math.round(2 * press);
        int y0 = y + (2 - lip);
        Round.fill(g, x, y0, x + w, y + h, 2, T.outline());
        Round.fill(g, x + 1, y0 + 1, x + w - 1, y + h - 1, 1, shadow);
        Round.top(g, x + 1, y0 + 1, x + w - 1, y + h - 1 - lip, 1, face);
        g.fill(x + 1 + 1, y0 + 1, x + w - 1 - 1, y0 + 2, primary ? 0x40FFFFFF : T.highlight());
    }

    // El interruptor "I / O": encendido, la parte izquierda morada con una "I" y la bolita a la derecha; apagado, la bolita a la izquierda y
    // una "O" a la derecha. "t" (0 a 1) es la posición de la bolita, que se desliza
    private static void drawToggle(GuiGraphics g, int x, int y, float t, boolean editable, float hover) {
        float e = t * t * (3.0f - 2.0f * t);
        Round.fill(g, x, y, x + TOGGLE_W, y + TOGGLE_H, 2, T.outline());
        int on = editable ? T.accent() : T.toggleOnDisabled();
        Round.fill(g, x + 1, y + 1, x + TOGGLE_W - 1, y + TOGGLE_H - 1, 1, lerpColor(T.toggleOff(), on, e));
        // La "I" (blanca, a la izquierda) y la "O" (gris, a la derecha)
        int iAlpha = Math.round(255 * e);
        if (iAlpha > 4) {
            g.fill(x + 7, y + 4, x + 8, y + TOGGLE_H - 4, iAlpha << 24 | 0xFFFFFF);
        }
        int oAlpha = Math.round(255 * (1.0f - e));
        if (oAlpha > 4) {
            int ox = x + TOGGLE_W - 10;
            int color = oAlpha << 24 | (T.glyphOff() & 0xFFFFFF);
            g.fill(ox, y + 4, ox + 4, y + 5, color);
            g.fill(ox, y + TOGGLE_H - 5, ox + 4, y + TOGGLE_H - 4, color);
            g.fill(ox - 1, y + 5, ox, y + TOGGLE_H - 5, color);
            g.fill(ox + 4, y + 5, ox + 5, y + TOGGLE_H - 5, color);
        }
        // La bolita: un botón blanco cuadrado con relieve
        int kx = x + Math.round((TOGGLE_W - TOGGLE_H) * e);
        Round.fill(g, kx, y, kx + TOGGLE_H, y + TOGGLE_H, 2, T.outline());
        Round.fill(g, kx + 1, y + 1, kx + TOGGLE_H - 1, y + TOGGLE_H - 1, 1, T.buttonShadow());
        Round.top(g, kx + 1, y + 1, kx + TOGGLE_H - 1, y + TOGGLE_H - 3, 1, editable ? lerpColor(T.button(), T.buttonHover(), hover) : T.disabledFace());
    }

    private int sliderLeft() {
        return controlLeft() + 44;
    }

    // El deslizador: un carril hundido, lo lleno en morado y un tirador blanco con relieve. El valor, a la izquierda
    private void drawSlider(GuiGraphics g, ConfigAccess.Entry entry, Number number, int cy, boolean editable, float hover) {
        ModConfigSpec.Range<?> range = rangeOf(entry);
        double min = ((Number) range.getMin()).doubleValue();
        double max = ((Number) range.getMax()).doubleValue();
        double t = max > min ? Mth.clamp((number.doubleValue() - min) / (max - min), 0.0, 1.0) : 0.0;
        int sx = sliderLeft();
        int sw = controlRight() - sx;
        int ty = cy + 5;
        Round.fill(g, sx, ty, sx + sw, ty + 5, 1, T.outline());
        g.fill(sx + 1, ty + 1, sx + sw - 1, ty + 4, T.track());
        g.fill(sx + 1, ty + 1, sx + 1 + (int) ((sw - 2) * t), ty + 4, editable ? T.accent() : T.trackDisabled());
        int kw = 8;
        int kx = sx + (int) ((sw - kw) * t);
        Round.fill(g, kx, cy, kx + kw, cy + TOGGLE_H + 1, 2, T.outline());
        Round.fill(g, kx + 1, cy + 1, kx + kw - 1, cy + TOGGLE_H, 1, T.buttonShadow());
        Round.top(g, kx + 1, cy + 1, kx + kw - 1, cy + TOGGLE_H - 2, 1, editable ? lerpColor(T.button(), T.buttonHover(), hover) : T.disabledFace());
        String text = format(number);
        g.drawString(font, text, sx - 5 - font.width(text), cy + 3, editable ? T.text() : T.disabled(), false);
    }

    // Abajo: a la izquierda cómo va lo guardado (o si algo necesita reiniciar) y a la derecha el botón principal, "Listo"
    private boolean renderFooter(GuiGraphics g, int mouseX, int mouseY) {
        Component status;
        int color;
        if (needsGameRestart || needsWorldRestart) {
            status = Component.translatable("comfyshud.settings.status_restart");
            color = T.restart();
        } else if (!changed.isEmpty()) {
            status = Component.translatable("comfyshud.settings.status_changes", changed.size());
            color = T.accentText();
        } else {
            status = Component.translatable("comfyshud.settings.status_idle");
            color = T.subtext();
        }
        g.drawString(font, font.plainSubstrByWidth(status.getString(), doneX() - left - 24), left + 12, footerTop + 11, color, false);
        boolean over = mouseX >= doneX() && mouseX < doneX() + DONE_W && mouseY >= doneY() && mouseY < doneY() + DONE_H;
        float sink = pressed("done");
        drawButton(g, doneX(), doneY(), DONE_W, DONE_H, hover("done", over), sink, true, true);
        g.drawCenteredString(font, Component.translatable("comfyshud.settings.done").withStyle(ChatFormatting.BOLD), doneX() + DONE_W / 2,
                doneY() + 5 + Math.round(2 * sink), 0xFFFFFFFF);
        return over;
    }

    // ---- Iconos en pixel art (la fuente de Minecraft no los tiene a buen tamaño)

    private static final String[] RESET_ICON = {
            "..XXXX..",
            ".X....XX",
            "X.....XX",
            "X....XXX",
            "X.......",
            "X......X",
            ".X....X.",
            "..XXXX.." };

    private static final String[] SUN = {
            "X..X..X.",
            ".X.X.X..",
            "..XXX...",
            "XXXXXXX.",
            "..XXX...",
            ".X.X.X..",
            "X..X..X.",
            "........" };

    private static final String[] MOON = {
            "..XXX...",
            ".XX.....",
            "XX......",
            "XX......",
            "XX......",
            ".XX.....",
            "..XXX...",
            "........" };

    private static final String[] MAGNIFIER = {
            ".XXX....",
            "X...X...",
            "X...X...",
            "X...X...",
            ".XXXX...",
            "....XX..",
            ".....XX.",
            "......X." };

    private static void drawIcon(GuiGraphics g, String[] icon, int x, int y, int color) {
        for (int row = 0; row < icon.length; row++) {
            for (int col = 0; col < icon[row].length(); col++) {
                if (icon[row].charAt(col) == 'X') {
                    g.fill(x + col, y + row, x + col + 1, y + row + 1, color);
                }
            }
        }
    }

    // ---- Ayudas de dibujo

    // Recorta el dibujo a un rectángulo de la ventana (el recorte de Minecraft no sigue la escala de la ventana: se la aplicamos aquí)
    private static void clip(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Matrix4f m = g.pose().last().pose();
        Vector3f a = m.transformPosition(x0, y0, 0.0f, new Vector3f());
        Vector3f b = m.transformPosition(x1, y1, 0.0f, new Vector3f());
        g.enableScissor((int) Math.floor(Math.min(a.x, b.x)), (int) Math.floor(Math.min(a.y, b.y)), (int) Math.ceil(Math.max(a.x, b.x)),
                (int) Math.ceil(Math.max(a.y, b.y)));
    }

    private static int lerpColor(int a, int b, float t) {
        int aa = (a >>> 24) & 255, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = (b >>> 24) & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8)
                | Math.round(ab + (bb - ab) * t);
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 255) * clamp01(alpha));
        return a << 24 | (color & 0xFFFFFF);
    }

    private static String format(Number number) {
        if (number instanceof Double || number instanceof Float) {
            double v = number.doubleValue();
            if (Math.abs(v - Math.rint(v)) < 1.0E-6) {
                return String.valueOf((long) Math.rint(v));
            }
            return String.format(Locale.ROOT, Math.abs(v) < 10 ? "%.2f" : "%.1f", v);
        }
        return String.valueOf(number);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static ModConfigSpec.Range<?> rangeOf(ConfigAccess.Entry entry) {
        ModConfigSpec.Range range = entry.valueSpec().getRange();
        return range != null && range.getMin() instanceof Number ? range : null;
    }

    private void renderOptionTooltip(GuiGraphics graphics, Option option, int mouseX, int mouseY) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.addAll(font.split(option.label().copy().withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD), 240));
        if (!option.description().isBlank()) {
            lines.addAll(font.split(Component.literal(option.description()).withStyle(ChatFormatting.GRAY), 240));
        }
        ConfigAccess.Entry entry = option.entry();
        if (entry.valueSpec().restartType() == ModConfigSpec.RestartType.GAME) {
            lines.addAll(font.split(Component.translatable("comfyshud.settings.restart_game").withStyle(ChatFormatting.YELLOW), 240));
        } else if (entry.valueSpec().restartType() == ModConfigSpec.RestartType.WORLD) {
            lines.addAll(font.split(Component.translatable("comfyshud.settings.restart_world").withStyle(ChatFormatting.YELLOW), 240));
        }
        if (!ConfigAccess.editable(entry)) {
            lines.addAll(font.split(Component.translatable("comfyshud.settings.not_editable").withStyle(ChatFormatting.RED), 240));
        }
        lines.add(Component.literal(entry.modId() + " · " + entry.dotted()).withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText());
        graphics.renderTooltip(font, lines, mouseX, mouseY);
    }

    // ---- Ratón

    // La fila (y su posición en la ventana) bajo el ratón
    private record Hit(Row row, int y) {
    }

    private Hit rowAt(double mouseX, double mouseY) {
        if (mouseX < listLeft || mouseX >= listRight - 4 || mouseY < listTop || mouseY >= listBottom) {
            return null;
        }
        int y = listTop - (int) Math.round(scroll);
        for (Row row : rows) {
            int h = heightOf(row);
            if (mouseY >= y && mouseY < y + h) {
                return new Hit(row, y);
            }
            y += h;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double screenX, double screenY, int button) {
        if (closingAt >= 0) {
            return true;
        }
        double mouseX = unscaleX(screenX);
        double mouseY = unscaleY(screenY);
        if (mouseX >= searchBoxLeft() && mouseX < searchBoxRight() && mouseY >= top + 5 && mouseY < top + 21) {
            search.setFocused(true);
            setFocused(search);
            search.mouseClicked(Math.max(mouseX, search.getX()), mouseY, button);
            return true;
        }
        search.setFocused(false);
        if (overThemeButton(mouseX, mouseY)) {
            toggleTheme();
            return true;
        }
        if (mouseX >= doneX() && mouseX < doneX() + DONE_W && mouseY >= doneY() && mouseY < doneY() + DONE_H) {
            press("done");
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.5f);
            onClose();
            return true;
        }
        // Pestañas
        if (mouseX >= tabsLeft && mouseX < tabsRight && mouseY >= tabsTop + 3 && mouseY < tabsBottom) {
            int index = (int) ((mouseY - tabsTop - 3) / TAB_H) + tabScroll;
            if (index >= 0 && index < sections.size() && (index != selected || searching())) {
                selectSection(index);
            }
            return true;
        }
        Hit hit = rowAt(mouseX, mouseY);
        if (hit != null && hit.row() instanceof HudEditorRow) {
            if (minecraft.player != null && mouseX >= controlLeft() + 18) {
                sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.5f);
                remember();
                // (al terminar se vuelve directamente a la partida)
                minecraft.setScreen(new HudEditorScreen(null));
            }
            return true;
        }
        if (hit != null && hit.row() instanceof ModSwitch sw && ModToggle.canToggle(sw.modId())) {
            boolean on = ModToggle.isOn(sw.modId());
            if (mouseX >= controlRight() - TOGGLE_W - 2 && ModToggle.set(sw.modId(), !on)) {
                needsGameRestart = true;
                sound(SoundEvents.UI_BUTTON_CLICK.value(), on ? 0.85f : 1.25f, 0.5f);
            }
            return true;
        }
        if (hit != null && hit.row() instanceof Option option && ConfigAccess.editable(option.entry())) {
            ConfigAccess.Entry entry = option.entry();
            Object value = ConfigAccess.get(entry);
            int rx = resetX(value);
            if (!ConfigAccess.isDefault(entry) && mouseX >= rx && mouseX < rx + 16 && mouseY >= hit.y() + 6 && mouseY < hit.y() + 22) {
                press("reset:" + option.key());
                change(option, entry.value().getDefault());
                sound(SoundEvents.UI_BUTTON_CLICK.value(), 0.7f, 0.5f);
                return true;
            }
            if (value instanceof Boolean on) {
                int tx = controlRight() - TOGGLE_W;
                if (mouseX >= tx - 2) {
                    change(option, !on);
                    sound(SoundEvents.UI_BUTTON_CLICK.value(), on ? 0.85f : 1.25f, 0.5f);
                }
            } else if (value instanceof Number && rangeOf(entry) != null) {
                if (mouseX >= sliderLeft() - 2) {
                    dragging = option;
                    setFromSlider(option, mouseX);
                }
            } else if (value instanceof Enum<?>) {
                int bx = controlLeft() + 18;
                int bw = controlRight() - bx;
                if (mouseX >= bx) {
                    // La flecha de la izquierda (o el botón derecho del ratón): el anterior. La de la derecha o el centro: el siguiente
                    boolean prev = mouseX < bx + ENUM_ARROW_W;
                    boolean next = mouseX >= bx + bw - ENUM_ARROW_W;
                    int dir = prev || (!next && button == 1) ? -1 : 1;
                    stepEnum(option, dir, prev ? "enum-prev:" : next ? "enum-next:" : "enum:");
                }
            }
            return true;
        }
        return false;
    }

    private void selectSection(int index) {
        remember();
        selected = index;
        search.setValue("");
        refresh();
        restoreScroll();
        sectionChangedAt = Util.getMillis();
        sound(SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.8f);
    }

    @Override
    public boolean mouseDragged(double screenX, double screenY, int button, double dragX, double dragY) {
        if (dragging != null) {
            setFromSlider(dragging, unscaleX(screenX));
            return true;
        }
        return super.mouseDragged(unscaleX(screenX), unscaleY(screenY), button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double screenX, double screenY, int button) {
        if (dragging != null) {
            dragging = null;
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.35f);
            return true;
        }
        return super.mouseReleased(unscaleX(screenX), unscaleY(screenY), button);
    }

    @Override
    public boolean mouseScrolled(double screenX, double screenY, double scrollX, double scrollY) {
        double mouseX = unscaleX(screenX);
        if (mouseX < contentLeft) {
            tabScroll -= (int) Math.signum(scrollY);
        } else {
            scrollTarget = Mth.clamp(scrollTarget - scrollY * ROW_H * 1.5, 0.0, maxScroll());
        }
        return true;
    }

    private void setFromSlider(Option option, double mouseX) {
        ConfigAccess.Entry entry = option.entry();
        ModConfigSpec.Range<?> range = rangeOf(entry);
        if (range == null) {
            return;
        }
        double min = ((Number) range.getMin()).doubleValue();
        double max = ((Number) range.getMax()).doubleValue();
        int sx = sliderLeft();
        int sw = controlRight() - sx;
        double t = Mth.clamp((mouseX - sx - 4) / (sw - 8), 0.0, 1.0);
        double raw = min + (max - min) * t;
        Object current = ConfigAccess.get(entry);
        Object value;
        if (current instanceof Integer) {
            value = (int) Math.round(raw);
        } else if (current instanceof Long) {
            value = Math.round(raw);
        } else {
            // Pasos "redondos" según el tamaño del rango (0,01 en rangos de 0 a 1; 0,1 hasta 10; 1 a partir de ahí...)
            double step = Math.pow(10, Math.floor(Math.log10(Math.max(1.0E-6, max - min))) - 2);
            value = Mth.clamp(Math.round(raw / step) * step, min, max);
        }
        if (!value.equals(current)) {
            change(option, value);
            // Un "tic" que sube de tono con el valor (no más de uno cada 45 ms)
            if (Util.getMillis() - lastSliderSound > 45) {
                sound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.7f + 0.9f * (float) t, 0.25f);
                lastSliderSound = Util.getMillis();
            }
        }
    }

    private void change(Option option, Object value) {
        ConfigAccess.Entry entry = option.entry();
        ConfigAccess.set(entry, value);
        changed.add(option.key());
        switch (entry.valueSpec().restartType()) {
            case GAME -> needsGameRestart = true;
            case WORLD -> needsWorldRestart = minecraft != null && minecraft.level != null;
            default -> {
            }
        }
    }

    // Pasa una opción de lista de valores al anterior (dir = -1) o al siguiente (dir = 1), dando la vuelta en los extremos.
    // pressKey: qué parte del botón se hunde (la flecha o el centro)
    private void stepEnum(Option option, int dir, String pressKey) {
        if (!(ConfigAccess.get(option.entry()) instanceof Enum<?> e)) {
            return;
        }
        Object[] all = e.getDeclaringClass().getEnumConstants();
        int next = Math.floorMod(e.ordinal() + dir, all.length);
        press(pressKey + option.key());
        change(option, all[next]);
        sound(SoundEvents.UI_BUTTON_CLICK.value(), dir < 0 ? 0.9f : 1.1f, 0.5f);
    }

    // Una flecha pequeña de píxeles (4 de ancho, 7 de alto) centrada en cy; right = apunta a la derecha
    private static void enumArrow(GuiGraphics g, int x, int cy, boolean right, int color) {
        for (int c = 0; c < 4; c++) {
            int col = right ? x + c : x + 3 - c;
            g.fill(col, cy - 3 + c, col + 1, cy + 4 - c, color);
        }
    }

    private static void sound(SoundEvent event, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    // ---- Teclado: Esc deja de escribir en el buscador (si estaba) o cierra

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 && search.isFocused()) {
            search.setFocused(false);
            setFocused(null);
            return true;
        }
        // La tecla de los ajustes (I, o la que haya elegido el jugador) también CIERRA el menú. No mientras se escribe en el buscador
        if (!search.isFocused() && closingAt < 0 && SettingsKey.OPEN.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        // Flechas izquierda (263) / derecha (262) sobre una lista de valores: el anterior / el siguiente
        if ((keyCode == 262 || keyCode == 263) && !search.isFocused() && hoveredEnum != null && closingAt < 0
                && ConfigAccess.editable(hoveredEnum.entry())) {
            stepEnum(hoveredEnum, keyCode == 263 ? -1 : 1, keyCode == 263 ? "enum-prev:" : "enum-next:");
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ---- Cerrar: la ventana se encoge y se desvanece; se guarda; si algo necesita reiniciar, se avisa

    @Override
    public void onClose() {
        if (closingAt >= 0) {
            return;
        }
        remember();
        ConfigAccess.saveAll();
        closingAt = Util.getMillis();
        sound(SoundEvents.UI_TOAST_OUT, 1.25f, 0.45f);
    }

    private void finishClose() {
        if (minecraft == null || minecraft.screen != this) {
            return;
        }
        if (needsGameRestart || needsWorldRestart) {
            Component message = Component.translatable(needsGameRestart ? "comfyshud.settings.restart_game" : "comfyshud.settings.restart_world");
            minecraft.setScreen(new AlertScreen(() -> minecraft.setScreen(parent), Component.translatable("comfyshud.settings.title"), message));
            return;
        }
        minecraft.setScreen(parent);
    }

    @Override
    public void removed() {
        ConfigAccess.saveAll();
    }

    // (para las pruebas: cuánto lleva abierta)
    long age() {
        return Util.getMillis() - openedAt;
    }

    // Solo para las pruebas de desarrollo (DevSettingsShot): elegir pestaña y escribir en el buscador
    // Para las pruebas: la pestaña y hasta dónde está bajada
    String devState() {
        return sections.get(selected).id() + " scroll=" + Math.round(scrollTarget);
    }

    void devSelect(String id) {
        for (int i = 0; i < sections.size(); i++) {
            if (sections.get(i).id().equals(id)) {
                selected = i;
            }
        }
        refresh();
        sectionChangedAt = Util.getMillis();
    }

    void devScroll(double amount) {
        scrollTarget = Mth.clamp(scrollTarget + amount, 0.0, maxScroll());
    }

    // Para las pruebas (DevArrowsShot): dónde está en la pantalla una parte del botón de lista de una opción (zone -1 flecha izquierda,
    // 0 centro, 1 flecha derecha) y su valor. null si la opción no está a la vista en la pestaña elegida
    double[] devEnumPoint(String modId, String keyEnd, int zone) {
        Option option = devOption(modId, keyEnd);
        if (option == null) {
            return null;
        }
        int y = listTop - (int) Math.round(scroll);
        for (Row row : rows) {
            if (row == option) {
                break;
            }
            y += heightOf(row);
        }
        int bx = controlLeft() + 18;
        int bw = controlRight() - bx;
        double x = zone < 0 ? bx + 5 : zone > 0 ? bx + bw - 5 : bx + bw / 2.0;
        float cx = (left + right) / 2.0f;
        float cy = (top + bottom) / 2.0f;
        return new double[] { cx + (x - cx) * windowScale(), cy + (y + 14 - cy) * windowScale() };
    }

    Object devValue(String modId, String keyEnd) {
        Option option = devOption(modId, keyEnd);
        return option == null ? null : ConfigAccess.get(option.entry());
    }

    private Option devOption(String modId, String keyEnd) {
        for (Row row : rows) {
            if (row instanceof Option option && option.entry().modId().equals(modId) && option.entry().dotted().endsWith(keyEnd)) {
                return option;
            }
        }
        return null;
    }

    void devSearch(String text) {
        search.setValue(text);
        refresh();
    }
}
