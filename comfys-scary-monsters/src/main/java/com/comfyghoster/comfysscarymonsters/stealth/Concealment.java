package com.comfyghoster.comfysscarymonsters.stealth;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.Config;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;

// Lo VISIBLE que está el jugador (1 = normal; menos = más difícil de ver; algo más de 1 = llama la atención). Multiplica la distancia
// a la que los monstruos le pueden ver:
// - agachado, menos
// - escondido entre hojas, hierba alta, helechos o arbustos (los bloques de la etiqueta comfysscarymonsters:hiding_spots, que otros
//   mods o paquetes de datos pueden ampliar): cuanto más tapado, menos. Las hojas además cortan la línea de visión
// - a oscuras, menos (salvo con una antorcha o un farol en la mano, que llaman la atención)
// - corriendo, algo más; con invisibilidad, casi nada
public final class Concealment {
    public static final TagKey<Block> HIDING_SPOTS = TagKey.create(Registries.BLOCK,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "hiding_spots"));
    // Bloques de escondite alrededor (de los 18 que rodean al jugador a la altura de los pies y de la cabeza) para estar del todo tapado
    private static final int FULL_COVER = 7;

    private Concealment() {
    }

    public static double visibility(Player player) {
        if (player.hasEffect(MobEffects.INVISIBILITY)) {
            return 0.05;
        }
        double v = 1.0;
        if (player.isCrouching()) {
            v *= Config.STEALTH_CROUCH_VISIBILITY.get();
        }
        // Tapado por plantas y hojas: de 1 (nada) a hidingVisibility (del todo)
        double cover = Math.min(1.0, cover(player) / (double) FULL_COVER);
        v *= 1.0 - (1.0 - Config.STEALTH_HIDING_VISIBILITY.get()) * cover;
        Level level = player.level();
        boolean lightInHand = isLight(player.getMainHandItem()) || isLight(player.getOffhandItem());
        if (lightInHand) {
            v *= 1.3;
        } else {
            BlockPos at = BlockPos.containing(player.getEyePosition());
            int sky = level.getBrightness(LightLayer.SKY, at) - level.getSkyDarken();
            int light = Math.max(level.getBrightness(LightLayer.BLOCK, at), sky);
            if (light < 7) {
                v *= Config.STEALTH_DARK_VISIBILITY.get();
            }
        }
        if (player.isSprinting()) {
            v *= 1.2;
        }
        return v;
    }

    // ¿Está metido en un escondite? (para el indicador y otras mecánicas)
    public static boolean isHidden(Player player) {
        return cover(player) >= FULL_COVER * 0.6;
    }

    // Cuántos bloques de escondite hay en el sitio del jugador y alrededor. De pie solo te tapa lo que llega a tu cabeza (hierba alta,
    // arbustos, hojas); agachado, también lo que tienes a la altura de los pies. El bloque en el que estás metido cuenta doble
    private static int cover(Player player) {
        Level level = player.level();
        BlockPos feet = player.blockPosition();
        int count = 0;
        for (int y = player.isCrouching() ? 0 : 1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    BlockPos pos = feet.offset(x, y, z);
                    if (level.getBlockState(pos).is(HIDING_SPOTS)) {
                        count += x == 0 && z == 0 ? 2 : 1;
                    }
                }
            }
        }
        return count;
    }

    private static boolean isLight(ItemStack stack) {
        return stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH) || stack.is(Items.LANTERN) || stack.is(Items.SOUL_LANTERN)
                || stack.is(Items.GLOWSTONE) || stack.is(Items.SHROOMLIGHT) || stack.is(Items.JACK_O_LANTERN);
    }
}
