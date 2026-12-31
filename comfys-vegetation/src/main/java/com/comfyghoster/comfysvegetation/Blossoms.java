package com.comfyghoster.comfysvegetation;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

// LA FLOR LANZADORA (en el servidor). Agachado dentro de una flor (de pie en su bloque), la flor se CIERRA y empieza a cargar; al dejar
// de agacharse con la carga lista, la flor se abre de golpe y lanza al jugador hacia arriba (lo mueve su cliente: mensaje Launch).
// Después flota con los pétalos (Glide.PETALS), sin daño de caída
final class Blossoms {
    // Lo que tarda en cargarse (ticks agachado dentro)
    static final int CHARGE_TICKS = 10;
    private static final Map<UUID, Charge> CHARGES = new ConcurrentHashMap<>();

    private record Charge(Level level, BlockPos pos, int ticks) {
    }

    private Blossoms() {
    }

    static boolean isCharging(ServerLevel level, BlockPos pos) {
        for (Charge charge : CHARGES.values()) {
            if (charge.level == level && charge.pos.equals(pos)) {
                return true;
            }
        }
        return false;
    }

    static void tick(ServerPlayer player) {
        Charge charge = CHARGES.get(player.getUUID());
        BlockPos pos = player.blockPosition();
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(pos);
        boolean inside = Config.LAUNCH_BLOSSOMS.get() && state.getBlock() instanceof VegBlocks.LaunchBlossom && player.onGround()
                && Glide.mode(player) == Glide.NONE;
        if (inside && player.isCrouching()) {
            int ticks = charge != null && charge.pos.equals(pos) ? charge.ticks + 1 : 1;
            CHARGES.put(player.getUUID(), new Charge(level, pos, ticks));
            if (ticks == 1) {
                level.setBlock(pos, state.setValue(VegBlocks.LaunchBlossom.CLOSED, true), 3);
                level.playSound(null, pos, SoundEvents.BIG_DRIPLEAF_TILT_UP, SoundSource.BLOCKS, 0.8f, 1.3f);
            }
            if (ticks == CHARGE_TICKS) {
                // Lista: un tintineo de aviso y unas chispas
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.9f, 1.4f);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.0);
            }
            // Mientras carga, se mantiene cerrada (si no, la flor se vuelve a abrir sola en su tick)
            level.scheduleTick(pos, state.getBlock(), 6);
            return;
        }
        if (charge == null) {
            return;
        }
        CHARGES.remove(player.getUUID());
        BlockState now = level.getBlockState(charge.pos);
        if (now.getBlock() instanceof VegBlocks.LaunchBlossom) {
            level.setBlock(charge.pos, now.setValue(VegBlocks.LaunchBlossom.CLOSED, false), 3);
        }
        // Se levantó con la carga lista y sigue dentro: ¡lanzamiento!
        if (charge.ticks >= CHARGE_TICKS && charge.pos.equals(pos) && now.getBlock() instanceof VegBlocks.LaunchBlossom) {
            launch(player, charge.pos);
        }
    }

    static void launch(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        float power = Config.LAUNCH_POWER.get().floatValue();
        Glide.set(player, Glide.PETALS);
        PacketDistributor.sendToPlayer(player, new Payloads.Launch(power));
        level.playSound(null, pos, SoundEvents.BIG_DRIPLEAF_TILT_DOWN, SoundSource.BLOCKS, 1.0f, 0.7f);
        level.playSound(null, pos, SoundEvents.AZALEA_LEAVES_BREAK, SoundSource.BLOCKS, 1.0f, 0.8f);
        level.playSound(null, pos, SoundEvents.BREEZE_JUMP, SoundSource.BLOCKS, 0.7f, 1.2f);
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 24, 0.5, 0.4, 0.5, 0.05);
        level.sendParticles(ParticleTypes.POOF, pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5, 8, 0.3, 0.1, 0.3, 0.02);
    }
}
