package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.SpinAction;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

// Lo que pasa en el mundo al empezar un giro (el tuyo o el de otro jugador):
// - la estela HD del giro, que enseña hasta dónde llega (la dibuja SwingTrails, como las de todos los golpes)
// - la "sombra" en el suelo blando (SweepMarks) y, con Rustling Leaves, el remolino que aparta las hojas
public final class SpinTrail {
    private SpinTrail() {
    }

    public static void start(Entity player, SpinAction action) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        boolean great = action.isGreat();
        double radius = great ? Config.GREAT_SPIN_RADIUS.get() : Config.SPIN_RADIUS.get();
        float yaw = player instanceof LivingEntity living ? living.yBodyRot : player.getYRot();
        int turns = great ? 2 : 1;
        // Al ritmo de la animación (más lenta con armas pesadas)
        double slowness = player instanceof LivingEntity living ? SpinAnimations.slownessOf(living, action) : 1.0;
        int spinTicks = action.spinTicks(slowness);
        // En el aire, todo ladeado como el cuerpo, y sin marcas en el suelo
        double tilt = action.isAirSpin() ? SwordSpinAnimations.AIR_TILT : 0.0;
        SwingTrails.spin(player, radius, turns, spinTicks, action.isKick(), yaw, great, 0.0, tilt);
        // Y su viento: rachas que dan vueltas, ondas en el suelo, niebla y chispitas (SpinWindFx)
        SpinWindFx.start(player, radius, turns, spinTicks, yaw, great, action.isKick(), tilt);
        if (action.isAirSpin()) {
            return;
        }
        SweepMarks.add(level, player.position(), radius);
        LeavesCompat.spin(player.position(), radius);
    }

    public static void clear() {
        SwingTrails.clear();
        SpinWindFx.clear();
    }
}
