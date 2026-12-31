package com.comfyghoster.comfyscombat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

// Los efectos propios de los combos de HERRAMIENTA y del ESCUDO EN LA MANO (en el servidor, desde ServerStrikes.swordStrike):
// - atraer al enganchado (el gancho de la azada, el arrancar del pico)
// - la palada: tierra del bloque de debajo lanzada hacia delante
// - LA PUERTA: el escudo se astilla en la cabeza del enemigo (astillas de tablones, crujido de madera), lo deja lento y mareado, y el
//   escudo pierde durabilidad y no puede bloquear un rato (no se rompe del todo)
final class ToolEffects {
    // La puerta: segundos de lentitud y de náuseas (estas, solo a jugadores: a los mobs no les hace nada)
    static final int DOOR_SLOW_TICKS = 50;
    static final int DOOR_NAUSEA_TICKS = 80;

    private ToolEffects() {
    }

    // Tira del golpeado hacia el jugador (fuerza en bloques por tick) y un poco hacia arriba
    static void pull(ServerPlayer player, LivingEntity target, double strength, double up) {
        Vec3 toPlayer = player.position().subtract(target.position());
        Vec3 flat = new Vec3(toPlayer.x, 0.0, toPlayer.z);
        double distance = flat.length();
        if (distance < 0.9) {
            return;
        }
        // (más cerca, menos tirón: que no lo traiga encima del jugador)
        double scale = strength * Math.min(1.0, (distance - 0.9) / 1.6);
        Vec3 pull = flat.normalize().scale(scale);
        Vec3 motion = target.getDeltaMovement();
        target.setDeltaMovement(motion.x * 0.3 + pull.x, Math.max(motion.y, up), motion.z * 0.3 + pull.z);
        target.hasImpulse = true;
        target.hurtMarked = true;
    }

    // La palada: un chorro de partículas del bloque que hay bajo los pies (o tierra) que sale hacia delante y arriba
    static void scoopDirt(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockState ground = level.getBlockState(player.blockPosition().below());
        if (ground.isAir() || ground.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) {
            ground = Blocks.DIRT.defaultBlockState();
        }
        Vec3 look = Vec3.directionFromRotation(0.0f, player.getYRot());
        BlockParticleOption dirt = new BlockParticleOption(ParticleTypes.BLOCK, ground);
        for (int i = 0; i < 4; i++) {
            double d = 0.6 + i * 0.45;
            level.sendParticles(dirt, player.getX() + look.x * d, player.getY() + 0.3 + i * 0.25, player.getZ() + look.z * d, 10, 0.25, 0.2,
                    0.25, 0.15);
        }
        level.sendParticles(ParticleTypes.POOF, player.getX() + look.x * 1.0, player.getY() + 0.2, player.getZ() + look.z * 1.0, 4, 0.3,
                0.05, 0.3, 0.02);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), ground.getSoundType(level, BlockPos.ZERO, player).getBreakSound(),
                SoundSource.PLAYERS, 1.0f, 0.8f);
    }

    // La puerta en la cabeza del golpeado: astillas, crujido, lento y mareado
    static void doorOnHead(ServerPlayer player, LivingEntity target) {
        ServerLevel level = player.serverLevel();
        double headY = target.getY() + target.getBbHeight() * 0.95;
        BlockParticleOption planks = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_PLANKS.defaultBlockState());
        level.sendParticles(planks, target.getX(), headY, target.getZ(), 40, 0.45, 0.25, 0.45, 0.25);
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, player.getMainHandItem().copyWithCount(1)), target.getX(), headY,
                target.getZ(), 14, 0.35, 0.2, 0.35, 0.18);
        level.sendParticles(ParticleTypes.CRIT, target.getX(), headY, target.getZ(), 10, 0.3, 0.2, 0.3, 0.3);
        level.playSound(null, target.getX(), headY, target.getZ(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.PLAYERS, 1.0f, 1.0f);
        level.playSound(null, target.getX(), headY, target.getZ(), SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 0.9f, 0.85f);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, DOOR_SLOW_TICKS, 2), player);
        if (target instanceof Player) {
            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, DOOR_NAUSEA_TICKS, 0), player);
        } else {
            // (a los mobs las náuseas no les hacen nada: en su lugar, un momento de debilidad)
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, DOOR_NAUSEA_TICKS, 0), player);
        }
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            ComfysCombat.LOGGER.debug("[Comfy's Combat] Puerta en la cabeza de {}: vida {}/{}, lentitud {} ticks", target.getName().getString(),
                    target.getHealth(), target.getMaxHealth(), DOOR_SLOW_TICKS);
        }
    }

    // El escudo tras la puerta: pierde durabilidad (sin romperse del todo) y no puede bloquear un rato
    static void doorWear(ServerPlayer player, ItemStack shield) {
        if (!shield.isDamageableItem()) {
            return;
        }
        int left = shield.getMaxDamage() - shield.getDamageValue() - 1;
        int wear = Math.min(Config.SHIELD_DOOR_DURABILITY.get(), Math.max(0, left));
        if (wear > 0) {
            shield.hurtAndBreak(wear, player, EquipmentSlot.MAINHAND);
        }
        int cooldown = (int) Math.round(Config.SHIELD_DOOR_COOLDOWN_SECONDS.get() * 20.0);
        if (cooldown > 0) {
            player.getCooldowns().addCooldown(shield.getItem(), cooldown);
        }
    }
}
