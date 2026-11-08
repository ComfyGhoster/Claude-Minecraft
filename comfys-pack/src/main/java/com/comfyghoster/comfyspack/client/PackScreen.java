package com.comfyghoster.comfyspack.client;

import java.util.IdentityHashMap;
import java.util.Map;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyspack.ComfysPack;
import com.comfyghoster.comfyspack.Config;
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
import net.minecraft.world.inventory.RecipeBookType;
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
public class PackScreen extends AbstractContainerScreen<InventoryMenu> {
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, path);
    }

    private static final ResourceLocation PANEL = id("panel");
    private static final ResourceLocation CREST = id("crest");
    private static final ResourceLocation SLOT = id("slot");
    private static final ResourceLocation SLOT_HOTBAR = id("slot_hotbar");
    private static final ResourceLocation SLOT_RESULT = id("slot_result");
    private static final ResourceLocation SLOT_HOVER = id("slot_hover");
    private static final ResourceLocation DIVIDER = id("divider");
    private static final ResourceLocation ARROW = id("arrow");
    private static final ResourceLocation PEDESTAL = id("textures/gui/pedestal.png");
    private static final ResourceLocation GLOW = id("textures/gui/glow.png");
    private static final ResourceLocation CURIOS_ICON = id("textures/gui/curios_icon.png");
    private static final ResourceLocation HEART_FULL = id("textures/gui/heart_full.png");
    private static final ResourceLocation HEART_EMPTY = id("textures/gui/heart_empty.png");
    private static final ResourceLocation HEART_CRACKS = id("textures/gui/heart_cracks.png");
    private static final SoundEvent OPEN_SOUND = SoundEvent.createVariableRangeEvent(id("pack.open"));
    private static final SoundEvent UNFOLD_SOUND = SoundEvent.createVariableRangeEvent(id("pack.unfold"));

    // --- Distribución del panel (unidades de panel) ---
    private static final int PAD = 14;                 // margen interior (el marco dorado mide 16 con las volutas)
    private static final int PITCH = 20;               // distancia entre huecos (18 de hueco + 2 de separación)
    private static final int LEFT_X = PAD;             // columna izquierda: armadura 2x2, corazón y mano izquierda
    private static final int GRID_X = LEFT_X + 40 + 14; // mochila 9x3 y barra rápida
    private static final int RIGHT_X = GRID_X + 178 + 14; // crafteo 2x2, flecha, resultado y libro
    private static final int HOTBAR_Y = PAD + 66;
    private static final int DIVIDER_Y = PAD + 59;
    private static final int PANEL_W = RIGHT_X + 62 + PAD;
    private static final int PANEL_H = PAD + 84 + PAD;
    private static final int BOOK_X = RIGHT_X + 44;
    private static final int RESULT_X = RIGHT_X + 6;
    private static final int RESULT_Y = PAD + 56;
    private static final int HEART_W = 48;
    private static final int HEART_H = 44;
    private static final float HEART_SIZE = 0.45f;     // el corazón de la textura (48x44) se dibuja a menos de la mitad
    private static final float HEART_TOP = 5.0f;
    private static final float HEART_BOTTOM = 40.0f;

    // Animación al abrir (segundos)
    private static final float PANEL_IN = 0.22f;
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

    // Panel en pantalla: esquina y escala (píxeles de GUI por unidad de panel)
    private float panelX;
    private float panelY;
    private float scale;
    // Personaje: dónde tiene los pies (centro del pedestal), su tamaño y el ancho del pedestal
    private float feetX;
    private float feetY;
    private float modelScale;
    private float pedestalWidth;
    // Giro del personaje (grados): el actual se acerca suavemente al objetivo
    private float spin;
    private float spinTarget;
    private boolean dragging;
    private long lastFrame = Util.getMillis();

    public PackScreen(Player player) {
        super(player.inventoryMenu, player.getInventory(), Component.translatable("comfyspack.title"));
    }

    @Override
    protected void init() {
        // La "imagen" del menú es toda la pantalla (leftPos/topPos = 0: todo va en coordenadas de pantalla)
        imageWidth = width;
        imageHeight = height;
        super.init();
        float size = Config.PANEL_SIZE.get().floatValue();
        scale = Math.min(width * 0.74f / PANEL_W, height * 0.42f / PANEL_H) * size;
        // Que cada unidad de panel sea un número entero de píxeles de la ventana: así el pixel art se ve nítido. Se redondea al
        // más cercano y solo se baja si así no cabe
        double guiScale = minecraft.getWindow().getGuiScale();
        float rounded = (float) (Math.max(1.0, Math.round(scale * guiScale)) / guiScale);
        if (PANEL_W * rounded > width * 0.97f || PANEL_H * rounded > height * 0.56f) {
            rounded = (float) (Math.max(1.0, Math.floor(scale * guiScale)) / guiScale);
        }
        scale = rounded;
        panelX = (width - PANEL_W * scale) / 2.0f;
        panelY = height - PANEL_H * scale - 6.0f;
        // El personaje ocupa el espacio de encima del panel (dejando sitio para el emblema del panel)
        feetX = width / 2.0f;
        feetY = panelY - 16.0f * scale;
        modelScale = Math.max(16.0f, (feetY - 10.0f) * 0.86f / 1.9f);
        pedestalWidth = modelScale * 1.5f;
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
            if (i >= 9 && i <= 35) {
                spot = new Spot(GRID_X + (i - 9) % 9 * PITCH, PAD + (i - 9) / 9 * PITCH, Kind.NORMAL);
            } else if (i >= 36 && i <= 44) {
                spot = new Spot(GRID_X + (i - 36) * PITCH, HOTBAR_Y, Kind.HOTBAR);
            } else if (i >= 5 && i <= 8) {
                spot = new Spot(LEFT_X + (i - 5) % 2 * PITCH, PAD + (i - 5) / 2 * PITCH, Kind.NORMAL);
            } else if (i == 45) {
                spot = new Spot(LEFT_X + 11, HOTBAR_Y, Kind.NORMAL);
            } else if (i >= 1 && i <= 4) {
                spot = new Spot(RIGHT_X + (i - 1) % 2 * PITCH, PAD + (i - 1) / 2 * PITCH, Kind.NORMAL);
            } else if (i == 0) {
                spot = new Spot(RESULT_X, RESULT_Y, Kind.RESULT);
            } else {
                // (con el botón de accesorios, que ocupa el primer sitio bajo el libro, quedan dos filas libres en vez de tres)
                spot = new Spot(BOOK_X, PAD + PITCH * (curiosAvailable ? 2 : 1) + Math.min(extra, curiosAvailable ? 1 : 2) * PITCH,
                        Kind.NORMAL);
                extra++;
            }
            spots.put(slot, spot);
            spotsByVanillaPosition.put(key(slot.x, slot.y), spot);
        }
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

    private boolean inBook(double mouseX, double mouseY) {
        return inPanelRect(mouseX, mouseY, BOOK_X, PAD, 18, 18);
    }

    // El botón de accesorios (Curios): un hueco con un anillo, justo bajo el libro de recetas
    private boolean inCuriosButton(double mouseX, double mouseY) {
        return curiosAvailable && inPanelRect(mouseX, mouseY, BOOK_X, PAD + PITCH, 18, 18);
    }

    // La gema turquesa del emblema dorado (en el borde de arriba del panel, justo bajo el personaje): abre el inventario de siempre
    private boolean inGem(double mouseX, double mouseY) {
        return inPanelRect(mouseX, mouseY, PANEL_W / 2.0f - 9.0f, -8.0f, 18.0f, 16.0f);
    }

    // ¿Se está en modo creativo? (entonces el inventario "de siempre" es el creativo, con sus pestañas de bloques)
    private boolean creative() {
        return minecraft.gameMode != null && minecraft.gameMode.hasInfiniteItems();
    }

    // Clic fuera del panel y del personaje = tirar lo que se lleva en el ratón (como fuera del inventario normal)
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        boolean inPanel = mouseX >= panelX && mouseX < sx(PANEL_W) && mouseY >= panelY - 10.0f * scale && mouseY < sy(PANEL_H);
        return !inPanel && !inCharacter(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (inLeftArrow(mouseX, mouseY) || inRightArrow(mouseX, mouseY)) {
                spinTarget += inLeftArrow(mouseX, mouseY) ? -45.0f : 45.0f;
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, 0.4f));
                return true;
            }
            if (inBook(mouseX, mouseY)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0f, 1.0f));
                openRecipeBook();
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
        return super.mouseReleased(mouseX, mouseY, button);
    }

    // El libro de recetas es el del inventario de siempre: se abre ese inventario con el libro ya desplegado
    private void openRecipeBook() {
        if (minecraft.player != null) {
            minecraft.player.getRecipeBook().setOpen(RecipeBookType.CRAFTING, true);
        }
        InventoryReplacer.skipNext();
        minecraft.setScreen(new InventoryScreen(minecraft.player));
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
        super.render(graphics, mouseX, mouseY, partialTick);
        if (inBook(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("comfyspack.recipe_book"), mouseX, mouseY);
        } else if (inCuriosButton(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("comfyspack.curios"), mouseX, mouseY);
        } else if (inGem(mouseX, mouseY) && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable(creative() ? "comfyspack.creative_inventory" : "comfyspack.classic_inventory"),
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

        renderCharacterArea(graphics, time, mouseX, mouseY);

        float shown = progress(time, 0.0f, PANEL_IN);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        // El panel sube un poco y aparece al abrir
        pose.translate(panelX, panelY + (1.0f - shown) * 12.0f * scale, 0.0f);
        pose.scale(scale, scale, 1.0f);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, shown);
        graphics.blitSprite(PANEL, 0, 0, PANEL_W, PANEL_H);
        graphics.blitSprite(CREST, PANEL_W / 2 - 36, -9, 72, 18);
        graphics.blitSprite(DIVIDER, GRID_X, DIVIDER_Y, 178, 5);
        graphics.blitSprite(ARROW, RIGHT_X + 15, PAD + 43, 9, 9);
        boolean carrying = !menu.getCarried().isEmpty();
        for (Map.Entry<Slot, Spot> entry : spots.entrySet()) {
            Slot slot = entry.getKey();
            Spot spot = entry.getValue();
            if (!slot.isActive()) {
                continue;
            }
            graphics.blitSprite(spot.kind() == Kind.HOTBAR ? SLOT_HOTBAR : spot.kind() == Kind.RESULT ? SLOT_RESULT : SLOT,
                    spot.u(), spot.v(), spot.size(), spot.size());
            if (slot.getItem().isEmpty()) {
                renderGhostIcon(graphics, slot, spot, shown);
            }
        }
        // El libro de recetas, en su propio hueco
        graphics.blitSprite(SLOT, BOOK_X, PAD, 18, 18);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        renderHeart(graphics, time);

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
                if (slot.isActive() && !stack.isEmpty()) {
                    Spot spot = entry.getValue();
                    int o = spot.itemOffset();
                    graphics.renderItem(stack, spot.u() + o, spot.v() + o, slot.index);
                    graphics.renderItemDecorations(font, stack, spot.u() + o, spot.v() + o);
                }
            }
            graphics.renderFakeItem(new ItemStack(Items.KNOWLEDGE_BOOK), BOOK_X + 1, PAD + 1);
            if (inBook(mouseX, mouseY) && !carrying) {
                graphics.blitSprite(SLOT_HOVER, BOOK_X, PAD, 18, 18);
            }
            if (curiosAvailable) {
                graphics.blitSprite(SLOT, BOOK_X, PAD + PITCH, 18, 18);
                graphics.blit(CURIOS_ICON, BOOK_X + 1, PAD + PITCH + 1, 0.0f, 0.0f, 16, 16, 16, 16);
                if (inCuriosButton(mouseX, mouseY)) {
                    graphics.blitSprite(SLOT_HOVER, BOOK_X, PAD + PITCH, 18, 18);
                }
            }
        }
        pose.popPose();
        // La gema del emblema brilla al pasar el ratón por encima (es un botón)
        if (shown > 0.5f && !carrying && inGem(mouseX, mouseY)) {
            float r = scale * 11.0f;
            RenderSystem.setShaderColor(0.4f, 1.0f, 0.9f, 0.6f);
            blitScaled(graphics, GLOW, sx(PANEL_W / 2.0f) - r, sy(0.0f) - r, r * 2.0f, r * 2.0f, 128, 128);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
    }

    // Los huecos vacíos de armadura y de la mano izquierda muestran su silueta (casco, peto, escudo...), en turquesa
    private void renderGhostIcon(GuiGraphics graphics, Slot slot, Spot spot, float alpha) {
        Pair<ResourceLocation, ResourceLocation> icon = slot.getNoItemIcon();
        if (icon == null) {
            return;
        }
        TextureAtlasSprite sprite = minecraft.getTextureAtlas(icon.getFirst()).apply(icon.getSecond());
        int o = spot.itemOffset();
        graphics.blit(spot.u() + o, spot.v() + o, 0, 16, 16, sprite, 0.45f, 0.9f, 0.85f, 0.75f * alpha);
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
        RenderSystem.setShaderColor(0.55f, 0.7f, 1.0f, 0.16f * glowIn);
        blitScaled(graphics, GLOW, feetX - back / 2.0f, chestY - back / 2.0f, back, back, 128, 128);
        // Resplandor turquesa del pedestal (aplastado, como la luz de las runas sobre el suelo)
        float gw = pedestalWidth * 1.35f;
        float gh = pedestalWidth * 0.55f;
        RenderSystem.setShaderColor(0.35f, 0.95f, 0.88f, (0.22f + 0.12f * pulse) * glowIn);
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
        pose.translate(LEFT_X + 19.0f + shakeX, PAD + 52.0f + shakeY, 0.0f);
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
