package com.comfyghoster.comfysmodmenu.client;

import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.T;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.clamp01;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.clip;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.drawButton;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.drawIcon;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.drawToggle;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.easeOut;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.easeOutBack;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.lerpColor;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.panel;
import static com.comfyghoster.comfysmodmenu.client.ModMenuScreen.sound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.comfyghoster.comfysmodmenu.Config;
import com.electronwill.nightconfig.core.UnmodifiableConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;

// EL EDITOR DE AJUSTES de Comfy's Mod Menu: los archivos de configuración de CUALQUIER mod (los de NeoForge, ModConfigSpec) con la misma
// interfaz Bedrock que la lista de mods (temas claro/noche, botones con relieve, interruptores I/O, animaciones y sonidos).
//  - IZQUIERDA: los archivos (Cliente, Común, Servidor, Arranque) y, dentro de cada uno, sus secciones (las que el mod agrupa con push/pop)
//  - DERECHA: las opciones de la sección elegida, con su nombre, su explicación y el control que le toca según su tipo:
//      sí/no → interruptor I/O · número con límites → deslizador (y se puede escribir) · número sin límites, texto o lista → campo para
//      escribir · lista de opciones (enum) → botón que va pasando (clic derecho: hacia atrás)
//  - Arriba, un BUSCADOR que busca en todas las opciones del mod. Cada opción cambiada tiene su botón de "restablecer" y abajo está
//    "Restablecer todo" (la sección que se ve)
//  - Lo que no vale (fuera de límites, mal escrito) se marca en rojo y no se aplica. Al pulsar Hecho (o Esc) se guardan los archivos; si
//    alguna opción pide reiniciar el juego o volver a entrar al mundo, se avisa en rojo
//  - Los ajustes de SERVIDOR solo existen dentro de un mundo: en un mundo de un jugador se pueden cambiar; en el servidor de otra persona
//    se ven, pero no se tocan (los manda el servidor)
// Las pantallas de ajustes propias de los mods (las que dibuja cada mod) no se pueden pintar con este estilo: se abren con el botón
// "Pantalla original"
public class ConfigEditorScreen extends Screen {
    // (600 x 340, casi como los ajustes de Comfy's HUD: con 360 de alto, a escala de interfaz 3 en 1080p no cabía y la ventana se
    // encogía a 2/3, viéndose muy pequeña)
    private static final int WINDOW_W = ModMenuScreen.WINDOW_W;
    private static final int WINDOW_H = ModMenuScreen.WINDOW_H;
    private static final int SIDE_ROW = 18;
    private static final int FIELD_W = 118;
    private static final int SLIDER_W = 78;
    private static final float OPEN_MS = 240.0f;
    private static final float CLOSE_MS = 150.0f;
    private static final String[] RESET = { "..XXX...", ".X...X..", "X.....X.", "X.......", "X....XXX", ".X....X.", "..XXXX..", "........" };

    // Un archivo o una sección de la columna izquierda
    private record Section(ModConfig config, ModConfigSpec spec, List<String> path, int depth, Component label) {
        boolean isFile() {
            return path.isEmpty();
        }
    }

    // Una opción
    private record Opt(ModConfig config, ModConfigSpec spec, ModConfigSpec.ConfigValue<?> value, List<String> path) {
        String key() {
            return path.get(path.size() - 1);
        }

        List<String> parent() {
            return path.subList(0, path.size() - 1);
        }

        ModConfigSpec.ValueSpec valueSpec() {
            return value.getSpec();
        }
    }

    private final Screen parent;
    private final String modId;
    private final String modName;
    private final Supplier<Screen> original;
    private final List<Section> sections = new ArrayList<>();
    private final List<Opt> options = new ArrayList<>();
    private Section selected;
    private List<Opt> shown = List.of();
    private final Map<Opt, List<FormattedCharSequence>> descCache = new HashMap<>();

    // Lo cambiado: archivos por guardar y opciones que piden reiniciar
    private final Set<ModConfigSpec> dirty = new LinkedHashSet<>();
    private ModConfigSpec.RestartType restart = ModConfigSpec.RestartType.NONE;

    private EditBox search;
    private EditBox field;
    private Opt editing;
    private boolean fieldInvalid;
    private Opt dragging;

    private double sideScroll;
    private double sideScrollTarget;
    private double optScroll;
    private double optScrollTarget;
    private int optContentH;
    private float markerY = Float.NaN;
    private long sectionAt = Util.getMillis();

    private float fit = 1.0f;
    private final long openedAt = Util.getMillis();
    private long closingAt = -1;
    private long lastFrame = Util.getMillis();
    private float dt;
    private float themeT = -1.0f;
    private final Map<String, Float> anim = new HashMap<>();
    private String pressedKey;
    private long pressedAt;
    private String hoverKey;
    private long lastHoverSound;

    private int left;
    private int top;
    private int right;
    private int bottom;
    private int footerTop;
    private int sideLeft;
    private int sideRight;
    private int optLeft;
    private int optRight;
    private int panelTop;
    private int panelBottom;

    private record Hit(String key, int x0, int y0, int x1, int y1) {
        boolean contains(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private final List<Hit> hits = new ArrayList<>();

    public ConfigEditorScreen(Screen parent, String modId, String modName, Supplier<Screen> original) {
        super(Component.translatable("comfysmodmenu.config.title", modName));
        this.parent = parent;
        this.modId = modId;
        this.modName = modName;
        this.original = original;
        collect();
        sound(SoundEvents.UI_TOAST_IN, 1.35f, 0.4f);
    }

    // ¿Se puede abrir este editor para ese mod? (tiene archivos de NeoForge)
    public static boolean supports(String modId) {
        try {
            return ModConfigs.getModConfigs(modId).stream().anyMatch(c -> c.getSpec() instanceof ModConfigSpec);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---- Leer los archivos del mod

    private void collect() {
        List<ModConfig> configs = new ArrayList<>();
        for (ModConfig c : ModConfigs.getModConfigs(modId)) {
            if (c.getSpec() instanceof ModConfigSpec) {
                configs.add(c);
            }
        }
        configs.sort((a, b) -> Integer.compare(order(a.getType()), order(b.getType())));
        for (ModConfig config : configs) {
            ModConfigSpec spec = (ModConfigSpec) config.getSpec();
            Component name = Component.translatable("comfysmodmenu.config.type." + config.getType().name().toLowerCase(Locale.ROOT));
            sections.add(new Section(config, spec, List.of(), 0, name));
            if (loaded(spec)) {
                walk(config, spec, spec.getValues(), List.of(), 1);
            }
        }
        if (!sections.isEmpty()) {
            select(firstWithOptions(sections.get(0)), false);
        }
    }

    private static int order(ModConfig.Type type) {
        return switch (type) {
            case CLIENT -> 0;
            case COMMON -> 1;
            case SERVER -> 2;
            default -> 3;
        };
    }

    private static boolean loaded(ModConfigSpec spec) {
        try {
            return spec.isLoaded();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void walk(ModConfig config, ModConfigSpec spec, UnmodifiableConfig values, List<String> path, int depth) {
        // Primero las opciones de este nivel; después sus secciones (cada una con su entrada en la columna izquierda)
        List<Map.Entry<String, Object>> subs = new ArrayList<>();
        for (Map.Entry<String, Object> e : values.valueMap().entrySet()) {
            if (e.getValue() instanceof ModConfigSpec.ConfigValue<?> value) {
                options.add(new Opt(config, spec, value, value.getPath()));
            } else if (e.getValue() instanceof UnmodifiableConfig) {
                subs.add(e);
            }
        }
        for (Map.Entry<String, Object> e : subs) {
            List<String> sub = new ArrayList<>(path);
            sub.add(e.getKey());
            sections.add(new Section(config, spec, List.copyOf(sub), depth, sectionLabel(e.getKey())));
            walk(config, spec, (UnmodifiableConfig) e.getValue(), sub, depth + 1);
        }
    }

    // Si el archivo no tiene opciones sueltas (todo va en secciones), se elige su primera sección
    private Section firstWithOptions(Section s) {
        if (!optionsOf(s).isEmpty() || !s.isFile()) {
            return s;
        }
        int i = sections.indexOf(s);
        return i + 1 < sections.size() && sections.get(i + 1).config() == s.config() ? sections.get(i + 1) : s;
    }

    private List<Opt> optionsOf(Section s) {
        List<Opt> out = new ArrayList<>();
        for (Opt o : options) {
            if (o.config() == s.config() && o.parent().equals(s.path())) {
                out.add(o);
            }
        }
        return out;
    }

    private void select(Section s, boolean withSound) {
        if (s == selected) {
            return;
        }
        selected = s;
        sectionAt = Util.getMillis();
        optScroll = 0;
        optScrollTarget = 0;
        stopEditing(false);
        refresh();
        if (withSound) {
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.35f, 0.35f);
        }
    }

    private void refresh() {
        String query = search == null ? "" : ModEntry.normalize(search.getValue().trim());
        if (query.isEmpty()) {
            shown = selected == null ? List.of() : optionsOf(selected);
            return;
        }
        List<Opt> out = new ArrayList<>();
        for (Opt o : options) {
            String hay = ModEntry.normalize(label(o).getString() + " " + o.key() + " " + description(o));
            if (hay.contains(query)) {
                out.add(o);
            }
        }
        shown = out;
    }

    // ---- Nombres y explicaciones

    private Component sectionLabel(String key) {
        String k = modId + ".configuration." + key;
        if (I18n.exists(k)) {
            return Component.translatable(k);
        }
        return Component.literal(humanize(key));
    }

    private Component label(Opt o) {
        String key = translationKey(o);
        return I18n.exists(key) ? Component.translatable(key) : Component.literal(humanize(o.key()));
    }

    private String translationKey(Opt o) {
        String key = o.valueSpec().getTranslationKey();
        return key != null ? key : modId + ".configuration." + o.key();
    }

    private String description(Opt o) {
        String key = translationKey(o) + ".tooltip";
        if (I18n.exists(key)) {
            return I18n.get(key);
        }
        String comment = o.valueSpec().getComment();
        return comment == null ? "" : comment.replace('\n', ' ').trim();
    }

    static String humanize(String key) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (i == 0) {
                out.append(Character.toUpperCase(c));
            } else if (c == '_' || c == '-') {
                out.append(' ');
            } else if (Character.isUpperCase(c) && !Character.isUpperCase(key.charAt(i - 1))) {
                out.append(' ').append(Character.toLowerCase(c));
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    // ---- ¿Se puede cambiar?

    private boolean editable(ModConfig config) {
        if (!loaded((ModConfigSpec) config.getSpec())) {
            return false;
        }
        if (config.getType() == ModConfig.Type.SERVER) {
            Minecraft mc = Minecraft.getInstance();
            return mc.hasSingleplayerServer() && (mc.getSingleplayerServer() == null || !mc.getSingleplayerServer().isPublished());
        }
        return true;
    }

    // ---- Valores

    private static Object get(Opt o) {
        try {
            return o.value().get();
        } catch (RuntimeException e) {
            return o.value().getDefault();
        }
    }

    private static boolean isDefault(Opt o) {
        Object now = get(o);
        Object def = o.value().getDefault();
        if (now instanceof Number a && def instanceof Number b) {
            return Math.abs(a.doubleValue() - b.doubleValue()) < 1.0e-9;
        }
        return now == null ? def == null : now.equals(def);
    }

    @SuppressWarnings("unchecked")
    private void set(Opt o, Object value) {
        if (!o.valueSpec().test(value)) {
            return;
        }
        ((ModConfigSpec.ConfigValue<Object>) o.value()).set(value);
        dirty.add(o.spec());
        restart = restart.with(o.valueSpec().restartType());
    }

    // El texto de un valor para mostrarlo (o para escribirlo en el campo)
    private static String text(Object v) {
        if (v instanceof List<?> list) {
            StringBuilder out = new StringBuilder();
            for (Object e : list) {
                if (out.length() > 0) {
                    out.append(", ");
                }
                out.append(e);
            }
            return out.toString();
        }
        if (v instanceof Double d) {
            String s = String.format(Locale.ROOT, "%.3f", d);
            s = s.replaceAll("0+$", "");
            return s.endsWith(".") ? s + "0" : s;
        }
        if (v instanceof Enum<?> e) {
            return humanize(e.name().toLowerCase(Locale.ROOT));
        }
        return String.valueOf(v);
    }

    // Lo escrito en el campo, convertido al tipo de la opción (null = no se entiende)
    private static Object parse(Opt o, String raw) {
        Object def = o.value().getDefault();
        String s = raw.trim();
        try {
            if (def instanceof Integer) {
                return Integer.parseInt(s);
            }
            if (def instanceof Long) {
                return Long.parseLong(s);
            }
            if (def instanceof Double) {
                return Double.parseDouble(s.replace(',', '.'));
            }
            if (def instanceof Float) {
                return Float.parseFloat(s.replace(',', '.'));
            }
            if (def instanceof Boolean) {
                return Boolean.parseBoolean(s);
            }
            if (def instanceof List<?> defList) {
                Object sample = defList.isEmpty() ? null : defList.get(0);
                if (sample == null && o.valueSpec() instanceof ModConfigSpec.ListValueSpec ls && ls.getNewElementSupplier() != null) {
                    sample = ls.getNewElementSupplier().get();
                }
                List<Object> out = new ArrayList<>();
                if (!s.isEmpty()) {
                    for (String part : s.split(",")) {
                        String p = part.trim();
                        if (sample instanceof Integer) {
                            out.add(Integer.parseInt(p));
                        } else if (sample instanceof Long) {
                            out.add(Long.parseLong(p));
                        } else if (sample instanceof Double) {
                            out.add(Double.parseDouble(p));
                        } else if (sample instanceof Boolean) {
                            out.add(Boolean.parseBoolean(p));
                        } else {
                            out.add(p);
                        }
                    }
                }
                return out;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return raw;
    }

    // ---- Medidas y animaciones (las mismas que la lista de mods)

    @Override
    protected void init() {
        fit = ModMenuScreen.fitScale(width, height);
        left = (width - WINDOW_W) / 2;
        top = (height - WINDOW_H) / 2;
        right = left + WINDOW_W;
        bottom = top + WINDOW_H;
        footerTop = bottom - 30;
        panelTop = top + 34;
        panelBottom = footerTop - 6;
        sideLeft = left + 8;
        sideRight = sideLeft + 170;
        optLeft = sideRight + 8;
        optRight = right - 8;
        String query = search == null ? "" : search.getValue();
        int searchW = 170;
        search = new EditBox(font, right - 8 - searchW + 18, top + 9, searchW - 22, 12, Component.translatable("comfysmodmenu.config.search"));
        search.setBordered(false);
        search.setValue(query);
        search.setResponder(t -> {
            optScrollTarget = 0;
            refresh();
        });
        addWidget(search);
        String editText = field == null ? "" : field.getValue();
        field = new EditBox(font, 0, 0, FIELD_W - 8, 12, Component.empty());
        field.setBordered(false);
        field.setMaxLength(4096);
        field.setValue(editText);
        field.setResponder(t -> fieldInvalid = editing != null && !validText(editing, t));
        addWidget(field);
        refresh();
    }

    private boolean validText(Opt o, String t) {
        Object v = parse(o, t);
        return v != null && o.valueSpec().test(v);
    }

    private float openProgress() {
        return clamp01((Util.getMillis() - openedAt) / OPEN_MS);
    }

    private float closeProgress() {
        return closingAt < 0 ? 0.0f : clamp01((Util.getMillis() - closingAt) / CLOSE_MS);
    }

    private float windowScale() {
        float open = 0.92f + 0.08f * easeOutBack(openProgress());
        return open * (1.0f - 0.06f * easeOut(closeProgress())) * fit;
    }

    private float windowAlpha() {
        return clamp01(openProgress() * 1.8f) * (1.0f - closeProgress());
    }

    private float approach(String key, float target, float seconds) {
        float current = anim.getOrDefault(key, target);
        float step = dt / seconds;
        current = current < target ? Math.min(target, current + step) : Math.max(target, current - step);
        anim.put(key, current);
        return current;
    }

    private float hover(String key, boolean over) {
        return approach("h:" + key, over ? 1.0f : 0.0f, 0.12f);
    }

    private float pressed(String key) {
        return key.equals(pressedKey) ? 1.0f - clamp01((Util.getMillis() - pressedAt) / 150.0f) : 0.0f;
    }

    private void press(String key) {
        pressedKey = key;
        pressedAt = Util.getMillis();
    }

    private double unscaleX(double mouseX) {
        float cx = (left + right) / 2.0f;
        return cx + (mouseX - cx) / windowScale();
    }

    private double unscaleY(double mouseY) {
        float cy = (top + bottom) / 2.0f;
        return cy + (mouseY - cy) / windowScale();
    }

    private boolean over(String key, int x0, int y0, int x1, int y1, int mouseX, int mouseY) {
        hits.add(new Hit(key, x0, y0, x1, y1));
        return mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1;
    }

    // ---- Dibujo

    @Override
    public void render(GuiGraphics g, int screenMouseX, int screenMouseY, float partialTick) {
        long now = Util.getMillis();
        dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        float themeTarget = Config.DARK_MODE.get() ? 1.0f : 0.0f;
        themeT = themeT < 0.0f ? themeTarget
                : themeT < themeTarget ? Math.min(themeTarget, themeT + dt / 0.3f) : Math.max(themeTarget, themeT - dt / 0.3f);
        T = ModMenuScreen.Theme.lerp(ModMenuScreen.LIGHT, ModMenuScreen.DARK, themeT * themeT * (3.0f - 2.0f * themeT));
        renderBackground(g, screenMouseX, screenMouseY, partialTick);
        int mouseX = (int) Math.floor(unscaleX(screenMouseX));
        int mouseY = (int) Math.floor(unscaleY(screenMouseY));
        if (dragging != null) {
            dragTo(mouseX);
        }
        float scale = windowScale();
        float cx = (left + right) / 2.0f;
        float cy = (top + bottom) / 2.0f;
        hits.clear();
        sideScroll += (sideScrollTarget - sideScroll) * Math.min(1.0, dt * 14.0);
        optScroll += (optScrollTarget - optScroll) * Math.min(1.0, dt * 14.0);

        g.pose().pushPose();
        g.pose().translate(cx, cy, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.pose().translate(-cx, -cy, 0.0f);
        g.setColor(1.0f, 1.0f, 1.0f, windowAlpha());

        Round.fill(g, left + 3, top + 4, right + 3, bottom + 4, 5, 0x55000000);
        Round.fill(g, left - 1, top - 1, right + 1, bottom + 1, 5, T.outline());
        Round.fill(g, left, top, right, bottom, 4, T.window());
        Round.top(g, left, top, right, top + 26, 4, T.bar());
        g.fill(left, top + 26, right, top + 27, T.barLine());
        Round.bottom(g, left, footerTop, right, bottom, 4, T.bar());
        g.fill(left, footerTop - 1, right, footerTop, T.barLine());
        panel(g, sideLeft, panelTop, sideRight, panelBottom);
        panel(g, optLeft, panelTop, optRight, panelBottom);

        drawTitle(g, mouseX, mouseY, partialTick);
        drawSide(g, mouseX, mouseY);
        String tooltip = drawOptions(g, mouseX, mouseY, partialTick);
        drawFooter(g, mouseX, mouseY);

        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        g.pose().popPose();

        String hovered = null;
        for (int i = hits.size() - 1; i >= 0; i--) {
            if (hits.get(i).contains(mouseX, mouseY)) {
                hovered = hits.get(i).key();
                break;
            }
        }
        if (hovered != null && !hovered.equals(hoverKey) && Util.getMillis() - lastHoverSound > 40 && openProgress() >= 1.0f && closingAt < 0) {
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.9f, 0.07f);
            lastHoverSound = Util.getMillis();
        }
        hoverKey = hovered;
        if (tooltip != null && closingAt < 0) {
            g.renderTooltip(font, Component.literal(tooltip), screenMouseX, screenMouseY);
        }
        if (closingAt >= 0 && closeProgress() >= 1.0f && minecraft != null && minecraft.screen == this) {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(0, 0, width, height, Math.round(0x70 * windowAlpha()) << 24 | 0x0E0B16);
    }

    private void heading(GuiGraphics g, String text, int x, int y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, Component.literal(text.toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD), 0, 0, color, false);
        g.pose().popPose();
    }

    private void drawTitle(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(left + 8, top + 7, left + 11, top + 20, T.accent());
        int maxW = search.getX() - 24 - (left + 16);
        String t = font.plainSubstrByWidth(title.getString().toUpperCase(Locale.ROOT), (int) (maxW / 1.25f));
        heading(g, t, left + 16, top + 9, 1.25f, T.text());
        search.setTextColor(T.text());
        search.setHint(Component.translatable("comfysmodmenu.config.search").withStyle(s -> s.withColor(T.subtext() & 0xFFFFFF)));
        int x0 = search.getX() - 18;
        int x1 = search.getX() + search.getWidth() + 4;
        int y0 = top + 5;
        int y1 = top + 21;
        boolean focused = search.isFocused();
        float h = hover("search", over("search", x0, y0, x1, y1, mouseX, mouseY));
        Round.fill(g, x0, y0, x1, y1, 2, focused ? T.accent() : T.outline());
        Round.fill(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, 1, lerpColor(T.searchFace(), T.searchHover(), h));
        g.fill(x0 + 1 + 1, y0 + 1, x1 - 1 - 1, y0 + 2, T.searchShadow());
        drawIcon(g, ModMenuScreen.MAGNIFIER, x0 + 5, y0 + 4, focused ? T.accent() : T.subtext());
        search.render(g, mouseX, mouseY, partialTick);
    }

    // Columna izquierda: archivos y secciones
    private void drawSide(GuiGraphics g, int mouseX, int mouseY) {
        int y0 = panelTop + 3;
        int y1 = panelBottom - 3;
        int content = sections.size() * SIDE_ROW;
        sideScrollTarget = Mth.clamp(sideScrollTarget, 0, Math.max(0, content - (y1 - y0)));
        clip(g, sideLeft, y0, sideRight, y1);
        int scroll = (int) Math.round(sideScroll);
        boolean searching = !search.getValue().isBlank();
        int sel = searching ? -1 : sections.indexOf(selected);
        if (sel >= 0) {
            float target = y0 + sel * SIDE_ROW - scroll;
            markerY = Float.isNaN(markerY) ? target : markerY + (target - markerY) * Math.min(1.0f, dt * 18.0f);
            int my = Math.round(markerY);
            Round.fill(g, sideLeft + 3, my, sideRight - 3, my + SIDE_ROW - 2, 2, T.accent());
            Round.fill(g, sideLeft + 4, my + 1, sideRight - 4, my + SIDE_ROW - 3, 1, T.accentSoft());
            g.fill(sideLeft + 4, my + 1, sideLeft + 6, my + SIDE_ROW - 3, T.accent());
        }
        for (int i = 0; i < sections.size(); i++) {
            int ry = y0 + i * SIDE_ROW - scroll;
            if (ry + SIDE_ROW < y0 || ry > y1) {
                continue;
            }
            Section s = sections.get(i);
            String key = "side:" + i;
            boolean on = over(key, sideLeft + 3, Math.max(ry, y0), sideRight - 3, Math.min(ry + SIDE_ROW - 2, y1), mouseX, mouseY);
            float h = hover(key, on);
            if (i != sel && h > 0.01f) {
                Round.fill(g, sideLeft + 3, ry, sideRight - 3, ry + SIDE_ROW - 2, 2, ModMenuScreen.withAlpha(T.rowHover(), h));
            }
            int x = sideLeft + 9 + (s.depth() - (s.isFile() ? 0 : 1)) * 8 + (s.isFile() ? 0 : 6);
            int avail = sideRight - 6 - x;
            if (s.isFile()) {
                boolean ok = loaded(s.spec());
                String label = font.plainSubstrByWidth(s.label().getString().toUpperCase(Locale.ROOT), avail);
                g.drawString(font, Component.literal(label).withStyle(ChatFormatting.BOLD), x, ry + 5, i == sel ? T.accentText() : ok ? T.text()
                        : T.disabled(), false);
            } else {
                g.fill(x - 6, ry + 8, x - 3, ry + 9, T.subtext());
                g.drawString(font, font.plainSubstrByWidth(s.label().getString(), avail), x, ry + 5, i == sel ? T.accentText() : T.text(), false);
            }
        }
        g.disableScissor();
    }

    // Columna derecha: las opciones. Devuelve el texto de ayuda a enseñar (o null)
    private String drawOptions(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x0 = optLeft + 8;
        int x1 = optRight - 10;
        int top0 = panelTop + 3;
        int y0 = panelTop + 26;
        int y1 = panelBottom - 3;
        String tooltip = null;
        // Cabecera: la sección (o "resultados") y, si no se puede cambiar, por qué
        boolean searching = !search.getValue().isBlank();
        Component head = searching ? Component.translatable("comfysmodmenu.config.results", shown.size())
                : selected == null ? Component.empty() : selected.label();
        heading(g, font.plainSubstrByWidth(head.getString(), x1 - x0 - 4), x0, top0 + 6, 1.0f, T.text());
        g.fill(optLeft + 3, y0 - 3, optRight - 3, y0 - 2, T.separator());
        if (!searching && selected != null) {
            String note = null;
            if (!loaded(selected.spec())) {
                note = Component.translatable("comfysmodmenu.config.not_loaded").getString();
            } else if (!editable(selected.config())) {
                note = Component.translatable("comfysmodmenu.config.read_only").getString();
            }
            if (note != null) {
                int w = font.width(note);
                g.drawString(font, note, x1 - w, top0 + 6, T.restart(), false);
            }
            if (shown.isEmpty()) {
                List<FormattedCharSequence> lines = font.split(Component.translatable(loaded(selected.spec()) ? "comfysmodmenu.config.empty"
                        : "comfysmodmenu.config.not_loaded_long"), x1 - x0);
                int ly = y0 + 10;
                for (FormattedCharSequence line : lines) {
                    g.drawString(font, line, x0, ly, T.subtext(), false);
                    ly += 10;
                }
                return null;
            }
        }
        // (las filas entran deslizándose al cambiar de sección)
        float enter = easeOut(clamp01((Util.getMillis() - sectionAt) / 220.0f));
        int slide = Math.round((1.0f - enter) * 14);
        clip(g, optLeft, y0, optRight, y1);
        int scroll = (int) Math.round(optScroll);
        int y = y0 + 2 - scroll;
        int widgetX = x1 - FIELD_W;
        int labelW = widgetX - 22 - x0;
        boolean fieldShown = false;
        for (int i = 0; i < shown.size(); i++) {
            Opt o = shown.get(i);
            List<FormattedCharSequence> desc = descCache.computeIfAbsent(o, k -> {
                String d = description(k);
                List<FormattedCharSequence> lines = d.isEmpty() ? List.of() : font.split(Component.literal(d), labelW);
                return lines.size() > 3 ? lines.subList(0, 3) : lines;
            });
            int extra = searching ? 10 : 0;
            int rowH = Math.max(28, 8 + 10 + extra + desc.size() * 9 + 6);
            if (y + rowH >= y0 && y <= y1) {
                boolean canEdit = editable(o.config());
                int ry = y;
                String rowKey = "row:" + i;
                boolean overRow = over(rowKey, optLeft + 3, Math.max(ry, y0), optRight - 3, Math.min(ry + rowH - 2, y1), mouseX, mouseY);
                float h = hover(rowKey, overRow);
                if (h > 0.01f) {
                    Round.fill(g, optLeft + 3, ry, optRight - 3, ry + rowH - 2, 2, ModMenuScreen.withAlpha(T.rowHover(), h));
                }
                int tx = x0 + slide;
                int ty = ry + 7;
                if (searching) {
                    Section sec = sectionOf(o);
                    g.drawString(font, font.plainSubstrByWidth(sec == null ? "" : sec.label().getString(), labelW), tx, ty, T.accentText(), false);
                    ty += 10;
                }
                g.drawString(font, font.plainSubstrByWidth(label(o).getString(), labelW), tx, ty, canEdit ? T.text() : T.disabled(), false);
                int dy = ty + 11;
                for (FormattedCharSequence line : desc) {
                    g.drawString(font, line, tx, dy, T.subtext(), false);
                    dy += 9;
                }
                if (o.valueSpec().restartType() != ModConfigSpec.RestartType.NONE) {
                    int lw = Math.min(labelW, font.width(label(o)));
                    g.drawString(font, "*", tx + lw + 2, ty, T.restart(), false);
                    if (overRow && mouseX >= tx + lw && mouseX < tx + lw + 8 && mouseY >= ty && mouseY < ty + 9) {
                        tooltip = Component.translatable(o.valueSpec().restartType() == ModConfigSpec.RestartType.GAME
                                ? "comfysmodmenu.config.needs_game" : "comfysmodmenu.config.needs_world").getString();
                    }
                }
                int wy = ry + Math.max(5, (rowH - 2) / 2 - 8);
                if (drawWidget(g, o, i, widgetX + slide, wy, canEdit, mouseX, mouseY, y0, y1, partialTick)) {
                    fieldShown = true;
                }
                // Restablecer (si no tiene el valor de fábrica)
                if (canEdit && !isDefault(o)) {
                    String key = "reset:" + i;
                    int bx = (o.value().getDefault() instanceof Boolean ? widgetX + FIELD_W - ModMenuScreen.TOGGLE_W : widgetX) - 20 + slide;
                    boolean on = over(key, bx, Math.max(wy, y0), bx + 16, Math.min(wy + 16, y1), mouseX, mouseY);
                    float sink = pressed(key);
                    drawButton(g, bx, wy, 16, 16, hover(key, on), sink, false, true);
                    drawIcon(g, RESET, bx + 4, wy + 3 + Math.round(2 * sink), T.text());
                    if (on) {
                        tooltip = Component.translatable("comfysmodmenu.config.reset", text(o.value().getDefault())).getString();
                    }
                }
            }
            y += rowH;
        }
        optContentH = y + scroll - (y0 + 2);
        optScrollTarget = Mth.clamp(optScrollTarget, 0, Math.max(0, optContentH - (y1 - y0) + 4));
        g.disableScissor();
        if (!fieldShown && editing != null) {
            // (la fila que se estaba escribiendo ya no se ve: se aplica)
            stopEditing(true);
        }
        // Barra de desplazamiento
        int view = y1 - y0;
        if (optContentH > view) {
            int bx = optRight - 6;
            g.fill(bx, y0, bx + 3, y1, T.separator());
            int barH = Math.max(14, view * view / optContentH);
            int by = y0 + (int) ((view - barH) * (optScroll / Math.max(1.0, optContentH - view + 4)));
            g.fill(bx, by, bx + 3, by + barH, T.subtext());
        }
        return tooltip;
    }

    private Section sectionOf(Opt o) {
        for (Section s : sections) {
            if (s.config() == o.config() && s.path().equals(o.parent())) {
                return s;
            }
        }
        return null;
    }

    // El control de una opción. Devuelve true si es la que se está escribiendo (su campo se dibujó)
    private boolean drawWidget(GuiGraphics g, Opt o, int i, int x, int y, boolean canEdit, int mouseX, int mouseY, int clipTop, int clipBottom,
            float partialTick) {
        Object value = get(o);
        Object def = o.value().getDefault();
        if (def instanceof Boolean) {
            String key = "bool:" + i;
            int tx = x + FIELD_W - ModMenuScreen.TOGGLE_W;
            boolean on = canEdit && over(key, tx, Math.max(y + 1, clipTop), tx + ModMenuScreen.TOGGLE_W, Math.min(y + 15, clipBottom), mouseX,
                    mouseY);
            float t = approach("t:" + o.spec().hashCode() + ":" + String.join(".", o.path()), Boolean.TRUE.equals(value) ? 1.0f : 0.0f, 0.15f);
            drawToggle(g, tx, y + 1, t, canEdit, hover(key, on));
            return false;
        }
        if (def instanceof Enum<?>) {
            String key = "enum:" + i;
            boolean on = canEdit && over(key, x, Math.max(y, clipTop), x + FIELD_W, Math.min(y + 16, clipBottom), mouseX, mouseY);
            float sink = pressed(key);
            drawButton(g, x, y, FIELD_W, 16, hover(key, on), sink, false, canEdit);
            String label = font.plainSubstrByWidth(text(value), FIELD_W - 20);
            g.drawCenteredString(font, label, x + FIELD_W / 2, y + 4 + Math.round(2 * sink), canEdit ? T.text() : T.disabled());
            drawIcon(g, ModMenuScreen.ARROW_RIGHT, x + FIELD_W - 11, y + 4 + Math.round(2 * sink), canEdit ? T.subtext() : T.disabled());
            return false;
        }
        ModConfigSpec.Range<?> range = def instanceof Number ? o.valueSpec().getRange() : null;
        int fx = x;
        int fw = FIELD_W;
        if (range != null && range.getMin() instanceof Number min && range.getMax() instanceof Number max
                && max.doubleValue() - min.doubleValue() < 1.0e7) {
            // Deslizador + número
            String key = "slider:" + i;
            int sx = x;
            int sw = SLIDER_W;
            boolean on = canEdit && over(key, sx - 2, Math.max(y, clipTop), sx + sw + 2, Math.min(y + 16, clipBottom), mouseX, mouseY);
            double f = (((Number) value).doubleValue() - min.doubleValue()) / Math.max(1.0e-9, max.doubleValue() - min.doubleValue());
            float shown01 = approach("s:" + i + ":" + o.key(), (float) Mth.clamp(f, 0.0, 1.0), 0.08f);
            int ty = y + 7;
            g.fill(sx, ty - 1, sx + sw, ty + 3, T.outline());
            g.fill(sx + 1, ty, sx + sw - 1, ty + 2, T.toggleOff());
            int kx = sx + Math.round((sw - 8) * shown01);
            g.fill(sx + 1, ty, kx + 4, ty + 2, canEdit ? T.accent() : T.disabled());
            Round.fill(g, kx, y + 2, kx + 8, y + 14, 2, T.outline());
            Round.fill(g, kx + 1, y + 3, kx + 7, y + 13, 1, T.buttonShadow());
            Round.top(g, kx + 1, y + 3, kx + 7, y + 11, 1, canEdit ? lerpColor(T.button(), T.buttonHover(), hover(key, on || dragging == o)) : T.disabledFace());
            fx = x + sw + 4;
            fw = FIELD_W - sw - 4;
        }
        String key = "edit:" + i;
        boolean on = canEdit && over(key, fx, Math.max(y, clipTop), fx + fw, Math.min(y + 16, clipBottom), mouseX, mouseY);
        float h = hover(key, on);
        boolean isEditing = editing == o;
        int border = isEditing ? (fieldInvalid ? T.restart() : T.accent()) : T.outline();
        Round.fill(g, fx, y, fx + fw, y + 16, 2, border);
        Round.fill(g, fx + 1, y + 1, fx + fw - 1, y + 15, 1, canEdit ? lerpColor(T.searchFace(), T.searchHover(), h) : T.disabledFace());
        g.fill(fx + 1 + 1, y + 1, fx + fw - 1 - 1, y + 2, T.searchShadow());
        if (isEditing) {
            field.setX(fx + 4);
            field.setY(y + 4);
            field.setWidth(fw - 8);
            field.setTextColor(fieldInvalid ? T.restart() : T.text());
            field.render(g, mouseX, mouseY, partialTick);
            return true;
        }
        String label = font.plainSubstrByWidth(text(value), fw - 8);
        g.drawString(font, label, fx + 4, y + 4, canEdit ? T.text() : T.disabled(), false);
        return false;
    }

    private void drawFooter(GuiGraphics g, int mouseX, int mouseY) {
        int doneW = 90;
        int doneX = right - 8 - doneW;
        int by = footerTop + 5;
        int x = left + 8;
        boolean searching = !search.getValue().isBlank();
        boolean anyEditable = false;
        for (Opt o : shown) {
            if (editable(o.config())) {
                anyEditable = true;
                break;
            }
        }
        Component resetAll = Component.translatable("comfysmodmenu.config.reset_all");
        int rw = font.width(resetAll) + 14;
        boolean resetOk = anyEditable && !shown.isEmpty();
        boolean onReset = resetOk && over("reset_all", x, by, x + rw, by + 20, mouseX, mouseY);
        float sink = pressed("reset_all");
        drawButton(g, x, by, rw, 20, hover("reset_all", onReset), sink, false, resetOk);
        g.drawCenteredString(font, resetAll, x + rw / 2, by + 6 + Math.round(2 * sink), resetOk ? T.text() : T.disabled());
        x += rw + 6;
        if (original != null) {
            Component orig = Component.translatable("comfysmodmenu.config.original");
            int ow = font.width(orig) + 14;
            boolean onOrig = over("original", x, by, x + ow, by + 20, mouseX, mouseY);
            float s2 = pressed("original");
            drawButton(g, x, by, ow, 20, hover("original", onOrig), s2, false, true);
            g.drawCenteredString(font, orig, x + ow / 2, by + 6 + Math.round(2 * s2), T.text());
            x += ow + 6;
        }
        Component status = restart == ModConfigSpec.RestartType.GAME ? Component.translatable("comfysmodmenu.config.restart_game")
                : restart == ModConfigSpec.RestartType.WORLD ? Component.translatable("comfysmodmenu.config.restart_world")
                : !dirty.isEmpty() ? Component.translatable("comfysmodmenu.config.unsaved") : Component.empty();
        g.drawString(font, font.plainSubstrByWidth(status.getString(), doneX - x - 8), x + 4, footerTop + 11,
                restart != ModConfigSpec.RestartType.NONE ? T.restart() : T.subtext(), false);
        boolean on = over("done", doneX, by, doneX + doneW, by + 20, mouseX, mouseY);
        float s3 = pressed("done");
        drawButton(g, doneX, by, doneW, 20, hover("done", on), s3, true, true);
        g.drawCenteredString(font, Component.translatable("comfysmodmenu.done").withStyle(ChatFormatting.BOLD), doneX + doneW / 2,
                by + 6 + Math.round(2 * s3), 0xFFFFFFFF);
        if (searching) {
            return;
        }
    }

    // ---- Escribir en un campo

    private void startEditing(Opt o) {
        stopEditing(true);
        editing = o;
        Object v = get(o);
        field.setValue(v instanceof Enum<?> e ? e.name() : v instanceof Double d ? text(d) : text(v));
        field.moveCursorToEnd(false);
        field.setHighlightPos(0);
        fieldInvalid = false;
        field.setFocused(true);
        setFocused(field);
        search.setFocused(false);
    }

    private void stopEditing(boolean apply) {
        if (editing == null) {
            return;
        }
        Opt o = editing;
        if (apply) {
            Object v = parse(o, field.getValue());
            if (v != null && o.valueSpec().test(v)) {
                if (!v.equals(get(o))) {
                    set(o, v);
                    sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, 0.4f);
                }
            } else {
                sound(SoundEvents.VILLAGER_NO, 1.3f, 0.35f);
            }
        }
        editing = null;
        fieldInvalid = false;
        if (field != null) {
            field.setFocused(false);
        }
        if (getFocused() == field) {
            setFocused(null);
        }
    }

    // El deslizador: del ratón al valor (redondeado a algo razonable)
    private void dragTo(int mouseX) {
        Opt o = dragging;
        ModConfigSpec.Range<?> range = o.valueSpec().getRange();
        if (range == null || !(range.getMin() instanceof Number min) || !(range.getMax() instanceof Number max)) {
            return;
        }
        int index = shown.indexOf(o);
        Hit hit = null;
        for (Hit h : hits) {
            if (h.key().equals("slider:" + index)) {
                hit = h;
            }
        }
        if (hit == null) {
            return;
        }
        double f = Mth.clamp((mouseX - (hit.x0() + 2) - 4) / (double) (SLIDER_W - 8), 0.0, 1.0);
        double raw = min.doubleValue() + (max.doubleValue() - min.doubleValue()) * f;
        Object def = o.value().getDefault();
        Object v;
        if (def instanceof Integer) {
            v = (int) Math.round(raw);
        } else if (def instanceof Long) {
            v = Math.round(raw);
        } else if (def instanceof Float) {
            v = (float) (Math.round(raw * 100.0) / 100.0);
        } else {
            double span = max.doubleValue() - min.doubleValue();
            double step = span > 100 ? 1.0 : span > 10 ? 0.1 : 0.01;
            v = Mth.clamp(Math.round(raw / step) * step, min.doubleValue(), max.doubleValue());
        }
        if (!v.equals(get(o)) && o.valueSpec().test(v)) {
            set(o, v);
        }
    }

    // ---- Ratón

    @Override
    public boolean mouseClicked(double screenX, double screenY, int button) {
        if (closingAt >= 0) {
            return true;
        }
        double mx = unscaleX(screenX);
        double my = unscaleY(screenY);
        String key = null;
        for (int i = hits.size() - 1; i >= 0; i--) {
            if (hits.get(i).contains(mx, my)) {
                key = hits.get(i).key();
                if (!key.startsWith("row:")) {
                    break;
                }
            }
        }
        if ("search".equals(key)) {
            stopEditing(true);
            search.setFocused(true);
            setFocused(search);
            search.mouseClicked(Math.max(mx, search.getX()), my, button);
            return true;
        }
        search.setFocused(false);
        if (key != null && key.startsWith("edit:") && editing != null && editing == optAt(key)) {
            field.mouseClicked(mx, my, button);
            return true;
        }
        if (editing != null) {
            stopEditing(true);
        }
        if (key == null || key.startsWith("row:")) {
            return true;
        }
        if (key.startsWith("side:")) {
            select(sections.get(Integer.parseInt(key.substring(5))), true);
            return true;
        }
        press(key);
        Opt o = optAt(key);
        if (key.startsWith("bool:") && o != null) {
            boolean now = Boolean.TRUE.equals(get(o));
            set(o, !now);
            sound(SoundEvents.UI_BUTTON_CLICK.value(), now ? 0.85f : 1.25f, 0.5f);
            return true;
        }
        if (key.startsWith("enum:") && o != null) {
            cycle(o, button == 1 ? -1 : 1);
            return true;
        }
        if (key.startsWith("slider:") && o != null) {
            dragging = o;
            dragTo((int) mx);
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.4f, 0.3f);
            return true;
        }
        if (key.startsWith("edit:") && o != null) {
            startEditing(o);
            click(1.3f);
            return true;
        }
        if (key.startsWith("reset:") && o != null) {
            set(o, o.value().getDefault());
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 0.9f, 0.5f);
            return true;
        }
        switch (key) {
            case "reset_all" -> {
                for (Opt opt : shown) {
                    if (editable(opt.config()) && !isDefault(opt)) {
                        set(opt, opt.value().getDefault());
                    }
                }
                sound(SoundEvents.UI_BUTTON_CLICK.value(), 0.8f, 0.5f);
                sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f, 0.5f);
            }
            case "original" -> {
                click(1.0f);
                save();
                if (minecraft != null && original != null) {
                    ModMenuScreen.openSafely(minecraft, this, original);
                }
            }
            case "done" -> {
                click(1.0f);
                onClose();
            }
            default -> {
            }
        }
        return true;
    }

    private Opt optAt(String key) {
        int colon = key.indexOf(':');
        try {
            int i = Integer.parseInt(key.substring(colon + 1));
            return i >= 0 && i < shown.size() ? shown.get(i) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private void cycle(Opt o, int dir) {
        Object v = get(o);
        if (!(v instanceof Enum<?> e)) {
            return;
        }
        Enum[] all = e.getDeclaringClass().getEnumConstants();
        int i = e.ordinal();
        for (int n = 0; n < all.length; n++) {
            i = Math.floorMod(i + dir, all.length);
            if (o.valueSpec().test(all[i])) {
                set(o, all[i]);
                break;
            }
        }
        sound(SoundEvents.UI_BUTTON_CLICK.value(), dir > 0 ? 1.15f : 0.95f, 0.45f);
    }

    private void click(float pitch) {
        sound(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.5f);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging != null) {
            dragging = null;
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.1f, 0.25f);
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double screenX, double screenY, double scrollX, double scrollY) {
        double mx = unscaleX(screenX);
        if (mx < sideRight) {
            sideScrollTarget = Math.max(0, sideScrollTarget - scrollY * SIDE_ROW * 2);
        } else {
            optScrollTarget = Math.max(0, optScrollTarget - scrollY * 30);
        }
        return true;
    }

    // ---- Teclado: Intro aplica lo escrito, Esc lo cancela (o deja de buscar, o cierra)

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (editing != null) {
            if (keyCode == 257 || keyCode == 335) {
                if (fieldInvalid) {
                    sound(SoundEvents.VILLAGER_NO, 1.3f, 0.35f);
                } else {
                    stopEditing(true);
                }
                return true;
            }
            if (keyCode == 256) {
                stopEditing(false);
                return true;
            }
            return field.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == 256 && search.isFocused()) {
            search.setFocused(false);
            setFocused(null);
            return true;
        }
        if (!search.isFocused() && (keyCode == 264 || keyCode == 265) && !sections.isEmpty()) {
            int i = Mth.clamp(sections.indexOf(selected) + (keyCode == 264 ? 1 : -1), 0, sections.size() - 1);
            select(sections.get(i), true);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (editing != null) {
            return field.charTyped(codePoint, modifiers);
        }
        return super.charTyped(codePoint, modifiers);
    }

    // ---- Guardar y cerrar

    private void save() {
        for (ModConfigSpec spec : dirty) {
            try {
                spec.save();
            } catch (RuntimeException e) {
                ComfysModMenu.LOGGER.warn("Comfy's Mod Menu: could not save a config of {}", modId, e);
            }
        }
        dirty.clear();
    }

    @Override
    public void onClose() {
        if (closingAt >= 0) {
            return;
        }
        stopEditing(true);
        save();
        closingAt = Util.getMillis();
        sound(SoundEvents.UI_TOAST_OUT, 1.35f, 0.4f);
    }

    @Override
    public void removed() {
        stopEditing(true);
        save();
    }

    // ---- Para las pruebas (DevModMenuShot)

    void devSection(int index) {
        if (index >= 0 && index < sections.size()) {
            select(sections.get(index), false);
        }
    }

    void devSearch(String text) {
        search.setValue(text);
        refresh();
    }

    void devEditFirstField() {
        for (Opt o : shown) {
            if (!(o.value().getDefault() instanceof Boolean) && !(o.value().getDefault() instanceof Enum<?>) && editable(o.config())) {
                startEditing(o);
                field.setValue("???");
                return;
            }
        }
    }

    String devState() {
        return modName + " secciones=" + sections.size() + " opciones=" + options.size() + " vistas=" + shown.size();
    }
}
