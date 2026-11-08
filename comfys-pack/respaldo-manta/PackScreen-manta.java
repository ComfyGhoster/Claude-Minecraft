package com.comfyghoster.comfyspack.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfyspack.ComfysPack;
import com.comfyghoster.comfyspack.Config;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

// El inventario estilo The Forest: una manta de cuero (como el saco de Minecraft) que ocupa casi toda la pantalla, vista
// casi desde arriba, con una mantita clara en el centro para craftear, los objetos tumbados en 3D alrededor, el personaje
// sentado en una esquina y un corazón con la vida abajo en el centro.
// Por dentro es el inventario de Minecraft de siempre (el mismo "menú" InventoryMenu, con toda su lógica de coger, soltar,
// repartir, mayúsculas+clic...): el servidor no nota ninguna diferencia. Lo único que cambia es cómo se dibuja:
// - en vez de cuadraditos grises, una escena inclinada (no se mueve la cámara del juego: es un dibujo dentro del menú)
// - cada hueco tiene su sitio en la manta; cuando Minecraft pregunta "¿está el ratón sobre este hueco?" (isHovering),
//   contestamos mirando ese sitio en vez del cuadradito de siempre
//
// Medidas: todo lo de la manta va en "píxeles de la textura" (la manta mide 480x270). El centro de la manta es (0, 0); "u"
// crece hacia la derecha, "v" hacia el borde de cerca (el de abajo en pantalla) y "z" hacia arriba, saliendo de la manta.
// Luego se escala e inclina para dibujarlo
public class PackScreen extends AbstractContainerScreen<InventoryMenu> {
    private static final ResourceLocation BLANKET = ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "textures/gui/blanket.png");
    private static final ResourceLocation MAT = ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "textures/gui/mat.png");
    private static final ResourceLocation HEART_FULL = ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "textures/gui/heart_full.png");
    private static final ResourceLocation HEART_EMPTY = ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "textures/gui/heart_empty.png");
    private static final ResourceLocation HEART_CRACKS = ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "textures/gui/heart_cracks.png");
    // Al abrir: el saco vaciándose y el cuero de la manta desplegándose (sounds.json; se pueden cambiar por otros audios)
    private static final SoundEvent OPEN_SOUND = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "pack.open"));
    private static final SoundEvent UNFOLD_SOUND = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "pack.unfold"));
    private static final int BLANKET_WIDTH = 480;
    private static final int BLANKET_HEIGHT = 270;
    // Ancho del canto de cuero de la manta (en la textura), cuánto está levantado y el grosor de la manta
    private static final int RIM = 30;
    private static final int RIM_HEIGHT = 4;
    private static final int THICKNESS = 8;
    private static final int SHADOW_COLOR = 0x60000000;
    private static final int MAT_SIZE = 120;
    private static final float MAT_LIFT = 1.5f;
    // Separación entre sitios, tamaño de los objetos, cuánto se levanta el que tiene el ratón encima y tamaño del cuadrado
    // blanco que marca dónde caería lo que se lleva en el ratón (píxeles de la textura)
    private static final float SPACING = 40.0f;
    private static final float ITEM_SIZE = 31.0f;
    private static final float ITEM_LIFT = RIM_HEIGHT + 1.0f;
    private static final float HOVER_LIFT = 4.0f;
    private static final float DROP_MARK = 36.0f;
    // Desorden de los objetos alrededor (desplazamiento y giro máximos) y, más pequeño, el de los de la mantita
    private static final float JITTER = 4.0f;
    private static final float SPIN = 25.0f;
    private static final float MAT_JITTER = 1.5f;
    private static final float MAT_SPIN = 8.0f;
    // Cuadrado blanco poco opaco
    private static final int DROP_MARK_COLOR = 0x38FFFFFF;
    // Dónde se sienta el personaje: esquina de abajo a la derecha, un poco por encima de la manta para que no la atraviese
    private static final float CHARACTER_U = 200.0f;
    private static final float CHARACTER_V = 100.0f;
    private static final float CHARACTER_LIFT = 16.0f;
    // Altura de su cabeza sobre la cadera (píxeles de la manta), para que mire al cursor desde ahí
    private static final float CHARACTER_HEAD_HEIGHT = 30.0f;
    // Altura de dibujo de la escena (por delante del fondo difuminado), de los números de los montones y del corazón
    private static final float SCENE_Z = 100.0f;
    private static final float DECORATIONS_Z = 300.0f;
    private static final float HEART_Z = 350.0f;

    // Al abrir (segundos): la manta se despliega desde el centro, primero a lo ancho y luego a lo alto; después los
    // objetos aparecen desvaneciéndose, de dentro hacia fuera. Rápido a propósito
    private static final float FOLDED = 0.06f;
    private static final float OPEN_WIDE = 0.14f;
    private static final float OPEN_TALL_START = 0.08f;
    private static final float OPEN_TALL = 0.16f;
    private static final float ITEMS_START = 0.18f;
    private static final float ITEMS_SPREAD = 0.14f;
    private static final float ITEM_FADE = 0.12f;
    private static final float CHARACTER_START = 0.22f;
    private static final float HEART_START = 0.12f;
    private static final float FADE = 0.15f;

    // El corazón: tamaño de la textura, filas donde empieza y acaba la forma (para llenarlo según la vida), espacio que
    // se le deja abajo y cuándo empieza a latir (mitad de vida), a temblar y a verse agrietado
    private static final int HEART_WIDTH = 48;
    private static final int HEART_HEIGHT = 44;
    private static final float HEART_TOP = 5.0f;
    private static final float HEART_BOTTOM = 40.0f;
    private static final float HEART_ROOM = 30.0f;
    private static final float HEART_MARGIN = 4.0f;
    private static final float BEAT_BELOW = 0.5f;
    private static final float SHAKE_BELOW = 0.3f;
    private static final float CRACKS_BELOW = 0.35f;

    // El sitio de cada hueco en la manta, con un pequeño desorden propio (desplazamiento y giro) para que no parezca una
    // cuadrícula: siempre el mismo para el mismo hueco, así los objetos no "bailan"
    private record Spot(float u, float v, float jitterU, float jitterV, float spin, boolean onMat) {
        float itemU() {
            return u + jitterU;
        }

        float itemV() {
            return v + jitterV;
        }
    }

    private final Map<Slot, Spot> spots = new IdentityHashMap<>();
    // Cada hueco por su posición de siempre en el inventario de Minecraft (así se reconoce en isHovering)
    private final Map<Long, Spot> spotsByVanillaPosition = new HashMap<>();
    // Cuándo se abrió (para las animaciones de apertura)
    private final long openedAt = Util.getMillis();
    private boolean soundPlayed;
    // Escena en pantalla: centro, escala (píxeles de pantalla por píxel de textura) e inclinación
    private float centerX;
    private float centerY;
    private float scale;
    private float tilt;
    private float cos;

    public PackScreen(Player player) {
        super(player.inventoryMenu, player.getInventory(), Component.translatable("comfyspack.title"));
    }

    @Override
    protected void init() {
        // La "imagen" del menú es toda la pantalla (así leftPos/topPos valen 0 y todo va en coordenadas de pantalla)
        imageWidth = width;
        imageHeight = height;
        super.init();
        tilt = Config.TILT_DEGREES.get().floatValue();
        cos = (float) Math.cos(Math.toRadians(tilt));
        float size = Config.BLANKET_SIZE.get().floatValue();
        // Que la manta ocupe casi toda la pantalla, dejando abajo un hueco para el corazón (que pisa un poco el borde)
        float available = height - HEART_ROOM;
        scale = Math.min(width * 0.98f * size / BLANKET_WIDTH, available * 0.97f * size / (BLANKET_HEIGHT * cos));
        centerX = width / 2.0f;
        centerY = available / 2.0f + 4.0f;
        layout();
        // init también se llama al cambiar el tamaño de la ventana: el sonido, solo la primera vez
        if (!soundPlayed) {
            soundPlayed = true;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(OPEN_SOUND, 1.0f, 0.8f));
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(UNFOLD_SOUND, 1.15f, 0.5f));
        }
        // Por si algo no se lleva bien con la manta: el inventario de siempre a un clic
        addRenderableWidget(Button.builder(Component.translatable("comfyspack.classic"), button -> openClassic())
                .bounds(width - 112, 6, 106, 20).build());
    }

    // Dónde va cada hueco, alrededor de la mantita del centro (que ocupa de -60 a 60). Números de hueco del inventario de
    // Minecraft: 0 = resultado del crafteo, 1-4 = crafteo 2x2, 5-8 = armadura (casco a botas), 9-35 = mochila,
    // 36-44 = barra rápida, 45 = mano izquierda
    private void layout() {
        spots.clear();
        spotsByVanillaPosition.clear();
        // Sitios libres para lo que otros mods añadan al inventario (la esquina de abajo a la derecha es del personaje)
        float[][] extras = { { -80, -54 }, { 80, -54 }, { -80, 54 }, { 80, 54 }, { 200, -54 }, { 200, -18 }, { 200, 18 },
                { -80, -18 }, { 80, -18 }, { -80, 18 }, { 80, 18 } };
        int extra = 0;
        for (Slot slot : menu.slots) {
            int index = slot.index;
            float u;
            float v;
            boolean onMat = false;
            if (index >= 36 && index <= 44) {
                // La barra rápida: el borde más cercano al jugador
                u = -160.0f + (index - 36) * SPACING;
                v = 90.0f;
            } else if (index >= 9 && index <= 19) {
                // La mochila, 1/3: la fila del fondo, de punta a punta
                u = -200.0f + (index - 9) * SPACING;
                v = -90.0f;
            } else if (index >= 20 && index <= 27) {
                // 2/3: dos columnas a la izquierda de la mantita
                int k = index - 20;
                u = -160.0f + (k % 2) * SPACING;
                v = -54.0f + (k / 2) * 36.0f;
            } else if (index >= 28 && index <= 35) {
                // 3/3: dos columnas a la derecha de la mantita
                int k = index - 28;
                u = 120.0f + (k % 2) * SPACING;
                v = -54.0f + (k / 2) * 36.0f;
            } else if (index >= 5 && index <= 8) {
                // La armadura, de arriba abajo junto al borde izquierdo
                u = -200.0f;
                v = -54.0f + (index - 5) * 36.0f;
            } else if (index == 45) {
                u = -200.0f;
                v = 90.0f;
            } else if (index >= 1 && index <= 4) {
                // Crafteo 2x2 sobre la mantita, con el resultado debajo
                u = -22.0f + ((index - 1) % 2) * 44.0f;
                v = -30.0f + ((index - 1) / 2) * 36.0f;
                onMat = true;
            } else if (index == 0) {
                u = 0.0f;
                v = 38.0f;
                onMat = true;
            } else {
                float[] place = extras[Math.min(extra, extras.length - 1)];
                u = place[0];
                v = place[1];
                extra++;
            }
            // Desorden fijo por hueco (en la mantita, menos: ahí se colocan con cuidado)
            float jitter = onMat ? MAT_JITTER : JITTER;
            float spin = onMat ? MAT_SPIN : SPIN;
            float jitterU = (((index * 37) % 9) - 4) / 4.0f * jitter;
            float jitterV = (((index * 53) % 9) - 4) / 4.0f * jitter;
            float turn = (((index * 71) % 51) - 25) / 25.0f * spin;
            Spot spot = new Spot(u, v, jitterU, jitterV, turn, onMat);
            spots.put(slot, spot);
            spotsByVanillaPosition.put(key(slot.x, slot.y), spot);
        }
    }

    private static long key(int x, int y) {
        return ((long) x << 32) | (y & 0xFFFFFFFFL);
    }

    private float screenX(float u) {
        return centerX + u * scale;
    }

    // Dónde cae en pantalla un punto de la manta (a ras de manta)
    private float screenY(float v) {
        return centerY + v * scale * cos;
    }

    // Segundos desde que se abrió
    private float time() {
        return (Util.getMillis() - openedAt) / 1000.0f;
    }

    // De 0 a 1 entre "start" y "start + length" (segundos), frenando al final
    private static float progress(float time, float start, float length) {
        float t = Mth.clamp((time - start) / length, 0.0f, 1.0f);
        float rest = 1.0f - t;
        return 1.0f - rest * rest * rest;
    }

    // Cuándo aparece cada objeto: los del centro primero
    private static float appear(Spot spot, float time) {
        float distance = Math.min(1.0f, (float) Math.sqrt(spot.u() * spot.u() + spot.v() * spot.v()) / 230.0f);
        return progress(time, ITEMS_START + distance * ITEMS_SPREAD, ITEM_FADE);
    }

    // "¿Está el ratón sobre este hueco?": Minecraft lo pregunta con la posición de siempre del hueco; nosotros miramos su
    // sitio en la manta (un rectángulo achatado por la inclinación)
    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        Spot spot = width == 16 && height == 16 ? spotsByVanillaPosition.get(key(x, y)) : null;
        if (spot == null) {
            return super.isHovering(x, y, width, height, mouseX, mouseY);
        }
        float halfU = (spot.onMat() ? 22.0f : SPACING / 2.0f) * scale;
        float halfV = 18.0f * scale * cos;
        return Math.abs(mouseX - screenX(spot.u())) <= halfU && Math.abs(mouseY - screenY(spot.v())) <= halfV;
    }

    // Clic fuera de la manta = tirar lo que se lleva en el ratón (como hacer clic fuera del inventario normal)
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        return mouseX < screenX(-BLANKET_WIDTH / 2.0f) || mouseX > screenX(BLANKET_WIDTH / 2.0f)
                || mouseY < screenY(-BLANKET_HEIGHT / 2.0f) || mouseY > screenY(BLANKET_HEIGHT / 2.0f);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderHeart(graphics, time());
        renderTooltip(graphics, mouseX, mouseY);
    }

    // El fondo de Minecraft (el mundo difuminado) ya está dibujado: aquí va la escena de la manta
    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        float time = time();
        PoseStack pose = graphics.pose();
        pose.pushPose();
        // A partir de aquí: el origen es el centro de la manta, 1 unidad = 1 píxel de la textura, y el plano de la manta
        // está inclinado hacia atrás. El eje Z sale de la manta hacia arriba (y se ve un poco hacia arriba en pantalla)
        pose.translate(centerX, centerY, SCENE_Z);
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        pose.scale(scale, scale, scale);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // La manta, desplegándose desde el centro
        pose.pushPose();
        pose.scale(Mth.lerp(progress(time, 0.0f, OPEN_WIDE), FOLDED, 1.0f),
                Mth.lerp(progress(time, OPEN_TALL_START, OPEN_TALL), FOLDED, 1.0f), 1.0f);
        renderBlanket(graphics, Math.min(1.0f, time / 0.05f));
        pose.popPose();

        // El personaje, sentado en la esquina. Se pone "de pie" respecto a la pantalla (deshaciendo la inclinación)
        float characterAlpha = progress(time, CHARACTER_START, FADE);
        if (characterAlpha > 0.0f && minecraft.player != null) {
            // Mira al cursor como el muñeco del inventario normal: dónde queda su cabeza en pantalla (por encima de la
            // cadera) y hacia dónde está el ratón desde ella
            float headX = screenX(CHARACTER_U);
            float headY = screenY(CHARACTER_V) - (CHARACTER_LIFT * (float) Math.sin(Math.toRadians(tilt)) + CHARACTER_HEAD_HEIGHT) * scale;
            float lookX = (float) Math.atan((headX - mouseX) / 40.0f);
            float lookY = (float) Math.atan((headY - mouseY) / 40.0f);
            pose.pushPose();
            pose.translate(CHARACTER_U, CHARACTER_V, CHARACTER_LIFT);
            pose.mulPose(Axis.XP.rotationDegrees(-tilt));
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, characterAlpha);
            SittingPlayer.render(graphics, minecraft.player, lookX, lookY);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            pose.popPose();
        }

        // Sin cuadrícula: solo, al llevar algo en el ratón, un cuadrado blanco poco opaco donde caería
        boolean carrying = !menu.getCarried().isEmpty();
        if (carrying && hoveredSlot != null && spots.containsKey(hoveredSlot)) {
            Spot spot = spots.get(hoveredSlot);
            pose.pushPose();
            pose.translate(spot.u(), spot.v(), (spot.onMat() ? MAT_LIFT : 0.0f) + 0.1f);
            int half = Math.round(DROP_MARK / 2.0f);
            graphics.fill(-half, -half, half, half, DROP_MARK_COLOR);
            pose.popPose();
        }

        // Objetos, de atrás hacia delante (los de cerca tapan a los de lejos)
        List<Slot> order = new ArrayList<>(spots.keySet());
        order.sort(Comparator.comparingDouble(slot -> spots.get(slot).v()));
        for (Slot slot : order) {
            ItemStack stack = slot.getItem();
            if (slot.isActive() && !stack.isEmpty()) {
                // Sin nada en el ratón, el objeto que se señala se levanta un poco
                Spot spot = spots.get(slot);
                renderStack(graphics, stack, spot, !carrying && slot == hoveredSlot, slot.index, appear(spot, time));
            }
        }
        pose.popPose();

        // Números de los montones y barras de durabilidad, en plano y por encima de todo (cuando su objeto ya está)
        pose.pushPose();
        pose.translate(0.0f, 0.0f, DECORATIONS_Z);
        for (Slot slot : order) {
            ItemStack stack = slot.getItem();
            Spot spot = spots.get(slot);
            if (slot.isActive() && !stack.isEmpty() && appear(spot, time) >= 1.0f) {
                int x = Math.round(screenX(spot.itemU()) - 8.0f + ITEM_SIZE * scale * 0.25f);
                int y = Math.round(screenY(spot.itemV()) - 8.0f + ITEM_SIZE * scale * cos * 0.25f);
                graphics.renderItemDecorations(font, stack, x, y);
            }
        }
        pose.popPose();
    }

    // La manta con volumen: el canto de cuero va levantado RIM_HEIGHT sobre la tela del centro, la manta tiene grosor
    // (se ve en el borde de cerca) y hace sombra debajo. La mantita de crafteo va encima, también con su sombra
    private void renderBlanket(GuiGraphics graphics, float alpha) {
        PoseStack pose = graphics.pose();
        int left = -BLANKET_WIDTH / 2;
        int top = -BLANKET_HEIGHT / 2;
        int innerWidth = BLANKET_WIDTH - 2 * RIM;
        int innerHeight = BLANKET_HEIGHT - 2 * RIM;

        // Sombra en el suelo, asomando por la derecha y por abajo
        pose.pushPose();
        pose.translate(0.0f, 0.0f, -THICKNESS - 0.5f);
        graphics.fill(left - 2, top + 3, -left + 6, -top + 9, Mth.floor((SHADOW_COLOR >>> 24) * alpha) << 24);
        pose.popPose();

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);
        // La tela del centro, a ras
        blitBlanket(graphics, left + RIM, top + RIM, innerWidth, innerHeight);
        // El canto, levantado
        pose.pushPose();
        pose.translate(0.0f, 0.0f, RIM_HEIGHT);
        blitBlanket(graphics, left, top, BLANKET_WIDTH, RIM);
        blitBlanket(graphics, left, -top - RIM, BLANKET_WIDTH, RIM);
        blitBlanket(graphics, left, top + RIM, RIM, innerHeight);
        blitBlanket(graphics, -left - RIM, top + RIM, RIM, innerHeight);
        pose.popPose();

        // Las caras "de pie" que se ven desde aquí (giradas para que la textura baje por ellas):
        // la pared de dentro del canto del fondo, en sombra...
        RenderSystem.setShaderColor(0.62f, 0.62f, 0.62f, alpha);
        pose.pushPose();
        pose.translate(0.0f, top + RIM, RIM_HEIGHT);
        pose.mulPose(Axis.XP.rotationDegrees(-90.0f));
        graphics.blit(BLANKET, left + RIM, 0, RIM, RIM - RIM_HEIGHT, innerWidth, RIM_HEIGHT, BLANKET_WIDTH, BLANKET_HEIGHT);
        pose.popPose();
        // ...y el grosor de la manta en el borde de cerca
        RenderSystem.setShaderColor(0.5f, 0.5f, 0.5f, alpha);
        pose.pushPose();
        pose.translate(0.0f, -top, RIM_HEIGHT);
        pose.mulPose(Axis.XP.rotationDegrees(-90.0f));
        graphics.blit(BLANKET, left, 0, 0, BLANKET_HEIGHT - RIM_HEIGHT - THICKNESS, BLANKET_WIDTH, RIM_HEIGHT + THICKNESS,
                BLANKET_WIDTH, BLANKET_HEIGHT);
        pose.popPose();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        // La mantita: su sombra, ella misma y su borde de cerca
        int half = MAT_SIZE / 2;
        pose.pushPose();
        pose.translate(0.0f, 0.0f, 0.2f);
        graphics.fill(-half + 2, -half + 3, half + 3, half + 4, Mth.floor(0x48 * alpha) << 24);
        pose.popPose();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);
        pose.pushPose();
        pose.translate(0.0f, 0.0f, MAT_LIFT);
        graphics.blit(MAT, -half, -half, 0.0f, 0.0f, MAT_SIZE, MAT_SIZE, MAT_SIZE, MAT_SIZE);
        pose.popPose();
        RenderSystem.setShaderColor(0.55f, 0.55f, 0.55f, alpha);
        pose.pushPose();
        pose.translate(0.0f, half, MAT_LIFT);
        pose.mulPose(Axis.XP.rotationDegrees(-90.0f));
        pose.scale(1.0f, MAT_LIFT, 1.0f);
        graphics.blit(MAT, -half, 0, 0.0f, MAT_SIZE - 1, MAT_SIZE, 1, MAT_SIZE, MAT_SIZE);
        pose.popPose();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    // Un trozo de la manta en su sitio (la textura se corresponde 1:1 con las coordenadas de la manta)
    private void blitBlanket(GuiGraphics graphics, int u, int v, int width, int height) {
        graphics.blit(BLANKET, u, v, u + BLANKET_WIDTH / 2.0f, v + BLANKET_HEIGHT / 2.0f, width, height, BLANKET_WIDTH, BLANKET_HEIGHT);
    }

    // Un objeto tumbado sobre la manta. Los montones se ven como varias copias un poco apiladas (hasta 3).
    // "shown" (0 a 1) es cuánto ha aparecido: transparente, algo más pequeño y cayendo un poquito
    private void renderStack(GuiGraphics graphics, ItemStack stack, Spot spot, boolean lifted, int seed, float shown) {
        if (shown <= 0.0f) {
            return;
        }
        PoseStack pose = graphics.pose();
        ItemRenderer itemRenderer = minecraft.getItemRenderer();
        BakedModel model = itemRenderer.getModel(stack, minecraft.level, minecraft.player, seed);
        int copies = stack.getCount() >= 16 ? 3 : stack.getCount() >= 2 ? 2 : 1;
        float size = ITEM_SIZE * (lifted ? 1.1f : 1.0f) * (0.75f + 0.25f * shown);
        float base = ITEM_LIFT + (lifted ? HOVER_LIFT : 0.0f) + (1.0f - shown) * 6.0f;
        boolean flat = !model.usesBlockLight();
        // Mientras aparece: los bloques se dibujan normalmente sin transparencia, así que se cambian a su versión
        // transparente (misma textura de bloques), y todo se tiñe con la transparencia que toque
        MultiBufferSource buffers = graphics.bufferSource();
        if (shown < 1.0f) {
            MultiBufferSource normal = buffers;
            buffers = type -> normal.getBuffer(fadeable(type));
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, shown);
        }
        for (int copy = 0; copy < copies; copy++) {
            pose.pushPose();
            pose.translate(spot.itemU() + copy * 2.2f, spot.itemV() - copy * 1.6f, base + copy * 2.5f);
            pose.mulPose(Axis.ZP.rotationDegrees(spot.spin() + copy * 12.0f));
            // Igual que Minecraft al dibujar objetos en los menús: Y al revés porque en pantalla crece hacia abajo
            pose.scale(size, -size, size);
            if (flat) {
                Lighting.setupForFlatItems();
            }
            itemRenderer.render(stack, ItemDisplayContext.GUI, false, pose, buffers, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, model);
            graphics.flush();
            if (flat) {
                Lighting.setupFor3DItems();
            }
            pose.popPose();
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    private static RenderType fadeable(RenderType type) {
        if (type == Sheets.cutoutBlockSheet() || type == Sheets.solidBlockSheet()) {
            return Sheets.translucentCullBlockSheet();
        }
        return type;
    }

    // El corazón de vida, abajo en el centro: se llena de abajo arriba según la vida. Por debajo de la mitad late (cada vez
    // más rápido y más fuerte), con poca vida se agrieta y casi sin vida tiembla
    private void renderHeart(GuiGraphics graphics, float time) {
        float alpha = progress(time, HEART_START, FADE);
        Player player = minecraft.player;
        if (alpha <= 0.0f || player == null) {
            return;
        }
        float fill = Mth.clamp(player.getHealth() / Math.max(1.0f, player.getMaxHealth()), 0.0f, 1.0f);
        float size = 1.0f;
        float danger = Mth.clamp(1.0f - fill / BEAT_BELOW, 0.0f, 1.0f);
        if (danger > 0.0f) {
            // Dos golpes seguidos, "pum-pum", como un corazón de verdad
            float period = 1.1f - 0.6f * danger;
            float phase = (time % period) / period;
            float beat = bump(phase, 0.0f, 0.14f) + 0.6f * bump(phase, 0.2f, 0.14f);
            size += beat * (0.05f + 0.12f * danger);
        }
        float shakeX = 0.0f;
        float shakeY = 0.0f;
        float wobble = 0.0f;
        if (fill < SHAKE_BELOW) {
            float amount = 0.6f + 1.4f * (1.0f - fill / SHAKE_BELOW);
            shakeX = Mth.sin(time * 47.0f) * amount;
            shakeY = Mth.sin(time * 31.0f + 1.0f) * amount * 0.6f;
            wobble = Mth.sin(time * 23.0f) * 2.0f * amount;
        }

        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(width / 2.0f + shakeX, height - HEART_MARGIN - HEART_HEIGHT / 2.0f + shakeY, HEART_Z);
        pose.mulPose(Axis.ZP.rotationDegrees(wobble));
        pose.scale(size, size, 1.0f);
        pose.translate(-HEART_WIDTH / 2.0f, -HEART_HEIGHT / 2.0f, 0.0f);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, alpha);
        graphics.blit(HEART_EMPTY, 0, 0, 0.0f, 0.0f, HEART_WIDTH, HEART_HEIGHT, HEART_WIDTH, HEART_HEIGHT);
        if (fill > 0.0f) {
            // La parte llena, recortando la textura por arriba (con algo de vida siempre se ve al menos una fila)
            int fillTop = fill >= 1.0f ? 0 : Math.min(Math.round(Mth.lerp(fill, HEART_BOTTOM, HEART_TOP)), (int) HEART_BOTTOM - 1);
            graphics.blit(HEART_FULL, 0, fillTop, 0.0f, fillTop, HEART_WIDTH, HEART_HEIGHT - fillTop, HEART_WIDTH, HEART_HEIGHT);
        }
        if (fill < CRACKS_BELOW) {
            graphics.blit(HEART_CRACKS, 0, 0, 0.0f, 0.0f, HEART_WIDTH, HEART_HEIGHT, HEART_WIDTH, HEART_HEIGHT);
        }
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        pose.popPose();
    }

    // Un "golpe" suave: sube y baja entre start y start + length (fase de 0 a 1)
    private static float bump(float phase, float start, float length) {
        if (phase < start || phase > start + length) {
            return 0.0f;
        }
        return Mth.sin((phase - start) / length * Mth.PI);
    }

    // Los huecos ya se dibujan en la escena: ni el cuadradito de siempre ni su resaltado
    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
    }

    @Override
    protected void renderSlotHighlight(GuiGraphics graphics, Slot slot, int mouseX, int mouseY, float partialTick) {
    }

    // Sin los títulos de siempre ("Crafteo", "Inventario")
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    private void openClassic() {
        InventoryReplacer.skipNext();
        minecraft.setScreen(new InventoryScreen(minecraft.player));
    }
}
