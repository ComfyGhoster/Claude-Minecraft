package com.comfyghoster.comfyscombat;

import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.neoforged.neoforge.network.PacketDistributor;

// QUITARSE DE ENCIMA AL QUE SE TE HA SUBIDO (el zombi agarrado a la cabeza de Comfy's Scary Monsters), con lo que lleves en la mano: cada arma a su
// manera (client.ShakeAnimations), y el enemigo sale despedido hacia donde va ese golpe. Es solo el gesto y el empujón: no hace daño.
// Scary Monsters lo pide por CombatApi y, en el tick del impacto, suelta al zombi con la velocidad que se le dice aquí
public final class ShakeOff {
    private ShakeOff() {
    }

    // Lo que le toca según lo que lleva: manda la mano principal; sin arma en ella, el escudo de la otra; si no, a mano
    public static Strike strikeFor(Player player) {
        ItemStack main = player.getMainHandItem();
        if (Weapons.isTridentWeapon(main)) {
            return Strike.SHAKE_TRIDENT;
        }
        if (Weapons.isMaceWeapon(main)) {
            return Strike.SHAKE_MACE;
        }
        if (Swords.isSword(main)) {
            return Strike.SHAKE_SWORD;
        }
        if (Swords.isAxe(main)) {
            return Strike.SHAKE_AXE;
        }
        if (Weapons.isPickaxe(main)) {
            return Strike.SHAKE_PICK;
        }
        if (Weapons.isShovel(main)) {
            return Strike.SHAKE_SHOVEL;
        }
        if (Weapons.isHoe(main)) {
            return Strike.SHAKE_HOE;
        }
        if (main.getItem() instanceof ProjectileWeaponItem) {
            return Strike.SHAKE_BOW;
        }
        return Weapons.isShield(main) || Weapons.isShield(player.getOffhandItem()) ? Strike.SHAKE_SHIELD : Strike.SHAKE_FISTS;
    }

    // Hacia dónde sale: { al frente, arriba, a la izquierda } (bloques por tick), el mismo camino que hace el arma
    private static double[] launch(Strike strike) {
        return switch (strike) {
            // el tajo sube de izquierda a derecha
            case SHAKE_SWORD -> new double[] { 0.5, 0.5, -0.3 };
            // estampado contra el suelo, delante
            case SHAKE_AXE -> new double[] { 0.62, 0.06, 0.0 };
            // de un mazazo hacia el cielo
            case SHAKE_MACE -> new double[] { 0.3, 0.92, 0.0 };
            // como una horca: ensartado y lanzado lejos
            case SHAKE_TRIDENT -> new double[] { 0.85, 0.42, 0.0 };
            // enganchado por detrás y arrancado hacia delante y a un lado
            case SHAKE_PICK -> new double[] { 0.5, 0.14, 0.32 };
            // palazo de plano: sale por el lado
            case SHAKE_SHOVEL -> new double[] { 0.25, 0.34, 0.72 };
            // la vuelta entera: sale lanzado por la inercia
            case SHAKE_HOE -> new double[] { 0.62, 0.4, 0.42 };
            case SHAKE_SHIELD -> new double[] { 0.88, 0.36, 0.0 };
            case SHAKE_BOW -> new double[] { 0.62, 0.32, 0.0 };
            default -> new double[] { 0.72, 0.16, 0.0 };
        };
    }

    // El jugador empieza el gesto (lo ven todos, él también). { tick en que sale despedido, al frente, arriba, a la izquierda }
    public static double[] start(ServerPlayer player) {
        Strike strike = strikeFor(player);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new FistAnimPayload(player.getId(), FistAction.STRIKE.ordinal(), Combo.SHAKE_OFF.id, strike.ordinal() - Strike.SHAKE_SWORD.ordinal()));
        double[] to = launch(strike);
        double side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? -to[2] : to[2];
        return new double[] { strike.impact, to[0], to[1], side };
    }

    // El impacto: el sonido del arma, las chispas y la pausa
    public static void impact(ServerPlayer player, LivingEntity thrown) {
        Strike strike = strikeFor(player);
        SoundEvent sound = switch (strike) {
            case SHAKE_MACE -> SoundEvents.MACE_SMASH_AIR;
            case SHAKE_TRIDENT -> SoundEvents.TRIDENT_HIT;
            case SHAKE_SHIELD -> SoundEvents.SHIELD_BLOCK;
            case SHAKE_SWORD, SHAKE_AXE, SHAKE_HOE -> SoundEvents.PLAYER_ATTACK_SWEEP;
            case SHAKE_FISTS, SHAKE_BOW -> SoundEvents.PLAYER_ATTACK_KNOCKBACK;
            default -> SoundEvents.PLAYER_ATTACK_CRIT;
        };
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), sound, SoundSource.PLAYERS, 1.0f, 0.95f);
        var at = thrown.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 12, 0.3, 0.3, 0.3, 0.3);
        ServerHitStop.impact(player, List.of(thrown), 2, 2, false, 0.5);
    }
}
