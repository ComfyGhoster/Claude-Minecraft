package com.comfyghoster.comfyshud.client;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfyshud.ComfysHud;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.fml.loading.FMLPaths;

// DÓNDE VA CADA PIEZA DEL HUD. Cada elemento se dibuja como si empezara en (0, 0) y esta clase lo coloca y lo escala. El sitio se guarda como
// un ANCLA (izquierda/centro/derecha y arriba/centro/abajo) más una distancia: así, al cambiar el tamaño de la ventana o la escala de la
// interfaz, lo que estaba en una esquina sigue en su esquina.
// Todo se mide dentro de la ZONA SEGURA (los márgenes de HudMargin, que dejan sitio a las franjas de Comfy's Panorama) y nada puede salirse
// de ella. Lo que el jugador mueve con el editor (settings/HudEditorScreen) se guarda en config/comfyshud-hud.json
public final class HudLayout {
    public enum Element {
        // Sitio y tamaño de fábrica: los que eligió el usuario con el editor el 2026-12-26 (su tamaño es el 100 %)
        HOTBAR(0, 0, 7.0f, 6.0f, 2.0f / 3.0f, 1), COMPASS(1, 0, 0.0f, 0.0f, 2.0f / 3.0f, 1), STATS(2, 0, -12.0f, 0.0f, 4.0f / 3.0f, 2),
        PORTRAIT(0, 2, 24.0f, -9.0f, 2.0f / 3.0f, 1), MAP(1, 2, 0.0f, -6.0f, 2.0f / 3.0f, 1);

        private final Place standard;
        // La escala del 100 %, y cuántos píxeles de dibujo caben en uno de la interfaz (los iconos de la vida tienen el doble de detalle)
        private final float base;
        private final int detail;

        Element(int anchorX, int anchorY, float dx, float dy, float base, int detail) {
            standard = new Place(anchorX, anchorY, dx, dy, 100.0f);
            this.base = base;
            this.detail = detail;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    // Anclas: 0 = izquierda/arriba, 1 = centro, 2 = derecha/abajo. dx, dy: distancia desde el ancla en píxeles de la interfaz.
    // percent: el tamaño, donde 100 es el de fábrica
    public record Place(int anchorX, int anchorY, float dx, float dy, float percent) {
    }

    // Lo que ocupa en la pantalla (ya escalado)
    public record Box(float x, float y, float width, float height, float scale) {
        public float right() {
            return x + width;
        }

        public float bottom() {
            return y + height;
        }

        public boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }
    }

    // box: el elemento; taken: todo lo que ocupa, con lo que le sobresale por un lado (la mano izquierda de la hotbar, la absorción...)
    private record Drawn(Box box, Box taken, long at) {
    }

    public static final int MIN_PERCENT = 10;
    public static final int MAX_PERCENT = 400;
    // Un elemento cuenta como "a la vista" si se dibujó hace menos de esto
    private static final long FRESH_MS = 250L;

    private static final Map<Element, Place> CUSTOM = new EnumMap<>(Element.class);
    private static final Map<Element, Drawn> DRAWN = new EnumMap<>(Element.class);
    // La escala del elemento que se está dibujando (0 = ninguno) y las texturas suavizadas para él
    private static float drawing;
    private static final Set<ResourceLocation> SMOOTHED = new HashSet<>();
    private static boolean loaded;
    // Con el editor abierto se dibuja todo, también lo que ahora no tocaría (el mapa en primera persona, la vida en creativo...)
    private static boolean editing;

    private HudLayout() {
    }

    public static boolean editing() {
        return editing;
    }

    public static void setEditing(boolean value) {
        editing = value;
    }

    public static Place place(Element element) {
        load();
        return CUSTOM.getOrDefault(element, element.standard);
    }

    public static boolean isCustom(Element element) {
        load();
        return CUSTOM.containsKey(element);
    }

    // ---- Colocar y dibujar

    // Calcula el sitio de un elemento que mide width x height sin escalar. "factor" ajusta su escala (para los que tienen dos estilos)
    public static Box locate(GuiGraphics g, Element element, float width, float height, float factor) {
        Place place = place(element);
        float left = HudMargin.left();
        float top = HudMargin.top();
        float areaW = Math.max(1.0f, g.guiWidth() - 2 * left);
        float areaH = Math.max(1.0f, g.guiHeight() - top - HudMargin.bottom());
        // Al 100 % se redondea para que el pixel art salga perfecto en cualquier escala de interfaz; si el jugador elige otro tamaño, se
        // respeta EXACTO (y las texturas se suavizan si hace falta: ver sample)
        float scale = element.base * factor * place.percent() / 100.0f;
        if (place.percent() == 100.0f) {
            scale = crisp(scale, factor == 1.0f ? element.detail : 1);
        }
        scale = Math.min(scale, Math.min(areaW / width, areaH / height));
        float w = width * scale;
        float h = height * scale;
        float x = left + (areaW - w) * place.anchorX() / 2.0f + place.dx();
        float y = top + (areaH - h) * place.anchorY() / 2.0f + place.dy();
        x = Mth.clamp(x, left, Math.max(left, left + areaW - w));
        y = Mth.clamp(y, top, Math.max(top, top + areaH - h));
        return new Box(snap(x), snap(y), w, h, scale);
    }

    // Apunta lo que ocupa (para que los demás no lo pisen) y prepara el dibujo: a partir de aquí, (0, 0) es la esquina del elemento
    public static void begin(GuiGraphics g, Element element, Box box) {
        DRAWN.put(element, new Drawn(box, box, Util.getMillis()));
        g.pose().pushPose();
        g.pose().translate(box.x(), box.y(), 0.0f);
        g.pose().scale(box.scale(), box.scale(), 1.0f);
        drawing = box.scale();
    }

    public static void end(GuiGraphics g) {
        g.pose().popPose();
        drawing = 0.0f;
        // Las texturas suavizadas vuelven a su estado normal (el inventario usa algunas de ellas)
        for (ResourceLocation texture : SMOOTHED) {
            Minecraft.getInstance().getTextureManager().getTexture(texture).setFilter(false, false);
        }
        SMOOTHED.clear();
    }

    // Antes de dibujar una textura del HUD. Con un tamaño que no es exacto (58 %, 37 %...) un píxel del dibujo no cae en un número entero
    // de píxeles de la pantalla: a tamaños pequeños unos se perderían y otros saldrían dobles, así que se suaviza. detail: píxeles de
    // dibujo por cada uno de la interfaz
    static void sample(ResourceLocation texture, int detail) {
        if (drawing <= 0.0f) {
            return;
        }
        float pixels = drawing * (float) Minecraft.getInstance().getWindow().getGuiScale() / detail;
        if (pixels < 2.0f && Math.abs(pixels - Math.round(pixels)) > 0.02f && SMOOTHED.add(texture)) {
            Minecraft.getInstance().getTextureManager().getTexture(texture).setFilter(true, false);
        }
    }

    // Algo le sobresale al elemento por la izquierda y/o por la derecha (en píxeles de la pantalla): los demás tampoco deben pisarlo
    static void extend(Element element, Box box, float left, float right) {
        DRAWN.put(element, new Drawn(box, new Box(box.x() - left, box.y(), box.width() + left + right, box.height(), box.scale()),
                Util.getMillis()));
    }

    // Dónde está ahora un elemento, o null si no se ve
    public static Box shown(Element element) {
        Drawn drawn = fresh(element);
        return drawn == null ? null : drawn.box();
    }

    // Todo lo que ocupa, con lo que le sobresale, o null si no se ve
    static Box taken(Element element) {
        Drawn drawn = fresh(element);
        return drawn == null ? null : drawn.taken();
    }

    private static Drawn fresh(Element element) {
        Drawn drawn = DRAWN.get(element);
        return drawn == null || Util.getMillis() - drawn.at() > FRESH_MS ? null : drawn;
    }

    // Hasta dónde llega por abajo lo que hay en la parte de ARRIBA entre dos columnas de la pantalla (0 si nada): para las barras de jefe
    // y los iconos de efectos, que se bajan para no pisar el HUD
    static float topOccupied(GuiGraphics g, float x0, float x1) {
        float bottom = 0.0f;
        for (Element element : Element.values()) {
            Box box = taken(element);
            if (box != null && box.y() + box.height() / 2.0f < g.guiHeight() / 2.0f && box.right() > x0 && box.x() < x1) {
                bottom = Math.max(bottom, box.bottom());
            }
        }
        return bottom;
    }

    // Lo que ocupa el HUD en el centro de ABAJO, medido desde el borde de la pantalla (0 si nada). Lo leen por reflexión otros mods
    // Comfy's (los subtítulos de Comfy's Thoughts) para subir sus textos
    public static int bottomCenterHeight() {
        int screenW = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int screenH = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        float top = screenH;
        for (Element element : Element.values()) {
            Box box = taken(element);
            if (box != null && box.bottom() > screenH * 0.75f && box.x() < screenW / 2.0f + 40 && box.right() > screenW / 2.0f - 40) {
                top = Math.min(top, box.y());
            }
        }
        return Math.round(screenH - top);
    }

    // La parte de abajo y del centro que ocupa Minecraft (su barra rápida, sus corazones...) si el jugador ha apagado las nuestras: la pieza
    // que cae encima sube lo justo
    static Box aboveVanilla(GuiGraphics g, Box box) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) {
            return box;
        }
        int tall = 0;
        if (mc.gameMode.canHurtPlayer() && !StatusHud.healthShown()) {
            // (los corazones en filas de 10, más juntas cuantas más hay; encima, la armadura o el aire)
            int rows = Mth.ceil((mc.player.getMaxHealth() + mc.player.getAbsorptionAmount()) / 20.0f);
            tall = 39 + 11 + (rows - 1) * Math.max(3, 12 - rows) + 10;
        } else if (!Hotbar.active()) {
            tall = StatusHud.experienceShown() ? 24 : 38;
        }
        // (91: la mitad de lo que mide la barra de Minecraft)
        float limit = g.guiHeight() - tall - 2;
        if (tall == 0 || box.bottom() <= limit || box.right() < g.guiWidth() / 2.0f - 93 || box.x() > g.guiWidth() / 2.0f + 93) {
            return box;
        }
        return new Box(box.x(), Math.max(0.0f, snap(limit - box.height())), box.width(), box.height(), box.scale());
    }

    // Recorta el dibujo a un rectángulo del elemento. (El recorte de Minecraft no tiene en cuenta la posición ni la escala puestas con
    // pose(), así que aquí se convierten las esquinas a coordenadas de la pantalla)
    static void scissor(GuiGraphics g, float x0, float y0, float x1, float y1) {
        Matrix4f pose = g.pose().last().pose();
        Vector3f a = pose.transformPosition(new Vector3f(x0, y0, 0.0f));
        Vector3f b = pose.transformPosition(new Vector3f(x1, y1, 0.0f));
        g.enableScissor(Math.round(a.x), Math.round(a.y), Math.round(b.x), Math.round(b.y));
    }

    // La escala que hace que cada píxel del dibujo mida un número entero de píxeles de la pantalla (si no, el pixel art sale desigual)
    private static float crisp(float scale, int detail) {
        float gui = (float) Minecraft.getInstance().getWindow().getGuiScale();
        return Math.max(1.0f, Math.round(scale * gui / detail)) * detail / gui;
    }

    private static float snap(float value) {
        float gui = (float) Minecraft.getInstance().getWindow().getGuiScale();
        return Math.round(value * gui) / gui;
    }

    // ---- Mover (el editor)

    // Lleva un elemento a esa esquina de la pantalla. El ancla se elige sola, según el tercio de la pantalla donde queda su centro
    public static void moveTo(Element element, float x, float y, int guiWidth, int guiHeight) {
        Box box = shown(element);
        if (box == null) {
            return;
        }
        float left = HudMargin.left();
        float top = HudMargin.top();
        float areaW = guiWidth - 2 * left;
        float areaH = guiHeight - top - HudMargin.bottom();
        x = Mth.clamp(x, left, Math.max(left, left + areaW - box.width()));
        y = Mth.clamp(y, top, Math.max(top, top + areaH - box.height()));
        int anchorX = Mth.clamp((int) ((x + box.width() / 2.0f) / guiWidth * 3.0f), 0, 2);
        int anchorY = Mth.clamp((int) ((y + box.height() / 2.0f) / guiHeight * 3.0f), 0, 2);
        float dx = x - (left + (areaW - box.width()) * anchorX / 2.0f);
        float dy = y - (top + (areaH - box.height()) * anchorY / 2.0f);
        put(element, new Place(anchorX, anchorY, dx, dy, place(element).percent()));
    }

    public static int percent(Element element) {
        return Math.round(place(element).percent());
    }

    // Cualquier tamaño entero entre el mínimo y el máximo
    public static void setPercent(Element element, int percent) {
        Place p = place(element);
        put(element, new Place(p.anchorX(), p.anchorY(), p.dx(), p.dy(), Mth.clamp(percent, MIN_PERCENT, MAX_PERCENT)));
    }

    // Lo que queda igual que de fábrica no se guarda como cambio del jugador
    private static void put(Element element, Place p) {
        Place s = element.standard;
        if (p.anchorX() == s.anchorX() && p.anchorY() == s.anchorY() && Math.abs(p.dx() - s.dx()) < 0.5f && Math.abs(p.dy() - s.dy()) < 0.5f
                && Math.abs(p.percent() - 100.0f) < 0.5f) {
            CUSTOM.remove(element);
        } else {
            CUSTOM.put(element, p);
        }
    }

    public static void reset(Element element) {
        CUSTOM.remove(element);
    }

    public static void resetAll() {
        CUSTOM.clear();
    }

    public static Map<Element, Place> snapshot() {
        load();
        return new EnumMap<>(CUSTOM);
    }

    public static void restore(Map<Element, Place> places) {
        CUSTOM.clear();
        CUSTOM.putAll(places);
    }

    // ---- Guardar y leer

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("comfyshud-hud.json");
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        if (!Files.exists(file())) {
            return;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonObject();
            for (Element element : Element.values()) {
                if (root.has(element.id())) {
                    JsonObject o = root.getAsJsonObject(element.id());
                    // (los archivos de antes guardaban la escala, no el porcentaje)
                    int percent = Math.round(o.has("percent") ? o.get("percent").getAsFloat() : o.get("scale").getAsFloat() / element.base * 100.0f);
                    put(element, new Place(Mth.clamp(o.get("anchorX").getAsInt(), 0, 2), Mth.clamp(o.get("anchorY").getAsInt(), 0, 2),
                            o.get("dx").getAsFloat(), o.get("dy").getAsFloat(), Mth.clamp(percent, MIN_PERCENT, MAX_PERCENT)));
                }
            }
        } catch (Exception e) {
            ComfysHud.LOGGER.warn("Could not read {}; the HUD uses its standard places", file(), e);
            CUSTOM.clear();
        }
    }

    // Solo se guarda lo que el jugador ha movido: lo demás sigue la distribución de fábrica
    public static void save() {
        JsonObject root = new JsonObject();
        CUSTOM.forEach((element, p) -> {
            JsonObject o = new JsonObject();
            o.addProperty("anchorX", p.anchorX());
            o.addProperty("anchorY", p.anchorY());
            o.addProperty("dx", p.dx());
            o.addProperty("dy", p.dy());
            o.addProperty("percent", Math.round(p.percent()));
            root.add(element.id(), o);
        });
        try {
            Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(root), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            ComfysHud.LOGGER.warn("Could not save {}", file(), e);
        }
    }
}
