package com.comfyghoster.comfyspack.client;

import java.lang.reflect.Method;
import java.util.Optional;

import com.comfyghoster.comfyspack.ComfysPack;
import com.comfyghoster.comfyspack.Config;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.food.FoodData;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// HUD de estado, arriba a la izquierda: tu personaje en un medallón dorado (de cintura para arriba) y a su lado las barras
// de vida (roja), hambre (verde) y maná (azul, si hay un mod de magia compatible: Iron's Spells 'n Spellbooks). Debajo del
// medallón, tu armadura. No toca la barra rápida.
// - El personaje: de pie y quieto (no nada, no salta, no anda), pero se ve cuando golpeas y gira la cabeza hacia donde miras
// - Vida: al recibir daño queda un "rastro" claro que se vacía poco a poco; cambia de color con veneno, wither o congelación;
//   la absorción (corazones dorados) se añade en dorado; con regeneración pasa un brillo; con poca vida late
// - Hambre: la saturación es la línea dorada de abajo; con el efecto de hambre se vuelve verde enfermizo
@EventBusSubscriber(modid = ComfysPack.MODID, value = Dist.CLIENT)
public final class StatusHud {
    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, name);
    }

    private static final ResourceLocation FRAME = sprite("portrait_frame");
    private static final ResourceLocation BAR_FRAME = sprite("bar_frame");
    private static final ResourceLocation HEALTH = sprite("bar_health");
    private static final ResourceLocation HUNGER = sprite("bar_hunger");
    private static final ResourceLocation MANA = sprite("bar_mana");
    private static final ResourceLocation ABSORB = sprite("bar_absorb");
    private static final ResourceLocation POISON = sprite("bar_poison");
    private static final ResourceLocation WITHER = sprite("bar_wither");
    private static final ResourceLocation FREEZE = sprite("bar_freeze");
    private static final ResourceLocation TRAIL = sprite("bar_trail");
    private static final ResourceLocation ARMOR = sprite("bar_armor");
    private static final ResourceLocation IRONS_MANA_LAYER = ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_overlay");

    // Esquina de arriba a la izquierda del retrato (se pone en cada fotograma: deja margen para las franjas de Comfy's Panorama y
    // un poco del borde izquierdo, ver HudMargin)
    private static int X = 4;
    private static int Y = 4;
    // La estrella y el retrato, 1,5 veces más grandes que antes (44): para ver bien la cara y las expresiones de Punchy Moves. La
    // textura de la estrella es de 44 px; K es cuánto se amplía todo lo demás (escala del personaje, dónde ponen los pies, el recorte)
    // 2026-11-05: 132 -> 110 (K 3 -> 2,5), pedido "reducirle unos 2 puntos a la escala"; para más pequeño, 88 = K 2
    private static final int FRAME_SIZE = 110;
    private static final float K = FRAME_SIZE / 44.0f;
    private static int BARS_X = X + FRAME_SIZE + 3;
    // Dónde se corta el personaje (de cintura para arriba): una línea dorada lo marca, sin estrella ni medallón
    // (TRIM: sin la estrella no hace falta el hueco de arriba: el personaje sube estos píxeles y la coronilla queda en Y+2 más o menos)
    private static final int TRIM = Math.round(10 * K / 1.5f);
    private static final int CUT = Math.round(34 * K) - TRIM;
    private static final int LINE_GOLD = 0xE9C873;
    // El personaje del retrato mira FIJO hacia la derecha (hacia las barras; al revés que en el menú principal): grados de giro del
    // cuerpo (0 = de frente, positivo = hacia su izquierda, que en pantalla es la derecha). El cuerpo no cambia de dirección: solo la cabeza
    // OJO: con +38 el usuario lo vio mirando a la IZQUIERDA (el comentario de Portrait.render sobre el signo estaba al revés), así que va con −38
    private static final float FACING_YAW = -38.0f;
    private static final int BAR_H = 7;
    private static final int FILL_H = 4;
    private static final int FILL_TEX_W = 160;
    // Píxeles de barra por punto (1 corazón = 2 puntos de vida = 6 px)
    private static final float PX_PER_HEALTH = 5.0f;
    private static final float PX_PER_FOOD = 5.0f;
    private static final float PX_PER_MANA = 1.0f;
    private static final int MIN_BAR = 50;
    private static final int MAX_BAR = 260;

    // Lo que se ve de la vida (sube suave al curarte) y el rastro del daño (espera medio segundo y luego baja)
    private static float shownHealth = -1.0f;
    private static float trailHealth = -1.0f;
    private static long trailHoldUntil;
    private static long lastFrame = Util.getMillis();
    // Borde derecho de lo dibujado (la barra de brújula se estrecha si no hay sitio)
    private static int rightEdge;

    private StatusHud() {
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, sprite("status"), StatusHud::render);
    }

    public static boolean visible() {
        Minecraft mc = Minecraft.getInstance();
        return Config.SHOW_STATUS_HUD.get() && mc.player != null && mc.gameMode != null && mc.gameMode.canHurtPlayer()
                && !mc.options.hideGui && !mc.getDebugOverlay().showDebugScreen();
    }

    public static int rightEdge() {
        return visible() ? rightEdge : 0;
    }

    // Lo que sustituye este HUD: la barra de maná de Iron's Spells (si se pide) y, opcionalmente, corazones/comida/armadura
    @SubscribeEvent
    static void hideReplaced(RenderGuiLayerEvent.Pre event) {
        if (!visible()) {
            return;
        }
        ResourceLocation name = event.getName();
        if (Config.REPLACE_MANA_BAR.get() && name.equals(IRONS_MANA_LAYER)) {
            event.setCanceled(true);
        } else if ((Config.HIDE_VANILLA_BARS.get() || Hotbar.active()) && (name.equals(VanillaGuiLayers.PLAYER_HEALTH)
                || name.equals(VanillaGuiLayers.FOOD_LEVEL) || name.equals(VanillaGuiLayers.ARMOR_LEVEL))) {
            event.setCanceled(true);
        }
    }

    private static void render(GuiGraphics g, DeltaTracker deltaTracker) {
        if (!visible()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        float time = (now % 100000L) / 1000.0f;
        RenderSystem.enableBlend();

        // Posición de este fotograma: con margen arriba (las franjas de Comfy's Panorama) y a la izquierda
        X = HudMargin.left();
        Y = HudMargin.top();
        BARS_X = X + FRAME_SIZE + 3;

        // --- Personaje (sin estrella: solo una línea dorada en el corte de cintura) ---
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot)
                - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot));
        float pitch = Mth.lerp(partial, player.xRotO, player.getXRot());
        // Recortado a la altura de las puntas de abajo de la estrella; la cabeza y los brazos pueden asomar
        // (a la altura de la cintura: del torso para arriba, sin piernas)
        g.enableScissor(0, 0, BARS_X + 4, Y + CUT);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(0.0f, 0.0f, 50.0f);
        // De cintura para arriba, girado hacia las barras (fijo, ver FACING_YAW)
        // El retrato te mira de frente (como en un espejo): el giro de la cabeza se invierte para que, en pantalla, gire
        // hacia el mismo lado que mueves el ratón
        // Escala 21·K: las piernas miden 15,75·K px, así con los pies en Y+50·K−TRIM la cintura queda en Y+CUT (donde se recorta)
        Portrait.render(g, player, X + FRAME_SIZE / 2.0f, Y + 50.0f * K - TRIM, 21.0f * K, FACING_YAW, -headYaw, pitch, true);
        pose.popPose();
        g.disableScissor();
        // La línea dorada del corte: más intensa en el centro y que se apaga hacia los lados; con una sombra fina debajo
        for (int i = 0; i < FRAME_SIZE; i++) {
            float edge = Math.min(i, FRAME_SIZE - 1 - i) / (FRAME_SIZE / 2.0f);
            int a = Math.max(0x10, Math.round(0xE0 * Mth.clamp(edge * 1.6f, 0.0f, 1.0f)));
            g.fill(X + i, Y + CUT, X + i + 1, Y + CUT + 1, (a << 24) | LINE_GOLD);
            g.fill(X + i, Y + CUT + 1, X + i + 1, Y + CUT + 2, ((a / 3) << 24) | 0x000000);
        }

        // --- Vida ---
        float max = Math.max(1.0f, player.getMaxHealth());
        float health = Mth.clamp(player.getHealth(), 0.0f, max);
        float absorption = player.getAbsorptionAmount();
        if (shownHealth < 0.0f) {
            shownHealth = health;
            trailHealth = health;
        }
        if (health < shownHealth) {
            // Daño: lo que se ve baja al instante y el rastro se queda donde estaba
            if (trailHealth < shownHealth) {
                trailHealth = shownHealth;
            }
            shownHealth = health;
            trailHoldUntil = now + 500;
        } else if (health > shownHealth) {
            shownHealth = Math.min(health, shownHealth + Math.max(0.5f, max * 0.6f) * dt);
        }
        if (now > trailHoldUntil && trailHealth > shownHealth) {
            trailHealth = Math.max(shownHealth, trailHealth - max * 0.5f * dt);
        }
        if (trailHealth < shownHealth) {
            trailHealth = shownHealth;
        }
        int healthLen = barLength(Math.max(max, health + absorption) * PX_PER_HEALTH);
        // (las barras, a la altura del pecho del personaje, junto a él)
        int y = Y + Math.round(10 * K / 1.5f);
        g.blitSprite(BAR_FRAME, BARS_X, y, healthLen + 4, BAR_H);
        ResourceLocation healthFill = player.isFullyFrozen() || player.getTicksFrozen() > 0 ? FREEZE
                : player.hasEffect(MobEffects.WITHER) ? WITHER : player.hasEffect(MobEffects.POISON) ? POISON : HEALTH;
        float scaleHealth = healthLen / Math.max(max, health + absorption);
        int healthPx = Math.round(shownHealth * scaleHealth);
        int trailPx = Math.round(trailHealth * scaleHealth);
        fill(g, TRAIL, BARS_X, y, healthPx, trailPx - healthPx);
        // Con poca vida, la parte llena late (se aclara y oscurece)
        float low = health / max;
        if (low < 0.3f) {
            float beat = 0.7f + 0.3f * Mth.sin(time * (8.0f + (0.3f - low) * 30.0f));
            RenderSystem.setShaderColor(beat, beat, beat, 1.0f);
        }
        fill(g, healthFill, BARS_X, y, 0, healthPx);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        if (absorption > 0.0f) {
            fill(g, ABSORB, BARS_X, y, healthPx, Math.round(absorption * scaleHealth));
        }
        if (player.hasEffect(MobEffects.REGENERATION) && healthPx > 4) {
            // Brillo que recorre la barra
            int band = Math.round((time * 60.0f) % (healthPx + 12)) - 6;
            int from = Math.max(0, band);
            int to = Math.min(healthPx, band + 6);
            if (to > from) {
                g.fill(BARS_X + 2 + from, y + 2, BARS_X + 2 + to, y + 2 + FILL_H, 0x70FFFFFF);
            }
        }
        number(g, mc.font, BARS_X + healthLen + 6, y, exact(health) + (absorption > 0 ? "+" + exact(absorption) : "") + "/" + exact(max));
        int right = BARS_X + healthLen + 4;

        // --- Hambre (y saturación) ---
        FoodData food = player.getFoodData();
        int foodLen = barLength(20 * PX_PER_FOOD);
        y += BAR_H + 1;
        g.blitSprite(BAR_FRAME, BARS_X, y, foodLen + 4, BAR_H);
        fill(g, player.hasEffect(MobEffects.HUNGER) ? POISON : HUNGER, BARS_X, y, 0, Math.round(food.getFoodLevel() / 20.0f * foodLen));
        int saturation = Math.round(Math.min(food.getSaturationLevel(), 20.0f) / 20.0f * foodLen);
        if (saturation > 0) {
            g.fill(BARS_X + 2, y + 1 + FILL_H, BARS_X + 2 + saturation, y + 2 + FILL_H, 0xE0E9C46A);
        }
        number(g, mc.font, BARS_X + foodLen + 6, y, food.getFoodLevel() + "/20");
        right = Math.max(right, BARS_X + foodLen + 4);

        // --- Armadura (una barra más, de acero; solo si lleva algo puesto). Llena = 20 puntos, lo máximo de la armadura base ---
        int armor = player.getArmorValue();
        if (armor > 0) {
            int armorLen = barLength(20 * PX_PER_FOOD);
            y += BAR_H + 1;
            g.blitSprite(BAR_FRAME, BARS_X, y, armorLen + 4, BAR_H);
            fill(g, ARMOR, BARS_X, y, 0, Math.round(Mth.clamp(armor / 20.0f, 0.0f, 1.0f) * armorLen));
            number(g, mc.font, BARS_X + armorLen + 6, y, armor + "/20");
            right = Math.max(right, BARS_X + armorLen + 4);
        }

        // --- Maná (Iron's Spells) ---
        Optional<float[]> mana = Mana.read(player);
        if (mana.isPresent()) {
            float current = mana.get()[0];
            float maxMana = Math.max(1.0f, mana.get()[1]);
            int manaLen = barLength(maxMana * PX_PER_MANA);
            y += BAR_H + 1;
            g.blitSprite(BAR_FRAME, BARS_X, y, manaLen + 4, BAR_H);
            fill(g, MANA, BARS_X, y, 0, Math.round(Mth.clamp(current / maxMana, 0.0f, 1.0f) * manaLen));
            number(g, mc.font, BARS_X + manaLen + 6, y, Math.round(current) + "/" + Math.round(maxMana));
            right = Math.max(right, BARS_X + manaLen + 4);
        }

        rightEdge = right + (Config.SHOW_BAR_NUMBERS.get() ? 48 : 4);
    }

    private static int barLength(float px) {
        return Math.round(Mth.clamp(px, MIN_BAR, MAX_BAR));
    }

    // Un trozo de relleno: desde "from" píxeles con "length" de largo, dentro del canal de la barra
    private static void fill(GuiGraphics g, ResourceLocation sprite, int barX, int barY, int from, int length) {
        if (length <= 0) {
            return;
        }
        // La textura de relleno mide FILL_TEX_W (160) px: en barras más largas se repite en tramos
        int drawn = 0;
        while (drawn < length) {
            int u = (from + drawn) % FILL_TEX_W;
            int segment = Math.min(length - drawn, FILL_TEX_W - u);
            g.blitSprite(sprite, FILL_TEX_W, 5, u, 0, barX + 2 + from + drawn, barY + 2, segment, FILL_H);
            drawn += segment;
        }
    }

    // El valor exacto como número: sin decimales si es entero y con uno si no (la vida puede ser 17,5)
    private static String exact(float value) {
        return Math.abs(value - Math.round(value)) < 0.05f ? String.valueOf(Math.round(value))
                : String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    // Opacidad de los números: 90 %
    private static final int NUMBER_COLOR = (230 << 24) | 0xE8E2D0;

    // Número a la derecha de la barra (siempre, salvo que se desactive en el config: showBarValues)
    private static void number(GuiGraphics g, Font font, int x, int y, String text) {
        if (!Config.SHOW_BAR_NUMBERS.get()) {
            return;
        }
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y + 0.5f, 0.0f);
        pose.scale(0.8f, 0.8f, 1.0f);
        g.drawString(font, text, 0, 0, NUMBER_COLOR, true);
        pose.popPose();
    }

    // Compatibilidad con mods de maná, sin depender de ellos al compilar (se buscan por su nombre si están instalados)
    private static final class Mana {
        private static boolean resolved;
        private static Method ironsMana;
        private static Holder<Attribute> ironsMaxMana;

        private Mana() {
        }

        // {actual, máximo}, o vacío si no hay ningún mod de maná
        static Optional<float[]> read(LocalPlayer player) {
            if (!resolved) {
                resolved = true;
                if (ModList.get().isLoaded("irons_spellbooks")) {
                    try {
                        ironsMana = Class.forName("io.redspace.ironsspellbooks.player.ClientMagicData").getMethod("getPlayerMana");
                        ironsMaxMana = BuiltInRegistries.ATTRIBUTE
                                .getHolder(ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana")).orElse(null);
                    } catch (ReflectiveOperationException | LinkageError e) {
                        ComfysPack.LOGGER.warn("Iron's Spells is installed but its mana could not be read; no mana bar", e);
                    }
                }
            }
            if (ironsMana == null || ironsMaxMana == null || player.getAttribute(ironsMaxMana) == null) {
                return Optional.empty();
            }
            try {
                float current = ((Number) ironsMana.invoke(null)).floatValue();
                return Optional.of(new float[] { current, (float) player.getAttributeValue(ironsMaxMana) });
            } catch (ReflectiveOperationException | RuntimeException e) {
                ComfysPack.LOGGER.warn("Reading the mana of Iron's Spells failed; hiding the mana bar", e);
                ironsMana = null;
                return Optional.empty();
            }
        }
    }
}
