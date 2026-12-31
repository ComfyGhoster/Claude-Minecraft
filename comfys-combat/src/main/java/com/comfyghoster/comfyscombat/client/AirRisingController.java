package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// El barrido al cielo en el aire: el REVERSO de la estocada en picado (PlungeController). En el aire tras saltar, mirando bastante hacia
// arriba (airRisingAngle) y con espada o hacha, el clic es un barrido de abajo arriba con un solo brazo: el otro se abre al costado como
// contrapeso y las piernas se abren en estrella con las rodillas algo dobladas. Al empezar, el jugador da un pequeño impulso hacia arriba
// (flota un instante con la pausa del impacto). Uno por salto: se recupera al tocar el suelo.
// Es un golpe más del combate (combo Combo.SKY_SWEEP.id): lo anima WeaponAnimations, su estela es la de SwingTrails y quien golpea
// de verdad es el servidor (ServerFists, que comprueba que esté en el aire mirando arriba y que no lo repita en el mismo salto)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class AirRisingController {
    // El impulso hacia arriba al empezar (bloques por tick; un salto normal es 0,42) y cuánto se conserva de lo horizontal
    private static final double HOP_UP = 0.38;
    private static final double HORIZONTAL_KEEP = 0.75;

    // ¿Ya se usó en este salto?
    private static boolean used;

    private AirRisingController() {
    }

    // ¿Este clic es el barrido al cielo? (en el aire, mirando bastante arriba, con espada o hacha y sin haberlo usado en este salto)
    static boolean wants(LocalPlayer player) {
        return Config.AIR_RISING.get() && !used && !player.onGround() && player.getXRot() <= -Config.AIR_RISING_DEGREES.get()
                && Fists.kindOf(player.getMainHandItem()) == Strike.Kind.SWORD
                && !com.comfyghoster.comfyscombat.Weapons.isToolOrShield(player.getMainHandItem()) && canUse(player);
    }

    private static boolean canUse(LocalPlayer player) {
        return player.isAlive() && !player.isInWater() && !player.isSwimming() && !player.onClimbable() && !player.isPassenger()
                && !player.isFallFlying() && !player.getAbilities().flying && !player.isSleeping()
                && !MovementsCompat.isBusyInAir() && !PlungeController.isActive() && !MaceDive.isActive()
                && !com.comfyghoster.comfyscombat.Downed.isDowned(player);
    }

    // Empieza el golpe (lo llama FistController.startStep con el combo del barrido): gastado hasta el suelo, y el saltito hacia arriba
    static void onStart(LocalPlayer player) {
        used = true;
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x * HORIZONTAL_KEEP, Math.max(motion.y, HOP_UP), motion.z * HORIZONTAL_KEEP);
        // (la caída de después no cuenta la altura que da el impulso: lo mismo hace el servidor)
        player.resetFallDistance();
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        // Al tocar el suelo (o el agua, o trepar) vuelve a haber barrido para el siguiente salto
        if (player == null || player.onGround() || player.isInWater() || player.onClimbable()) {
            used = false;
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        used = false;
    }
}
