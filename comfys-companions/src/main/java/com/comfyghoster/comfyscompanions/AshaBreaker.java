package com.comfyghoster.comfyscompanions;

import java.util.UUID;

import javax.annotation.Nullable;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

// Rompe un bloque igual que un jugador con la mano vacía: la rotura es PROGRESIVA (con la misma velocidad que tendría un
// jugador, según la dureza del bloque), se ven las grietas, suena el golpe cada 4 ticks y el brazo se balancea.
//
// El golpe final lo da un jugador FALSO colocado donde está Asha. Así Minecraft lanza el evento de "jugador rompe bloque"
// (BlockEvent.BreakEvent) con un jugador de verdad: es lo que necesitan Tree Physics y Sable para tumbar el árbol, y
// cualquier otro mod que reaccione a que se rompa un bloque (protecciones, etc.). Si rompiéramos el bloque a lo bruto
// (level.destroyBlock con un mob), esos mods no se enterarían.
public final class AshaBreaker {
    // Alcance de un jugador en supervivencia (bloques)
    public static final double REACH = 4.5;

    private static final GameProfile PROFILE = new GameProfile(UUID.nameUUIDFromBytes("comfyscompanions:asha".getBytes()), "[Asha]");

    public enum Result { WORKING, BROKEN, FAILED }

    private final CompanionEntity asha;
    @Nullable
    private BlockPos pos;
    @Nullable
    private Vec3 worldCenter;
    private float progress;
    private int ticks;
    private int lastStage = -1;

    public AshaBreaker(CompanionEntity asha) {
        this.asha = asha;
    }

    public boolean isActive() {
        return pos != null;
    }

    @Nullable
    public BlockPos pos() {
        return pos;
    }

    // Empieza a romper el bloque "pos" (en un sub-nivel de Sable es la posición dentro del sub-nivel). "worldCenter" es
    // dónde está de verdad en el mundo, para mirar, medir el alcance y reproducir el sonido
    public void start(BlockPos pos, Vec3 worldCenter) {
        cancel();
        this.pos = pos;
        this.worldCenter = worldCenter;
        this.progress = 0.0f;
        this.ticks = 0;
        this.lastStage = -1;
    }

    // Abandona el bloque actual (quita las grietas)
    public void cancel() {
        if (pos != null && asha.level() instanceof ServerLevel level) {
            level.destroyBlockProgress(asha.getId(), pos, -1);
        }
        pos = null;
        worldCenter = null;
        progress = 0.0f;
    }

    // Un tick de trabajo. Devuelve BROKEN cuando el bloque se ha roto, FAILED si ya no se puede romper
    public Result tick() {
        if (pos == null || worldCenter == null || !(asha.level() instanceof ServerLevel level)) {
            return Result.FAILED;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0f) {
            cancel();
            return Result.FAILED;
        }
        FakePlayer fake = fakePlayer(level, asha);
        // Igual que cuando pica un jugador: velocidad según el bloque y lo que lleva en la mano (nada)
        progress += state.getDestroyProgress(fake, level, pos);
        ticks++;

        // El brazo se balancea mientras trabaja (la animación de golpear dura unos 6 ticks)
        asha.doSwing();
        // El golpe sobre el bloque suena cada 4 ticks, como en el cliente del jugador
        if (ticks % 4 == 1) {
            SoundType sound = state.getSoundType(level, pos, asha);
            level.playSound(null, worldCenter.x, worldCenter.y, worldCenter.z, sound.getHitSound(), SoundSource.BLOCKS,
                    (sound.getVolume() + 1.0f) / 8.0f, sound.getPitch() * 0.5f);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), worldCenter.x, worldCenter.y, worldCenter.z,
                    2, 0.25, 0.25, 0.25, 0.02);
        }
        // Las grietas (10 fases) las ven los jugadores cercanos
        int stage = (int) (progress * 10.0f);
        if (stage != lastStage) {
            lastStage = stage;
            level.destroyBlockProgress(asha.getId(), pos, Math.min(stage, 9));
        }
        if (progress < 1.0f) {
            return Result.WORKING;
        }

        level.destroyBlockProgress(asha.getId(), pos, -1);
        BlockPos target = pos;
        pos = null;
        worldCenter = null;
        // No rompe nada dentro de la protección del punto de aparición del servidor
        if (level.getServer().isUnderSpawnProtection(level, target, fake)) {
            return Result.FAILED;
        }
        return fake.gameMode.destroyBlock(target) ? Result.BROKEN : Result.FAILED;
    }

    // El jugador falso, puesto exactamente donde está Asha, mirando hacia donde mira ella y con la mano vacía
    public static FakePlayer fakePlayer(ServerLevel level, CompanionEntity asha) {
        FakePlayer fake = FakePlayerFactory.get(level, PROFILE);
        fake.moveTo(asha.getX(), asha.getY(), asha.getZ(), asha.getYRot(), asha.getXRot());
        fake.setOnGround(asha.onGround());
        fake.setShiftKeyDown(false);
        // Con lo mismo que lleva Asha en la mano (el mismo objeto: así el pico se gasta de verdad). Al talar o cortar paja
        // ya tiene la mano vacía, y entonces el jugador falso también
        ItemStack held = asha.getMainHandItem();
        if (fake.getItemInHand(InteractionHand.MAIN_HAND) != held) {
            fake.setItemInHand(InteractionHand.MAIN_HAND, held.isEmpty() ? ItemStack.EMPTY : held);
        }
        return fake;
    }
}
