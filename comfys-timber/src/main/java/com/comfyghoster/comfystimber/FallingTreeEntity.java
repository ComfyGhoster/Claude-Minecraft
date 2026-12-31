package com.comfyghoster.comfystimber;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

// EL ÁRBOL CAYENDO: una entidad que lleva los bloques del árbol (sus posiciones respecto al corte) y gira de una pieza alrededor del
// borde de la base, como una bisagra: empieza despacio y se acelera (como un péndulo invertido: cuanto más alto el árbol, más lento al
// principio). Al chocar con el suelo (o con otro árbol o un bloque) rebota un poco, vuelve a caer y se queda; entonces suelta los botines
// de cada bloque donde ha acabado y desaparece. A lo que pilla debajo le hace daño y lo empuja.
// El servidor hace la física y manda el ángulo; el cliente lo dibuja (FallingTreeRenderer) y pone polvo, hojas y el temblor al caer
public class FallingTreeEntity extends Entity implements IEntityWithComplexSpawn {
    // Un bloque del árbol: dónde estaba respecto al corte, qué era y si es tronco
    public record Part(BlockPos offset, BlockState state, boolean log) {
    }

    private static final EntityDataAccessor<Float> ANGLE = SynchedEntityData.defineId(FallingTreeEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> LANDED = SynchedEntityData.defineId(FallingTreeEntity.class, EntityDataSerializers.BOOLEAN);
    private static final float MAX_ANGLE = Mth.HALF_PI + 0.45f;

    private BlockPos origin = BlockPos.ZERO;
    private Direction dir = Direction.NORTH;
    private List<Part> parts = new ArrayList<>();
    // Cuánto bajan los bloques respecto a su sitio (el tocón es más bajo que un bloque)
    private float shift;
    private UUID chopper;
    private ItemStack tool = ItemStack.EMPTY;
    private float height = 1.0f;

    // Física (servidor)
    private float vel = 0.004f;
    private boolean impacted;
    private float stopAngle;
    private int settle;
    private boolean finished;
    private final Set<Integer> hurt = new HashSet<>();
    private int age;

    // Cliente: el ángulo anterior (para suavizar entre ticks) y si ya se vio el golpe
    public float angleO;
    public boolean landedSeen;

    public FallingTreeEntity(EntityType<? extends FallingTreeEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public FallingTreeEntity(Level level, BlockPos origin, Vec3 pivot, float shift, Direction dir, List<Part> parts, UUID chopper,
            ItemStack tool) {
        this(ComfysTimber.FALLING_TREE.get(), level);
        this.origin = origin;
        this.dir = dir;
        this.parts = parts;
        this.chopper = chopper;
        this.tool = tool;
        this.shift = shift;
        setPos(pivot);
        computeHeight();
    }

    private void computeHeight() {
        float h = 1.0f;
        for (Part p : parts) {
            h = Math.max(h, p.offset.getY() + 1.0f);
        }
        height = h;
    }

    public List<Part> parts() {
        return parts;
    }

    public Direction dir() {
        return dir;
    }

    public BlockPos origin() {
        return origin;
    }

    public float shift() {
        return shift;
    }

    public float angle() {
        return entityData.get(ANGLE);
    }

    public boolean landed() {
        return entityData.get(LANDED);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(ANGLE, 0.0f);
        builder.define(LANDED, false);
    }

    // Dónde queda el centro de un bloque del árbol con el árbol girado "angle" (radianes) hacia "dir"
    public Vec3 rotated(Part part, float angle) {
        Vec3 pivot = position();
        double rx = origin.getX() + part.offset.getX() + 0.5 - pivot.x;
        double ry = origin.getY() + part.offset.getY() + 0.5 + shift - pivot.y;
        double rz = origin.getZ() + part.offset.getZ() + 0.5 - pivot.z;
        double dx = dir.getStepX();
        double dz = dir.getStepZ();
        double f = rx * dx + rz * dz;
        double s = rx * -dz + rz * dx;
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double f2 = f * cos + ry * sin;
        double u2 = -f * sin + ry * cos;
        return new Vec3(pivot.x + dx * f2 - dz * s, pivot.y + u2, pivot.z + dz * f2 + dx * s);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            angleO = angle();
            if (landed() && !landedSeen) {
                landedSeen = true;
                com.comfyghoster.comfystimber.client.ClientTimber.onTreeLanded(this);
            }
            return;
        }
        age++;
        if (parts.isEmpty() || age > 400) {
            finish();
            return;
        }
        float angle = angle();
        float alpha = 0.12f / height * Mth.sin(Math.max(angle, 0.03f)) + 0.0006f;
        if (!impacted) {
            vel += alpha;
            float next = Math.min(angle + vel, MAX_ANGLE);
            if (collides(next) || next >= MAX_ANGLE) {
                impacted = true;
                stopAngle = collides(next) ? angle : next;
                vel = -vel * 0.22f;
                entityData.set(ANGLE, stopAngle);
                entityData.set(LANDED, true);
                land();
            } else {
                if (age % 8 == 0) {
                    level().playSound(null, blockPosition(), SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.7f, 0.45f + angle * 0.2f);
                }
                entityData.set(ANGLE, next);
                if (next > 0.35f) {
                    hurtBelow(next);
                }
            }
        } else {
            vel += alpha;
            float next = angle + vel;
            if (next >= stopAngle) {
                next = stopAngle;
                vel = 0.0f;
                settle++;
            }
            entityData.set(ANGLE, next);
            if (settle > 12) {
                finish();
            }
        }
    }

    // ¿Algún tronco (de los de arriba) se mete en un bloque sólido con este ángulo?
    private boolean collides(float angle) {
        for (Part part : parts) {
            if (!part.log || part.offset.getY() < 2) {
                continue;
            }
            BlockPos at = BlockPos.containing(rotated(part, angle));
            BlockState there = level().getBlockState(at);
            if (!there.isAir() && there.blocksMotion() && !Trees.isLeaves(there) && !there.canBeReplaced()) {
                return true;
            }
        }
        return false;
    }

    // Lo que pilla debajo: daño y empujón (una vez a cada uno)
    private void hurtBelow(float angle) {
        float damage = Config.FALL_DAMAGE.get().floatValue();
        if (damage <= 0.0f) {
            return;
        }
        AABB box = null;
        for (Part part : parts) {
            if (part.log && part.offset.getY() >= 2) {
                Vec3 c = rotated(part, angle);
                AABB b = new AABB(c.x - 0.6, c.y - 0.6, c.z - 0.6, c.x + 0.6, c.y + 0.6, c.z + 0.6);
                box = box == null ? b : box.minmax(b);
            }
        }
        if (box == null) {
            return;
        }
        for (LivingEntity victim : level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (hurt.add(victim.getId())) {
                victim.hurt(level().damageSources().fallingBlock(this), damage);
                victim.push(dir.getStepX() * 0.7, 0.25, dir.getStepZ() * 0.7);
            }
        }
    }

    private void land() {
        level().playSound(null, blockPosition(), SoundEvents.GENERIC_BIG_FALL, SoundSource.BLOCKS, 2.0f, 0.55f);
        level().playSound(null, blockPosition(), SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 2.0f, 0.5f);
        level().playSound(null, blockPosition(), SoundEvents.AZALEA_LEAVES_BREAK, SoundSource.BLOCKS, 1.5f, 0.7f);
    }

    // Suelta los botines de cada bloque donde ha quedado y desaparece
    private void finish() {
        if (finished || !(level() instanceof ServerLevel server)) {
            return;
        }
        finished = true;
        Player player = chopper == null ? null : server.getPlayerByUUID(chopper);
        float angle = angle();
        for (Part part : parts) {
            BlockPos at = BlockPos.containing(rotated(part, angle));
            for (int up = 0; up < 3 && !server.getBlockState(at).canBeReplaced(); up++) {
                at = at.above();
            }
            ServerTimber.dropBlock(server, part.state, at, part.log ? player : null, part.log ? tool : ItemStack.EMPTY);
        }
        discard();
    }

    @Override
    public void remove(RemovalReason reason) {
        // (si el chunk se descarga a mitad de la caída, que no se pierda la madera)
        if (!level().isClientSide && !finished && reason != RemovalReason.DISCARDED) {
            finish();
        }
        super.remove(reason);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(height + 2.0);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(origin);
        buf.writeEnum(dir);
        buf.writeFloat(shift);
        buf.writeVarInt(parts.size());
        for (Part p : parts) {
            buf.writeVarInt(p.offset.getX());
            buf.writeVarInt(p.offset.getY());
            buf.writeVarInt(p.offset.getZ());
            buf.writeVarInt(Block.getId(p.state));
            buf.writeBoolean(p.log);
        }
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        origin = buf.readBlockPos();
        dir = buf.readEnum(Direction.class);
        shift = buf.readFloat();
        int n = buf.readVarInt();
        List<Part> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            BlockPos off = new BlockPos(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
            list.add(new Part(off, Block.stateById(buf.readVarInt()), buf.readBoolean()));
        }
        parts = list;
        computeHeight();
    }
}
