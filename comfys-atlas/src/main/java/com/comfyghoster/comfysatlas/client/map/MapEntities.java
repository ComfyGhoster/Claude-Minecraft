package com.comfyghoster.comfysatlas.client.map;

import java.util.function.Consumer;

import com.comfyghoster.comfysatlas.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.monster.Enemy;

// LAS CRIATURAS DEL MAPA: la cara de cada una (MobIcons), con el borde rojo si es hostil. Sin cara, o con esa opción apagada: rombo rojo = hostil, punto
// verde = amigable. Las que están muy por encima o por debajo de ti (en una cueva, por ejemplo) se ven apagadas. El cliente solo conoce las que
// el servidor le envía: las cercanas a ti
public final class MapEntities {
    private static final int OUTLINE = 0xFF2A160A;
    private static final int FAR_ABOVE_OR_BELOW = 10;

    // x, z: su posición suavizada entre ticks
    public record Dot(Mob mob, double x, double z, boolean hostile, boolean far) {
        public int color() {
            return hostile ? (far ? 0xFF8A5A4C : 0xFFE0402F) : (far ? 0xFF71835A : 0xFF6CCB3C);
        }
    }

    private MapEntities() {
    }

    public static void forEach(Minecraft mc, float partialTick, Consumer<Dot> action) {
        boolean hostiles = Config.SHOW_HOSTILE.get(), friendlies = Config.SHOW_FRIENDLY.get();
        if (mc.level == null || mc.player == null || !hostiles && !friendlies) {
            return;
        }
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Mob mob) || !mob.isAlive() || mob.isInvisibleTo(mc.player)) {
                continue;
            }
            boolean hostile = isHostile(mob);
            if (hostile ? hostiles : friendlies) {
                action.accept(new Dot(mob, Mth.lerp(partialTick, mob.xo, mob.getX()), Mth.lerp(partialTick, mob.zo, mob.getZ()), hostile,
                        Math.abs(mob.getY() - mc.player.getY()) > FAR_ABOVE_OR_BELOW));
            }
        }
    }

    // Los monstruos, y también los neutrales (lobos, abejas...) mientras atacan. Los gólems y los que tienen dueño luchan por ti
    private static boolean isHostile(Mob mob) {
        if (mob instanceof OwnableEntity pet && pet.getOwnerUUID() != null || mob instanceof AbstractGolem && !(mob instanceof Enemy)) {
            return false;
        }
        return mob instanceof Enemy || mob.isAggressive();
    }

    // La cara de esta criatura en la imagen de MobIcons, o -1 = un punto
    public static int icon(Dot dot) {
        return Config.HEAD_ICONS.get() ? MobIcons.of(dot.mob(), dot.hostile()) : -1;
    }

    // size = lo que mide la cara con el tamaño normal
    public static void draw(GuiGraphics g, int x, int y, Dot dot, int size) {
        int slot = icon(dot);
        if (slot >= 0) {
            int s = Math.max(4, Math.round(size * Config.ICON_SIZE.get().floatValue()));
            int row = MobIcons.SHEET / MobIcons.CELL;
            // (muy por encima o por debajo de ti: apagada)
            float light = dot.far() ? 0.55f : 1.0f;
            g.flush();
            com.comfyghoster.comfysatlas.client.screen.AtlasScreen.tint(g, light, light, light, dot.far() ? 0.8f : 1.0f);
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.blit(MobIcons.TEXTURE, x - s / 2, y - s / 2, s, s, slot % row * MobIcons.CELL, slot / row * MobIcons.CELL, MobIcons.CELL, MobIcons.CELL,
                    MobIcons.SHEET, MobIcons.SHEET);
            com.comfyghoster.comfysatlas.client.screen.AtlasScreen.tint(g, 1.0f, 1.0f, 1.0f, 1.0f);
            return;
        }
        int c = dot.color();
        if (dot.hostile()) {
            g.fill(x, y - 3, x + 1, y + 4, OUTLINE);
            g.fill(x - 1, y - 2, x + 2, y + 3, OUTLINE);
            g.fill(x - 2, y - 1, x + 3, y + 2, OUTLINE);
            g.fill(x - 3, y, x + 4, y + 1, OUTLINE);
            g.fill(x, y - 2, x + 1, y + 3, c);
            g.fill(x - 1, y - 1, x + 2, y + 2, c);
            g.fill(x - 2, y, x + 3, y + 1, c);
        } else {
            g.fill(x - 1, y - 2, x + 2, y + 3, OUTLINE);
            g.fill(x - 2, y - 1, x + 3, y + 2, OUTLINE);
            g.fill(x - 1, y - 1, x + 2, y + 2, c);
        }
    }
}
