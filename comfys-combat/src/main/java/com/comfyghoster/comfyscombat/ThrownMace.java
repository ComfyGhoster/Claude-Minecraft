package com.comfyghoster.comfyscombat;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

// El MAZO LANZADO (lanzamiento libre: botón derecho para alzarlo, clic izquierdo para lanzarlo). Es una entidad de verdad que LLEVA el mazo
// de verdad (el mismo objeto, con sus encantamientos, su durabilidad y su nombre): al lanzarlo sale de la mano y solo vuelve al inventario
// cuando alguien lo recoge. Golpea, REBOTA en lo que toca (con algo de azar) y se queda en el suelo esperando.
//
// Para que nunca se pierda ni se duplique:
// - El mazo solo existe en UN sitio a la vez: en la mano o dentro de esta entidad (al recogerlo, la entidad se vacía y desaparece en el mismo
//   instante, y solo si cabía en el inventario).
// - Se guarda con el mundo (con el mazo dentro) y no desaparece nunca con el tiempo; si su chunk se descarga, sigue ahí al volver.
// - No le hace nada el fuego, la lava, las explosiones ni los golpes. Si cae a la lava o al vacío, vuelve SOLO: al inventario del dueño si
//   está conectado (o a sus pies, como objeto que solo él puede coger y que no caduca, si lo lleva lleno); si no está, se queda en el último
//   sitio seguro en el que estuvo (o donde se lanzó).
// - No cruza portales. Si alguien lo borra con /kill, suelta el mazo como objeto.
// - Lo recoge el dueño (vivo o tras reaparecer, conectado cuando sea); los demás, solo pasado un buen rato (macePublicPickupSeconds).
// - En creativo el mazo NO sale de la mano: lo que vuela es una copia que no se puede recoger y que desaparece sola al pararse.
public class ThrownMace extends Projectile {
    private static final EntityDataAccessor<ItemStack> DATA_ITEM = SynchedEntityData.defineId(ThrownMace.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> DATA_RESTING = SynchedEntityData.defineId(ThrownMace.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> DATA_OWNER = SynchedEntityData.defineId(ThrownMace.class,
            EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Boolean> DATA_COPY = SynchedEntityData.defineId(ThrownMace.class, EntityDataSerializers.BOOLEAN);

    // Gravedad y rozamiento en el aire (por tick)
    private static final double GRAVITY = 0.06;
    private static final double DRAG = 0.99;
    // Por debajo de esta velocidad ya no hace daño al chocar con alguien (bloques por tick)
    private static final double HARMLESS_SPEED = 0.35;
    // Lo que tarda en poder recogerse tras lanzarlo (así no lo coges al soltarlo)
    private static final int PICKUP_DELAY = 12;
    // La copia de creativo: desaparece tras estar parada este tiempo
    private static final int COPY_LIFETIME_RESTING = 40;

    // El cliente marca su propio mazo con el contorno (lo pone Comfy's Combat al arrancar en el cliente: ver MaceFx)
    public static Predicate<ThrownMace> clientGlow = mace -> false;

    // Ticks desde que se lanzó / desde que se paró
    private int age;
    private int restingTicks;
    // La casilla de la barra de la que salió (al recogerlo vuelve a ella si está libre; -1 = cualquiera)
    private int homeSlot = -1;
    // El daño de ataque de quien lo lanzó, con el mazo aún en la mano (en el aire ya no lo lleva y su ataque vuelve a ser el del puño).
    // -1 = no se sabe (un mazo guardado con una versión anterior)
    private float thrownDamage = -1.0f;
    // El último sitio seguro en el que estuvo (en el suelo, sin lava) y desde dónde se lanzó
    @Nullable
    private Vec3 safePos;
    @Nullable
    private Vec3 origin;
    // El último al que golpeó y hasta cuándo no puede volver a golpearle (si no, al rebotar le daría dos veces)
    private int lastHitId = -1;
    private int lastHitUntil;
    // (en el cliente) el giro que lleva, para dibujarlo
    public float spin;
    public float spinO;

    public ThrownMace(EntityType<? extends ThrownMace> type, Level level) {
        super(type, level);
    }

    // Lanza "stack" (el mazo de verdad, ya fuera de la mano; en creativo, una copia) desde los ojos de "player", hacia donde mira
    public static ThrownMace shoot(ServerPlayer player, ItemStack stack, int homeSlot, boolean copy) {
        ThrownMace mace = new ThrownMace(ModEntities.THROWN_MACE.get(), player.level());
        mace.setOwner(player);
        mace.entityData.set(DATA_OWNER, Optional.of(player.getUUID()));
        mace.entityData.set(DATA_ITEM, stack);
        mace.entityData.set(DATA_COPY, copy);
        mace.homeSlot = homeSlot;
        // (el atributo se recalcula en el siguiente tick: aquí todavía cuenta el mazo)
        mace.thrownDamage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        Vec3 look = player.getLookAngle();
        Vec3 eye = player.getEyePosition();
        mace.setPos(eye.x + look.x * 0.4, eye.y - 0.25 + look.y * 0.4, eye.z + look.z * 0.4);
        double speed = Config.MACE_THROW_SPEED.get();
        Vec3 carried = player.getDeltaMovement();
        mace.setDeltaMovement(look.x * speed + carried.x * 0.5, look.y * speed + 0.08 + Math.max(0.0, carried.y) * 0.5,
                look.z * speed + carried.z * 0.5);
        mace.setYRot(player.getYRot());
        mace.origin = player.position();
        mace.safePos = player.onGround() ? player.position() : null;
        return mace;
    }

    // ¿Es el libro del Atlas? (suena a tapas, no a hierro, y pega lo suyo)
    public boolean isBook() {
        return Weapons.isBook(getItem());
    }

    // Derecho a ese enemigo, contando con lo que cae por el camino
    void aimAt(LivingEntity target) {
        Vec3 to = target.getBoundingBox().getCenter().subtract(position());
        double speed = getDeltaMovement().length();
        double time = to.length() / Math.max(0.1, speed);
        setDeltaMovement(to.normalize().scale(speed).add(0.0, GRAVITY * time * 0.5, 0.0));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_ITEM, ItemStack.EMPTY);
        builder.define(DATA_RESTING, false);
        builder.define(DATA_OWNER, Optional.empty());
        builder.define(DATA_COPY, false);
    }

    public ItemStack getItem() {
        return entityData.get(DATA_ITEM);
    }

    public boolean isResting() {
        return entityData.get(DATA_RESTING);
    }

    public boolean isCopy() {
        return entityData.get(DATA_COPY);
    }

    @Nullable
    public UUID getOwnerUUID() {
        return entityData.get(DATA_OWNER).orElse(null);
    }

    public int age() {
        return age;
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        if (level().isClientSide) {
            // (solo el giro para dibujarlo: la posición la manda el servidor)
            spinO = spin;
            if (!isResting()) {
                spin += 38.0f;
            }
            return;
        }
        ServerLevel level = (ServerLevel) level();
        if (getItem().isEmpty()) {
            discard();
            return;
        }
        // Al vacío o a la lava: vuelve solo (no se pierde nunca)
        if (getY() < level.getMinBuildHeight() - 4 || isInLava()) {
            rescue(level);
            return;
        }
        Vec3 v = getDeltaMovement();
        if (!isResting() && v.length() > HARMLESS_SPEED) {
            Vec3 from = position();
            Vec3 to = from.add(v);
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, this, from, to, getBoundingBox().expandTowards(v).inflate(0.6),
                    this::canHitEntity);
            if (hit != null) {
                hitEntity(level, hit.getEntity(), v);
                v = getDeltaMovement();
            }
        }
        // Un tridente colgado de un techo o una pared: lo tira (y el mazo pierde algo de fuerza)
        if (!isResting() && StuckTrident.knock(level, getBoundingBox().getCenter(), getBoundingBox().getCenter().add(v), v)) {
            v = v.scale(0.6);
        }
        // Cae y se mueve chocando con los bloques; en cada eje en el que choca, rebota (perdiendo velocidad, y algo de azar)
        v = v.add(0.0, -GRAVITY, 0.0);
        Vec3 before = position();
        move(MoverType.SELF, v);
        Vec3 moved = position().subtract(before);
        boolean hitX = Math.abs(moved.x - v.x) > 1.0E-4;
        boolean hitY = Math.abs(moved.y - v.y) > 1.0E-4;
        boolean hitZ = Math.abs(moved.z - v.z) > 1.0E-4;
        double bounce = Config.MACE_THROW_BOUNCE.get();
        double speed = v.length();
        if ((hitX || hitY || hitZ) && speed > 0.18 && !isResting()) {
            double jitter = 0.35 * speed;
            double nx = hitX ? -v.x * bounce : v.x * 0.8;
            double ny = hitY ? (v.y < 0.0 ? -v.y * bounce : -v.y * 0.3) : v.y;
            double nz = hitZ ? -v.z * bounce : v.z * 0.8;
            v = new Vec3(nx + (random.nextDouble() - 0.5) * jitter, ny + random.nextDouble() * jitter * 0.4,
                    nz + (random.nextDouble() - 0.5) * jitter);
            bounceFx(level, speed);
        } else {
            v = new Vec3(hitX ? 0.0 : v.x, hitY ? 0.0 : v.y, hitZ ? 0.0 : v.z);
        }
        if (onGround()) {
            v = new Vec3(v.x * 0.6, v.y, v.z * 0.6);
        } else {
            v = v.scale(isInWater() ? 0.8 : DRAG);
        }
        setDeltaMovement(v);
        // Parado en el suelo: se queda esperando (y si le quitan el suelo de debajo, vuelve a caer)
        boolean still = onGround() && v.horizontalDistanceSqr() < 0.0025 && Math.abs(v.y) < 0.12;
        if (still && !isResting()) {
            entityData.set(DATA_RESTING, true);
            setDeltaMovement(Vec3.ZERO);
            level.playSound(null, getX(), getY(), getZ(), isBook() ? SoundEvents.BOOK_PUT : SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, isBook() ? 1.0f : 0.35f, isBook() ? 0.8f : 1.4f);
        } else if (!onGround() && isResting()) {
            entityData.set(DATA_RESTING, false);
        }
        if (isResting()) {
            restingTicks++;
        } else {
            restingTicks = 0;
        }
        if (onGround() && !isInWater()) {
            safePos = position();
        }
        if (isCopy() && restingTicks > COPY_LIFETIME_RESTING) {
            discard();
        }
    }

    private void hitEntity(ServerLevel level, Entity entity, Vec3 v) {
        lastHitId = entity.getId();
        lastHitUntil = age + 10;
        if (!(entity instanceof LivingEntity target)) {
            return;
        }
        Entity owner = getOwner();
        double speed = v.length();
        float base = thrownDamage >= 0.0f ? thrownDamage : (float) Fencing.attackDamage(owner, 6.0);
        if (isBook()) {
            // (el libro no tiene daño de ataque: el de sus golpes, por dos)
            base = (float) (Config.SHIELD_HAND_DAMAGE.get() * 2.0) + Math.max(0.0f, base - 1.0f);
        }
        float damage = base * Config.MACE_THROW_DAMAGE_MULTIPLIER.get().floatValue()
                * (float) (0.5 + 0.5 * Math.min(1.0, speed / Config.MACE_THROW_SPEED.get()));
        DamageSource source = damageSources().thrown(this, owner == null ? this : owner);
        damage = EnchantmentHelper.modifyDamage(level, getItem(), target, source, damage);
        if (target.hurt(source, damage)) {
            double h = Math.sqrt(v.x * v.x + v.z * v.z);
            if (h > 1.0E-4) {
                target.knockback(0.7, -v.x / h, -v.z / h);
            }
            EnchantmentHelper.doPostAttackEffects(level, target, source);
            Vec3 c = target.getBoundingBox().getCenter();
            level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 10, 0.3, 0.3, 0.3, 0.3);
            level.playSound(null, c.x, c.y, c.z, isBook() ? SoundEvents.BOOK_PUT : SoundEvents.MACE_SMASH_AIR, SoundSource.PLAYERS, isBook() ? 1.6f : 1.0f, isBook() ? 0.6f : 1.0f);
            if (owner instanceof ServerPlayer player) {
                ServerHitStop.impact(player, java.util.List.of(target), 3, 2, false, 0.5);
            }
        }
        // Sale rebotado hacia atrás y hacia arriba, hacia un lado al azar
        double b = Math.max(0.2, Config.MACE_THROW_BOUNCE.get());
        setDeltaMovement(-v.x * 0.35 * b * 2.0 + (random.nextDouble() - 0.5) * 0.45, 0.28 + random.nextDouble() * 0.2,
                -v.z * 0.35 * b * 2.0 + (random.nextDouble() - 0.5) * 0.45);
    }

    private void bounceFx(ServerLevel level, double speed) {
        BlockPos below = BlockPos.containing(getX(), getY() - 0.2, getZ());
        BlockState state = level.getBlockState(below);
        if (state.isAir()) {
            state = level.getBlockState(blockPosition());
        }
        if (!state.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), getX(), getY() + 0.1, getZ(), (int) (6 + speed * 10), 0.2, 0.1,
                    0.2, 0.15);
        }
        level.playSound(null, getX(), getY(), getZ(), isBook() ? SoundEvents.BOOK_PUT : speed > 0.8 ? SoundEvents.MACE_SMASH_GROUND : SoundEvents.ANVIL_LAND, SoundSource.PLAYERS,
                (float) Mth.clamp(speed * 0.5, 0.15, 0.8), 1.2f + random.nextFloat() * 0.3f);
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (!super.canHitEntity(target) || !(target instanceof LivingEntity) || target.getId() == lastHitId && age < lastHitUntil) {
            return false;
        }
        Entity owner = getOwner();
        if (owner != null && target == owner) {
            return false;
        }
        if (owner instanceof ServerPlayer player && target instanceof LivingEntity living) {
            return ServerSpin.canHit(player, living);
        }
        return true;
    }

    // Vuelve solo (lava, vacío): al dueño si está conectado y vivo; si no, al último sitio seguro
    private void rescue(ServerLevel level) {
        if (isCopy()) {
            discard();
            return;
        }
        UUID ownerId = getOwnerUUID();
        ServerPlayer owner = ownerId == null ? null : level.getServer().getPlayerList().getPlayer(ownerId);
        if (owner != null && owner.isAlive()) {
            if (giveTo(owner)) {
                return;
            }
            // (inventario lleno: a sus pies, como objeto que solo él puede coger y que no caduca)
            ItemStack stack = takeItem();
            ItemEntity drop = new ItemEntity(owner.level(), owner.getX(), owner.getY() + 0.3, owner.getZ(), stack, 0.0, 0.1, 0.0);
            drop.setNoPickUpDelay();
            drop.setTarget(owner.getUUID());
            drop.setUnlimitedLifetime();
            owner.level().addFreshEntity(drop);
            discard();
            return;
        }
        Vec3 back = safePos != null ? safePos : origin;
        if (back == null || back.y < level.getMinBuildHeight()) {
            back = Vec3.atBottomCenterOf(level.getSharedSpawnPos());
        }
        setPos(back.x, back.y + 0.1, back.z);
        setDeltaMovement(Vec3.ZERO);
        clearFire();
        entityData.set(DATA_RESTING, true);
    }

    // Recogerlo: solo si cabe (a su casilla si está libre). true = ya está en el inventario y esta entidad desaparece
    private boolean giveTo(Player player) {
        ItemStack stack = getItem().copy();
        if (stack.isEmpty()) {
            discard();
            return false;
        }
        Inventory inventory = player.getInventory();
        boolean placed;
        if (homeSlot >= 0 && homeSlot < Inventory.getSelectionSize() && inventory.getItem(homeSlot).isEmpty()) {
            inventory.setItem(homeSlot, stack);
            placed = true;
        } else {
            // (hace falta un hueco: en creativo, "add" con el inventario lleno dice que sí y borra el objeto)
            placed = inventory.getFreeSlot() >= 0 && inventory.add(stack);
        }
        if (!placed) {
            return false;
        }
        entityData.set(DATA_ITEM, ItemStack.EMPTY);
        discard();
        level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 0.8f);
        level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 0.6f, 0.9f);
        return true;
    }

    private ItemStack takeItem() {
        ItemStack stack = getItem().copy();
        entityData.set(DATA_ITEM, ItemStack.EMPTY);
        return stack;
    }

    // ¿Puede recogerlo este jugador ahora?
    public boolean canPickUp(Player player) {
        if (age < PICKUP_DELAY || player.isSpectator() || !player.isAlive()) {
            return false;
        }
        UUID ownerId = getOwnerUUID();
        if (ownerId == null || ownerId.equals(player.getUUID())) {
            return true;
        }
        return !isCopy() && age >= Config.MACE_PUBLIC_PICKUP_SECONDS.get() * 20;
    }

    @Override
    public void playerTouch(Player player) {
        if (level().isClientSide || isRemoved() || !canPickUp(player)) {
            return;
        }
        // (la copia de creativo: el dueño la "recoge" y desaparece, sin dar nada)
        if (isCopy()) {
            discard();
            return;
        }
        if (giveTo(player)) {
            player.take(this, 1);
        }
    }

    // /kill y demás: suelta el mazo como objeto (no se pierde)
    @Override
    public void remove(Entity.RemovalReason reason) {
        if (!level().isClientSide && reason == Entity.RemovalReason.KILLED && !isCopy() && !getItem().isEmpty()) {
            ItemStack stack = takeItem();
            ItemEntity drop = new ItemEntity(level(), getX(), getY() + 0.2, getZ(), stack);
            drop.setUnlimitedLifetime();
            level().addFreshEntity(drop);
        }
        super.remove(reason);
    }

    @Override
    protected void onBelowWorld() {
        if (!level().isClientSide) {
            rescue((ServerLevel) level());
        }
    }

    @Override
    public boolean isCurrentlyGlowing() {
        return super.isCurrentlyGlowing() || (level().isClientSide && clientGlow.test(this));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128.0 * 128.0;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (!getItem().isEmpty()) {
            tag.put("Item", getItem().save(registryAccess()));
        }
        tag.putBoolean("Resting", isResting());
        tag.putBoolean("Copy", isCopy());
        tag.putInt("Age", age);
        tag.putInt("HomeSlot", homeSlot);
        tag.putFloat("ThrownDamage", thrownDamage);
        UUID ownerId = getOwnerUUID();
        if (ownerId != null) {
            tag.putUUID("MaceOwner", ownerId);
        }
        putVec(tag, "Safe", safePos);
        putVec(tag, "Origin", origin);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(DATA_ITEM, tag.contains("Item") ? ItemStack.parseOptional(registryAccess(), tag.getCompound("Item")) : ItemStack.EMPTY);
        entityData.set(DATA_RESTING, tag.getBoolean("Resting"));
        entityData.set(DATA_COPY, tag.getBoolean("Copy"));
        age = tag.getInt("Age");
        homeSlot = tag.contains("HomeSlot") ? tag.getInt("HomeSlot") : -1;
        thrownDamage = tag.contains("ThrownDamage") ? tag.getFloat("ThrownDamage") : -1.0f;
        if (tag.hasUUID("MaceOwner")) {
            entityData.set(DATA_OWNER, Optional.of(tag.getUUID("MaceOwner")));
        }
        safePos = getVec(tag, "Safe");
        origin = getVec(tag, "Origin");
    }

    private static void putVec(CompoundTag tag, String key, @Nullable Vec3 v) {
        if (v != null) {
            tag.putDouble(key + "X", v.x);
            tag.putDouble(key + "Y", v.y);
            tag.putDouble(key + "Z", v.z);
        }
    }

    @Nullable
    private static Vec3 getVec(CompoundTag tag, String key) {
        return tag.contains(key + "X") ? new Vec3(tag.getDouble(key + "X"), tag.getDouble(key + "Y"), tag.getDouble(key + "Z")) : null;
    }
}
