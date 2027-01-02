package com.comfyghoster.comfyscombat;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.dimension.DimensionType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

// Jinetes: zombis y esqueletos que salen montados en un caballo, atacan desde la silla si llevan arma, se bajan para pelear si van a mano
// limpia, y se suben a caballos libres para perseguirte. Además, nadie (ni el jugador ni las criaturas) pega a mano limpia montado en un
// animal.
//
// Compatibilidad con Icy's Better Horses: ese mod NO cambia el tipo "minecraft:horse"; tiene sus propias razas (otras entidades que heredan
// del caballo normal) y, en el primer tick de cada caballo normal del mundo, lo cambia por una de sus razas copiándole todo (silla, vida,
// datos) y vuelve a sentar a sus jinetes encima. Por eso aquí se crea un caballo normal: con Icy's instalado se convierte solo en una raza
// suya con el zombi o el esqueleto encima, y sin él se queda como caballo normal. No hace falta depender de Icy's (solo se le pregunta, si
// está, si un caballo tiene dueño).
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Riders {
    // Marca (en los datos guardados del caballo) de los caballos que trajo un jinete: si se quedan solos y lejos de los jugadores, se van
    static final String WILD_MOUNT = "comfyscombat_wild_mount";
    private static final String IDLE_TICKS = "comfyscombat_mount_idle";
    private static final ResourceLocation CHARGE = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "rider_charge");

    // A qué distancia (en horizontal, del centro del jinete al del objetivo) se baja del caballo el que va a mano limpia
    static final double DISMOUNT_DISTANCE = 4.0;
    // Tiempo tras bajarse en el que no vuelve a subir (para que no suba y baje sin parar)
    static final int REMOUNT_COOLDOWN = 80;

    // Quién va a por cada caballo (para que no se suban dos a la vez) y cuándo se bajó cada uno
    private static final Map<AbstractHorse, Claim> CLAIMS = new WeakHashMap<>();
    private static final Map<Mob, Integer> DISMOUNTED_AT = new WeakHashMap<>();
    // A quién ya se le avisó de que montado no se pega a mano limpia (una vez por sesión)
    private static final Set<UUID> WARNED = new HashSet<>();

    static void clear() {
        WARNED.clear();
    }

    // Solo para las pruebas: {salieron montados, golpes desde la silla, golpes a mano limpia anulados, bajadas, subidas}
    public static final int[] STATS = new int[5];

    private record Claim(Mob mob, long until) {
    }

    private Riders() {
    }

    // ---- Quién puede ser jinete

    // Zombis (también husks y aldeanos zombi; no los ahogados ni los piglins zombificados) y esqueletos (también los de hielo y los del
    // pantano; no los wither)
    public static boolean isRiderMob(Entity entity) {
        return (entity instanceof Zombie && !(entity instanceof ZombifiedPiglin) && !(entity instanceof Drowned))
                || (entity instanceof AbstractSkeleton && !(entity instanceof WitherSkeleton));
    }

    // ¿Va montado en un animal (caballo, burro, cerdo, camello, lagarto...)? Las barcas y las vagonetas no cuentan
    // (un zombi subido a la cabeza de un JUGADOR, el agarre de Comfy's Scary Monsters, no es un jinete: ni se baja solo ni pierde sus mordiscos)
    public static boolean onLivingMount(Entity entity) {
        return entity.getVehicle() instanceof LivingEntity vehicle && !(vehicle instanceof Player);
    }

    // ¿Lleva las manos vacías o algo que no es un arma (un bloque, comida, un arco para pegar...)? Arma = espada, hacha u otro objeto con
    // daño de ataque propio (pico, tridente, maza...)
    public static boolean bareHanded(LivingEntity entity) {
        ItemStack stack = entity.getMainHandItem();
        if (stack.isEmpty()) {
            return true;
        }
        if (Swords.isSword(stack) || Swords.isAxe(stack) || Swords.canSpin(stack)) {
            return false;
        }
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
            if (entry.attribute().value() == Attributes.ATTACK_DAMAGE.value()) {
                return false;
            }
        }
        return true;
    }

    // Con arco o ballesta: dispara desde el caballo (como siempre) y no necesita bajarse
    static boolean ranged(Mob mob) {
        return mob.getMainHandItem().getItem() instanceof ProjectileWeaponItem;
    }

    // ¿Este golpe a mano limpia montado no vale?
    public static boolean blocksBareHands(LivingEntity entity) {
        return Config.NO_BARE_HANDS_MOUNTED.get() && onLivingMount(entity) && bareHanded(entity);
    }

    // ¿Tiene que bajarse para pelear? (a mano limpia, o con arma si está apagado el ataque desde la silla)
    static boolean mustFightOnFoot(Mob mob) {
        if (ranged(mob)) {
            return false;
        }
        return (Config.NO_BARE_HANDS_MOUNTED.get() && bareHanded(mob)) || !Config.MOUNTED_MOB_ATTACK.get();
    }

    // Lo que alcanza de más un jinete con espada desde la silla (la mitad del ancho de su montura)
    public static double saddleReach(Mob mob) {
        return mob.getVehicle() instanceof LivingEntity vehicle ? vehicle.getBbWidth() * 0.5 : 0.0;
    }

    // ---- Caballos libres

    static boolean canRemount(Mob mob) {
        Integer at = DISMOUNTED_AT.get(mob);
        return at == null || mob.tickCount - at >= REMOUNT_COOLDOWN || mob.tickCount < at;
    }

    // ¿Tiene dueño jugador? (domado en Minecraft normal, o con dueño en Icy's Better Horses)
    static boolean ownedByPlayer(AbstractHorse horse) {
        return horse.isTamed() || horse.getOwnerUUID() != null || IcyCompat.owned(horse);
    }

    // ¿Este caballo está libre para que lo monte este jinete? (ensillado, sin nadie encima, adulto, sin cuerda, y sin dueño salvo que se
    // permita robarlos; y que no vaya otro a por él)
    static boolean isFree(AbstractHorse horse, Mob mob) {
        if (!horse.isAlive() || !horse.isSaddled() || horse.isVehicle() || horse.isBaby() || horse.isLeashed() || horse.isInWater()) {
            return false;
        }
        if (!Config.MOBS_STEAL_TAMED_HORSES.get() && ownedByPlayer(horse)) {
            return false;
        }
        Claim claim = CLAIMS.get(horse);
        return claim == null || claim.mob() == mob || !claim.mob().isAlive() || horse.level().getGameTime() > claim.until();
    }

    static AbstractHorse findFreeHorse(Mob mob, double radius) {
        AbstractHorse best = null;
        double bestDistance = Double.MAX_VALUE;
        for (AbstractHorse horse : mob.level().getEntitiesOfClass(AbstractHorse.class, mob.getBoundingBox().inflate(radius, 4.0, radius))) {
            if (!isFree(horse, mob)) {
                continue;
            }
            double distance = mob.distanceToSqr(horse);
            if (distance < bestDistance && distance <= radius * radius) {
                best = horse;
                bestDistance = distance;
            }
        }
        return best;
    }

    static void claim(AbstractHorse horse, Mob mob, int ticks) {
        CLAIMS.put(horse, new Claim(mob, horse.level().getGameTime() + ticks));
    }

    static void release(AbstractHorse horse, Mob mob) {
        Claim claim = CLAIMS.get(horse);
        if (claim != null && claim.mob() == mob) {
            CLAIMS.remove(horse);
        }
    }

    static void noteMounted(Mob mob, AbstractHorse horse) {
        STATS[4]++;
        release(horse, mob);
        horse.getPersistentData().putInt(IDLE_TICKS, 0);
        mob.level().playSound(null, horse.blockPosition(), SoundEvents.HORSE_SADDLE, SoundSource.HOSTILE, 0.6f, 0.9f);
        ComfysCombat.LOGGER.debug("[Riders] {} mounted {}", mob, horse);
    }

    // ---- Aparición montada

    // Crea un caballo normal ensillado (color, marcas, vida, velocidad y salto al azar, como uno salvaje) bajo el jinete y lo añade al mundo.
    // Con Icy's Better Horses, en su primer tick se convierte en una de sus razas, con el jinete encima
    public static Horse mount(Mob rider, ServerLevel level, MobSpawnType reason) {
        Horse horse = EntityType.HORSE.create(level);
        if (horse == null) {
            return null;
        }
        horse.moveTo(rider.getX(), rider.getY(), rider.getZ(), rider.getYRot(), 0.0f);
        if (!level.noCollision(horse)) {
            return null;
        }
        horse.finalizeSpawn(level, level.getCurrentDifficultyAt(horse.blockPosition()), reason, null);
        horse.equipSaddle(new ItemStack(Items.SADDLE), null);
        horse.getPersistentData().putBoolean(WILD_MOUNT, true);
        rider.startRiding(horse, true);
        level.addFreshEntity(horse);
        STATS[0]++;
        return horse;
    }

    // Al aparecer de forma natural (al final, después de que otros mods hayan decidido si cancelan la aparición)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        Mob mob = event.getEntity();
        if (event.isSpawnCancelled() || event.getSpawnType() != MobSpawnType.NATURAL || !isRiderMob(mob) || mob.isBaby()
                || mob.isPassenger() || mob.isVehicle()) {
            return;
        }
        double chance = Config.MOUNTED_SPAWN_CHANCE.get();
        if (chance <= 0.0 || mob.getRandom().nextDouble() >= chance) {
            return;
        }
        // Los zombis deciden si son bebés DESPUÉS de este evento: se le dice de antemano que sale adulto y sin gallina (y si ya venía
        // decidido que es bebé, no monta)
        if (mob instanceof Zombie) {
            if (event.getSpawnData() instanceof Zombie.ZombieGroupData data) {
                if (data.isBaby) {
                    return;
                }
            } else if (event.getSpawnData() == null) {
                event.setSpawnData(new Zombie.ZombieGroupData(false, false));
            } else {
                return;
            }
        }
        ServerLevel level = event.getLevel().getLevel();
        // Solo en dimensiones como el mundo normal (ni el Nether ni el End) y a cielo abierto (no en cuevas)
        DimensionType dimension = level.dimensionType();
        if (dimension.hasCeiling() || !dimension.natural() || !level.canSeeSky(BlockPos.containing(event.getX(), event.getY() + 1.0, event.getZ()))) {
            return;
        }
        Horse horse = mount(mob, level, MobSpawnType.JOCKEY);
        if (horse != null) {
            ComfysCombat.LOGGER.debug("[Riders] {} spawned riding a horse at {}", mob, horse.blockPosition());
        }
    }

    // ---- Un jinete, un caballo

    // El enemigo va SIEMPRE delante, llevando las riendas, y solo. Minecraft pone al jugador en el primer asiento aunque ya vaya alguien (y Icy's Better
    // Horses tiene dos): al subirte al caballo de un zombi, él pasaba al de atrás y te pegaba desde ahí. Ahora, para quedarte con el caballo, primero
    // hay que derribar a su jinete; y ninguno se sube detrás de nadie
    @SubscribeEvent
    static void onMount(EntityMountEvent event) {
        if (!event.isMounting() || event.getLevel().isClientSide() || !(event.getEntityBeingMounted() instanceof LivingEntity mount) || mount instanceof Player) {
            return;
        }
        Entity rider = event.getEntityMounting();
        if (rider instanceof Player player) {
            if (mount.getFirstPassenger() instanceof Mob mob && isRiderMob(mob)) {
                event.setCanceled(true);
                player.displayClientMessage(Component.translatable("comfyscombat.mounted.taken"), true);
            }
        } else if (isRiderMob(rider) && mount.isVehicle()) {
            event.setCanceled(true);
        }
    }

    // ---- Cerebro de los jinetes

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Mob mob && isRiderMob(mob)) {
            mob.goalSelector.addGoal(0, new MountHorseGoal(mob));
        }
    }

    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (entity instanceof AbstractHorse horse) {
            if (horse.tickCount % 10 == 0) {
                horseTick(horse);
            }
        } else if (entity instanceof Mob mob && mob.isPassenger() && isRiderMob(mob)) {
            riderTick(mob);
        }
    }

    // El jinete que no puede pegar desde la silla se acerca a caballo y, a pocos bloques, se baja y sigue a pie
    private static void riderTick(Mob mob) {
        if (!onLivingMount(mob) || !(mob.getVehicle() instanceof LivingEntity vehicle)) {
            return;
        }
        // (detrás de otro: de una partida guardada antes de onMount, o puesto ahí por otro mod)
        if (vehicle.getFirstPassenger() != mob) {
            mob.stopRiding();
            DISMOUNTED_AT.put(mob, mob.tickCount);
            return;
        }
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || !mustFightOnFoot(mob)) {
            return;
        }
        double dx = target.getX() - mob.getX();
        double dz = target.getZ() - mob.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal > DISMOUNT_DISTANCE + vehicle.getBbWidth() * 0.5 || Math.abs(target.getY() - vehicle.getY()) > 3.0) {
            return;
        }
        mob.stopRiding();
        DISMOUNTED_AT.put(mob, mob.tickCount);
        // Salta de la silla hacia su objetivo
        if (horizontal > 1.0E-3) {
            mob.setDeltaMovement(dx / horizontal * 0.22, 0.22, dz / horizontal * 0.22);
            mob.hurtMarked = true;
        }
        if (vehicle instanceof Mob mount) {
            mount.getNavigation().stop();
        }
        if (vehicle instanceof AbstractHorse horse) {
            horse.getPersistentData().putInt(IDLE_TICKS, 0);
        }
        STATS[3]++;
        mob.level().playSound(null, mob.blockPosition(), SoundEvents.HORSE_SADDLE, SoundSource.HOSTILE, 0.5f, 1.2f);
        ComfysCombat.LOGGER.debug("[Riders] {} got off to fight {}", mob, target);
    }

    private static void horseTick(AbstractHorse horse) {
        // A galope: el caballo de un jinete que persigue a alguien va algo más rápido (su propia velocidad, más un 30 %)
        AttributeInstance speed = horse.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            boolean charging = horse.getControllingPassenger() instanceof Mob rider && isRiderMob(rider) && rider.getTarget() != null;
            if (charging && speed.getModifier(CHARGE) == null) {
                speed.addTransientModifier(new AttributeModifier(CHARGE, 0.3, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            } else if (!charging && speed.getModifier(CHARGE) != null) {
                speed.removeModifier(CHARGE);
            }
        }
        // Los caballos que trajo un jinete: si el jugador lo doma o lo ata, se queda para siempre; si se queda solo, sin nadie encima y sin
        // jugadores cerca un minuto, se va (si no, el mundo se llenaría de caballos ensillados cuando los zombis desaparecen)
        CompoundTag data = horse.getPersistentData();
        if (!data.getBoolean(WILD_MOUNT)) {
            return;
        }
        if (ownedByPlayer(horse) || horse.isLeashed() || horse.hasCustomName()) {
            data.remove(WILD_MOUNT);
            data.remove(IDLE_TICKS);
            return;
        }
        if (horse.isVehicle() || horse.level().getNearestPlayer(horse, 48.0) != null) {
            data.putInt(IDLE_TICKS, 0);
            return;
        }
        int idle = data.getInt(IDLE_TICKS) + 10;
        data.putInt(IDLE_TICKS, idle);
        if (idle >= 1200) {
            horse.discard();
        }
    }

    // ---- Nada de mano limpia montado

    // El jugador: el ataque normal a un ser vivo no sale (aviso discreto en la barra de acción, una vez)
    @SubscribeEvent
    static void onAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (event.getTarget() instanceof LivingEntity && blocksBareHands(player)) {
            event.setCanceled(true);
            STATS[2]++;
            if (player instanceof ServerPlayer serverPlayer && WARNED.add(serverPlayer.getUUID())) {
                serverPlayer.displayClientMessage(Component.translatable("comfyscombat.mounted.no_bare_hands"), true);
            }
        }
    }

    // Cualquier golpe cuerpo a cuerpo a mano limpia desde una montura (los combos a puño de este mod, el ataque normal de las criaturas...)
    // no hace nada. Y se cuentan los golpes con arma desde la silla (para las pruebas)
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof LivingEntity attacker) || source.getDirectEntity() != attacker || !onLivingMount(attacker)) {
            return;
        }
        if (!source.is(DamageTypes.PLAYER_ATTACK) && !source.is(DamageTypes.MOB_ATTACK) && !source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)) {
            return;
        }
        if (blocksBareHands(attacker)) {
            event.setCanceled(true);
            STATS[2]++;
        } else if (attacker instanceof Mob) {
            STATS[1]++;
        }
    }

    // Solo para las pruebas: monta una criatura en un caballo nuevo ensillado
    public static Horse devMount(Mob rider) {
        return rider.level() instanceof ServerLevel level ? mount(rider, level, MobSpawnType.JOCKEY) : null;
    }

    // ---- Icy's Better Horses (opcional, sin depender de él): ¿el caballo tiene dueño en su sistema de propiedad?
    static final class IcyCompat {
        private static boolean tried;
        private static Method of;
        private static Method isOwned;

        private IcyCompat() {
        }

        static boolean owned(AbstractHorse horse) {
            if (!ModList.get().isLoaded("icys_better_horses")) {
                return false;
            }
            try {
                if (!tried) {
                    tried = true;
                    Class<?> data = Class.forName("icy.betterhorses.net.IHorseData");
                    of = data.getMethod("of", AbstractHorse.class);
                    isOwned = data.getMethod("bh_isOwned");
                }
                if (of == null || isOwned == null) {
                    return false;
                }
                Object data = of.invoke(null, horse);
                return data != null && Boolean.TRUE.equals(isOwned.invoke(data));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                ComfysCombat.LOGGER.warn("[Riders] Could not ask Icy's Better Horses about horse owners: {}", e.toString());
                of = null;
                isOwned = null;
                return false;
            }
        }
    }
}
