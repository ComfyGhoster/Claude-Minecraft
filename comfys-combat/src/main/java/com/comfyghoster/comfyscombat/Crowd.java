package com.comfyghoster.comfyscombat;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;

// CUANTOS MÁS ENEMIGOS, MENOS TE ZARANDEAN: rodeado de enemigos, cada uno te empuja menos y es más difícil que uno te derribe (si no, en
// una pelea contra muchos te pasarías el rato por los aires o rebotando de uno a otro, y el combate sería lento y pesado).
// factor() = 1 con un enemigo cerca; 0,6 con dos; 0,45 con tres; 0,3 con cinco o más...
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Crowd {
    private static final double RADIUS = 10.0;

    private Crowd() {
    }

    // Enemigos (monstruos o mobs enfadados contigo) a menos de 10 bloques
    public static int enemiesNear(Player player) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(RADIUS),
                e -> e != player && e.isAlive() && (e instanceof Enemy || e instanceof Mob mob && mob.getTarget() == player)).size();
    }

    public static double factor(Player player) {
        int n = enemiesNear(player);
        return n <= 1 ? 1.0 : 1.0 / (1.0 + 0.65 * (n - 1));
    }

    // El empujón de cada golpe de un mob se reduce con la multitud
    @SubscribeEvent
    static void onKnockBack(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide
                && player.getLastHurtByMob() instanceof Mob) {
            double f = factor(player);
            if (f < 1.0) {
                event.setStrength((float) (event.getStrength() * f));
            }
        }
    }
}
