package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// El empujón que recibe un JUGADOR cuando un mob le golpea en el combate cuerpo a cuerpo. En vez de aturdirle (quedarse quieto), sale
// despedido hacia atrás con un saltito, y al tocar el suelo recibe un breve impulso de velocidad para volver enseguida a la pelea
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class PlayerRepel {
    // Jugadores repelidos que aún no han aterrizado (y desde qué tick, para no esperar para siempre)
    private static final Map<Player, Integer> FLYING = new WeakHashMap<>();

    private PlayerRepel() {
    }

    public static void push(Player player, LivingEntity attacker, boolean strong) {
        double dx = player.getX() - attacker.getX();
        double dz = player.getZ() - attacker.getZ();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-4) {
            // (encima uno del otro: hacia donde mira el que golpea)
            Vec3 look = attacker.getLookAngle();
            dx = look.x;
            dz = look.z;
            len = Math.max(1.0E-4, Math.sqrt(dx * dx + dz * dz));
        }
        double force = Config.PLAYER_REPEL.get() * (strong ? 1.45 : 1.0);
        // La resistencia al empuje (armadura de netherita...) lo reduce, como en Minecraft
        force *= 1.0 - player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
        if (force <= 0.0) {
            return;
        }
        double up = player.onGround() ? (strong ? 0.42 : 0.3) : Math.max(player.getDeltaMovement().y, 0.15);
        // Se SUSTITUYE la velocidad (no se suma): siempre sale igual de lejos, venga corriendo hacia el mob o no
        player.setDeltaMovement(dx / len * force, up, dz / len * force);
        player.hasImpulse = true;
        player.hurtMarked = true;
        if (player instanceof ServerPlayer server) {
            FLYING.put(player, server.server.getTickCount());
        }
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Integer since = FLYING.get(player);
        if (since == null) {
            return;
        }
        int now = player.server.getTickCount();
        // Aterrizó (unos ticks después del golpe, para no contar el suelo del que despega) o se cansó de esperar
        if (now - since >= 3 && (player.onGround() || player.isInWater()) || now - since > 60) {
            FLYING.remove(player);
            int ticks = Config.PLAYER_RECOVER_SECONDS.get() > 0.0 ? Config.toTicks(Config.PLAYER_RECOVER_SECONDS.get()) : 0;
            if (ticks > 0 && player.isAlive()) {
                // Velocidad II un instante, sin partículas ni icono: el "rebote" para volver al combate
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 1, false, false, false));
            }
        }
    }
}
