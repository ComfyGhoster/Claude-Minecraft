package com.comfyghoster.comfystales;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.network.PacketDistributor;

// "Raíces" (activa del Elfo): las raíces brotan del suelo alrededor y atrapan a los enemigos cercanos.
// - Atrapa: monstruos, y cualquier criatura que esté atacando al elfo. Nunca a sus mascotas, a los aldeanos ni a sus
//   aliados. A otros jugadores, solo si el servidor tiene el PvP activado.
// - Atrapados (efecto Enraizado) 3 s; los jefes (Wither, Dragón y los de otros mods con la etiqueta c:bosses), solo 1 s.
// - Recarga: 45 s.
public final class ElfRoots implements ActiveAbility {
    public static final String ID = "roots";
    private static final double RADIUS = 5.0;
    private static final int ROOT_TICKS = 60;
    private static final int BOSS_ROOT_TICKS = 20;
    private static final int COOLDOWN_TICKS = 45 * 20;

    @Override
    public int cooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    public void cast(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();

        // Una onda de tierra y raíces que sale del elfo hacia fuera
        BlockParticleOption dirt = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState());
        BlockParticleOption roots = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MANGROVE_ROOTS.defaultBlockState());
        for (double r = 1.0; r <= RADIUS; r += 1.0) {
            int points = (int) (r * 7);
            for (int i = 0; i < points; i++) {
                float angle = i * Mth.TWO_PI / points;
                level.sendParticles(i % 3 == 0 ? roots : dirt, x + Mth.cos(angle) * r, y + 0.1, z + Mth.sin(angle) * r,
                        2, 0.1, 0.05, 0.1, 0.15);
            }
        }
        level.playSound(null, x, y, z, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.PLAYERS, 1.2f, 0.6f);
        level.playSound(null, x, y, z, SoundEvents.MANGROVE_ROOTS_PLACE, SoundSource.PLAYERS, 1.0f, 0.7f);

        AABB area = player.getBoundingBox().inflate(RADIUS, 2.0, RADIUS);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, target -> canRoot(player, target))) {
            if (target.distanceToSqr(player) > RADIUS * RADIUS) {
                continue;
            }
            boolean boss = target.getType().is(Tags.EntityTypes.BOSSES);
            int ticks = boss ? BOSS_ROOT_TICKS : ROOT_TICKS;
            // Sin partículas de efecto (ya se ven las raíces), con su icono si es un jugador
            target.addEffect(new MobEffectInstance(ModEffects.ROOTED, ticks, 0, false, false, true), player);
            // (los inmunes a los efectos no quedan atrapados: tampoco se les dibujan las raíces)
            if (!target.hasEffect(ModEffects.ROOTED)) {
                continue;
            }
            target.setDeltaMovement(0.0, Math.min(target.getDeltaMovement().y, 0.0), 0.0);
            target.hurtMarked = true;
            level.sendParticles(roots, target.getX(), target.getY() + 0.2, target.getZ(), 12,
                    target.getBbWidth() * 0.5, 0.2, target.getBbWidth() * 0.5, 0.1);
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.HANGING_ROOTS_PLACE,
                    SoundSource.PLAYERS, 1.0f, 0.8f);
            // Que todos los que lo ven dibujen las raíces en sus pies
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(target, new RacePayloads.Rooted(target.getId(), ticks));
        }
    }

    private static boolean canRoot(ServerPlayer caster, LivingEntity target) {
        if (target == caster || !target.isAlive() || target instanceof ArmorStand || target.isSpectator()
                || target instanceof AbstractVillager || caster.isAlliedTo(target)) {
            return false;
        }
        if (target instanceof OwnableEntity ownable && caster.getUUID().equals(ownable.getOwnerUUID())) {
            return false;
        }
        if (target instanceof Player other) {
            return caster.server.isPvpAllowed() && caster.canHarmPlayer(other);
        }
        // Monstruos, o cualquier criatura que le esté atacando
        return target instanceof Enemy || (target instanceof Mob mob && mob.getTarget() == caster);
    }
}
