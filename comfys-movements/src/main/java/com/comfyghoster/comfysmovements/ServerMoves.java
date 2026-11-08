package com.comfyghoster.comfysmovements;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;

// Lo que hace el servidor cuando un jugador avisa de que ha hecho un movimiento
public final class ServerMoves {
    // Margen (en ticks) que se perdona al comprobar el cooldown: los mensajes no siempre llegan con el mismo retraso
    private static final int COOLDOWN_SLACK_TICKS = 6;

    // Último dash de cada jugador (en ticks del servidor)
    private static final Map<ServerPlayer, Integer> LAST_DASH = new WeakHashMap<>();

    private ServerMoves() {
    }

    public static void handle(ServerPlayer player, Move move) {
        if (!player.isAlive() || player.isSpectator()) {
            return;
        }
        int now = player.server.getTickCount();
        if (move.isDash()) {
            // Un dash que llega antes de tiempo no se anima ni suena para los demás. El impulso en sí lo mueve el cliente,
            // así que esto no es un anti-trampas completo: solo evita que un cliente roto llene la pantalla de animaciones
            Integer last = LAST_DASH.get(player);
            if (last != null && now - last < Config.dashCooldownTicks() - COOLDOWN_SLACK_TICKS) {
                return;
            }
            LAST_DASH.put(player, now);
            // Cansa un poco, como un salto corriendo
            player.causeFoodExhaustion(0.2f);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE,
                    SoundSource.PLAYERS, 0.6f, 0.75f + player.getRandom().nextFloat() * 0.15f);
        }
        if ((move.isDodge() || move == Move.BREAKFALL) && !ServerDodge.start(player, move, now)) {
            return;
        }
        if (move == Move.BREAKFALL) {
            // Su animación se manda al tocar el suelo (ServerDodge.onFall), no al pulsar la tecla
            return;
        }
        if (move == Move.DIVE_ROLL) {
            // La voltereta del final de la zambullida suena con el golpe fuerte de caer desde alto de Minecraft
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_BIG_FALL,
                    SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        if (move == Move.SLIDE) {
            player.causeFoodExhaustion(0.1f);
            PlayerStates.setSliding(player, true);
        }
        if (move == Move.SLIDE_END) {
            PlayerStates.setSliding(player, false);
        }
        if (move == Move.CRAWL || move == Move.CRAWL_END) {
            PlayerStates.setCrawling(player, move == Move.CRAWL && Config.CRAWL.get());
            // Diagnóstico (temporal)
            ComfysMovements.LOGGER.info("[Crawl] servidor recibió {} (gatear permitido: {})", move, Config.CRAWL.get());
        }
        if (move == Move.WALL_SLIDE || move == Move.WALL_SLIDE_END) {
            // Deslizándose no acumula caída (el servidor la reinicia cada tick, como al escalar)
            player.resetFallDistance();
            PlayerStates.setClimbing(player, move == Move.WALL_SLIDE);
        }
        if (move.isClimb() || move == Move.CLIMB_END) {
            player.resetFallDistance();
            PlayerStates.setClimbing(player, move != Move.CLIMB_END);
            if (move == Move.CLIMB_UP) {
                player.causeFoodExhaustion(0.15f);
            }
        }
        if (move.isWallRun() || move == Move.WALL_JUMP || move == Move.WALL_RUN_END) {
            // Pegarse a la pared frena la caída: lo caído antes ya no hace daño al aterrizar
            player.resetFallDistance();
            if (move != Move.WALL_RUN_END) {
                player.causeFoodExhaustion(0.1f);
            }
        }
        if (move == Move.DOUBLE_JUMP) {
            // El segundo salto frena la caída: lo que se había caído hasta ahora ya no hace daño al aterrizar
            player.resetFallDistance();
            player.causeFoodExhaustion(0.1f);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE,
                    SoundSource.PLAYERS, 0.5f, 1.3f + player.getRandom().nextFloat() * 0.2f);
            // Una nubecilla bajo los pies
            player.serverLevel().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY(), player.getZ(),
                    6, 0.25, 0.02, 0.25, 0.02);
        }
        // Los demás jugadores que tienen a este a la vista ven su animación (él ya la ve en su pantalla)
        PacketDistributor.sendToPlayersTrackingEntity(player, new MoveAnimPayload(player.getId(), move.ordinal()));
    }
}
