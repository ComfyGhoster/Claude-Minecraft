package com.comfyghoster.comfyscombat;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;

// GOLPES BAJOS (en el servidor). De pie, la guardia cubre de la cadera para arriba: lo que pega a las piernas (zombis que se arrastran, zombis bebé,
// arañas, lobos, slimes pequeños...) pasa por debajo, también del parry, del escudo y de la hoja de la esgrima. AGACHADO o gateando se cubre
// todo el cuerpo. La misma regla para todos (ServerGuard, el escudo aquí abajo, Fencing y los choques de los duelos):
//  - la altura del golpe es la de los brazos o la boca de quien ataca (el 70 % de su altura), contando si está subido a algo: un zombi bebé
//    encima de un bloque ya pega al torso
//  - uno alto pega siempre arriba, aunque esté un escalón más abajo
// Montado no cuenta (no hay forma de agacharse). Las flechas tampoco: se paran como siempre
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class LowBlows {
    // La cadera de un jugador de tamaño normal (bloques desde los pies) y a qué parte de su altura pega quien ataca
    private static final double HIP = 0.75;
    private static final double STRIKE_HEIGHT = 0.7;
    // Cubierto entero: agachado (1,5 bloques) o más bajo
    private static final float CROUCHED_HEIGHT = 1.6f;

    private LowBlows() {
    }

    // ¿Este golpe le pasa por debajo de la guardia? (solo cuerpo a cuerpo)
    public static boolean passesUnder(LivingEntity defender, DamageSource source) {
        return source.getEntity() instanceof LivingEntity attacker && source.getDirectEntity() == attacker && passesUnder(defender, attacker);
    }

    public static boolean passesUnder(LivingEntity defender, LivingEntity attacker) {
        if (!Config.LOW_BLOWS.get() || !(defender instanceof ServerPlayer player) || attacker == defender || player.isPassenger()) {
            return false;
        }
        float scale = player.getScale();
        if (player.isShiftKeyDown() || player.isCrouching() || player.getBbHeight() < CROUCHED_HEIGHT * scale) {
            return false;
        }
        double hip = HIP * scale;
        // (los que se arrastran llevan la postura tumbada y una caja baja; por si otro mod solo cambia la postura, se mira también)
        double height = attacker.getBbHeight() * STRIKE_HEIGHT;
        if (attacker.getPose() == Pose.SWIMMING && !attacker.isInWater() || Knockdown.isDown(attacker)) {
            height = Math.min(height, 0.45 * attacker.getScale());
        }
        return height < hip && attacker.getY() + height - player.getY() < hip;
    }

    // Estaba cubierto y el golpe entró por abajo: que se vea y se entienda por qué
    static void warn(ServerPlayer player, DamageSource source) {
        ServerLevel level = player.serverLevel();
        Vec3 at = player.position();
        Vec3 from = source.getSourcePosition();
        if (from != null) {
            Vec3 toward = new Vec3(from.x - at.x, 0.0, from.z - at.z);
            if (toward.lengthSqr() > 1.0E-4) {
                at = at.add(toward.normalize().scale(0.35));
            }
        }
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y + 0.35, at.z, 8, 0.15, 0.1, 0.15, 0.2);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.PLAYERS, 0.9f, 0.7f);
        player.displayClientMessage(Component.translatable("comfyscombat.guard.low"), true);
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            ComfysCombat.LOGGER.debug("[parry] golpe bajo de {}: pasa por debajo de la guardia", source.getEntity().getName().getString());
        }
    }

    // El escudo de Minecraft, lo mismo. El primero de todos: los demás (aguante, chispas, contraataque) ya lo ven como no bloqueado
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onShieldBlock(LivingShieldBlockEvent event) {
        if (event.getBlocked() && event.getEntity() instanceof ServerPlayer player && passesUnder(player, event.getDamageSource())) {
            event.setBlocked(false);
            warn(player, event.getDamageSource());
        }
    }
}
