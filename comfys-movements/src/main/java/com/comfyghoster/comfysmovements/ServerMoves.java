package com.comfyghoster.comfysmovements;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

// Lo que hace el servidor cuando un jugador avisa de que ha hecho un movimiento
public final class ServerMoves {
    // Margen (en ticks) que se perdona al comprobar el cooldown: los mensajes no siempre llegan con el mismo retraso
    private static final int COOLDOWN_SLACK_TICKS = 6;

    // Último dash de cada jugador (en ticks del servidor)
    private static final Map<ServerPlayer, Integer> LAST_DASH = new WeakHashMap<>();
    // Última puerta abierta de un golpe, y lo mínimo entre una y otra (ticks)
    private static final Map<ServerPlayer, Integer> LAST_DOOR_BASH = new WeakHashMap<>();
    private static final int DOOR_BASH_MIN_GAP_TICKS = 6;
    // Dash del agua: lo mínimo entre uno y otro (ticks). No se comprueba el cooldown entero porque un salto de delfín lo reinicia
    private static final Map<ServerPlayer, Integer> LAST_SWIM_DASH = new WeakHashMap<>();
    private static final int SWIM_DASH_MIN_GAP_TICKS = 5;

    // Tope de avisos por jugador y segundo (jugando no se llega ni de lejos): un cliente roto o tramposo no puede llenar el servidor de sonidos,
    // partículas y mensajes. Valor: segundo en curso y cuántos lleva
    private static final Map<ServerPlayer, int[]> MOVE_COUNT = PlayerMaps.create();
    private static final int MAX_MOVES_PER_SECOND = 40;
    // Los avisos de "fin" tienen un tope mucho más alto: perder uno dejaría al jugador gateando o deslizándose para el servidor
    private static final int MAX_ENDS_PER_SECOND = 200;

    private ServerMoves() {
    }

    private static boolean tooMany(ServerPlayer player, int now, int limit) {
        int[] count = MOVE_COUNT.computeIfAbsent(player, p -> new int[2]);
        int second = now / 20;
        if (count[0] != second) {
            count[0] = second;
            count[1] = 0;
        }
        return ++count[1] > limit;
    }

    // ¿Es el aviso de que terminó algo? Esos se atienden también muerto o con la opción apagada: si se perdieran, el servidor lo creería gateando o deslizándose sin fin
    private static boolean isEnd(Move move) {
        return switch (move) {
            case SLIDE_END, CRAWL_END, CLIMB_END, WALL_SLIDE_END, SWIM_FAST_END, FAST_SPRINT_END, FAST_ROW_END, WALL_RUN_END -> true;
            default -> false;
        };
    }

    // Lo que el servidor tiene apagado en su configuración no cuenta, aunque el cliente lo tenga encendido en la suya
    private static boolean isEnabled(Move move) {
        return switch (move) {
            case DOUBLE_JUMP -> Config.DOUBLE_JUMP.get();
            case SLIDE -> Config.SLIDE.get();
            case WALL_RUN_LEFT, WALL_RUN_RIGHT -> Config.WALL_RUN.get();
            case WALL_RUN_UP -> Config.VERTICAL_WALL_RUN.get();
            case WALL_SLIDE -> Config.WALL_SLIDE.get();
            case FENCE_VAULT -> Config.FENCE_VAULT.get();
            case CRAWL -> Config.CRAWL.get();
            case GROUND_POUND, GROUND_POUND_LAND -> Config.GROUND_POUND.get();
            case DODGE_BALL -> Config.DODGE_BALL.get();
            default -> !move.isClimb() || Config.CLIMB.get();
        };
    }

    public static void handle(ServerPlayer player, Move move) {
        int now = player.server.getTickCount();
        boolean end = isEnd(move);
        if (tooMany(player, now, end ? MAX_ENDS_PER_SECOND : MAX_MOVES_PER_SECOND)) {
            return;
        }
        if (!end && (!player.isAlive() || player.isSpectator() || !isEnabled(move))) {
            return;
        }
        // Montado o durmiendo no hay dash ni esquive (el cliente ya no deja: así nadie va invulnerable a caballo)
        if ((move.isDash() || move.isDodge()) && (player.isPassenger() || player.isSleeping())) {
            return;
        }
        // Los del vuelo, solo volando en creativo; en el agua, el esquive y el dash de lado, hacia atrás, hacia arriba o hacia abajo también son los del vuelo
        boolean inWater = player.isInWater() && !player.getAbilities().flying && (move == Move.FLY_DASH ? Config.SWIM_DASH.get() : Config.SWIM_DODGE.get());
        if (move.isFlight() && !inWater && (!player.getAbilities().flying || !Config.FLIGHT_MOVES.get())) {
            return;
        }
        if (move == Move.FAST_SPRINT_START || move == Move.FAST_SPRINT_END) {
            // Correr rápido: la velocidad la pone el cliente (él mueve al jugador). Aquí solo se avisa a los demás para que vean los
            // brazos de dibujo animado (el final se manda siempre, para que nadie se quede con ellos)
            if (move == Move.FAST_SPRINT_END || Config.FAST_SPRINT.get()) {
                PacketDistributor.sendToPlayersTrackingEntity(player, new MoveAnimPayload(player.getId(), move.ordinal()));
            }
            // Y gasta un poco más de comida que correr normal (ExtraExhaustion)
            ExtraExhaustion.setFastSprint(player, move == Move.FAST_SPRINT_START && Config.FAST_SPRINT.get());
            return;
        }
        if (move == Move.FAST_ROW_START || move == Move.FAST_ROW_END) {
            // Remo rápido: la barca la mueve el cliente que la conduce; aquí se cobra la comida y se avisa a los demás (ExtraExhaustion)
            ExtraExhaustion.setFastRow(player, move == Move.FAST_ROW_START);
            return;
        }
        if (move == Move.SWIM_FAST_START || move == Move.SWIM_FAST_END) {
            // Solo avisos: no hay animación (la de nadar la deduce cada cliente de si el jugador "nada")
            PlayerStates.setFastSwim(player, move == Move.SWIM_FAST_START && Config.SWIM_SPRINT_ONCE.get() && player.isInWater()
                    && !player.isPassenger());
            return;
        }
        if (move == Move.SWIM_DASH || move == Move.DOLPHIN_LEAP || move == Move.FLY_DASH && inWater) {
            // El impulso lo mueve el cliente: aquí solo se valida lo justo (que esté en el agua y que no llegue una ráfaga de avisos) para
            // no animar ni sonar de más, y se avisa a los demás
            Integer last = LAST_SWIM_DASH.get(player);
            if (!Config.SWIM_DASH.get() || !player.isInWater() || player.isPassenger() || player.getAbilities().flying
                    || (move == Move.DOLPHIN_LEAP && !Config.SWIM_DOLPHIN.get())
                    || (last != null && now - last < SWIM_DASH_MIN_GAP_TICKS)) {
                return;
            }
            LAST_SWIM_DASH.put(player, now);
            player.causeFoodExhaustion(0.05f);
            // Saltar fuera del agua y volver a caer en ella no hace daño, pero sí en tierra: lo caído hasta ahora no cuenta
            player.resetFallDistance();
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    move == Move.DOLPHIN_LEAP ? SoundEvents.PLAYER_SPLASH_HIGH_SPEED : SoundEvents.PLAYER_SWIM, SoundSource.PLAYERS,
                    move == Move.DOLPHIN_LEAP ? 0.8f : 0.7f, 0.9f + player.getRandom().nextFloat() * 0.2f);
            PacketDistributor.sendToPlayersTrackingEntity(player, new MoveAnimPayload(player.getId(), move.ordinal()));
            return;
        }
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
            if (move == Move.FLY_DASH) {
                // El impulso en el aire: una ráfaga grave que se oye desde lejos
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WIND_CHARGE_BURST.value(),
                        SoundSource.PLAYERS, 0.9f, 0.7f + player.getRandom().nextFloat() * 0.1f);
            }
            if (ExtraExhaustion.isFastSprinting(player) && Config.FAST_SPRINT_DASH_MULTIPLIER.get() > 1.0) {
                // Dash potenciado (corriendo rápido): el impulso extra lo pone su cliente; aquí, un golpe de aire más grave y fuerte y
                // algo más de cansancio
                player.causeFoodExhaustion(0.1f);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                        SoundSource.PLAYERS, 0.7f, 0.55f + player.getRandom().nextFloat() * 0.1f);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                        SoundSource.PLAYERS, 0.35f, 1.3f);
            }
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
        }
        if (move == Move.WALL_SLIDE || move == Move.WALL_SLIDE_END) {
            // Deslizándose no acumula caída (el servidor la reinicia cada tick, como al escalar)
            player.resetFallDistance();
            PlayerStates.setClimbing(player, move == Move.WALL_SLIDE);
        }
        if (move.isClimb() || move == Move.CLIMB_END) {
            player.resetFallDistance();
            PlayerStates.setClimbing(player, move != Move.CLIMB_END);
            if (move == Move.CLIMB_UP || move == Move.LEDGE_MANTLE) {
                player.causeFoodExhaustion(0.15f);
            }
        }
        if (move.isWallRun() || move == Move.WALL_JUMP || move == Move.WALL_JUMP_ALT || move == Move.CLING_JUMP || move == Move.WALL_RUN_END) {
            // Pegarse a la pared frena la caída: lo caído antes ya no hace daño al aterrizar
            player.resetFallDistance();
            if (move != Move.WALL_RUN_END) {
                player.causeFoodExhaustion(0.1f);
            }
            // Saltos entre paredes y desde la pared: una estela sutil de polvo en el pie al despegar y un roce suave (lo ven todos)
            if ((move == Move.WALL_JUMP || move == Move.WALL_JUMP_ALT || move == Move.CLING_JUMP)
                    && player.level() instanceof net.minecraft.server.level.ServerLevel server) {
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, player.getX(), player.getY() + 0.25, player.getZ(), 5, 0.15, 0.1,
                        0.15, 0.01);
                server.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WOOL_STEP, SoundSource.PLAYERS, 0.45f,
                        1.3f + player.getRandom().nextFloat() * 0.2f);
            }
        }
        if (move == Move.DOOR_BASH && !bashDoor(player, now)) {
            // No había puerta (o no toca): ni se abre ni lo ven los demás
            return;
        }
        if (move == Move.TRIP) {
            // Tropezar corriendo con hambre: el golpe contra el suelo, polvo del bloque y el quejido (sin daño)
            if (!Config.HUNGRY_SPRINT.get() || player.getFoodData().getFoodLevel() > HungerSync.HUNGRY_FOOD) {
                return;
            }
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_SMALL_FALL, SoundSource.PLAYERS, 1.0f,
                    0.8f);
            net.minecraft.world.level.block.state.BlockState ground = player.getBlockStateOn();
            if (!ground.isAir()) {
                Vec3 ahead = Vec3.directionFromRotation(0.0f, player.getYRot()).scale(0.9);
                player.serverLevel().sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK,
                        ground), player.getX() + ahead.x, player.getY() + 0.05, player.getZ() + ahead.z, 18, 0.4, 0.05, 0.4, 0.1);
            }
            VoiceCompat.hardLanding(player);
        }
        if (move == Move.FENCE_VAULT) {
            // Salto de valla: no acumula caída, y suena la ropa y la mano al apoyarse (para todos los que están cerca)
            player.resetFallDistance();
            player.causeFoodExhaustion(0.05f);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 1.3f);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.WOOD_STEP,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 1.1f);
            if (player.level() instanceof net.minecraft.server.level.ServerLevel server) {
                server.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE, player.getX(), player.getY() + 0.9, player.getZ(), 2, 0.25, 0.1,
                        0.25, 0.01);
            }
        }
        if (move == Move.GROUND_POUND) {
            GroundPoundServer.start(player, now);
        }
        if (move == Move.GROUND_POUND_LAND && !GroundPoundServer.land(player)) {
            return;
        }
        if (move == Move.DODGE_BALL) {
            // La bola: un salto más, con el silbido del giro
            player.resetFallDistance();
            player.causeFoodExhaustion(0.1f);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.4f,
                    1.7f + player.getRandom().nextFloat() * 0.15f);
        }
        if (move == Move.DOUBLE_JUMP) {
            // El segundo salto frena la caída: lo que se había caído hasta ahora ya no hace daño al aterrizar
            player.resetFallDistance();
            player.causeFoodExhaustion(0.1f);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE,
                    SoundSource.PLAYERS, 0.5f, 1.3f + player.getRandom().nextFloat() * 0.2f);
            // Ya no hay nubecillas de Minecraft: cada jugador dibuja en su ordenador las rachas de viento (WindFx)
        }
        if (move == Move.CANNONBALL_SPLASH) {
            if (!Config.CANNONBALL.get()) {
                return;
            }
            // La bomba en el agua: un chapuzón fuerte que oyen todos (las gotas las dibuja cada ordenador, JumpFx)
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED,
                    SoundSource.PLAYERS, 1.4f, 0.8f + player.getRandom().nextFloat() * 0.15f);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GENERIC_SPLASH,
                    SoundSource.PLAYERS, 1.0f, 0.6f);
        }
        // Los demás jugadores que tienen a este a la vista ven su animación (él ya la ve en su pantalla)
        PacketDistributor.sendToPlayersTrackingEntity(player, new MoveAnimPayload(player.getId(), move.ordinal()));
    }

    // Abre de un golpe la puerta de madera que tiene delante. Su ordenador ya la abrió en su pantalla para no chocar: si aquí
    // no se encuentra (o no toca), se le reenvían las puertas de alrededor tal como están de verdad, para que vuelvan a su sitio
    private static boolean bashDoor(ServerPlayer player, int now) {
        Integer last = LAST_DOOR_BASH.get(player);
        Vec3 forward = Vec3.directionFromRotation(0.0f, player.getYRot());
        // Algo más de alcance que en su ordenador: aquí el jugador va un poco por detrás (lo que tardan los mensajes)
        BlockPos door = Config.DOOR_BASH.get() && (last == null || now - last >= DOOR_BASH_MIN_GAP_TICKS)
                ? DoorBash.findDoor(player.level(), player.position(), forward, 1.6) : null;
        // (en la zona de aparición protegida no se tocan)
        if (door != null && !player.level().mayInteract(player, door)) {
            door = null;
        }
        if (door == null) {
            // ¿Una ventana? Se rompe y suelta lo que era (el cristal normal no suelta nada)
            BlockPos glass = Config.DOOR_BASH.get() && (last == null || now - last >= DOOR_BASH_MIN_GAP_TICKS)
                    ? DoorBash.findGlass(player.level(), player.position(), forward, 1.6) : null;
            if (glass != null) {
                LAST_DOOR_BASH.put(player, now);
                return DoorBash.breakGlass(player, player.level(), glass);
            }
            BlockPos center = player.blockPosition();
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, -1, -3), center.offset(3, 2, 3))) {
                if (player.level().getBlockState(pos).getBlock() instanceof DoorBlock || DoorBash.isGlass(player.level().getBlockState(pos))) {
                    // (betweenClosed reutiliza la misma posición en cada vuelta: el mensaje necesita su propia copia)
                    player.connection.send(new ClientboundBlockUpdatePacket(player.level(), pos.immutable()));
                }
            }
            return false;
        }
        LAST_DOOR_BASH.put(player, now);
        DoorBash.open(player, player.level(), door);
        // El golpe: el ruido de un zombi aporreando una puerta de madera, más flojo
        player.level().playSound(null, door, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.BLOCKS, 0.5f,
                1.1f + player.getRandom().nextFloat() * 0.2f);
        return true;
    }
}
