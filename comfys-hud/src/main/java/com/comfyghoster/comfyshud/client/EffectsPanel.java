package com.comfyghoster.comfyshud.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Vector2i;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// El panel de EFECTOS, a la izquierda del inventario de fantasía (y de la ventana de accesorios): los efectos que tienes ahora mismo
// (pociones, comida, balizas...), separados en grupos, cada uno con su hoja: "Buenos" (hoja verde), "Malos" (hoja roja de otoño) y
// "Otros" (hoja dorada: los neutrales, que ni ayudan ni hacen daño, como Brillo o Mal presagio).
// Cada efecto va en una fila: su icono (el mismo de Minecraft) en un hueco como los de la mochila, con el borde del color de su grupo;
// el nombre con el nivel en números romanos (Fuerza III); el tiempo que le queda (m:ss, o ∞ si no se acaba) y una barrita que se vacía
// con el tiempo. Al pasar el ratón, una explicación con lo que hace. Si hay tantos que no caben, la rueda del ratón los desplaza; si no hay
// sitio a lo ancho, se enseñan solo los iconos con su tiempo debajo ("modo compacto").
// Es de la misma corteza que la ventana de accesorios (sprites/panel.png) y, al abrir, sale deslizándose desde detrás del inventario.
// Lo usan PackScreen y PackCuriosScreen. Las dos llevan la marca "Host": así este archivo sabe que, mientras están abiertas, tiene que
// esconder los iconos de efectos que Minecraft pone arriba a la derecha de la pantalla (si no, se verían dos veces)
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class EffectsPanel {
    // La marca de las pantallas que enseñan este panel (una "interfaz" sin nada dentro: solo sirve para preguntar "¿eres una de ellas?")
    public interface Host {
    }

    private static final ResourceLocation PANEL = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "panel");
    private static final ResourceLocation DIVIDER = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "divider");

    // --- Medidas, en "unidades de panel" (como el inventario: 1 unidad = 1 píxel de las texturas; luego se escala)
    public static final int GAP = 6;            // separación entre este panel y el inventario
    public static final int FULL_W = 136;       // ancho con nombres
    static final int FULL_MIN_W = 104;          // lo mínimo para enseñar nombres (los largos se recortan con "...")
    static final int COMPACT_W = 48;            // solo iconos
    private static final int INSET = 12;        // del borde del panel al contenido (la corteza y su sombra miden 11)
    private static final int CLIP = 9;          // al desplazar, las filas se esconden bajo el borde claro de la corteza
    private static final int ICON = 20;         // el hueco del icono (el icono de Minecraft mide 18)
    private static final int ROW_H = 22;
    private static final int COMPACT_ROW_H = 29;
    private static final int HEADER_H = 13;
    private static final int COMPACT_HEADER_H = 10;
    private static final int GROUP_GAP = 4;
    private static final int SCROLLBAR = 4;     // lo que se come la barra de desplazamiento (cuando hace falta)

    // --- Colores: los tonos de madera de los huecos del inventario, el crema de los números del HUD y el dorado de los marcos
    private static final int CREAM = 0xF4EEDC;
    private static final int GOLD = 0xE9C46A;
    private static final int MUTED = 0xB8A27F;
    private static final int WARNING = 0xF08A5A;
    private static final int SLOT_FILL = 0x170F09;
    private static final int SLOT_SHADOW = 0x0D0805;
    private static final int WOOD_SHADE = 0x170D07;
    private static final int HOVER_BORDER = 0xD8F5A0;

    // La hoja de los títulos de grupo, en pixel art (como las del HUD): o = contorno, d = oscuro, m = medio, L = claro. El rabito queda
    // abajo a la izquierda (desde ahí se mece con el "viento")
    private static final String[] LEAF = {
            "....ooo.",
            "..ooLLLo",
            ".oLLLmLo",
            ".oLmmmdo",
            "oLmmddo.",
            "oLmddo..",
            "oddoo...",
            "o.......",
    };

    // Los tres grupos, en el orden en que se dibujan. Cada uno con: su nombre en las traducciones, el color de su texto, el borde de sus
    // huecos (claro arriba e izquierda, oscuro abajo y derecha, como los de la mochila; el verde es el mismo que el de la barra rápida) y
    // los colores de su hoja (contorno, oscuro, medio y claro)
    private enum Group {
        GOOD("good", 0x9BD873, 0x8DB65A, 0x3F6A2A, new int[] { 0x14290E, 0x2F6B2A, 0x4E9A3A, 0x84C653 }),
        BAD("bad", 0xEE7A60, 0xC9543F, 0x62231A, new int[] { 0x2A0E08, 0x7A2418, 0xB23A26, 0xE8684A }),
        OTHER("other", 0xE9C46A, 0xD9B45A, 0x7A5A22, new int[] { 0x2A1E08, 0x8A6420, 0xC9A040, 0xF2D27A });

        final String id;
        final int text;
        final int light;
        final int dark;
        final int[] leaf;

        Group(String id, int text, int light, int dark, int[] leaf) {
            this.id = id;
            this.text = text;
            this.light = light;
            this.dark = dark;
            this.leaf = leaf;
        }

        // Bueno (BENEFICIAL), malo (HARMFUL) u otro (NEUTRAL)
        static Group of(MobEffectInstance effect) {
            return switch (effect.getEffect().value().getCategory()) {
                case BENEFICIAL -> GOOD;
                case HARMFUL -> BAD;
                default -> OTHER;
            };
        }
    }

    // Una cosa de la lista: el título de un grupo (effect = null) o la fila de un efecto. "key" la reconoce entre fotogramas (para animarla)
    private record Item(String key, Group group, MobEffectInstance effect, int height) {
        boolean header() {
            return effect == null;
        }
    }

    // Lo que duraba cada efecto cuando empezó (para la barrita de tiempo): Minecraft solo sabe cuánto le QUEDA, así que se apunta aquí el
    // tiempo más alto visto. Guarda {inicio, último visto}
    private static final Map<Holder<MobEffect>, int[]> DURATIONS = new HashMap<>();

    // ¿Cupo el panel en la pantalla abierta? (si la ventana es tan estrecha que no cabe ni con solo iconos, Minecraft sigue enseñando sus
    // iconos de arriba a la derecha: así los efectos siempre se ven en algún sitio)
    private static boolean panelFits = true;

    // Solo para las pruebas de desarrollo: forzar el modo compacto (solo iconos)
    static boolean devCompact;

    private final Minecraft mc = Minecraft.getInstance();
    private final long openedAt = Util.getMillis();
    private long lastFrame = openedAt;
    // Animaciones: cuánto se ve el panel (se apaga si se acaban todos los efectos), su alto, dónde va cada fila (se recolocan suaves
    // cuando aparece o se va un efecto), cuándo apareció cada fila nueva y el brillo de cada una al pasar el ratón
    private float presence = -1.0f;
    private float shownH = -1.0f;
    private final Map<String, Float> rowY = new HashMap<>();
    private final Map<String, Long> bornAt = new HashMap<>();
    private final Map<String, Float> glow = new HashMap<>();
    private double scroll;
    private double scrollTarget;
    private double maxScroll;
    // Dónde empieza cada cosa de la lista (los sitios donde se para al desplazar con la rueda)
    private float[] itemTops = new float[0];
    private List<Item> items = List.of();
    // Dónde está en este fotograma (píxeles de la interfaz) y cómo es
    private float left;
    private float top;
    private float scale = 1.0f;
    private float maxHeight;
    private int width = FULL_W;
    private int height;
    private boolean compact;
    private boolean fits;
    private float slide;
    private float alpha;
    private Item hovered;
    private float hoveredTop;
    private String hoverKey;
    // (los centros de las filas en pantalla, para las pruebas de desarrollo)
    private final List<float[]> rowCenters = new ArrayList<>();

    // ---------------------------------------------------------------- qué efectos hay

    public static boolean enabled() {
        return Config.SHOW_EFFECTS_PANEL.get();
    }

    // Los efectos activos que se enseñan (los mismos que en el inventario de Minecraft), en su mismo orden: primero los que antes se acaban
    static List<MobEffectInstance> active() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return List.of();
        }
        List<MobEffectInstance> list = new ArrayList<>();
        for (MobEffectInstance effect : player.getActiveEffects()) {
            if (ClientHooks.shouldRenderEffect(effect)) {
                list.add(effect);
            }
        }
        list.sort(null);
        return list;
    }

    // Cuánto sitio (píxeles) le gustaría al panel a la izquierda del inventario, separación incluida: 0 si no hay efectos (o está apagado).
    // Lo preguntan las pantallas al abrirse, para dejarle hueco
    public static float wanted(float scale) {
        return enabled() && !active().isEmpty() ? (FULL_W + GAP) * scale : 0.0f;
    }

    // Lo que ocuparía de verdad si solo quedan "free" píxeles: el panel ancho si cabe; si no, lo que haya (los nombres largos se escriben
    // más pequeños) mientras quepan nombres; si no, el compacto; y si ni eso cabe, nada
    public static float fit(float scale, float free) {
        float full = (FULL_W + GAP) * scale;
        if (full <= free) {
            return full;
        }
        if ((FULL_MIN_W + GAP) * scale <= free) {
            return free;
        }
        float small = (COMPACT_W + GAP) * scale;
        return small <= free ? small : 0.0f;
    }

    // ---------------------------------------------------------------- dónde va

    // Se llama en cada fotograma antes de dibujar: el borde izquierdo del inventario (el panel va pegado a él, por fuera), la altura de
    // arriba, el alto máximo y la escala del inventario (todo en píxeles de la interfaz). El ancho sale del sitio que quede hasta el borde
    // de la pantalla: con nombres si caben, solo iconos si no
    public void place(float inventoryLeft, float top, float maxHeight, float scale) {
        this.scale = scale;
        this.maxHeight = maxHeight / scale;
        float right = inventoryLeft - GAP * scale;
        float room = (right - 4.0f) / scale;
        compact = devCompact || room < FULL_MIN_W;
        width = compact ? COMPACT_W : (int) Math.min(FULL_W, room);
        fits = room >= (compact ? COMPACT_W : FULL_MIN_W);
        // (en un píxel exacto de la ventana: el pixel art se ve nítido)
        left = snap(right - width * scale);
        this.top = snap(top);
    }

    private float snap(float value) {
        double guiScale = mc.getWindow().getGuiScale();
        return (float) (Math.round(value * guiScale) / guiScale);
    }

    // ---------------------------------------------------------------- ratón

    // ¿Está el ratón sobre el panel? (las pantallas lo usan para no tirar lo que llevas en el cursor al hacer clic aquí)
    public boolean isMouseOver(double mouseX, double mouseY) {
        return alpha > 0.1f && fits && !items.isEmpty() && mouseX >= left + slide && mouseX < left + slide + width * scale
                && mouseY >= top && mouseY < top + height * scale;
    }

    // ¿Hay un efecto bajo el ratón? (entonces la pantalla enseña su explicación con renderTooltip)
    public boolean hovered() {
        return hovered != null;
    }

    // La rueda del ratón sobre el panel desplaza la lista (si no caben todos). Sobre el panel se queda con la rueda aunque no haya nada
    // que desplazar, para que no la use otra cosa (la ventana de accesorios cambia de página con ella)
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (!isMouseOver(mouseX, mouseY)) {
            return false;
        }
        if (maxScroll > 0.0 && scrollY != 0.0) {
            // Cada paso de la rueda avanza una cosa de la lista (una fila o un título): así arriba nunca queda una fila cortada por la mitad
            double before = scrollTarget;
            int steps = Math.max(1, (int) Math.round(Math.abs(scrollY)));
            for (int s = 0; s < steps; s++) {
                scrollTarget = nextStop(scrollTarget, scrollY < 0.0);
            }
            scrollTarget = Mth.clamp(scrollTarget, 0.0, maxScroll);
            // (un "tic" muy suave, solo si de verdad se ha movido)
            if (Math.abs(scrollTarget - before) > 0.5) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.05f));
            }
        }
        return true;
    }

    // El siguiente sitio donde parar al desplazar: el principio de la cosa siguiente (hacia abajo) o de la anterior (hacia arriba)
    private double nextStop(double from, boolean down) {
        if (down) {
            for (float itemTop : itemTops) {
                if (itemTop > from + 0.5) {
                    return Math.min(itemTop, maxScroll);
                }
            }
            return maxScroll;
        }
        double best = 0.0;
        for (float itemTop : itemTops) {
            if (itemTop < from - 0.5) {
                best = itemTop;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- dibujo

    public void render(GuiGraphics g, int mouseX, int mouseY) {
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        float time = (now - openedAt) / 1000.0f;
        float smooth = 1.0f - (float) Math.exp(-dt * 14.0f);
        hovered = null;
        rowCenters.clear();

        List<MobEffectInstance> effects = enabled() ? active() : List.of();
        boolean show = !effects.isEmpty() && fits;
        panelFits = fits;
        // (el primer fotograma: si ya hay efectos, el panel entra con la animación de abrir; si no, aparecerá cuando llegue alguno)
        if (presence < 0.0f) {
            presence = show ? 1.0f : 0.0f;
        }
        presence = Mth.clamp(presence + (show ? dt : -dt) / 0.22f, 0.0f, 1.0f);
        if (!effects.isEmpty()) {
            items = build(effects);
        }
        alpha = ease(Mth.clamp((time - 0.06f) / 0.32f, 0.0f, 1.0f)) * ease(presence);
        if (alpha <= 0.01f || items.isEmpty()) {
            if (!show) {
                // (sin efectos: se olvidan las posiciones; los que lleguen luego entrarán con su animación)
                rowY.clear();
                bornAt.clear();
                shownH = -1.0f;
            }
            hoverKey = null;
            return;
        }

        // Dónde va cada cosa (unidades de panel, desde arriba del contenido) y cuánto mide todo. Las filas que llegan con el inventario ya
        // abierto "crecen" (como un acordeón): su sitio pasa de 0 a su alto en un momento y las de debajo bajan a la vez, sin pisarse.
        // (Las de al abrir no crecen: entran una detrás de otra.) Cuando se va un efecto, las de debajo suben suaves a ocupar su sitio
        int headerH = compact ? COMPACT_HEADER_H : HEADER_H;
        int rowH = compact ? COMPACT_ROW_H : ROW_H;
        Set<String> keys = new HashSet<>();
        for (Item item : items) {
            keys.add(item.key());
        }
        rowY.keySet().retainAll(keys);
        bornAt.keySet().retainAll(keys);
        float[] grow = new float[items.size()];
        float[] targets = new float[items.size()];
        float content = 0.0f;
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            if (!rowY.containsKey(item.key()) && time > 0.5f) {
                bornAt.put(item.key(), now);
            }
            Long born = bornAt.get(item.key());
            grow[i] = born == null ? 1.0f : ease(Mth.clamp((now - born) / 280.0f, 0.0f, 1.0f));
            if (item.header() && i > 0) {
                content += GROUP_GAP * grow[i];
            }
            targets[i] = content;
            content += (item.header() ? headerH : rowH) * grow[i];
        }
        for (int i = 0; i < items.size(); i++) {
            String key = items.get(i).key();
            Float y = rowY.get(key);
            // (bajar, al instante: ya es suave porque crece la de arriba; subir, poco a poco)
            rowY.put(key, y == null || targets[i] >= y ? targets[i] : y + (targets[i] - y) * smooth);
        }
        itemTops = targets;
        float targetH = Math.min(maxHeight, content + 2.0f * INSET);
        shownH = shownH < 0.0f ? targetH : shownH + (targetH - shownH) * smooth;
        height = Math.max(32, Math.round(shownH));
        float view = height - 2.0f * INSET;
        maxScroll = Math.max(0.0, content - view);
        scrollTarget = Mth.clamp(scrollTarget, 0.0, maxScroll);
        scroll += (scrollTarget - scroll) * smooth;
        if (Math.abs(scrollTarget - scroll) < 0.05) {
            scroll = scrollTarget;
        }
        boolean scrollable = maxScroll > 0.5;
        int textRight = width - INSET - (scrollable ? SCROLLBAR : 0);

        // Al abrir sale de detrás del inventario: empieza un poco a la derecha (debajo de él) y transparente
        slide = (1.0f - alpha) * 14.0f * scale;
        float originX = left + slide;
        double mu = (mouseX - originX) / scale;
        double mv = (mouseY - top) / scale;
        float px = scale * (float) mc.getWindow().getGuiScale();

        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(originX, top, 0.0f);
        pose.scale(scale, scale, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);
        g.blitSprite(PANEL, 0, 0, width, height);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        renderFrameLeaves(g, time, alpha);

        // La lista, recortada por dentro de la corteza (al desplazar, las filas se esconden bajo el borde)
        g.enableScissor((int) Math.floor(originX + CLIP * scale), (int) Math.floor(top + CLIP * scale),
                (int) Math.ceil(originX + (width - CLIP) * scale), (int) Math.ceil(top + (height - CLIP) * scale));
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            float iy = INSET + rowY.get(item.key()) - (float) scroll;
            // (en un píxel exacto de la ventana, para que no tiemble al desplazarse)
            iy = Math.round(iy * px) / px;
            int itemH = item.header() ? headerH : rowH;
            if (!item.header() && iy + ICON / 2.0f >= CLIP && iy + ICON / 2.0f < height - CLIP) {
                rowCenters.add(new float[] { originX + (compact ? width / 2.0f : INSET + ICON / 2.0f) * scale, top + (iy + ICON / 2.0f) * scale });
            }
            if (iy + itemH < CLIP - 2 || iy > height - CLIP + 2) {
                continue;
            }
            // Al abrir, cada fila entra deslizándose desde la izquierda, una detrás de otra; las que llegan después, mientras crecen
            float rowIn = bornAt.containsKey(item.key()) ? grow[i] : ease(Mth.clamp((time - 0.12f - 0.035f * i) / 0.28f, 0.0f, 1.0f));
            float a = alpha * rowIn * rowIn;
            // ¿El ratón está sobre esta fila? (solo con el panel ya a la vista y dentro de la parte visible de la lista)
            boolean over = !item.header() && alpha > 0.6f && grow[i] > 0.9f && mv >= CLIP && mv < height - CLIP && mu >= INSET - 3
                    && mu < textRight + 3 && mv >= iy - 1 && mv < iy + itemH - 1;
            if (over) {
                hovered = item;
                hoveredTop = top + (iy - 1) * scale;
            }
            float glowNow = glow.getOrDefault(item.key(), 0.0f);
            glowNow += ((over ? 1.0f : 0.0f) - glowNow) * Math.min(1.0f, dt * 12.0f);
            glow.put(item.key(), glowNow);
            // (mientras crece, solo se ve la parte de arriba que ya tiene sitio: se va destapando sin pisar a la de debajo)
            boolean growing = grow[i] < 0.999f;
            if (growing) {
                g.enableScissor((int) Math.floor(originX), (int) Math.floor(top + iy * scale), (int) Math.ceil(originX + width * scale),
                        (int) Math.ceil(top + (iy + itemH * grow[i]) * scale));
            }
            pose.pushPose();
            pose.translate((1.0f - rowIn) * -8.0f, iy, 0.0f);
            if (item.header()) {
                renderHeader(g, item.group(), textRight, time, a, i);
            } else if (compact) {
                renderCompactRow(g, item, time, a, glowNow);
            } else {
                renderRow(g, item, textRight, time, a, glowNow);
            }
            pose.popPose();
            if (growing) {
                g.disableScissor();
            }
        }
        g.disableScissor();
        glow.keySet().retainAll(keys);

        if (scrollable) {
            renderScrollbar(g, view, content, alpha);
        }
        pose.popPose();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // Un "tic" muy suave al pasar el ratón a otro efecto (como en la pantalla de ajustes)
        String key = hovered == null ? null : hovered.key();
        if (key != null && !key.equals(hoverKey) && time > 0.4f) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.9f, 0.07f));
        }
        hoverKey = key;
    }

    // La lista: por cada grupo con algún efecto, su título y sus filas
    private List<Item> build(List<MobEffectInstance> effects) {
        int headerH = compact ? COMPACT_HEADER_H : HEADER_H;
        int rowH = compact ? COMPACT_ROW_H : ROW_H;
        List<Item> out = new ArrayList<>();
        for (Group group : Group.values()) {
            boolean first = true;
            for (MobEffectInstance effect : effects) {
                if (Group.of(effect) != group) {
                    continue;
                }
                if (first) {
                    out.add(new Item("group:" + group.id, group, null, headerH));
                    first = false;
                }
                out.add(new Item(effect.getEffect().getRegisteredName(), group, effect, rowH));
            }
        }
        return out;
    }

    // Unas hojitas en la corteza (como la enredadera del inventario): dos en la esquina de arriba a la izquierda y una en la de arriba a la
    // derecha, meciéndose con el viento
    private void renderFrameLeaves(GuiGraphics g, float time, float a) {
        int[] green = Group.GOOD.leaf;
        leaf(g, green, 3.0f, -2.0f, -20.0f + 7.0f * Mth.sin(time * 1.7f), a);
        leaf(g, green, 10.0f, -4.0f, 15.0f + 6.0f * Mth.sin(time * 1.7f + 1.3f), a);
        leaf(g, green, width - 12.0f, -3.0f, 50.0f + 6.0f * Mth.sin(time * 1.5f + 2.1f), a);
    }

    // El título de un grupo: su hoja, el nombre ("Buenos", "Malos", "Otros") en su color y una rama (la de los separadores del inventario)
    // hasta el borde. En el modo compacto, solo la hoja sobre la rama
    private void renderHeader(GuiGraphics g, Group group, int textRight, float time, float a, int index) {
        float sway = 6.0f * Mth.sin(time * 1.8f + index * 0.9f);
        if (compact) {
            branch(g, INSET - 2, 1, width - INSET + 2, a);
            leaf(g, group.leaf, width / 2.0f - 4.0f, 0.0f, sway, a);
            return;
        }
        leaf(g, group.leaf, INSET - 1, 2.0f, sway, a);
        Component label = Component.translatable("comfyshud.effects." + group.id);
        int textX = INSET + 11;
        if (a > 0.04f) {
            g.drawString(mc.font, label, textX, 3, argb(group.text, a), true);
        }
        int branchX = textX + mc.font.width(label) + 4;
        if (textRight - branchX >= 8) {
            branch(g, branchX, 4, textRight, a);
        }
    }

    // Un trozo de la rama de los separadores del inventario (sprites/divider.png), de x0 a x1: el principio y su punta del final
    private void branch(GuiGraphics g, int x0, int y, int x1, float a) {
        int w = Math.min(x1 - x0, 180);
        if (w < 4) {
            return;
        }
        // (cada "fill" apaga la mezcla de transparencias al acabar: sin encenderla, la rama saldría opaca mientras el panel aparece)
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, a);
        g.blitSprite(DIVIDER, 180, 7, 0, 0, x0, y, w - 2, 7);
        g.blitSprite(DIVIDER, 180, 7, 178, 0, x0 + w - 2, y, 2, 7);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    // Una fila: el hueco con el icono; el nombre (y el nivel en dorado) arriba; el tiempo y su barrita abajo
    private void renderRow(GuiGraphics g, Item item, int textRight, float time, float a, float glowNow) {
        MobEffectInstance effect = item.effect();
        Font font = mc.font;
        // Al pasar el ratón, la fila entera se aclara un poco
        if (glowNow > 0.01f) {
            g.fill(INSET - 3, -1, textRight + 3, ICON + 1, argb(0xFFF1D8, 0.09f * glowNow * a));
        }
        slotFrame(g, INSET, 0, item.group(), a, glowNow);
        float ending = endingPulse(effect, time);
        icon(g, effect, INSET + 1, 1, a * (1.0f - 0.45f * ending));
        if (a <= 0.04f) {
            return;
        }
        int textX = INSET + ICON + 5;
        int room = textRight - textX;
        // El nombre (y el nivel en dorado). Si no cabe, primero se escribe un poco más pequeño (a un tamaño en el que cada píxel de la
        // letra sigue siendo un número entero de píxeles de la ventana: se ve nítido); si ni así cabe, se recorta con "...". El nombre
        // entero sale siempre al pasar el ratón
        String level = levelText(effect);
        String name = effect.getEffect().value().getDisplayName().getString();
        float size = nameSize(font.width(level.isEmpty() ? name : name + " " + level), room);
        int roomAtSize = (int) Math.floor(room / size);
        int levelW = level.isEmpty() ? 0 : font.width(" " + level);
        if (font.width(name) + levelW > roomAtSize) {
            name = font.plainSubstrByWidth(name, Math.max(0, roomAtSize - levelW - font.width("..."))).stripTrailing() + "...";
        }
        PoseStack pose = g.pose();
        pose.pushPose();
        // (más pequeño, pero centrado en la misma línea)
        pose.translate(textX, 6.0f - 4.0f * size, 0.0f);
        pose.scale(size, size, 1.0f);
        g.drawString(font, name, 0, 0, argb(CREAM, a), true);
        if (!level.isEmpty()) {
            g.drawString(font, level, font.width(name + " "), 0, argb(GOLD, a), true);
        }
        pose.popPose();
        // El tiempo (en los últimos 10 segundos se vuelve anaranjado y late) y la barrita de lo que queda
        String timeText = timeText(effect);
        int timeColor = ending > 0.0f ? lerpColor(MUTED, WARNING, 0.4f + 0.6f * ending) : MUTED;
        g.drawString(font, timeText, textX, 12, argb(timeColor, a), true);
        int barX = textX + font.width(timeText) + 5;
        if (textRight - barX >= 10) {
            timeBar(g, effect, item.group(), barX, 13, textRight, time, a);
        }
    }

    // Modo compacto: el hueco con el icono, el nivel en pequeño en su esquina y el tiempo debajo
    private void renderCompactRow(GuiGraphics g, Item item, float time, float a, float glowNow) {
        MobEffectInstance effect = item.effect();
        int x = (width - ICON) / 2;
        slotFrame(g, x, 0, item.group(), a, glowNow);
        float ending = endingPulse(effect, time);
        icon(g, effect, x + 1, 1, a * (1.0f - 0.45f * ending));
        if (a <= 0.04f) {
            return;
        }
        String level = levelText(effect);
        if (!level.isEmpty()) {
            smallText(g, level, x + ICON - 1.0f, ICON - 4.0f, 0.6f, GOLD, a, true);
        }
        int timeColor = ending > 0.0f ? lerpColor(MUTED, WARNING, 0.4f + 0.6f * ending) : CREAM;
        smallText(g, timeText(effect), width / 2.0f, ICON + 4.5f, 0.6f, timeColor, a, false);
    }

    // El hueco del icono: como los de la mochila (borde claro arriba e izquierda, oscuro abajo y derecha, sombra por dentro), con el borde
    // del color del grupo. Al pasar el ratón, el borde se ilumina como el hueco señalado del inventario
    private static void slotFrame(GuiGraphics g, int x, int y, Group group, float a, float glowNow) {
        int light = lerpColor(group.light, HOVER_BORDER, glowNow);
        g.fill(x + 1, y + 1, x + ICON - 1, y + ICON - 1, argb(SLOT_FILL, a));
        g.fill(x + 1, y + 1, x + ICON - 1, y + 2, argb(SLOT_SHADOW, a));
        g.fill(x + 1, y + 2, x + 2, y + ICON - 1, argb(SLOT_SHADOW, a));
        if (glowNow > 0.01f) {
            g.fill(x + 1, y + 1, x + ICON - 1, y + ICON - 1, argb(0xF4FFE0, 0.19f * glowNow * a));
        }
        g.fill(x, y, x + ICON - 1, y + 1, argb(light, a));
        g.fill(x, y + 1, x + 1, y + ICON - 1, argb(light, a));
        g.fill(x + ICON - 1, y, x + ICON, y + ICON, argb(group.dark, a));
        g.fill(x, y + ICON - 1, x + ICON - 1, y + ICON, argb(group.dark, a));
    }

    // El icono del efecto (el de Minecraft, o el que traiga su mod), con transparencia
    private void icon(GuiGraphics g, MobEffectInstance effect, int x, int y, float a) {
        TextureAtlasSprite sprite = mc.getMobEffectTextures().get(effect.getEffect());
        g.blit(x, y, 0, 18, 18, sprite, 1.0f, 1.0f, 1.0f, a);
        // (ese dibujo apaga la mezcla de transparencias al acabar: se vuelve a encender para lo siguiente)
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    // La barrita del tiempo: una ranura oscura con el color del grupo dentro, que se vacía a medida que se acaba el efecto. Si no se acaba
    // nunca (∞), llena y con un brillo que la recorre despacio
    private void timeBar(GuiGraphics g, MobEffectInstance effect, Group group, int x0, int y, int x1, float time, float a) {
        g.fill(x0, y, x1, y + 5, argb(SLOT_SHADOW, a));
        g.fill(x0, y + 5, x1, y + 6, argb(0x46291A, a));
        int inner = x1 - x0 - 2;
        float left = effect.isInfiniteDuration() ? 1.0f : Mth.clamp(effect.getDuration() / (float) startDuration(effect), 0.0f, 1.0f);
        int filled = Math.max(left > 0.0f ? 1 : 0, Math.round(inner * left));
        if (filled > 0) {
            g.fill(x0 + 1, y + 1, x0 + 1 + filled, y + 4, argb(group.dark, a));
            g.fill(x0 + 1, y + 1, x0 + 1 + filled, y + 2, argb(group.light, a));
            g.fill(x0 + 1, y + 2, x0 + 1 + filled, y + 3, argb(lerpColor(group.light, group.dark, 0.5f), a));
        }
        if (effect.isInfiniteDuration() && inner > 6) {
            int shine = x0 + 1 + Math.floorMod((int) (time * 14.0f), inner + 10) - 5;
            int from = Math.max(x0 + 1, shine);
            int to = Math.min(x0 + 1 + inner, shine + 4);
            if (to > from) {
                g.fill(from, y + 1, to, y + 3, argb(0xFFFFFF, 0.35f * a));
            }
        }
    }

    // La barra de desplazamiento, a la derecha de la lista: una ranura oscura con un trozo de madera clara que dice por dónde vas
    private void renderScrollbar(GuiGraphics g, float view, float content, float a) {
        int x = width - INSET - 2;
        int y0 = INSET;
        int y1 = height - INSET;
        g.fill(x, y0, x + 2, y1, argb(SLOT_SHADOW, 0.8f * a));
        float track = y1 - y0;
        float thumbH = Math.max(8.0f, track * view / content);
        float thumbY = y0 + (float) ((track - thumbH) * (maxScroll <= 0.0 ? 0.0 : scroll / maxScroll));
        int ty0 = Math.round(thumbY);
        int ty1 = Math.round(thumbY + thumbH);
        g.fill(x, ty0, x + 2, ty1, argb(0x9E6A3E, a));
        g.fill(x + 1, ty0, x + 2, ty1, argb(0x7E4E2D, a));
        // Arriba y abajo de la lista, una sombra suave (del color de la sombra de la corteza) dice que hay más efectos por ese lado: las
        // filas parecen meterse por debajo del marco
        float topShade = (float) Mth.clamp(scroll / 6.0, 0.0, 1.0);
        float bottomShade = (float) Mth.clamp((maxScroll - scroll) / 6.0, 0.0, 1.0);
        if (topShade > 0.0f) {
            g.fillGradient(CLIP, CLIP, width - CLIP, CLIP + 10, argb(WOOD_SHADE, 0.97f * a * topShade), argb(WOOD_SHADE, 0.0f));
        }
        if (bottomShade > 0.0f) {
            g.fillGradient(CLIP, height - CLIP - 10, width - CLIP, height - CLIP, argb(WOOD_SHADE, 0.0f),
                    argb(WOOD_SHADE, 0.97f * a * bottomShade));
        }
    }

    // ---------------------------------------------------------------- la explicación (al pasar el ratón)

    // El nombre con su nivel (en el color de su grupo), si es bueno o malo y cuánto le queda, si viene de una baliza, qué hace (si hay
    // explicación para ese efecto) y, si es de otro mod, de cuál
    public void renderTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (hovered == null) {
            return;
        }
        MobEffectInstance effect = hovered.effect();
        Group group = hovered.group();
        Font font = mc.font;
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.add(name(effect).withStyle(style -> style.withColor(group.text)).getVisualOrderText());
        Component when = effect.isInfiniteDuration() ? Component.translatable("comfyshud.effects.infinite")
                : Component.translatable("comfyshud.effects.time_left", timeText(effect));
        lines.add(Component.translatable("comfyshud.effects.kind." + group.id).append(" · ").append(when)
                .withStyle(ChatFormatting.GRAY).getVisualOrderText());
        if (effect.isAmbient()) {
            lines.add(Component.translatable("comfyshud.effects.ambient").withStyle(ChatFormatting.DARK_AQUA).getVisualOrderText());
        }
        Component description = description(effect);
        if (description != null) {
            lines.addAll(font.split(description.copy().withStyle(style -> style.withColor(0xD8CDB4)), 190));
        }
        String namespace = effect.getEffect().unwrapKey().map(key -> key.location().getNamespace()).orElse("minecraft");
        if (!namespace.equals("minecraft")) {
            String modName = ModList.get().getModContainerById(namespace).map(mod -> mod.getModInfo().getDisplayName()).orElse(namespace);
            lines.add(Component.literal(modName).withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC).getVisualOrderText());
        }
        // La explicación sale a la derecha del panel, a la altura de la fila (así no tapa la fila que estás mirando); si no cabe ahí, junto
        // al ratón como las demás
        int sideX = Math.round(left + slide + width * scale) + 6;
        int sideY = Math.round(hoveredTop) + 3;
        g.renderTooltip(font, lines, (screenW, screenH, mx, my, tooltipW, tooltipH) -> {
            int x = sideX;
            if (x + tooltipW + 4 > screenW) {
                x = Math.max(4, mx - tooltipW - 16);
            }
            int y = Mth.clamp(sideY, 4, Math.max(4, screenH - tooltipH - 4));
            return new Vector2i(x, y);
        }, mouseX, mouseY);
    }

    // Qué hace el efecto: primero la explicación de este mod (las de Minecraft están en las traducciones, "comfyshud.effects.desc.<mod>.<efecto>");
    // si no, la que traiga el propio efecto o algún otro mod ("<nombre del efecto>.description"). null si no hay ninguna
    private static Component description(MobEffectInstance effect) {
        ResourceLocation id = effect.getEffect().unwrapKey().map(key -> key.location()).orElse(null);
        if (id != null) {
            String own = "comfyshud.effects.desc." + id.getNamespace() + "." + id.getPath();
            if (I18n.exists(own)) {
                return Component.translatable(own);
            }
        }
        String other = effect.getEffect().value().getDescriptionId() + ".description";
        return I18n.exists(other) ? Component.translatable(other) : null;
    }

    // ---------------------------------------------------------------- textos

    // "Fuerza III": el nombre traducido y el nivel (el nivel I no se escribe, como en Minecraft)
    private static MutableComponent name(MobEffectInstance effect) {
        MutableComponent name = effect.getEffect().value().getDisplayName().copy();
        String level = levelText(effect);
        if (!level.isEmpty()) {
            name.append(" " + level);
        }
        return name;
    }

    // El nivel en números romanos (II, III...): el de las traducciones de Minecraft si lo hay (llega hasta el X) y si no, calculado
    static String levelText(MobEffectInstance effect) {
        int level = effect.getAmplifier() + 1;
        if (level < 2) {
            return "";
        }
        String key = "enchantment.level." + level;
        return I18n.exists(key) ? I18n.get(key) : roman(level);
    }

    static String roman(int number) {
        int[] values = { 1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1 };
        String[] letters = { "M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I" };
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            while (number >= values[i]) {
                out.append(letters[i]);
                number -= values[i];
            }
        }
        return out.toString();
    }

    // El tiempo que queda, como lo escribe Minecraft: "1:23" (o "1:02:03" si pasa de una hora), y "∞" si no se acaba
    private String timeText(MobEffectInstance effect) {
        float tickRate = mc.level != null ? mc.level.tickRateManager().tickrate() : 20.0f;
        return MobEffectUtil.formatDuration(effect, 1.0f, tickRate).getString();
    }

    // El tamaño de letra para un nombre que mide "textW" (a tamaño normal) en un hueco de "room": 1 si cabe; si no, el mayor tamaño nítido
    // (k píxeles de ventana por píxel de letra, con k entero) en el que quepa, sin bajar del 60 %. Si en ninguno cabe, el primero más
    // pequeño que el normal (y el nombre se recortará a ese tamaño)
    private float nameSize(int textW, int room) {
        if (textW <= room) {
            return 1.0f;
        }
        float px = scale * (float) mc.getWindow().getGuiScale();
        float fallback = 1.0f;
        for (int k = (int) Math.ceil(px) - 1; k >= 1; k--) {
            float size = k / px;
            if (size < 0.6f) {
                break;
            }
            if (fallback == 1.0f) {
                fallback = size;
            }
            if (textW * size <= room) {
                return size;
            }
        }
        return fallback;
    }

    // En los últimos 10 segundos, un latido entre 0 y 1 que va más deprisa cuanto menos queda (0 el resto del tiempo)
    private static float endingPulse(MobEffectInstance effect, float time) {
        if (effect.isInfiniteDuration() || effect.getDuration() > 200) {
            return 0.0f;
        }
        float urgency = 1.0f - effect.getDuration() / 200.0f;
        return (0.5f + 0.5f * Mth.sin(time * (5.0f + 6.0f * urgency))) * (0.4f + 0.6f * urgency);
    }

    // Lo que duraba el efecto al empezar (lo apuntado en DURATIONS); como mínimo, lo que le queda ahora
    private static int startDuration(MobEffectInstance effect) {
        int[] seen = DURATIONS.get(effect.getEffect());
        return Math.max(1, Math.max(effect.getDuration(), seen == null ? 0 : seen[0]));
    }

    // Un texto pequeño con contorno oscuro (como los números de los orbes del HUD). x es el centro, o el borde derecho si alignRight
    private void smallText(GuiGraphics g, String text, float x, float y, float size, int rgb, float a, boolean alignRight) {
        Font font = mc.font;
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0f);
        pose.scale(size, size, 1.0f);
        int tx = alignRight ? -font.width(text) : -font.width(text) / 2;
        int outline = argb(0x140C07, 0.88f * a);
        for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
            g.drawString(font, text, tx + d[0], -4 + d[1], outline, false);
        }
        g.drawString(font, text, tx, -4, argb(rgb, a), false);
        pose.popPose();
    }

    // ---------------------------------------------------------------- dibujos pequeños

    // Una hoja de pixel art (LEAF) con los colores de un grupo, girada "angle" grados desde su rabito (abajo a la izquierda)
    private static void leaf(GuiGraphics g, int[] palette, float x, float y, float angle, float a) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y + LEAF.length, 0.0f);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        pose.translate(0.0f, -LEAF.length, 0.0f);
        for (int row = 0; row < LEAF.length; row++) {
            String line = LEAF[row];
            for (int col = 0; col < line.length(); col++) {
                int color = switch (line.charAt(col)) {
                    case 'o' -> palette[0];
                    case 'd' -> palette[1];
                    case 'm' -> palette[2];
                    case 'L' -> palette[3];
                    default -> -1;
                };
                if (color != -1) {
                    g.fill(col, row, col + 1, row + 1, argb(color, a));
                }
            }
        }
        pose.popPose();
    }

    // ---------------------------------------------------------------- utilidades

    // Un color (0xRRGGBB) con una transparencia de 0 a 1
    private static int argb(int rgb, float a) {
        return (Mth.clamp(Math.round(a * 255.0f), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static int lerpColor(int from, int to, float t) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        int r = Math.round(Mth.lerp(t, (from >> 16) & 0xFF, (to >> 16) & 0xFF));
        int gr = Math.round(Mth.lerp(t, (from >> 8) & 0xFF, (to >> 8) & 0xFF));
        int b = Math.round(Mth.lerp(t, from & 0xFF, to & 0xFF));
        return (r << 16) | (gr << 8) | b;
    }

    // Suavizado de las animaciones: empieza deprisa y frena al llegar (como el panel del inventario)
    private static float ease(float t) {
        float rest = 1.0f - t;
        return 1.0f - rest * rest * rest;
    }

    // ---------------------------------------------------------------- pruebas de desarrollo

    // El centro en pantalla de la fila del efecto número "index" (contando solo efectos, no títulos), o null si no hay tantos
    float[] devRowCenter(int index) {
        return index >= 0 && index < rowCenters.size() ? rowCenters.get(index) : null;
    }

    String devDescribe() {
        return "modo=" + (compact ? "compacto" : "ancho") + " ancho=" + width + " alto=" + height + " filas=" + rowCenters.size()
                + " desplazable=" + (maxScroll > 0.5) + " escala=" + scale;
    }

    // ---------------------------------------------------------------- eventos

    // Con el inventario de fantasía (o la ventana de accesorios) abierto y este panel encendido, Minecraft no dibuja sus iconos de
    // efectos de arriba a la derecha: ya están en el panel (su inventario normal hace lo mismo con los suyos)
    @SubscribeEvent
    static void hideHudEffects(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.EFFECTS) && Minecraft.getInstance().screen instanceof Host && panelFits && enabled()) {
            event.setCanceled(true);
        }
    }

    // Cada tick se apunta cuánto duraba cada efecto al empezar (para la barrita): un efecto nuevo o renovado (su tiempo SUBE) empieza de
    // nuevo; mientras baja, se guarda el inicio. (Se deja un segundo de margen: el servidor a veces corrige el tiempo un poquito hacia arriba)
    @SubscribeEvent
    static void trackDurations(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            DURATIONS.clear();
            return;
        }
        DURATIONS.keySet().removeIf(effect -> !player.hasEffect(effect));
        for (MobEffectInstance effect : player.getActiveEffects()) {
            int duration = effect.getDuration();
            int[] seen = DURATIONS.get(effect.getEffect());
            if (seen == null || duration > seen[1] + 20) {
                DURATIONS.put(effect.getEffect(), new int[] { duration, duration });
            } else {
                seen[1] = duration;
            }
        }
    }
}
