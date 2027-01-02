package com.comfyghoster.comfyscombat.duel;

import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.ClashSlide;
import com.comfyghoster.comfyscombat.Crowd;
import com.comfyghoster.comfyscombat.DuelFxPayload;
import com.comfyghoster.comfyscombat.CombatFx;
import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.ModEffects;
import com.comfyghoster.comfyscombat.ServerFists;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.TanglePayload;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El duelo con los mobs (de momento, los zombis): luchan como el jugador (golpes y combos de Strike, con puños o con espada), se cubren, paran,
// esquivan y contraatacan; las espadas que chocan se repelen; y cuando los dos se acertan puede empezar una secuencia de golpes seguidos
// (estilo Dragon Ball) en la que hay que dar muchos clics para ganar. Aquí está el estado de cada mob, los eventos del servidor y la secuencia;
// el cerebro del zombi está en ZombieDuelGoal
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Duel {
    static final int IDLE = 0;
    static final int STRIKE = 1;
    static final int GUARD = 2;
    static final int DODGE = 3;
    // El salto del zombi encima del jugador (ver ZombieDuelGoal)
    static final int POUNCE = 4;

    // Lo que hace un mob en este momento
    static final class State {
        int mode = IDLE;
        int combo = -1;
        int step;
        int stepStart;
        int nextImpact;
        int impactDue = -1000;
        boolean stepConnected;
        int guardStart;
        int guardUntil;
        int iframesUntil = -1000;
        int dodgeUntil;
        int staggerUntil;
        int guardCooldown;
        int dodgeCooldown;
        int attackCooldown = 20;
        // El combo ya elegido y avisado (el destello del parry) empieza en este tick; 0 = ninguno
        int windupUntil;
        int reactUntil;
        boolean counter;
        float poise = Config.MOB_GUARD_POISE.get().floatValue();
        float timeScale = 1.0f;
        int lastMobHit = -1000;
        int lastPlayerHit = -1000;
        int tangleCooldownUntil;
        // Golpes seguidos: los del zombi al jugador y los del jugador al zombi (para agarres y soltarse)
        int mobChain;
        int mobChainAt = -1000;
        int playerChain;
        int playerChainAt = -1000;
        // Táctica de manada (ver Tactics): qué papel tiene ahora, hasta cuándo, hacia qué lado rodea y a qué distancia, adónde se aleja
        int role = -1;
        int roleUntil;
        int circleDir = 1;
        double ring = 5.0;
        Vec3 retreatPos;
        int threatCheckAt;
        int retreatCooldownUntil;
        int pounceCooldownUntil;
        int pounceRoll;
        int pounceStart;
        int pounceUntil;
        boolean pounceHit;
    }

    private static final Map<Mob, State> STATES = new WeakHashMap<>();
    // Solo para las pruebas: cuántas veces ha pasado cada cosa {golpes, esquives, guardias, paradas, bloqueos, choques, secuencias, clics}
    public static final int[] STATS = new int[8];

    private Duel() {
    }

    static State state(Mob mob) {
        return STATES.computeIfAbsent(mob, k -> new State());
    }

    static int now(Entity entity) {
        return (int) entity.level().getGameTime();
    }

    // ¿Este zombi pelea como un duelista? (adultos, no los piglins zombificados ni los aldeanos zombi; el porcentaje sale de su identidad)
    public static boolean isDuelist(Zombie zombie) {
        return Config.MOB_DUEL.get() && !zombie.isBaby() && !(zombie instanceof ZombifiedPiglin) && !(zombie instanceof ZombieVillager)
                && Math.floorMod(zombie.getUUID().hashCode(), 100) < Config.MOB_DUEL_PERCENT.get();
    }

    // ---- Para la esgrima (Fencing, BladeLock, Openings)

    // ¿Está metido en la secuencia de golpes seguidos (el forcejeo de clics de los zombis)?
    public static boolean isTangled(LivingEntity entity) {
        return playerInTangle(entity) || (entity instanceof Mob mob && inTangle(mob));
    }

    // ¿Está golpeando o esquivando ahora? (su hoja no está para parar)
    public static boolean isCommitted(Mob mob) {
        State st = STATES.get(mob);
        return st != null && (st.mode == STRIKE || st.mode == DODGE || st.mode == POUNCE);
    }

    // En cuántos ticks llega su próximo impacto (-1 si no está golpeando)
    public static int impactIn(Mob mob) {
        State st = STATES.get(mob);
        if (st == null || st.mode != STRIKE) {
            return -1;
        }
        return st.impactDue - now(mob);
    }

    // Queda abierto: pierde su turno de ataque y de guardia ese rato (y se le ve tambaleándose: la animación la pone FencingClient)
    public static void openUp(Mob mob, int ticks) {
        if (STATES.containsKey(mob)) {
            stagger(mob, ticks);
        }
    }

    static boolean hasSword(LivingEntity entity) {
        return Fists.kindOf(entity.getMainHandItem()) == Strike.Kind.SWORD;
    }

    // ---- Eventos

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Zombie zombie && !(zombie instanceof ZombifiedPiglin)
                && !(zombie instanceof ZombieVillager)) {
            zombie.goalSelector.addGoal(1, new ZombieDuelGoal(zombie));
            if (ZombieFeedGoal.eats(zombie)) {
                zombie.goalSelector.addGoal(0, new ZombieFeedGoal(zombie));
            }
            // Los corredores van a la velocidad del jugador corriendo (con los brazos al frente, como siempre)
            if (isRunner(zombie)) {
                net.minecraft.world.entity.ai.attributes.AttributeInstance speed = zombie.getAttribute(Attributes.MOVEMENT_SPEED);
                net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "runner");
                if (speed != null && speed.getModifier(id) == null) {
                    speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, 0.4,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
                }
            }
        }
    }

    // Algunos zombis salen con espada (sobre todo de piedra)
    @SubscribeEvent
    static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (!(event.getEntity() instanceof Zombie zombie) || zombie instanceof ZombifiedPiglin || zombie instanceof ZombieVillager || zombie.isBaby()
                || !zombie.getMainHandItem().isEmpty() || !Config.MOB_DUEL.get()) {
            return;
        }
        if (zombie.getRandom().nextDouble() >= Config.MOB_SWORD_CHANCE.get()) {
            return;
        }
        double roll = zombie.getRandom().nextDouble();
        ItemStack sword = new ItemStack(roll < 0.68 ? Items.STONE_SWORD : roll < 0.86 ? Items.IRON_SWORD : Items.WOODEN_SWORD);
        zombie.setItemSlot(EquipmentSlot.MAINHAND, sword);
        zombie.setDropChance(EquipmentSlot.MAINHAND, 0.085f);
    }

    // Lo que recibe un zombi duelista: esquive, choque de espadas, guardia y parada
    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        // El jugador metido en la secuencia de golpes seguidos no recibe daño de fuera
        if (event.getEntity() instanceof ServerPlayer victim && TANGLES.containsKey(victim) && !ending
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getEntity() instanceof Zombie zombie) || !STATES.containsKey(zombie)) {
            return;
        }
        // Lanzado por los aires (AirCombo): indefenso, ni esquiva ni se cubre
        if (com.comfyghoster.comfyscombat.AirCombo.helpless(zombie)) {
            State flying = state(zombie);
            flying.mode = IDLE;
            flying.iframesUntil = 0;
            return;
        }
        Entity attacker = source.getEntity();
        if (attacker == null || source.getDirectEntity() != attacker || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        State st = state(zombie);
        int now = now(zombie);
        ServerLevel level = (ServerLevel) zombie.level();
        // Esquivando: no le llega
        if (now <= st.iframesUntil) {
            event.setCanceled(true);
            STATS[1]++;
            st.counter = true;
            level.sendParticles(ParticleTypes.CLOUD, zombie.getX(), zombie.getY() + 0.2, zombie.getZ(), 8, 0.3, 0.05, 0.3, 0.03);
            return;
        }
        // Dos golpes que llegan a la vez (espada contra espada): CHOCAN. Con margen (clashWindowTicks) para que pase a menudo
        if (st.mode == STRIKE && attacker instanceof ServerPlayer player && hasSword(zombie) && hasSword(player)
                && Math.abs(now - st.impactDue) <= Config.CLASH_WINDOW_TICKS.get()
                && zombie.getRandom().nextDouble() < Config.SWORD_CLASH_CHANCE.get()) {
            event.setCanceled(true);
            clash(zombie, player);
            return;
        }
        // En guardia: la parada perfecta repele al atacante; si no, bloquea y gasta equilibrio
        if (st.mode == GUARD && facing(zombie, attacker)) {
            // (a mano limpia contra un filo, le entra un poco del daño, igual que al jugador)
            com.comfyghoster.comfyscombat.ServerGuard.stopMob(event, zombie, now - st.guardStart <= 6);
            // A veces el golpe contra la guardia se convierte en un choque (las dos guardias se rompen y se separan)
            if (attacker instanceof ServerPlayer clashing && hasSword(zombie) && hasSword(clashing) && now - st.guardStart > 6
                    && zombie.getRandom().nextDouble() < Config.GUARD_CLASH_CHANCE.get()) {
                clash(zombie, clashing);
                return;
            }
            Vec3 chest = zombie.position().add(0.0, zombie.getBbHeight() * 0.7, 0.0);
            float attack = (float) com.comfyghoster.comfyscombat.Fencing.attackDamage(attacker, 2.0);
            if (now - st.guardStart <= 6) {
                STATS[3]++;
                // Parada perfecta: el atacante sale rechazado y aturdido un instante, y el zombi contraataca
                st.mode = IDLE;
                st.counter = true;
                CombatFx.parry(level, chest, attacker, zombie, Fists.kindOf(zombie.getMainHandItem()) == Strike.Kind.SWORD);
                if (attacker instanceof ServerPlayer player) {
                    player.knockback(0.45f, zombie.getX() - player.getX(), zombie.getZ() - player.getZ());
                    player.hurtMarked = true;
                    // (y te deja abierto un instante: su contraataque entra con algo más de daño)
                    com.comfyghoster.comfyscombat.Openings.open(player, zombie, 14, 1.3f, com.comfyghoster.comfyscombat.Openings.PARRY);
                    PacketDistributor.sendToPlayer(player, new DuelFxPayload(DuelFxPayload.PARRY, zombie.getId(), 0, 0, 2,
                            (float) chest.x, (float) chest.y, (float) chest.z));
                }
            } else {
                STATS[4]++;
                float guardPower = Math.max(2.0f, (float) zombie.getAttributeValue(Attributes.ATTACK_DAMAGE));
                st.poise -= Math.max(0.4f, Math.min(2.0f, attack / guardPower));
                CombatFx.block(level, chest, attacker, zombie, Fists.kindOf(zombie.getMainHandItem()) == Strike.Kind.SWORD);
                if (st.poise <= 0.0f) {
                    // Pegar mucho o con una espada mucho más fuerte rompe la guardia: se queda aturdido
                    st.poise = Config.MOB_GUARD_POISE.get().floatValue();
                    stagger(zombie, 30);
                    CombatFx.guardBreak(level, chest, attacker, zombie, Fists.kindOf(zombie.getMainHandItem()) == Strike.Kind.SWORD);
                }
            }
            return;
        }
        // Recibe el golpe: se interrumpe lo que hacía a veces, y se apunta por si empieza la secuencia de golpes seguidos
        if (st.mode == STRIKE && zombie.getRandom().nextFloat() < 0.35f) {
            st.mode = IDLE;
            st.attackCooldown = 25;
        }
        if (attacker instanceof ServerPlayer player) {
            st.lastPlayerHit = now;
            // Golpes seguidos del jugador: a partir del tercero, el zombi puede soltarse de golpe y empujarlo con las dos palmas
            st.playerChain = now - st.playerChainAt <= 30 ? st.playerChain + 1 : 1;
            st.playerChainAt = now;
            if (st.playerChain >= 3 && !TANGLES.containsKey(player) && zombie.getRandom().nextDouble() < Config.MOB_BREAKFREE_CHANCE.get()) {
                st.playerChain = 0;
                shove(zombie, player, st);
                return;
            }
            maybeTangle(zombie, player, st, now);
        }
    }

    // El zombi se zafa de los golpes y aparta al jugador con un empujón de las dos palmas
    private static void shove(Zombie zombie, ServerPlayer player, State st) {
        ServerLevel level = (ServerLevel) zombie.level();
        st.mode = IDLE;
        st.attackCooldown = 12;
        st.counter = false;
        pose(zombie, Strike.DOUBLE_PALM.ordinal(), Strike.DOUBLE_PALM.length);
        player.knockback(1.1f, zombie.getX() - player.getX(), zombie.getZ() - player.getZ());
        player.hurtMarked = true;
        ServerFists.cancelPending(player);
        sparks(level, zombie.position().add(0.0, 1.3, 0.0), 12);
        level.playSound(null, zombie.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.HOSTILE, 1.0f, 0.8f);
    }

    static boolean playerInTangle(LivingEntity entity) {
        return entity instanceof ServerPlayer player && TANGLES.containsKey(player);
    }

    // Pruebas (DevMountTest): un zombi cubriéndose desde hace "age" ticks
    public static void devGuard(Zombie zombie, int age) {
        State st = state(zombie);
        st.mode = GUARD;
        st.iframesUntil = 0;
        st.poise = 100.0f;
        st.guardStart = now(zombie) - age;
    }

    // ---- Utilidades

    static boolean facing(LivingEntity defender, Entity attacker) {
        Vec3 to = new Vec3(attacker.getX() - defender.getX(), 0.0, attacker.getZ() - defender.getZ());
        if (to.lengthSqr() < 1.0E-4) {
            return true;
        }
        Vec3 look = defender.getLookAngle();
        return to.normalize().dot(new Vec3(look.x, 0.0, look.z).normalize()) > 0.2;
    }

    static void sparks(ServerLevel level, Vec3 at, int count) {
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, count, 0.25, 0.25, 0.25, 0.4);
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, count / 2, 0.2, 0.2, 0.2, 0.3);
    }

static void pose(Mob mob, int kind, int ticks) {
    pose(mob, kind, ticks, 100);
}

// speed = la velocidad de la animación en % (100 = normal): los zombis rápidos y lentos
static void pose(Mob mob, int kind, int ticks, int speed) {
    PacketDistributor.sendToPlayersTrackingEntity(mob, new DuelFxPayload(DuelFxPayload.POSE, mob.getId(), kind, ticks, speed, 0, 0, 0));
}

// ---- Variedad de zombis (sale de su identidad: siempre es el mismo)
enum Attack { NORMAL, QUICK, HEAVY }

static Attack attackTrait(Zombie zombie) {
    if (!Config.MOB_VARIETY.get()) {
        return Attack.NORMAL;
    }
    int h = Math.floorMod(zombie.getUUID().hashCode() / 100, 100);
    return h < 25 ? Attack.QUICK : h < 50 ? Attack.HEAVY : Attack.NORMAL;
}

static boolean isRunner(Zombie zombie) {
    return Config.MOB_VARIETY.get() && !zombie.isBaby() && Math.floorMod(zombie.getUUID().hashCode() / 7, 100) < 25;
}

// Cuánto dura todo golpe (1 = normal; más = más lento)
static float timeScale(Attack attack) {
    return switch (attack) {
        case QUICK -> 0.7f;
        case HEAVY -> 1.6f;
        default -> 1.0f;
    };
}

    static void stagger(Mob mob, int ticks) {
        // Antes lo dejaba aturdido (quieto) y, si era largo, de rodillas. Ahora NADA inmoviliza: solo pierde su turno de ataque y de
        // guardia ese rato (puede moverse y retroceder)
        State st = state(mob);
        st.mode = IDLE;
        st.attackCooldown = Math.max(st.attackCooldown, ticks);
        st.guardCooldown = Math.max(st.guardCooldown, ticks);
    }

    // Dos espadas se golpean a la vez: chispas, un sonido fuerte, sacudida de cámara y los dos salen repelidos. Si una es mucho más fuerte, la
    // otra pierde el equilibrio
    public static void clash(Zombie zombie, ServerPlayer player) {
        // Con la esgrima (Fencing), las hojas se traban o chocan SIN empujar; el deslizamiento solo queda para los golpes muy fuertes
        if (hasSword(zombie) && hasSword(player) && com.comfyghoster.comfyscombat.Fencing.duelClash(zombie, player)) {
            STATS[5]++;
            state(zombie).mode = IDLE;
            state(zombie).attackCooldown = Math.max(state(zombie).attackCooldown, 14);
            return;
        }
        boolean swords = hasSword(zombie) && hasSword(player);
        STATS[5]++;
        if (swords) {
            CLASH_STATS[0]++;
        } else {
            CLASH_STATS[1]++;
        }
        ServerLevel level = (ServerLevel) zombie.level();
        State st = state(zombie);
        Vec3 mid = new Vec3((zombie.getX() + player.getX()) / 2.0, (zombie.getY() + player.getY()) / 2.0 + 1.2, (zombie.getZ() + player.getZ()) / 2.0);
        if (swords) {
            CombatFx.clash(level, mid, player, zombie);
        } else {
            // Cuerpo a cuerpo: golpe seco de brazos, sin estruendo metálico
            CombatFx.block(level, mid, player, zombie, false);
            level.playSound(null, BlockPos.containing(mid), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.HOSTILE, 1.0f, 0.65f);
            level.playSound(null, BlockPos.containing(mid), SoundEvents.WOOD_HIT, SoundSource.HOSTILE, 0.8f, 0.6f);
            sparks(level, mid, 10);
        }
        ServerFists.cancelPending(player);
        // A los DOS se les rompe la guardia: el zombi tarda en volver a cubrirse y a atacar; el jugador baja la guardia/escudo
        st.mode = IDLE;
        st.attackCooldown = 22;
        st.guardCooldown = Math.max(st.guardCooldown, 40);
        ServerFists.breakGuard(player);
        // Y salen DESLIZÁNDOSE en sentidos contrarios (se separan sin quedarse quietos: nadie queda aturdido). El que pega mucho más
        // flojo sale más lejos. Al jugador lo desliza su ordenador (al recibir el aviso CLASH); al zombi, ClashSlide
        double playerPower = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double zombiePower = zombie.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double zombiePush = playerPower >= zombiePower * 1.5 ? 1.3 : 1.0;
        // (rodeado de enemigos, el choque te aleja menos: 2 = deslizamiento corto)
        int playerPush = Crowd.factor(player) < 0.7 ? 2 : zombiePower >= playerPower * 1.5 ? 4 : 3;
        ClashSlide.start(zombie, zombie.position().subtract(player.position()), zombiePush);
        PacketDistributor.sendToPlayer(player, new DuelFxPayload(DuelFxPayload.CLASH, zombie.getId(), swords ? 1 : 0, 0, playerPush, (float) mid.x, (float) mid.y, (float) mid.z));
    }

    // Derrotas en el forcejeo (para la prueba): [0] cuántas, [1..2] dirección del lanzamiento (x1000; hacia el zombi = hacia delante)
    public static final int[] THROW_STATS = new int[3];

    // Choques contados (para la prueba): [0] de espada, [1] cuerpo a cuerpo
    public static final int[] CLASH_STATS = new int[2];

    // El forcejeo 1 contra 1 está ACTIVO (breve: unos 2 s de clics rápidos) y los demás enemigos lo respetan (TangleCrowd).
    // El agarre del zombi (tres golpes seguidos te atrapan) sigue apagado
    private static final boolean TANGLE_ENABLED = true;
    private static final boolean GRAB_ENABLED = false;
    private static final double GRAB_CHANCE = 0.4;

    // Lo llama el zombi cuando acierta a un jugador
    static void noteMobHit(Zombie zombie, LivingEntity target, int now) {
        State st = state(zombie);
        st.lastMobHit = now;
        if (target instanceof ServerPlayer player) {
            // Tres golpes seguidos: puede agarrarte (te inmoviliza y tienes que spamear el clic para soltarte y apartarlo)
            st.mobChain = now - st.mobChainAt <= 30 ? st.mobChain + 1 : 1;
            st.mobChainAt = now;
            if (GRAB_ENABLED && st.mobChain >= 3 && !player.isPassenger() && !zombie.isPassenger() && !TANGLES.containsKey(player) && now >= st.tangleCooldownUntil && hasSword(zombie) && hasSword(player)
                    && zombie.isAlive() && zombie.getRandom().nextDouble() < GRAB_CHANCE) {
                st.mobChain = 0;
                st.tangleCooldownUntil = now + Config.MOB_TANGLE_COOLDOWN.get() * 20;
                startTangle(zombie, player, st, now, true);
                return;
            }
            maybeTangle(zombie, player, st, now);
        }
    }

    // ---- La secuencia de golpes seguidos (estilo Dragon Ball)

    static final class Tangle {
        final ServerPlayer player;
        final Zombie zombie;
        final int start;
        float bar = 0.5f;
        // Cuántos ticks seguidos lleva la barra en la mitad de arriba (2,5 s ahí = ganas)
        int hold;
        // Agarrado por el zombi (no es el 1 contra 1: sin avisos en pantalla)
        boolean grabbed;
        int lastMash = -1;
        Tangle(ServerPlayer player, Zombie zombie, int start) {
            this.player = player;
            this.zombie = zombie;
            this.start = start;
        }
    }

    // A cuánto están el uno del otro (bloques)
    private static final double GAP = 1.3;
    private static final Map<ServerPlayer, Tangle> TANGLES = new WeakHashMap<>();
    // El daño del final de la secuencia sí le llega al jugador
    private static boolean ending;

    // Para las pruebas: empieza un 1 contra 1 ya
    public static void devStartTangle(Zombie zombie, ServerPlayer player) {
        startTangle(zombie, player, state(zombie), now(player), false);
    }

    static boolean hasState(Mob mob) {
        return STATES.containsKey(mob);
    }

    // ¿Es este el rival del jugador en su 1 contra 1?
    static boolean isTangleRival(ServerPlayer player, Mob mob) {
        Tangle tangle = TANGLES.get(player);
        return tangle != null && tangle.zombie == mob;
    }

    static boolean inTangle(Mob mob) {
        for (Tangle tangle : TANGLES.values()) {
            if (tangle.zombie == mob) {
                return true;
            }
        }
        return false;
    }

    private static void maybeTangle(Zombie zombie, ServerPlayer player, State st, int now) {
        // Solo se entra en duelo cuerpo a cuerpo con cuerpo a cuerpo, o espada con espada: nunca con uno armado y el otro no
        // (ni con quien va montado: no se le puede agarrar en un caballo)
        if (hasSword(zombie) != hasSword(player) || player.isPassenger() || zombie.isPassenger()) {
            return;
        }
        if (Config.MOB_TANGLE_CHANCE.get() <= 0.0 || now < st.tangleCooldownUntil || !TangleCrowd.canStartDuel(player)
                || !TangleCrowd.canStartDuel(zombie)
                || st.lastMobHit < 0 || st.lastPlayerHit < 0 || Math.abs(st.lastMobHit - st.lastPlayerHit) > 30 || !zombie.isAlive()) {
            return;
        }
        // (una sola tirada por intercambio de golpes)
        st.lastMobHit = -1000;
        st.lastPlayerHit = -1000;
        // Con gente alrededor (más de 3 entidades cerca contando al zombi) hay menos duelos uno contra uno: la probabilidad baja
        double chance = Config.MOB_TANGLE_CHANCE.get();
        int crowd = 1 + player.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, player.getBoundingBox().inflate(7.0),
                other -> other != zombie && other.isAlive()).size();
        // (con mucha gente sigue pudiendo haber duelo: los demás esperan rodeando, ver TangleCrowd)
        if (crowd > 3) {
            chance *= Config.MOB_TANGLE_CROWD_FACTOR.get();
        }
        if (zombie.getRandom().nextDouble() >= chance) {
            return;
        }
        st.tangleCooldownUntil = now + Config.MOB_TANGLE_COOLDOWN.get() * 20;
        startTangle(zombie, player, st, now, false);
    }

    private static void startTangle(Zombie zombie, ServerPlayer player, State st, int now, boolean grabbed) {
        // Desactivado a petición: nada inmoviliza (ni el forcejeo uno contra uno ni el agarre del zombi)
        // Y nunca a la vez que otro duelo, ni con un zombi encima
        if (!TANGLE_ENABLED || !TangleCrowd.canStartDuel(player) || !TangleCrowd.canStartDuel(zombie)) {
            return;
        }
        // Cara a cara, pegados (si no caben juntos, no hay duelo)
        if (!DuelGap.keep(player, zombie, GAP)) {
            return;
        }
        st.mode = IDLE;
        st.staggerUntil = now;
        STATS[6]++;
        Tangle tangle = new Tangle(player, zombie, now);
        if (grabbed) {
            // Agarrado por el zombi: empiezas perdiendo
            tangle.bar = 0.3f;
            tangle.grabbed = true;
        }
        TANGLES.put(player, tangle);
        zombie.getNavigation().stop();
        zombie.setDeltaMovement(Vec3.ZERO);
        PacketDistributor.sendToPlayer(player, new TanglePayload(tangle.grabbed ? 2 : 1, zombie.getId(), tangle.bar));
        ServerLevel level = (ServerLevel) zombie.level();
        sparks(level, zombie.position().add(0.0, 1.3, 0.0), 30);
        level.playSound(null, zombie.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.HOSTILE, 1.0f, 1.4f);
    }

    // El jugador salió (o reapareció) a mitad del 1 contra 1: sin esto, el zombi se quedaba para siempre "en duelo" y no volvía a pelear
    public static void forget(ServerPlayer player, boolean online) {
        Tangle tangle = TANGLES.get(player);
        if (tangle == null) {
            return;
        }
        if (online) {
            endTangle(tangle, 0.5f, false);
        }
        TANGLES.remove(player);
    }

    // Se cerró el servidor (o el mundo de un jugador)
    public static void clear() {
        TANGLES.clear();
        TangleCrowd.clear();
    }

    // Cada clic del jugador llena un poco la barra
    public static void onMash(ServerPlayer player) {
        Tangle tangle = TANGLES.get(player);
        int now = now(player);
        if (tangle != null && tangle.lastMash != now) {
            tangle.lastMash = now;
            tangle.bar = Math.min(1.0f, tangle.bar + 0.085f);
            STATS[7]++;
            ServerLevel level = (ServerLevel) player.level();
            Vec3 mid = tangle.zombie.position().add(0.0, 1.3, 0.0);
            level.sendParticles(ParticleTypes.CRIT, mid.x, mid.y, mid.z, 3, 0.2, 0.2, 0.2, 0.2);
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.5f, 1.0f + level.random.nextFloat() * 0.5f);
        }
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (TANGLES.isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Tangle tangle = TANGLES.get(player);
        if (tangle == null) {
            return;
        }
        Zombie zombie = tangle.zombie;
        int now = now(player);
        // (si uno cambia de arma a mitad, la secuencia se acaba)
        if (!zombie.isAlive() || !player.isAlive() || player.distanceToSqr(zombie) > 100.0 || zombie.level() != player.level()
                || hasSword(zombie) != hasSword(player) || !DuelGap.keep(player, zombie, GAP)) {
            endTangle(tangle, 0.5f, false);
            return;
        }
        ServerLevel level = (ServerLevel) player.level();
        // El zombi se queda pegado, mirándote
        zombie.getNavigation().stop();
        zombie.setDeltaMovement(0.0, Math.min(0.0, zombie.getDeltaMovement().y), 0.0);
        zombie.getLookControl().setLookAt(player, 60.0f, 60.0f);
        // El enemigo empuja: la barra baja sola (más con la dificultad) y a ratos da un arreón
        // (mobTangleStrength: más fuerza = menos tiempo de reacción; el zombi gana más a menudo)
        float strength = Config.MOB_TANGLE_STRENGTH.get().floatValue();
        float push = (0.010f + 0.003f * level.getDifficulty().getId()) * strength;
        if (now % 10 == 0 && zombie.getRandom().nextFloat() < Math.min(0.9f, 0.3f * strength)) {
            tangle.bar -= 0.05f * strength;
        }
        tangle.bar -= push;
        // Mantenerte en la mitad de arriba (la línea del centro) 2,5 segundos seguidos gana el duelo y te libera
        tangle.hold = tangle.bar >= 0.5f ? tangle.hold + 1 : 0;
        // Los demás enemigos esperan rodeando (o van a por otro jugador cercano)
        TangleCrowd.tick(player, zombie, now, TangleCrowd.TANGLE_RING);
        // Golpes seguidos: chispas, sonido, sacudida y postura del zombi
        if (now % 4 == 0) {
            Vec3 mid = zombie.position().add(0.0, 1.3, 0.0);
            sparks(level, mid, 6);
            level.playSound(null, zombie.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.HOSTILE, 0.6f, 0.8f + level.random.nextFloat() * 0.6f);
            int[] kinds = { Strike.JAB.ordinal(), Strike.CROSS.ordinal(), Strike.HOOK.ordinal(), Strike.RIGHT_HOOK.ordinal(), Strike.PALM.ordinal() };
            pose(zombie, kinds[zombie.getRandom().nextInt(kinds.length)], 4);
            PacketDistributor.sendToPlayer(player, new DuelFxPayload(DuelFxPayload.PARRY, zombie.getId(), 0, 0, 1, (float) mid.x, (float) mid.y, (float) mid.z));
        }
        if (now % 2 == 0) {
            PacketDistributor.sendToPlayer(player, new TanglePayload(tangle.grabbed ? 2 : 1, zombie.getId(), Math.max(0.0f, Math.min(1.0f, tangle.bar))));
        }
        if (tangle.bar >= 1.0f || tangle.hold >= 22) {
            endTangle(tangle, 1.0f, true);
        } else if (tangle.bar <= 0.0f) {
            endTangle(tangle, 0.0f, true);
        } else if (now - tangle.start > Config.MOB_TANGLE_SECONDS.get() * 20) {
            endTangle(tangle, 0.5f, true);
        }
    }

    // Cómo acaba: ganas (el zombi sale repelido y se queda aturdido unos segundos para que sigas con los combos), pierdes (sales repelido,
    // herido y aturdido un momento) o empatáis (los dos salen empujados)
    private static void endTangle(Tangle tangle, float result, boolean fight) {
        TANGLES.remove(tangle.player);
        ServerPlayer player = tangle.player;
        Zombie zombie = tangle.zombie;
        PacketDistributor.sendToPlayer(player, new TanglePayload(0, zombie.getId(), result));
        if (!fight || !zombie.isAlive()) {
            return;
        }
        ServerLevel level = (ServerLevel) zombie.level();
        Vec3 at = zombie.position().add(0.0, 1.3, 0.0);
        State st = state(zombie);
        double dx = zombie.getX() - player.getX();
        double dz = zombie.getZ() - player.getZ();
        sparks(level, at, 40);
        if (result >= 1.0f) {
            zombie.knockback(1.6f, -dx, -dz);
            zombie.hurtMarked = true;
            // Te liberas empujándolo con las dos palmas
            PacketDistributor.sendToPlayer(player, new DuelFxPayload(DuelFxPayload.PUSH, zombie.getId(), 0, 0, 0, 0, 0, 0));
            stagger(zombie, 70);
            st.attackCooldown = 60;
            CombatFx.clash(level, at, player, zombie);
            PacketDistributor.sendToPlayer(player, new DuelFxPayload(DuelFxPayload.CLASH, zombie.getId(), 0, 0, 3, (float) at.x, (float) at.y, (float) at.z));
        } else if (result <= 0.0f) {
            ending = true;
            try {
                player.hurt(zombie.damageSources().mobAttack(zombie), 3.0f);
            } finally {
                ending = false;
            }
            // PIERDES: el zombi te agarra y te TIRA HACIA DELANTE: se aparta a un lado y sales desequilibrado pasando por donde estaba,
            // tropezando (aturdido un momento, con la animación de tropiezo en tu pantalla)
            double len = Math.max(1.0E-3, Math.sqrt(dx * dx + dz * dz));
            double fx = dx / len;
            double fz = dz / len;
            com.comfyghoster.comfyscombat.BladeLock.moveIfFree(zombie, zombie.getX() - fz * 0.9, zombie.getZ() + fx * 0.9);
            player.setDeltaMovement(fx * 0.95, 0.32, fz * 0.95);
            player.hurtMarked = true;
            pose(zombie, Strike.DOUBLE_PALM.ordinal(), Strike.DOUBLE_PALM.length);
            THROW_STATS[0]++;
            THROW_STATS[1] = (int) Math.round(fx * 1000);
            THROW_STATS[2] = (int) Math.round(fz * 1000);
            level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.0f, 0.6f);
            level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_BIG_FALL, SoundSource.PLAYERS, 0.9f, 0.8f);
            PacketDistributor.sendToPlayer(player, new DuelFxPayload(DuelFxPayload.THROWN, zombie.getId(), 0, 0, 3, (float) at.x, (float) at.y, (float) at.z));
            st.attackCooldown = 30;
            st.counter = true;
            level.playSound(null, zombie.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.HOSTILE, 1.0f, 0.7f);
            PacketDistributor.sendToPlayer(player, new DuelFxPayload(DuelFxPayload.CLASH, zombie.getId(), 0, 0, 3, (float) at.x, (float) at.y, (float) at.z));
        } else {
            zombie.knockback(0.9f, -dx, -dz);
            zombie.hurtMarked = true;
            player.knockback(0.9f, dx, dz);
            player.hurtMarked = true;
            st.attackCooldown = 40;
            level.playSound(null, zombie.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 1.0f, 0.8f);
        }
    }
}
