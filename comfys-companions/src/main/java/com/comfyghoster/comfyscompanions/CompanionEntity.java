package com.comfyghoster.comfyscompanions;

import java.util.EnumSet;
import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.fml.ModList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.Tags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.alchemy.PotionContents;

// La compañera: una NPC con aspecto de jugadora que te sigue, pelea contra los enemigos y obedece las órdenes
// de G ("Come on") y B ("Go away"). Los estados importantes:
// - normal: te sigue y te ayuda
// - dismissing: se está yendo (por la orden B): camina lejos, se desvanece y el CompanionManager la guarda
// - lost: murió y reapareció lejos. Se queda quieta hasta que su dueño se acerca; entonces vuelve a seguirle
public class CompanionEntity extends PathfinderMob implements OwnableEntity {
    // Marca (en los datos personalizados del objeto) de la espada de piedra de serie: no se suelta al morir
    private static final String DEFAULT_SWORD_TAG = "comfyscompanions_default_sword";

    private static final EntityDataAccessor<Boolean> DATA_LOST = SynchedEntityData.defineId(CompanionEntity.class, EntityDataSerializers.BOOLEAN);
    // Opacidad de 0 (invisible) a 100 (sólida). La usa el renderer para el desvanecido
    private static final EntityDataAccessor<Integer> DATA_ALPHA = SynchedEntityData.defineId(CompanionEntity.class, EntityDataSerializers.INT);

    // Está sentada descansando (la pose se dibuja en el renderer)
    private static final EntityDataAccessor<Boolean> DATA_RESTING = SynchedEntityData.defineId(CompanionEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int FADE_IN_TICKS = 20;
    // Al irse, caminando tarda más en desvanecerse que corriendo (orden urgente, con el jugador en peligro)
    private static final int FADE_OUT_TICKS = 25;
    private static final int FADE_OUT_TICKS_URGENT = 16;
    // Ticks que se aleja antes de empezar a desvanecerse
    private static final int DISMISS_WALK_TICKS = 12;
    private static final int DISMISS_WALK_TICKS_URGENT = 6;
    // Velocidad (múltiplo de su velocidad base) al obedecer una orden: caminando, o corriendo si es urgente
    private static final double WALK_SPEED = 0.85;
    private static final double RUN_SPEED = 1.7;
    // Cuánto prefiere seguirte a pelear tras "Come on" (30 s), y cuánto cuenta que sigas atacando (5 s desde tu último golpe)
    private static final int FOLLOW_FIRST_TICKS = 20 * 30;
    private static final int OWNER_FIGHTING_TICKS = 20 * 5;
    // Tiempo entre golpes cuerpo a cuerpo
    private static final int ATTACK_INTERVAL_TICKS = 14;
    // Distancia (bloques) a la que "te encuentra" cuando está perdida
    private static final double FIND_DISTANCE_SQR = 6.0 * 6.0;

    // Lo que Asha recoge del suelo por su cuenta y guarda en su bolsa (etiqueta editable con un datapack)
    public static final TagKey<net.minecraft.world.item.Item> PICKUPS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "asha_pickups"));
    public static final int BAG_SIZE = 9;
    // A cuántos bloques ve los objetos que quiere recoger
    private static final double ITEM_SIGHT = 10.0;

    // Su bolsa: una fila de 9 huecos (aparte del equipo) donde guarda lo que recoge o le das
    private final SimpleContainer bag = new SimpleContainer(BAG_SIZE);

    @Nullable
    private UUID ownerId;
    // Ticks hasta que pueda salir a cazar otra vez
    private int huntCooldown = 20 * 90;
    // Para avisar una sola vez cada vez que su dueño se acerca estando ella perdida
    private boolean ownerNearHookFired;
    // Perdida: fogata de señal (fogata encima de una paca de heno = humo alto) y lo que había antes en esos dos bloques,
    // para dejarlo todo como estaba cuando la encuentres
    @Nullable
    private BlockPos signalFirePos;
    @Nullable
    private BlockState signalFireOld;
    @Nullable
    private BlockState signalHayOld;
    private int glowReadyTick;
    private boolean senseNotified;

    // --- Llamada "Come on": prioridad alta sobre todo lo demás ---
    // Hasta qué tick (de tickCount) no hace tareas pasivas (cazar, talar, cortar paja) tras una llamada
    private int passiveBlockedUntil;
    // Hasta qué tick, tras una llamada, prefiere seguirte a pelear (salvo que tú sigas atacando)
    private int followFirstUntil;
    // Cuánto lleva corriendo hacia su dueño en esta llamada (para teletransportarse si no llega)
    private int rushTicks;
    // Ticks hasta el próximo golpe cuerpo a cuerpo (compartido por el AttackGoal y el ataque en marcha)
    private int attackCooldown;
    // Pelea y se mueve como el jugador (con Comfy's Combat y Comfy's Movements; ver AshaFighter). Solo hace algo en el servidor
    final AshaFighter fighter = new AshaFighter(this);
    // Ticks hasta poder tensar el arco otra vez, y cuánto lleva tensándolo (0 = no está tensando)
    private int bowCooldown;
    private int bowDraw;
    @Nullable
    private LivingEntity bowTarget;
    @Nullable
    private LivingEntity onTheMoveTarget;

    // --- Descanso (sentarse) ---
    private int restTicks;
    // Ticks hasta que pueda volver a sentarse tras un descanso
    private int restCooldown;
    // Cansancio: segundos de actividad acumulados (andar, correr, pelear, talar). Solo se sienta cuando está cansada
    private int fatigue;
    @Nullable
    private Vec3 fatiguePos;
    private int ownerStillSeconds;
    @Nullable
    private Vec3 lastOwnerPos;
    // Animación de sentarse en el cliente: 0 de pie, 1 sentada (para doblar y estirar las piernas poco a poco)
    private float restAnim;
    private float restAnimO;

    // --- Nadar ---
    private boolean surfacing;
    private boolean wasUnderwater;

    // --- Saltar obstáculos ---
    @Nullable
    private Vec3 parkourAim;
    private int parkourAimTick;
    private int lastJumpTick;
    private int leapTicks;
    @Nullable
    private Vec3 leapDir;

    // --- Cortar paja (bloques de heno) ---
    private enum Hay { NONE, GOING, CUTTING }

    private Hay hay = Hay.NONE;
    private final Deque<BlockPos> hayQueue = new ArrayDeque<>();
    private int hayCooldown = 20 * 60 * 4;
    private int hayGoingTicks;
    // Dónde está cortando paja su dueño, y hasta cuándo le ayuda
    @Nullable
    private BlockPos hayFocus;
    private int hayHelpUntil;

    // Una frase de dolor como mucho cada 8 segundos
    private int lastHurtLineTick = -10_000;

    // --- Perderse a propósito ---
    private boolean straying;
    private int strayTicks;
    @Nullable
    private BlockPos strayTarget;

    // --- Talar madera ---
    // TO_TREE: va hacia el árbol · FIRST_CUT: rompe SOLO el primer tronco (como un jugador) · WAIT_FALL: espera a ver si el
    // árbol cae (Tree Physics + Sable) · WAIT_SETTLE: el árbol está cayendo, espera a que se quede quieto · CUT_FALLEN: parte
    // los troncos del árbol caído · CUT_STANDING: si el árbol NO cayó (no hay física), parte los troncos a su alcance ·
    // COLLECTING / OFFERING: recoge la madera y decide si te la da
    private enum Chop { NONE, TO_TREE, FIRST_CUT, WAIT_FALL, WAIT_SETTLE, CUT_FALLEN, CUT_STANDING, COLLECTING, OFFERING }

    private Chop chop = Chop.NONE;
    // Los troncos del árbol que va a talar, de abajo arriba
    private final List<BlockPos> treeLogs = new ArrayList<>();
    @Nullable
    private BlockPos treeBase;
    private int chopTimer;
    // Rompe un bloque de forma progresiva, como un jugador (grietas, golpes, alcance de 4,5 bloques)
    private final AshaBreaker breaker = new AshaBreaker(this);
    // Los troncos del árbol caído (dentro de un sub-nivel de Sable) y los que ha decidido saltarse
    private List<SableCompat.FallenLog> fallenLogs = new ArrayList<>();
    private final Set<BlockPos> skippedLogs = new HashSet<>();
    @Nullable
    private SableCompat.FallenLog currentFallen;
    private int settledTicks;
    private int logsCut;
    private int reachTimer;
    // Cuántos troncos ha recogido en este viaje (los que luego tirará si decide dártelos)
    private int sessionLogs;
    // Hasta qué tick acepta troncos del suelo (solo los que acaba de talar ella)
    private int acceptLogsUntil;
    // La primera vez tarda 3 minutos
    private int chopCooldown = 20 * 60 * 3;
    private int offerDelay;
    private boolean offerSaid;
    // Corta la madera con las manos vacías: su arma se guarda hasta que termina
    private ItemStack chopSwappedMain = ItemStack.EMPTY;

    // --- Comer sola ---
    private boolean eating;
    // Lo que llevaba en la mano principal (su arma) mientras come, para devolvérselo
    private ItemStack swappedMain = ItemStack.EMPTY;
    private ItemStack eatingFood = ItemStack.EMPTY;
    private int eatCooldown;

    // --- Minerales y antorchas ---
    // Cuántos golpes de Asha se han anotado en el log (solo los 20 primeros, para diagnóstico)
    private static int attackLogs;
    // Diagnóstico: ticks seguidos pegada a un enemigo sin golpearlo, y cuántas veces se ha anotado (máximo 5 por sesión)
    private int stuckLogs;
    private static int stuckLogCount;
    private int lastOreAlertTick = -10_000;
    private final Map<AshaLine, Integer> oreLastAlert = new EnumMap<>(AshaLine.class);
    // Menas de las que ya avisó (para siempre, se guardan con ella). Al llenarse se olvidan las más antiguas
    private static final int ALERTED_ORES_MAX = 4096;
    private final Set<Long> alertedOres = new java.util.LinkedHashSet<>();
    private int torchAskCooldown;
    @Nullable
    private Vec3 lookTarget;
    private int lookTicks;
    private int fadeDir;
    private boolean dismissing;
    private int dismissTicks;
    // Viene hacia su dueño (tras la orden G)
    private boolean rushing;
    // La orden actual es urgente (el jugador tiene poca vida): corre en vez de caminar
    private boolean urgent;

    public CompanionEntity(EntityType<? extends CompanionEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        if (getNavigation() instanceof GroundPathNavigation navigation) {
            navigation.setCanOpenDoors(true);
            navigation.setCanFloat(true);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_LOST, false);
        builder.define(DATA_ALPHA, 100);
        builder.define(DATA_RESTING, false);
    }

    // ---------------------------------------------------------------- dueño y estado

    @Override
    @Nullable
    public UUID getOwnerUUID() {
        return ownerId;
    }

    public void setOwner(@Nullable UUID owner) {
        this.ownerId = owner;
    }

    @Nullable
    public ServerPlayer getOwner() {
        if (ownerId == null || !(level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        return serverLevel.getServer().getPlayerList().getPlayer(ownerId);
    }

    public boolean isLost() {
        return entityData.get(DATA_LOST);
    }

    public void setLost(boolean lost) {
        entityData.set(DATA_LOST, lost);
        if (lost) {
            getNavigation().stop();
            setTarget(null);
        }
    }

    public boolean isDismissing() {
        return dismissing;
    }

    // ¿Pueden las criaturas hostiles fijarse en ella? No si está perdida, yéndose o apareciendo
    public boolean isTargetableByMobs() {
        return isAlive() && !isLost() && !dismissing && !isInvulnerable() && alpha() >= 1.0f;
    }

    // Opacidad de 0 a 1
    public float alpha() {
        return entityData.get(DATA_ALPHA) / 100.0f;
    }

    // ---------------------------------------------------------------- órdenes

    // "Come on": viene hacia su dueño, caminando o, si es urgente, corriendo
    // Tiene prioridad sobre todo: deja lo que estuviera haciendo (talar, cazar, cortar paja, descansar, comer, perderse...),
    // viene hacia ti y no vuelve a sus tareas pasivas hasta pasados unos minutos (ashaCallBlockMinutes). Mientras tanto
    // pelea solo si tú sigues atacando, o contra lo que tengas pegado (ver tickOnTheMoveAttack)
    public void call(boolean urgent) {
        rushing = true;
        rushTicks = 0;
        callTick = tickCount;
        this.urgent = urgent;
        endStray();
        abortChop();
        cancelEating();
        if (isResting()) {
            stopRest();
        }
        // Si iba a por un animal de caza, lo suelta; los enemigos los conserva como objetivo (los ataca de pasada)
        if (getTarget() != null && !(getTarget() instanceof Enemy)) {
            setTarget(null);
        }
        followFirstUntil = tickCount + FOLLOW_FIRST_TICKS;
        passiveBlockedUntil = tickCount + 20 * 60 * Config.ASHA_CALL_BLOCK_MINUTES.get();
        bowDraw = 0;
        if (isUsingItem()) {
            stopUsingItem();
        }
    }

    // ¿Debe priorizar seguirte antes que perseguir enemigos? Sí mientras viene corriendo hacia ti y durante unos segundos
    // tras llegar, salvo que tú sigas atacando (entonces vuelve al combate normal)
    private boolean followFirst() {
        // Si la están atacando a ella o a ti, se defiende: eso va antes que seguirte
        if (tickCount - lastHurtTick < 100 || tickCount - ownerThreatTick < 100) {
            return false;
        }
        // Si tú has vuelto a atacar DESPUÉS de llamarla, vuelve al combate normal
        if (ownerAttackTick > callTick + 10 && tickCount - ownerAttackTick < OWNER_FIGHTING_TICKS) {
            return false;
        }
        if (rushing) {
            return true;
        }
        if (tickCount >= followFirstUntil) {
            return false;
        }
        return tickCount - ownerAttackTick >= OWNER_FIGHTING_TICKS;
    }

    // Tu último ataque a un enemigo (tick de esta entidad) y la última vez que te llamó
    private int ownerAttackTick = -10_000;
    private int callTick = -10_000;
    // Última vez que la hirieron a ella y última vez que atacaron a su dueño
    private int lastHurtTick = -10_000;
    private int ownerThreatTick = -10_000;

    // ¿Es un objetivo hostil para ayudar a su dueño? Un enemigo (zombi, esqueleto, araña...) o cualquier criatura que esté
    // atacando a su dueño o a ella (un lobo enfadado, por ejemplo). Los animales tranquilos no cuentan
    private boolean isHostileTarget(LivingEntity entity, @Nullable ServerPlayer owner) {
        if (!entity.isAlive() || entity == this || entity instanceof Player) {
            return false;
        }
        if (entity instanceof Enemy) {
            return true;
        }
        return entity instanceof Mob mob && (mob.getTarget() == this || (owner != null && mob.getTarget() == owner));
    }

    // Su dueño acaba de golpear a "victim" (lo avisa el evento de daño): si es hostil, Asha se une al combate al instante
    public void assistOwner(LivingEntity victim) {
        ServerPlayer owner = getOwner();
        ownerAttackTick = tickCount;
        // Si lo que golpea es un animal de caza, empieza una cacería: ayuda con ese y busca más alrededor
        if (victim instanceof Animal animal && owner != null && owner.level() == level() && !isLost() && !dismissing && isHuntable(animal)) {
            startHuntSession(animal, owner);
            return;
        }
        if (owner == null || owner.level() != level() || isLost() || dismissing || !isHostileTarget(victim, owner) || !canAttack(victim)) {
            return;
        }
        // Los creepers explotan: solo les pega de lejos, con arco
        if ((victim instanceof Creeper && !hasBow()) || !mayFight(victim)) {
            return;
        }
        if (victim.distanceToSqr(owner) > 28.0 * 28.0) {
            return;
        }
        LivingEntity current = getTarget();
        if (current == null || !current.isAlive() || victim.distanceToSqr(this) < current.distanceToSqr(this)) {
            setTarget(victim);
        }
    }

    // Su dueño está siendo atacado por "attacker" (lo avisa el evento de daño, o el de "ha puesto la mira en tu dueño"):
    // se une al combate al instante contra el que lo ataca
    public void defendOwner(LivingEntity attacker) {
        ServerPlayer owner = getOwner();
        ownerThreatTick = tickCount;
        if (owner == null || owner.level() != level() || isLost() || dismissing || attacker == this || attacker instanceof Player
                || !attacker.isAlive() || !canAttack(attacker) || (attacker instanceof Creeper && !hasBow())
                || attacker.distanceToSqr(owner) > 28.0 * 28.0 || !mayFight(attacker)) {
            return;
        }
        LivingEntity current = getTarget();
        if (current == null || !current.isAlive() || attacker.distanceToSqr(owner) < current.distanceToSqr(owner)) {
            suppressCombatLine = true;
            setTarget(attacker);
            suppressCombatLine = false;
            if (getTarget() == attacker) {
                say(AshaLine.DEFEND_OWNER, 20 * 12, 0.7);
            }
        }
    }

    // Mientras se pone a defender a su dueño, "empieza una pelea" no dice su propia frase (dice la de defenderlo)
    private boolean suppressCombatLine;

    // Se defiende de quien la ha herido: lo ataca al instante (cualquiera, salvo su dueño y los creepers sin arco)
    private void retaliate(DamageSource source) {
        if (source.getEntity() instanceof LivingEntity attacker && attacker != this && attacker.isAlive() && canAttack(attacker)
                && !(attacker instanceof Creeper && !hasBow()) && mayFight(attacker)) {
            LivingEntity current = getTarget();
            if (current == null || !current.isAlive() || attacker.distanceToSqr(this) < current.distanceToSqr(this)) {
                setTarget(attacker);
            }
        }
    }

    // --- Animación de golpe propia ---
    // El balanceo de brazo de Minecraft lo puede suprimir Better Mob Combat en los mobs con arma, y Asha lleva una espada.
    // Por eso el servidor, además de balancear el brazo, manda un aviso propio (evento 100) y el cliente dibuja el golpe él mismo
    private static final byte EVENT_SWING = 100;
    private static final int SWING_DURATION = 8;
    private static int swingLogs;
    private int lastSwingTick = -100;
    private int clientSwingTicks;

    // Un golpe: balancea el brazo (como mucho cada 6 ticks, para que trabajar sin parar no lo reinicie a cada tick)
    public void doSwing() {
        if (tickCount - lastSwingTick < 6) {
            return;
        }
        lastSwingTick = tickCount;
        swing(InteractionHand.MAIN_HAND);
        level().broadcastEntityEvent(this, EVENT_SWING);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_SWING) {
            clientSwingTicks = SWING_DURATION;
            if (swingLogs < 6) {
                swingLogs++;
                ComfysCompanions.LOGGER.info("[cliente] Asha: llega el aviso de golpe de brazo");
            }
        } else {
            super.handleEntityEvent(id);
        }
    }

    // Cuánto va el golpe en el cliente: 0 sin golpe, de ~0 a 1 mientras dura
    public float swingProgress(float partialTick) {
        if (clientSwingTicks <= 0) {
            return 0.0f;
        }
        return Mth.clamp(1.0f - (clientSwingTicks - partialTick) / SWING_DURATION, 0.001f, 1.0f);
    }

    // Golpea a "target" si ha pasado el tiempo entre golpes y lo tiene al alcance y a la vista
    private void meleeIfReady(LivingEntity target) {
        if (attackCooldown <= 0 && inMeleeReach(target) && getSensing().hasLineOfSight(target)) {
            melee(target);
        }
    }

    // Su golpe cuerpo a cuerpo: como el jugador (un combo de Comfy's Combat, AshaFighter) o, sin ese mod, su golpe de siempre
    private void melee(LivingEntity target) {
        if (!fighter.startMelee(target)) {
            attackCooldown = ATTACK_INTERVAL_TICKS;
            doSwing();
            performAttack(target);
        }
    }

    // ---- Para AshaFighter
    // Que el golpe de siempre espere (mientras da un combo o se cubre)
    void fighterCooldown(int ticks) {
        attackCooldown = Math.max(attackCooldown, ticks);
    }

    // ¿Está ocupada con otra cosa (comiendo, con el arco, descansando, yéndose...)? Entonces no se cubre, ni esquiva, ni hace dash
    boolean fighterBusy() {
        return eating || bowDraw > 0 || isResting() || dismissing || isLost() || isPassenger();
    }

    // El daño de su golpe contra "target" (el de performAttack: el de su arma, con sus encantamientos)
    float fighterDamage(LivingEntity target) {
        float damage = (float) getAttribute(Attributes.ATTACK_DAMAGE).getValue();
        if (level() instanceof ServerLevel serverLevel) {
            damage = EnchantmentHelper.modifyDamage(serverLevel, getMainHandItem(), target, damageSources().mobAttack(this), damage);
        }
        return damage;
    }

    // Tras acertar un golpe: los efectos de los encantamientos del arma (fuego, etc.)
    void fighterAfterHit(LivingEntity target) {
        if (level() instanceof ServerLevel serverLevel) {
            EnchantmentHelper.doPostAttackEffects(serverLevel, target, damageSources().mobAttack(this));
        }
        stuckLogs = 0;
    }

    // Alcance de su golpe cuerpo a cuerpo. Es propio (no el de Mob.isWithinMeleeAttackRange) porque Better Mob Combat
    // sustituye esa comprobación en los mobs con arma, y con Asha, que lleva una espada, podía fallar
    private boolean inMeleeReach(LivingEntity target) {
        return getBoundingBox().inflate(1.3, 0.4, 1.3).intersects(target.getBoundingBox());
    }

    // Aparece desvanecida desde cero (llegada desde lejos, o al entrar al mundo)
    public void startFadeIn() {
        entityData.set(DATA_ALPHA, 0);
        fadeDir = 1;
        setInvulnerable(true);
    }

    // "Go away": camina lejos, se desvanece y se guarda. Mientras tanto es invulnerable
    public void startDismiss(boolean urgent) {
        if (dismissing || isLost()) {
            return;
        }
        this.urgent = urgent;
        endStray();
        stopRest();
        cancelEating();
        abortChop();
        restoreSwordFromBow();
        dismissing = true;
        dismissTicks = 0;
        setInvulnerable(true);
        setTarget(null);
        getNavigation().stop();
        onAwayOrder(urgent);
    }

    // ---------------------------------------------------------------- equipo

    // Su equipo de serie: una espada de piedra marcada para no soltarla al morir
    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        ItemStack sword = new ItemStack(Items.STONE_SWORD);
        sword.set(DataComponents.CUSTOM_DATA, CustomData.EMPTY.update(tag -> tag.putBoolean(DEFAULT_SWORD_TAG, true)));
        setItemSlot(EquipmentSlot.MAINHAND, sword);
    }

    @Override
    @Nullable
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
            net.minecraft.world.entity.MobSpawnType reason, @Nullable net.minecraft.world.entity.SpawnGroupData spawnData) {
        net.minecraft.world.entity.SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        // Los mobs salen zurdos con un 5 % de probabilidad; Asha siempre es diestra
        setLeftHanded(false);
        populateDefaultEquipmentSlots(level.getRandom(), difficulty);
        return data;
    }

    private static boolean isDefaultSword(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(DEFAULT_SWORD_TAG);
    }

    // Al morir suelta TODO el equipo que le pusiste (siempre, sin gastar durabilidad), salvo su espada de serie
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        if (isDefaultSword(getItemBySlot(EquipmentSlot.MAINHAND))) {
            setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
        // También suelta todo lo que llevaba en la bolsa
        for (int i = 0; i < bag.getContainerSize(); i++) {
            ItemStack stack = bag.getItem(i);
            if (!stack.isEmpty()) {
                spawnAtLocation(stack);
            }
        }
        bag.clearContent();
        super.dropCustomDeathLoot(level, source, recentlyHit);
    }

    // Un valor mayor que 1 significa "siempre suelta esta pieza"
    @Override
    protected float getEquipmentDropChance(EquipmentSlot slot) {
        return 2.0f;
    }

    // ---------------------------------------------------------------- IA

    @Override
    protected void registerGoals() {
        // Flota en el agua, salvo cuando bucea detrás de ti
        goalSelector.addGoal(0, new FloatGoal(this) {
            @Override
            public boolean canUse() {
                return !shouldDive() && super.canUse();
            }
        });
        goalSelector.addGoal(1, new DismissGoal());
        goalSelector.addGoal(1, new DiveGoal());
        goalSelector.addGoal(2, new OpenDoorGoal(this, true));
        goalSelector.addGoal(2, new FleeCreeperGoal());
        // Ataque propio en vez de MeleeAttackGoal: Better Mob Combat sustituye el ataque de ese objetivo para cualquier mob
        // con arma, y con Asha la hacía perseguir sin llegar a golpear
        goalSelector.addGoal(3, new AttackGoal());
        goalSelector.addGoal(4, new WoodGoal());
        goalSelector.addGoal(4, new HayGoal());
        goalSelector.addGoal(4, new MineGoal());
        goalSelector.addGoal(4, new ClimbGoal());
        goalSelector.addGoal(4, new CollectItemsGoal());
        goalSelector.addGoal(4, new OreHoldGoal());
        goalSelector.addGoal(4, new GiveFoodGoal());
        goalSelector.addGoal(5, new FollowOwnerGoal());
        goalSelector.addGoal(5, new StrayGoal());
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0f));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));

        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        // Ataca a los enemigos cercanos (menos creepers, que explotan) mientras su dueño esté cerca
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                target -> target instanceof Enemy && !(target instanceof Creeper) && shouldEngage(target)));
    }

    private boolean shouldEngage(LivingEntity target) {
        if (dismissing || !mayFight(target)) {
            return false;
        }
        if (isLost()) {
            return target.distanceToSqr(this) < 36.0;
        }
        ServerPlayer owner = getOwner();
        return owner == null || owner.level() != level() || owner.distanceToSqr(target) < 28.0 * 28.0;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        if (target instanceof CompanionEntity) {
            return false;
        }
        if (ownerId != null && target.getUUID().equals(ownerId)) {
            return false;
        }
        // Tampoco ataca a las mascotas de su dueño
        if (ownerId != null && target instanceof OwnableEntity pet && ownerId.equals(pet.getOwnerUUID())) {
            return false;
        }
        return super.canAttack(target);
    }

    @Override
    public void setTarget(@Nullable LivingEntity wanted) {
        // Con poca vida no se mete en peleas que no le tocan (ver mayFight)
        LivingEntity target = dismissing || (wanted != null && !mayFight(wanted)) ? null : wanted;
        LivingEntity before = getTarget();
        super.setTarget(target);
        // Empieza una pelea contra un enemigo: grita algo (de vez en cuando; el aviso de "te atacan" va aparte, en defendOwner)
        if (target != null && before == null && !level().isClientSide && !suppressCombatLine && target instanceof Enemy && target != foodPrey) {
            say(AshaLine.COMBAT_START, 20 * 15, 0.6);
        }
        // Si hay algo contra lo que pelear, se levanta y deja de talar (volviendo a sacar el arma)
        if (target != null && !level().isClientSide) {
            if (isResting()) {
                stopRest();
            }
            interruptTask();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // Sin fuego amigo: los golpes de su dueño no le hacen daño, pero se registran para que más adelante pueda
        // reaccionar ("¡Oye! ¡Eso duele!")
        if (ownerId != null && source.getEntity() != null && ownerId.equals(source.getEntity().getUUID())) {
            if (!level().isClientSide) {
                onOwnerHitHer();
            }
            return false;
        }
        // Cubierta (peleando como el jugador): lo que le llega de frente le hace mucho menos
        if (!level().isClientSide) {
            amount = fighter.reduceIncoming(source, amount);
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            fighter.onHurt(source);
            if (isResting()) {
                stopRest();
            }
            // Comiendo en combate, los golpes no le cortan la comida
            if (!eatingInCombat) {
                cancelEating();
            }
            interruptTask();
            lastHurtTick = tickCount;
            if (source.is(DamageTypes.DROWN)) {
                onDrowning();
            } else {
                sayHurtLine();
                retaliate(source);
            }
        }
        return hurt;
    }

    // Al recibir daño dice algo ("¡Ay!", o una frase de apuro si le queda poca vida). No siempre, y con pausa
    private void sayHurtLine() {
        ServerPlayer owner = getOwner();
        if (owner == null || owner.level() != level() || isLost() || dismissing || distanceToSqr(owner) > 32.0 * 32.0
                || tickCount - lastHurtLineTick < 20 * 8 || random.nextInt(100) >= 60) {
            return;
        }
        AshaLine line = getHealth() <= getMaxHealth() * 0.3f ? AshaLine.HURT_LOW : AshaLine.HURT;
        if (CompanionVoice.sayAsha(this, owner, line)) {
            lastHurtLineTick = tickCount;
        }
    }

    // Una Asha de huevo de aparición no tiene dueño: sin él no sigue a nadie, ni defiende, y hasta pega a quien la golpea.
    // Por eso, nada más aparecer, adopta al jugador más cercano (a menos de 16 bloques) en vez de esperar al clic derecho
    private void tryAutoAdopt() {
        ServerPlayer nearest = null;
        double best = 16.0 * 16.0;
        for (Player candidate : level().players()) {
            if (candidate instanceof ServerPlayer serverPlayer && !serverPlayer.isSpectator() && distanceToSqr(serverPlayer) < best) {
                best = distanceToSqr(serverPlayer);
                nearest = serverPlayer;
            }
        }
        if (nearest == null) {
            return;
        }
        ownerId = nearest.getUUID();
        boolean registered = CompanionManager.autoAdopt(this, nearest);
        ComfysCompanions.LOGGER.info("Asha del huevo adoptada por {} ({})", nearest.getName().getString(),
                registered ? "es su compañera registrada" : "ya tenía otra compañera: esta es adicional");
    }

    // Sin cuerpo todavía: sus sonidos (ahogarse, sumergirse) llegarán con la compatibilidad con Comfy's Voice
    private void onDrowning() {
        say(AshaLine.DROWNING, 20 * 8, 1.0);
    }

    // Acaba de meter la cabeza bajo el agua siguiendo a su dueño
    private void onSubmerged() {
        say(AshaLine.DIVE_START, 20 * 60, 0.6);
    }

    // Ha subido a respirar tras quedarse con poco aire
    private void onBreathRecovered() {
        say(AshaLine.BREATH, 20 * 10, 1.0);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            tickRestAnimation();
            return;
        }
        tickFade();
        // Los golpes en curso, la guardia, los esquives, el dash y las animaciones de saltar y caer (como el jugador)
        fighter.tick();
        if (ownerId == null && tickCount % 10 == 0) {
            tryAutoAdopt();
        }
        // La invulnerabilidad solo vale mientras aparece o se va. Si se guardó el mundo en pleno desvanecido y al cargar
        // se quedó puesta, se quita aquí
        if (isInvulnerable() && !dismissing && fadeDir == 0) {
            setInvulnerable(false);
        }
        if (dismissing && ++dismissTicks == (urgent ? DISMISS_WALK_TICKS_URGENT : DISMISS_WALK_TICKS)) {
            fadeDir = -1;
        }
        if (isLost()) {
            if (tickCount % 10 == 0) {
                tickLostSearch();
            }
        } else {
            if (tickCount % 10 == 0) {
                tickOwnerAssist();
            }
            if (!dismissing) {
                if (attackCooldown > 0) {
                    attackCooldown--;
                }
                if (bowCooldown > 0) {
                    bowCooldown--;
                }
                if (tickCount % 4 == 0 && Config.ASHA_PICKS_UP_ITEMS.get()) {
                    pickUpNearbyItems();
                }
                if (eating) {
                    tickEating();
                } else if (tickCount % 5 == 0) {
                    tickCombatEat();
                }
                tickBowDraw();
                if (tickCount % 10 == 0) {
                    tickBowSwap();
                }
                if (followFirst()) {
                    tickOnTheMoveAttack();
                }
                if (tickCount % 20 == 0) {
                    ServerPlayer owner = getOwner();
                    tickFatigue();
                    tickSurvival();
                    tickSelfHeal();
                    tickHunt();
                    checkChopAbort(owner);
                    tickChopDecision(owner);
                    tickHayDecision(owner);
                    tickResumeTask(owner);
                    tickRestDecision(owner);
                    tickStray(owner);
                    if (owner != null && owner.level() == level()) {
                        tickClimbDecision(owner);
                        tickTorchRequest(owner);
                        tickOwnerWatch(owner);
                        tickDropWatch(owner);
                        if (tickCount % 40 == 0 && Config.ASHA_SPOTS_ORES.get() && distanceToSqr(owner) < 32.0 * 32.0) {
                            tickOreSpotting(owner);
                        }
                    }
                }
                if (isResting() && tickCount % 10 == 0) {
                    keepHandsFree();
                    tickResting();
                }
                if (lookTicks > 0 && lookTarget != null) {
                    lookTicks--;
                    getLookControl().setLookAt(lookTarget.x, lookTarget.y, lookTarget.z);
                }
                tickRandomJump();
                tickMimic();
                tickCrouchMimic();
                tickSitCompanion();
                tickParkour();
                tickSwimPose();
            }
            tickDelayedLines();
        }
        // Se recupera sola poco a poco cuando lleva un rato sin pelear
        if (tickCount % 100 == 0 && getHealth() < getMaxHealth() && tickCount - getLastHurtByMobTimestamp() > 200) {
            heal(1.0f);
        }
        if (tickCount % 40 == 0) {
            CompanionManager.remember(this);
        }
    }

    private void tickFade() {
        if (fadeDir == 0) {
            return;
        }
        int alpha = entityData.get(DATA_ALPHA);
        alpha += fadeDir > 0 ? Math.ceil(100.0 / FADE_IN_TICKS) : -Math.ceil(100.0 / (urgent ? FADE_OUT_TICKS_URGENT : FADE_OUT_TICKS));
        alpha = Math.max(0, Math.min(100, alpha));
        entityData.set(DATA_ALPHA, alpha);
        if (fadeDir > 0 && alpha >= 100) {
            fadeDir = 0;
            setInvulnerable(dismissing);
        } else if (fadeDir < 0 && alpha <= 0) {
            fadeDir = 0;
            CompanionManager.finishDismiss(this);
        }
    }

    // Perdida: se queda quieta esperando. Cuando su dueño se acerca solo se avisa (para sus futuras frases, tipo "Hey, ¿eres tú?");
    // para que vuelva a seguirle hay que hacerle clic derecho
    private void tickLostSearch() {
        ServerPlayer owner = getOwner();
        boolean near = owner != null && owner.level() == level() && distanceToSqr(owner) < FIND_DISTANCE_SQR && hasLineOfSight(owner);
        if (near && !ownerNearHookFired) {
            ownerNearHookFired = true;
            onOwnerNearWhileLost(owner);
        } else if (!near && (owner == null || distanceToSqr(owner) > FIND_DISTANCE_SQR * 4)) {
            ownerNearHookFired = false;
        }
        // Si su dueño anda por la zona (a menos de 40 bloques, para que pueda oírla) pero no la ha visto, llama de vez en cuando
        if (!near && owner != null && owner.level() == level() && distanceToSqr(owner) < 40.0 * 40.0) {
            say(AshaLine.LOST_ALONE, 20 * 100, 0.6);
        }
        // Brilla a través de las paredes unos segundos cuando su dueño está a menos de 48 bloques (cada 45 s como mucho)
        if (!near && owner != null && owner.level() == level() && distanceToSqr(owner) < 48.0 * 48.0 && tickCount >= glowReadyTick) {
            glowNow();
        }
        // "Sientes que Asha está cerca": una vez cada vez que su dueño entra en el radio (se rearma al alejarse bastante).
        // Desde ese radio la G le llega (ver CompanionManager.callWhileLost)
        if (owner != null && owner.level() == level()) {
            double sense = Config.ASHA_LOST_SENSE_BLOCKS.get();
            double d2 = distanceToSqr(owner);
            if (d2 <= sense * sense && !senseNotified) {
                senseNotified = true;
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(owner, new NoticePayload(NoticePayload.FEEL_NEAR));
            } else if (d2 > sense * sense * 2.25) {
                senseNotified = false;
            }
        }
        // Espera sentada junto a su fogata, mirándola. Si algo la ataca se levanta a defenderse y luego vuelve a sentarse
        if (!isResting() && onGround() && !isInWater() && getTarget() == null && tickCount - getLastHurtByMobTimestamp() > 100) {
            entityData.set(DATA_RESTING, true);
            getNavigation().stop();
            stowHands();
        }
        if (isResting() && signalFirePos != null) {
            float yaw = (float) (Mth.atan2(signalFirePos.getZ() + 0.5 - getZ(), signalFirePos.getX() + 0.5 - getX()) * Mth.RAD_TO_DEG) - 90.0f;
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
    }

    // Su dueño le ha dicho "Come on" a unos 3 bloques: se levanta y vuelve a seguirle
    public void rescueFromLost(ServerPlayer owner) {
        stopRest();
        setLost(false);
        removeSignalFire();
        removeEffect(MobEffects.GLOWING);
        ownerNearHookFired = false;
        senseNotified = false;
        CompanionManager.onFound(this, owner);
        sayLater(AshaLine.FOUND_THANKS, 10);
    }

    // Brillo (contorno visible a través de las paredes) durante 8 s
    public void glowNow() {
        if (!Config.ASHA_LOST_GLOW.get() || !isLost()) {
            return;
        }
        addEffect(new MobEffectInstance(MobEffects.GLOWING, 8 * 20, 0, false, false));
        glowReadyTick = tickCount + 45 * 20;
    }

    // Enciende una fogata de señal a 2-3 bloques de ella: la fogata va encima de una paca de heno (así el humo sube muy alto
    // y se ve de lejos). Solo en suelo firme a su altura (±1) y en un hueco libre; si no encuentra sitio, no pone nada
    public void placeSignalFire() {
        if (!(level() instanceof ServerLevel serverLevel) || signalFirePos != null) {
            return;
        }
        BlockPos feet = blockPosition();
        int[][] offsets = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 2}, {-2, 2}, {2, -2}, {-2, -2}, {3, 0}, {-3, 0}, {0, 3}, {0, -3}};
        for (int[] o : offsets) {
            int x = feet.getX() + o[0];
            int z = feet.getZ() + o[1];
            int top = serverLevel.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos fire = new BlockPos(x, top, z);
            BlockPos ground = fire.below();
            if (Math.abs(fire.getY() - feet.getY()) > 1) {
                continue;
            }
            BlockState groundState = serverLevel.getBlockState(ground);
            BlockState fireState = serverLevel.getBlockState(fire);
            if (!groundState.isFaceSturdy(serverLevel, ground, Direction.UP) || groundState.hasBlockEntity()
                    || !groundState.getFluidState().isEmpty() || !fireState.canBeReplaced() || !fireState.getFluidState().isEmpty()
                    || !serverLevel.getBlockState(fire.above()).isAir()) {
                continue;
            }
            signalHayOld = groundState;
            signalFireOld = fireState;
            signalFirePos = fire;
            serverLevel.setBlock(ground, Blocks.HAY_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            serverLevel.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.CampfireBlock.LIT, true)
                    .setValue(net.minecraft.world.level.block.CampfireBlock.SIGNAL_FIRE, true), Block.UPDATE_ALL);
            return;
        }
    }

    // Quita la fogata y la paca y deja lo que había antes (si alguien ya los rompió o cambió, no toca nada)
    public void removeSignalFire() {
        if (signalFirePos == null || !(level() instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockPos fire = signalFirePos;
        BlockPos ground = fire.below();
        if (serverLevel.isLoaded(fire)) {
            if (serverLevel.getBlockState(fire).is(Blocks.CAMPFIRE)) {
                serverLevel.setBlock(fire, signalFireOld != null ? signalFireOld : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            if (serverLevel.getBlockState(ground).is(Blocks.HAY_BLOCK) && signalHayOld != null) {
                serverLevel.setBlock(ground, signalHayOld, Block.UPDATE_ALL);
            }
        }
        signalFirePos = null;
        signalFireOld = null;
        signalHayOld = null;
    }

    // ---------------------------------------------------------------- voz: cuándo habla Asha
    // Todas las frases salen de say(): cada una con su pausa propia (para que no se repitan sin parar) y su probabilidad.
    // Cuál suena de las variantes y la cola con la voz del jugador las gestiona CompanionVoice

    private final Map<AshaLine, Integer> sayUntil = new EnumMap<>(AshaLine.class);

    // Dice "line" si no la dijo hace menos de "cooldownTicks", con la probabilidad "chance" (0 a 1) y solo si su dueño está
    // cerca (a menos de 48 bloques, en la misma dimensión). Devuelve true si la dijo o quedó en la cola
    private boolean say(AshaLine line, int cooldownTicks, double chance) {
        return say(line, cooldownTicks, chance, 0);
    }

    private boolean say(AshaLine line, int cooldownTicks, double chance, int skipVariant) {
        ServerPlayer owner = getOwner();
        if (owner == null || owner.level() != level() || distanceToSqr(owner) > 48.0 * 48.0 || tickCount < sayUntil.getOrDefault(line, 0)) {
            return false;
        }
        if (chance < 1.0 && random.nextDouble() >= chance) {
            return false;
        }
        if (!CompanionVoice.sayAsha(this, owner, line, skipVariant)) {
            return false;
        }
        sayUntil.put(line, tickCount + cooldownTicks);
        return true;
    }

    private boolean say(AshaLine line) {
        return say(line, 0, 1.0);
    }

    // Reacciona a lo que su dueño acaba de cambiarle en el menú (armadura, arma, comida). Espera un instante para que
    // hable cuando el menú ya está cerrado
    public void reactToGear(AshaLine line) {
        sayLater(line, 8, 20 * 5, 1.0);
    }

    // Frases con retraso (por ejemplo, para que hable cuando ya ha terminado de aparecer o de levantarse)
    private record DelayedLine(AshaLine line, int at, int cooldown, double chance) {
    }

    private final List<DelayedLine> delayedLines = new ArrayList<>();

    private void sayLater(AshaLine line, int delayTicks, int cooldownTicks, double chance) {
        delayedLines.add(new DelayedLine(line, tickCount + delayTicks, cooldownTicks, chance));
    }

    private void sayLater(AshaLine line, int delayTicks) {
        sayLater(line, delayTicks, 0, 1.0);
    }

    private void tickDelayedLines() {
        for (int i = delayedLines.size() - 1; i >= 0; i--) {
            DelayedLine delayed = delayedLines.get(i);
            if (tickCount >= delayed.at()) {
                delayedLines.remove(i);
                say(delayed.line(), delayed.cooldown(), delayed.chance());
            }
        }
    }

    // --- Sus respuestas a G y B (las llama CompanionManager) ---
    private final List<Integer> callOrders = new ArrayList<>();
    private final List<Integer> awayOrders = new ArrayList<>();

    // Apunta una orden y devuelve cuántas llevas en los últimos "window" ticks (con esta)
    private static int recentCount(List<Integer> orders, int now, int window) {
        orders.removeIf(tick -> now - tick > window);
        orders.add(now);
        return orders.size();
    }

    // Le has dicho "Come on" y viene. Si es urgente (estás en peligro) contesta con frases de apuro; si insistes muchas veces
    // seguidas, se queja
    public void onCallOrder(boolean urgent) {
        if (recentCount(callOrders, tickCount, 20 * 6) >= 3) {
            say(AshaLine.CALL_SPAM, 20 * 4, 1.0);
        } else {
            say(urgent ? AshaLine.CALL_REPLY_URGENT : AshaLine.CALL_REPLY, 0, urgent ? 1.0 : 0.75);
        }
    }

    // Le has dicho "Go away" y se va
    public void onAwayOrder(boolean urgent) {
        if (recentCount(awayOrders, tickCount, 20 * 8) >= 3) {
            say(AshaLine.AWAY_SPAM, 20 * 4, 1.0);
        } else {
            say(urgent ? AshaLine.AWAY_REPLY_URGENT : AshaLine.AWAY_REPLY, 0, urgent ? 1.0 : 0.85);
        }
    }

    // Vuelve (desvanecida) tras un Go away y un Come on: te saluda cuando ya se la ve
    public void onReturnedFromAway(boolean urgent) {
        sayLater(urgent ? AshaLine.CALL_REPLY_URGENT : AshaLine.RETURN_HELLO, 30);
    }

    // --- Cuando el dueño entra al mundo ---
    public void onOwnerJoined() {
        say(AshaLine.JOIN_WORLD, 0, 0.85);
    }

    // --- Si su dueño le pega ---
    private int ownerHitCount;
    private int ownerHitLastTick = -10_000;
    private boolean forgivePending;

    // Su dueño le acaba de pegar (sin hacerle daño). La primera vez se extraña; si sigue, se enfada; y si luego se calma, perdona
    private void onOwnerHitHer() {
        if (tickCount - ownerHitLastTick > 20 * 20) {
            ownerHitCount = 0;
        }
        ownerHitLastTick = tickCount;
        ownerHitCount++;
        forgivePending = true;
        if (ownerHitCount == 1) {
            say(AshaLine.OWNER_HIT, 20 * 4, 1.0);
        } else {
            say(AshaLine.OWNER_HIT_AGAIN, 20 * 5, 1.0);
        }
    }

    // Su dueño se ha acercado a ella estando perdida: "Hey, ¿eres tú?"
    private void onOwnerNearWhileLost(ServerPlayer owner) {
        CompanionVoice.sayAsha(this, owner, AshaLine.IS_THAT_YOU);
    }

    // Acaba de guardar algo en su bolsa: si es algo especial ("¡Oh, qué brillante!"), lo comenta
    private void onItemCollected(ItemStack stack) {
        if (stack.is(Tags.Items.GEMS) || stack.is(Tags.Items.INGOTS_NETHERITE) || stack.is(Tags.Items.INGOTS_GOLD)
                || stack.getRarity() != net.minecraft.world.item.Rarity.COMMON) {
            say(AshaLine.ITEM_FOUND, 20 * 90, 0.5);
        }
    }

    // --- Su dueño rompió la mena que ella le señaló ---
    private final Map<Long, Integer> oreAlertedAt = new HashMap<>();
    private final Map<Long, AshaLine> oreAlertedLine = new HashMap<>();

    public void onOwnerBrokeOre(BlockPos pos) {
        Integer at = oreAlertedAt.remove(pos.asLong());
        AshaLine alert = oreAlertedLine.remove(pos.asLong());
        if (at == null || tickCount - at > 20 * 60) {
            return;
        }
        boolean precious = alert == AshaLine.ORE_DIAMOND || alert == AshaLine.ORE_DEBRIS || alert == AshaLine.ORE_EMERALD;
        sayLater(precious ? AshaLine.ORE_DIAMOND_FOLLOWUP : AshaLine.ORE_FOLLOWUP, 12, 0, 1.0);
    }

    // --- Su dueño recogió algo que ella le tiró (madera, comida) ---
    public void onOwnerPickedUpFromHer(ItemStack stack) {
        if (stack.is(ItemTags.LOGS)) {
            sayLater(AshaLine.WOOD_TAKEN, 10, 20 * 30, 1.0);
        }
    }

    // --- Mata a un enemigo ---
    public void onKill() {
        sayLater(AshaLine.KILL_CHEER, 14, 20 * 25, 0.5);
    }

    // --- Su dueño come ---
    public void onOwnerAte() {
        if (tickCount - ownerHungryAt < 20 * 90) {
            ownerHungryAt = -100_000;
            sayLater(AshaLine.OWNER_EATING, 20, 0, 1.0);
        }
    }

    // --- Su dueño se sienta con Take a Seat y ella lo acompaña ---
    private void onSatWithOwner() {
        // Acaba de estar sentada contigo por la canción para descansar: se sienta otra vez contigo, pero sin repetir la frase
        if (musicResting || tickCount - musicRestEndedAt < 20 * 60) {
            return;
        }
        sayLater(AshaLine.SIT_TOGETHER, 20, 20 * 30, 1.0);
    }

    // --- Vigilar a su dueño y al mundo (cada segundo) ---
    private boolean ownerHurtActive;
    private boolean ownerHungryActive;
    private int ownerHurtCooldown;
    private int ownerHungryCooldown;
    private int ownerHurtSaidAt = -100_000;
    private int ownerHungryAt = -100_000;
    private long lastWatchedDay = -1;
    private int lastWatchedTime = -1;
    private boolean wasRainingOnOwner;
    private boolean deepCaveArmed = true;
    @Nullable
    private net.minecraft.resources.ResourceKey<Level> lastWatchedDimension;
    private int nextIdleAt = 20 * 60 * 3;

    // Cada segundo. Su dueño herido o con hambre (se lo dice y le da comida de su bolsa), y el mundo: anochecer, amanecer,
    // lluvia, Nether, cuevas profundas, y de vez en cuando un comentario suelto
    private void tickOwnerWatch(ServerPlayer owner) {
        boolean calm = getTarget() == null && !enemyWithin(10.0) && tickCount - lastHurtTick > 60 && tickCount - ownerThreatTick > 100
                && !isLost() && !dismissing;

        // Su dueño herido
        float health = owner.getHealth();
        float maxHealth = owner.getMaxHealth();
        if (!ownerHurtActive && calm && health > 0.0f && health <= maxHealth * 0.4f && tickCount >= ownerHurtCooldown) {
            ownerHurtActive = true;
            ownerHurtCooldown = tickCount + 20 * 90;
            ownerHurtSaidAt = tickCount;
            if (say(AshaLine.OWNER_HURT)) {
                scheduleFoodGift(30);
            }
        } else if (ownerHurtActive && health >= maxHealth * 0.7f) {
            ownerHurtActive = false;
            if (tickCount - ownerHurtSaidAt < 20 * 240) {
                say(AshaLine.OWNER_BETTER, 20 * 20, 1.0);
            }
        }

        // Su dueño con hambre
        int foodLevel = owner.getFoodData().getFoodLevel();
        if (!ownerHungryActive && calm && foodLevel <= 6 && tickCount >= ownerHungryCooldown) {
            ownerHungryActive = true;
            ownerHungryCooldown = tickCount + 20 * 120;
            ownerHungryAt = tickCount;
            if (say(AshaLine.OWNER_HUNGRY)) {
                scheduleFoodGift(30);
            }
        } else if (ownerHungryActive && foodLevel >= 14) {
            ownerHungryActive = false;
        }

        // Perdona tras unos segundos sin que le pegues
        if (forgivePending && tickCount - ownerHitLastTick > 20 * 25) {
            forgivePending = false;
            if (ownerHitCount > 0) {
                say(AshaLine.FORGIVE, 0, 1.0);
            }
            ownerHitCount = 0;
        }

        Level world = owner.level();
        BlockPos eyes = BlockPos.containing(owner.getEyePosition());
        boolean underground = !world.canSeeSky(eyes)
                && eyes.getY() < world.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, eyes.getX(), eyes.getZ()) - 5;

        // Anochecer y amanecer (solo con ciclo de día, y no dentro de una cueva: no se puede saber)
        if (world.dimensionType().hasSkyLight() && !world.dimensionType().hasFixedTime()) {
            long dayTime = world.getDayTime();
            long day = dayTime / 24000L;
            int time = (int) (dayTime % 24000L);
            if (lastWatchedDay >= 0 && !underground) {
                if (day > lastWatchedDay) {
                    say(AshaLine.DAWN, 0, 0.6);
                } else if (lastWatchedTime < 13000 && time >= 13000) {
                    say(AshaLine.NIGHT, 0, 0.6);
                }
            }
            lastWatchedDay = day;
            lastWatchedTime = time;
        }

        // Lluvia sobre su dueño
        boolean raining = world.isRainingAt(owner.blockPosition());
        if (raining && !wasRainingOnOwner) {
            say(AshaLine.RAIN, 20 * 120, 0.5);
        }
        wasRainingOnOwner = raining;

        // El Nether
        net.minecraft.resources.ResourceKey<Level> dimension = world.dimension();
        if (lastWatchedDimension != null && dimension != lastWatchedDimension && dimension == Level.NETHER) {
            sayLater(AshaLine.NETHER, 100, 0, 0.7);
        }
        lastWatchedDimension = dimension;

        // Cueva profunda (una vez cada vez que baja de la cota 0)
        boolean deep = dimension == Level.OVERWORLD && owner.getY() < 0 && !world.canSeeSky(eyes);
        if (deepCaveArmed && deep) {
            deepCaveArmed = false;
            say(AshaLine.DEEP_CAVE, 20 * 300, 0.6);
        } else if (!deepCaveArmed && owner.getY() > 12) {
            deepCaveArmed = true;
        }

        // Un comentario suelto de vez en cuando, si todo va tranquilo
        if (tickCount >= nextIdleAt && calm && !isResting() && chop == Chop.NONE && hay == Hay.NONE && !eating && !straying && !rushing
                && survival == Survival.OK && distanceToSqr(owner) < 10.0 * 10.0) {
            nextIdleAt = tickCount + 20 * 60 * (4 + random.nextInt(4));
            // "Me pregunto qué habrá tras esa colina" (variante 2 de la charla suelta, según el orden de asha-frases.json) solo
            // al aire libre: dentro de una cueva, o con cualquier bloque encima, no tiene sentido
            boolean outdoors = world.canSeeSky(blockPosition().above());
            say(AshaLine.IDLE, 0, 0.8, outdoors ? 0 : IDLE_HILL_VARIANT);
        }
    }

    // --- Huir de los creepers ---
    // En cuanto VE un creeper cerca (o lo oye silbar) echa a correr en dirección contraria dando saltos, y avisa. Los creepers
    // no los ataca (explotan); solo los mantiene a distancia, o les dispara si lleva un arco (ver shouldEngage y hasBow)
    private int fleeHopTimer;

    private class FleeCreeperGoal extends Goal {
        @Nullable
        private Creeper creeper;
        private int recalc;

        FleeCreeperGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Nullable
        private Creeper nearestCreeper(double radius) {
            Creeper best = null;
            for (Creeper candidate : level().getEntitiesOfClass(Creeper.class, getBoundingBox().inflate(radius, radius / 2, radius), Creeper::isAlive)) {
                if (best == null || distanceToSqr(candidate) < distanceToSqr(best)) {
                    best = candidate;
                }
            }
            return best;
        }

        @Override
        public boolean canUse() {
            if (dismissing || isLost() || isInWater()) {
                return false;
            }
            Creeper nearest = nearestCreeper(8.0);
            if (nearest == null || (!hasLineOfSight(nearest) && !nearest.isIgnited() && nearest.getSwellDir() <= 0)) {
                return false;
            }
            creeper = nearest;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return creeper != null && creeper.isAlive() && !dismissing && !isInWater() && distanceToSqr(creeper) < 14.0 * 14.0;
        }

        @Override
        public void start() {
            recalc = 0;
            fleeHopTimer = 0;
            setSprinting(true);
            say(AshaLine.CREEPER_WARN, 20 * 20, 1.0);
        }

        @Override
        public void tick() {
            if (creeper == null) {
                return;
            }
            if (--recalc <= 0) {
                recalc = 8;
                Vec3 away = LandRandomPos.getPosAway(CompanionEntity.this, 14, 7, creeper.position());
                if (away != null) {
                    getNavigation().moveTo(away.x, away.y, away.z, RUN_SPEED);
                    setParkourAim(away);
                }
            }
            // Corre a saltitos
            if (onGround() && --fleeHopTimer <= 0) {
                jumpFromGround();
                fleeHopTimer = 7 + random.nextInt(6);
            }
        }

        @Override
        public void stop() {
            setSprinting(false);
            getNavigation().stop();
            creeper = null;
        }
    }

    // --- Darle comida a su dueño ---
    // Cuando le dice que está herido o con hambre, lo mira y le tira comida de su bolsa (si tiene)
    private int giveFoodAt = -1;
    private int giveFoodUntil;
    private boolean foodGiftSaid;

    private void scheduleFoodGift(int delayTicks) {
        if (!hasEdibleFood() || (survival != Survival.OK && edibleStacks() < 2)) {
            return;
        }
        giveFoodAt = tickCount + delayTicks;
        giveFoodUntil = giveFoodAt + 20 * 8;
        foodGiftSaid = false;
    }

    private int edibleStacks() {
        int count = 0;
        for (int i = 0; i < bag.getContainerSize(); i++) {
            FoodProperties food = bag.getItem(i).get(DataComponents.FOOD);
            if (food != null && !isBadFood(food)) {
                count += bag.getItem(i).getCount();
            }
        }
        return count;
    }

    private boolean foodGiftActive() {
        ServerPlayer owner = getOwner();
        if (giveFoodAt < 0 || tickCount < giveFoodAt) {
            return false;
        }
        if (tickCount >= giveFoodUntil || owner == null || owner.level() != level() || !hasEdibleFood() || isResting() || dismissing || isLost()
                || getTarget() != null || rushing || isInWater() || distanceToSqr(owner) > 24.0 * 24.0) {
            giveFoodAt = -1;
            return false;
        }
        return true;
    }

    // Tira al suelo, hacia su dueño, 1 o 2 unidades de la comida más nutritiva que lleva
    private void throwFoodTo(ServerPlayer owner) {
        int best = -1;
        int bestNutrition = -1;
        for (int i = 0; i < bag.getContainerSize(); i++) {
            FoodProperties food = bag.getItem(i).get(DataComponents.FOOD);
            if (food != null && !isBadFood(food) && food.nutrition() > bestNutrition) {
                best = i;
                bestNutrition = food.nutrition();
            }
        }
        if (best < 0) {
            return;
        }
        ItemStack stack = bag.getItem(best);
        ItemStack out = stack.split(Math.min(stack.getCount(), stack.getCount() >= 3 ? 2 : 1));
        bag.setChanged();
        ItemEntity drop = new ItemEntity(level(), getX(), getEyeY() - 0.3, getZ(), out);
        Vec3 direction = owner.getEyePosition().subtract(drop.position()).normalize();
        drop.setDeltaMovement(direction.x * 0.3, direction.y * 0.3 + 0.1, direction.z * 0.3);
        drop.setPickUpDelay(15);
        drop.setThrower(this);
        level().addFreshEntity(drop);
        doSwing();
    }

    // Se acerca a su dueño, lo mira, dice "Toma, para ti" y le tira la comida
    private class GiveFoodGoal extends Goal {
        GiveFoodGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return foodGiftActive();
        }

        @Override
        public boolean canContinueToUse() {
            return foodGiftActive();
        }

        @Override
        public void tick() {
            ServerPlayer owner = getOwner();
            if (owner == null) {
                return;
            }
            getLookControl().setLookAt(owner, 30.0f, 30.0f);
            if (distanceToSqr(owner) > 3.5 * 3.5) {
                if (getNavigation().isDone() || tickCount % 10 == 0) {
                    getNavigation().moveTo(owner, 1.2);
                }
                return;
            }
            getNavigation().stop();
            if (!foodGiftSaid) {
                foodGiftSaid = true;
                say(AshaLine.FOOD_GIVE);
                giveFoodAt = tickCount + 12;
                return;
            }
            throwFoodTo(owner);
            giveFoodAt = -1;
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    // ---------------------------------------------------------------- vida propia

    // Recoge del suelo lo que le interesa (etiqueta comfyscompanions:asha_pickups) si le cabe en la bolsa.
    // Ignora lo que ha tirado su propio dueño a propósito
    private void pickUpNearbyItems() {
        List<ItemEntity> items = level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(1.5, 0.5, 1.5));
        for (ItemEntity item : items) {
            ItemStack stack = item.getItem();
            if (!item.isAlive() || item.hasPickUpDelay() || !wantsItem(item)) {
                continue;
            }
            // Las antorchas que le tira su dueño en la oscuridad no van a la bolsa: se las pone en la mano secundaria
            if (isTorch(stack)) {
                equipTorch(item);
                continue;
            }
            boolean fromOwner = thrownByOwner(item);
            ItemStack rest = bag.addItem(stack.copy());
            int taken = stack.getCount() - rest.getCount();
            if (taken > 0) {
                take(item, taken);
                // Le tiras comida cuando está débil: se lo agradece
                if (fromOwner && survival != Survival.OK && stack.has(DataComponents.FOOD)) {
                    ServerPlayer owner = getOwner();
                    if (owner != null) {
                        CompanionVoice.sayAsha(this, owner, AshaLine.FOOD_THANKS);
                    }
                }
                if (stack.is(ItemTags.LOGS)) {
                    sessionLogs += taken;
                }
                ItemStack collected = stack.copyWithCount(taken);
                if (rest.isEmpty()) {
                    item.discard();
                } else {
                    item.setItem(rest);
                }
                onItemCollected(collected);
            }
        }
    }

    private boolean thrownByOwner(ItemEntity item) {
        return ownerId != null && item.getOwner() != null && ownerId.equals(item.getOwner().getUUID());
    }

    // De vez en cuando, parada y tranquila, da un saltito
    private void tickRandomJump() {
        if (onGround() && getTarget() == null && getNavigation().isDone() && !isInWater() && !isResting() && !straying
                && random.nextInt(500) == 0) {
            getJumpControl().jump();
        }
    }

    // Cada cierto tiempo, si su dueño está cerca y le cabe lo que consiga, caza un animal de granja que tenga a la vista
    // (cerdo, vaca, oveja, gallina o conejo); el AttackGoal lo persigue y el CollectItemsGoal recoge lo que suelte
    private void tickHunt() {
        if (tickHuntSession()) {
            return;
        }
        if (!Config.ASHA_HUNTS_ANIMALS.get() || isLost() || climb != Climb.NONE || getTarget() != null || rushing || tickCount < passiveBlockedUntil
                || survival != Survival.OK) {
            return;
        }
        huntCooldown -= 20;
        if (huntCooldown > 0) {
            return;
        }
        ServerPlayer owner = getOwner();
        if (owner == null || owner.level() != level() || distanceToSqr(owner) > 16.0 * 16.0 || !hasFreeBagSlot()) {
            huntCooldown = 20 * 15;
            return;
        }
        List<Animal> prey = level().getEntitiesOfClass(Animal.class, getBoundingBox().inflate(12.0, 4.0, 12.0), this::isHuntable);
        if (prey.isEmpty()) {
            huntCooldown = 20 * 30;
            return;
        }
        Animal nearest = prey.get(0);
        for (Animal animal : prey) {
            if (distanceToSqr(animal) < distanceToSqr(nearest)) {
                nearest = animal;
            }
        }
        setTarget(nearest);
        int cooldown = Config.ASHA_HUNT_COOLDOWN_SECONDS.get();
        huntCooldown = 20 * (cooldown + random.nextInt(cooldown / 2 + 1));
    }

    // Cacería iniciada porque su dueño golpeó un animal: va a por ese y después sigue buscando presas cerca, hasta que no
    // queden, se le llene la bolsa o llegue al máximo de piezas por tanda
    private static final int HUNT_SESSION_MAX = 8;
    private int huntSessionUntil;
    private int huntSessionHunts;

    private void startHuntSession(Animal first, ServerPlayer owner) {
        if (!Config.ASHA_HUNTS_ANIMALS.get() || rushing || survival != Survival.OK || !hasFreeBagSlot()
                || first.distanceToSqr(owner) > 24.0 * 24.0) {
            return;
        }
        if (tickCount >= huntSessionUntil) {
            huntSessionHunts = 0;
        }
        huntSessionUntil = tickCount + 20 * 30;
        if (getTarget() == null || !getTarget().isAlive()) {
            huntSessionHunts++;
            setTarget(first);
        }
    }

    // Cada segundo, durante una cacería: si no tiene presa, elige la más cercana a ella. Devuelve true si la cacería sigue
    private boolean tickHuntSession() {
        if (tickCount >= huntSessionUntil) {
            return false;
        }
        ServerPlayer owner = getOwner();
        if (!Config.ASHA_HUNTS_ANIMALS.get() || isLost() || dismissing || rushing || survival != Survival.OK || !hasFreeBagSlot()
                || huntSessionHunts >= HUNT_SESSION_MAX || owner == null || owner.level() != level()) {
            huntSessionUntil = 0;
            return false;
        }
        if (getTarget() != null) {
            return true;
        }
        Animal nearest = null;
        for (Animal animal : level().getEntitiesOfClass(Animal.class, getBoundingBox().inflate(16.0, 4.0, 16.0),
                a -> isHuntable(a) && a.distanceToSqr(owner) <= 24.0 * 24.0)) {
            if (nearest == null || distanceToSqr(animal) < distanceToSqr(nearest)) {
                nearest = animal;
            }
        }
        if (nearest == null) {
            huntSessionUntil = 0;
            return false;
        }
        huntSessionHunts++;
        huntSessionUntil = tickCount + 20 * 30;
        setTarget(nearest);
        return true;
    }

    // No caza crías, animales con nombre ni atados (los que alguien cuida)
    private boolean isHuntable(Animal animal) {
        boolean game = animal instanceof Pig || animal instanceof Cow || animal instanceof Sheep || animal instanceof Chicken || animal instanceof Rabbit;
        return game && animal.isAlive() && !animal.isBaby() && !animal.hasCustomName() && !animal.isLeashed() && canAttack(animal);
    }

    private boolean hasFreeBagSlot() {
        for (int i = 0; i < bag.getContainerSize(); i++) {
            if (bag.getItem(i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public SimpleContainer bag() {
        return bag;
    }

    // ---------------------------------------------------------------- sentarse a descansar

    public boolean isResting() {
        return entityData.get(DATA_RESTING);
    }

    // Sentada, es más baja
    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_RESTING.equals(key)) {
            refreshDimensions();
        }
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        EntityDimensions normal = super.getDefaultDimensions(pose);
        if (pose == Pose.SWIMMING) {
            // Nadando bajo el agua, como un jugador: cuerpo tumbado
            return EntityDimensions.scalable(0.6f, 0.6f).withEyeHeight(0.4f);
        }
        if (pose == Pose.CROUCHING) {
            // Agachada, como un jugador: 1,5 de alto y los ojos a 1,27
            return EntityDimensions.scalable(0.6f, 1.5f).withEyeHeight(1.27f);
        }
        // Sentada en el suelo (el cuerpo baja ~0,63 bloques): 1,4 de alto y los ojos a 1 bloque
        return entityData != null && isResting() ? EntityDimensions.scalable(0.6f, 1.4f).withEyeHeight(1.0f) : normal;
    }

    // Solo cliente: 0,6 s para sentarse del todo (o levantarse), para que las piernas se doblen y se estiren poco a poco
    private void tickRestAnimation() {
        if (clientSwingTicks > 0) {
            clientSwingTicks--;
        }
        restAnimO = restAnim;
        float step = 1.0f / 12.0f;
        restAnim = isResting() ? Math.min(1.0f, restAnim + step) : Math.max(0.0f, restAnim - step);
    }

    // Cuánto está sentada ahora mismo, de 0 (de pie) a 1 (sentada del todo). Lo usa el renderer
    public float restProgress(float partialTick) {
        float value = Mth.lerp(partialTick, restAnimO, restAnim);
        return value * value * (3.0f - 2.0f * value);
    }

    // Cada segundo: suma cansancio si se ha movido, ha peleado o ha trabajado; descansando se recupera
    private void tickFatigue() {
        if (isResting()) {
            fatigue = 0;
            fatiguePos = position();
            return;
        }
        boolean moved = fatiguePos != null && position().distanceToSqr(fatiguePos) > 2.0;
        fatiguePos = position();
        if (moved) {
            fatigue += rushing || urgent ? 2 : 1;
        }
        if (getTarget() != null || chop != Chop.NONE || hay != Hay.NONE) {
            fatigue += 1;
        }
    }

    // Cada segundo: ¿le apetece sentarse? Solo si está CANSADA (ha andado, peleado o trabajado un buen rato), estás cerca y
    // quieto desde hace un rato, sin enemigos por ahí, y pasado un tiempo desde el último descanso
    private void tickRestDecision(@Nullable ServerPlayer owner) {
        restCooldown -= 20;
        if (owner != null && owner.level() == level()) {
            if (lastOwnerPos != null && owner.position().distanceToSqr(lastOwnerPos) < 0.25) {
                ownerStillSeconds++;
            } else {
                ownerStillSeconds = 0;
            }
            lastOwnerPos = owner.position();
        } else {
            ownerStillSeconds = 0;
        }
        tickMusicRest(owner);
        if (!Config.ASHA_SITS_TO_REST.get() || owner == null || owner.level() != level() || isResting() || straying || rushing
                || restCooldown > 0 || getTarget() != null || !onGround() || isInWater() || chop != Chop.NONE || hay != Hay.NONE
                || climb != Climb.NONE || tickCount < followFirstUntil || survival != Survival.OK) {
            return;
        }
        // No está cansada: no le apetece sentarse (por ejemplo, al empezar un mundo)
        if (fatigue < Config.ASHA_REST_AFTER_ACTIVE_SECONDS.get()) {
            return;
        }
        if (distanceToSqr(owner) > 8.0 * 8.0 || ownerStillSeconds < 6) {
            return;
        }
        boolean enemiesAround = !level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(12.0), e -> e instanceof Enemy && e.isAlive()).isEmpty();
        if (enemiesAround || random.nextInt(3) != 0) {
            return;
        }
        startRest(owner);
    }

    private void startRest(ServerPlayer owner) {
        entityData.set(DATA_RESTING, true);
        getNavigation().stop();
        stowHands();
        // Descansa entre 1 y 1,7 minutos, para que se note que está cansada de verdad
        restTicks = 20 * (60 + random.nextInt(41));
        restCooldown = 20 * 60 * 3;
        fatigue = 0;
        CompanionVoice.sayAsha(this, owner, AshaLine.SIT_START);
    }

    // ---------------------------------------------------------------- sentarse con la música (Comfy's Melodies)

    // Suena en el cliente de su dueño una CANCIÓN PARA DESCANSAR (invitesRest, como "Tales Beneath the Stars"). Si él se queda quieto
    // escuchándola, Asha puede ir a su lado, sentarse y decir algo tranquilo ("You should sit too."), para que se sienta acompañado e
    // invitado a descansar. Se sortea una vez por canción. Si luego él se sienta (Take a Seat), ella NO vuelve a sentarse ni dice la
    // frase de sentarse juntos: ya lo hizo por su cuenta; se queda sentada con él y se levanta cuando él se levante
    private boolean restSongPlaying;
    private boolean restSongRolled;
    // Ganó el sorteo y va hacia su dueño para sentarse / ya está sentada por la canción
    private boolean musicRestApproach;
    private boolean musicResting;
    private int musicRestEndedAt = -100_000;

    public void onOwnerRestSong(boolean playing) {
        restSongPlaying = playing;
        if (playing) {
            restSongRolled = false;
            return;
        }
        musicRestApproach = false;
        // Acabó la canción: se levanta unos segundos después (si él no se ha sentado con ella; entonces manda él)
        if (musicResting && isResting() && !sitWithOwner) {
            restTicks = Math.min(restTicks, 20 * (3 + random.nextInt(6)));
        }
    }

    // ¿Está tranquila y libre para sentarse a escuchar?
    private boolean canMusicRest(@Nullable ServerPlayer owner) {
        return Config.ASHA_SITS_TO_REST.get() && owner != null && owner.level() == level() && !isResting() && !ownerSitting
                && !straying && !rushing && getTarget() == null && onGround() && !isInWater() && chop == Chop.NONE && hay == Hay.NONE
                && climb == Climb.NONE && survival == Survival.OK && !eating && !dismissing && !isLost() && !enemyWithin(16.0);
    }

    // Cada segundo (desde tickRestDecision)
    private void tickMusicRest(@Nullable ServerPlayer owner) {
        if (!restSongPlaying || !canMusicRest(owner) || ownerStillSeconds < Config.ASHA_MUSIC_REST_STILL_SECONDS.get()) {
            musicRestApproach = false;
            return;
        }
        if (!musicRestApproach) {
            if (restSongRolled || distanceToSqr(owner) > 10.0 * 10.0) {
                return;
            }
            restSongRolled = true;
            if (random.nextDouble() >= Config.ASHA_MUSIC_REST_CHANCE.get()) {
                return;
            }
            musicRestApproach = true;
        }
        if (distanceToSqr(owner) > 2.8 * 2.8) {
            getNavigation().moveTo(owner, 0.9);
            return;
        }
        // A su lado: se sienta, lo mira y dice algo tranquilo
        musicRestApproach = false;
        musicResting = true;
        entityData.set(DATA_RESTING, true);
        getNavigation().stop();
        stowHands();
        // Hasta que acabe la canción (entonces se levanta en unos segundos, ver onOwnerRestSong), como mucho 4 minutos
        restTicks = 20 * 240;
        restCooldown = Math.max(restCooldown, 20 * 60 * 2);
        fatigue = 0;
        // (sin el comentario de los 30 segundos de un descanso normal: ya dice su frase ahora)
        restSeatedTicks = 610;
        lookTarget = owner.getEyePosition();
        lookTicks = 60;
        sayLater(AshaLine.REST_IDLE, 30);
    }

    public void stopRest() {
        if (musicResting) {
            musicRestEndedAt = tickCount;
        }
        musicResting = false;
        musicRestApproach = false;
        if (isResting()) {
            entityData.set(DATA_RESTING, false);
        }
        restTicks = 0;
        sitWithOwner = false;
        sitStandAt = -1;
        weakResting = false;
        restSeatedTicks = 0;
        restoreHands();
    }

    // --- Manos libres al sentarse ---
    // Para que se vea relajada, al sentarse guarda lo que lleve en las manos (arma, antorcha...) y se lo vuelve a poner al
    // levantarse (también si algo la interrumpe: combate, daño, una orden...)
    private ItemStack stowedMain = ItemStack.EMPTY;
    private ItemStack stowedOff = ItemStack.EMPTY;

    private void stowHands() {
        cancelEating();
        // Se guarda cada mano por separado: lo que ya estaba guardado se respeta y lo nuevo que aparezca en la mano
        // (un arma sacada de la bolsa, una antorcha recogida...) se guarda también
        stowedMain = stowSlot(EquipmentSlot.MAINHAND, stowedMain);
        stowedOff = stowSlot(EquipmentSlot.OFFHAND, stowedOff);
    }

    private ItemStack stowSlot(EquipmentSlot slot, ItemStack stowed) {
        ItemStack held = getItemBySlot(slot);
        if (held.isEmpty()) {
            return stowed;
        }
        setItemSlot(slot, ItemStack.EMPTY);
        if (stowed.isEmpty()) {
            return held.copy();
        }
        // Ya había algo guardado de esa mano: lo nuevo va a la bolsa (o al suelo si no cabe)
        ItemStack rest = bag.addItem(held.copy());
        if (!rest.isEmpty()) {
            spawnAtLocation(rest);
        }
        return stowed;
    }

    // Mientras está sentada las manos siguen libres aunque algo se las llene (salvo si está comiendo)
    private void keepHandsFree() {
        if (eating || (getMainHandItem().isEmpty() && getOffhandItem().isEmpty())) {
            return;
        }
        stowHands();
    }

    private void restoreHands() {
        if (stowedMain.isEmpty() && stowedOff.isEmpty()) {
            return;
        }
        // Si estaba comiendo, primero deja la comida (así no pisa el arma al devolvérsela)
        cancelEating();
        giveBack(EquipmentSlot.MAINHAND, stowedMain);
        giveBack(EquipmentSlot.OFFHAND, stowedOff);
        stowedMain = ItemStack.EMPTY;
        stowedOff = ItemStack.EMPTY;
    }

    // Devuelve un objeto a su mano; si alguien le puso otra cosa mientras tanto, el objeto va a la bolsa (o al suelo)
    private void giveBack(EquipmentSlot slot, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (getItemBySlot(slot).isEmpty()) {
            setItemSlot(slot, stack);
        } else {
            ItemStack rest = bag.addItem(stack);
            if (!rest.isEmpty()) {
                spawnAtLocation(rest);
            }
        }
    }

    // --- Un tentempié mientras descansa ---
    // Sentada, de vez en cuando se come algo de su bolsa aunque tenga la vida llena (solo por inmersión). Cada segundo hay un
    // 10 % de probabilidad, con 30 segundos de pausa tras cada bocado
    private int snackCooldown = 20 * 8;

    private void tickRestSnack() {
        if (tickCount % 20 != 0) {
            return;
        }
        if (snackCooldown > 0) {
            snackCooldown -= 20;
            return;
        }
        if (eating || getTarget() != null || random.nextInt(100) >= 10) {
            return;
        }
        List<Integer> edible = new ArrayList<>();
        for (int i = 0; i < bag.getContainerSize(); i++) {
            FoodProperties food = bag.getItem(i).get(DataComponents.FOOD);
            if (food != null && !isBadFood(food)) {
                edible.add(i);
            }
        }
        if (!edible.isEmpty()) {
            startEating(edible.get(random.nextInt(edible.size())));
            snackCooldown = 20 * 30;
        }
    }

    // Cada medio segundo mientras descansa: se levanta cuando acaba el tiempo y, si te alejas, corre hacia ti quejándose
    private void tickResting() {
        getNavigation().stop();
        tickRestSnack();
        ServerPlayer owner = getOwner();
        if (sitWithOwner) {
            // Está sentada porque su dueño se sentó: se levanta cuando él se levanta (ver tickSitCompanion)
            if (owner == null || owner.level() != level()) {
                stopRest();
            }
            return;
        }
        restTicks -= 10;
        if (owner == null || owner.level() != level()) {
            stopRest();
            return;
        }
        // A los 30 segundos sentada comenta algo tranquilo
        restSeatedTicks += 10;
        if (restSeatedTicks == 600) {
            say(AshaLine.REST_IDLE, 0, 0.7);
        }
        // Descansa por estar débil: recupera vida poco a poco y se levanta cuando ya no está débil
        if (weakResting) {
            weakRestHealTicks += 10;
            if (weakRestHealTicks >= Config.ASHA_REST_HEAL_SECONDS.get() * 20) {
                weakRestHealTicks = 0;
                heal(1.0f);
            }
            if (survival == Survival.OK) {
                stopRest();
                sayLater(AshaLine.REST_END, 15);
                return;
            }
        }
        if (distanceToSqr(owner) > 12.0 * 12.0) {
            stopRest();
            call(false);
            CompanionVoice.sayAsha(this, owner, AshaLine.SIT_ABANDONED);
            return;
        }
        if (restTicks <= 0) {
            stopRest();
            sayLater(AshaLine.REST_END, 15);
        }
    }

    // Cuánto lleva sentada en este descanso (ticks)
    private int restSeatedTicks;

    // ---------------------------------------------------------------- perderse a propósito

    private void endStray() {
        straying = false;
        strayTarget = null;
    }

    // Cada segundo: de vez en cuando (por defecto una vez cada ~12 minutos de media) se aleja sola, para que tengas que llamarla.
    // Vuelve por sí sola si te acercas a ella o pasados 4 minutos
    private void tickStray(@Nullable ServerPlayer owner) {
        if (straying) {
            strayTicks += 20;
            boolean ownerClose = owner != null && owner.level() == level() && distanceToSqr(owner) < 36.0;
            if (strayTicks > 20 * 240 || (ownerClose && strayTicks > 20 * 8)) {
                endStray();
                sayLater(AshaLine.STRAY_RETURN, 20);
            }
            return;
        }
        int minutes = Config.ASHA_STRAY_MINUTES.get();
        if (minutes <= 0 || isResting() || rushing || climb != Climb.NONE || getTarget() != null || survival != Survival.OK || owner == null || owner.level() != level()
                || distanceToSqr(owner) > 14.0 * 14.0 || random.nextInt(minutes * 60) != 0) {
            return;
        }
        BlockPos target = findStrayTarget(owner);
        if (target != null) {
            straying = true;
            strayTicks = 0;
            strayTarget = target;
            say(AshaLine.STRAY_LEAVE);
        }
    }

    @Nullable
    private BlockPos findStrayTarget(ServerPlayer owner) {
        ServerLevel serverLevel = (ServerLevel) level();
        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double distance = 22.0 + random.nextDouble() * 18.0;
            int x = (int) (owner.getX() + Math.cos(angle) * distance);
            int z = (int) (owner.getZ() + Math.sin(angle) * distance);
            if (!serverLevel.hasChunk(x >> 4, z >> 4)) {
                continue;
            }
            for (int y = owner.getBlockY() + 6; y >= owner.getBlockY() - 8; y--) {
                BlockPos pos = new BlockPos(x, y, z);
                if (CompanionManager.standable(serverLevel, pos)) {
                    return pos;
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- minerales

    @Nullable
    private static AshaLine oreLineOf(BlockState state) {
        if (state.is(Tags.Blocks.ORES_DIAMOND)) {
            return AshaLine.ORE_DIAMOND;
        } else if (state.is(Tags.Blocks.ORES_EMERALD)) {
            return AshaLine.ORE_EMERALD;
        } else if (state.is(Tags.Blocks.ORES_NETHERITE_SCRAP)) {
            return AshaLine.ORE_DEBRIS;
        } else if (state.is(Tags.Blocks.ORES_GOLD)) {
            return AshaLine.ORE_GOLD;
        } else if (state.is(Tags.Blocks.ORES_IRON)) {
            return AshaLine.ORE_IRON;
        } else if (state.is(Tags.Blocks.ORES_COPPER)) {
            return AshaLine.ORE_COPPER;
        } else if (state.is(Tags.Blocks.ORES_LAPIS)) {
            return AshaLine.ORE_LAPIS;
        } else if (state.is(Tags.Blocks.ORES_REDSTONE)) {
            return AshaLine.ORE_REDSTONE;
        } else if (state.is(Tags.Blocks.ORES_COAL)) {
            return AshaLine.ORE_COAL;
        }
        return null;
    }

    // Apunta como avisada toda la veta (los bloques iguales pegados a "start", hasta 64) y no solo el bloque que vio: así no
    // vuelve a avisar del bloque de al lado del mismo filón
    private void markVeinAlerted(ServerLevel serverLevel, BlockPos start) {
        net.minecraft.world.level.block.Block ore = serverLevel.getBlockState(start).getBlock();
        Set<Long> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start.asLong());
        while (!queue.isEmpty() && seen.size() < 64) {
            BlockPos current = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos next = current.offset(dx, dy, dz);
                        if (!seen.contains(next.asLong()) && serverLevel.hasChunkAt(next) && serverLevel.getBlockState(next).is(ore)) {
                            seen.add(next.asLong());
                            queue.add(next);
                        }
                    }
                }
            }
        }
        alertedOres.addAll(seen);
        while (alertedOres.size() > ALERTED_ORES_MAX) {
            java.util.Iterator<Long> oldest = alertedOres.iterator();
            oldest.next();
            oldest.remove();
        }
    }

    // ¿Hay pelea ahora mismo? Ella con objetivo o herida hace poco, el dueño amenazado o atacando, o un enemigo muy cerca
    private boolean inCombat() {
        return getTarget() != null
                || tickCount - lastHurtTick < 100
                || tickCount - ownerThreatTick < 100
                || tickCount - ownerAttackTick < OWNER_FIGHTING_TICKS
                || enemyWithin(10.0);
    }

    // Cada 2 s mira a su alrededor (hasta ashaOreSightBlocks bloques, solo en zonas ya cargadas) y, si VE una mena (un rayo
    // desde sus ojos llega hasta ella sin chocar con otros bloques), te avisa. No avisa de la misma mena dos veces ni de
    // un mismo mineral más de una vez cada 90 s, y deja 25 s entre aviso y aviso
    private void tickOreSpotting(ServerPlayer owner) {
        if (tickCount - lastOreAlertTick < 20 * 25 || inCombat()) {
            return;
        }
        ServerLevel serverLevel = (ServerLevel) level();
        int radius = Config.ASHA_ORE_SIGHT_BLOCKS.get();
        int radiusY = Math.max(4, radius / 2);
        BlockPos origin = blockPosition();
        int minY = Math.max(serverLevel.getMinBuildHeight(), origin.getY() - radiusY);
        int maxY = Math.min(serverLevel.getMaxBuildHeight() - 1, origin.getY() + radiusY);

        List<BlockPos> found = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int cx = (origin.getX() - radius) >> 4; cx <= (origin.getX() + radius) >> 4; cx++) {
            for (int cz = (origin.getZ() - radius) >> 4; cz <= (origin.getZ() + radius) >> 4; cz++) {
                // getChunkNow solo mira lo que ya está cargado: nunca obliga al servidor a cargar o generar terreno
                LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                int x0 = Math.max(cx * 16, origin.getX() - radius);
                int x1 = Math.min(cx * 16 + 15, origin.getX() + radius);
                int z0 = Math.max(cz * 16, origin.getZ() - radius);
                int z1 = Math.min(cz * 16 + 15, origin.getZ() + radius);
                for (int x = x0; x <= x1; x++) {
                    for (int z = z0; z <= z1; z++) {
                        for (int y = minY; y <= maxY; y++) {
                            BlockState state = chunk.getBlockState(cursor.set(x, y, z));
                            if (!state.isAir() && state.is(Tags.Blocks.ORES)) {
                                AshaLine line = oreLineOf(state);
                                if (line != null && !alertedOres.contains(cursor.asLong())
                                        && tickCount - oreLastAlert.getOrDefault(line, -10_000) > 20 * 90) {
                                    found.add(cursor.immutable());
                                }
                            }
                        }
                    }
                }
            }
        }
        if (found.isEmpty()) {
            return;
        }
        found.sort(Comparator.comparingDouble(pos -> pos.distSqr(origin)));
        Vec3 eyes = getEyePosition();
        for (int i = 0; i < Math.min(8, found.size()); i++) {
            BlockPos pos = found.get(i);
            Vec3 center = Vec3.atCenterOf(pos);
            BlockHitResult hit = serverLevel.clip(new ClipContext(eyes, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            boolean visible = hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos);
            if (!visible) {
                continue;
            }
            AshaLine line = oreLineOf(serverLevel.getBlockState(pos));
            if (line != null && CompanionVoice.sayAsha(this, owner, line)) {
                lastOreAlertTick = tickCount;
                oreLastAlert.put(line, tickCount);
                markVeinAlerted(serverLevel, pos);
                // Para felicitarte si luego la rompes (ver onOwnerBrokeOre)
                oreAlertedAt.put(pos.asLong(), tickCount);
                oreAlertedLine.put(pos.asLong(), line);
                if (oreAlertedAt.size() > 64) {
                    oreAlertedAt.clear();
                    oreAlertedLine.clear();
                }
                // Gira la cabeza hacia la mena un par de segundos
                lookTarget = center;
                lookTicks = 40;
                // Y se queda cerca de la mena unos segundos para que sepas dónde está (ver OreHoldGoal)
                // Si lleva un pico que sirve para esta mena, la pica ella misma; si no, se queda mirándola
                if (!startMining(pos)) {
                    startOreHold(pos);
                    // Si lleva algún pico pero no sirve para esta mena, lo dice (después de avisar de la mena)
                    if (Config.ASHA_MINES_ORES.get() && hasAnyPickaxe() && findPickaxe(serverLevel.getBlockState(pos)) == -1) {
                        sayLater(AshaLine.PICK_WEAK, 60, 20 * 30, 1.0);
                    }
                }
                return;
            }
            return; // Asha acababa de hablar: lo intenta en el siguiente repaso
        }
    }

    // --- Quedarse junto a la mena ---
    // Tras avisarte de una mena, Asha se acerca a ella (si puede) y se queda mirándola unos segundos para que veas dónde está.
    // Si te acercas a la mena, ya has visto lo que quería enseñarte y vuelve a lo suyo. Si no te acercas, cuando pasa el
    // tiempo sigue tras de ti como siempre
    private static final int ORE_HOLD_TICKS = 20 * 10;
    @Nullable
    private BlockPos oreHoldPos;
    private int oreHoldStart;
    private int oreHoldUntil;

    private void startOreHold(BlockPos pos) {
        if (isResting() || eating || rushing || straying || dismissing || isLost() || getTarget() != null
                || survival == Survival.CRITICAL) {
            return;
        }
        // Si estaba talando o cortando paja, lo deja en pausa durante la espera y lo retoma al acabar
        interruptTask();
        oreHoldPos = pos;
        oreHoldStart = tickCount;
        oreHoldUntil = tickCount + ORE_HOLD_TICKS;
    }

    // ¿Sigue esperando junto a la mena? Se acaba si pasa el tiempo, hay pelea, la llamas, la hieren, o te acercas a la mena
    private boolean oreHoldActive() {
        BlockPos pos = oreHoldPos;
        if (pos == null) {
            return false;
        }
        ServerPlayer owner = getOwner();
        boolean ended = tickCount >= oreHoldUntil || owner == null || owner.level() != level() || isLost() || dismissing
                || isResting() || rushing || eating || straying || getTarget() != null || isInWater() || tickCount - lastHurtTick < 40 || distanceToSqr(owner) > 30.0 * 30.0
                || (tickCount - oreHoldStart > 40 && owner.distanceToSqr(Vec3.atCenterOf(pos)) < 4.0 * 4.0);
        if (ended) {
            oreHoldPos = null;
        }
        return !ended;
    }

    private class OreHoldGoal extends Goal {
        private int recalc;

        OreHoldGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return oreHoldActive();
        }

        @Override
        public boolean canContinueToUse() {
            return oreHoldActive();
        }

        @Override
        public void start() {
            recalc = 0;
        }

        @Override
        public void tick() {
            BlockPos pos = oreHoldPos;
            if (pos == null) {
                return;
            }
            Vec3 center = Vec3.atCenterOf(pos);
            getLookControl().setLookAt(center.x, center.y, center.z);
            if (--recalc > 0) {
                return;
            }
            recalc = 10;
            // Los primeros 6 segundos camina hasta un sitio desde el que alcanza la mena; después solo espera
            if (canReach(center, pos, true) || tickCount - oreHoldStart > 20 * 6) {
                getNavigation().stop();
                return;
            }
            BlockPos spot = findApproachSpot(pos, center);
            if (spot != null) {
                getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
                setParkourAim(center);
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    // ---------------------------------------------------------------- antorchas

    private static boolean isTorch(ItemStack stack) {
        return stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH);
    }

    // Hace falta luz: donde está su dueño hay oscuridad de verdad (luz efectiva <= 7, que ya cuenta la noche: al aire libre
    // de noche es ~4; de día solo en cuevas o interiores sin luz). Se mide la luz real, no la hora, para no pedir antorchas de día
    private static boolean darkAround(ServerPlayer owner) {
        Level world = owner.level();
        BlockPos eyes = BlockPos.containing(owner.getEyePosition());
        return world.getMaxLocalRawBrightness(eyes) <= 7;
    }

    // Luz suficiente para no necesitar antorcha (de día, o un sitio bien iluminado). Umbral más alto que el de pedirla (7)
    // para que no se la ponga y quite sin parar en el límite
    private static boolean brightAround(ServerPlayer owner) {
        return owner.level().getMaxLocalRawBrightness(BlockPos.containing(owner.getEyePosition())) >= 10;
    }

    // Segundos seguidos que lleva con la antorcha en la mano sin hacerle falta
    private int torchUselessSeconds;

    // Cada segundo: si lleva la antorcha y donde está su dueño ya hay luz (día o sitio iluminado), a los 4 s la guarda en la bolsa
    private void tickTorchStow(ServerPlayer owner) {
        if (!isTorch(getOffhandItem()) || isResting() || !brightAround(owner)) {
            torchUselessSeconds = 0;
            return;
        }
        if (++torchUselessSeconds < 4) {
            return;
        }
        torchUselessSeconds = 0;
        ItemStack torch = getOffhandItem().copy();
        setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        ItemStack rest = bag.addItem(torch);
        if (!rest.isEmpty()) {
            spawnAtLocation(rest);
        }
    }

    // Hasta cuándo (tickCount) acepta una antorcha aunque ya no haga falta: tras pedirla
    private int torchAskedUntil;

    private boolean torchWanted(ItemStack thrown) {
        ServerPlayer owner = getOwner();
        if (owner == null || owner.level() != level() || (!darkAround(owner) && tickCount >= torchAskedUntil)) {
            return false;
        }
        ItemStack offhand = getOffhandItem();
        return offhand.isEmpty() || (ItemStack.isSameItemSameComponents(offhand, thrown) && offhand.getCount() < offhand.getMaxStackSize());
    }

    // Si la mano secundaria está libre y en la bolsa hay antorchas (se las ha dejado su dueño), se las pone
    private void equipTorchFromBag() {
        if (!getOffhandItem().isEmpty() || isResting()) {
            return;
        }
        SimpleContainer container = bag();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (isTorch(stack)) {
                setItemSlot(EquipmentSlot.OFFHAND, stack.copy());
                container.setItem(i, ItemStack.EMPTY);
                onTorchReceived();
                return;
            }
        }
    }

    // Lo que le interesa del suelo: lo de su lista (si no lo tiró su dueño) y, en la oscuridad, las antorchas, incluso las que tira su dueño
    private boolean wantsItem(ItemEntity item) {
        ItemStack stack = item.getItem();
        if (isTorch(stack)) {
            return torchWanted(stack);
        }
        // Lo que ella misma ha tirado (la madera que te ofrece) nunca lo vuelve a recoger
        if (item.getOwner() == this) {
            return false;
        }
        // Los troncos solo los recoge justo después de talar (así no se lleva los troncos que cortas tú)
        if (stack.is(ItemTags.LOGS)) {
            return tickCount < acceptLogsUntil;
        }
        // Con poca vida recoge cualquier comida buena, también la que le tira su dueño
        if (survival != Survival.OK) {
            FoodProperties food = stack.get(DataComponents.FOOD);
            if (food != null && !isBadFood(food)) {
                return true;
            }
        }
        // Pociones de curación y botellas de vida: las guarda para curarse (si no las ha tirado su dueño a propósito)
        if ((isHealPotion(stack) || isLifeBottle(stack)) && !thrownByOwner(item)) {
            return true;
        }
        // Bloques de construcción (tierra, piedra...): los guarda para escalar, hasta tener SCAFFOLD_KEEP
        if (stack.is(SCAFFOLD)) {
            return Config.ASHA_COLLECTS_BLOCKS.get() && stack.getItem() instanceof BlockItem && !thrownByOwner(item)
                    && countScaffold() < SCAFFOLD_KEEP && bag.canAddItem(stack);
        }
        return stack.is(PICKUPS) && !thrownByOwner(item);
    }

    // Se pone la antorcha en la mano secundaria (si ya lleva antorchas, las suma hasta llenar el montón)
    private void equipTorch(ItemEntity item) {
        ItemStack stack = item.getItem();
        ItemStack offhand = getOffhandItem();
        if (offhand.isEmpty()) {
            setItemSlot(EquipmentSlot.OFFHAND, stack.copy());
            take(item, stack.getCount());
            item.discard();
            onTorchReceived();
        } else {
            int moved = Math.min(offhand.getMaxStackSize() - offhand.getCount(), stack.getCount());
            offhand.grow(moved);
            stack.shrink(moved);
            take(item, moved);
            if (stack.isEmpty()) {
                item.discard();
            } else {
                item.setItem(stack);
            }
        }
    }

    // Cada segundo: si hace falta luz, no lleva antorcha y tú tienes alguna, te la pide ("Hey, dame una antorcha")
    private void tickTorchRequest(ServerPlayer owner) {
        torchAskCooldown -= 20;
        tickTorchStow(owner);
        if (darkAround(owner)) {
            equipTorchFromBag();
        }
        // Si te la pidió y no se la das: pasado un rato insiste, y más tarde se rinde con humor y no vuelve a pedirla en un buen rato
        if (torchAskedAt >= 0) {
            if (isTorch(getOffhandItem()) || !darkAround(owner)) {
                torchAskedAt = -1;
                torchStage = 0;
            } else {
                int waited = tickCount - torchAskedAt;
                if (torchStage == 0 && waited >= 20 * 75) {
                    torchStage = 1;
                    say(AshaLine.TORCH_IGNORED);
                } else if (torchStage == 1 && waited >= 20 * 150) {
                    say(AshaLine.TORCH_SULK);
                    torchAskCooldown = 20 * 60 * 10;
                    torchAskedAt = -1;
                    torchStage = 0;
                }
            }
        }
        if (torchAskCooldown > 0 || isTorch(getOffhandItem()) || distanceToSqr(owner) > 16.0 * 16.0 || !darkAround(owner)) {
            return;
        }
        boolean ownerHasTorch = false;
        for (ItemStack stack : owner.getInventory().items) {
            if (isTorch(stack)) {
                ownerHasTorch = true;
                break;
            }
        }
        if (ownerHasTorch && CompanionVoice.sayAsha(this, owner, AshaLine.GIVE_TORCH)) {
            torchAskCooldown = 20 * 150;
            torchAskedUntil = tickCount + 20 * 90;
            torchAskedAt = tickCount;
            torchStage = 0;
        }
    }

    // Cuándo te pidió la antorcha (-1 = no está esperando una) y en qué punto de su insistencia va
    private int torchAskedAt = -1;
    private int torchStage;

    // Acaba de ponerse una antorcha en la mano: si te la había pedido, te lo agradece
    private void onTorchReceived() {
        if (torchAskedAt >= 0) {
            torchAskedAt = -1;
            torchStage = 0;
            sayLater(AshaLine.TORCH_THANKS, 8);
        }
    }

    // ---------------------------------------------------------------- combate

    // El golpe de Asha: igual que Mob.doHurtTarget de Minecraft, pero leyendo el daño de ataque DIRECTAMENTE del atributo.
    // Better Mob Combat intercepta LivingEntity.getAttributeValue de los mobs con arma y les altera el daño de ataque
    // (por eso los zombis con arma no hacían daño y Asha tampoco); getAttribute(..).getValue() no pasa por ahí
    private void performAttack(LivingEntity target) {
        float damage = (float) getAttribute(Attributes.ATTACK_DAMAGE).getValue();
        DamageSource source = damageSources().mobAttack(this);
        if (level() instanceof ServerLevel serverLevel) {
            damage = EnchantmentHelper.modifyDamage(serverLevel, getMainHandItem(), target, source, damage);
        }
        boolean hit = target.hurt(source, damage);
        if (attackLogs < 20) {
            attackLogs++;
            ComfysCompanions.LOGGER.info("Asha golpea a {} con {} de daño (alcanzó: {}, arma: {})", target.getName().getString(), damage, hit,
                    getMainHandItem().getHoverName().getString());
        }
        if (hit) {
            float knockback = (float) getAttribute(Attributes.ATTACK_KNOCKBACK).getValue();
            if (knockback > 0.0f) {
                target.knockback(knockback * 0.5, Mth.sin(getYRot() * Mth.DEG_TO_RAD), -Mth.cos(getYRot() * Mth.DEG_TO_RAD));
                setDeltaMovement(getDeltaMovement().multiply(0.6, 1.0, 0.6));
            }
            if (level() instanceof ServerLevel serverLevel) {
                EnchantmentHelper.doPostAttackEffects(serverLevel, target, source);
            }
            setLastHurtMob(target);
        }
    }

    // ---------------------------------------------------------------- arco y ataques de pasada

    private boolean hasBow() {
        return getMainHandItem().getItem() instanceof BowItem;
    }

    // ¿Está su dueño en medio de la línea de tiro? (para no disparar a su dueño por la espalda)
    private boolean ownerInLineOfFire(LivingEntity target) {
        ServerPlayer owner = getOwner();
        if (owner == null || owner.level() != level()) {
            return false;
        }
        Vec3 from = getEyePosition();
        Vec3 to = target.getEyePosition();
        Vec3 line = to.subtract(from);
        double length = line.length();
        if (length < 1.0e-3) {
            return false;
        }
        Vec3 toOwner = owner.position().add(0, owner.getBbHeight() * 0.5, 0).subtract(from);
        double along = toOwner.dot(line) / length;
        if (along < 0.0 || along > length) {
            return false;
        }
        double sideways = toOwner.subtract(line.scale(along / length)).length();
        return sideways < 1.6;
    }

    // Empieza a tensar el arco contra "target" (si no está ya con ello). Devuelve true si está ocupada con el arco
    private boolean tryStartBow(LivingEntity target, int cooldownTicks) {
        if (bowDraw > 0) {
            return true;
        }
        if (bowCooldown > 0 || !hasBow() || isUsingItem() || eating || ownerInLineOfFire(target)) {
            return false;
        }
        bowTarget = target;
        bowDraw = 20;
        bowCooldownAfterShot = cooldownTicks;
        startUsingItem(InteractionHand.MAIN_HAND);
        return true;
    }

    // Cada tick: tensa el arco y, a los 20 ticks (un segundo), suelta la flecha
    private void tickBowDraw() {
        if (bowDraw <= 0) {
            return;
        }
        LivingEntity target = bowTarget;
        if (target == null || !target.isAlive() || !hasBow() || eating || dismissing) {
            bowDraw = 0;
            bowTarget = null;
            if (isUsingItem()) {
                stopUsingItem();
            }
            return;
        }
        if (!isOnTheMoveBow()) {
            getLookControl().setLookAt(target, 30.0f, 30.0f);
        }
        if (--bowDraw == 0) {
            if (!ownerInLineOfFire(target)) {
                shootArrow(target);
            }
            stopUsingItem();
            bowTarget = null;
            bowCooldown = bowCooldownAfterShot;
        }
    }

    // Disparando mientras corre con su dueño: los disparos son más espaciados y no se detiene a mirar
    private boolean isOnTheMoveBow() {
        return followFirst();
    }

    private int bowCooldownAfterShot = 30;

    // --- Enemigos que no alcanza con la espada ---
    // Si el enemigo está en un sitio alto (un saliente, un árbol) o flota (levitación, un fantasma...), no puede pegarle. Si
    // lleva un arco en la bolsa, se lo pone en la mano (guardando el arma) y le dispara; cuando el enemigo vuelve a estar a su
    // alcance, recupera el arma. Sin arco, sigue intentando llegar a él como siempre
    private boolean bowSwapped;
    private ItemStack bowSwappedMain = ItemStack.EMPTY;
    // Último tick en que tuvo un enemigo fuera de alcance (para no cambiar de arma a cada momento)
    private int bowNeededTick = -10_000;

    // ¿Está "target" donde ella no puede golpearle? Mucho más alto que ella, o en el aire sobre el suelo (levitando, volando)
    private boolean outOfMeleeReach(LivingEntity target) {
        double gap = target.getY() - getY();
        if (gap < 1.6) {
            return false;
        }
        boolean airborne = !target.onGround() && !target.isInWaterOrBubble() && !target.onClimbable() || target.hasEffect(MobEffects.LEVITATION);
        if (airborne) {
            return heightAboveGround(target) > 1.6;
        }
        return gap > 2.5;
    }

    // Cuántos bloques de aire hay bajo "entity" hasta el suelo (o el agua), mirando hasta 8
    private double heightAboveGround(LivingEntity entity) {
        BlockPos pos = entity.blockPosition();
        for (int i = 0; i <= 8; i++) {
            BlockPos cell = pos.below(i);
            if (!isPassable(cell) || !level().getFluidState(cell).isEmpty()) {
                return Math.max(0.0, entity.getY() - (cell.getY() + 1.0));
            }
        }
        return 8.0;
    }

    // Saca un arco de la bolsa y se lo pone en la mano principal. false si no tiene o está ocupada con otra cosa
    private boolean equipBowFromBag() {
        if (hasBow()) {
            return true;
        }
        if (bowSwapped || eating || isUsingItem() || chop != Chop.NONE || mine != Mine.NONE || hay != Hay.NONE || climb != Climb.NONE
                || !chopSwappedMain.isEmpty() || !swappedMain.isEmpty() || isResting()) {
            return false;
        }
        int slot = findSlot(stack -> stack.getItem() instanceof BowItem);
        if (slot < 0) {
            return false;
        }
        ItemStack bow = bag.getItem(slot);
        bag.setItem(slot, ItemStack.EMPTY);
        bowSwappedMain = getMainHandItem().copy();
        setItemSlot(EquipmentSlot.MAINHAND, bow);
        bowSwapped = true;
        return true;
    }

    // Guarda el arco en la bolsa y le devuelve su arma a la mano
    private void restoreSwordFromBow() {
        if (!bowSwapped) {
            return;
        }
        if (bowDraw > 0) {
            bowDraw = 0;
            bowTarget = null;
        }
        if (isUsingItem() && !eating) {
            stopUsingItem();
        }
        bowSwapped = false;
        ItemStack bow = getMainHandItem();
        ItemStack weapon = bowSwappedMain;
        bowSwappedMain = ItemStack.EMPTY;
        setItemSlot(EquipmentSlot.MAINHAND, weapon);
        if (!bow.isEmpty() && bow.getItem() instanceof BowItem) {
            ItemStack rest = bag.addItem(bow);
            if (!rest.isEmpty()) {
                spawnAtLocation(rest);
            }
        } else if (!bow.isEmpty()) {
            // Mientras tanto otra tarea le cambió lo que llevaba en la mano: eso va a la bolsa y el arma vuelve igualmente
            ItemStack rest = bag.addItem(bow);
            if (!rest.isEmpty()) {
                spawnAtLocation(rest);
            }
        }
    }

    // Cada medio segundo: si ya no tiene enemigos fuera de alcance desde hace un rato, vuelve a su arma de siempre
    private void tickBowSwap() {
        // Mientras otra tarea tiene lo que había en su mano apartado (comer, talar, picar), no se toca nada
        if (!bowSwapped || eating || !chopSwappedMain.isEmpty() || !swappedMain.isEmpty()) {
            return;
        }
        if (!hasBow()) {
            // Cambió de mano por otra tarea (comer, etc.): ya no tiene el arco puesto, el arma guardada vuelve a la bolsa
            bowSwapped = false;
            if (!bowSwappedMain.isEmpty()) {
                ItemStack rest = bag.addItem(bowSwappedMain);
                if (!rest.isEmpty()) {
                    spawnAtLocation(rest);
                }
            }
            bowSwappedMain = ItemStack.EMPTY;
            return;
        }
        LivingEntity target = getTarget();
        if (target != null && target.isAlive() && outOfMeleeReach(target)) {
            bowNeededTick = tickCount;
        } else if (tickCount - bowNeededTick > 40 && bowDraw == 0) {
            restoreSwordFromBow();
        }
    }

    // Igual que el disparo de un esqueleto (la flecha sale del arco que lleva en la mano)
    private void shootArrow(LivingEntity target) {
        ItemStack weapon = getMainHandItem();
        ItemStack ammo = getProjectile(weapon);
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, ammo, 1.0f, weapon);
        double dx = target.getX() - getX();
        double dy = target.getY(0.3333333333333333) - arrow.getY();
        double dz = target.getZ() - getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        arrow.shoot(dx, dy + horizontal * 0.2, dz, 1.6f, 10.0f - level().getDifficulty().getId() * 2.0f);
        playSound(SoundEvents.SKELETON_SHOOT, 1.0f, 1.0f / (getRandom().nextFloat() * 0.4f + 0.8f));
        level().addFreshEntity(arrow);
        doSwing();
    }

    // Mientras viene hacia su dueño (o enseguida después) no se detiene a pelear: ataca de pasada.
    // - Cuerpo a cuerpo, a lo que tenga a su alcance o a lo que esté pegado a su dueño (a unos 2 bloques de él)
    // - Con arco, a lo que esté más lejos, con unos segundos entre disparo y disparo para poder seguirte
    private void tickOnTheMoveAttack() {
        ServerPlayer owner = getOwner();
        if (owner == null || owner.level() != level() || isLost() || eating) {
            return;
        }
        if (tickCount % 5 == 0) {
            onTheMoveTarget = findOnTheMoveTarget(owner);
        }
        LivingEntity target = onTheMoveTarget;
        if (target == null || !target.isAlive()) {
            return;
        }
        double distance = distanceTo(target);
        boolean nearOwner = target.distanceTo(owner) <= 2.5;
        if ((distance <= 3.2 || (nearOwner && distance <= 4.5)) && attackCooldown <= 0 && inMeleeReach(target)
                && getSensing().hasLineOfSight(target)) {
            melee(target);
        } else if (getSensing().hasLineOfSight(target)) {
            boolean unreachable = outOfMeleeReach(target);
            if (unreachable) {
                bowNeededTick = tickCount;
            }
            if ((distance > 4.5 && distance < 22.0 && hasBow()) || (unreachable && distance < 26.0 && (hasBow() || equipBowFromBag()))) {
                tryStartBow(target, 60 + random.nextInt(40));
            }
        }
    }

    // El enemigo al que atacar de pasada: el más pegado a ella o a su dueño
    @Nullable
    private LivingEntity findOnTheMoveTarget(ServerPlayer owner) {
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (Mob mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(20.0, 6.0, 20.0),
                e -> e instanceof Enemy && !(e instanceof Creeper) && e.isAlive())) {
            if (!canAttack(mob) || !mayFight(mob)) {
                continue;
            }
            double score = Math.min(distanceToSqr(mob), mob.distanceToSqr(owner));
            if (score < bestScore) {
                bestScore = score;
                best = mob;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- talar madera

    private int freeBagSlots() {
        int free = 0;
        for (int i = 0; i < bag.getContainerSize(); i++) {
            if (bag.getItem(i).isEmpty()) {
                free++;
            }
        }
        return free;
    }

    // ¿Hay algo que ahora mismo le impide salir a talar? (sin contar el tiempo de espera entre talas)
    private boolean chopBlocked(@Nullable ServerPlayer owner) {
        return !Config.ASHA_CHOPS_WOOD.get() || chop != Chop.NONE || hay != Hay.NONE || oreHoldPos != null || mine != Mine.NONE || climb != Climb.NONE || owner == null
                || owner.level() != level() || distanceToSqr(owner) > 16.0 * 16.0 || getTarget() != null || isResting() || straying
                || rushing || eating || dismissing || isLost() || tickCount < passiveBlockedUntil || survival != Survival.OK
                || !level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    // --- Tarea en pausa ("memoria") ---
    // Si algo la interrumpe a mitad de una tarea larga (un enemigo, un golpe, el aviso de una mena), apunta cuál era. Cuando
    // la interrupción acaba, la retoma sola, siempre que no hayan pasado más de 2 minutos. Las órdenes tuyas (G/B), la
    // debilidad, la muerte o un fallo de la propia tarea NO se apuntan: ahí la tarea se olvida como antes
    private enum Paused { NONE, HAY, CHOP }

    private static final int PAUSE_TICKS = 20 * 120;
    private Paused pausedTask = Paused.NONE;
    private int pausedUntil;

    // Interrumpe lo que esté haciendo y lo apunta para retomarlo
    private void interruptTask() {
        if (chop != Chop.NONE) {
            pausedTask = Paused.CHOP;
            pausedUntil = tickCount + PAUSE_TICKS;
        } else if (hay != Hay.NONE && hayFocus != null && tickCount < hayHelpUntil) {
            pausedTask = Paused.HAY;
            pausedUntil = tickCount + PAUSE_TICKS;
        }
        abortChop();
    }

    // Cada segundo: si tiene una tarea en pausa y ya nada se lo impide, la reanuda
    private void tickResumeTask(@Nullable ServerPlayer owner) {
        if (pausedTask == Paused.NONE) {
            return;
        }
        if (tickCount >= pausedUntil || owner == null || dismissing || isLost()) {
            pausedTask = Paused.NONE;
            return;
        }
        if (hay != Hay.NONE || chop != Chop.NONE) {
            // Ya ha empezado otra cosa (o la misma por su cuenta)
            pausedTask = Paused.NONE;
            return;
        }
        switch (pausedTask) {
            case HAY -> {
                if (hayFocus == null || hayBlocker(owner, true) != null) {
                    return; // todavía no puede: lo intenta de nuevo el segundo siguiente
                }
                pausedTask = Paused.NONE;
                // Le da un margen para que la ayuda no caduque justo al volver
                hayHelpUntil = Math.max(hayHelpUntil, tickCount + 20 * 30);
                tickHayDecision(owner);
            }
            case CHOP -> {
                if (chopBlocked(owner) || freeBagSlots() < 2) {
                    return;
                }
                pausedTask = Paused.NONE;
                chopCooldown = 0;
                tickChopDecision(owner);
            }
            default -> {
            }
        }
    }

    private static final int IDLE_HILL_VARIANT = 2;

    // Cada segundo: de vez en cuando (pasado el tiempo de espera) sale a talar un árbol natural cercano si tú estás cerca,
    // ella está tranquila y le caben los troncos en la bolsa
    private void tickChopDecision(@Nullable ServerPlayer owner) {
        chopCooldown -= 20;
        if (chopCooldown > 0 || chopBlocked(owner)) {
            return;
        }
        if (freeBagSlots() < 2) {
            chopCooldown = 20 * 30;
            return;
        }
        int cooldown = Config.ASHA_CHOP_COOLDOWN_SECONDS.get();
        chopCooldown = 20 * (cooldown + random.nextInt(cooldown / 2 + 1));
        BlockPos base = findTree();
        if (base == null) {
            treeLogs.clear();
            chopCooldown = 20 * 60;
            return;
        }
        // Corta la madera con las manos vacías: guarda el arma hasta que termine
        chopSwappedMain = getMainHandItem().copy();
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        treeBase = base;
        chop = Chop.TO_TREE;
        say(AshaLine.WOOD_START, 0, 1.0);
        chopTimer = 0;
        sessionLogs = 0;
        logsCut = 0;
        reachTimer = 0;
        skippedLogs.clear();
        fallenLogs = new ArrayList<>();
        currentFallen = null;
        breaker.cancel();
    }

    // Si algo interrumpe el viaje (te llama, hay combate, se va, come...) lo deja y vuelve a sacar el arma
    private void checkChopAbort(@Nullable ServerPlayer owner) {
        if (chop != Chop.NONE && (dismissing || rushing || getTarget() != null || eating || isResting() || isLost() || owner == null || owner.level() != level())) {
            interruptTask();
        }
    }

    public void abortChop() {
        abortMine();
        abortHay();
        abortClimb();
        if (chop == Chop.NONE && chopSwappedMain.isEmpty()) {
            return;
        }
        breaker.cancel();
        currentFallen = null;
        chop = Chop.NONE;
        treeLogs.clear();
        treeBase = null;
        acceptLogsUntil = 0;
        sessionLogs = 0;
        restoreMainHand();
        if (!level().isClientSide) {
            getNavigation().stop();
        }
    }

    // Le devuelve el arma a la mano. Si mientras tanto alguien le puso otra cosa en la mano, el arma va a la bolsa
    private void restoreMainHand() {
        if (chopSwappedMain.isEmpty()) {
            return;
        }
        if (getMainHandItem().isEmpty()) {
            setItemSlot(EquipmentSlot.MAINHAND, chopSwappedMain);
        } else {
            ItemStack rest = bag.addItem(chopSwappedMain);
            if (!rest.isEmpty()) {
                spawnAtLocation(rest);
            }
        }
        chopSwappedMain = ItemStack.EMPTY;
    }

    // Busca un árbol NATURAL cerca (solo en zonas ya cargadas): un tronco sobre tierra cuyo grupo de troncos tiene hojas
    // naturales (no "persistentes", que son las que pone un jugador). Así no tala los pilares de tronco de una casa.
    // Deja en treeLogs los troncos de abajo arriba (hasta 24) y devuelve el primero
    @Nullable
    private BlockPos findTree() {
        ServerLevel serverLevel = (ServerLevel) level();
        BlockPos origin = blockPosition();
        int radius = 12;
        List<BlockPos> bases = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int cx = (origin.getX() - radius) >> 4; cx <= (origin.getX() + radius) >> 4; cx++) {
            for (int cz = (origin.getZ() - radius) >> 4; cz <= (origin.getZ() + radius) >> 4; cz++) {
                LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                int x0 = Math.max(cx * 16, origin.getX() - radius);
                int x1 = Math.min(cx * 16 + 15, origin.getX() + radius);
                int z0 = Math.max(cz * 16, origin.getZ() - radius);
                int z1 = Math.min(cz * 16 + 15, origin.getZ() + radius);
                for (int x = x0; x <= x1; x++) {
                    for (int z = z0; z <= z1; z++) {
                        for (int y = origin.getY() - 4; y <= origin.getY() + 6; y++) {
                            if (chunk.getBlockState(cursor.set(x, y, z)).is(BlockTags.LOGS)
                                    && chunk.getBlockState(cursor.set(x, y - 1, z)).is(BlockTags.DIRT)) {
                                bases.add(new BlockPos(x, y, z));
                            }
                        }
                    }
                }
            }
        }
        bases.sort(Comparator.comparingDouble(pos -> pos.distSqr(origin)));
        for (int i = 0; i < Math.min(6, bases.size()); i++) {
            List<BlockPos> cluster = naturalTreeLogs(serverLevel, bases.get(i));
            if (cluster != null) {
                treeLogs.clear();
                treeLogs.addAll(cluster);
                return bases.get(i);
            }
        }
        return null;
    }

    // Los troncos conectados al de la base (hasta 60). Es un árbol natural si tiene al menos 4 hojas no persistentes cerca
    @Nullable
    private static List<BlockPos> naturalTreeLogs(ServerLevel level, BlockPos base) {
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(base);
        seen.add(base);
        while (!queue.isEmpty() && seen.size() < 60) {
            BlockPos current = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos next = current.offset(dx, dy, dz);
                        if (!seen.contains(next) && level.hasChunkAt(next) && level.getBlockState(next).is(BlockTags.LOGS)) {
                            seen.add(next);
                            queue.add(next);
                        }
                    }
                }
            }
        }
        Set<BlockPos> leaves = new HashSet<>();
        for (BlockPos log : seen) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos around = log.offset(dx, dy, dz);
                        if (level.hasChunkAt(around)) {
                            BlockState state = level.getBlockState(around);
                            if (state.is(BlockTags.LEAVES) && state.hasProperty(BlockStateProperties.PERSISTENT)
                                    && !state.getValue(BlockStateProperties.PERSISTENT)) {
                                leaves.add(around);
                            }
                        }
                    }
                }
            }
        }
        if (leaves.size() < 4) {
            return null;
        }
        List<BlockPos> logs = new ArrayList<>(seen);
        logs.sort(Comparator.<BlockPos>comparingInt(pos -> pos.getY()).thenComparingDouble(pos -> pos.distSqr(base)));
        return logs.size() > 24 ? new ArrayList<>(logs.subList(0, 24)) : logs;
    }

    // Cuántos troncos lleva en la bolsa
    private int logsInBag() {
        int total = 0;
        for (int i = 0; i < bag.getContainerSize(); i++) {
            ItemStack stack = bag.getItem(i);
            if (stack.is(ItemTags.LOGS)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    // Lanza un montón de troncos de su bolsa hacia ti (como cuando tú tiras un objeto)
    private void throwLogsTo(ServerPlayer owner) {
        for (int i = 0; i < bag.getContainerSize(); i++) {
            ItemStack stack = bag.getItem(i);
            if (stack.is(ItemTags.LOGS) && sessionLogs > 0) {
                int amount = Math.min(Math.min(stack.getCount(), 16), sessionLogs);
                ItemStack out = stack.split(amount);
                sessionLogs -= amount;
                ItemEntity drop = new ItemEntity(level(), getX(), getEyeY() - 0.3, getZ(), out);
                Vec3 direction = owner.getEyePosition().subtract(drop.position()).normalize();
                drop.setDeltaMovement(direction.x * 0.3, direction.y * 0.3 + 0.1, direction.z * 0.3);
                drop.setPickUpDelay(15);
                drop.setThrower(this);
                level().addFreshEntity(drop);
                doSwing();
                return;
            }
        }
        sessionLogs = 0;
    }

    private void finishChopSession() {
        breaker.cancel();
        currentFallen = null;
        chop = Chop.NONE;
        treeLogs.clear();
        treeBase = null;
        acceptLogsUntil = 0;
        sessionLogs = 0;
        restoreMainHand();
        getNavigation().stop();
    }

    // ---- Cómo tala: igual que un jugador
    // 1. Va hasta el árbol y rompe SOLO el primer tronco, con la mano vacía, a la velocidad de un jugador y con su alcance.
    // 2. A partir de ahí no toca nada más del árbol: si Tree Physics + Sable están en el pack, el árbol cae solo con la
    //    física; las hojas se caen (o no) según los mods instalados, no según Asha.
    // 3. Cuando el árbol caído se queda quieto, parte sus troncos uno a uno, también como un jugador.
    // Si el árbol no cae (no hay física), parte los troncos que alcanza desde donde está y ya.

    // Sub-niveles que ya existían al empezar a talar (para reconocer después el árbol caído)
    private Set<UUID> ignoredSubLevels = new HashSet<>();

    // ¿Puede romper el bloque cuyo centro está en "center" desde donde está? Alcance de jugador y, si "checkSight", sin
    // ningún otro bloque de por medio
    private boolean canReach(Vec3 center, @Nullable BlockPos block, boolean checkSight) {
        Vec3 eyes = getEyePosition();
        if (eyes.distanceTo(center) > AshaBreaker.REACH - 0.6) {
            return false;
        }
        if (!checkSight) {
            return true;
        }
        BlockHitResult hit = level().clip(new ClipContext(eyes, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS || (block != null && hit.getBlockPos().equals(block));
    }

    // Un sitio firme cerca del bloque desde el que puede alcanzarlo
    @Nullable
    private BlockPos findApproachSpot(BlockPos target, Vec3 center) {
        // Primero busca un sitio desde el que VE el bloque (sin otros bloques de por medio, p. ej. otras pacas de un montón);
        // si no hay ninguno, el más cercano sin mirar eso
        BlockPos withSight = findApproachSpot(target, center, true);
        return withSight != null ? withSight : findApproachSpot(target, center, false);
    }

    @Nullable
    private BlockPos findApproachSpot(BlockPos target, Vec3 center, boolean requireSight) {
        ServerLevel serverLevel = (ServerLevel) level();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -2; dy <= 1; dy++) {
                    BlockPos spot = target.offset(dx, dy, dz);
                    if (!CompanionManager.standable(serverLevel, spot)) {
                        continue;
                    }
                    Vec3 eyes = Vec3.atBottomCenterOf(spot).add(0, getEyeHeight(), 0);
                    if (eyes.distanceTo(center) > AshaBreaker.REACH - 1.2) {
                        continue;
                    }
                    double distance = spot.distSqr(blockPosition());
                    if (distance >= bestDistance) {
                        continue;
                    }
                    if (requireSight) {
                        BlockHitResult hit = serverLevel.clip(new ClipContext(eyes, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
                        if (hit.getType() != HitResult.Type.MISS && !hit.getBlockPos().equals(target)) {
                            continue;
                        }
                    }
                    bestDistance = distance;
                    best = spot;
                }
            }
        }
        return best;
    }

    // Se aleja del punto hasta quedar a "distance" bloques (para no estar debajo de un árbol que cae)
    private void stepBackFrom(Vec3 point, double distance) {
        if (distanceToSqr(point.x, point.y, point.z) >= distance * distance) {
            getNavigation().stop();
            return;
        }
        if (!getNavigation().isDone() && tickCount % 10 != 0) {
            return;
        }
        Vec3 away = new Vec3(getX() - point.x, 0, getZ() - point.z);
        if (away.lengthSqr() < 0.01) {
            away = new Vec3(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5);
        }
        Vec3 destination = point.add(away.normalize().scale(distance));
        getNavigation().moveTo(destination.x, getY(), destination.z, 1.2);
    }

    private int standingLogCount() {
        int count = 0;
        for (BlockPos log : treeLogs) {
            if (level().getBlockState(log).is(BlockTags.LOGS)) {
                count++;
            }
        }
        return count;
    }

    private void enterCollecting() {
        breaker.cancel();
        currentFallen = null;
        chop = Chop.COLLECTING;
        chopTimer = 0;
        acceptLogsUntil = tickCount + 20 * 25;
    }

    private void tickToTree() {
        BlockPos base = treeBase;
        if (base == null || chopTimer > 20 * 25) {
            abortChop();
            return;
        }
        Vec3 center = Vec3.atCenterOf(base);
        if (canReach(center, base, true)) {
            getNavigation().stop();
            // Se apunta qué sub-niveles hay ahora, para reconocer luego el árbol caído
            ignoredSubLevels = new HashSet<>(SableCompat.subLevelIds((ServerLevel) level(), center, 60.0));
            acceptLogsUntil = tickCount + 20 * 40;
            chop = Chop.FIRST_CUT;
            chopTimer = 0;
            breaker.start(base, center);
            return;
        }
        if (getNavigation().isDone() || chopTimer % 20 == 0) {
            BlockPos spot = findApproachSpot(base, center);
            if (spot == null) {
                abortChop();
                return;
            }
            getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
        }
        setParkourAim(center);
    }

    // El primer golpe: rompe el tronco de la base como un jugador (con el evento de "jugador rompe bloque" para que Tree
    // Physics y Sable tumben el árbol)
    private void tickFirstCut() {
        BlockPos base = treeBase;
        if (base == null) {
            abortChop();
            return;
        }
        Vec3 center = Vec3.atCenterOf(base);
        getLookControl().setLookAt(center.x, center.y, center.z);
        if (!canReach(center, base, true)) {
            breaker.cancel();
            chop = Chop.TO_TREE;
            chopTimer = 0;
            return;
        }
        switch (breaker.tick()) {
            case BROKEN -> {
                logsCut++;
                chop = Chop.WAIT_FALL;
                chopTimer = 0;
                acceptLogsUntil = tickCount + 20 * 40;
            }
            case FAILED -> abortChop();
            default -> {
            }
        }
    }

    // Tras el primer golpe: se echa atrás y espera unos segundos a ver si el árbol cae
    private void tickWaitFall() {
        BlockPos base = treeBase;
        if (base == null) {
            abortChop();
            return;
        }
        Vec3 point = Vec3.atBottomCenterOf(base);
        stepBackFrom(point, 6.0);
        if (chopTimer % 5 != 0) {
            return;
        }
        if (!SableCompat.findFallenLogs((ServerLevel) level(), point, 36.0, ignoredSubLevels).isEmpty()) {
            chop = Chop.WAIT_SETTLE;
            chopTimer = 0;
            settledTicks = 0;
            return;
        }
        if (chopTimer < 20 * 3) {
            return;
        }
        if (standingLogCount() > 0) {
            // No ha caído nada: sin física de árboles, así que parte los troncos que alcance desde donde está
            chop = Chop.CUT_STANDING;
            chopTimer = 0;
        } else {
            // El árbol ya no está en su sitio y tampoco hay árbol caído: lo ha gestionado otro mod. Solo queda recoger
            enterCollecting();
        }
    }

    // El árbol está cayendo: espera a que se quede quieto (o a 25 segundos como mucho)
    private void tickWaitSettle() {
        BlockPos base = treeBase;
        if (base == null) {
            abortChop();
            return;
        }
        Vec3 point = Vec3.atBottomCenterOf(base);
        stepBackFrom(point, 6.0);
        if (SableCompat.isSettled((ServerLevel) level(), point, 40.0, ignoredSubLevels)) {
            settledTicks++;
        } else {
            settledTicks = 0;
        }
        if (settledTicks >= 30 || chopTimer > 20 * 25) {
            chop = Chop.CUT_FALLEN;
            chopTimer = 0;
            fallenLogs = new ArrayList<>();
            currentFallen = null;
        }
    }

    // Parte los troncos del árbol caído, el más cercano primero, como lo haría un jugador
    private void tickCutFallen() {
        BlockPos base = treeBase;
        if (base == null) {
            abortChop();
            return;
        }
        ServerLevel serverLevel = (ServerLevel) level();
        Vec3 point = Vec3.atBottomCenterOf(base);
        if (chopTimer > 20 * 150 || logsCut >= 40) {
            enterCollecting();
            return;
        }
        // Cada medio segundo se vuelve a mirar dónde están los troncos (el árbol puede seguir asentándose)
        if (chopTimer % 10 == 1 || fallenLogs.isEmpty()) {
            fallenLogs = new ArrayList<>(SableCompat.findFallenLogs(serverLevel, point, 40.0, ignoredSubLevels));
            fallenLogs.removeIf(log -> skippedLogs.contains(log.plotPos()));
            if (currentFallen != null) {
                SableCompat.FallenLog current = currentFallen;
                currentFallen = fallenLogs.stream().filter(log -> log.plotPos().equals(current.plotPos())).findFirst().orElse(null);
                if (currentFallen == null) {
                    breaker.cancel();
                }
            }
        }
        if (currentFallen == null) {
            SableCompat.FallenLog nearest = null;
            double best = Double.MAX_VALUE;
            for (SableCompat.FallenLog log : fallenLogs) {
                double distance = distanceToSqr(log.world());
                if (distance < best) {
                    best = distance;
                    nearest = log;
                }
            }
            if (nearest == null) {
                // No queda ningún tronco del árbol caído
                if (chopTimer > 20 * 2) {
                    enterCollecting();
                }
                return;
            }
            currentFallen = nearest;
            reachTimer = 0;
        }
        SableCompat.FallenLog log = currentFallen;
        Vec3 world = log.world();
        getLookControl().setLookAt(world.x, world.y, world.z);
        if (canReach(world, null, false)) {
            getNavigation().stop();
            if (!breaker.isActive()) {
                breaker.start(log.plotPos(), world);
            }
            switch (breaker.tick()) {
                case BROKEN -> {
                    logsCut++;
                    fallenLogs.remove(log);
                    currentFallen = null;
                    acceptLogsUntil = tickCount + 20 * 40;
                }
                case FAILED -> {
                    skippedLogs.add(log.plotPos());
                    currentFallen = null;
                }
                default -> {
                }
            }
        } else {
            breaker.cancel();
            if (getNavigation().isDone() || chopTimer % 20 == 0) {
                getNavigation().moveTo(world.x, world.y, world.z, 1.0);
            }
            setParkourAim(world);
            // Si no consigue llegar a ese tronco en 10 segundos, pasa al siguiente
            if (++reachTimer > 20 * 10) {
                skippedLogs.add(log.plotPos());
                currentFallen = null;
            }
        }
    }

    // El árbol no cayó: parte, de abajo arriba, los troncos que alcanza sin moverse (un jugador haría lo mismo)
    private void tickCutStanding() {
        ServerLevel serverLevel = (ServerLevel) level();
        if (chopTimer > 20 * 40 || logsCut >= 8) {
            enterCollecting();
            return;
        }
        if (!breaker.isActive()) {
            BlockPos next = null;
            for (BlockPos log : treeLogs) {
                if (!skippedLogs.contains(log) && serverLevel.getBlockState(log).is(BlockTags.LOGS)
                        && canReach(Vec3.atCenterOf(log), log, true)) {
                    next = log;
                    break;
                }
            }
            if (next == null) {
                enterCollecting();
                return;
            }
            standingTarget = next;
            breaker.start(next, Vec3.atCenterOf(next));
        }
        BlockPos target = standingTarget;
        if (target != null) {
            getLookControl().setLookAt(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
        }
        switch (breaker.tick()) {
            case BROKEN -> {
                logsCut++;
                acceptLogsUntil = tickCount + 20 * 40;
            }
            case FAILED -> {
                if (target != null) {
                    skippedLogs.add(target);
                }
            }
            default -> {
            }
        }
    }

    @Nullable
    private BlockPos standingTarget;

    // Va hasta el árbol, lo tala (ver arriba), recoge los troncos y decide: 80 % te los tira
    // ("Hey, ¿un poco de madera?") y 20 % se los queda en la bolsa
    private class WoodGoal extends Goal {
        WoodGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return chop != Chop.NONE && !dismissing && !rushing && getTarget() == null;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            ServerPlayer owner = getOwner();
            chopTimer++;
            switch (chop) {
                case TO_TREE -> tickToTree();
                case FIRST_CUT -> tickFirstCut();
                case WAIT_FALL -> tickWaitFall();
                case WAIT_SETTLE -> tickWaitSettle();
                case CUT_FALLEN -> tickCutFallen();
                case CUT_STANDING -> tickCutStanding();
                case COLLECTING -> {
                    ItemEntity nearest = null;
                    for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(12.0, 4.0, 12.0))) {
                        if (item.isAlive() && wantsItem(item) && bag.canAddItem(item.getItem())
                                && (nearest == null || distanceToSqr(item) < distanceToSqr(nearest))) {
                            nearest = item;
                        }
                    }
                    if (nearest != null) {
                        chopTimer = Math.min(chopTimer, 20);
                        if (chopTimer % 10 == 0) {
                            getNavigation().moveTo(nearest, 1.1);
                        }
                    } else if (chopTimer > 40) {
                        // Ya no queda madera suelta: decide si te la da (80 %) o se la queda (20 %)
                        if (sessionLogs > 0 && owner != null && random.nextFloat() < 0.8f) {
                            chop = Chop.OFFERING;
                            offerSaid = false;
                            offerDelay = 0;
                            chopTimer = 0;
                            acceptLogsUntil = 0;
                            restoreMainHand();
                        } else {
                            if (sessionLogs > 0) {
                                say(AshaLine.WOOD_KEPT);
                            }
                            finishChopSession();
                        }
                    } else if (chopTimer > 20 * 20) {
                        finishChopSession();
                    }
                }
                case OFFERING -> {
                    if (owner == null || owner.level() != level() || chopTimer > 20 * 30) {
                        finishChopSession();
                        return;
                    }
                    getLookControl().setLookAt(owner, 30.0f, 30.0f);
                    if (distanceToSqr(owner) > 4.5 * 4.5) {
                        if (getNavigation().isDone() || chopTimer % 10 == 0) {
                            getNavigation().moveTo(owner, 1.1);
                        }
                    } else {
                        getNavigation().stop();
                        if (!offerSaid) {
                            offerSaid = true;
                            CompanionVoice.sayAsha(CompanionEntity.this, owner, AshaLine.WOOD_OFFER);
                            offerDelay = 14;
                        } else if (--offerDelay <= 0) {
                            throwLogsTo(owner);
                            offerDelay = 6;
                            if (sessionLogs <= 0 || logsInBag() <= 0) {
                                finishChopSession();
                            }
                        }
                    }
                }
                default -> {
                }
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    // ---------------------------------------------------------------- cortar paja

    @Nullable
    private BlockPos hayTarget;

    // Su dueño acaba de romper un bloque de paja en "pos": durante un rato, Asha le ayuda con la paja de alrededor
    public void noteOwnerCutHay(BlockPos pos) {
        if (!Config.ASHA_CUTS_HAY.get()) {
            return;
        }
        hayFocus = pos.immutable();
        hayHelpUntil = tickCount + 20 * 60;
        // Reacciona en el momento (sin esperar a la revisión de cada segundo): si ya está cortando, el hueco que deja esta
        // paca le abre más; si no, sale ya a ayudar
        if (hay == Hay.NONE) {
            tickHayDecision(getOwner());
        }
    }

    // Las pacas de paja: el bloque de heno de Minecraft y las de otros mods (etiqueta comfyscompanions:hay_bales)
    public static final TagKey<Block> HAY_BALES =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "hay_bales"));

    public static boolean isHay(BlockState state) {
        return state.is(HAY_BALES);
    }

    // Una paca está "a la vista" si alguna de sus caras da a un hueco (las del interior de un montón no se pueden alcanzar)
    private boolean hayExposed(BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos side = pos.relative(direction);
            // La paca que está rompiendo su dueño cuenta como hueco aunque el evento llegue antes de que desaparezca
            if (isPassable(side) || side.equals(hayFocus)) {
                return true;
            }
        }
        return false;
    }

    // Por qué no puede ir a cortar paja ahora mismo (null = puede). Solo sirve para decidir y para anotarlo en el log
    @Nullable
    private String hayBlocker(@Nullable ServerPlayer owner, boolean helping) {
        if (owner == null || owner.level() != level()) {
            return "su dueño no está en esta dimensión";
        } else if (distanceToSqr(owner) > 16.0 * 16.0) {
            return "su dueño está a más de 16 bloques";
        } else if (chop != Chop.NONE) {
            return "está talando";
        } else if (oreHoldPos != null || mine != Mine.NONE || climb != Climb.NONE) {
            return "está mirando o picando una mena, o escalando con bloques";
        } else if (getTarget() != null) {
            return "tiene un objetivo de combate";
        } else if (isResting()) {
            return "está sentada";
        } else if (straying) {
            return "se ha perdido a propósito";
        } else if (rushing) {
            return "viene hacia su dueño tras Come on";
        } else if (eating) {
            return "está comiendo";
        } else if (dismissing || isLost()) {
            return "se va o está perdida";
        } else if (!helping && tickCount < passiveBlockedUntil) {
            return "tareas pasivas bloqueadas tras Come on";
        } else if (survival != Survival.OK) {
            return "está débil";
        } else if (!level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return "la regla mobGriefing está apagada";
        }
        return null;
    }

    // Diagnóstico: por qué no ayuda con la paja (solo las primeras veces de cada motivo distinto)
    private String lastHayBlocker = "";
    private static int hayLogs;
    // Hasta dónde busca pacas alrededor de la que rompe su dueño
    private static final int HAY_HELP_RADIUS = 10;

    // Cada segundo: si tu dueño está cortando paja (o, de vez en cuando, si hay un buen montón cerca) va a ayudar.
    // Prefiere siempre la paja que está cortando su dueño (aunque haya hecho poco que la llamaste con G: ayudarte no es
    // una tarea "pasiva"). Corta con las manos vacías, como él
    private void tickHayDecision(@Nullable ServerPlayer owner) {
        hayCooldown -= 20;
        BlockPos focus = hayFocus;
        boolean helping = focus != null && tickCount < hayHelpUntil;
        if (!Config.ASHA_CUTS_HAY.get() || hay != Hay.NONE || (!helping && hayCooldown > 0)) {
            return;
        }
        String blocker = hayBlocker(owner, helping);
        if (blocker != null) {
            if (helping && !blocker.equals(lastHayBlocker) && hayLogs < 8) {
                hayLogs++;
                ComfysCompanions.LOGGER.info("Asha no ayuda con la paja ahora: {}", blocker);
            }
            lastHayBlocker = blocker;
            return;
        }
        List<BlockPos> bales = helping ? hayBalesAround(focus, HAY_HELP_RADIUS) : hayStacksNear(blockPosition(), 10);
        int found = bales.size();
        bales.removeIf(pos -> pos.equals(focus) || !hayExposed(pos));
        if (bales.isEmpty()) {
            if (helping && hayLogs < 12 && !"sin pacas alcanzables".equals(lastHayBlocker)) {
                hayLogs++;
                lastHayBlocker = "sin pacas alcanzables";
                ComfysCompanions.LOGGER.info("Asha no ayuda con la paja: {} pacas en {} bloques alrededor de {}, ninguna alcanzable", found, HAY_HELP_RADIUS, focus);
            }
            if (!helping) {
                hayCooldown = 20 * 90;
            }
            return;
        }
        if (!helping) {
            hayCooldown = 20 * (240 + random.nextInt(120));
        }
        Vec3 reference = helping ? owner.position() : position();
        bales.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(reference)));
        hayQueue.clear();
        for (int i = 0; i < Math.min(10, bales.size()); i++) {
            hayQueue.add(bales.get(i));
        }
        haySessionCuts = 0;
        chopSwappedMain = getMainHandItem().copy();
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        breaker.cancel();
        hayTarget = null;
        hayGoingTicks = 0;
        hay = Hay.GOING;
        if (helping) {
            say(AshaLine.HAY_HELP, 20 * 60, 1.0);
        }
    }

    // Todos los bloques de paja a menos de "radius" de "center" (solo en zonas cargadas)
    private List<BlockPos> hayBalesAround(BlockPos center, int radius) {
        List<BlockPos> bales = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius / 2, -radius), center.offset(radius, radius / 2, radius))) {
            if (level().hasChunkAt(pos) && isHay(level().getBlockState(pos))) {
                bales.add(pos.immutable());
            }
        }
        return bales;
    }

    // La paja de los montones (al menos 4 pacas juntas) cercanos: así no toca la paca suelta de una decoración o de una casa
    private List<BlockPos> hayStacksNear(BlockPos center, int radius) {
        List<BlockPos> all = hayBalesAround(center, radius);
        if (all.size() < 4) {
            return new ArrayList<>();
        }
        Set<BlockPos> remaining = new HashSet<>(all);
        List<BlockPos> result = new ArrayList<>();
        while (!remaining.isEmpty()) {
            BlockPos start = remaining.iterator().next();
            List<BlockPos> group = new ArrayList<>();
            Deque<BlockPos> queue = new ArrayDeque<>();
            queue.add(start);
            remaining.remove(start);
            while (!queue.isEmpty()) {
                BlockPos current = queue.poll();
                group.add(current);
                for (Direction direction : Direction.values()) {
                    BlockPos next = current.relative(direction);
                    if (remaining.remove(next)) {
                        queue.add(next);
                    }
                }
            }
            if (group.size() >= 4) {
                result.addAll(group);
            }
        }
        return result;
    }

    // Cuántas pacas ha cortado en esta tanda (máximo 16, para que no se pase la vida cortando)
    private int haySessionCuts;

    // Vuelve a llenar la lista con las pacas a la vista cerca de donde corta su dueño (o de ella), si esa tanda sigue
    private void refillHayQueue() {
        ServerPlayer owner = getOwner();
        BlockPos focus = hayFocus;
        boolean helping = focus != null && tickCount < hayHelpUntil && owner != null;
        if (!helping || haySessionCuts >= 16) {
            return;
        }
        List<BlockPos> bales = hayBalesAround(focus, HAY_HELP_RADIUS);
        bales.removeIf(pos -> pos.equals(focus) || !hayExposed(pos));
        Vec3 reference = owner.position();
        bales.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(reference)));
        for (int i = 0; i < Math.min(10, bales.size()); i++) {
            hayQueue.add(bales.get(i));
        }
    }

    private void finishHay() {
        if (haySessionCuts >= 2) {
            say(AshaLine.HAY_DONE, 20 * 60, 0.7);
        }
        breaker.cancel();
        hay = Hay.NONE;
        hayTarget = null;
        hayQueue.clear();
        restoreMainHand();
        if (!level().isClientSide) {
            getNavigation().stop();
        }
    }

    public void abortHay() {
        if (hay != Hay.NONE) {
            finishHay();
        }
    }

    private void tickHay() {
        hayGoingTicks++;
        switch (hay) {
            case GOING -> {
                BlockPos next = hayQueue.peek();
                if (next == null) {
                    // Se acabó la lista: si su dueño sigue cortando, mira si han quedado a la vista más pacas (al quitar una,
                    // las de detrás se pueden alcanzar)
                    refillHayQueue();
                    next = hayQueue.peek();
                    if (next == null) {
                        finishHay();
                        return;
                    }
                }
                if (!isHay(level().getBlockState(next)) || !hayExposed(next)) {
                    hayQueue.poll();
                    hayGoingTicks = 0;
                    return;
                }
                Vec3 center = Vec3.atCenterOf(next);
                if (canReach(center, next, true)) {
                    getNavigation().stop();
                    hayQueue.poll();
                    hayTarget = next;
                    breaker.start(next, center);
                    hay = Hay.CUTTING;
                    return;
                }
                if (hayGoingTicks > 20 * 8) {
                    hayQueue.poll();
                    hayGoingTicks = 0;
                    return;
                }
                if (getNavigation().isDone() || hayGoingTicks % 20 == 1) {
                    BlockPos spot = findApproachSpot(next, center);
                    if (spot == null) {
                        hayQueue.poll();
                        return;
                    }
                    getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
                }
                setParkourAim(center);
            }
            case CUTTING -> {
                BlockPos target = hayTarget;
                if (target == null) {
                    hay = Hay.GOING;
                    return;
                }
                Vec3 center = Vec3.atCenterOf(target);
                getLookControl().setLookAt(center.x, center.y, center.z);
                if (!canReach(center, target, true)) {
                    breaker.cancel();
                    hayQueue.addFirst(target);
                    hayTarget = null;
                    hay = Hay.GOING;
                    hayGoingTicks = 0;
                    return;
                }
                switch (breaker.tick()) {
                    case BROKEN, FAILED -> {
                        hayTarget = null;
                        hay = Hay.GOING;
                        hayGoingTicks = 0;
                        haySessionCuts++;
                    }
                    default -> {
                    }
                }
            }
            default -> {
            }
        }
    }

    // --- Picar la mena que acaba de señalar ---
    // Si lleva un pico (en la mano o en la bolsa) capaz de recoger esa mena, tras avisarte va hasta ella y la pica como un
    // jugador (AshaBreaker, con el pico de verdad en la mano: velocidad, encantamientos y desgaste). Los objetos que suelta
    // los recoge después como cualquier otro. Si no tiene pico, se queda mirándola (ver OreHoldGoal)
    private enum Mine { NONE, GOING, DIGGING }

    private Mine mine = Mine.NONE;
    @Nullable
    private BlockPos minePos;
    private int mineTicks;
    // ¿Sacó el pico de la bolsa? (entonces lo devuelve al acabar y vuelve a poner el arma en la mano)
    private boolean minePickFromBag;

    // De dónde sale el pico adecuado para "state": -2 = ya lo lleva en la mano, 0 o más = hueco de la bolsa, -1 = no tiene
    private int findPickaxe(BlockState state) {
        if (usablePick(getMainHandItem(), state)) {
            return -2;
        }
        int best = -1;
        float bestSpeed = 0.0f;
        for (int i = 0; i < bag.getContainerSize(); i++) {
            ItemStack stack = bag.getItem(i);
            if (usablePick(stack, state) && stack.getDestroySpeed(state) > bestSpeed) {
                best = i;
                bestSpeed = stack.getDestroySpeed(state);
            }
        }
        return best;
    }

    // ¿Lleva algún pico, sea el que sea, en la mano o en la bolsa?
    private boolean hasAnyPickaxe() {
        if (getMainHandItem().is(ItemTags.PICKAXES)) {
            return true;
        }
        for (int i = 0; i < bag.getContainerSize(); i++) {
            if (bag.getItem(i).is(ItemTags.PICKAXES)) {
                return true;
            }
        }
        return false;
    }

    private static boolean usablePick(ItemStack stack, BlockState state) {
        return !stack.isEmpty() && stack.is(ItemTags.PICKAXES) && stack.isCorrectToolForDrops(state);
    }

    // Intenta empezar a picar la mena de "pos". Devuelve false si no puede (sin pico, sin permiso, ocupada, peligro...)
    private boolean startMining(BlockPos pos) {
        if (!Config.ASHA_MINES_ORES.get() || mine != Mine.NONE || climb != Climb.NONE || isResting() || eating || rushing || straying || dismissing || isLost()
                || getTarget() != null || survival != Survival.OK || oreHoldPos != null
                || !level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) || distanceToSqr(Vec3.atCenterOf(pos)) > 14.0 * 14.0) {
            return false;
        }
        BlockState state = level().getBlockState(pos);
        int where = findPickaxe(state);
        if (where == -1) {
            return false;
        }
        // Si al romperla se soltaría líquido (agua o lava pegada a la mena), no la toca
        for (Direction direction : Direction.values()) {
            if (!level().getFluidState(pos.relative(direction)).isEmpty()) {
                return false;
            }
        }
        // Pausa lo que estuviera haciendo (talar, paja) y lo retoma al acabar
        interruptTask();
        minePickFromBag = false;
        if (where >= 0) {
            ItemStack pick = bag.getItem(where);
            bag.setItem(where, ItemStack.EMPTY);
            chopSwappedMain = getMainHandItem().copy();
            setItemSlot(EquipmentSlot.MAINHAND, pick);
            minePickFromBag = true;
        }
        breaker.cancel();
        minePos = pos;
        mineTicks = 0;
        mine = Mine.GOING;
        return true;
    }

    public void abortMine() {
        if (mine != Mine.NONE) {
            endMining();
        }
    }

    private void endMining() {
        breaker.cancel();
        mine = Mine.NONE;
        minePos = null;
        if (minePickFromBag) {
            minePickFromBag = false;
            ItemStack pick = getMainHandItem();
            setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            if (!pick.isEmpty()) {
                ItemStack rest = bag.addItem(pick);
                if (!rest.isEmpty()) {
                    spawnAtLocation(rest);
                }
            }
            restoreMainHand();
        }
        if (!level().isClientSide) {
            getNavigation().stop();
        }
    }

    private void tickMine() {
        BlockPos pos = minePos;
        mineTicks++;
        if (pos == null || mineTicks > 20 * 30) {
            endMining();
            return;
        }
        BlockState state = level().getBlockState(pos);
        if (state.isAir() || !state.is(Tags.Blocks.ORES)) {
            endMining();
            return;
        }
        Vec3 center = Vec3.atCenterOf(pos);
        getLookControl().setLookAt(center.x, center.y, center.z);
        switch (mine) {
            case GOING -> {
                if (canReach(center, pos, true)) {
                    getNavigation().stop();
                    breaker.start(pos, center);
                    mine = Mine.DIGGING;
                    return;
                }
                if (mineTicks > 20 * 12) {
                    endMining();
                    return;
                }
                if (getNavigation().isDone() || mineTicks % 20 == 1) {
                    BlockPos spot = findApproachSpot(pos, center);
                    if (spot == null) {
                        endMining();
                        return;
                    }
                    getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
                }
                setParkourAim(center);
            }
            case DIGGING -> {
                if (!canReach(center, pos, true)) {
                    breaker.cancel();
                    mine = Mine.GOING;
                    return;
                }
                switch (breaker.tick()) {
                    case BROKEN, FAILED -> endMining();
                    default -> {
                    }
                }
            }
            default -> {
            }
        }
    }

    private class MineGoal extends Goal {
        MineGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return mine != Mine.NONE && !dismissing && !rushing && getTarget() == null;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            tickMine();
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    // Va hasta las pacas de paja que corta su dueño (o las de un montón cercano) y las corta con las manos
    private class HayGoal extends Goal {
        HayGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return hay != Hay.NONE && !dismissing && !rushing && getTarget() == null;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            tickHay();
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    // ---------------------------------------------------------------- nadar

    // ¿Debe bucear ahora? Solo cuando ya está en el agua y su dueño se ha sumergido (o necesita subir a respirar)
    private boolean shouldDive() {
        if (!isInWater() || dismissing) {
            return false;
        }
        // Respirar va PRIMERO, antes que cualquier otra cosa y aunque no tenga a su dueño cerca (o esté perdida): si le quedan
        // menos de ~7 segundos de aire, va a respirar (con margen para llegar nadando a un agujero lejano)
        if (surfacing) {
            if (getAirSupply() >= getMaxAirSupply() * 0.9) {
                surfacing = false;
                onBreathRecovered();
            } else {
                return true;
            }
        }
        if (getAirSupply() < 140) {
            surfacing = true;
            return true;
        }
        if (isLost() || isResting()) {
            return false;
        }
        ServerPlayer owner = getOwner();
        if (owner == null || owner.level() != level()) {
            return false;
        }
        // En combate deja de seguirte bajo el agua: solo nada si el enemigo también está en el agua (para poder golpearlo);
        // si está en tierra, deja de nadar y va a por él
        LivingEntity foe = getTarget();
        if (foe != null && foe.isAlive() && !followFirst()) {
            return foe.isInWater();
        }
        // Cruzando un río: si ya está en el agua y su dueño se ha alejado (suele cruzar más rápido), nada a toda prisa por la
        // superficie para alcanzarlo. Empieza a más de 6 bloques de él y lo deja al acercarse a menos de 3,5
        double distanceSqr = distanceToSqr(owner);
        if (!owner.isUnderWater()) {
            // En un charco poco profundo camina, no nada
            if (getFluidHeight(FluidTags.WATER) < 0.7) {
                swimChasing = false;
                return false;
            }
            // Su dueño está en tierra y ella en agua honda: sale a la orilla sea cual sea la distancia (antes, a menos de 6
            // bloques se quedaba flotando sin salir)
            if (!owner.isInWater()) {
                swimChasing = true;
                return true;
            }
            if (swimChasing) {
                swimChasing = distanceSqr > 12.25;
            } else {
                swimChasing = distanceSqr > 36.0;
            }
            return swimChasing;
        }
        swimChasing = false;
        // Su dueño está bajo el agua: ella también, aunque ya esté pegada a él (no sube a flotar). Si él se mueve, lo sigue;
        // si se queda quieto, ella se queda quieta a su lado (ver DiveGoal). Solo hasta 24 bloques de distancia
        return distanceSqr < 24.0 * 24.0;
    }

    // Está nadando rápido en la superficie tras su dueño (que ya no está bajo el agua)
    private boolean swimChasing;

    // El enemigo contra el que nada y pelea bajo el agua (null si no hay)
    @Nullable
    private LivingEntity swimmingFoe() {
        LivingEntity foe = getTarget();
        return !surfacing && foe != null && foe.isAlive() && foe.isInWater() && !followFirst() ? foe : null;
    }

    // Nada tras su dueño, bajo el agua (o hacia la superficie si necesita aire)
    private class DiveGoal extends Goal {
        DiveGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return shouldDive();
        }

        @Override
        public boolean canContinueToUse() {
            return shouldDive();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            getNavigation().stop();
        }

        @Override
        public void tick() {
            ServerPlayer owner = getOwner();
            // Sin dueño solo puede ir a respirar
            if (owner == null && !surfacing) {
                return;
            }
            Vec3 body = position().add(0, getBbHeight() * 0.5, 0);
            Vec3 target;
            exiting = false;
            LivingEntity foe = swimmingFoe();
            if (surfacing) {
                // Busca por dónde respirar: el aire más cercano al que pueda llegar nadando (no solo "hacia arriba", que en una
                // cueva puede acabar en el techo). Si no encuentra ningún camino, sube en vertical como último recurso
                Vec3 breath = breathingTarget();
                target = breath != null ? breath : new Vec3(getX(), surfaceY() + 0.4, getZ());
            } else if (foe != null) {
                // En combate bajo el agua: va hacia el enemigo y lo golpea
                target = foe.position().add(0, foe.getBbHeight() * 0.5, 0);
                getLookControl().setLookAt(foe, 30.0f, 30.0f);
                meleeIfReady(foe);
            } else if (swimChasing && !owner.isUnderWater()) {
                // Cruzando el río: hacia su dueño pero sin hundirse, por la superficie. Si él está en tierra, hacia el trozo de
                // orilla por el que antes puede salir
                Vec3 shore = owner.isInWater() ? null : shoreTarget(owner);
                exiting = shore != null;
                target = exiting ? shore : new Vec3(owner.getX(), surfaceHoldY(surfaceY(), 0.3), owner.getZ());
            } else {
                target = owner.position().add(0, owner.getBbHeight() * 0.4, 0);
            }
            Vec3 delta = target.subtract(body);
            double length = delta.length();
            if (length < (foe != null ? 1.2 : (surfacing ? 0.35 : (exiting ? 0.4 : 1.4)))) {
                Vec3 motion = getDeltaMovement().scale(0.6);
                if (surfacing) {
                    // Aguanta a flote: el agua la hunde ~0,02 por tick, así que sin esto se quedaba un poco por debajo del
                    // punto, con la cabeza bajo el agua, y no recuperaba aire
                    motion = new Vec3(motion.x, Mth.clamp(delta.y * 0.5, -0.06, 0.06), motion.z);
                }
                setDeltaMovement(motion);
                return;
            }
            Vec3 direction = delta.scale(1.0 / length);
            boolean chasing = swimChasing && foe == null && !surfacing && !owner.isUnderWater();
            // Un empujón hacia donde quiere ir; el agua lo frena (como a un jugador nadando). Tras su dueño, más fuerte:
            // casi la velocidad de un jugador nadando a toda prisa. Para respirar, también más fuerte (vence al hundimiento)
            double push = chasing ? 0.055 : (surfacing ? Math.min(0.055, length * 0.03 + 0.02) : Math.min(0.035, length * 0.02 + 0.01));
            setDeltaMovement(getDeltaMovement().add(direction.scale(push)));
            // Al llegar a la orilla, si choca contra el borde, salta para salir del agua
            if (chasing && horizontalCollision) {
                Vec3 motion = getDeltaMovement();
                setDeltaMovement(motion.x, Math.max(motion.y, 0.32), motion.z);
            }
            float yaw = (float) (Mth.atan2(direction.z, direction.x) * Mth.RAD_TO_DEG) - 90.0f;
            setYRot(Mth.rotLerp(0.25f, getYRot(), yaw));
            yBodyRot = getYRot();
            yHeadRot = getYRot();
            setXRot((float) -(Mth.atan2(direction.y, Math.sqrt(direction.x * direction.x + direction.z * direction.z)) * Mth.RAD_TO_DEG));
            setParkourAim(null);
        }
    }

    // --- Buscar aire para respirar ---
    // Camino (celdas de agua contiguas) hasta la celda de agua más cercana que tiene aire encima, y por cuál va
    @Nullable
    private List<BlockPos> breathPath;
    private int breathIndex;
    private int breathPlanTick = -1000;

    // Una celda de agua con aire (un hueco libre) justo encima: ahí puede sacar la cabeza y respirar
    private boolean isBreathable(BlockPos waterCell) {
        BlockPos above = waterCell.above();
        return isWater(waterCell) && !isWater(above) && isPassable(above);
    }

    // Busca nadando (en anchura, por celdas de agua por las que cabe) la celda para respirar más cercana, hasta 24 bloques
    // en horizontal y 20 en vertical. Devuelve el camino desde donde está hasta allí, o null si no hay ninguno
    @Nullable
    private List<BlockPos> findBreathPath() {
        BlockPos start = BlockPos.containing(getX(), getY() + 0.3, getZ());
        Map<BlockPos, BlockPos> parent = new HashMap<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        parent.put(start, start);
        queue.add(start);
        int budget = 8000;
        while (!queue.isEmpty() && budget-- > 0) {
            BlockPos current = queue.poll();
            if (isBreathable(current)) {
                List<BlockPos> path = new ArrayList<>();
                for (BlockPos step = current; !step.equals(start); step = parent.get(step)) {
                    path.add(step);
                }
                path.add(start);
                java.util.Collections.reverse(path);
                return path;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (parent.containsKey(next) || Math.abs(next.getX() - start.getX()) > 24 || Math.abs(next.getZ() - start.getZ()) > 24
                        || Math.abs(next.getY() - start.getY()) > 20 || !level().hasChunkAt(next)) {
                    continue;
                }
                // Solo por agua por la que cabe (sin bloques sólidos, ni plantas acuáticas con colisión)
                if (isWater(next) && isPassable(next)) {
                    parent.put(next, current);
                    queue.add(next);
                }
            }
        }
        return null;
    }

    // El punto hacia el que nadar para respirar: va siguiendo el camino celda a celda (se vuelve a calcular cada 2 s por si
    // algo cambia o se ha salido del camino) y al final se coloca con la cabeza fuera del agua. null si no hay camino
    @Nullable
    private Vec3 breathingTarget() {
        if (breathPath == null || tickCount - breathPlanTick > 40) {
            breathPath = findBreathPath();
            breathIndex = 0;
            breathPlanTick = tickCount;
        }
        List<BlockPos> path = breathPath;
        if (path == null || path.isEmpty()) {
            return null;
        }
        Vec3 body = position().add(0, getBbHeight() * 0.5, 0);
        while (breathIndex < path.size() - 1 && Vec3.atCenterOf(path.get(breathIndex)).distanceTo(body) < 0.9) {
            breathIndex++;
        }
        int last = path.size() - 1;
        // Mira una celda por delante para ir más suave
        BlockPos cell = path.get(Math.min(breathIndex + 1, last));
        if (breathIndex >= last || cell.equals(path.get(last))) {
            BlockPos end = path.get(last);
            double surface = end.getY() + level().getFluidState(end).getHeight(level(), end);
            // Con los OJOS 0,3 por encima de la superficie (los ojos cuentan como sumergidos hasta 0,11 sobre el agua). Se calcula
            // con la altura de ojos de la postura actual: antes se apuntaba a un punto fijo que, tumbada, dejaba la cabeza
            // bajo el agua y al ponerse de pie la hacía hundirse otra vez
            return new Vec3(end.getX() + 0.5, surfaceHoldY(surface, 0.3), end.getZ() + 0.5);
        }
        return Vec3.atCenterOf(cell);
    }

    // La altura a la que debe estar el centro de su cuerpo para que sus ojos queden "margin" por encima de la superficie
    private double surfaceHoldY(double surface, double margin) {
        return surface + margin - getEyeHeight() + getBbHeight() * 0.5;
    }

    // --- Salir a la orilla ---
    // Si va nadando hacia un trozo de orilla (en vez de hacia su dueño, que está en tierra)
    private boolean exiting;
    @Nullable
    private BlockPos shorePos;
    private int shorePlanTick = -1000;

    // El punto de la orilla por el que sale del agua: la celda firme (con sitio para estar de pie y a una altura a la que
    // puede subir desde el agua) que mejor combina estar cerca de ella y cerca de su dueño. Se recalcula cada segundo
    @Nullable
    private Vec3 shoreTarget(ServerPlayer owner) {
        ServerLevel serverLevel = (ServerLevel) level();
        if (shorePos == null || tickCount - shorePlanTick > 20 || !CompanionManager.standable(serverLevel, shorePos)) {
            shorePos = findShore(serverLevel, owner);
            shorePlanTick = tickCount;
        }
        BlockPos shore = shorePos;
        return shore == null ? null : new Vec3(shore.getX() + 0.5, shore.getY() + 0.6, shore.getZ() + 0.5);
    }

    @Nullable
    private BlockPos findShore(ServerLevel serverLevel, ServerPlayer owner) {
        BlockPos origin = blockPosition();
        int maxY = (int) Math.floor(surfaceY());
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                for (int y = maxY; y >= maxY - 3; y--) {
                    BlockPos cell = new BlockPos(origin.getX() + dx, y, origin.getZ() + dz);
                    if (!serverLevel.hasChunkAt(cell) || !CompanionManager.standable(serverLevel, cell)) {
                        continue;
                    }
                    double score = Math.sqrt(cell.distSqr(origin)) + 0.7 * Math.sqrt(cell.distSqr(owner.blockPosition()));
                    if (score < bestScore) {
                        bestScore = score;
                        best = cell;
                    }
                    break;
                }
            }
        }
        return best;
    }

    // La altura de la superficie del agua sobre ella
    private double surfaceY() {
        BlockPos pos = blockPosition();
        int limit = level().getMaxBuildHeight();
        while (pos.getY() < limit && level().getFluidState(pos.above()).is(FluidTags.WATER)) {
            pos = pos.above();
        }
        return pos.getY() + 1.0;
    }

    // Postura de nadadora (cuerpo tumbado) cuando va con la cabeza bajo el agua y se mueve
    private void tickSwimPose() {
        boolean underwater = isInWater() && isUnderWater();
        // Postura de nadadora también al cruzar el río por la superficie tras su dueño
        boolean swimming = isInWater() && shouldDive() && getDeltaMovement().lengthSqr() > 1.0e-4;
        if (swimming && getPose() != Pose.SWIMMING) {
            setPose(Pose.SWIMMING);
        } else if (!swimming && getPose() == Pose.SWIMMING) {
            // Solo se pone de pie si cabe (en un túnel de agua de un bloque de alto se queda tumbada)
            if (level().noCollision(this, EntityDimensions.scalable(0.6f, 1.8f).makeBoundingBox(position()))) {
                setPose(Pose.STANDING);
            }
        }
        if (underwater && !wasUnderwater && shouldDive()) {
            onSubmerged();
        }
        wasUnderwater = underwater;
    }

    // ---------------------------------------------------------------- escalar con bloques
    // Si tú estás en un sitio más alto al que ella no puede subir andando (un risco, una torre, un saliente de 2 o más
    // bloques), construye un pilar como un jugador: salta y se pone un bloque bajo los pies, una y otra vez, hasta poder
    // llegar a ti. Si no lleva bloques suficientes, antes los recoge: rompe tierra o piedra de alrededor (la piedra solo si
    // lleva un pico) y se queda con lo que suelta. Además guarda los bloques de construcción que ve tirados (ashaCollectsBlocks)
    // Lo que cuenta como "bloque de construcción" es la etiqueta comfyscompanions:asha_scaffold (editable con un datapack)
    public static final TagKey<net.minecraft.world.item.Item> SCAFFOLD =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "asha_scaffold"));
    // Cuántos bloques de construcción recoge del suelo como máximo (los que ya lleva cuentan)
    private static final int SCAFFOLD_KEEP = 32;
    // Lo máximo que dura un intento de escalada (7,5 s por bloque de sobra para recoger y construir un pilar largo)
    private static final int CLIMB_MAX_TICKS = 20 * 150;

    // Pasos de caminata que equivale a tener que conseguir material antes de construir (para decidir si compensa el pilar)
    private static final double CLIMB_GATHER_COST = 8.0;

    private enum Climb { NONE, GATHER_GO, GATHER_DIG, GATHER_PICK, BUILD_GO, BUILD }

    private Climb climb = Climb.NONE;
    // Ticks que lleva con este intento, y ticks que lleva en la fase actual
    private int climbTicks;
    private int climbStage;
    // Ticks hasta poder intentarlo otra vez tras un fallo o un éxito
    private int climbCooldown;
    // Segundos seguidos que lleva sin camino hasta su dueño (a 3, se pone a construir)
    private int climbUnreachable;
    // Dónde empieza el pilar (la celda de sus pies), a qué altura quiere llegar, cuántos bloques necesita y cuántos lleva puestos
    @Nullable
    private BlockPos climbBase;
    private int climbGoalY;
    private int climbNeeded;
    private int climbPlaced;
    private int climbJumpWait;
    private int climbPlaceFails;
    // Dónde estaba su dueño al planearlo: si se aleja mucho, lo replanea
    @Nullable
    private Vec3 climbOwnerPos;
    // El bloque que está rompiendo para conseguir material, los que ha descartado y si el pico lo sacó de la bolsa
    @Nullable
    private BlockPos gatherPos;
    private final Set<BlockPos> gatherSkip = new HashSet<>();
    private boolean gatherPickInHand;

    private int countScaffold() {
        int total = 0;
        for (int i = 0; i < bag.getContainerSize(); i++) {
            ItemStack stack = bag.getItem(i);
            if (stack.is(SCAFFOLD) && stack.getItem() instanceof BlockItem) {
                total += stack.getCount();
            }
        }
        return total;
    }

    // ¿Hay algo que ahora mismo le impide ponerse a escalar (o seguir con ello)?
    private boolean climbBlocked() {
        return dismissing || isLost() || isResting() || eating || straying || getTarget() != null || isInWater() || isPassenger()
                || fadeDir != 0 || chop != Chop.NONE || hay != Hay.NONE || mine != Mine.NONE || oreHoldPos != null
                || survival == Survival.CRITICAL || !level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    // Cada segundo: ¿está su dueño en un sitio más alto al que no hay camino? Si lleva 3 segundos así, planea el pilar
    private void tickClimbDecision(ServerPlayer owner) {
        if (climb != Climb.NONE) {
            if (climbBlocked()) {
                abortClimb();
            }
            return;
        }
        if (climbCooldown > 0) {
            climbCooldown -= 20;
        }
        if (!Config.ASHA_CLIMBS_WITH_BLOCKS.get() || climbCooldown > 0 || climbBlocked()) {
            climbUnreachable = 0;
            return;
        }
        double up = owner.getY() - getY();
        double flat = Math.hypot(owner.getX() - getX(), owner.getZ() - getZ());
        // Un escalón de 1 bloque lo salta sin más (tickParkour); esto es para desniveles de 2 o más
        if (up < 1.6 || up > Config.ASHA_CLIMB_MAX_BLOCKS.get() + 1 || flat > 12.0 || !onGround() || !owner.onGround()
                || owner.getAbilities().flying || owner.isSpectator()) {
            climbUnreachable = 0;
            return;
        }
        // Prefiere lo más rápido: sin camino, o con un camino mucho más largo que subir con un pilar, construye
        Path walk = walkPathToOwner(owner);
        double gatherCost = countScaffold() >= Math.ceil(up) ? 0.0 : CLIMB_GATHER_COST;
        boolean detour = walk != null && walkIsLong(walk, owner, gatherCost);
        if (walk != null && !detour) {
            climbUnreachable = 0;
            return;
        }
        // Con un camino que existe pero es largo decide antes (2 s) que cuando directamente no lo hay (3 s)
        if (++climbUnreachable < (detour ? 2 : 3)) {
            return;
        }
        climbUnreachable = 0;
        if (!planClimb(owner)) {
            climbCooldown = 20 * 20;
        }
    }

    // El camino andando hasta su dueño, o null si no hay (o se queda a medias)
    @Nullable
    private Path walkPathToOwner(ServerPlayer owner) {
        Path path = getNavigation().createPath(owner.blockPosition(), 1);
        return path != null && path.canReach() ? path : null;
    }

    // ¿Es el camino andando mucho más largo que subir en vertical con un pilar? Cada bloque de altura cuesta como unos
    // 2,5 pasos (saltar y poner), más "extraCost" si antes tiene que conseguir material
    private boolean walkIsLong(Path path, ServerPlayer owner, double extraCost) {
        double up = Math.max(0.0, owner.getY() - getY());
        double flat = Math.hypot(owner.getX() - getX(), owner.getZ() - getZ());
        double buildCost = flat + 2.5 * up + extraCost;
        return path.getNodeCount() > 12 && path.getNodeCount() > buildCost + 6.0;
    }

    // ¿Puede llegar a su dueño andando sin dar un rodeo largo?
    private boolean reachesOwner(ServerPlayer owner) {
        Path path = walkPathToOwner(owner);
        return path != null && !walkIsLong(path, owner, 0.0);
    }

    // Elige dónde construir el pilar: la columna libre más cercana a su dueño, a la que ella pueda llegar andando y desde cuya
    // cima se pueda andar hasta él. Devuelve false si no hay ninguna, o no puede conseguir bloques
    private boolean planClimb(ServerPlayer owner) {
        BlockPos ownerCell = owner.blockPosition();
        int goalY = ownerCell.getY();
        int max = Config.ASHA_CLIMB_MAX_BLOCKS.get();
        int herY = blockPosition().getY();
        List<BlockPos> candidates = new ArrayList<>();
        for (int dx = -9; dx <= 9; dx++) {
            for (int dz = -9; dz <= 9; dz++) {
                BlockPos base = findColumnBase(ownerCell.getX() + dx, herY, ownerCell.getZ() + dz);
                if (base == null) {
                    continue;
                }
                int blocks = goalY - base.getY();
                if (blocks < 1 || blocks > max || !columnClear(base, goalY + 1)) {
                    continue;
                }
                candidates.add(base);
            }
        }
        BlockPos here = blockPosition();
        candidates.sort(Comparator.comparingDouble(base -> Math.pow(base.getX() - ownerCell.getX(), 2) + Math.pow(base.getZ() - ownerCell.getZ(), 2)
                + 0.01 * base.distSqr(here)));
        int tested = 0;
        for (BlockPos base : candidates) {
            if (tested++ >= 8) {
                break;
            }
            if (!connectsTo(new BlockPos(base.getX(), goalY, base.getZ()), ownerCell)) {
                continue;
            }
            Path walk = getNavigation().createPath(base, 0);
            if (walk == null || !walk.canReach()) {
                continue;
            }
            climbBase = base;
            climbGoalY = goalY;
            climbNeeded = goalY - base.getY();
            climbPlaced = 0;
            climbPlaceFails = 0;
            climbTicks = 0;
            climbOwnerPos = owner.position();
            gatherSkip.clear();
            gatherPos = null;
            getNavigation().stop();
            if (countScaffold() >= climbNeeded) {
                setClimb(Climb.BUILD_GO);
            } else {
                // Sin material y sin nada que romper cerca: ni lo intenta
                gatherPos = findGatherTarget(owner);
                if (gatherPos == null) {
                    climbBase = null;
                    return false;
                }
                setClimb(Climb.GATHER_GO);
            }
            onClimbStart();
            return true;
        }
        return false;
    }

    private void setClimb(Climb next) {
        climb = next;
        climbStage = 0;
    }

    // La celda donde tendría los pies en la columna (x, z): el primer sitio con suelo firme y dos de aire, desde un bloque
    // por encima de donde ella está hasta tres por debajo
    @Nullable
    private BlockPos findColumnBase(int x, int herY, int z) {
        for (int y = herY + 1; y >= herY - 3; y--) {
            BlockPos cell = new BlockPos(x, y, z);
            BlockPos below = cell.below();
            if (isPassable(cell) && isPassable(cell.above()) && level().getFluidState(cell).isEmpty() && level().getFluidState(below).isEmpty()
                    && level().getBlockState(below).isFaceSturdy(level(), below, Direction.UP)) {
                return cell;
            }
        }
        return null;
    }

    // ¿Está libre la columna desde "base" hasta la altura topY (incluida)? Sin bloques ni líquidos
    private boolean columnClear(BlockPos base, int topY) {
        for (int y = base.getY(); y <= topY; y++) {
            BlockPos cell = new BlockPos(base.getX(), y, base.getZ());
            if (!isPassable(cell) || !level().getFluidState(cell).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    // Desde la cima del pilar (celda "start"), ¿se puede andar hasta la celda de su dueño? Recorre las celdas donde se puede
    // estar de pie, con escalones de un bloque, hasta un presupuesto (así no se hace un pilar para nada)
    private boolean connectsTo(BlockPos start, BlockPos goal) {
        ServerLevel serverLevel = (ServerLevel) level();
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        int budget = 500;
        while (!queue.isEmpty() && budget-- > 0) {
            BlockPos cell = queue.poll();
            if (Math.abs(cell.getX() - goal.getX()) <= 1 && Math.abs(cell.getZ() - goal.getZ()) <= 1 && Math.abs(cell.getY() - goal.getY()) <= 1) {
                return true;
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                for (int dy = 1; dy >= -1; dy--) {
                    BlockPos next = cell.relative(direction).above(dy);
                    if (seen.contains(next) || Math.abs(next.getX() - goal.getX()) > 14 || Math.abs(next.getZ() - goal.getZ()) > 14
                            || !serverLevel.hasChunkAt(next) || !CompanionManager.standable(serverLevel, next)) {
                        continue;
                    }
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        return false;
    }

    // --- Material ---
    // Lo que se puede romper para sacar bloques: tierra, y piedras (que solo sueltan algo con pico)
    private static boolean isGatherable(BlockState state) {
        return state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.PODZOL)
                || state.is(Blocks.MYCELIUM) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER)
                || state.is(Tags.Blocks.STONES) || state.is(Tags.Blocks.COBBLESTONES) || state.is(Tags.Blocks.NETHERRACKS)
                || state.is(Tags.Blocks.END_STONES);
    }

    // El bloque más cercano (a 6 bloques) que puede romper para sacar material sin hacer destrozos: a la vista, sin líquido
    // al lado, que no sea suelo bajo ella, bajo su dueño ni de su pilar, y que suelte algo con lo que lleva
    @Nullable
    private BlockPos findGatherTarget(ServerPlayer owner) {
        BlockPos origin = blockPosition();
        BlockPos ownerCell = owner.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                for (int dy = -3; dy <= 3; dy++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    double distance = pos.distSqr(origin);
                    if (distance >= bestDistance || gatherSkip.contains(pos) || !level().hasChunkAt(pos)) {
                        continue;
                    }
                    BlockState state = level().getBlockState(pos);
                    if (!isGatherable(state) || (state.requiresCorrectToolForDrops() && findPickaxe(state) == -1)) {
                        continue;
                    }
                    // Suelo bajo ella, bajo su dueño o en la columna del pilar: no
                    boolean underHer = pos.getX() == origin.getX() && pos.getZ() == origin.getZ() && pos.getY() < origin.getY();
                    boolean underOwner = pos.getY() < ownerCell.getY() && Math.abs(pos.getX() - ownerCell.getX()) <= 1 && Math.abs(pos.getZ() - ownerCell.getZ()) <= 1;
                    boolean inColumn = climbBase != null && pos.getX() == climbBase.getX() && pos.getZ() == climbBase.getZ();
                    if (underHer || underOwner || inColumn) {
                        continue;
                    }
                    boolean exposed = false;
                    boolean fluid = !level().getFluidState(pos).isEmpty();
                    for (Direction direction : Direction.values()) {
                        BlockPos side = pos.relative(direction);
                        fluid |= !level().getFluidState(side).isEmpty();
                        exposed |= isPassable(side);
                    }
                    if (fluid || !exposed) {
                        continue;
                    }
                    bestDistance = distance;
                    best = pos;
                }
            }
        }
        return best;
    }

    // Pone en la mano el pico que necesita para "state" (lo saca de la bolsa si hace falta). false si no tiene ninguno válido
    private boolean equipForGather(BlockState state) {
        if (!state.requiresCorrectToolForDrops() || usablePick(getMainHandItem(), state)) {
            return true;
        }
        int where = findPickaxe(state);
        if (where < 0 || gatherPickInHand) {
            return false;
        }
        ItemStack pick = bag.getItem(where);
        bag.setItem(where, ItemStack.EMPTY);
        chopSwappedMain = getMainHandItem().copy();
        setItemSlot(EquipmentSlot.MAINHAND, pick);
        gatherPickInHand = true;
        return true;
    }

    // Guarda el pico en la bolsa y le devuelve el arma a la mano
    private void putPickAway() {
        if (!gatherPickInHand) {
            return;
        }
        gatherPickInHand = false;
        ItemStack pick = getMainHandItem();
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        if (!pick.isEmpty()) {
            ItemStack rest = bag.addItem(pick);
            if (!rest.isEmpty()) {
                spawnAtLocation(rest);
            }
        }
        restoreMainHand();
    }

    @Nullable
    private ItemEntity nearestScaffoldItem() {
        ItemEntity best = null;
        for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(7.0, 3.0, 7.0))) {
            if (item.isAlive() && item.getItem().is(SCAFFOLD) && item.getItem().getItem() instanceof BlockItem && bag.canAddItem(item.getItem())
                    && (best == null || distanceToSqr(item) < distanceToSqr(best))) {
                best = item;
            }
        }
        return best;
    }

    // --- El intento en marcha (cada tick, desde ClimbGoal) ---
    public void abortClimb() {
        if (climb != Climb.NONE) {
            endClimb();
        }
    }

    private void endClimb() {
        breaker.cancel();
        climb = Climb.NONE;
        climbBase = null;
        gatherPos = null;
        climbOwnerPos = null;
        putPickAway();
        if (!level().isClientSide) {
            getNavigation().stop();
        }
    }

    private void failClimb(int cooldownSeconds) {
        climbCooldown = 20 * cooldownSeconds;
        endClimb();
    }

    private void tickClimb() {
        ServerPlayer owner = getOwner();
        if (owner == null || owner.level() != level() || climbBase == null || climbOwnerPos == null) {
            endClimb();
            return;
        }
        climbTicks++;
        climbStage++;
        if (climbTicks > CLIMB_MAX_TICKS) {
            failClimb(30);
            return;
        }
        // Su dueño se ha ido a otro sitio: lo replanea desde cero (los bloques ya puestos se quedan)
        if (owner.position().distanceToSqr(climbOwnerPos) > 36.0) {
            failClimb(0);
            return;
        }
        // Ya no está por encima de ella (ha bajado, o ella ya ha subido): hecho
        if (owner.getY() - getY() < 1.0) {
            finishClimb(true);
            return;
        }
        switch (climb) {
            case GATHER_GO -> tickGatherGo(owner);
            case GATHER_DIG -> tickGatherDig();
            case GATHER_PICK -> tickGatherPick();
            case BUILD_GO -> tickBuildGo();
            case BUILD -> tickBuild(owner);
            default -> {
            }
        }
    }

    private void tickGatherGo(ServerPlayer owner) {
        if (countScaffold() >= climbNeeded) {
            putPickAway();
            setClimb(Climb.BUILD_GO);
            return;
        }
        if (gatherPos == null || !isGatherable(level().getBlockState(gatherPos))) {
            gatherPos = findGatherTarget(owner);
            if (gatherPos == null) {
                failClimb(30);
                return;
            }
            climbStage = 0;
        }
        Vec3 center = Vec3.atCenterOf(gatherPos);
        getLookControl().setLookAt(center.x, center.y, center.z);
        if (canReach(center, gatherPos, true)) {
            BlockState state = level().getBlockState(gatherPos);
            if (!equipForGather(state)) {
                gatherSkip.add(gatherPos);
                gatherPos = null;
                return;
            }
            getNavigation().stop();
            breaker.start(gatherPos, center);
            setClimb(Climb.GATHER_DIG);
            return;
        }
        if (climbStage > 20 * 12) {
            gatherSkip.add(gatherPos);
            gatherPos = null;
            return;
        }
        if (getNavigation().isDone() || climbStage % 20 == 1) {
            BlockPos spot = findApproachSpot(gatherPos, center);
            if (spot == null) {
                gatherSkip.add(gatherPos);
                gatherPos = null;
                return;
            }
            getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.1);
        }
        setParkourAim(center);
    }

    private void tickGatherDig() {
        if (gatherPos == null) {
            setClimb(Climb.GATHER_GO);
            return;
        }
        Vec3 center = Vec3.atCenterOf(gatherPos);
        getLookControl().setLookAt(center.x, center.y, center.z);
        if (!canReach(center, gatherPos, true)) {
            breaker.cancel();
            setClimb(Climb.GATHER_GO);
            return;
        }
        switch (breaker.tick()) {
            case BROKEN -> setClimb(Climb.GATHER_PICK);
            case FAILED -> {
                gatherSkip.add(gatherPos);
                gatherPos = null;
                setClimb(Climb.GATHER_GO);
            }
            default -> {
            }
        }
    }

    // Recoge lo que ha soltado el bloque (pickUpNearbyItems lo guarda al llegar); sin más objetos a la vista, pasa al siguiente bloque
    private void tickGatherPick() {
        if (countScaffold() >= climbNeeded) {
            putPickAway();
            setClimb(Climb.BUILD_GO);
            return;
        }
        ItemEntity drop = nearestScaffoldItem();
        if (drop != null && climbStage < 20 * 6) {
            getLookControl().setLookAt(drop, 30.0f, 30.0f);
            setParkourAim(drop.position());
            if (distanceToSqr(drop) > 1.0 && (getNavigation().isDone() || climbStage % 10 == 0)) {
                getNavigation().moveTo(drop, 1.2);
            }
        } else if (climbStage > 10) {
            gatherPos = null;
            setClimb(Climb.GATHER_GO);
        }
    }

    // Va hasta el pie de la columna del pilar
    private void tickBuildGo() {
        BlockPos base = climbBase;
        if (base == null) {
            return;
        }
        Vec3 center = Vec3.atBottomCenterOf(base);
        double flat = Math.hypot(center.x - getX(), center.z - getZ());
        if (flat < 0.6 && Math.abs(getY() - center.y) < 1.2) {
            getNavigation().stop();
            climbJumpWait = 4;
            setClimb(Climb.BUILD);
            return;
        }
        if (climbStage > 20 * 15) {
            failClimb(30);
            return;
        }
        if (getNavigation().isDone() || climbStage % 20 == 1) {
            getNavigation().moveTo(center.x, center.y, center.z, 1.2);
        }
        setParkourAim(center);
    }

    // El pilar: salta, y cuando sus pies pasan por encima de la celda que quiere llenar, pone ahí un bloque y cae sobre él
    private void tickBuild(ServerPlayer owner) {
        BlockPos base = climbBase;
        if (base == null) {
            return;
        }
        Vec3 center = Vec3.atBottomCenterOf(base);
        BlockPos cell = new BlockPos(base.getX(), base.getY() + climbPlaced, base.getZ());
        double offX = center.x - getX();
        double offZ = center.z - getZ();
        getNavigation().stop();
        getLookControl().setLookAt(owner, 30.0f, 30.0f);
        // Se mantiene en el centro de la columna, sin andar hacia los lados
        Vec3 motion = getDeltaMovement();
        setDeltaMovement(Mth.clamp(offX * 0.35, -0.08, 0.08), motion.y, Mth.clamp(offZ * 0.35, -0.08, 0.08));
        if (onGround()) {
            // Ha aterrizado sobre el último bloque: ¿ya puede llegar a su dueño?
            if (climbPlaced > 0 && (climbPlaced >= climbNeeded || climbStage % 5 == 0) && reachesOwner(owner)) {
                finishClimb(true);
                return;
            }
            if (climbPlaced >= climbNeeded) {
                // Ha puesto todos y aun así no llega: no insiste (para no hacer torres sin fin)
                finishClimb(false);
                return;
            }
            if (Math.hypot(offX, offZ) < 0.2 && --climbJumpWait <= 0) {
                if (!isPassable(cell.above(2)) || countScaffold() <= 0) {
                    failClimb(30);
                    return;
                }
                setDeltaMovement(0.0, 0.42, 0.0);
                hasImpulse = true;
                lastJumpTick = tickCount;
                climbJumpWait = 2;
            }
        } else if (climbPlaced < climbNeeded && getY() >= cell.getY() + 1.0) {
            if (placeScaffold(cell)) {
                climbPlaced++;
                climbPlaceFails = 0;
                climbJumpWait = 1;
            } else if (++climbPlaceFails > 5) {
                failClimb(30);
            }
        }
    }

    // Pone un bloque de construcción de su bolsa en "cell" (bajo sus pies). false si no puede
    private boolean placeScaffold(BlockPos cell) {
        ServerLevel serverLevel = (ServerLevel) level();
        if (!serverLevel.getBlockState(cell).canBeReplaced()) {
            return false;
        }
        for (int i = 0; i < bag.getContainerSize(); i++) {
            ItemStack stack = bag.getItem(i);
            if (!stack.is(SCAFFOLD) || !(stack.getItem() instanceof BlockItem blockItem)) {
                continue;
            }
            // No construye dentro de la protección del punto de aparición del servidor
            if (serverLevel.getServer().isUnderSpawnProtection(serverLevel, cell, AshaBreaker.fakePlayer(serverLevel, this))) {
                return false;
            }
            BlockState state = blockItem.getBlock().defaultBlockState();
            serverLevel.setBlock(cell, state, 3);
            stack.shrink(1);
            bag.setChanged();
            SoundType sound = state.getSoundType(serverLevel, cell, this);
            serverLevel.playSound(null, cell, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0f) / 2.0f, sound.getPitch() * 0.8f);
            doSwing();
            return true;
        }
        return false;
    }

    // Acaba bien el intento. Si no ha conseguido llegar a su dueño, espera un buen rato antes de volver a intentarlo
    private void finishClimb(boolean reached) {
        climbCooldown = 20 * (reached ? 3 : 60);
        endClimb();
        if (reached) {
            onClimbDone();
        }
    }

    // Ganchos para sus futuras frases ("Espera, ahora subo")
    private void onClimbStart() {
    }

    private void onClimbDone() {
    }

    private class ClimbGoal extends Goal {
        ClimbGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return climb != Climb.NONE && !dismissing && getTarget() == null && !isResting();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            tickClimb();
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    // ---------------------------------------------------------------- saltar obstáculos

    // Los objetivos (seguirte, ir al árbol...) dicen aquí hacia dónde intentan ir, para saber hacia dónde saltar
    private void setParkourAim(@Nullable Vec3 aim) {
        parkourAim = aim;
        parkourAimTick = tickCount;
    }

    // La lógica de salto de Asha: si va hacia algún sitio y algo le impide avanzar libremente, mira qué es y decide si
    // lo salta (un bloque de altura, o una valla/muro/portón si está instalado "Jump Over Fences", como el jugador)
    private void tickParkour() {
        if (leapTicks > 0 && leapDir != null) {
            // Mientras salta mantiene el empujón hacia delante (como un jugador que sigue pulsando la tecla)
            leapTicks--;
            Vec3 motion = getDeltaMovement();
            setDeltaMovement(leapDir.x * leapSpeed, motion.y, leapDir.z * leapSpeed);
            if (onGround() && leapTicks < 10) {
                leapTicks = 0;
                // Si ha caído en tierra firme (no en un nenúfar) deja de esperar el siguiente salto y sigue andando
                if (!level().getBlockState(blockPosition()).is(Blocks.LILY_PAD)) {
                    hopUntil = 0;
                }
            }
            return;
        }
        Vec3 aim = parkourAim;
        if (aim == null || tickCount - parkourAimTick > 3 || !Config.ASHA_PARKOUR.get() || !onGround() || isInWater() || isResting()
                || isPassenger() || tickCount - lastJumpTick < 12) {
            return;
        }
        Vec3 toAim = new Vec3(aim.x - getX(), 0, aim.z - getZ());
        double length = toAim.length();
        if (length < 1.2) {
            return;
        }
        Vec3 direction = toAim.scale(1.0 / length);
        // ¿Hay un hueco (un río, un barranco) entre ella y su objetivo? Salta de nenúfar en nenúfar o al otro lado
        if (length > 3.0 && tryGapHop(direction, aim, length)) {
            return;
        }
        // ¿Está atascada? Choca contra algo, o no tiene camino hacia donde va aunque esté lejos
        boolean blocked = horizontalCollision || (getNavigation().isDone() && length > 3.0);
        if (!blocked) {
            return;
        }
        // Se alinea con el eje (norte/sur/este/oeste) más cercano a su dirección: así mira el bloque de delante de verdad
        Direction facing = Direction.getNearest(direction.x, 0, direction.z);
        BlockPos feet = blockPosition();
        BlockPos ahead = feet.relative(facing);
        double height = obstacleHeight(ahead);
        boolean fence = isFenceLike(level().getBlockState(ahead));
        double jump;
        if (height > 0.6 && height <= 1.0) {
            jump = 0.44;
        } else if (height > 1.0 && height <= 1.55 && fence && ModList.get().isLoaded("jumpoverfences")) {
            // Jump Over Fences le da al jugador un impulso extra al saltar junto a una valla; Asha hace lo mismo
            jump = 0.50;
        } else {
            return;
        }
        // Hay sitio para pasar por encima (dos bloques libres sobre el obstáculo) y donde caer al otro lado
        if (!isPassable(ahead.above()) || !isPassable(ahead.above(2))) {
            return;
        }
        if (height > 1.0) {
            BlockPos beyond = ahead.relative(facing);
            if (!isPassable(beyond) || !isPassable(beyond.above()) || level().getBlockState(beyond.below()).getCollisionShape(level(), beyond.below()).isEmpty()) {
                return;
            }
        }
        lastJumpTick = tickCount;
        Vec3 push = new Vec3(facing.getStepX(), 0, facing.getStepZ());
        leapSpeed = 0.16;
        setDeltaMovement(push.x * leapSpeed, jump, push.z * leapSpeed);
        hasImpulse = true;
        leapDir = push;
        leapTicks = 14;
        setYRot((float) (Mth.atan2(push.z, push.x) * Mth.RAD_TO_DEG) - 90.0f);
    }

    // Velocidad horizontal del salto en curso, y hasta cuándo espera para encadenar el siguiente salto (de nenúfar en nenúfar)
    private double leapSpeed = 0.16;
    private int hopUntil;

    private boolean isWater(BlockPos pos) {
        return level().getFluidState(pos).is(FluidTags.WATER);
    }

    // --- Agua sin salida ---
    // Resultado guardado del último cálculo (cada ~1 s por enemigo): buscar salida recorre muchas celdas
    @Nullable
    private UUID trapTarget;
    private int trapCheckTick = -1000;
    private boolean trapResult;
    private static int trapLogs;

    // ¿Está el enemigo en un agua en la que Asha, si se metiera tras él, no podría salir? Si ya está nadando no se aplica
    // (entonces lo que cuenta es salir, no entrar)
    private boolean inWaterTrap(LivingEntity target) {
        if (isInWater() || level().isClientSide) {
            return false;
        }
        if (target.getUUID().equals(trapTarget) && tickCount - trapCheckTick < 20) {
            return trapResult;
        }
        trapTarget = target.getUUID();
        trapCheckTick = tickCount;
        BlockPos start = BlockPos.containing(target.getX(), target.getY() + 0.3, target.getZ());
        if (!isWater(start)) {
            start = start.below();
        }
        trapResult = isWater(start) && !hasWaterExit(start);
        if (trapResult && trapLogs < 5) {
            trapLogs++;
            ComfysCompanions.LOGGER.info("Asha no persigue a {} porque está en un agua de la que no podría salir ({})", target.getName().getString(), start);
        }
        return trapResult;
    }

    // Desde la celda de agua "start", ¿se puede llegar nadando a una orilla por la que salir (a ras del agua, o un escalón
    // de un bloque)? Si el agua es muy grande (se agota el presupuesto de celdas) se da por buena: es un lago, no un pozo.
    // Si solo hay un charco donde se anda (una capa de agua con suelo debajo) tampoco hay peligro
    private boolean hasWaterExit(BlockPos start) {
        if (!isWater(start.above()) && !isWater(start.below())) {
            return true;
        }
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        int budget = 2500;
        while (!queue.isEmpty()) {
            if (budget-- <= 0) {
                return true;
            }
            BlockPos cell = queue.poll();
            // Solo las celdas de la superficie (con aire encima) pueden tener una orilla por la que salir
            if (!isWater(cell.above()) && isPassable(cell.above())) {
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    BlockPos side = cell.relative(direction);
                    if (!level().hasChunkAt(side)) {
                        return true;
                    }
                    if (isWater(side)) {
                        continue;
                    }
                    boolean shore = isPassable(side) && isPassable(side.above()) && level().getBlockState(side.below()).isFaceSturdy(level(), side.below(), Direction.UP);
                    boolean ledge = !isPassable(side) && isPassable(side.above()) && isPassable(side.above(2));
                    if (shore || ledge) {
                        return true;
                    }
                }
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = cell.relative(direction);
                if (seen.contains(next) || Math.abs(next.getX() - start.getX()) > 32 || Math.abs(next.getZ() - start.getZ()) > 32
                        || Math.abs(next.getY() - start.getY()) > 24) {
                    continue;
                }
                if (!level().hasChunkAt(next)) {
                    return true;
                }
                if (isWater(next) && isPassable(next)) {
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        return false;
    }

    private boolean hasFloor(BlockPos feetCell) {
        BlockPos below = feetCell.below();
        return level().getBlockState(feetCell).is(Blocks.LILY_PAD) || level().getBlockState(below).isFaceSturdy(level(), below, Direction.UP);
    }

    // ¿Puede aterrizar con los pies en "stand"? Sobre un nenúfar, o en tierra firme con sitio libre encima y nada dañino debajo
    private boolean canLandOn(BlockPos stand) {
        boolean pad = level().getBlockState(stand).is(Blocks.LILY_PAD);
        if ((!pad && !isPassable(stand)) || !isPassable(stand.above()) || !isPassable(stand.above(2))) {
            return false;
        }
        if (pad) {
            return true;
        }
        BlockPos below = stand.below();
        BlockState floor = level().getBlockState(below);
        if (!floor.isFaceSturdy(level(), below, Direction.UP) || isWater(stand)) {
            return false;
        }
        return !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(Blocks.CACTUS) && !floor.is(Blocks.CAMPFIRE) && !floor.is(Blocks.SOUL_CAMPFIRE)
                && !floor.is(BlockTags.FIRE);
    }

    // Si delante hay un hueco sin suelo (agua o vacío), busca dónde aterrizar a 1,6-3,6 bloques (un nenúfar o tierra firme)
    // que la acerque al menos 1 bloque a su objetivo, y salta. Sobre el agua lo hace siempre que haya sitio (prefiere los
    // nenúfares a nadar); sobre el vacío solo si no tiene otro camino. Devuelve true si ha saltado
    private boolean tryGapHop(Vec3 direction, Vec3 aim, double length) {
        BlockPos ahead = BlockPos.containing(getX() + direction.x, getY(), getZ() + direction.z);
        if (level().getBlockState(ahead).is(Blocks.LILY_PAD) || !isPassable(ahead)) {
            return false;
        }
        boolean water = isWater(ahead) || isWater(ahead.below());
        boolean air = !water && !hasFloor(ahead) && !hasFloor(ahead.below());
        if (!water && !air) {
            return false;
        }
        if (air && !(getNavigation().isDone() && length > 3.0)) {
            return false;
        }
        Vec3 side = new Vec3(-direction.z, 0, direction.x);
        BlockPos best = null;
        double bestDistance = length - 1.0;
        for (double d = 1.6; d <= 3.6; d += 0.5) {
            for (double lateral : new double[] { 0.0, 0.9, -0.9, 1.8, -1.8 }) {
                BlockPos column = BlockPos.containing(getX() + direction.x * d + side.x * lateral, getY(), getZ() + direction.z * d + side.z * lateral);
                for (int dy = 1; dy >= -1; dy--) {
                    BlockPos stand = column.above(dy);
                    if (canLandOn(stand)) {
                        double distance = Math.hypot(aim.x - (stand.getX() + 0.5), aim.z - (stand.getZ() + 0.5));
                        if (distance < bestDistance) {
                            bestDistance = distance;
                            best = stand;
                        }
                        break;
                    }
                }
            }
        }
        if (best == null) {
            return false;
        }
        Vec3 toLand = new Vec3(best.getX() + 0.5 - getX(), 0, best.getZ() + 0.5 - getZ());
        double distance = toLand.length();
        if (distance < 0.5) {
            return false;
        }
        Vec3 push = toLand.scale(1.0 / distance);
        lastJumpTick = tickCount;
        hopUntil = tickCount + 30;
        leapSpeed = Mth.clamp(distance / 11.0, 0.12, 0.30);
        leapDir = push;
        leapTicks = 16;
        setDeltaMovement(push.x * leapSpeed, best.getY() - getY() > 0.4 ? 0.52 : 0.44, push.z * leapSpeed);
        hasImpulse = true;
        getNavigation().stop();
        setYRot((float) (Mth.atan2(push.z, push.x) * Mth.RAD_TO_DEG) - 90.0f);
        return true;
    }

    // La altura (en bloques sobre el suelo del bloque donde está) del obstáculo que hay en "pos"
    private double obstacleHeight(BlockPos pos) {
        VoxelShape shape = level().getBlockState(pos).getCollisionShape(level(), pos);
        return shape.isEmpty() ? 0.0 : pos.getY() + shape.max(Direction.Axis.Y) - getY();
    }

    private boolean isPassable(BlockPos pos) {
        return level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty();
    }

    private static boolean isFenceLike(BlockState state) {
        return state.is(BlockTags.FENCES) || state.is(BlockTags.WALLS) || state.is(BlockTags.FENCE_GATES);
    }

    // ---------------------------------------------------------------- instinto de supervivencia

    // OK: pelea con normalidad · WEAK (poca vida): evita las peleas y busca comida · CRITICAL (muy poca vida): no pelea
    // hasta encontrar comida; se pega a su dueño y solo lo defiende de lo que tiene muy cerca de él.
    // Se sale del estado con un margen (histéresis) para que no cambie a cada golpe: de WEAK a OK al recuperar un 20 % más
    // de lo que la hizo ponerse débil, y de CRITICAL a WEAK igual
    private enum Survival { OK, WEAK, CRITICAL }

    private Survival survival = Survival.OK;
    // El animal que caza para comer (null si no caza)
    @Nullable
    private LivingEntity foodPrey;
    private int foodPreyTicks;
    private int foodAskCooldown = 20 * 20;
    private int foodHuntCooldown;
    // Hay enemigos cerca y está débil: corre a refugiarse junto a su dueño
    private boolean seekingCover;

    // ¿Se mete en esta pelea? Con vida normal, siempre. Débil: solo si el enemigo está a menos de 6 bloques de ella o a menos de
    // 5 de su dueño (defensa propia), o es el animal que caza para comer. Muy débil: solo si está a menos de 3,5 bloques de su
    // dueño (y a menos de 7 de ella): lo defiende de lo que tiene pegado, pero no persigue a nadie
    private boolean mayFight(LivingEntity target) {
        // Nunca se tira tras un enemigo a un agua de la que no podría salir (un pozo, un hoyo con paredes...)
        if (inWaterTrap(target)) {
            return false;
        }
        if (survival == Survival.OK) {
            return true;
        }
        if (target == foodPrey && survival == Survival.WEAK) {
            return true;
        }
        ServerPlayer owner = getOwner();
        double nearOwner = owner != null && owner.level() == level() ? target.distanceToSqr(owner) : Double.MAX_VALUE;
        if (survival == Survival.WEAK) {
            return distanceToSqr(target) <= 36.0 || nearOwner <= 25.0;
        }
        return nearOwner <= 12.25 && distanceToSqr(target) <= 49.0;
    }

    private boolean enemyWithin(double radius) {
        return !level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(radius, radius / 2, radius), e -> e instanceof Enemy && e.isAlive()).isEmpty();
    }

    private boolean hasEdibleFood() {
        for (int i = 0; i < bag.getContainerSize(); i++) {
            FoodProperties food = bag.getItem(i).get(DataComponents.FOOD);
            if (food != null && !isBadFood(food)) {
                return true;
            }
        }
        return false;
    }

    // Cada segundo: actualiza su estado según la vida que le queda y, si está débil, busca comida
    private void tickSurvival() {
        float fraction = getHealth() / getMaxHealth();
        float critical = Config.ASHA_CRITICAL_HEALTH_PERCENT.get() / 100.0f;
        float weak = Config.ASHA_WEAK_HEALTH_PERCENT.get() / 100.0f;
        Survival before = survival;
        switch (survival) {
            case OK -> {
                if (fraction <= critical) {
                    survival = Survival.CRITICAL;
                } else if (fraction <= weak) {
                    survival = Survival.WEAK;
                }
            }
            case WEAK -> {
                if (fraction <= critical) {
                    survival = Survival.CRITICAL;
                } else if (fraction >= weak + 0.2f) {
                    survival = Survival.OK;
                }
            }
            case CRITICAL -> {
                if (fraction >= critical + 0.2f) {
                    survival = fraction >= weak + 0.2f ? Survival.OK : Survival.WEAK;
                }
            }
        }
        if (survival == Survival.OK) {
            foodPrey = null;
            seekingCover = false;
            lastFoodAskTick = -1;
            return;
        }
        ServerPlayer owner = getOwner();
        if (before == Survival.OK) {
            // Se ha puesto débil: deja lo que hacía (excepto lo de comer y volver con su dueño)
            endStray();
            abortChop();
        }
        if (survival == Survival.CRITICAL && before != Survival.CRITICAL && owner != null && owner.level() == level()) {
            CompanionVoice.sayAsha(this, owner, AshaLine.WEAK);
        }
        // Si ya no puede pelear con su objetivo, lo suelta
        LivingEntity target = getTarget();
        if (target != null && !mayFight(target)) {
            setTarget(null);
        }
        boolean threat = enemyWithin(9.0);
        seekingCover = threat;
        tickFoodSearch(owner, threat);
    }

    // Débil y sin comida encima: caza un animal cercano (solo si está WEAK; muy débil no se arriesga) y, si no, o además,
    // le pide comida a su dueño (con su frase), como mucho una vez cada 75 segundos
    private void tickFoodSearch(@Nullable ServerPlayer owner, boolean threat) {
        foodAskCooldown -= 20;
        foodHuntCooldown -= 20;
        if (foodPrey != null) {
            if (!foodPrey.isAlive() || ++foodPreyTicks > 30) {
                foodPrey = null;
            } else {
                return;
            }
        }
        if (owner == null || owner.level() != level() || dismissing || isLost() || eating || isResting() || hasEdibleFood() || threat) {
            return;
        }
        if (survival == Survival.WEAK && foodHuntCooldown <= 0 && Config.ASHA_HUNTS_ANIMALS.get() && hasFreeBagSlot()
                && distanceToSqr(owner) < 24.0 * 24.0) {
            Animal nearest = null;
            for (Animal animal : level().getEntitiesOfClass(Animal.class, getBoundingBox().inflate(14.0, 4.0, 14.0), this::isHuntable)) {
                if (nearest == null || distanceToSqr(animal) < distanceToSqr(nearest)) {
                    nearest = animal;
                }
            }
            if (nearest != null) {
                foodPrey = nearest;
                foodPreyTicks = 0;
                foodHuntCooldown = 20 * 60;
                CompanionVoice.sayAsha(this, owner, AshaLine.FOOD_HUNT);
                setTarget(nearest);
                return;
            }
        }
        // Te pidió comida hace un rato y no se la diste: se sienta a descansar para recuperarse poco a poco
        if (lastFoodAskTick >= 0 && tickCount - lastFoodAskTick >= 20 * 45 && canWeakRest(owner)) {
            startWeakRest(owner);
            return;
        }
        if (foodAskCooldown <= 0 && distanceToSqr(owner) < 20.0 * 20.0 && CompanionVoice.sayAsha(this, owner, AshaLine.FOOD_ASK)) {
            foodAskCooldown = 20 * 75;
            lastFoodAskTick = tickCount;
        }
    }

    // --- Descansar por debilidad ---
    // Cuándo te pidió comida por última vez (-1 = no está esperando respuesta) y si ahora descansa por eso
    private int lastFoodAskTick = -1;
    private boolean weakResting;
    private int weakRestHealTicks;

    // ¿Puede ponerse a descansar ahora? Solo si está tranquila: sin enemigos cerca, sin pelea ni daño reciente, sin estar
    // ocupada con otra cosa, con su dueño cerca y en suelo firme
    private boolean canWeakRest(ServerPlayer owner) {
        return !isResting() && onGround() && !isInWater() && getTarget() == null && !eating && !straying && !rushing
                && chop == Chop.NONE && hay == Hay.NONE && tickCount - lastHurtTick > 100 && !enemyWithin(12.0)
                && distanceToSqr(owner) < 20.0 * 20.0;
    }

    private void startWeakRest(ServerPlayer owner) {
        lastFoodAskTick = -1;
        weakResting = true;
        weakRestHealTicks = 0;
        entityData.set(DATA_RESTING, true);
        getNavigation().stop();
        stowHands();
        restTicks = 20 * 180;
        CompanionVoice.sayAsha(this, owner, AshaLine.REST_WEAK);
    }

    // ---------------------------------------------------------------- sentarse con su dueño (Take a Seat)

    // Su dueño está sentado con Take a Seat (lo avisa el cliente) y dónde se sentó
    private boolean ownerSitting;
    @Nullable
    private Vec3 ownerSitPos;
    // Está sentada porque él se sentó, y cuándo se levantará (tickCount) tras levantarse él; -1 = no programado
    private boolean sitWithOwner;
    private int sitStandAt = -1;

    public void onOwnerSit(ServerPlayer owner, boolean sitting) {
        ownerSitting = sitting;
        ownerSitPos = sitting ? owner.position() : null;
        if (sitting && musicResting && isResting()) {
            // Ya estaba sentada escuchando la canción: ahora está sentada CON él (sin volver a sentarse ni decir nada) y se
            // levantará cuando él se levante
            sitWithOwner = true;
            sitStandAt = -1;
            return;
        }
        if (!sitting && sitWithOwner) {
            // Se levanta un momento después que él, como reaccionando
            sitStandAt = tickCount + 10 + random.nextInt(25);
        }
    }

    // ¿Puede sentarse ahora con su dueño? No si está en medio de algo importante
    private boolean canSitWithOwner() {
        return onGround() && !isInWater() && getTarget() == null && !eating && !dismissing && !isLost() && !rushing && !straying
                && chop == Chop.NONE && hay == Hay.NONE && survival != Survival.CRITICAL && !enemyWithin(8.0);
    }

    // Cada 5 ticks: si su dueño está sentado, va a su lado y se sienta; cuando él se levanta, ella también
    private void tickSitCompanion() {
        if (tickCount % 5 != 0) {
            return;
        }
        if (sitStandAt >= 0 && tickCount >= sitStandAt) {
            sitStandAt = -1;
            if (sitWithOwner) {
                stopRest();
            }
            return;
        }
        ServerPlayer owner = getOwner();
        // Por si el aviso de "se levantó" no llegó: si él se ha alejado de donde se sentó, ya no está sentado
        if (ownerSitting && (owner == null || owner.level() != level() || ownerSitPos == null
                || Math.hypot(owner.getX() - ownerSitPos.x, owner.getZ() - ownerSitPos.z) > 3.0)) {
            ownerSitting = false;
            if (sitWithOwner && sitStandAt < 0) {
                sitStandAt = tickCount + 10;
            }
        }
        if (!ownerSitting || owner == null || isResting() || !canSitWithOwner()) {
            return;
        }
        double distanceSqr = distanceToSqr(owner);
        if (distanceSqr > 30.0 * 30.0) {
            return;
        }
        if (distanceSqr > 2.6 * 2.6) {
            // Va hacia su dueño caminando
            getNavigation().moveTo(owner, 1.1);
            setParkourAim(owner.position());
            return;
        }
        // Ha llegado: se sienta a su lado, mirando hacia donde mira él
        getNavigation().stop();
        entityData.set(DATA_RESTING, true);
        stowHands();
        sitWithOwner = true;
        sitStandAt = -1;
        restTicks = Integer.MAX_VALUE / 2;
        onSatWithOwner();
        setYRot(owner.getYRot());
        yBodyRot = owner.getYRot();
        yHeadRot = owner.getYRot();
    }

    // ---------------------------------------------------------------- imitar los saltos de su dueño

    // Si su dueño se queda quieto y salta varias veces seguidas, Asha salta con él, como imitándolo
    private final List<Integer> ownerJumpTicks = new ArrayList<>();
    private final List<Vec3> ownerJumpPositions = new ArrayList<>();
    private int mimicUntil;
    private int mimicJumpAt = -1;

    // Lo avisa el evento de salto del dueño. A partir del tercer salto en 4 segundos sin moverse del sitio, empieza a imitarlo
    public void onOwnerJump(ServerPlayer owner) {
        int now = tickCount;
        while (!ownerJumpTicks.isEmpty() && now - ownerJumpTicks.get(0) > 80) {
            ownerJumpTicks.remove(0);
            ownerJumpPositions.remove(0);
        }
        // Una tanda solo EMPIEZA si estabas quieto un buen rato antes del primer salto: saltar mientras exploras no cuenta
        if (ownerJumpTicks.isEmpty() && ownerStillTicks < OWNER_STILL_TICKS) {
            return;
        }
        ownerJumpTicks.add(now);
        ownerJumpPositions.add(owner.position());
        if (ownerJumpTicks.size() > 8) {
            ownerJumpTicks.remove(0);
            ownerJumpPositions.remove(0);
        }
        if (ownerJumpTicks.size() < 3) {
            return;
        }
        // Si en algún salto ya te habías movido del sitio (más de 1 bloque), no es "saltar quieto": se descarta la tanda
        Vec3 first = ownerJumpPositions.get(0);
        for (Vec3 position : ownerJumpPositions) {
            if (Math.hypot(position.x - first.x, position.z - first.z) > 1.0) {
                ownerJumpTicks.clear();
                ownerJumpPositions.clear();
                return;
            }
        }
        // La primera vez de cada tanda, comenta la jugada
        if (now >= mimicUntil) {
            say(AshaLine.MIMIC, 20 * 45, 0.8);
        }
        mimicUntil = now + 70;
        // Salta unos ticks después, como imitando (no exactamente a la vez)
        mimicJumpAt = now + 3 + random.nextInt(4);
    }

    // Cuántos ticks seguidos lleva su dueño sin moverse en horizontal (saltar en el sitio no cuenta como moverse)
    private static final int OWNER_STILL_TICKS = 20;
    private int ownerStillTicks;
    @Nullable
    private Vec3 ownerStillPos;

    private void trackOwnerStillness() {
        ServerPlayer owner = getOwner();
        if (owner == null || owner.level() != level()) {
            ownerStillTicks = 0;
            ownerStillPos = null;
            return;
        }
        Vec3 now = owner.position();
        if (ownerStillPos == null || Math.hypot(now.x - ownerStillPos.x, now.z - ownerStillPos.z) > 0.6) {
            // Se ha movido: vuelve a contar desde aquí
            ownerStillPos = now;
            ownerStillTicks = 0;
        } else {
            ownerStillTicks++;
        }
    }

    private boolean canMimic(@Nullable ServerPlayer owner) {
        return owner != null && owner.level() == level() && distanceToSqr(owner) < 12.0 * 12.0 && onGround() && !isInWater() && !isResting()
                && getTarget() == null && chop == Chop.NONE && hay == Hay.NONE && !eating && !dismissing && !isLost() && !straying
                && survival != Survival.CRITICAL;
    }

    // Cada tick: hace el salto programado y, mientras dura la imitación, se acerca a su dueño y lo mira
    private void tickMimic() {
        trackOwnerStillness();
        if (mimicJumpAt < 0 && tickCount >= mimicUntil) {
            return;
        }
        ServerPlayer owner = getOwner();
        if (mimicJumpAt >= 0 && tickCount >= mimicJumpAt) {
            mimicJumpAt = -1;
            if (canMimic(owner)) {
                jumpFromGround();
                lookTarget = owner.getEyePosition();
                lookTicks = 30;
            }
        }
        if (tickCount < mimicUntil && canMimic(owner) && tickCount % 10 == 0) {
            if (distanceToSqr(owner) > 4.5 * 4.5) {
                getNavigation().moveTo(owner, 1.0);
            } else if (distanceToSqr(owner) > 1.0) {
                lookTarget = owner.getEyePosition();
                lookTicks = 15;
            }
        }
    }

    // ---------------------------------------------------------------- imitar cuando su dueño se agacha

    // Si su dueño se queda quieto y se agacha varias veces seguidas (sneak, con la tecla que tenga asignada: se lee el estado
    // del jugador en el servidor, no la tecla), Asha se agacha y se levanta con él,
    // unos ticks después, como imitándolo. Igual que con los saltos: a la tercera vez en 4 segundos sin moverse más de 2 bloques
    private final List<Integer> ownerCrouchTicks = new ArrayList<>();
    private final List<Vec3> ownerCrouchPositions = new ArrayList<>();
    private boolean ownerWasCrouching;
    private int crouchApplyAt = -1;
    private int crouchMimicUntil;
    // Esta tanda de imitación, ¿se sienta en vez de agacharse? Y si ya está sentada por eso
    private boolean sneakWillSit;
    private boolean sneakSitting;

    private void onOwnerCrouchPress(ServerPlayer owner) {
        int now = tickCount;
        while (!ownerCrouchTicks.isEmpty() && now - ownerCrouchTicks.get(0) > 80) {
            ownerCrouchTicks.remove(0);
            ownerCrouchPositions.remove(0);
        }
        ownerCrouchTicks.add(now);
        ownerCrouchPositions.add(owner.position());
        if (ownerCrouchTicks.size() > 8) {
            ownerCrouchTicks.remove(0);
            ownerCrouchPositions.remove(0);
        }
        if (ownerCrouchTicks.size() < 3) {
            return;
        }
        Vec3 first = ownerCrouchPositions.get(0);
        for (Vec3 position : ownerCrouchPositions) {
            if (Math.hypot(position.x - first.x, position.z - first.z) > 2.0) {
                return;
            }
        }
        // Al empezar una tanda de imitación se sortea si esta vez se sentará en lugar de agacharse
        if (now >= crouchMimicUntil) {
            sneakWillSit = random.nextDouble() < Config.ASHA_SNEAK_SIT_CHANCE.get();
        }
        crouchMimicUntil = now + 70;
        // También se acerca y lo mira, como cuando imita los saltos (ver tickMimic)
        mimicUntil = Math.max(mimicUntil, now + 70);
    }

    // Cada tick: detecta cuándo su dueño se agacha o se levanta y la imita con unos ticks de retraso
    private void tickCrouchMimic() {
        ServerPlayer owner = getOwner();
        boolean ownerDown = owner != null && owner.level() == level() && owner.isShiftKeyDown();
        if (ownerDown != ownerWasCrouching) {
            ownerWasCrouching = ownerDown;
            if (ownerDown) {
                onOwnerCrouchPress(owner);
            }
            if (tickCount < crouchMimicUntil) {
                crouchApplyAt = tickCount + 3 + random.nextInt(4);
            }
        }
        // Sentada por imitarlo: se queda así mientras él siga agachándose y se levanta un momento después de que pare
        if (sneakSitting) {
            if (!isResting() || !sitWithOwner) {
                sneakSitting = false; // algo la interrumpió (combate, una orden...)
            } else if (tickCount >= crouchMimicUntil) {
                sneakSitting = false;
                sitStandAt = tickCount + 10 + random.nextInt(25);
            }
            return;
        }
        if (tickCount >= crouchMimicUntil || !canMimic(owner)) {
            crouchApplyAt = -1;
            standFromCrouch();
            return;
        }
        if (crouchApplyAt >= 0 && tickCount >= crouchApplyAt) {
            crouchApplyAt = -1;
            if (owner.isShiftKeyDown()) {
                if (sneakWillSit) {
                    startSneakSit(owner);
                } else if (getPose() == Pose.STANDING) {
                    setPose(Pose.CROUCHING);
                }
            } else {
                standFromCrouch();
            }
        }
    }

    // Se sienta (la pose de descansar) porque su dueño se agacha. Es una broma corta: no cuenta como descanso, no dice frase
    // y no toca la fatiga ni la pausa de descanso. Se levanta sola cuando él deja de agacharse (ver tickCrouchMimic)
    private void startSneakSit(ServerPlayer owner) {
        getNavigation().stop();
        entityData.set(DATA_RESTING, true);
        stowHands();
        sitWithOwner = true;
        sneakSitting = true;
        sitStandAt = -1;
        restTicks = Integer.MAX_VALUE / 2;
        lookTarget = owner.getEyePosition();
        lookTicks = 40;
    }

    // Se levanta si estaba agachada (solo si cabe de pie)
    private void standFromCrouch() {
        if (getPose() == Pose.CROUCHING && level().noCollision(this, EntityDimensions.scalable(0.6f, 1.8f).makeBoundingBox(position()))) {
            setPose(Pose.STANDING);
        }
    }

    // ---------------------------------------------------------------- comer sola

    // Cada segundo: si está herida (menos del 60 % de vida), fuera de combate y tiene comida en la bolsa, se come algo.
    // Usa el mecanismo real de Minecraft para "usar un objeto" (el mismo que cuando comes tú): sostiene la comida en la mano
    // principal (su arma se guarda un momento), suena el comer y salen partículas de comida; al terminar se cura
    private void tickSelfHeal() {
        eatCooldown -= 20;
        // Con poca vida (instinto de supervivencia) come antes que nada: aunque la estén llamando, y con menos espera tras
        // un golpe, siempre que no tenga un enemigo pegado
        boolean desperate = survival != Survival.OK;
        if (eating || eatCooldown > 0 || dismissing || (rushing && !desperate) || isResting() || (getTarget() != null && !desperate)
                || getHealth() > getMaxHealth() * 0.6f || tickCount - getLastHurtByMobTimestamp() < (desperate ? 30 : 60)
                || (desperate && enemyWithin(5.0))) {
            return;
        }
        int slot = chooseFoodSlot();
        if (slot < 0) {
            // Sin comida: una poción de curación, y como último recurso (poca vida) la botella de vida de Cardiac
            slot = findSlot(this::isHealPotion);
        }
        if (slot < 0 && getHealth() <= getMaxHealth() * 0.4f) {
            int bottle = findSlot(this::isLifeBottle);
            if (bottle >= 0 && throwLifeBottle(bottle)) {
                eatCooldown = 20 * 6;
                return;
            }
        }
        if (slot >= 0) {
            startEating(slot);
        }
    }

    // La comida de la bolsa que mejor se ajusta a la vida que le falta (sin pasarse mucho), ignorando la comida mala
    private int chooseFoodSlot() {
        float missing = getMaxHealth() - getHealth();
        int best = -1;
        float bestGap = Float.MAX_VALUE;
        for (int i = 0; i < bag.getContainerSize(); i++) {
            FoodProperties food = bag.getItem(i).get(DataComponents.FOOD);
            if (food == null || isBadFood(food)) {
                continue;
            }
            float gap = Math.abs(food.nutrition() - missing);
            if (gap < bestGap) {
                bestGap = gap;
                best = i;
            }
        }
        return best;
    }

    // --- Comer en pleno combate ---
    // Con varios enemigos no puede esperar a que acabe la pelea: cuando su vida baja del umbral (ashaCombatEatPercent) deja de
    // atacar, retrocede para alejarse de los enemigos más pegados y se come lo que más cura. Los golpes NO cortan esta
    // comida (si no, con varios enemigos nunca llegaría a curarse). Al terminar vuelve a pelear, y tras unos segundos puede
    // repetirlo mientras le quede comida: así alterna entre pelear y curarse
    private boolean eatingInCombat;
    private int combatEatReadyTick;

    private void tickCombatEat() {
        int percent = Config.ASHA_COMBAT_EAT_PERCENT.get();
        if (percent <= 0 || eating || dismissing || isResting() || isInWater() || tickCount < combatEatReadyTick
                || getHealth() > getMaxHealth() * percent / 100.0f) {
            return;
        }
        boolean fighting = getTarget() != null || (tickCount - lastHurtTick < 100 && enemyWithin(8.0));
        if (!fighting) {
            return;
        }
        // Lo que cura más rápido va primero: la botella de vida de Cardiac (se tira al suelo, al instante), luego las pociones
        // de curación y por último la comida que más cura (aquí importa curarse rápido, no ajustar)
        int bottle = findSlot(this::isLifeBottle);
        if (bottle >= 0 && getHealth() <= getMaxHealth() * 0.5f && throwLifeBottle(bottle)) {
            combatEatReadyTick = tickCount + 20 * 3;
            return;
        }
        int best = findSlot(this::isHealPotion);
        int bestNutrition = 0;
        if (best < 0) {
            for (int i = 0; i < bag.getContainerSize(); i++) {
                FoodProperties food = bag.getItem(i).get(DataComponents.FOOD);
                if (food != null && !isBadFood(food) && food.nutrition() > bestNutrition) {
                    bestNutrition = food.nutrition();
                    best = i;
                }
            }
        }
        if (best < 0) {
            return;
        }
        // Suelta el arco si lo estaba tensando
        if (bowDraw > 0) {
            bowDraw = 0;
            bowTarget = null;
            stopUsingItem();
        }
        startEating(best);
        eatingInCombat = true;
    }

    // --- Pociones y botellas de vida ---
    // Items extra que sabe beber para curarse (de otros mods): etiqueta comfyscompanions:asha_healing_items. Las pociones con
    // curación o regeneración (vanilla o de otros mods, siempre que se beban) las reconoce sola
    public static final TagKey<net.minecraft.world.item.Item> HEALING_ITEMS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "asha_healing_items"));
    // La botella de vida de Cardiac (se lanza): se la tira a los pies y los orbes que suelta la curan a ella
    private static final ResourceLocation LIFE_BOTTLE = ResourceLocation.fromNamespaceAndPath("cardiac", "life_bottle");
    // Lo que tarda en dejar de usar el objeto cuando acaba de beber (para saber si llegó a terminar o la cortaron)
    private int eatLastRemaining = 99;

    private boolean isLifeBottle(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ProjectileItem && LIFE_BOTTLE.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private boolean isHealPotion(ItemStack stack) {
        if (stack.isEmpty() || stack.has(DataComponents.FOOD)) {
            return false;
        }
        if (stack.is(HEALING_ITEMS)) {
            return stack.getUseDuration(this) > 0;
        }
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null || stack.getUseAnimation() != UseAnim.DRINK || stack.getUseDuration(this) <= 0) {
            return false;
        }
        for (MobEffectInstance effect : contents.getAllEffects()) {
            if (effect.getEffect().is(MobEffects.HEAL) || effect.getEffect().is(MobEffects.REGENERATION)) {
                return true;
            }
        }
        return false;
    }

    // El primer hueco de la bolsa con un objeto que cumple la condición, o -1
    private int findSlot(java.util.function.Predicate<ItemStack> test) {
        for (int i = 0; i < bag.getContainerSize(); i++) {
            if (test.test(bag.getItem(i))) {
                return i;
            }
        }
        return -1;
    }

    // Lanza la botella de vida contra el suelo, a sus pies. Su dueño no se lleva nada (ver CardiacCompat)
    private boolean throwLifeBottle(int slot) {
        ItemStack stack = bag.getItem(slot);
        if (!(stack.getItem() instanceof ProjectileItem projectileItem) || !(level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        Projectile bottle = projectileItem.asProjectile(serverLevel, new Vec3(getX(), getY() + 0.3, getZ()), stack.copyWithCount(1), Direction.DOWN);
        bottle.setOwner(this);
        bottle.setDeltaMovement(0.0, -0.25, 0.0);
        serverLevel.addFreshEntity(bottle);
        stack.shrink(1);
        bag.setChanged();
        serverLevel.playSound(null, getX(), getY(), getZ(), SoundEvents.EXPERIENCE_BOTTLE_THROW, SoundSource.NEUTRAL, 0.5f, 0.4f / (random.nextFloat() * 0.4f + 0.8f));
        doSwing();
        return true;
    }

    // Mientras come en combate se aparta de los enemigos que tiene encima
    private void retreatWhileEating() {
        Mob nearest = null;
        for (Mob enemy : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(4.0), e -> e instanceof Enemy && e.isAlive())) {
            if (nearest == null || distanceToSqr(enemy) < distanceToSqr(nearest)) {
                nearest = enemy;
            }
        }
        if (nearest == null) {
            return;
        }
        Vec3 away = LandRandomPos.getPosAway(this, 10, 5, nearest.position());
        if (away != null) {
            getNavigation().moveTo(away.x, away.y, away.z, 1.3);
        }
    }

    private void startEating(int slot) {
        ItemStack inBag = bag.getItem(slot);
        eatingFood = inBag.copyWithCount(1);
        inBag.shrink(1);
        swappedMain = getMainHandItem().copy();
        setItemSlot(EquipmentSlot.MAINHAND, eatingFood.copy());
        eatLastRemaining = 99;
        getNavigation().stop();
        startUsingItem(InteractionHand.MAIN_HAND);
        eating = true;
        eatCooldown = 20 * 6;
        say(AshaLine.EAT_SELF, 20 * 20, 0.8);
    }

    // Corta la comida si estaba comiendo (la comida vuelve a la bolsa y el arma a la mano)
    private void cancelEating() {
        if (eating && !level().isClientSide) {
            stopUsingItem();
            finishEating();
        }
    }

    // Cada tick mientras come: se interrumpe si la atacan o hay combate; cuando acaba el uso del objeto, se cura
    private void tickEating() {
        if ((getTarget() != null && survival == Survival.OK && !eatingInCombat) || dismissing || !isAlive()) {
            stopUsingItem();
            finishEating();
        } else if (!isUsingItem()) {
            finishEating();
        } else {
            eatLastRemaining = getUseItemRemainingTicks();
            if (eatingInCombat && tickCount % 10 == 0) {
                retreatWhileEating();
            }
        }
    }

    // Termina de comer (o se interrumpió): se devuelve el arma a la mano. Si Minecraft ya gastó la comida, se cura tantos
    // puntos como da el alimento; si no, la comida vuelve a la bolsa
    private void finishEating() {
        ItemStack inHand = getMainHandItem();
        // Las pociones (y otros objetos que no son comida) no se gastan solas en una mob: se sabe que se bebió entera porque
        // el uso llegó hasta el final (el efecto ya lo aplicó el propio objeto)
        boolean isFood = eatingFood.has(DataComponents.FOOD);
        boolean eaten = isFood ? (inHand.isEmpty() || !ItemStack.isSameItem(inHand, eatingFood)) : eatLastRemaining <= 2;
        setItemSlot(EquipmentSlot.MAINHAND, swappedMain);
        swappedMain = ItemStack.EMPTY;
        if (eaten) {
            FoodProperties food = eatingFood.get(DataComponents.FOOD);
            if (food != null) {
                // Los corazones solo si de verdad se cura (también come por gusto estando sentada con la vida llena)
                boolean wasHurt = getHealth() < getMaxHealth();
                heal(food.nutrition());
                if (wasHurt && level() instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight() * 0.7, getZ(), 3, 0.3, 0.3, 0.3, 0.0);
                }
            }
            // Lo que deja la comida (cuenco, botella...) va a la bolsa; si no cabe, al suelo
            ItemStack leftover;
            if (isFood) {
                leftover = !inHand.isEmpty() ? inHand : eatingFood.getCraftingRemainingItem();
            } else {
                leftover = eatingFood.getCraftingRemainingItem();
                if (leftover.isEmpty() && eatingFood.getItem() instanceof net.minecraft.world.item.PotionItem) {
                    leftover = new ItemStack(Items.GLASS_BOTTLE);
                }
            }
            if (!leftover.isEmpty() && !bag.addItem(leftover.copy()).isEmpty()) {
                spawnAtLocation(leftover.copy());
            }
        } else {
            ItemStack rest = bag.addItem(eatingFood.copy());
            if (!rest.isEmpty()) {
                spawnAtLocation(rest);
            }
        }
        eatingFood = ItemStack.EMPTY;
        eating = false;
        // Tras una comida de combate pelea unos segundos antes de poder volver a comer
        if (eatingInCombat) {
            eatingInCombat = false;
            combatEatReadyTick = tickCount + 20 * 4;
        }
    }

    // ---------------------------------------------------------------- comer (lo que le das tú)

    // Como a los lobos: con clic derecho se le da comida y se cura tanta vida como puntos de hambre da el alimento (un muslo = 1).
    // Rechaza la comida mala: la que tiene algún efecto dañino (carne podrida, ojo de araña, patata venenosa, pollo crudo...)
    private static boolean isBadFood(FoodProperties food) {
        for (FoodProperties.PossibleEffect possible : food.effects()) {
            if (possible.effect().getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                return true;
            }
        }
        return false;
    }

    // Devuelve true si la interacción se ha gastado en darle de comer (o rechazarlo) y no hay que abrir el inventario
    private boolean tryFeed(ServerPlayer player, ItemStack held) {
        FoodProperties food = held.get(DataComponents.FOOD);
        if (food == null || player.isShiftKeyDown() || getHealth() >= getMaxHealth()) {
            return false;
        }
        if (isBadFood(food)) {
            onFoodRejected(player, held);
            return true;
        }
        heal(food.nutrition());
        playSound(SoundEvents.GENERIC_EAT, 1.0f, 1.0f);
        ((ServerLevel) level()).sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight() * 0.7, getZ(), 5, 0.3, 0.3, 0.3, 0.0);
        ItemStack remainder = held.getCraftingRemainingItem();
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
            if (!remainder.isEmpty() && !player.getInventory().add(remainder)) {
                player.drop(remainder, false);
            }
        }
        onFed(held);
        return true;
    }

    // Se le ha ofrecido comida mala y la rechaza (más adelante: "Agh, no gracias")
    private void onFoodRejected(ServerPlayer player, ItemStack stack) {
        say(AshaLine.FOOD_REJECT, 20 * 3, 1.0);
    }

    // Acaba de comer algo que le has dado: si estaba débil, te lo agradece
    private void onFed(ItemStack stack) {
        ServerPlayer owner = getOwner();
        if (survival != Survival.OK && owner != null) {
            CompanionVoice.sayAsha(this, owner, AshaLine.FOOD_THANKS);
        }
        // Si estaba enfadada porque la golpeaste, la comida también ayuda a que lo olvide
        if (forgivePending && ownerHitCount > 0) {
            forgivePending = false;
            ownerHitCount = 0;
            sayLater(AshaLine.FORGIVE, 40);
        }
    }

    // Curación externa (la poción de vida de Cardiac, ver CardiacCompat): sube su vida con unos corazones
    public void receiveHealing(float amount) {
        heal(amount);
        if (level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight() * 0.7, getZ(), 4, 0.3, 0.3, 0.3, 0.0);
        }
    }

    // Ayuda a su dueño (cada medio segundo, además del aviso inmediato de assistOwner): ataca a quien le haya herido, a
    // quien él esté golpeando y a los hostiles que lo estén atacando cerca. Solo enemigos: los animales tranquilos no
    private void tickOwnerAssist() {
        ServerPlayer owner = getOwner();
        if (owner == null || owner.level() != level() || dismissing || isLost()) {
            return;
        }
        // Tu último golpe, por si el evento no llegó (algunos mods de combate no pasan por el daño normal)
        if (owner.tickCount - owner.getLastHurtMobTimestamp() < 10) {
            ownerAttackTick = tickCount;
        }
        LivingEntity current = getTarget();
        if (current != null && current.isAlive()) {
            return;
        }
        LivingEntity attacker = owner.getLastHurtByMob();
        if (attacker != null && owner.tickCount - owner.getLastHurtByMobTimestamp() < 100 && isHostileTarget(attacker, owner) && canAttack(attacker)) {
            setTarget(attacker);
            return;
        }
        LivingEntity victim = owner.getLastHurtMob();
        if (victim != null && owner.tickCount - owner.getLastHurtMobTimestamp() < 100 && isHostileTarget(victim, owner) && canAttack(victim)
                && (!(victim instanceof Creeper) || hasBow())) {
            setTarget(victim);
            return;
        }
        // Un hostil que te tenga en el punto de mira cerca de ti: lo ataca sin esperar a que te golpee
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Mob mob : level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(14.0, 6.0, 14.0))) {
            if (mob.getTarget() != owner || !isHostileTarget(mob, owner) || !canAttack(mob) || (mob instanceof Creeper && !hasBow())) {
                continue;
            }
            double distance = mob.distanceToSqr(owner);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = mob;
            }
        }
        if (best != null) {
            setTarget(best);
        }
    }

    // Teletransporte de emergencia: si su dueño se aleja muchísimo (y no viene corriendo a propósito)
    private void teleportNearOwner(ServerPlayer owner) {
        for (int i = 0; i < 12; i++) {
            BlockPos pos = owner.blockPosition().offset(random.nextInt(7) - 3, random.nextInt(3) - 1, random.nextInt(7) - 3);
            if (CompanionManager.standable((ServerLevel) level(), pos) && pos.distSqr(owner.blockPosition()) > 4) {
                moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, getYRot(), getXRot());
                getNavigation().stop();
                return;
            }
        }
    }

    // ---------------------------------------------------------------- interacción

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return handleInteraction(player, hand);
    }

    // Quién le hizo el último clic derecho y cuándo (ver handleInteraction)
    @Nullable
    private UUID lastInteractPlayer;
    private int lastInteractTick = -100;

    // Clic derecho sobre ella. Lo llama mobInteract y también InteractionEvents (con prioridad máxima), por si otro mod
    // del pack se interpone en el camino normal de Minecraft
    public InteractionResult handleInteraction(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        boolean isOwner = ownerId == null || player.getUUID().equals(ownerId);
        if (!level().isClientSide) {
            ComfysCompanions.LOGGER.info("Clic derecho sobre la compañera: jugador {}, dueño {}, perdida={}", player.getName().getString(), ownerId, isLost());
        }
        if (!isOwner) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide) {
            return InteractionResult.sidedSuccess(true);
        }
        // Un solo clic derecho llega DOS veces al servidor (el evento "interactuar en un punto" y el "interactuar"). Si
        // atendiéramos las dos, la primera le daría de comer (y la curaría) y la segunda, con Asha ya sin hambre, abriría el
        // inventario. Por eso el segundo aviso del mismo clic se da por atendido sin hacer nada
        if (player.getUUID().equals(lastInteractPlayer) && tickCount - lastInteractTick <= 2) {
            return InteractionResult.sidedSuccess(false);
        }
        lastInteractPlayer = player.getUUID();
        lastInteractTick = tickCount;
        if (player instanceof ServerPlayer serverPlayer) {
            if (ownerId == null) {
                // Una compañera del huevo de aparición, sin dueño: la adopta quien le haga clic
                ownerId = serverPlayer.getUUID();
                CompanionManager.adopt(this, serverPlayer);
            }
            if (isLost()) {
                // Perdida no se rescata con clic derecho: hay que decirle "Come on" (G) a unos 3 bloques
                return InteractionResult.sidedSuccess(false);
            } else if (!dismissing && tryFeed(serverPlayer, player.getItemInHand(hand))) {
                // Le has dado de comer (o ha rechazado la comida): no se abre el inventario
                return InteractionResult.sidedSuccess(false);
            } else if (!dismissing) {
                openMenuFor(serverPlayer);
            }
        }
        return InteractionResult.sidedSuccess(false);
    }

    // Abre su pantalla de equipo y bolsa (clic derecho o tecla V)
    public void openMenuFor(ServerPlayer player) {
        if (isLost() || dismissing || (ownerId != null && !ownerId.equals(player.getUUID()))) {
            return;
        }
        ComfysCompanions.LOGGER.info("{} abre el menú de su compañera", player.getName().getString());
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new CompanionMenu(id, inventory, this), getDisplayName()),
                buf -> buf.writeVarInt(getId()));
    }

    @Override
    public void die(DamageSource source) {
        // Su último grito (suena en el acto, aunque hable otra voz)
        if (!level().isClientSide && ownerId != null && !source.is(DamageTypes.GENERIC_KILL)) {
            say(AshaLine.DEATH);
        }
        // Si moría comiendo o talando, su arma volvería a la mano antes de soltar el equipo
        cancelEating();
        restoreSwordFromBow();
        abortChop();
        // Si moría sentada con las manos libres, el arma vuelve a la mano para soltarla con el resto del equipo
        restoreHands();
        // Si muere estando perdida, su fogata de señal se quita (la nueva Asha encenderá otra donde reaparezca)
        removeSignalFire();
        super.die(source);
        if (!level().isClientSide && ownerId != null) {
            CompanionManager.onCompanionDied(this);
        }
    }

    // ---------------------------------------------------------------- guardado

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        // Si se guarda a mitad de comida o de tala, se deja todo en su sitio (arma en la mano, comida en la bolsa)
        cancelEating();
        abortChop();
        restoreSwordFromBow();
        // Sentada con las manos libres: se guarda con sus objetos puestos (al cargar el mundo ya no está sentada)
        restoreHands();
        super.addAdditionalSaveData(tag);
        if (ownerId != null) {
            tag.putUUID("Owner", ownerId);
        }
        tag.putBoolean("Lost", isLost());
        if (signalFirePos != null) {
            CompoundTag signal = new CompoundTag();
            signal.putLong("Pos", signalFirePos.asLong());
            signal.put("FireOld", net.minecraft.nbt.NbtUtils.writeBlockState(signalFireOld != null ? signalFireOld : Blocks.AIR.defaultBlockState()));
            signal.put("HayOld", net.minecraft.nbt.NbtUtils.writeBlockState(signalHayOld != null ? signalHayOld : Blocks.DIRT.defaultBlockState()));
            tag.put("SignalFire", signal);
        }
        tag.put("Bag", bag.createTag(registryAccess()));
        tag.putLongArray("AlertedOres", alertedOres.stream().mapToLong(Long::longValue).toArray());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) {
            ownerId = tag.getUUID("Owner");
        }
        entityData.set(DATA_LOST, tag.getBoolean("Lost"));
        if (tag.contains("SignalFire", Tag.TAG_COMPOUND)) {
            CompoundTag signal = tag.getCompound("SignalFire");
            var blocks = level().holderLookup(Registries.BLOCK);
            signalFirePos = BlockPos.of(signal.getLong("Pos"));
            signalFireOld = net.minecraft.nbt.NbtUtils.readBlockState(blocks, signal.getCompound("FireOld"));
            signalHayOld = net.minecraft.nbt.NbtUtils.readBlockState(blocks, signal.getCompound("HayOld"));
        }
        if (tag.contains("Bag", Tag.TAG_LIST)) {
            bag.fromTag(tag.getList("Bag", Tag.TAG_COMPOUND), registryAccess());
        }
        alertedOres.clear();
        for (long ore : tag.getLongArray("AlertedOres")) {
            alertedOres.add(ore);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    // Sonidos de jugador
    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        if (source.is(DamageTypes.ON_FIRE)) {
            return SoundEvents.PLAYER_HURT_ON_FIRE;
        } else if (source.is(DamageTypes.DROWN)) {
            return SoundEvents.PLAYER_HURT_DROWN;
        } else if (source.is(DamageTypes.SWEET_BERRY_BUSH)) {
            return SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH;
        }
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }

    @Override
    public Component getName() {
        return hasCustomName() ? super.getName() : Component.translatable("entity.comfyscompanions.companion");
    }

    // ---------------------------------------------------------------- objetivos de movimiento

    // Seguir al dueño: se acerca si está a más de 7 bloques y se para a menos de 3.
    // Si el dueño se va muy lejos (40+) se teletransporta. Tras "Come on" viene corriendo desde donde esté
    // --- Seguir al dueño por un desnivel ---
    // Si te tiras a un hueco (una cueva, un pozo...), Asha te sigue saltando sin dudar siempre que le quede vida de sobra tras
    // la caída (se deja al menos 2 corazones). Si no, no salta: te dice que la llames (tecla G desde abajo, que la teletransporta)
    private static final float DROP_MIN_LEFT = 4.0f;
    private static final double DROP_MIN_HEIGHT = 4.0;
    private static final int DROP_NONE = 0;
    private static final int DROP_JUMP = 1;
    private static final int DROP_DANGER = 2;
    private int dropState = DROP_NONE;
    // Altura máxima que el buscador de caminos le deja bajar (0 = la normal de Minecraft)
    private int dropMaxFall;

    // Con vida suficiente, el pathfinding admite caídas más largas que las 3 de siempre
    @Override
    public int getMaxFallDistance() {
        return dropMaxFall > 0 ? dropMaxFall : super.getMaxFallDistance();
    }

    // Cada segundo: ¿está el dueño mucho más abajo, y podría ella bajar sin riesgo?
    private void tickDropWatch(ServerPlayer owner) {
        double below = getY() - owner.getY();
        double flat = Math.hypot(getX() - owner.getX(), getZ() - owner.getZ());
        if (below < DROP_MIN_HEIGHT || flat > 20.0 || isLost() || dismissing) {
            dropState = DROP_NONE;
            dropMaxFall = 0;
            return;
        }
        double safe = getAttributeValue(Attributes.SAFE_FALL_DISTANCE);
        double multiplier = Math.max(0.01, getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER));
        // Hasta dónde podría bajar quedándose con DROP_MIN_LEFT de vida
        int allowed = (int) Math.floor(safe + Math.max(0.0, getHealth() - DROP_MIN_LEFT) / multiplier);
        // La altura real que le falta hasta donde estás tú (un bloque más de margen por el salto del borde)
        if (below + 1.0 <= allowed) {
            dropState = DROP_JUMP;
            dropMaxFall = allowed;
            return;
        }
        dropMaxFall = 0;
        dropState = DROP_DANGER;
        // Tú ya estás abajo y ella se queda arriba: te avisa (no se repite en 2 minutos)
        say(AshaLine.FALL_DANGER, 20 * 120, 1.0);
    }

    private class FollowOwnerGoal extends Goal {
        private int recalc;

        FollowOwnerGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            ServerPlayer owner = getOwner();
            if (owner == null || isLost() || dismissing || isResting() || (straying && !rushing)
                    || owner.level() != level() || owner.isSpectator()) {
                return false;
            }
            double distance = distanceToSqr(owner);
            if (rushing && distance <= 9.0) {
                rushing = false;
                urgent = false;
                return false;
            }
            // Débil y con enemigos cerca: corre a refugiarse junto a su dueño
            // También te sigue si te has tirado a un hueco y ella puede bajar sin riesgo
            return rushing ? distance > 9.0 : (distance > 49.0 || (seekingCover && survival != Survival.OK && distance > 12.25)
                    || (dropState == DROP_JUMP && distance > 12.25));
        }

        @Override
        public boolean canContinueToUse() {
            ServerPlayer owner = getOwner();
            if (owner == null || isLost() || dismissing || isResting() || (straying && !rushing) || owner.level() != level()) {
                return false;
            }
            if (distanceToSqr(owner) <= 9.0) {
                rushing = false;
                urgent = false;
                return false;
            }
            return true;
        }

        @Override
        public void start() {
            recalc = 0;
        }

        @Override
        public void tick() {
            ServerPlayer owner = getOwner();
            if (owner == null) {
                return;
            }
            getLookControl().setLookAt(owner, 10.0f, getMaxHeadXRot());
            setParkourAim(owner.position());
            if (rushing) {
                rushTicks++;
            }
            // Está saltando de nenúfar en nenúfar: no echa a andar (se tiraría al agua) hasta acabar la cadena de saltos
            if (tickCount < hopUntil) {
                return;
            }
            if (--recalc <= 0) {
                recalc = 10;
                double distanceSqr = distanceToSqr(owner);
                // Como los lobos: si está muy lejos y no llega, aparece a su lado sin más (no se desvanece: eso solo ocurre
                // cuando se pierde o cuando tú la mandas a irse y luego la llamas)
                boolean tooFar = rushing
                        ? (distanceSqr >= 64.0 * 64.0 && rushTicks > 40) || (distanceSqr >= 24.0 * 24.0 && rushTicks > 20 * 6)
                        : distanceSqr >= 40.0 * 40.0;
                // Si tú estás abajo y ella no aguantaría la caída, no se teletransporta sola: espera a que la llames con G
                // (entonces sí, rápido, junto a ti)
                if (dropState == DROP_DANGER) {
                    tooFar = rushing && rushTicks > 20;
                }
                if (tooFar) {
                    teleportNearOwner(owner);
                } else {
                    getNavigation().moveTo(owner, rushing ? (urgent ? RUN_SPEED : WALK_SPEED) : (seekingCover && survival != Survival.OK ? 1.5 : 1.2));
                }
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    // "Go away": camina en dirección contraria a su dueño mientras se desvanece
    private class DismissGoal extends Goal {
        DismissGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return dismissing;
        }

        @Override
        public boolean canContinueToUse() {
            return dismissing;
        }

        @Override
        public void tick() {
            if (!getNavigation().isDone()) {
                return;
            }
            ServerPlayer owner = getOwner();
            Vec3 from = owner != null ? owner.position() : position().add(random.nextGaussian(), 0, random.nextGaussian());
            Vec3 away = LandRandomPos.getPosAway(CompanionEntity.this, 16, 7, from);
            if (away != null) {
                getNavigation().moveTo(away.x, away.y, away.z, urgent ? RUN_SPEED : WALK_SPEED);
            }
        }
    }

    // Persigue a su objetivo y le pega con el arma cada 14 ticks (algo menos de un segundo). Si lleva un arco, a los
    // enemigos que no están pegados les dispara desde donde está. Tras un "Come on" no persigue: eso lo hace
    // tickOnTheMoveAttack mientras te sigue
    private class AttackGoal extends Goal {
        private int repath;

        AttackGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return target != null && target.isAlive() && !dismissing && !eating && !followFirst() && mayFight(target);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            setAggressive(true);
            repath = 0;
        }

        @Override
        public void stop() {
            setAggressive(false);
            getNavigation().stop();
            if (bowDraw > 0) {
                bowDraw = 0;
                bowTarget = null;
                stopUsingItem();
            }
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null) {
                return;
            }
            getLookControl().setLookAt(target, 30.0f, 30.0f);
            double distance = distanceTo(target);
            boolean sight = getSensing().hasLineOfSight(target);
            // Un enemigo en lo alto o levitando no se puede golpear: si tiene un arco (en la mano o en la bolsa), dispara
            boolean unreachable = outOfMeleeReach(target);
            if (unreachable) {
                bowNeededTick = tickCount;
            } else if (bowSwapped && bowDraw == 0 && distance < 6.0) {
                // Ha bajado hasta ella: vuelve a la espada
                restoreSwordFromBow();
            }
            boolean shootHigh = unreachable && sight && distance < 26.0 && (hasBow() || equipBowFromBag());
            if (shootHigh || (hasBow() && sight && distance > 5.0 && distance < 22.0)) {
                // Con arco no se acerca: se queda quieta y dispara cada par de segundos
                getNavigation().stop();
                tryStartBow(target, 25 + random.nextInt(20));
                return;
            }
            if (bowDraw > 0) {
                // El enemigo se acerca mientras tensaba el arco: lo suelta y pelea cuerpo a cuerpo
                bowDraw = 0;
                bowTarget = null;
                stopUsingItem();
            }
            if (--repath <= 0) {
                repath = 4 + random.nextInt(7);
                getNavigation().moveTo(target, 1.25);
            }
            setParkourAim(target.position());
            // Peleando como el jugador: desde media distancia entra con un golpe especial, o se acerca con un dash
            fighter.approach(target, distance, sight);
            if (attackCooldown <= 0 && inMeleeReach(target) && sight) {
                melee(target);
                stuckLogs = 0;
            } else if (fighter.striking() || fighter.guarding()) {
                stuckLogs = 0;
            } else if (distance < 3.0 && ++stuckLogs == 60 && stuckLogCount < 5) {
                // Lleva 3 segundos pegada al enemigo sin poder golpearlo: se anota por qué, para poder arreglarlo
                stuckLogCount++;
                ComfysCompanions.LOGGER.info("Asha no consigue golpear a {}: distancia {}, alcance {}, a la vista {}, espera {}",
                        target.getName().getString(), String.format("%.2f", distance), inMeleeReach(target), sight, attackCooldown);
                stuckLogs = 0;
            }
        }
    }

    // Va a por los objetos que le interesan (PICKUPS) si están cerca y su dueño también; los recoge pickUpNearbyItems al llegar
    private class CollectItemsGoal extends Goal {
        @Nullable
        private ItemEntity wanted;
        private int repath;

        CollectItemsGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!Config.ASHA_PICKS_UP_ITEMS.get() || isLost() || dismissing || isResting() || chop != Chop.NONE || hay != Hay.NONE
                    || climb != Climb.NONE || getTarget() != null || rushing || tickCount % 10 != 0) {
                return false;
            }
            ServerPlayer owner = getOwner();
            if (owner == null || owner.level() != level() || distanceToSqr(owner) > 24.0 * 24.0) {
                return false;
            }
            wanted = findWantedItem();
            return wanted != null;
        }

        @Override
        public boolean canContinueToUse() {
            return wanted != null && wanted.isAlive() && getTarget() == null && !dismissing && !rushing && !isResting()
                    && distanceToSqr(wanted) < (ITEM_SIGHT + 4) * (ITEM_SIGHT + 4)
                    && (isTorch(wanted.getItem()) ? wantsItem(wanted) : hasFreeSpaceFor(wanted.getItem()));
        }

        @Override
        public void start() {
            repath = 0;
        }

        @Override
        public void tick() {
            if (wanted == null) {
                return;
            }
            getLookControl().setLookAt(wanted, 30.0f, 30.0f);
            setParkourAim(wanted.position());
            if (--repath <= 0) {
                repath = 10;
                getNavigation().moveTo(wanted, 1.1);
            }
        }

        @Override
        public void stop() {
            wanted = null;
            getNavigation().stop();
        }

        @Nullable
        private ItemEntity findWantedItem() {
            ItemEntity best = null;
            for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(ITEM_SIGHT, 4.0, ITEM_SIGHT))) {
                if (!item.isAlive() || !wantsItem(item) || (!isTorch(item.getItem()) && !hasFreeSpaceFor(item.getItem()))) {
                    continue;
                }
                if (best == null || distanceToSqr(item) < distanceToSqr(best)) {
                    best = item;
                }
            }
            return best;
        }

        private boolean hasFreeSpaceFor(ItemStack stack) {
            return bag.canAddItem(stack);
        }
    }

    // Cuando se pierde a propósito: camina hasta un punto lejano (22-40 bloques de su dueño) y se queda allí
    // esperando a que la llames con G, o a que te acerques
    private class StrayGoal extends Goal {
        StrayGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return straying && strayTarget != null && !dismissing && !rushing && !isResting() && getTarget() == null;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void tick() {
            BlockPos target = strayTarget;
            if (target == null) {
                return;
            }
            if (distanceToSqr(target.getX() + 0.5, target.getY(), target.getZ() + 0.5) > 4.0) {
                if (getNavigation().isDone()) {
                    getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, WALK_SPEED);
                }
            } else {
                getNavigation().stop();
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }
}
