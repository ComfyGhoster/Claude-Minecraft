package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyshud.Config;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodData;

// LAS FILAS DE CORAZONES Y MUSLOS (estilo "filas de iconos" del HUD, idea de Zelda/Terraria con pixel art propio: ver
// herramientas/GenerarIconosVida.java). Arriba a la derecha de la pantalla (ver HudLayout): primero los corazones (una o más filas),
// debajo los muslos y debajo los petos de la ARMADURA.
//  - Cada corazón o muslo = 2 puntos (lleno, medio o vacío). 10 por fila; con más vida máxima, más filas (que se apretan si son muchas)
//  - Absorción: corazones DORADOS detrás de los rojos. Veneno = verdes, wither = negros, congelado = escarcha
//  - Al PERDER vida, el corazón que se vacía tiembla y parpadea (contorno claro y un fogonazo blanco que se apaga)
//  - Con POCA vida laten: a cada latido una ola los levanta un píxel, más deprisa cuanta menos vida
//  - Con regeneración, una ola recorre la fila (como en Minecraft)
//  - Al CURARSE o al COMER, el icono que se rellena da un destello blanco con una chispa que sube
//  - Muslos: tiemblan cuando la saturación se acaba (como en Minecraft) y se vuelven verdosos con el efecto de hambre
final class StatIcons {
    private static final ResourceLocation ICONS = Orbs.tex("stat_icons");
    private static final ResourceLocation ARMOR_ICONS = Orbs.tex("armor_icons");
    // Lo que miden los 10 iconos de una fila, y la columna de los números a su lado
    static final int ICONS_W = 81;
    static final int NUMBER_W = 20;
    static final int WIDTH = ICONS_W + NUMBER_W;
    static final int ROW_H = 11;
    private static final int ICON = 9;
    // En la textura, cada icono tiene el doble de detalle (18 x 18) y va en una celda de 20 con un píxel vacío alrededor
    private static final int ART = 18;
    private static final int CELL = 20;
    private static final int STEP = 8;
    private static final int PER_ROW = 10;
    private static final int ROW_HEART = 0;
    private static final int ROW_POISON = 1;
    private static final int ROW_WITHER = 2;
    private static final int ROW_FROST = 3;
    private static final int ROW_GOLD = 4;
    private static final int ROW_MEAT = 5;
    private static final int ROW_MEAT_HUNGER = 6;
    // (la armadura está en su propia textura: ver icon)
    private static final int ROW_ARMOR = 7;
    private static final int COL_EMPTY = 0;
    private static final int COL_EMPTY_LIT = 1;
    private static final int COL_FULL = 2;
    private static final int COL_HALF = 3;
    private static final int COL_WHITE = 4;
    private static final long LOST_MS = 650L;
    private static final long GAIN_MS = 450L;
    private static final int NUMBER_COLOR = (230 << 24) | 0xF4EEDC;
    private static final int MAX_ICONS = 128;

    // Medios puntos de la última vez, y cuándo se vació o se rellenó cada icono
    private static int lastHealth = -1;
    private static int lastFood = -1;
    private static int lastArmor = -1;
    private static final long[] HEART_LOST = new long[MAX_ICONS];
    private static final long[] HEART_GAIN = new long[MAX_ICONS];
    private static final long[] FOOD_GAIN = new long[PER_ROW];
    private static final long[] ARMOR_GAIN = new long[PER_ROW];
    private static final RandomSource RANDOM = RandomSource.create();

    private StatIcons() {
    }

    // Alto total que ocupan las filas: corazones, muslos y armadura
    static int height(float max, float absorption) {
        int rows = heartRows(max, absorption);
        return (rows - 1) * rowStep(rows) + ICON + 2 * ROW_H;
    }

    private static int heartRows(float max, float absorption) {
        int count = Math.min(MAX_ICONS, Mth.ceil(max / 2.0f) + Mth.ceil(absorption / 2.0f));
        return Math.max(1, (count + PER_ROW - 1) / PER_ROW);
    }

    // Como en Minecraft: con más de dos filas se van apretando (sin bajar de 3 px)
    private static int rowStep(int rows) {
        return rows <= 2 ? ICON + 1 : Math.max(3, ICON + 1 - (rows - 2));
    }

    // x, y: esquina de arriba a la izquierda de la primera fila de corazones. numbersLeft: los números van a la izquierda de los iconos
    // (cuando el grupo está pegado al borde derecho de la pantalla) en vez de a la derecha
    static void render(GuiGraphics g, Font font, LocalPlayer player, int x, int y, boolean numbersLeft, float health, float max, float absorption, long now,
            float time) {
        int hp = Mth.ceil(health);
        int maxHearts = Math.min(MAX_ICONS, Mth.ceil(max / 2.0f));
        int absorb = Mth.ceil(absorption);
        int goldHearts = Math.min(MAX_ICONS - maxHearts, Mth.ceil(absorption / 2.0f));
        int count = maxHearts + goldHearts;

        // ¿Ha cambiado la vida? Los medios corazones que se vacían parpadean; los que se rellenan destellan
        if (lastHealth >= 0 && hp != lastHealth) {
            int from = Math.min(hp, lastHealth);
            int to = Math.min(Math.max(hp, lastHealth), maxHearts * 2);
            for (int half = from; half < to; half++) {
                int i = half / 2;
                if (hp < lastHealth) {
                    HEART_LOST[i] = now;
                } else {
                    HEART_GAIN[i] = now;
                }
            }
        }
        lastHealth = hp;

        int variant = player.hasEffect(MobEffects.POISON) ? ROW_POISON : player.hasEffect(MobEffects.WITHER) ? ROW_WITHER
                : player.isFullyFrozen() ? ROW_FROST : ROW_HEART;
        int rows = Math.max(1, (count + PER_ROW - 1) / PER_ROW);
        int step = rowStep(rows);
        float low = health / Math.max(1.0f, max);
        boolean beating = health > 0.0f && (hp <= 4 || low <= 0.2f);
        // El latido: cada periodo, una ola rápida de izquierda a derecha (más deprisa cuanta menos vida)
        float period = beating ? 0.42f + 0.5f * Mth.clamp(low / 0.2f, 0.0f, 1.0f) : 1.0f;
        float beatPhase = (time % period) / period;
        int regenWave = player.hasEffect(MobEffects.REGENERATION) ? player.tickCount % (count + 5) : -1;

        for (int i = count - 1; i >= 0; i--) {
            int row = i / PER_ROW;
            int ix = x + (i % PER_ROW) * STEP;
            int iy = y + row * step;
            if (beating && Math.abs(beatPhase * 1.6f - i * 0.045f) < 0.05f) {
                iy -= 1;
            }
            if (i == regenWave) {
                iy -= 2;
            }
            boolean gold = i >= maxHearts;
            long lostAge = now - HEART_LOST[i];
            boolean lost = !gold && HEART_LOST[i] > 0L && lostAge < LOST_MS;
            if (lost && lostAge < 320L) {
                // Tiembla el que se acaba de vaciar
                ix += RANDOM.nextInt(3) - 1;
                iy += RANDOM.nextInt(3) - 1;
            }
            // El hueco (con el contorno claro a ratos mientras parpadea)
            boolean lit = lost && (lostAge / 100L) % 2L == 0L;
            icon(g, ix, iy, gold ? ROW_GOLD : variant, lit ? COL_EMPTY_LIT : COL_EMPTY);
            // Lo lleno
            int points = gold ? absorb - (i - maxHearts) * 2 : hp - i * 2;
            if (points >= 2) {
                icon(g, ix, iy, gold ? ROW_GOLD : variant, COL_FULL);
            } else if (points == 1) {
                icon(g, ix, iy, gold ? ROW_GOLD : variant, COL_HALF);
            }
            // Fogonazo blanco de lo que se ha perdido, que se apaga
            if (lost) {
                float k = 1.0f - lostAge / (float) LOST_MS;
                flash(g, ix, iy, variant, k * 0.85f);
            }
            // Destello al curarse, con una chispa que sube
            if (!gold && HEART_GAIN[i] > 0L && now - HEART_GAIN[i] < GAIN_MS) {
                float t = (now - HEART_GAIN[i]) / (float) GAIN_MS;
                flash(g, ix, iy, variant, (1.0f - t) * 0.75f);
                spark(g, ix + 6, iy + 1 - Math.round(t * 4.0f), 1.0f - t);
            }
        }

        // --- Muslos, debajo de la última fila de corazones ---
        int foodY = y + (rows - 1) * step + ROW_H;
        FoodData foodData = player.getFoodData();
        int food = foodData.getFoodLevel();
        if (lastFood >= 0 && food > lastFood) {
            for (int half = lastFood; half < Math.min(food, PER_ROW * 2); half++) {
                FOOD_GAIN[half / 2] = now;
            }
        }
        lastFood = food;
        int meat = player.hasEffect(MobEffects.HUNGER) ? ROW_MEAT_HUNGER : ROW_MEAT;
        // Como en Minecraft: sin saturación, de vez en cuando (más a menudo cuanta menos comida) cada muslo da un saltito al azar
        boolean shake = foodData.getSaturationLevel() <= 0.0f && player.tickCount % (food * 3 + 1) == 0;
        RandomSource jitter = RandomSource.create(player.tickCount * 312871L);
        for (int i = 0; i < PER_ROW; i++) {
            int ix = x + i * STEP;
            int iy = foodY;
            if (shake) {
                iy += jitter.nextInt(3) - 1;
            }
            icon(g, ix, iy, meat, COL_EMPTY);
            int points = food - i * 2;
            if (points >= 2) {
                icon(g, ix, iy, meat, COL_FULL);
            } else if (points == 1) {
                icon(g, ix, iy, meat, COL_HALF);
            }
            if (FOOD_GAIN[i] > 0L && now - FOOD_GAIN[i] < GAIN_MS) {
                float t = (now - FOOD_GAIN[i]) / (float) GAIN_MS;
                flash(g, ix, iy, meat, (1.0f - t) * 0.75f);
                spark(g, ix + 6, iy + 1 - Math.round(t * 4.0f), 1.0f - t);
            }
        }

        // Los números exactos (opción showBarValues), pequeños, al lado de cada fila
        if (Config.SHOW_BAR_NUMBERS.get()) {
            String life = exact(health) + (absorption > 0.0f ? " +" + exact(absorption) : "");
            number(g, font, life, x, y, numbersLeft);
            number(g, font, String.valueOf(food), x, foodY, numbersLeft);
        }
        armor(g, font, player, x, foodY + ROW_H, numbersLeft, now);
    }

    // La fila de la armadura: 10 petos de acero (2 puntos cada uno). Al ponerte una pieza, los que se llenan destellan
    static void armor(GuiGraphics g, Font font, LocalPlayer player, int x, int y, boolean numbersLeft, long now) {
        int armor = player.getArmorValue();
        if (lastArmor >= 0 && armor > lastArmor) {
            for (int half = lastArmor; half < Math.min(armor, PER_ROW * 2); half++) {
                ARMOR_GAIN[half / 2] = now;
            }
        }
        lastArmor = armor;
        for (int i = 0; i < PER_ROW; i++) {
            int ix = x + i * STEP;
            int points = armor - i * 2;
            icon(g, ix, y, ROW_ARMOR, points >= 2 ? COL_FULL : points == 1 ? COL_HALF : COL_EMPTY);
            if (ARMOR_GAIN[i] > 0L && now - ARMOR_GAIN[i] < GAIN_MS) {
                float t = (now - ARMOR_GAIN[i]) / (float) GAIN_MS;
                flash(g, ix, y, ROW_ARMOR, (1.0f - t) * 0.75f);
                spark(g, ix + 6, y + 1 - Math.round(t * 4.0f), 1.0f - t);
            }
        }
        if (Config.SHOW_BAR_NUMBERS.get()) {
            number(g, font, String.valueOf(armor), x, y, numbersLeft);
        }
    }

    // El muslo lleno, para el texto que flota al comer (FoodGain)
    static com.comfyghoster.comfyscore.api.client.FloatingText.Icon drumstick() {
        float w = 5 * CELL;
        float h = 7 * CELL;
        return new com.comfyghoster.comfyscore.api.client.FloatingText.Icon(ICONS, (COL_FULL * CELL + 1) / w, (ROW_MEAT * CELL + 1) / h,
                (COL_FULL * CELL + 1 + ART) / w, (ROW_MEAT * CELL + 1 + ART) / h, 11.0f);
    }

    private static void icon(GuiGraphics g, int x, int y, int row, int col) {
        boolean armor = row == ROW_ARMOR;
        ResourceLocation texture = armor ? ARMOR_ICONS : ICONS;
        int cell = armor ? Config.ARMOR_ICON.get().ordinal() : row;
        HudLayout.sample(texture, ART / ICON);
        g.blit(texture, x, y, ICON, ICON, col * CELL + 1, cell * CELL + 1, ART, ART, 5 * CELL, (armor ? 2 : 7) * CELL);
    }

    // La silueta blanca encima, con transparencia
    private static void flash(GuiGraphics g, int x, int y, int row, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        // (con mezcla activada, o la transparencia no se aplica)
        RenderSystem.enableBlend();
        g.setColor(1.0f, 1.0f, 1.0f, alpha);
        icon(g, x, y, row, COL_WHITE);
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
    }

    // Chispa en cruz de 3 px
    private static void spark(GuiGraphics g, int x, int y, float alpha) {
        int a = Math.round(255 * Mth.clamp(alpha, 0.0f, 1.0f)) << 24;
        g.fill(x, y - 1, x + 1, y + 2, a | 0xFFF8D0);
        g.fill(x - 1, y, x + 2, y + 1, a | 0xFFF8D0);
    }

    // x, y: la esquina de la fila de iconos a la que acompaña
    private static void number(GuiGraphics g, Font font, String text, int x, int y, boolean left) {
        float scale = 0.75f;
        float w = font.width(text) * scale;
        float cx = left ? x - 3 - w / 2.0f : x + ICONS_W + 3 + w / 2.0f;
        Orbs.number(g, font, text, cx, y + ICON / 2.0f + 0.5f, scale, NUMBER_COLOR);
    }

    private static String exact(float value) {
        return Math.abs(value - Math.round(value)) < 0.05f ? String.valueOf(Math.round(value))
                : String.format(java.util.Locale.ROOT, "%.1f", value);
    }
}
