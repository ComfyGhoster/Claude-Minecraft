package com.comfyghoster.comfysmovements;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El esquive en el servidor, que es quien decide el daño:
// - durante los primeros ticks del esquive, los golpes y los proyectiles no tocan al jugador (las flechas lo atraviesan)
// - si el golpe llega en los primerísimos ticks, es un esquive perfecto (zona lenta y "¡Esquivado!", ver SlowMotion)
// - la voltereta de aterrizaje quita parte del daño de la caída
@EventBusSubscriber(modid = ComfysMovements.MODID)
public final class ServerDodge {
    // Margen (en ticks) que se perdona al comprobar el cooldown, como en el dash
    private static final int COOLDOWN_SLACK_TICKS = 6;
    // Tras pulsar la voltereta de aterrizaje, el servidor la guarda este tiempo esperando a que el jugador toque el suelo
    private static final int BREAKFALL_WINDOW_TICKS = 15;

    // Un esquive en curso: cuándo empezó y si ya dio su esquive perfecto (una flecha que lo atraviesa "choca" varios
    // ticks seguidos, y solo debe contar una vez)
    private static final class Dodge {
        final int startTick;
        boolean perfectDone;

        Dodge(int startTick) {
            this.startTick = startTick;
        }
    }

    // Último esquive o voltereta de aterrizaje de cada jugador (comparten cooldown)
    private static final Map<ServerPlayer, Integer> LAST_USE = new WeakHashMap<>();
    private static final Map<ServerPlayer, Dodge> DODGES = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> BREAKFALL_UNTIL = new WeakHashMap<>();

    private ServerDodge() {
    }

    // Lo llama ServerMoves al recibir un esquive o una voltereta de aterrizaje. Devuelve false si llegó antes de tiempo
    public static boolean start(ServerPlayer player, Move move, int now) {
        Integer last = LAST_USE.get(player);
        if (last != null && now - last < Config.dodgeCooldownTicks() - COOLDOWN_SLACK_TICKS) {
            return false;
        }
        LAST_USE.put(player, now);
        if (move == Move.BREAKFALL) {
            BREAKFALL_UNTIL.put(player, now + BREAKFALL_WINDOW_TICKS);
            return true;
        }
        DODGES.put(player, new Dodge(now));
        // Cansa algo más que el dash y baja el escudo (o deja de comer...). El arco y la ballesta siguen tensándose
        player.causeFoodExhaustion(0.3f);
        if (!MovementsApi.isDrawing(player)) {
            player.stopUsingItem();
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 0.35f, 1.5f + player.getRandom().nextFloat() * 0.2f);
        return true;
    }

    // El esquive del jugador si todavía es invulnerable, o null
    private static Dodge activeDodge(ServerPlayer player) {
        Dodge dodge = DODGES.get(player);
        int ticks = Config.DODGE_INVULNERABLE_TICKS.get();
        // (con la opción a 0 no hay invulnerabilidad, ni siquiera en el tick en que empieza)
        if (dodge == null || ticks <= 0 || player.server.getTickCount() - dodge.startTick > ticks) {
            return null;
        }
        return dodge;
    }

    // Golpes cuerpo a cuerpo (y lo que llegue de los proyectiles que no se pararon antes)
    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Dodge dodge = activeDodge(player);
        if (dodge != null && isDodgeable(event.getSource())) {
            event.setCanceled(true);
            dodged(player, dodge);
        } else if (dodge != null && event.getSource().is(DamageTypeTags.IS_EXPLOSION)) {
            // Una explosión no se esquiva del todo: esquivando solo se reduce un 10 % de su daño
            event.setAmount(event.getAmount() * 0.9f);
        }
    }

    // Proyectiles: se cancela el choque y siguen su camino, atravesando al jugador
    @SubscribeEvent
    static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof ServerPlayer player)
                || event.getProjectile().getOwner() == player) {
            return;
        }
        Dodge dodge = activeDodge(player);
        if (dodge != null) {
            event.setCanceled(true);
            dodged(player, dodge);
        }
    }

    // Para otros mods (MovementsApi): si el jugador está esquivando (invulnerable), cuenta como esquive (perfecto si es a
    // tiempo: cámara lenta y "¡Esquivado!") y devuelve true
    static boolean tryDodge(ServerPlayer player) {
        Dodge dodge = activeDodge(player);
        if (dodge == null) {
            return false;
        }
        dodged(player, dodge);
        return true;
    }

    private static void dodged(ServerPlayer player, Dodge dodge) {
        int age = player.server.getTickCount() - dodge.startTick;
        if (!dodge.perfectDone && age <= Config.PERFECT_DODGE_TICKS.get()) {
            dodge.perfectDone = true;
            // Esquive perfecto: el cooldown desaparece (esquivar sin fin si cada pulsación llega justo antes del golpe)
            LAST_USE.remove(player);
            SlowMotion.perfectDodge(player);
        }
    }

    // Se esquiva lo que viene de alguien (un golpe, una flecha, un tridente, una bola de fuego...), pero no las
    // explosiones, el fuego, las caídas, la magia de las pociones, las espinas ni lo que atraviesa toda protección (vacío, /kill)
    private static boolean isDodgeable(DamageSource source) {
        if (source.getEntity() == null && source.getDirectEntity() == null) {
            return false;
        }
        return !source.is(DamageTypeTags.IS_EXPLOSION) && !source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypeTags.IS_FALL)
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !source.is(DamageTypes.MAGIC)
                && !source.is(DamageTypes.INDIRECT_MAGIC) && !source.is(DamageTypes.THORNS);
    }

    // Voltereta de aterrizaje: si el jugador la pulsó justo antes de tocar el suelo, la caída hace menos daño,
    // sale humo de fogata alrededor de los pies y los demás ven la voltereta. Si no la hizo, puede ser una caída fuerte
    @SubscribeEvent
    static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        // Se puede caer un poco más sin hacerse daño: se le restan bloques a la caída (el daño de Minecraft es 1 por cada bloque
        // que pasa de 3). La caída fuerte mira la distancia de verdad
        float realDistance = event.getDistance();
        event.setDistance(Math.max(0.0f, realDistance - Config.SAFE_FALL_EXTRA.get().floatValue()));
        if (GroundPoundServer.softenFall(player, event)) {
            return;
        }
        Integer until = BREAKFALL_UNTIL.remove(player);
        if (until == null || player.server.getTickCount() > until || !Config.BREAKFALL.get()) {
            // Sin voltereta: si la caída fue muy alta, aterriza agachado y aturdido
            HardLanding.onLanding(player, event);
            return;
        }
        event.setDamageMultiplier(event.getDamageMultiplier() * (1.0f - Config.BREAKFALL_REDUCTION.get().floatValue()));
        player.serverLevel().sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, player.getX(), player.getY() + 0.1, player.getZ(),
                8, 0.45, 0.05, 0.45, 0.01);
        // Un anillo de humo de hoguera que sale disparado hacia fuera desde los pies, a ras de suelo (como la onda de un golpe)
        for (int i = 0; i < 18; i++) {
            double angle = i * (Math.PI * 2.0 / 18.0);
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            player.serverLevel().sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, player.getX() + dx * 0.4, player.getY() + 0.1,
                    player.getZ() + dz * 0.4, 0, dx * 0.12, 0.01, dz * 0.12, 1.0);
        }
        // El impacto, en tres capas para que se note que se ha amortiguado: el golpe grave de caer desde alto, el golpe seco contra el
        // suelo (el de la maza) y una ráfaga de aire
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_BIG_FALL,
                SoundSource.PLAYERS, 1.2f, 0.8f);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.MACE_SMASH_GROUND,
                SoundSource.PLAYERS, 0.9f, 1.15f);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WIND_CHARGE_BURST.value(),
                SoundSource.PLAYERS, 0.5f, 1.4f);
        PacketDistributor.sendToPlayersTrackingEntity(player, new MoveAnimPayload(player.getId(), Move.BREAKFALL.ordinal()));
    }
}
