package com.comfyghoster.comfysterrain.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

// FUMAROLA: una grieta de basalto por la que sale humo caliente (y a veces un siseo). Sirve de "chimenea" natural para las
// formaciones de lava sin usar fogatas escondidas. Solo echa humo si encima hay aire
public class FumaroleBlock extends Block {
    public FumaroleBlock(Properties props) {
        super(props);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource rnd) {
        if (!level.getBlockState(pos.above()).isAir()) {
            return;
        }
        double x = pos.getX() + 0.5 + (rnd.nextDouble() - 0.5) * 0.4;
        double y = pos.getY() + 1.02;
        double z = pos.getZ() + 0.5 + (rnd.nextDouble() - 0.5) * 0.4;
        // Columna de humo que se ve de lejos (como la de una fogata) y vapor bajo
        if (rnd.nextFloat() < 0.55f) {
            level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, x, y, z, (rnd.nextDouble() - 0.5) * 0.01, 0.06 + rnd.nextDouble() * 0.03,
                    (rnd.nextDouble() - 0.5) * 0.01);
        }
        if (rnd.nextFloat() < 0.3f) {
            level.addParticle(ParticleTypes.LARGE_SMOKE, x, y, z, 0.0, 0.04, 0.0);
        }
        if (rnd.nextFloat() < 0.08f) {
            level.addParticle(ParticleTypes.WHITE_ASH, x, y + 0.3, z, 0.0, 0.0, 0.0);
        }
        if (rnd.nextInt(160) == 0) {
            level.playLocalSound(x, y, z, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.18f, 0.5f + rnd.nextFloat() * 0.3f, false);
        }
    }
}
