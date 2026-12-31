package com.comfyghoster.comfysmovements;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.network.PacketDistributor;

// Para otros mods: que un mob se vea moverse como el jugador (dash, esquives, saltos, caídas, deslizamiento...). Lo usa Comfy's Companions
// (Asha) por reflexión, así que va con tipos sencillos y los movimientos por su nombre (los de Move). Se llama en el SERVIDOR: aquí solo
// se manda la animación (y su sonido) a los que lo ven; el impulso del movimiento lo da quien lo llama, que es quien mueve al mob
public final class MobMoves {
    private MobMoves() {
    }

    // El mob hace este movimiento. false si no existe en esta versión
    public static boolean perform(Mob mob, String name) {
        Move move;
        try {
            move = Move.valueOf(name);
        } catch (IllegalArgumentException e) {
            return false;
        }
        PacketDistributor.sendToPlayersTrackingEntity(mob, new MoveAnimPayload(mob.getId(), move.ordinal()));
        if (move.isDash()) {
            mob.level().playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.NEUTRAL, 0.6f,
                    0.75f + mob.getRandom().nextFloat() * 0.15f);
        } else if (move.isDodge()) {
            mob.level().playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.NEUTRAL, 0.45f,
                    1.2f + mob.getRandom().nextFloat() * 0.15f);
        }
        return true;
    }

    // Le quita la animación de movimiento que tenga (las que se mantienen, como la de caer, se quitan también solas al aterrizar)
    public static void stop(Mob mob) {
        PacketDistributor.sendToPlayersTrackingEntity(mob, new MoveAnimPayload(mob.getId(), -1));
    }
}
