package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Vindicator;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinBrute;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LA ESGRIMA CONTINUA (en el servidor). Espada contra espada, como en la vida real: un golpe a alguien que empuña una hoja (espada o hacha)
// y te está mirando NORMALMENTE choca contra su hoja: chispas, un "clang", una pequeña sacudida de las dos hojas y NADIE sale empujado. Así
// se puede golpear y golpear sin tener que esquivar siempre, pero acertar cuesta. Cómo se entra (las tácticas):
//  - DESGASTAR LA GUARDIA: cada choque gasta "aguante" de la guardia del que para (fencingGuardPoise golpes normales; los pesados, los
//    remates y los rompeguardias gastan más). Al agotarse se ROMPE: crujido, queda abierto un momento (Openings) y los golpes entran
//  - PARRY (ServerGuard + Parry): abre al atacante y le gasta la guardia (damagePoise, también a quien no lleva hoja); el perfecto, más
//  - EL ÁNGULO: por el lado o la espalda (más de guardArcDegrees del frente, el mismo ángulo de la guardia) no hay hoja que pare
//  - PILLARLO ATACANDO: mientras golpea o se recupera de su golpe, su hoja no para (si los dos golpes llegan a la vez, las hojas se
//    TRABAN: BladeLock). Tampoco para lo que no ve venir (un mob que persigue a otro)
//  - RODEAR LA HOJA: los golpes a ras de suelo, las patadas y barridos (aunque lleves la espada), la estocada del salto y el contraataque
//    (riposte) no se paran
// Los mobs paran con una probabilidad (fencingMobBlockChance, según su tipo y la dificultad: no son muros); tú paras sola con tu hoja
// (fencingPlayerBlockChance) si miras al enemigo armado y no estás atacando, y tu guardia también se gasta. Contra quien NO lleva hoja
// (zombis sin arma, arañas...) todo sigue como siempre
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Fencing {
    // La guardia de cada combatiente (con hoja o sin ella: los parries también la gastan a quien no la lleva): cuánto aguante le queda y
    // cuándo la gastó por última vez
    private static final class Poise {
        float value;
        int lastHit;

        Poise(float value, int lastHit) {
            this.value = value;
            this.lastHit = lastHit;
        }
    }

    private static final Map<LivingEntity, Poise> POISE = new WeakHashMap<>();
    // Cuándo atacó por última vez cada mob (lo apunta MeleeAttackGoalMixin y el daño que hace): para saber si está "en recuperación"
    private static final Map<LivingEntity, Integer> LAST_ATTACK = new WeakHashMap<>();
    // Tras 2 s sin parar nada, la guardia se recupera 1 punto por segundo
    static final int REGEN_DELAY_TICKS = 40;
    static final int REGEN_TICKS_PER_POINT = 20;
    // Lo que dura "atacando" un mob tras su golpe (su hoja no para) y el margen para que dos golpes cuenten como a la vez
    static final int MOB_RECOVERY_TICKS = 10;
    static final int SIMULTANEOUS_TICKS = 4;
    // Lo mínimo de carga de parry que necesita un jugador para que su hoja pare sola (sin guardia) un golpe
    static final float PASSIVE_MIN_CHARGE = 0.2f;
    // Para las pruebas: {paradas, guardias rotas, entran por el ángulo, entran atacando, entran por suerte, hojas trabadas, rodean la hoja}
    public static final int[] STATS = new int[7];

    private Fencing() {
    }

    // ¿Es una HOJA (espada o hacha, también de otros mods)?
    public static boolean isBlade(ItemStack stack) {
        return Swords.isSword(stack) || Swords.isAxe(stack) || Weapons.isTridentWeapon(stack);
    }

    static int now(LivingEntity entity) {
        return entity.getServer() != null ? entity.getServer().getTickCount() : 0;
    }

    // Un mob acaba de lanzar un golpe cuerpo a cuerpo (MeleeAttackGoalMixin)
    public static void noteAttack(LivingEntity mob) {
        LAST_ATTACK.put(mob, now(mob));
    }

    // ---- La guardia (aguante)
    static float maxPoise(LivingEntity entity) {
        double base = Config.FENCING_GUARD_POISE.get();
        if (entity instanceof Mob) {
            if (entity.getType().is(Tags.EntityTypes.BOSSES)) {
                base *= 2.5;
            } else if (entity instanceof PiglinBrute) {
                base *= 1.5;
            } else if (entity instanceof Vindicator || entity instanceof WitherSkeleton) {
                base *= 1.2;
            }
        }
        return (float) base;
    }

    private static Poise poise(LivingEntity entity) {
        int now = now(entity);
        Poise p = POISE.computeIfAbsent(entity, e -> new Poise(maxPoise(e), now));
        // (se recupera sola si pasa un rato sin parar golpes)
        int idle = now - p.lastHit - REGEN_DELAY_TICKS;
        if (idle > 0) {
            p.value = Math.min(maxPoise(entity), p.value + idle / (float) REGEN_TICKS_PER_POINT);
            p.lastHit = now - REGEN_DELAY_TICKS;
        }
        return p;
    }

    // Lo que le queda de guardia (0..1), para las pruebas
    public static float poiseFraction(LivingEntity entity) {
        return poise(entity).value / maxPoise(entity);
    }

    // El daño de ataque de alguien, o "fallback" si no tiene ese atributo (el pez globo y algunas criaturas de otros mods: pedirlo sin
    // mirar cierra el juego)
    public static double attackDamage(net.minecraft.world.entity.Entity entity, double fallback) {
        return entity instanceof LivingEntity living && living.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)
                ? living.getAttributeValue(Attributes.ATTACK_DAMAGE) : fallback;
    }

    // Cuánto desgasta este golpe la guardia de quien lo para
    static float cost(LivingEntity attacker) {
        float cost;
        Strike strike = attacker instanceof ServerPlayer ? ServerStrikes.CURRENT : null;
        if (strike != null) {
            cost = switch (strike.power) {
                case HEAVY -> 2.0f;
                case FINISHER -> 1.5f;
                case FLURRY -> 0.4f;
                default -> 1.0f;
            };
            if (strike.breaksGuard()) {
                cost = Math.max(cost, 3.0f);
            }
        } else {
            // Los mobs, según lo fuerte que pegan (4-5 de daño = un golpe normal)
            double damage = attackDamage(attacker, 5.0);
            cost = (float) Math.max(0.7, Math.min(2.0, damage / 5.0));
        }
        if (Swords.isAxe(attacker.getMainHandItem())) {
            cost *= 1.3f;
        }
        return cost;
    }

    // ¿Este golpe rodea la hoja? (a ras de suelo, patadas y barridos, la estocada del salto, el contraataque)
    static boolean goesAround(LivingEntity attacker) {
        Strike strike = attacker instanceof ServerPlayer ? ServerStrikes.CURRENT : null;
        if (strike == null) {
            return false;
        }
        return strike.isDownward() || strike.isLegSweep() || strike.kind == Strike.Kind.FIST || strike.power == Strike.Power.LEAP
                || strike == Strike.RIPOSTE || strike == Strike.SLIDE_KICK || strike == Strike.DIVE_KICK;
    }

    // ---- Si para o no

    // ¿"defender" mira hacia "attacker", dentro de "degrees" grados a cada lado?
    static boolean faces(LivingEntity defender, LivingEntity attacker, double degrees) {
        Vec3 to = new Vec3(attacker.getX() - defender.getX(), 0.0, attacker.getZ() - defender.getZ());
        if (to.lengthSqr() < 1.0E-4) {
            return true;
        }
        float yaw = defender instanceof Mob ? defender.getYHeadRot() : defender.getYRot();
        double rad = Math.toRadians(yaw);
        Vec3 look = new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
        return to.normalize().dot(look) >= Math.cos(Math.toRadians(degrees));
    }

    // ¿Está atacando (o recuperándose de su golpe)? Su hoja no está para parar
    static boolean attacking(LivingEntity entity, int now) {
        if (entity instanceof ServerPlayer player) {
            if (ServerFists.nextImpactIn(player) >= 0) {
                return true;
            }
            FightState.LastStrike last = FightState.of(player).lastStrike;
            Strike strike = last != null ? Strike.of(last.combo(), last.step()) : null;
            return strike != null && strike.kind == Strike.Kind.SWORD && now - last.tick() <= strike.length + 2;
        }
        if (entity instanceof Mob mob && com.comfyghoster.comfyscombat.duel.Duel.isCommitted(mob)) {
            return true;
        }
        Integer at = LAST_ATTACK.get(entity);
        return at != null && now - at <= MOB_RECOVERY_TICKS;
    }

    // ¿Su golpe llega justo ahora (a la vez que el del otro)?
    static boolean strikingNow(LivingEntity entity, int now) {
        if (entity instanceof ServerPlayer player) {
            int in = ServerFists.nextImpactIn(player);
            return in >= 0 && in <= SIMULTANEOUS_TICKS;
        }
        if (entity instanceof Mob mob) {
            int in = com.comfyghoster.comfyscombat.duel.Duel.impactIn(mob);
            if (in >= 0 && in <= SIMULTANEOUS_TICKS) {
                return true;
            }
        }
        Integer at = LAST_ATTACK.get(entity);
        return at != null && now - at <= SIMULTANEOUS_TICKS - 1;
    }

    // Probabilidad de que un mob pare con la hoja: según su tipo y la dificultad (no son muros)
    static double mobBlockChance(Mob mob) {
        double type;
        if (mob.getType().is(Tags.EntityTypes.BOSSES)) {
            type = 1.3;
        } else if (mob instanceof PiglinBrute) {
            type = 1.25;
        } else if (mob instanceof Vindicator) {
            type = 1.15;
        } else if (mob instanceof WitherSkeleton) {
            type = 1.1;
        } else if (mob instanceof Piglin) {
            type = 0.85;
        } else if (mob instanceof Zombie zombie) {
            type = com.comfyghoster.comfyscombat.duel.Duel.isDuelist(zombie) ? 1.0 : 0.8;
        } else if (mob instanceof AbstractSkeleton) {
            type = 0.85;
        } else {
            type = 1.0;
        }
        double difficulty = switch (mob.level().getDifficulty()) {
            case PEACEFUL, EASY -> 0.75;
            case NORMAL -> 1.0;
            case HARD -> 1.2;
        };
        return Math.min(0.92, Config.FENCING_MOB_BLOCK_CHANCE.get() * type * difficulty);
    }

    // Después de la guardia del jugador (ServerGuard) y del duelo de los zombis (Duel): si esos ya lo pararon, aquí no llega
    @SubscribeEvent(priority = EventPriority.LOW)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        LivingEntity defender = event.getEntity();
        if (source.getEntity() instanceof Mob mob && source.getDirectEntity() == mob) {
            noteAttack(mob);
        }
        if (!Config.FENCING.get() || !(source.getEntity() instanceof LivingEntity attacker) || source.getDirectEntity() != attacker
                || attacker == defender || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypeTags.BYPASSES_SHIELD)) {
            return;
        }
        // (siempre con un jugador de por medio: los mobs entre ellos pelean como siempre)
        if (!(attacker instanceof ServerPlayer) && !(defender instanceof ServerPlayer)) {
            return;
        }
        if (!isBlade(defender.getMainHandItem()) || !isBlade(attacker.getMainHandItem()) || !(defender.level() instanceof ServerLevel level)) {
            return;
        }
        // Con las hojas ya trabadas no se para nada más (ni se recibe daño de fuera mientras dura: lo decide BladeLock)
        if (BladeLock.ENDING) {
            return;
        }
        if (BladeLock.involved(defender) || BladeLock.involved(attacker)) {
            event.setCanceled(true);
            return;
        }
        if (Openings.isOpen(defender) || defender.hasEffect(ModEffects.STUNNED)) {
            return;
        }
        int now = now(defender);
        // Por el lado o por la espalda: no hay hoja que pare
        if (!faces(defender, attacker, Config.GUARD_ARC_DEGREES.get())) {
            STATS[2]++;
            log("entra por el lado/espalda", attacker, defender);
            return;
        }
        // A las piernas y de pie: la hoja no llega (LowBlows)
        if (LowBlows.passesUnder(defender, attacker)) {
            STATS[2]++;
            log("entra: golpe bajo", attacker, defender);
            return;
        }
        // Un mob que no te ve venir (persigue a otro) tampoco para
        if (defender instanceof Mob mob && mob.getTarget() != attacker && mob.getLastHurtByMob() != attacker) {
            STATS[2]++;
            return;
        }
        // Pillado atacando: si los dos golpes llegan a la vez y frente a frente, las hojas se TRABAN; si no, el golpe entra
        if (attacking(defender, now)) {
            if (strikingNow(defender, now) && faces(attacker, defender, 50.0) && BladeLock.tryStart(attacker, defender)) {
                event.setCanceled(true);
                STATS[5]++;
                return;
            }
            STATS[3]++;
            log("entra: lo pilla atacando", attacker, defender);
            return;
        }
        if (goesAround(attacker)) {
            STATS[6]++;
            log("rodea la hoja (" + ServerStrikes.CURRENT + ")", attacker, defender);
            return;
        }
        // Un jugador sin cargas de parry no para con la hoja (ParryCharges; para parar sola, la hoja necesita algo más que una astilla)
        if (defender instanceof ServerPlayer sp && ParryCharges.applies(sp) && !ParryCharges.hasAtLeast(sp, PASSIVE_MIN_CHARGE)) {
            STATS[4]++;
            log("entra (sin cargas de parry)", attacker, defender);
            return;
        }
        double chance = defender instanceof Mob mob ? mobBlockChance(mob) : Config.FENCING_PLAYER_BLOCK_CHANCE.get();
        if (defender.getRandom().nextDouble() >= chance) {
            STATS[4]++;
            log("entra (no llegó a parar)", attacker, defender);
            return;
        }
        // PARA CON LA HOJA: sin daño ni empujón; se gasta la guardia
        event.setCanceled(true);
        block(level, attacker, defender, now);
    }

    static void block(ServerLevel level, LivingEntity attacker, LivingEntity defender, int now) {
        STATS[0]++;
        Poise p = poise(defender);
        float max = maxPoise(defender);
        float fraction;
        if (defender instanceof ServerPlayer sp && ParryCharges.applies(sp)) {
            // Un jugador con las cargas de parry: su hoja gasta las cargas (las ve en su icono) en vez del aguante oculto
            boolean emptied = ParryCharges.wear(sp, cost(attacker));
            fraction = ParryCharges.fraction(sp);
            p.value = emptied ? 0.0f : max;
        } else {
            p.value -= cost(attacker);
            fraction = Math.max(0.0f, p.value / max);
        }
        p.lastHit = now;
        Vec3 mid = attacker.position().add(defender.position()).scale(0.5).add(0.0, Math.min(attacker.getBbHeight(), defender.getBbHeight()) * 0.72, 0.0);
        // (el que golpea se queda clavado un instante en su golpe: se nota que pegó contra metal)
        ServerHitStop.pauseAttacker(attacker, 2);
        if (p.value <= 0.0f) {
            p.value = max;
            breakGuard(level, mid, attacker, defender, Config.toTicks(Config.FENCING_OPEN_SECONDS.get()), 1.25f, Openings.GUARD_BREAK);
            return;
        }
        CombatFx.block(level, mid, attacker, defender, true);
        // (un roce de hoja contra hoja, cada vez algo distinto)
        level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.22f, 1.7f + level.random.nextFloat() * 0.3f);
        // Casi rota: un crujido grave avisa (y el indicador junto a la mira se pone rojo y late)
        if (fraction <= 0.34f) {
            level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 0.7f, 0.55f);
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(defender, new FencingFxPayload(FencingFxPayload.BLOCK, defender.getId(),
                attacker.getId(), Math.round(fraction * 100.0f)));
        if (attacker instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, new FencingFxPayload(FencingFxPayload.POISE, defender.getId(), attacker.getId(),
                    Math.round(fraction * 100.0f)));
        }
        log("para con la hoja (guardia " + Math.round(fraction * 100.0f) + "%)", attacker, defender);
    }

    // La GUARDIA ROTA (de la esgrima o de un parry): crujido y esquirlas, el que la pierde queda abierto "ticks" (su primer golpe recibido
    // hace x"bonus") con la animación de tambaleo, y el escudito del rival encima de la mira de quien la rompió se parte
    private static void breakGuard(ServerLevel level, Vec3 at, LivingEntity by, LivingEntity broken, int ticks, float bonus, int kind) {
        STATS[1]++;
        CombatFx.guardBreak(level, at, by, broken, true);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_BREAK, SoundSource.PLAYERS, 0.55f, 1.35f);
        Openings.open(broken, by, ticks, bonus, kind);
        sendPoise(by, broken, 0);
        log("GUARDIA ROTA" + (kind == Openings.PARRY_BREAK ? " (por un parry: remate)" : ""), by, broken);
    }

    // Un PARRY le quita "amount" de aguante a la guardia de "target" (el que atacó), lleve hoja o no: todos los combatientes tienen
    // aguante (POISE) aunque solo los que empuñan hoja lo gasten parando golpes. Si se le acaba, su guardia se ROMPE como en la esgrima
    // (crujido, indicador partido, tambaleo) y queda abierto parryBreakOpenSeconds con el remate pesado (parryBreakMultiplier). A un jugador
    // con cargas de parry se le desgastan las cargas (son su guardia). true = se la ha roto (ya queda abierto: quien llama no abre otra vez)
    public static boolean damagePoise(LivingEntity target, LivingEntity by, float amount, boolean fromParry) {
        if (amount <= 0.0f || !(target.level() instanceof ServerLevel level) || !target.isAlive()) {
            return false;
        }
        int now = now(target);
        Poise p = poise(target);
        float max = maxPoise(target);
        boolean broken;
        float fraction;
        if (target instanceof ServerPlayer sp && ParryCharges.applies(sp)) {
            // (lo que vale un golpe parado en cargas, multiplicado por "amount")
            broken = ParryCharges.wear(sp, amount);
            fraction = ParryCharges.fraction(sp);
            p.value = broken ? 0.0f : max;
        } else {
            p.value -= amount;
            broken = p.value <= 0.0f;
            fraction = Math.max(0.0f, p.value / max);
        }
        p.lastHit = now;
        if (broken) {
            p.value = max;
            Vec3 at = target.position().add(0.0, target.getBbHeight() * 0.72, 0.0);
            breakGuard(level, at, by, target, Config.toTicks(fromParry ? Config.PARRY_BREAK_OPEN_SECONDS.get() : Config.FENCING_OPEN_SECONDS.get()),
                    fromParry ? Config.PARRY_BREAK_MULTIPLIER.get().floatValue() : 1.25f, fromParry ? Openings.PARRY_BREAK : Openings.GUARD_BREAK);
            return true;
        }
        // (el escudito del rival encima de la mira enseña lo que le queda; si casi está rota, un crujido grave avisa)
        sendPoise(by, target, Math.max(1, Math.round(fraction * 100.0f)));
        if (fraction <= 0.34f) {
            level.playSound(null, target.getX(), target.getY() + target.getBbHeight() * 0.7, target.getZ(), SoundEvents.CHAIN_BREAK,
                    SoundSource.PLAYERS, 0.7f, 0.55f);
        }
        return false;
    }

    private static void sendPoise(LivingEntity attacker, LivingEntity defender, int percent) {
        if (attacker instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, new FencingFxPayload(FencingFxPayload.POISE, defender.getId(), attacker.getId(), percent));
        }
        if (defender instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, new FencingFxPayload(FencingFxPayload.POISE, defender.getId(), attacker.getId(), percent));
        }
    }

    // Choque de un zombi duelista (Duel.clash): con la esgrima, las hojas se traban o chocan SIN empujar a nadie. El deslizamiento que
    // separa (ClashSlide) queda solo para los golpes muy fuertes: un remate o un golpe pesado, o un rival que pega el doble. true = hecho
    public static boolean duelClash(Mob zombie, ServerPlayer player) {
        if (!Config.FENCING.get()) {
            return false;
        }
        Strike strike = ServerStrikes.CURRENT;
        boolean heavy = strike != null && (strike.power == Strike.Power.HEAVY || strike.power == Strike.Power.FINISHER || strike.breaksGuard());
        double playerPower = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double zombiePower = zombie.getAttributeValue(Attributes.ATTACK_DAMAGE);
        if (heavy || playerPower >= zombiePower * 2.0 || zombiePower >= playerPower * 2.0) {
            return false;
        }
        if (BladeLock.tryStart(player, zombie)) {
            STATS[5]++;
            return true;
        }
        // Chocan y se quedan en el sitio: chispas y "clang" fuerte, los dos golpes se paran y siguen frente a frente
        ServerLevel level = (ServerLevel) zombie.level();
        Vec3 mid = player.position().add(zombie.position()).scale(0.5).add(0.0, 1.25, 0.0);
        CombatFx.clash(level, mid, player, zombie);
        ServerFists.cancelPending(player);
        com.comfyghoster.comfyscombat.duel.Duel.openUp(zombie, 10);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new FencingFxPayload(FencingFxPayload.BLOCK, zombie.getId(), player.getId(),
                Math.round(poiseFraction(zombie) * 100.0f)));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new FencingFxPayload(FencingFxPayload.BLOCK, player.getId(), zombie.getId(),
                Math.round(poiseFraction(player) * 100.0f)));
        return true;
    }

    private static void log(String what, LivingEntity attacker, LivingEntity defender) {
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            ComfysCombat.LOGGER.debug("[esgrima] {} -> {}: {}", attacker.getName().getString(), defender.getName().getString(), what);
        }
    }
}
