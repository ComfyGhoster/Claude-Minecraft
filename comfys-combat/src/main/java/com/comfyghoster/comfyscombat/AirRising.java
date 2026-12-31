package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// El barrido al cielo en el aire, en el servidor (el golpe en sí lo hace ServerFists como cualquier golpe de espada: daño del arma, y
// lanza hacia arriba a los alcanzados con su "lift"). Aquí solo se comprueba lo que el cliente dice, sin fiarse de él:
// - que esté activado, en el aire, mirando bastante hacia arriba y sin estar en el agua, trepando, volando, montado o planeando
// - que sea UNO por salto (se recupera al tocar el suelo) y no más seguido de lo que dura el golpe
// Y que el saltito hacia arriba del golpe no sume daño de caída: la caída siguiente descuenta lo que sube con él
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class AirRising {
    // Margen de grados que se perdona (la mirada que llega al servidor puede ir un poco por detrás)
    private static final double ANGLE_SLACK = 10.0;
    // Bloques que se descuentan de la caída tras el golpe (lo que sube el jugador con el impulso, con margen)
    private static final float RISE_FALL_ALLOWANCE = 1.6f;

    // Quién ya lo usó en este salto (y cuándo), y quién tiene pendiente el descuento de la caída
    private static final Map<ServerPlayer, Integer> USED = new WeakHashMap<>();
    private static final Map<ServerPlayer, Boolean> SOFT_LANDING = new WeakHashMap<>();

    private AirRising() {
    }

    static void forget(ServerPlayer player) {
        USED.remove(player);
        SOFT_LANDING.remove(player);
    }

    // ¿Vale este barrido? Si vale, queda gastado hasta tocar el suelo
    static boolean accept(ServerPlayer player, int now) {
        if (!Config.AIR_RISING.get() || player.onGround() || player.isInWater() || player.isSwimming() || player.onClimbable()
                || player.isPassenger() || player.isFallFlying() || player.getAbilities().flying
                || player.getXRot() > -(Config.AIR_RISING_DEGREES.get() - ANGLE_SLACK)) {
            ComfysCombat.LOGGER.debug("[barrido al cielo] rechazado: suelo={} pitch={}", player.onGround(), player.getXRot());
            return false;
        }
        // (gastado en este salto: hasta tocar el suelo no hay otro)
        if (USED.containsKey(player)) {
            return false;
        }
        USED.put(player, now);
        SOFT_LANDING.put(player, Boolean.TRUE);
        return true;
    }

    // Al tocar el suelo (o el agua, o trepar) vuelve a haber barrido
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if ((!USED.isEmpty() || !SOFT_LANDING.isEmpty()) && event.getEntity() instanceof ServerPlayer player
                && (player.onGround() || player.isInWater() || player.onClimbable())) {
            USED.remove(player);
            // (la caída ya se contó al aterrizar, antes de este tick)
            SOFT_LANDING.remove(player);
        }
    }

    // La caída tras el barrido no cuenta lo que subió con el impulso
    @SubscribeEvent
    static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && SOFT_LANDING.remove(player) != null) {
            event.setDistance(Math.max(0.0f, event.getDistance() - RISE_FALL_ALLOWANCE));
        }
    }
}
