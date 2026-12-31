package com.comfyghoster.comfysscarymonsters.attack;

import com.comfyghoster.comfysscarymonsters.Config;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

// La explosión de un creeper le quita al jugador un PORCENTAJE de la vida que le queda (por defecto la mitad), en vez de un daño fijo:
// con 10 de vida te quita 5, con 5 te quita 2,5... así nunca te mata, por mucho que se abalance encima de ti.
// Se usa LivingDamageEvent.Pre porque salta justo antes de restar la vida, cuando la armadura ya se ha descontado: el número que
// ponemos aquí es lo que se pierde de verdad (los corazones dorados de absorción, si los hay, lo absorben antes).
public final class CreeperBlastDamage {
    private CreeperBlastDamage() {
    }

    public static void onDamage(LivingDamageEvent.Pre event) {
        if (!Config.CREEPER_PERCENT_DAMAGE.get() || !(event.getEntity() instanceof Player player)) {
            return;
        }
        var source = event.getSource();
        // Solo explosiones causadas por un creeper (la explosión la "lanza" el propio creeper)
        if (!source.is(DamageTypeTags.IS_EXPLOSION)
                || !(source.getDirectEntity() instanceof Creeper || source.getEntity() instanceof Creeper)) {
            return;
        }
        // Si algo ya había parado todo el daño (el escudo, por ejemplo), sigue parado
        if (event.getNewDamage() <= 0.0F) {
            return;
        }
        float damage = player.getHealth() * Config.CREEPER_DAMAGE_FRACTION.get().floatValue();
        event.setNewDamage(damage);
    }
}
