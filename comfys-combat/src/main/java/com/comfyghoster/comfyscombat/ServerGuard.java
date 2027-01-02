package com.comfyghoster.comfyscombat;

import static com.comfyghoster.comfyscombat.ServerFists.*;
import static com.comfyghoster.comfyscombat.ServerStrikes.*;
import static com.comfyghoster.comfyscombat.Juggle.*;
import static com.comfyghoster.comfyscombat.ServerWaterLatch.*;
import static com.comfyghoster.comfyscombat.AirBounce.*;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// La guardia en el SERVIDOR (parte de ServerFists): el daño que llega a quien se cubre (con los brazos o la espada), la parada
// perfecta, la guardia que cede tras varios golpes, el contraataque y lo que protege la estocada del salto o un ataque pesado
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class ServerGuard {
    private ServerGuard() {
    }

    // Tiempo mínimo entre dos guardias para que la segunda pueda ser un parry (si no, bastaría con pulsar sin parar)
    static final int PERFECT_GUARD_REARM_TICKS = 12;

    // Los dos niveles del parry (además de "no es parry"): PERFECTO al principio de la ventana (premio completo) y BUENO el resto
    // (para el golpe, pero el premio es pequeño). Lo decide parryNow según cuánto hace que se levantó la guardia
    public enum ParryLevel {
        NONE, GOOD, PERFECT;

        public boolean any() {
            return this != NONE;
        }
    }

    // El coseno del ángulo de la guardia (guardArcDegrees a cada lado de la mirada): lo que llega por dentro se para. Es el MISMO para la
    // guardia, el parry de golpes y de proyectiles y la hoja de la esgrima (Fencing.faces)
    static double guardMinFacing() {
        return Math.cos(Math.toRadians(Config.GUARD_ARC_DEGREES.get()));
    }

    static void stopGuard(ServerPlayer player) {
        FightState.of(player).guard = null;
    }

    // Para las pruebas de desarrollo: levanta la guardia ya (como el mensaje GUARD_START) o la baja
    public static void devGuard(ServerPlayer player, boolean up) {
        if (!up) {
            stopGuard(player);
            ServerFists.broadcast(player, FistAction.GUARD_STOP, 0, 0);
            return;
        }
        int now = player.server.getTickCount();
        FightState.of(player).guard = new FightState.Guard(now, now - 100);
        FightState.of(player).lastGuardStart = now;
        ServerFists.broadcast(player, FistAction.GUARD_START, 0, 0);
    }

    // Daño que va a recibir alguien: los golpes de un aturdido no cuentan, y la guardia protege de lo que llega por delante
    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        // Golpe cuerpo a cuerpo (el atacante es quien golpea directamente) de alguien aturdido: no hace nada
        if (source.getEntity() instanceof LivingEntity attacker && source.getDirectEntity() == attacker
                && attacker.hasEffect(ModEffects.STUNNED)) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        // Haciendo la estocada del salto (en el aire, al clavarla y mientras se levanta): no le hace nada (salvo el vacío, /kill...)
        Integer shield = FightState.of(player).jumpStabShieldUntil;
        if (shield != null && Config.JUMP_STAB_INVULNERABLE.get() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (player.server.getTickCount() <= shield) {
                event.setCanceled(true);
                return;
            }
            FightState.of(player).jumpStabShieldUntil = null;
        }
        // Haciendo un ataque pesado que lo deja abierto: recibe menos daño
        Integer heavy = FightState.of(player).heavyMoveUntil;
        if (heavy != null) {
            if (player.server.getTickCount() <= heavy) {
                if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                    event.setAmount(event.getAmount() * (1.0f - Config.HEAVY_MOVE_DAMAGE_REDUCTION.get().floatValue()));
                }
            } else {
                FightState.of(player).heavyMoveUntil = null;
            }
        }
        FightState.Guard guard = FightState.of(player).guard;
        if (guard == null || !canPlunge(player) || source.is(DamageTypeTags.BYPASSES_SHIELD)) {
            return;
        }
        // Lo que viene de delante (de donde mira, guardArcDegrees a cada lado: por los lados de más y por la espalda entra).
        // Caídas, fuego, hambre... no tienen dirección
        Vec3 from = source.getSourcePosition();
        if (from == null) {
            return;
        }
        Vec3 toSource = new Vec3(from.x - player.getX(), 0.0, from.z - player.getZ());
        // (hacia dónde mira en horizontal, por el giro: mirando recto arriba o abajo la mirada no tiene parte horizontal)
        Vec3 look = Vec3.directionFromRotation(0.0f, player.getYRot());
        if (toSource.lengthSqr() > 1.0E-6 && toSource.normalize().dot(look) < guardMinFacing()) {
            if (!net.neoforged.fml.loading.FMLEnvironment.production) {
                ComfysCombat.LOGGER.debug("[parry] golpe fuera del ángulo de la guardia ({}°): entra", Config.GUARD_ARC_DEGREES.get());
            }
            return;
        }
        // De pie, la guardia cubre de la cadera para arriba: los golpes a las piernas entran (LowBlows)
        if (LowBlows.passesUnder(player, source)) {
            LowBlows.warn(player, source);
            return;
        }
        ServerLevel level = player.serverLevel();
        int now = player.server.getTickCount();
        ParryLevel parry = parryNow(player);
        Vec3 chest = player.position().add(0.0, player.getBbHeight() * 0.7, 0.0).add(toSource.normalize().scale(0.5));
        boolean sword = Fists.kindOf(player.getMainHandItem()) == Strike.Kind.SWORD;
        if (parry.any()) {
            // PARRY (perfecto o bueno): nada de daño y NO gasta cargas (ni con 0 cargas: el parry siempre vale). El atacante queda ABIERTO
            // un momento y pierde aguante de su guardia (Parry.parry: pausa de impacto, desvío de la hoja, sonido y destellos). El perfecto
            // lo deja abierto más rato y tu primer golpe le hace más daño; el bueno solo lo frena un instante
            stop(event, player, Config.FIST_PARRY_BLADE_DAMAGE.get());
            // (abre la ventana del contraataque: riposte; su bonus no se suma al de la apertura del parry: ServerStrikes)
            noteBlocked(player);
            if (parry == ParryLevel.PERFECT) {
                // El mismo efecto de congelado del esquive perfecto de Movements (zona lenta), sin mover al jugador
                MovementsServerCompat.perfectBlock(player, !chipped(player));
            }
            Parry.parry(player, source, chest, parry);
            // Su sonido y sus efectos: el perfecto, rayos de luz, chispas doradas, aro y onda de polvo; el bueno, plateados y más
            // pequeños (CombatFx / ClashFx)
            if (parry == ParryLevel.PERFECT) {
                CombatFx.parry(level, chest, source.getEntity(), player, sword);
            } else {
                CombatFx.goodParry(level, chest, source.getEntity(), player, sword);
            }
        } else {
            // Como un escudo: los primeros golpes (guardBlocks) no hacen nada; el siguiente cede (pasa guardBreakDamage del daño) y
            // empuja con las manos a los enemigos cercanos. Si pasa mucho sin que le peguen, la cuenta vuelve a cero
            FightState fight = FightState.of(player);
            if (fight.guardHits == null) {
                fight.guardHits = new int[] { 0, now };
            }
            int[] counter = fight.guardHits;
            if (now - counter[1] > Config.toTicks(Config.SHIELD_RESET_SECONDS.get())) {
                counter[0] = 0;
            }
            counter[1] = now;
            counter[0]++;
            // Con la espada o a puño y las cargas de parry (ParryCharges): cada golpe parado (fuera de la ventana del parry) desgasta la carga
            boolean holds;
            boolean emptied = false;
            if (ParryCharges.guards(player)) {
                counter[0] = 0;
                if (!ParryCharges.hasAny(player)) {
                    // Sin cargas la guardia sigue levantada, pero solo sirve para el parry: este golpe (fuera de la ventana) entra ENTERO.
                    // El icono de las cargas tiembla (ahora sí ha fallado un bloqueo por falta de carga)
                    ParryCharges.blockFailed(player);
                    if (!net.neoforged.fml.loading.FMLEnvironment.production) {
                        ComfysCombat.LOGGER.debug("[parry] bloqueo sin cargas: el golpe entra entero ({})", event.getAmount());
                    }
                    return;
                }
                holds = true;
                emptied = ParryCharges.wear(player, ParryCharges.weightOf(source));
            } else {
                holds = counter[0] <= (sword ? Config.SWORD_GUARD_BLOCKS : Config.GUARD_BLOCKS).get();
            }
            // (abre la ventana del contraataque: riposte)
            noteBlocked(player);
            if (holds) {
                stop(event, player, Config.FIST_GUARD_BLADE_DAMAGE.get());
                swordParry(player, source, chest);
                // (con la espada, las chispas salen donde chocan las hojas: más adelante que el pecho, para que se vean también desde detrás)
                Vec3 contact = sword ? player.position().add(0.0, player.getBbHeight() * 0.72, 0.0).add(toSource.normalize().scale(0.9)) : chest;
                CombatFx.block(level, contact, source.getEntity(), player, sword);
                // (ese golpe vació la última carga: lo para, pero la guardia cae. Se puede volver a levantar enseguida, pero sin cargas
                // solo vale para el parry)
                if (emptied) {
                    stopGuard(player);
                    broadcast(player, FistAction.GUARD_STOP, 0, 0);
                    PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new ShieldBashPayload(player.getId(), false));
                    CombatFx.guardBreak(level, chest, source.getEntity(), player, sword);
                }
            } else {
                counter[0] = 0;
                event.setAmount(event.getAmount() * Config.GUARD_BREAK_DAMAGE.get().floatValue());
                // La guardia cede: baja los brazos, no se puede volver a cubrir un rato y empuja con las manos
                FightState.of(player).guardLockUntil = now + Config.toTicks(Config.SHIELD_COOLDOWN_SECONDS.get());
                stopGuard(player);
                broadcast(player, FistAction.GUARD_STOP, 0, 0);
                PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new ShieldBashPayload(player.getId(), false));
                ServerShield.pushAround(player);
                CombatFx.guardBreak(level, chest, source.getEntity(), player, sword);
            }
        }
    }

    // La guardia o el parry paran el golpe. Con los PUÑOS contra un filo, pasa un poco del daño (share): las manos se cortan. Igual para el jugador que
    // para quien se cubra a mano limpia (los zombis duelistas: duel.Duel)
    private static void stop(LivingIncomingDamageEvent event, LivingEntity defender, double share) {
        boolean fists = defender instanceof ServerPlayer ? Fists.kindOf(defender.getMainHandItem()) == Strike.Kind.FIST
                : Weapons.of(defender.getMainHandItem()) == null;
        if (share > 0.0 && fists && cuts(event.getSource()) && defender.level() instanceof ServerLevel level) {
            event.setAmount(event.getAmount() * (float) share);
            CHIPPED.put(defender, level.getServer().getTickCount());
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(defender, new BlockedPayload(defender.getId()));
        } else {
            event.setCanceled(true);
        }
    }

    public static void stopMob(LivingIncomingDamageEvent event, LivingEntity defender, boolean parried) {
        stop(event, defender, (parried ? Config.FIST_PARRY_BLADE_DAMAGE : Config.FIST_GUARD_BLADE_DAMAGE).get());
    }

    // Quién paró con los puños un filo, y en qué tick
    private static final java.util.Map<LivingEntity, Integer> CHIPPED = new java.util.WeakHashMap<>();

    // ¿El golpe de ESTE tick lo ha parado con los puños? (le ha hecho algo de daño, pero no es un golpe que entra: ni lo lanza ni lo derriba)
    static boolean chipped(LivingEntity defender) {
        Integer at = CHIPPED.get(defender);
        return at != null && defender.level() instanceof ServerLevel level && at == level.getServer().getTickCount();
    }

    // Ese poco de daño no es un golpe que entra: sin el empujón de Minecraft (el retroceso de parar lo pone swordParry)
    @SubscribeEvent
    static void onKnockBack(net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent event) {
        if (!pushing && chipped(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    private static boolean pushing;

    // ¿Es un golpe cuerpo a cuerpo con un arma de filo en la mano?
    private static boolean cuts(DamageSource source) {
        if (!(source.getEntity() instanceof LivingEntity attacker) || source.getDirectEntity() != attacker) {
            return false;
        }
        Weapons.Weapon weapon = Weapons.of(attacker.getMainHandItem());
        return weapon == Weapons.Weapon.SWORD || weapon == Weapons.Weapon.AXE || weapon == Weapons.Weapon.PICKAXE || weapon == Weapons.Weapon.HOE;
    }

    // ¿Puede hacer parry con lo que lleva en la mano? Con el PICO no (sí se cubre, pero solo bloquea); con el resto de armas y a puño, sí
    static boolean canParry(ServerPlayer player) {
        return Fists.kindOf(player.getMainHandItem()) != null && Weapons.of(player.getMainHandItem()) != Weapons.Weapon.PICKAXE;
    }

    // ¿Qué parry sería un golpe que llegue AHORA? La guardia se levantó hace como mucho perfectGuardWindow (más 2 ticks que se perdonan
    // por el retraso de la red: así la ventana es la misma con y sin lag) y no se estaba pulsando sin parar. Los primeros
    // perfectParryTicks son el PERFECTO; el resto de la ventana (con el margen de la red), el BUENO
    static ParryLevel parryNow(ServerPlayer player) {
        // (en un duelo no se hace parry)
        if (!canParry(player) || com.comfyghoster.comfyscombat.duel.TangleCrowd.inDuel(player)) {
            return ParryLevel.NONE;
        }
        FightState.Guard guard = FightState.of(player).guard;
        if (guard == null || !Config.PERFECT_GUARD.get()) {
            return ParryLevel.NONE;
        }
        int age = player.server.getTickCount() - guard.startTick();
        if (guard.startTick() - guard.previousStartTick() < PERFECT_GUARD_REARM_TICKS
                || age > Config.toTicks(Config.PERFECT_GUARD_SECONDS.get()) + PERFECT_GUARD_LAG_TICKS) {
            return ParryLevel.NONE;
        }
        return age <= Config.PERFECT_PARRY_TICKS.get() ? ParryLevel.PERFECT : ParryLevel.GOOD;
    }

    static final int PERFECT_GUARD_LAG_TICKS = 2;

    // Bloquear con la ESPADA o los PUÑOS (parry): salen chispas y el golpe empuja un poco a los dos en direcciones contrarias (el jugador hacia atrás
    // y el que golpeó hacia el otro lado). Solo en golpes cuerpo a cuerpo (una flecha parada no empuja a nadie)
    static void swordParry(ServerPlayer player, DamageSource source, Vec3 chest) {
        if (Fists.kindOf(player.getMainHandItem()) == null) {
            return;
        }
        // (sus chispas y su sonido los pone quien llama: CombatFx)
        if (source.getEntity() instanceof LivingEntity attacker && attacker != player && source.getDirectEntity() == attacker) {
            double dx = attacker.getX() - player.getX();
            double dz = attacker.getZ() - player.getZ();
            // (knockback empuja en dirección contraria a la que se le pasa: a cada uno, la que va hacia el otro)
            attacker.knockback(PARRY_PUSH, -dx, -dz);
            attacker.hurtMarked = true;
            pushing = true;
            player.knockback(PARRY_PUSH, dx, dz);
            pushing = false;
            player.hurtMarked = true;
        }
    }

    // Lo que se empujan el jugador y el atacante al parar un golpe con la espada
    static final float PARRY_PUSH = 0.35f;

    // ¿El contraataque llega a tiempo? (desde el bloqueo: la ventana más lo que tarda el golpe en llegar)
    static boolean ripostesInTime(ServerPlayer player, Strike strike) {
        Integer at = FightState.of(player).lastBlock;
        return at != null && player.server.getTickCount() - at <= Config.toTicks(Config.RIPOSTE_WINDOW_SECONDS.get()) + strike.length;
    }

    // ¿Lleva un escudo en la otra mano?
    static boolean hasShield(Player player) {
        ItemStack off = player.getOffhandItem();
        return !off.isEmpty() && (off.getItem() instanceof net.minecraft.world.item.ShieldItem
                || off.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHIELD_BLOCK));
    }
}
