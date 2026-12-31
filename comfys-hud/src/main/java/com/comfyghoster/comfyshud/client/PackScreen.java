package com.comfyghoster.comfyshud.client;

import java.util.IdentityHashMap;
import java.util.Map;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;
import com.comfyghoster.comfyshud.PouchBag;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.datafixers.util.Pair;
import com.mojang.math.Axis;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// El inventario de fantasía: arriba tu personaje grande, de pie sobre un pedestal con runas (lo puedes girar arrastrando
// o con las flechas < >); abajo un panel azul noche con marco dorado: armadura, corazón de vida y mano izquierda a la
// izquierda; mochila y barra rápida en el centro; crafteo 2x2, resultado y libro de recetas a la derecha.
// Por dentro es el inventario de Minecraft de siempre (el mismo "menú" InventoryMenu, con toda su lógica): el servidor no
// nota nada. Solo cambia el dibujo: cada hueco tiene su sitio en el panel y, cuando Minecraft pregunta "¿está el ratón sobre
// este hueco?" (isHovering), contestamos mirando ese sitio en vez del de siempre.
//
// Medidas del panel en "unidades de panel" (1 unidad = 1 píxel de las texturas); luego se escala para la pantalla.
// Las texturas están en textures/gui/sprites (un resource pack puede cambiarlas) y las genera herramientas/generar-panel.ps1
// A la izquierda del panel, si tienes algún efecto (pociones...), el panel de efectos (EffectsPanel): buenos, malos y otros, con su tiempo
public class PackScreen extends AbstractContainerScreen<InventoryMenu> implements EffectsPanel.Host {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, path);
    }

    private static final ResourceLocation CREST = id("crest");
    private static final ResourceLocation SLOT = id("slot");
    private static final ResourceLocation SLOT_HOTBAR = id("slot_hotbar");
    private static final ResourceLocation SLOT_RESULT = id("slot_result");
    private static final ResourceLocation SLOT_HOVER = id("slot_hover");
    private static final ResourceLocation DIVIDER = id("divider");
    private static final ResourceLocation ARROW = id("arrow");
    // El tocón de un árbol cortado donde se pone el personaje, y el panel de corteza con su enredadera y raíces (textures/gui/hud, de
    // herramientas/GenerarHud.java; el panel mide 218 x 255: el de 206 x 237 más 6 a los lados, 8 arriba y 10 abajo de decoración)
    private static final ResourceLocation PEDESTAL = Orbs.tex("stump");
    private static final ResourceLocation INV_PANEL = Orbs.tex("inv_panel");
    private static final ResourceLocation GLOW = id("textures/gui/glow.png");
    private static final ResourceLocation CURIOS_ICON = id("textures/gui/curios_icon.png");
    private static final ResourceLocation HEART_FULL = id("textures/gui/heart_full.png");
    private static final ResourceLocation HEART_EMPTY = id("textures/gui/heart_empty.png");
    private static final ResourceLocation HEART_CRACKS = id("textures/gui/heart_cracks.png");
    // Las siluetas rellenas (de un solo color oscuro) de los huecos vacíos: armadura, escudo y la ropa de Comfy's Tales (en el orden de sus
    // huecos: cabeza, cuello, torso, espalda, piernas y pies)
    private static final ResourceLocation ICON_HELMET = Orbs.tex("icon_helmet");
    private static final ResourceLocation ICON_CHESTPLATE = Orbs.tex("icon_chestplate");
    private static final ResourceLocation ICON_LEGGINGS = Orbs.tex("icon_leggings");
    private static final ResourceLocation ICON_BOOTS = Orbs.tex("icon_boots");
    private static final ResourceLocation ICON_SHIELD = Orbs.tex("icon_shield");
    private static final ResourceLocation[] CLOTHING_ICONS = { Orbs.tex("icon_hat"), Orbs.tex("icon_scarf"), Orbs.tex("icon_shirt"),
            Orbs.tex("icon_cape"), Orbs.tex("icon_trousers"), Orbs.tex("icon_shoe") };
    // La camiseta del abrigo de la ropa (Comfy's Climate), junto al corazón: una silueta rellena de un solo color (como los iconos de los
    // huecos) con los puntos de abrigo en el centro
    private static final ResourceLocation ICON_WARMTH = Orbs.tex("icon_warmth");
    private static final float SHIRT_CX = 137.0f;
    private static final float SHIRT_SCALE = 0.85f;
    private static final SoundEvent OPEN_SOUND = SoundEvent.createVariableRangeEvent(id("pack.open"));
    private static final SoundEvent UNFOLD_SOUND = SoundEvent.createVariableRangeEvent(id("pack.unfold"));

    // --- Distribución del panel (unidades de panel). Vertical: arriba armadura, corazón y mano izquierda; en medio la mochila y la barra
    // rápida; abajo el crafteo, el resultado y los botones (libro, accesorios, botones de otros mods) ---
    private static final int PAD = 14;                 // margen interior (el marco dorado mide 16 con las volutas)
    private static final int PITCH = 20;               // distancia entre huecos (18 de hueco + 2 de separación)
    private static final int GRID_X = PAD;             // mochila 9x3 y barra rápida (178 de ancho)
    private static final int EQUIP_Y = PAD + 8;        // fila de armadura (con más aire arriba y entre las zonas: el panel es más alto)
    private static final int DIVIDER1_Y = PAD + 34;
    private static final int BACKPACK_Y = PAD + 44;    // mochila: 3 filas
    private static final int DIVIDER2_Y = PAD + 110;
    private static final int HOTBAR_Y = PAD + 123;
    private static final int DIVIDER3_Y = PAD + 149;
    private static final int CRAFT_Y = PAD + 163;      // crafteo 2x2, flecha, resultado y botones
    private static final int OFFHAND_X = GRID_X + 160;
    private static final int RESULT_X = GRID_X + 62;
    private static final int RESULT_Y = CRAFT_Y + 6;
    private static final int BTN_X = GRID_X + 116;     // los botones: 3 columnas x 2 filas
    private static final int BTN_COLUMNS = 3;
    private static final int PANEL_W = GRID_X + 178 + PAD;
    private static final int PANEL_H = CRAFT_Y + 38 + PAD + 8;
    // El corazón de cristal: pixel art de 16x16 (se dibuja ampliado 1,4 veces; las filas con corazón van de la 1 a la 14)
    private static final int HEART_W = 16;
    private static final int HEART_H = 16;
    private static final float HEART_SIZE = 1.4f;
    private static final float HEART_TOP = 1.0f;
    private static final float HEART_BOTTOM = 15.0f;

    // Animación al abrir (segundos)
    private static final float PANEL_IN = 0.22f;
    // La mochila de la cadera (PouchBag): el saco de cuero de 3 x 3 a la izquierda del panel, suelto, abajo (encima quedan los efectos). La textura
    // la dibuja herramientas/GenerarMochila.java: 100 x 118, con los huecos desde (21, 42). Sale de detrás del panel un poco después que él
    static final ResourceLocation POUCH_PANEL = Orbs.tex("pouch_panel");
    static final int POUCH_W = 100;
    static final int POUCH_H = 118;
    static final int POUCH_SLOTS_X = 21;
    static final int POUCH_SLOTS_Y = 42;
    private static final int POUCH_U = -106;
    private static final int POUCH_V = PANEL_H - POUCH_H - 2;
    private static final int POUCH_ROOM = 104;         // lo que ocupa a la izquierda del panel
    private static final float POUCH_START = 0.12f;
    private static final float POUCH_IN = 0.28f;
    private static final float GLOW_IN = 0.35f;

    private enum Kind { NORMAL, HOTBAR, RESULT }

    // El sitio de un hueco en el panel
    private record Spot(int u, int v, Kind kind) {
        int size() {
            return kind == Kind.RESULT ? 26 : 18;
        }

        // Dónde va el objeto dentro del hueco (los objetos miden 16)
        int itemOffset() {
            return (size() - 16) / 2;
        }
    }

    private final Map<Slot, Spot> spots = new IdentityHashMap<>();
    private final Map<Long, Spot> spotsByVanillaPosition = new java.util.HashMap<>();
    private final long openedAt = Util.getMillis();
    private boolean soundPlayed;
    // ¿Hay Curios con huecos de accesorios? Entonces bajo el libro hay un botón que abre la ventana de accesorios
    private boolean curiosAvailable;
    private boolean pouchAvailable;
    // Botones que otros mods le ponen al inventario de siempre: se muestran al pulsar el botón de "más"
    private final java.util.List<net.minecraft.client.gui.components.AbstractWidget> extraWidgets = new java.util.ArrayList<>();
    private boolean extrasOpen;

    // Panel en pantalla: esquina y escala (píxeles de GUI por unidad de panel)
    private float panelX;
    private float panelY;
    private float scale;
    // Personaje: dónde tiene los pies (centro del pedestal), su tamaño y el ancho del pedestal
    private float feetX;
    private float feetY;
    private float modelScale;
    private float pedestalWidth;
    // La barra de ropa (Comfy's Tales): una columna de huecos a la derecha del personaje, de la cabeza a los pies, centrada en la mitad de su
    // cuerpo y nunca más alta que él. Se muestra u oculta con el botón de ropa (se recuerda mientras dure la partida)
    private static final int BAR_SLOT = 18;
    private static final int BAR_PITCH = 20;
    private static boolean clothingOpen = true;
    private float barX;
    private float barTop;
    private float barScale;
    // (el clic que acaba de usar la barra: su "soltar" no hace nada más)
    private boolean barPressed;
    // Giro del personaje (grados): el actual se acerca suavemente al objetivo
    private float spin;
    private float spinTarget;
    private boolean dragging;
    private long lastFrame = Util.getMillis();
    // El panel de efectos activos (a la izquierda del inventario)
    private final EffectsPanel effects = new EffectsPanel();
    // Solo para las pruebas de desarrollo: hacer como si el ratón estuviera en este punto (-1 = el ratón de verdad)
    private int devMouseX = -1;
    private int devMouseY = -1;

    public PackScreen(Player player) {
        super(player.inventoryMenu, player.getInventory(), Component.translatable("comfyshud.title"));
    }

    @Override
    protected void init() {
        // La "imagen" del menú es toda la pantalla (leftPos/topPos = 0: todo va en coordenadas de pantalla)
        imageWidth = width;
        imageHeight = height;
        super.init();
        pouchAvailable = PouchClient.available(minecraft.player);
        PouchClient.show(pouchAvailable);
        // Todo en unidades de la escala de la interfaz del juego (la misma que la barra de objetos, el retrato...): al cambiar la escala en
        // ajustes, el inventario cambia con ella. Solo se reduce si no cabe
        float size = Config.PANEL_SIZE.get().floatValue();
        float fit = Math.min((width - 260.0f) / PANEL_W, (height - 16.0f) / (PANEL_H + 12.0f));
        scale = Math.min(size, fit);
        // Que cada unidad de panel sea un número entero de píxeles de la ventana: así el pixel art se ve nítido
        double guiScale = minecraft.getWindow().getGuiScale();
        float rounded = (float) (Math.max(1.0, Math.round(scale * guiScale)) / guiScale);
        if (rounded > fit) {
            rounded = (float) (Math.max(1.0, Math.floor(scale * guiScale)) / guiScale);
        }
        scale = rounded;
        // El personaje, mucho más grande y con un tamaño casi fijo en la pantalla (va con la altura de la ventana, no con la escala de la
        // interfaz: al cambiarla, el muñeco apenas cambia), a la derecha del inventario con un margen; el grupo entero centrado
        float panelPxW = PANEL_W * scale;
        float panelPxH = PANEL_H * scale;
        float gap = 26.0f;
        float byHeight = height * 0.30f;
        float byWidth = Math.max(30.0f, (width - panelPxW - gap - 20.0f) / 1.9f);
        modelScale = Math.max(24.0f, Math.min(Math.min(byHeight, byWidth), (height - 44.0f) / 2.1f));
        // Los efectos activos van en su panel a la izquierda del inventario (EffectsPanel). Si al abrir tienes alguno, se le deja sitio
        // moviendo todo un poco a la derecha. Si así no cabe el panel ancho (con nombres), el personaje se encoge un poco (como mucho un
        // 25 %); y si ni aun así cabe, los nombres largos se escriben más pequeños (o se recortan) o se enseñan solo los iconos. (El
        // personaje con su tocón ocupa 1,95 veces su tamaño de ancho)
        // (la mochila va en la misma columna que los efectos, debajo: se reserva el ancho del mayor de los dos)
        float pouchPx = pouchAvailable ? POUCH_ROOM * scale : 0.0f;
        float effectsWanted = Math.max(EffectsPanel.wanted(scale), pouchPx);
        float free = width - 8.0f - (panelPxW + gap + modelScale * 1.95f);
        if (effectsWanted > free) {
            float shrink = Math.min(effectsWanted - free, modelScale * 1.95f * 0.25f);
            modelScale = Math.max(24.0f, modelScale - shrink / 1.95f);
            free = width - 8.0f - (panelPxW + gap + modelScale * 1.95f);
        }
        if (pouchPx > free) {
            // La mochila no se puede quedar fuera: el personaje se encoge lo que haga falta
            modelScale = Math.max(24.0f, modelScale - (pouchPx - free) / 1.95f);
            free = width - 8.0f - (panelPxW + gap + modelScale * 1.95f);
        }
        float effectsPx = Math.max(pouchPx, EffectsPanel.wanted(scale) > 0.0f ? EffectsPanel.fit(scale, free) : 0.0f);
        pedestalWidth = modelScale * 1.5f;
        float charArea = pedestalWidth * 1.3f;
        float groupX = Math.max(4.0f, (width - (effectsPx + panelPxW + gap + charArea)) / 2.0f);
        panelX = groupX + effectsPx;
        panelY = (height - panelPxH) / 2.0f + 4.0f;
        feetX = panelX + panelPxW + gap + charArea / 2.0f;
        feetY = Math.min(panelY + panelPxH / 2.0f + modelScale * 0.95f + 6.0f, height - 18.0f);
        // La barra de ropa: como mucho el 90 % de lo que mide el personaje (1,8 bloques), centrada en la mitad de su cuerpo
        int barUnits = Math.max(1, TalesBridge.available() ? TalesBridge.count() : 6) * BAR_PITCH - 2;
        barScale = Math.min(scale, modelScale * 1.8f * 0.9f / barUnits);
        barTop = feetY - modelScale * 0.9f - barUnits * barScale / 2.0f;
        barX = Math.min(feetX + modelScale * 0.58f + 6.0f, width - 4.0f - BAR_SLOT * barScale);
        collectExtraWidgets();
        layout();
        if (!soundPlayed) {
            soundPlayed = true;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(OPEN_SOUND, 1.2f, 0.5f));
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(UNFOLD_SOUND, 1.0f, 0.7f));
        }
    }

    // Números de hueco del inventario de Minecraft: 0 = resultado del crafteo, 1-4 = crafteo 2x2, 5-8 = armadura (casco a
    // botas), 9-35 = mochila, 36-44 = barra rápida, 45 = mano izquierda. Lo que añadan otros mods va bajo el libro
    private void layout() {
        spots.clear();
        spotsByVanillaPosition.clear();
        curiosAvailable = CuriosBridge.available(minecraft.player);
        int extra = 0;
        for (Slot slot : menu.slots) {
            int i = slot.index;
            Spot spot;
            if (slot instanceof PouchBag.PouchSlot) {
                int cell = slot.getContainerSlot();
                spot = new Spot(POUCH_U + POUCH_SLOTS_X + cell % PouchBag.COLUMNS * PITCH, POUCH_V + POUCH_SLOTS_Y + cell / PouchBag.COLUMNS * PITCH,
                        Kind.NORMAL);
            } else if (i >= 9 && i <= 35) {
                spot = new Spot(GRID_X + (i - 9) % 9 * PITCH, BACKPACK_Y + (i - 9) / 9 * PITCH, Kind.NORMAL);
            } else if (i >= 36 && i <= 44) {
                spot = new Spot(GRID_X + (i - 36) * PITCH, HOTBAR_Y, Kind.HOTBAR);
            } else if (i >= 5 && i <= 8) {
                spot = new Spot(GRID_X + (i - 5) * PITCH, EQUIP_Y, Kind.NORMAL);
            } else if (i == 45) {
                spot = new Spot(OFFHAND_X, EQUIP_Y, Kind.NORMAL);
            } else if (i >= 1 && i <= 4) {
                spot = new Spot(GRID_X + (i - 1) % 2 * PITCH, CRAFT_Y + (i - 1) / 2 * PITCH, Kind.NORMAL);
            } else if (i == 0) {
                spot = new Spot(RESULT_X, RESULT_Y, Kind.RESULT);
            } else {
                // (lo que añadan otros mods va tras los botones, en la misma cuadrícula; si no caben, se apilan en el último sitio)
                int cell = Math.min(buttonCount() + extra, BTN_COLUMNS * 2 - (trashShown() ? 2 : 1));
                spot = new Spot(BTN_X + cell % BTN_COLUMNS * PITCH, CRAFT_Y + cell / BTN_COLUMNS * PITCH, Kind.NORMAL);
                extra++;
            }
            spots.put(slot, spot);
            spotsByVanillaPosition.put(key(slot.x, slot.y), spot);
        }
    }

    @Override
    public void removed() {
        super.removed();
        PouchClient.show(false);
    }

    private static long key(int x, int y) {
        return ((long) x << 32) | (y & 0xFFFFFFFFL);
    }

    private float sx(float u) {
        return panelX + u * scale;
    }

    private float sy(float v) {
        return panelY + v * scale;
    }

    private boolean inPanelRect(double mouseX, double mouseY, float u, float v, float w, float h) {
        return mouseX >= sx(u) && mouseX < sx(u + w) && mouseY >= sy(v) && mouseY < sy(v + h);
    }

    private float time() {
        return (Util.getMillis() - openedAt) / 1000.0f;
    }

    private static float progress(float time, float start, float length) {
        float t = Mth.clamp((time - start) / length, 0.0f, 1.0f);
        float rest = 1.0f - t;
        return 1.0f - rest * rest * rest;
    }

    // ---------------------------------------------------------------- ratón

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        Spot spot = width == 16 && height == 16 ? spotsByVanillaPosition.get(key(x, y)) : null;
        if (spot == null) {
            return super.isHovering(x, y, width, height, mouseX, mouseY);
        }
        return inPanelRect(mouseX, mouseY, spot.u(), spot.v(), spot.size(), spot.size());
    }

    // Zona del personaje (para girarlo arrastrando; hacer clic ahí no tira lo que llevas en el ratón)
    private boolean inCharacter(double mouseX, double mouseY) {
        return Math.abs(mouseX - feetX) <= pedestalWidth * 0.6f && mouseY <= feetY + pedestalWidth * 0.2f
                && mouseY >= feetY - modelScale * 2.0f;
    }

    private boolean inLeftArrow(double mouseX, double mouseY) {
        return Math.abs(mouseX - (feetX - pedestalWidth / 2.0f - 10.0f)) <= 6 && Math.abs(mouseY - feetY) <= 7;
    }

    private boolean inRightArrow(double mouseX, double mouseY) {
        return Math.abs(mouseX - (feetX + pedestalWidth / 2.0f + 10.0f)) <= 6 && Math.abs(mouseY - feetY) <= 7;
    }

    // Los botones ocupan celdas de una cuadrícula de 3 x 2 abajo a la derecha: primero la libreta de Comfy's Workshop (todas las recetas, en
    // el hueco del libro de recetas de Minecraft, que ya no está), luego el de accesorios (Curios) y luego el de "más" (los botones de otros mods)
    private int bookCell() {
        return 0;
    }

    // El botón de ropa (Comfy's Tales): muestra u oculta la barra de ropa junto al personaje
    private int wardrobeCell() {
        return WorkshopBridge.available() ? 1 : 0;
    }

    private int curiosCell() {
        return wardrobeCell() + (TalesBridge.available() ? 1 : 0);
    }

    private int moreCell() {
        return curiosCell() + (curiosAvailable ? 1 : 0);
    }

    // Cuántos botones hay en la cuadrícula
    private int buttonCount() {
        return (WorkshopBridge.available() ? 1 : 0) + (TalesBridge.available() ? 1 : 0) + (curiosAvailable ? 1 : 0)
                + (extraWidgets.isEmpty() ? 0 : 1);
    }

    private boolean inWardrobeButton(double mouseX, double mouseY) {
        return TalesBridge.available() && inPanelRect(mouseX, mouseY, cellU(wardrobeCell()), cellV(wardrobeCell()), 18, 18);
    }

    // El hueco de la barra de ropa bajo el ratón (-1 si ninguno, o si la barra está oculta)
    private int barIndexAt(double mouseX, double mouseY) {
        if (!clothingOpen || !TalesBridge.available() || barScale <= 0.0f) {
            return -1;
        }
        double u = (mouseX - barX) / barScale;
        double v = (mouseY - barTop) / barScale;
        int count = TalesBridge.count();
        if (u < 0.0 || u >= BAR_SLOT || v < 0.0 || v >= count * BAR_PITCH || v % BAR_PITCH >= BAR_SLOT) {
            return -1;
        }
        return (int) (v / BAR_PITCH);
    }

    private static int cellU(int cell) {
        return BTN_X + cell % BTN_COLUMNS * PITCH;
    }

    private static int cellV(int cell) {
        return CRAFT_Y + cell / BTN_COLUMNS * PITCH;
    }

    private boolean inBook(double mouseX, double mouseY) {
        return WorkshopBridge.available() && inPanelRect(mouseX, mouseY, cellU(bookCell()), cellV(bookCell()), 18, 18);
    }

    // El botón de accesorios (Curios): un hueco con un anillo
    private boolean inCuriosButton(double mouseX, double mouseY) {
        return curiosAvailable && inPanelRect(mouseX, mouseY, cellU(curiosCell()), cellV(curiosCell()), 18, 18);
    }

    // ---- LA PAPELERA: en la última celda de la cuadrícula de botones (abajo a la derecha). GUARDA el último objeto que le echas (se ve
    // dentro) y lo destruye solo cuando echas OTRO encima; con el cursor vacío, clic = recuperarlo. Izquierdo = todo el montón, derecho = uno.
    // La lleva el servidor (TrashPayload); si el servidor no tiene Comfy's HUD, no sale
    private static final int TRASH_CELL = BTN_COLUMNS * 2 - 1;
    private long trashConfirmUntil;
    private float trashLid;
    private final java.util.List<float[]> trashBits = new java.util.ArrayList<>();

    private boolean trashShown() {
        if (!Config.TRASH_SLOT.get() || minecraft == null || minecraft.getConnection() == null) {
            return false;
        }
        try {
            return minecraft.getConnection().hasChannel(com.comfyghoster.comfyshud.TrashPayload.TYPE);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean inTrash(double mouseX, double mouseY) {
        return trashShown() && inPanelRect(mouseX, mouseY, cellU(TRASH_CELL), cellV(TRASH_CELL), 18, 18);
    }

    // Encantado o raro: pide un segundo clic antes de destruirlo
    private static boolean precious(ItemStack stack) {
        return stack.isEnchanted() || stack.getRarity().ordinal() >= net.minecraft.world.item.Rarity.RARE.ordinal();
    }

    // ¿Echar lo que llevas destruiría lo que hay guardado? (hay algo y es otro objeto distinto)
    private static boolean wouldDestroy(ItemStack carried) {
        ItemStack stored = com.comfyghoster.comfyshud.TrashPayload.clientStack;
        return !carried.isEmpty() && !stored.isEmpty() && !ItemStack.isSameItemSameComponents(stored, carried);
    }

    private boolean clickTrash(int button) {
        ItemStack carried = menu.getCarried();
        ItemStack stored = com.comfyghoster.comfyshud.TrashPayload.clientStack;
        if (carried.isEmpty()) {
            // Cursor vacío: recuperar lo guardado
            if (!stored.isEmpty()) {
                menu.setCarried(stored.copy());
                com.comfyghoster.comfyshud.TrashPayload.clientStack = ItemStack.EMPTY;
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                        new com.comfyghoster.comfyshud.TrashPayload(com.comfyghoster.comfyshud.TrashPayload.TAKE));
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BUCKET_FILL, 1.3f, 0.5f));
            }
            return true;
        }
        long now = Util.getMillis();
        // La confirmación de objetos valiosos: al DESTRUIR uno guardado (al echar otro distinto encima)
        if (Config.TRASH_CONFIRM.get() && wouldDestroy(carried) && precious(stored) && now > trashConfirmUntil) {
            trashConfirmUntil = now + 1500L;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), 0.8f, 0.6f));
            return true;
        }
        trashConfirmUntil = 0L;
        boolean one = button == 1;
        boolean destroys = wouldDestroy(carried);
        // (se adelanta en tu pantalla; el servidor lo hace de verdad y lo sincroniza con TrashPayload.Sync)
        int amount = one ? 1 : carried.getCount();
        if (!stored.isEmpty() && ItemStack.isSameItemSameComponents(stored, carried)) {
            int moved = Math.min(stored.getMaxStackSize() - stored.getCount(), amount);
            if (moved <= 0) {
                return true;
            }
            com.comfyghoster.comfyshud.TrashPayload.clientStack = stored.copyWithCount(stored.getCount() + moved);
            carried.shrink(moved);
        } else {
            com.comfyghoster.comfyshud.TrashPayload.clientStack = carried.copyWithCount(amount);
            carried.shrink(amount);
        }
        if (carried.isEmpty()) {
            menu.setCarried(ItemStack.EMPTY);
        }
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.comfyghoster.comfyshud.TrashPayload(
                one ? com.comfyghoster.comfyshud.TrashPayload.PUT_ONE : com.comfyghoster.comfyshud.TrashPayload.PUT_ALL));
        if (!destroys) {
            // Solo se guarda: el clic del cubo
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BUCKET_EMPTY, 1.3f, 0.5f));
            return true;
        }
        // Se destruye lo que había: lava suave y humito
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.LAVA_EXTINGUISH, 1.4f, 0.35f));
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        for (int i = 0; i < 7; i++) {
            // (u, v, velocidad u, velocidad v, edad)
            trashBits.add(new float[] { cellU(TRASH_CELL) + 9.0f, cellV(TRASH_CELL) + 5.0f, (random.nextFloat() - 0.5f) * 1.6f,
                    -0.6f - random.nextFloat() * 1.2f, 0.0f });
        }
        return true;
    }

    // La papelera dibujada (en unidades del panel): hueco, cubo rojizo y la tapa que se levanta con un objeto encima; humito al destruir
    private void renderTrash(GuiGraphics graphics, int mouseX, int mouseY, boolean carrying) {
        int u = cellU(TRASH_CELL);
        int v = cellV(TRASH_CELL);
        boolean over = inTrash(mouseX, mouseY);
        trashLid += ((over && carrying ? 1.0f : 0.0f) - trashLid) * 0.3f;
        graphics.blitSprite(SLOT, u, v, 18, 18);
        int c = 0xFFD9634C;
        int d = 0xFF7A2E22;
        int lift = Math.round(trashLid * 3.0f);
        graphics.fill(u + 5, v + 4 - lift, u + 13, v + 5 - lift, c);
        graphics.fill(u + 7, v + 3 - lift, u + 11, v + 4 - lift, c);
        graphics.fill(u + 5, v + 6, u + 13, v + 15, d);
        graphics.fill(u + 6, v + 6, u + 12, v + 14, c);
        graphics.fill(u + 7, v + 7, u + 8, v + 13, d);
        graphics.fill(u + 10, v + 7, u + 11, v + 13, d);
        // Lo que guarda, dibujado dentro (con su cantidad)
        ItemStack stored = com.comfyghoster.comfyshud.TrashPayload.clientStack;
        if (!stored.isEmpty()) {
            graphics.renderItem(stored, u + 1, v + 1);
            graphics.renderItemDecorations(font, stored, u + 1, v + 1);
        }
        if (over) {
            graphics.blitSprite(SLOT_HOVER, u, v, 18, 18);
        }
        for (java.util.Iterator<float[]> it = trashBits.iterator(); it.hasNext();) {
            float[] b = it.next();
            b[0] += b[2];
            b[1] += b[3];
            b[3] *= 0.92f;
            b[4] += 1.0f;
            if (b[4] > 22.0f) {
                it.remove();
                continue;
            }
            int a = Math.round(200 * (1.0f - b[4] / 22.0f));
            int x = Math.round(b[0]);
            int y = Math.round(b[1]);
            graphics.fill(x, y, x + 2, y + 2, (a << 24) | 0xB8B0A8);
        }
    }

    // El botón de "más": despliega los botones que otros mods ponen en el inventario
    private boolean inMoreButton(double mouseX, double mouseY) {
        return !extraWidgets.isEmpty() && inPanelRect(mouseX, mouseY, cellU(moreCell()), cellV(moreCell()), 18, 18);
    }

    // Solo para las pruebas de desarrollo (DevTrashTest): dónde está en pantalla el centro de la papelera, de un hueco del menú y un punto al
    // lado del muñeco de papel
    double[] devTrashCenter() {
        return new double[] { sx(cellU(TRASH_CELL) + 9.0f), sy(cellV(TRASH_CELL) + 9.0f) };
    }

    double[] devSlotCenter(int index) {
        Spot spot = spots.get(menu.slots.get(index));
        return spot == null ? null : new double[] { sx(spot.u() + spot.size() / 2.0f), sy(spot.v() + spot.size() / 2.0f) };
    }

    double[] devBesideDoll() {
        return new double[] { feetX + pedestalWidth * 0.45f, feetY - modelScale * 1.2f };
    }

    boolean devTrashShown() {
        return trashShown();
    }

    // Solo para las pruebas de desarrollo: despliega el menú de botones de otros mods
    void devOpenExtras() {
        extrasOpen = !extraWidgets.isEmpty();
    }

    // Solo para las pruebas de desarrollo: hace como si el ratón estuviera en (x, y), para sacar capturas con una explicación abierta
    // (-1, -1 = volver al ratón de verdad)
    void devMouse(int x, int y) {
        devMouseX = x;
        devMouseY = y;
    }

    // Solo para las pruebas de desarrollo: el panel de efectos
    EffectsPanel devEffects() {
        return effects;
    }

    // Solo para las pruebas de desarrollo: mayúsculas + clic en la prenda con ese nombre (si está en el inventario)
    void devWear(String name) {
        for (Slot slot : menu.slots) {
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals(name)) {
                slotClicked(slot, slot.index, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE);
                return;
            }
        }
    }

    private int popupX;
    private int popupY;
    private int popupW;
    private int popupH;

    // Los botones extra, en una columna que sale encima del botón de "más"
    private void placeExtraWidgets() {
        int total = 0;
        int widest = 0;
        for (var widget : extraWidgets) {
            total += widget.getHeight() + 2;
            widest = Math.max(widest, widget.getWidth());
        }
        float x = sx(cellU(moreCell()) + 9) - widest / 2.0f;
        float y = Math.max(8.0f, sy(cellV(moreCell())) - total - 8.0f);
        popupX = Math.round(x) - 4;
        popupY = Math.round(y) - 3;
        popupW = widest + 8;
        popupH = total + 4;
        int cy = Math.round(y);
        for (var widget : extraWidgets) {
            widget.setPosition(Math.round(x) + (widest - widget.getWidth()) / 2, cy);
            cy += widget.getHeight() + 2;
        }
    }

    // Pide a un inventario de Minecraft "de sombra" (sin mostrarlo) que los mods le pongan sus botones, y se los queda: así valen los botones
    // que otros mods añaden a la pantalla del inventario. Se quitan el del libro de recetas de Minecraft y el de Curios (ya hay uno nuestro)
    private void collectExtraWidgets() {
        extraWidgets.clear();
        extrasOpen = false;
        // (en creativo no: el inventario normal, al prepararse, abre él solo el creativo y cerraría esta pantalla)
        if (minecraft.player == null || creative()) {
            return;
        }
        try {
            InventoryScreen shadow = new InventoryScreen(minecraft.player);
            shadow.init(minecraft, width, height);
            int vanillaX = shadow.getGuiLeft() + 104;
            int vanillaY = height / 2 - 22;
            for (net.minecraft.client.gui.components.events.GuiEventListener child : shadow.children()) {
                if (!(child instanceof net.minecraft.client.gui.components.AbstractWidget widget)) {
                    continue;
                }
                if (widget.getX() == vanillaX && widget.getY() == vanillaY && widget.getWidth() == 20 && widget.getHeight() == 18) {
                    continue;
                }
                if (widget.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("curios")) {
                    continue;
                }
                extraWidgets.add(widget);
            }
        } catch (RuntimeException | LinkageError e) {
            ComfysHud.LOGGER.warn("Could not collect the buttons other mods add to the inventory", e);
            extraWidgets.clear();
        }
    }

    // La gema turquesa del emblema dorado (en el borde de arriba del panel, justo bajo el personaje): abre el inventario de siempre
    private boolean inGem(double mouseX, double mouseY) {
        return inPanelRect(mouseX, mouseY, PANEL_W / 2.0f - 9.0f, -8.0f, 18.0f, 16.0f);
    }

    // ¿Se está en modo creativo? (entonces el inventario "de siempre" es el creativo, con sus pestañas de bloques)
    private boolean creative() {
        return minecraft.gameMode != null && minecraft.gameMode.hasInfiniteItems();
    }

    // Clic en un sitio SIN NADA = tirar lo que se lleva en el ratón (como fuera del inventario normal): fuera del panel, en los huecos en
    // blanco del panel y a los lados o encima del muñeco de papel. No tira si el clic cae en un botón, la gema, las flechas del muñeco, la
    // barra de ropa, la papelera, el menú de botones de otros mods o el panel de efectos (los huecos de objetos ya los mira Minecraft antes)
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        if (effects.isMouseOver(mouseX, mouseY) || inGem(mouseX, mouseY) || inLeftArrow(mouseX, mouseY) || inRightArrow(mouseX, mouseY)
                || barIndexAt(mouseX, mouseY) >= 0 || inWardrobeButton(mouseX, mouseY) || inMoreButton(mouseX, mouseY) || inBook(mouseX, mouseY)
                || inCuriosButton(mouseX, mouseY) || inTrash(mouseX, mouseY)) {
            return false;
        }
        if (extrasOpen && mouseX >= popupX && mouseX < popupX + popupW && mouseY >= popupY && mouseY < popupY + popupH) {
            return false;
        }
        // (con el ratón vacío no hay nada que tirar: da igual; así un clic en blanco nunca hace nada raro)
        return !menu.getCarried().isEmpty();
    }

    // La rueda del ratón sobre el panel de efectos los desplaza (si hay tantos que no caben)
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (effects.mouseScrolled(mouseX, mouseY, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if ((button == 0 || button == 1) && inTrash(mouseX, mouseY)) {
            return clickTrash(button);
        }
        if (button == 0) {
            if (inLeftArrow(mouseX, mouseY) || inRightArrow(mouseX, mouseY)) {
                spinTarget += inLeftArrow(mouseX, mouseY) ? -45.0f : 45.0f;
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, 0.4f));
                return true;
            }
            // La barra de ropa: con una prenda en el cursor, ponérsela; con el cursor vacío, quitársela (al cursor, o con mayúsculas al
            // inventario). Lo hace el servidor
            int bar = barIndexAt(mouseX, mouseY);
            if (bar >= 0) {
                TalesBridge.click(bar, hasShiftDown());
                barPressed = true;
                extrasOpen = false;
                return true;
            }
            if (inWardrobeButton(mouseX, mouseY)) {
                clothingOpen = !clothingOpen;
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                        clothingOpen ? 1.1f : 0.9f, 0.8f));
                return true;
            }
            if (extrasOpen) {
                for (var widget : extraWidgets) {
                    if (widget.visible && widget.active && widget.isMouseOver(mouseX, mouseY)) {
                        extrasOpen = false;
                        return widget.mouseClicked(mouseX, mouseY, button);
                    }
                }
                if (!inMoreButton(mouseX, mouseY)) {
                    extrasOpen = false;
                    if (mouseX >= popupX && mouseX < popupX + popupW && mouseY >= popupY && mouseY < popupY + popupH) {
                        return true;
                    }
                }
            }
            if (inMoreButton(mouseX, mouseY)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, 0.5f));
                extrasOpen = !extrasOpen;
                return true;
            }
            if (inBook(mouseX, mouseY)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0f, 1.0f));
                WorkshopBridge.open();
                return true;
            }
            if (inCuriosButton(mouseX, mouseY)) {
                // Se puede pulsar con un objeto en el cursor: viaja con la petición y aparece en el cursor dentro de la ventana
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ARMOR_EQUIP_CHAIN.value(), 1.0f, 1.0f));
                CuriosBridge.open(minecraft);
                return true;
            }
            if (inGem(mouseX, mouseY) && menu.getCarried().isEmpty()) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 1.0f));
                openClassicInventory();
                return true;
            }
            if (menu.getCarried().isEmpty() && hoveredSlot == null && inCharacter(mouseX, mouseY)) {
                dragging = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging) {
            spin += (float) dragX * 1.6f;
            spinTarget = spin;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging) {
            dragging = false;
            return true;
        }
        if (barPressed) {
            barPressed = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    // Mayúsculas + clic en una prenda del inventario: te la pones (como las armaduras), en vez de moverla de sitio
    @Override
    protected void slotClicked(Slot slot, int slotId, int mouseButton, net.minecraft.world.inventory.ClickType type) {
        if (type == net.minecraft.world.inventory.ClickType.QUICK_MOVE && slot != null && minecraft.player != null
                && slot.container == minecraft.player.getInventory() && TalesBridge.available() && TalesBridge.isGarment(slot.getItem())) {
            TalesBridge.wearFromSlot(slot.index);
            return;
        }
        super.slotClicked(slot, slotId, mouseButton, type);
    }

    // El inventario de siempre: el normal, o en creativo el creativo (con los bloques y objetos de todas las pestañas)
    private void openClassicInventory() {
        if (minecraft.player == null) {
            return;
        }
        if (creative()) {
            minecraft.setScreen(new CreativeModeInventoryScreen(minecraft.player, minecraft.player.connection.enabledFeatures(),
                    minecraft.options.operatorItemsTab().get()));
        } else {
            InventoryReplacer.skipNext();
            minecraft.setScreen(new InventoryScreen(minecraft.player));
        }
    }

    // ---------------------------------------------------------------- dibujo

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (devMouseX >= 0) {
            mouseX = devMouseX;
            mouseY = devMouseY;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        if (extrasOpen && !extraWidgets.isEmpty()) {
            placeExtraWidgets();
            graphics.pose().pushPose();
            graphics.pose().translate(0.0f, 0.0f, 400.0f);
            graphics.fill(popupX - 1, popupY - 1, popupX + popupW + 1, popupY + popupH + 1, 0xFFE9C873);
            graphics.fill(popupX, popupY, popupX + popupW, popupY + popupH, 0xF0141B33);
            for (var widget : extraWidgets) {
                widget.render(graphics, mouseX, mouseY, partialTick);
            }
            graphics.pose().popPose();
        }
        int bar = barIndexAt(mouseX, mouseY);
        if (effects.hovered() && menu.getCarried().isEmpty()) {
            // El efecto bajo el ratón: su nombre, si es bueno o malo, cuánto le queda y qué hace
            effects.renderTooltip(graphics, mouseX, mouseY);
        } else if (bar >= 0 && menu.getCarried().isEmpty()) {
            // La prenda puesta (su descripción de siempre) o, si el hueco está vacío, qué va ahí
            ItemStack worn = TalesBridge.worn(bar);
            if (!worn.isEmpty()) {
                graphics.renderTooltip(font, worn, mouseX, mouseY);
            } else {
                graphics.renderComponentTooltip(font, TalesBridge.emptyTooltip(bar), mouseX, mouseY);
            }
        } else if (inTrash(mouseX, mouseY)) {
            boolean asking = Util.getMillis() < trashConfirmUntil;
            ItemStack stored = com.comfyghoster.comfyshud.TrashPayload.clientStack;
            java.util.List<Component> lines = new java.util.ArrayList<>();
            if (asking) {
                lines.add(Component.translatable("comfyshud.trash_confirm", stored.getHoverName()).withStyle(net.minecraft.ChatFormatting.RED));
            } else {
                lines.add(Component.translatable("comfyshud.trash"));
                if (!stored.isEmpty()) {
                    lines.add(Component.translatable("comfyshud.trash_holds", stored.getCount(), stored.getHoverName())
                            .withStyle(net.minecraft.ChatFormatting.GRAY));
                    if (wouldDestroy(menu.getCarried())) {
                        lines.add(Component.translatable("comfyshud.trash_replace").withStyle(net.minecraft.ChatFormatting.RED));
                    } else if (menu.getCarried().isEmpty()) {
                        lines.add(Component.translatable("comfyshud.trash_take").withStyle(net.minecraft.ChatFormatting.GREEN));
                    }
                }
            }
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        } else if (inWardrobeButton(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("comfyshud.wardrobe"), mouseX, mouseY);
        } else if (inBook(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("comfyshud.workshop_book"), mouseX, mouseY);
        } else if (inMoreButton(mouseX, mouseY) && menu.getCarried().isEmpty() && !extrasOpen) {
            graphics.renderTooltip(font, Component.translatable("comfyshud.more_buttons"), mouseX, mouseY);
        } else if (inCuriosButton(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("comfyshud.curios"), mouseX, mouseY);
        } else if (inShirt(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            int points = HudClimate.warmthPoints();
            graphics.renderComponentTooltip(font, java.util.List.of(
                    Component.translatable("comfyshud.warmth", points, points * 4).withStyle(net.minecraft.ChatFormatting.AQUA),
                    Component.translatable("comfyshud.warmth_hint").withStyle(net.minecraft.ChatFormatting.GRAY)), mouseX, mouseY);
        } else if (inGem(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable(creative() ? "comfyshud.creative_inventory" : "comfyshud.classic_inventory"),
                    mouseX, mouseY);
        } else {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        float time = time();
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        spin += (spinTarget - spin) * Math.min(1.0f, dt * 10.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // Los efectos activos, a la izquierda del inventario, a la altura de su borde de arriba (se dibujan primero, debajo de todo: al
        // abrir salen deslizándose de detrás del panel)
        effects.place(panelX, panelY, (pouchAvailable ? POUCH_V : PANEL_H) * scale, scale);
        effects.render(graphics, mouseX, mouseY);

        renderCharacterArea(graphics, time, mouseX, mouseY);

        float shown = progress(time, 0.0f, PANEL_IN);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        // El panel sube un poco y aparece al abrir
        pose.translate(panelX, panelY + (1.0f - shown) * 12.0f * scale, 0.0f);
        pose.scale(scale, scale, 1.0f);
        // La mochila, primero: al abrir se desliza desde detrás del panel
        float pouchShown = pouchAvailable ? progress(time, POUCH_START, POUCH_IN) : 0.0f;
        if (pouchShown > 0.0f) {
            pose.pushPose();
            pose.translate((1.0f - pouchShown) * 40.0f, 0.0f, 0.0f);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, pouchShown);
            graphics.blit(POUCH_PANEL, POUCH_U, POUCH_V, 0.0f, 0.0f, POUCH_W, POUCH_H, POUCH_W, POUCH_H);
            for (Map.Entry<Slot, Spot> entry : spots.entrySet()) {
                if (entry.getKey() instanceof PouchBag.PouchSlot) {
                    graphics.blitSprite(SLOT, entry.getValue().u(), entry.getValue().v(), 18, 18);
                }
            }
            pose.popPose();
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, shown);
        graphics.blit(INV_PANEL, -6, -8, 0.0f, 0.0f, PANEL_W + 12, PANEL_H + 18, PANEL_W + 12, PANEL_H + 18);
        graphics.blitSprite(CREST, PANEL_W / 2 - 36, -9, 72, 18);
        graphics.blitSprite(DIVIDER, GRID_X - 1, DIVIDER1_Y - 1, 180, 7);
        graphics.blitSprite(DIVIDER, GRID_X - 1, DIVIDER2_Y - 1, 180, 7);
        graphics.blitSprite(DIVIDER, GRID_X - 1, DIVIDER3_Y - 1, 180, 7);
        graphics.blitSprite(ARROW, GRID_X + 46, CRAFT_Y + 15, 9, 9);
        boolean carrying = !menu.getCarried().isEmpty();
        for (Map.Entry<Slot, Spot> entry : spots.entrySet()) {
            Slot slot = entry.getKey();
            Spot spot = entry.getValue();
            if (!slot.isActive() || slot instanceof PouchBag.PouchSlot) {
                continue;
            }
            graphics.blitSprite(spot.kind() == Kind.HOTBAR ? SLOT_HOTBAR : spot.kind() == Kind.RESULT ? SLOT_RESULT : SLOT,
                    spot.u(), spot.v(), spot.size(), spot.size());
            if (slot.getItem().isEmpty()) {
                renderGhostIcon(graphics, slot, spot, shown);
            }
        }
        // La libreta de recetas (la de Comfy's Workshop), en su propio hueco
        if (WorkshopBridge.available()) {
            graphics.blitSprite(SLOT, cellU(bookCell()), cellV(bookCell()), 18, 18);
        }
        if (!extraWidgets.isEmpty()) {
            graphics.blitSprite(SLOT, cellU(moreCell()), cellV(moreCell()), 18, 18);
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        renderHeart(graphics, time);
        renderShirt(graphics, time);

        if (shown > 0.5f) {
            // Brillo del hueco señalado (debajo del objeto) y los objetos con sus números
            if (hoveredSlot != null && spots.containsKey(hoveredSlot)) {
                Spot spot = spots.get(hoveredSlot);
                int o = spot.itemOffset() - 1;
                graphics.blitSprite(SLOT_HOVER, spot.u() + o, spot.v() + o, 18, 18);
            }
            for (Map.Entry<Slot, Spot> entry : spots.entrySet()) {
                Slot slot = entry.getKey();
                ItemStack stack = slot.getItem();
                if (slot.isActive() && !stack.isEmpty() && (pouchShown > 0.97f || !(slot instanceof PouchBag.PouchSlot))) {
                    Spot spot = entry.getValue();
                    int o = spot.itemOffset();
                    graphics.renderItem(stack, spot.u() + o, spot.v() + o, slot.index);
                    graphics.renderItemDecorations(font, stack, spot.u() + o, spot.v() + o);
                }
            }
            if (WorkshopBridge.available()) {
                graphics.renderFakeItem(new ItemStack(Items.WRITABLE_BOOK), cellU(bookCell()) + 1, cellV(bookCell()) + 1);
                if (inBook(mouseX, mouseY) && !carrying) {
                    graphics.blitSprite(SLOT_HOVER, cellU(bookCell()), cellV(bookCell()), 18, 18);
                }
            }
            if (TalesBridge.available()) {
                // El botón de ropa: una camisa; con la barra a la vista, una rayita turquesa debajo
                int wu = cellU(wardrobeCell());
                int wv = cellV(wardrobeCell());
                graphics.blitSprite(SLOT, wu, wv, 18, 18);
                graphics.renderFakeItem(TalesBridge.icon(), wu + 1, wv + 1);
                if (clothingOpen) {
                    graphics.fill(wu + 4, wv + 16, wu + 14, wv + 17, 0xFF5FE8D6);
                }
                if (inWardrobeButton(mouseX, mouseY) && !carrying) {
                    graphics.blitSprite(SLOT_HOVER, wu, wv, 18, 18);
                }
            }
            if (curiosAvailable) {
                graphics.blitSprite(SLOT, cellU(curiosCell()), cellV(curiosCell()), 18, 18);
                graphics.blit(CURIOS_ICON, cellU(curiosCell()) + 1, cellV(curiosCell()) + 1, 0.0f, 0.0f, 16, 16, 16, 16);
                if (inCuriosButton(mouseX, mouseY)) {
                    graphics.blitSprite(SLOT_HOVER, cellU(curiosCell()), cellV(curiosCell()), 18, 18);
                }
            }
            if (!extraWidgets.isEmpty()) {
                // tres puntitos ("más"); se iluminan al pasar el ratón o con el menú abierto
                int mu = cellU(moreCell());
                int mv = cellV(moreCell());
                int dot = extrasOpen || inMoreButton(mouseX, mouseY) ? 0xFFFFE08A : 0xFFE9C46A;
                for (int d = 0; d < 3; d++) {
                    graphics.fill(mu + 4 + d * 5, mv + 8, mu + 7 + d * 5, mv + 11, 0xFF3A2A10);
                    graphics.fill(mu + 4 + d * 5, mv + 8, mu + 6 + d * 5, mv + 10, dot);
                }
                if (inMoreButton(mouseX, mouseY)) {
                    graphics.blitSprite(SLOT_HOVER, mu, mv, 18, 18);
                }
            }
            if (trashShown()) {
                renderTrash(graphics, mouseX, mouseY, carrying);
            }
        }
        pose.popPose();
        if (shown > 0.5f) {
            renderClothingBar(graphics, mouseX, mouseY, shown);
        }
        // La gema del emblema brilla al pasar el ratón por encima (es un botón)
        if (shown > 0.5f && !carrying && inGem(mouseX, mouseY)) {
            float r = scale * 11.0f;
            RenderSystem.setShaderColor(0.6f, 1.0f, 0.45f, 0.6f);
            blitScaled(graphics, GLOW, sx(PANEL_W / 2.0f) - r, sy(0.0f) - r, r * 2.0f, r * 2.0f, 128, 128);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    // La barra de ropa, a la derecha del personaje: un hueco por parte del cuerpo (de la cabeza a los pies). Vacío, la silueta de lo que va
    // ahí, en turquesa (como los huecos de armadura); llevando una prenda en el cursor, el hueco donde encaja se ilumina
    private void renderClothingBar(GuiGraphics graphics, int mouseX, int mouseY, float alpha) {
        if (!clothingOpen || !TalesBridge.available()) {
            return;
        }
        int count = TalesBridge.count();
        ItemStack carried = menu.getCarried();
        int hovered = barIndexAt(mouseX, mouseY);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(barX, barTop, 50.0f);
        pose.scale(barScale, barScale, 1.0f);
        for (int i = 0; i < count; i++) {
            int v = i * BAR_PITCH;
            graphics.blitSprite(SLOT, 0, v, BAR_SLOT, BAR_SLOT);
            if (!carried.isEmpty() && TalesBridge.fits(i, carried)) {
                float pulse = 0.5f + 0.5f * Mth.sin(time() * 6.0f);
                graphics.fill(1, v + 1, BAR_SLOT - 1, v + BAR_SLOT - 1, ((int) (0x30 + 0x40 * pulse) << 24) | 0x5FE8D6);
            }
            ItemStack worn = TalesBridge.worn(i);
            if (worn.isEmpty()) {
                // La silueta de lo que va ahí (rellena, de un solo color oscuro)
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);
                if (i < CLOTHING_ICONS.length) {
                    graphics.blit(CLOTHING_ICONS[i], 1, v + 1, 0.0f, 0.0f, 16, 16, 16, 16);
                } else {
                    TalesBridge.drawEmptyIcon(graphics, i, 1, v + 1);
                }
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            } else {
                graphics.renderItem(worn, 1, v + 1);
            }
            if (i == hovered) {
                graphics.blitSprite(SLOT_HOVER, 0, v, BAR_SLOT, BAR_SLOT);
            }
        }
        pose.popPose();
    }

    // Los huecos vacíos de armadura y de la mano izquierda muestran su silueta (casco, peto, escudo...), en turquesa
    private void renderGhostIcon(GuiGraphics graphics, Slot slot, Spot spot, float alpha) {
        Pair<ResourceLocation, ResourceLocation> icon = slot.getNoItemIcon();
        if (icon == null) {
            return;
        }
        int o = spot.itemOffset();
        // Las de la armadura y el escudo: nuestras siluetas rellenas de un solo color oscuro
        String path = icon.getSecond().getPath();
        ResourceLocation own = path.endsWith("helmet") ? ICON_HELMET : path.endsWith("chestplate") ? ICON_CHESTPLATE
                : path.endsWith("leggings") ? ICON_LEGGINGS : path.endsWith("boots") ? ICON_BOOTS : path.endsWith("shield") ? ICON_SHIELD : null;
        if (own != null) {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);
            graphics.blit(own, spot.u() + o, spot.v() + o, 0.0f, 0.0f, 16, 16, 16, 16);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            return;
        }
        // Otros huecos con silueta (de otros mods): la suya, oscurecida
        TextureAtlasSprite sprite = minecraft.getTextureAtlas(icon.getFirst()).apply(icon.getSecond());
        graphics.blit(spot.u() + o, spot.v() + o, 0, 16, 16, sprite, 0.32f, 0.23f, 0.16f, 0.9f * alpha);
    }

    // La camiseta del abrigo (Comfy's Climate), a la derecha del corazón: su silueta de un solo color con los puntos de abrigo de la ropa
    // que llevas en el centro. Sin Comfy's Climate no sale
    private void renderShirt(GuiGraphics graphics, float time) {
        if (!HudClimate.available()) {
            return;
        }
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(GRID_X + SHIRT_CX, EQUIP_Y + 9.0f, 0.0f);
        pose.scale(SHIRT_SCALE, SHIRT_SCALE, 1.0f);
        pose.translate(-16.0f, -15.0f, 0.0f);
        Orbs.blit(graphics, ICON_WARMTH, 0, 0, 32, 30);
        Orbs.number(graphics, font, String.valueOf(HudClimate.warmthPoints()), 16.0f, 16.5f, 0.9f, 0xEBF4EEDC);
        pose.popPose();
    }

    private boolean inShirt(double mouseX, double mouseY) {
        return HudClimate.available() && inPanelRect(mouseX, mouseY, GRID_X + SHIRT_CX - 14.0f, EQUIP_Y + 9.0f - 13.0f, 28.0f, 26.0f);
    }

    // Resplandor, pedestal con runas que laten, flechas para girar y el personaje
    private void renderCharacterArea(GuiGraphics graphics, float time, int mouseX, int mouseY) {
        Player player = minecraft.player;
        if (player == null) {
            return;
        }
        float glowIn = progress(time, 0.05f, GLOW_IN);
        float pulse = 0.5f + 0.5f * Mth.sin(time * 2.2f);
        PoseStack pose = graphics.pose();

        // Luz suave detrás del cuerpo
        float chestY = feetY - modelScale * 0.95f;
        float back = modelScale * 2.6f;
        RenderSystem.setShaderColor(1.0f, 0.85f, 0.55f, 0.14f * glowIn);
        blitScaled(graphics, GLOW, feetX - back / 2.0f, chestY - back / 2.0f, back, back, 128, 128);
        // Resplandor verde suave bajo el tocón (aplastado, como luz entre la hierba)
        float gw = pedestalWidth * 1.35f;
        float gh = pedestalWidth * 0.55f;
        RenderSystem.setShaderColor(0.55f, 0.95f, 0.4f, (0.14f + 0.08f * pulse) * glowIn);
        blitScaled(graphics, GLOW, feetX - gw / 2.0f, feetY - gh / 2.0f, gw, gh, 128, 128);
        // El pedestal (su cara de arriba tiene el centro a 14 de 34 píxeles de alto)
        float ph = pedestalWidth * 34.0f / 112.0f;
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, glowIn);
        blitScaled(graphics, PEDESTAL, feetX - pedestalWidth / 2.0f, feetY - ph * 14.0f / 34.0f, pedestalWidth, ph, 112, 34);
        // Flechas < > a los lados del pedestal
        int gold = 0xE9C46A;
        int left = inLeftArrow(mouseX, mouseY) ? 0xFFFFFFFF : (Mth.floor(255 * glowIn) << 24) | gold;
        int right = inRightArrow(mouseX, mouseY) ? 0xFFFFFFFF : (Mth.floor(255 * glowIn) << 24) | gold;
        if (glowIn > 0.05f) {
            graphics.drawCenteredString(font, "<", Math.round(feetX - pedestalWidth / 2.0f - 10.0f), Math.round(feetY - 4.0f), left);
            graphics.drawCenteredString(font, ">", Math.round(feetX + pedestalWidth / 2.0f + 10.0f), Math.round(feetY - 4.0f), right);
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        // El personaje: gira con "spin" y la cabeza sigue al cursor, como el del inventario normal
        float headY = feetY - modelScale * 1.62f;
        float lookX = (float) Math.atan((feetX - mouseX) / 40.0f);
        float lookY = (float) Math.atan((headY - mouseY) / 40.0f);
        pose.pushPose();
        // Un poco por delante del pedestal para que los pies queden encima. De pie aunque estés nadando o agachado
        pose.translate(0.0f, 0.0f, 20.0f);
        Portrait.render(graphics, player, feetX, feetY, modelScale, spin + lookX * 20.0f, lookX * 20.0f, -lookY * 20.0f, true);
        pose.popPose();
    }

    // Dibuja una textura entera estirada a un tamaño con decimales
    private static void blitScaled(GuiGraphics graphics, ResourceLocation texture, float x, float y, float w, float h, int texW, int texH) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0f);
        pose.scale(w / texW, h / texH, 1.0f);
        graphics.blit(texture, 0, 0, 0.0f, 0.0f, texW, texH, texW, texH);
        pose.popPose();
    }

    // El corazón de vida, en la columna izquierda entre la armadura y la mano izquierda: se llena de abajo arriba según la
    // vida; por debajo de la mitad late, con poca vida se agrieta y casi sin vida tiembla
    private void renderHeart(GuiGraphics graphics, float time) {
        Player player = minecraft.player;
        if (player == null) {
            return;
        }
        float fill = Mth.clamp(player.getHealth() / Math.max(1.0f, player.getMaxHealth()), 0.0f, 1.0f);
        float size = HEART_SIZE;
        float danger = Mth.clamp(1.0f - fill / 0.5f, 0.0f, 1.0f);
        if (danger > 0.0f) {
            float period = 1.1f - 0.6f * danger;
            float phase = (time % period) / period;
            float beat = bump(phase, 0.0f, 0.14f) + 0.6f * bump(phase, 0.2f, 0.14f);
            size *= 1.0f + beat * (0.05f + 0.12f * danger);
        }
        float shakeX = 0.0f;
        float shakeY = 0.0f;
        if (fill < 0.3f) {
            float amount = 0.3f + 0.7f * (1.0f - fill / 0.3f);
            shakeX = Mth.sin(time * 47.0f) * amount;
            shakeY = Mth.sin(time * 31.0f + 1.0f) * amount * 0.6f;
        }
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(GRID_X + 104.0f + shakeX, EQUIP_Y + 9.0f + shakeY, 0.0f);
        pose.scale(size, size, 1.0f);
        pose.translate(-HEART_W / 2.0f, -HEART_H / 2.0f, 0.0f);
        graphics.blit(HEART_EMPTY, 0, 0, 0.0f, 0.0f, HEART_W, HEART_H, HEART_W, HEART_H);
        if (fill > 0.0f) {
            int fillTop = fill >= 1.0f ? 0 : Math.min(Math.round(Mth.lerp(fill, HEART_BOTTOM, HEART_TOP)), (int) HEART_BOTTOM - 1);
            graphics.blit(HEART_FULL, 0, fillTop, 0.0f, fillTop, HEART_W, HEART_H - fillTop, HEART_W, HEART_H);
        }
        if (fill < 0.35f) {
            graphics.blit(HEART_CRACKS, 0, 0, 0.0f, 0.0f, HEART_W, HEART_H, HEART_W, HEART_H);
        }
        pose.popPose();
    }

    private static float bump(float phase, float start, float length) {
        if (phase < start || phase > start + length) {
            return 0.0f;
        }
        return Mth.sin((phase - start) / length * Mth.PI);
    }

    // Los huecos, objetos y brillos ya se dibujan en el panel: ni los cuadraditos de siempre ni su resaltado
    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
    }

    @Override
    protected void renderSlotHighlight(GuiGraphics graphics, Slot slot, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }
}
