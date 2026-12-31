package com.comfyghoster.comfysspawn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

// Los DATOS de la gran puerta (una "BlockEntity" = un bloque que guarda información propia):
//  - open: si está abierta (o abriéndose) o cerrada (o cerrándose)
//  - changeTime: el tick del mundo en que empezó el último movimiento
//  - from: cuánto estaba abierta (0 = cerrada, 1 = abierta) cuando empezó ese movimiento (por si la cierras a medio abrir)
// Con esos tres datos, servidor y clientes calculan EXACTAMENTE lo mismo en cada momento, sin mandar nada más por la red
public class GranPuertaBlockEntity extends BlockEntity {
    // Cuánto dura el movimiento (ticks; 20 = 1 segundo) y el "desatranque" del principio, cuando la puerta tiembla antes de ceder
    public static final int DURATION = 90;
    public static final int SHUDDER = 12;
    // Ángulo de cada hoja abierta del todo (90 = pegada a la pared del pasillo)
    public static final float MAX_ANGLE = 90.0f;

    private boolean open;
    private long changeTime = -100000L;
    private float from;
    // Solo en el cliente: hasta qué tick ya se lanzaron los efectos (sonidos, polvo), para no repetirlos
    private long lastFx = Long.MAX_VALUE;

    public GranPuertaBlockEntity(BlockPos pos, BlockState state) {
        super(ComfysSpawn.GRAN_PUERTA_ENTITY.get(), pos, state);
    }

    public boolean isOpen() {
        return open;
    }

    // ---------------------------------------------------------------- la curva de la animación

    // Cuánto está abierta en un momento dado (0..1). partialTick = la fracción entre dos ticks, para que se vea suave a 60+ fps
    public float amount(float partialTick) {
        if (level == null) {
            return open ? 1.0f : 0.0f;
        }
        float elapsed = (float) (level.getGameTime() - changeTime) + partialTick;
        float target = open ? 1.0f : 0.0f;
        return from + (target - from) * curve(elapsed / DURATION);
    }

    // La forma del movimiento ("easing"), de 0 a 1:
    //  1) un temblor pequeño al principio (la puerta pesada se desatranca)
    //  2) arranca despacio, acelera, y frena despacio (curva "smootherstep": ease in/out)
    //  3) al final da un pequeño rebote, como si topara con la pared y se asentara
    public static float curve(float t) {
        if (t <= 0.0f) {
            return 0.0f;
        }
        if (t >= 1.0f) {
            return 1.0f;
        }
        float s = (float) SHUDDER / DURATION;
        if (t < s) {
            float k = t / s;
            return 0.012f * Mth.sin(k * Mth.PI * 5.0f) * (1.0f - k);
        }
        float u = (t - s) / (1.0f - s);
        float smooth = u * u * u * (u * (u * 6.0f - 15.0f) + 10.0f);
        float bounce = Mth.clamp((u - 0.8f) / 0.2f, 0.0f, 1.0f);
        return smooth - 0.03f * Mth.sin(bounce * Mth.PI);
    }

    // ---------------------------------------------------------------- abrir / cerrar (solo en el servidor)

    public void toggle() {
        if (level == null || level.isClientSide) {
            return;
        }
        from = Mth.clamp(amount(0.0f), 0.0f, 1.0f);
        open = !open;
        changeTime = level.getGameTime();
        setChanged();
        // Manda los datos nuevos a los clientes que ven la puerta (getUpdatePacket)
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // El servidor quita los huecos invisibles cuando la puerta ya va por más de la mitad al abrirse, y los pone cuando va por la
    // mitad al cerrarse (así no te quedas encerrado dentro de un hueco si estabas en el umbral)
    public static void serverTick(Level level, BlockPos pos, BlockState state, GranPuertaBlockEntity door) {
        float a = door.amount(0.0f);
        boolean passable = state.getValue(GranPuertaBlock.OPEN);
        Direction facing = state.getValue(GranPuertaBlock.FACING);
        if (door.open && !passable && a > 0.55f) {
            level.setBlock(pos, state.setValue(GranPuertaBlock.OPEN, true), Block.UPDATE_ALL);
            GranPuertaBlock.clearGap(level, pos, facing);
        } else if (!door.open && passable && a < 0.5f) {
            level.setBlock(pos, state.setValue(GranPuertaBlock.OPEN, false), Block.UPDATE_ALL);
            GranPuertaBlock.fillGap(level, pos, facing);
        }
    }

    // ---------------------------------------------------------------- efectos (solo en el cliente)

    // Cada tick, mientras la puerta se mueve: crujidos de madera, arrastre de piedra, polvo y tierra que caen del dintel, y la
    // sacudida de cámara (DoorShake). Lo hace cada cliente por su cuenta con el mismo reloj, así todos lo ven a la vez
    public static void clientTick(Level level, BlockPos pos, BlockState state, GranPuertaBlockEntity door) {
        long elapsed = level.getGameTime() - door.changeTime;
        if (elapsed < 0 || elapsed > DURATION + 4) {
            door.lastFx = elapsed;
            return;
        }
        long start = door.lastFx < elapsed && door.lastFx >= -1 ? door.lastFx + 1 : elapsed;
        for (long e = start; e <= elapsed; e++) {
            effects(level, pos, state, door, (int) e);
        }
        door.lastFx = elapsed;
    }

    private static void effects(Level level, BlockPos pos, BlockState state, GranPuertaBlockEntity door, int e) {
        RandomSource rnd = level.random;
        Vec3 c = Vec3.atBottomCenterOf(pos);
        Direction facing = state.getValue(GranPuertaBlock.FACING);
        Direction side = facing.getClockWise();
        Vec3 mid = c.add(0, GranPuertaBlock.HEIGHT / 2.0, 0);
        if (e == 0) {
            // El desatranque: un golpe seco de madera
            sound(level, mid, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.7f, 0.5f);
            sound(level, mid, SoundEvents.WOOD_BREAK, 1.0f, 0.5f);
            DoorShake.request(mid, 0.5f);
        }
        boolean moving = e >= SHUDDER && e < DURATION - 6;
        if (moving) {
            // Arrastre de piedra y crujidos de madera y raíces, a ritmo irregular
            if ((e - SHUDDER) % 16 == 0) {
                sound(level, mid, SoundEvents.GRINDSTONE_USE, 0.9f, 0.42f + rnd.nextFloat() * 0.08f);
            }
            if ((e - SHUDDER) % 11 == 5) {
                sound(level, mid, SoundEvents.ROOTED_DIRT_BREAK, 0.7f, 0.55f + rnd.nextFloat() * 0.1f);
            }
            if ((e - SHUDDER) % 23 == 9) {
                sound(level, mid, SoundEvents.WOOD_STEP, 1.0f, 0.4f);
            }
            DoorShake.request(mid, 0.22f);
        }
        if (e >= 0 && e < DURATION - 4) {
            // El polvo: tierra y gravilla que caen del dintel y del techo del pasillo (más al principio)
            int count = e < SHUDDER + 20 ? 3 : 1;
            for (int i = 0; i < count; i++) {
                double w = (rnd.nextDouble() - 0.5) * (GranPuertaBlock.HALF_WIDTH * 2 + 1);
                double depth = (rnd.nextDouble() - 0.5) * 2.0;
                Vec3 p = c.add(side.getStepX() * w + facing.getStepX() * depth, GranPuertaBlock.HEIGHT + 0.9,
                        side.getStepZ() * w + facing.getStepZ() * depth);
                BlockState dust = rnd.nextBoolean() ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
                level.addParticle(new BlockParticleOption(ParticleTypes.FALLING_DUST, dust), p.x, p.y, p.z, 0, 0, 0);
            }
            // Y trocitos de musgo y tierra que levanta el borde de las hojas al arrastrarse por el suelo
            if (moving && rnd.nextInt(2) == 0) {
                double w = (rnd.nextBoolean() ? 1 : -1) * (0.6 + rnd.nextDouble() * 1.8);
                Vec3 p = c.add(side.getStepX() * w, 0.1, side.getStepZ() * w);
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MOSS_BLOCK.defaultBlockState()), p.x, p.y, p.z,
                        facing.getStepX() * 0.05, 0.12, facing.getStepZ() * 0.05);
            }
        }
        if (e == DURATION - 8) {
            // El final: la hoja pesada topa y se asienta (golpe grave y una nube de polvo)
            sound(level, mid, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 1.0f, 0.35f);
            sound(level, mid, SoundEvents.STONE_PLACE, 1.0f, 0.5f);
            DoorShake.request(mid, 0.9f);
            for (int i = 0; i < 24; i++) {
                double w = (rnd.nextDouble() - 0.5) * 5.0;
                Vec3 p = c.add(side.getStepX() * w, rnd.nextDouble() * 0.4, side.getStepZ() * w);
                level.addParticle(ParticleTypes.POOF, p.x, p.y, p.z, (rnd.nextDouble() - 0.5) * 0.05, 0.02, (rnd.nextDouble() - 0.5) * 0.05);
            }
        }
    }

    private static void sound(Level level, Vec3 p, SoundEvent sound, float volume, float pitch) {
        level.playLocalSound(p.x, p.y, p.z, sound, SoundSource.BLOCKS, volume, pitch, false);
    }

    // ---------------------------------------------------------------- guardar y sincronizar

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("open", open);
        tag.putLong("changeTime", changeTime);
        tag.putFloat("from", from);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        open = tag.getBoolean("open");
        long newTime = tag.contains("changeTime") ? tag.getLong("changeTime") : -100000L;
        if (newTime != changeTime) {
            // Un movimiento nuevo: los efectos empiezan desde su primer tick
            lastFx = -1;
        }
        changeTime = newTime;
        from = tag.getFloat("from");
    }

    // Lo que se manda a los clientes al cargar el trozo de mundo y en cada cambio
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
