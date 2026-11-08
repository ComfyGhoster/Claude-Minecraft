package com.comfyghoster.comfysmovements.client;

import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

// Pone las animaciones de los movimientos en los jugadores (el tuyo y los de los demás en multijugador) usando
// Player Animator, la misma librería que usa Emotecraft. Solo existe en el cliente.
public final class MoveAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "moves");
    // Prioridad de la capa: cuanto mayor, más "por encima" de otras animaciones. Por encima de los gestos de
    // Comfy's Companions (800) y por debajo de los bailes de Emotecraft (1000)
    private static final int LAYER_PRIORITY = 900;
    private static final int FADE_IN_TICKS = 2;
    private static final int FADE_OUT_TICKS = 4;
    // Margen al empezar antes de mirar si ya aterrizó (en el tick del impulso el personaje aún toca el suelo)
    private static final int LANDING_GRACE_TICKS = 3;
    // Seguridad: una pose "hasta aterrizar" no dura más de 15 s (por si algo raro impide detectar el aterrizaje)
    private static final int MAX_HOLD_TICKS = 300;
    // Por debajo de esta velocidad (bloques por tick) se da por terminado el deslizamiento
    private static final double SLIDE_MIN_SPEED = 0.15;
    // Corriendo por la pared, un paso cada tantos ticks
    private static final int WALL_STEP_TICKS = 4;
    // Deslizándose pared abajo: polvo y roce cada tantos ticks
    private static final int WALL_SLIDE_FX_TICKS = 3;

    private record Active(Move move, long startTick) {
    }

    // Movimiento que está animando cada jugador ahora mismo
    private static final Map<AbstractClientPlayer, Active> ACTIVE = new WeakHashMap<>();
    private static long ticks;

    private MoveAnimator() {
    }

    // Se llama una vez al arrancar: crea la capa de animación para cada jugador que aparezca en el mundo
    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, player -> new ModifierLayer<>());
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    public static void play(AbstractClientPlayer player, Move move) {
        // Los avisos de "fin" no son animaciones: terminan la suya si sigue puesta
        if (move == Move.WALL_RUN_END || move == Move.SLIDE_END || move == Move.CLIMB_END || move == Move.WALL_SLIDE_END) {
            Active active = ACTIVE.get(player);
            boolean matches = active != null && switch (move) {
                case WALL_RUN_END -> active.move().isWallRun();
                case SLIDE_END -> active.move() == Move.SLIDE;
                case WALL_SLIDE_END -> active.move() == Move.WALL_SLIDE;
                default -> active.move().isClimb();
            };
            if (matches) {
                stop(player);
            }
            return;
        }
        ModifierLayer<IAnimation> layer = layerOf(player);
        KeyframeAnimation animation = MoveAnimations.get(move);
        if (layer == null || animation == null) {
            return;
        }
        KeyframeAnimationPlayer animationPlayer = new KeyframeAnimationPlayer(animation);
        if (MoveAnimations.startsWithSpin(move)) {
            layer.setAnimation(animationPlayer);
        } else {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_IN_TICKS, Ease.OUTQUAD), animationPlayer);
        }
        ACTIVE.put(player, new Active(move, ticks));
    }

    // Cada tick (lo llama MovementController): termina las animaciones con un fundido suave. Las de duración fija, al
    // acabar; las que se mantienen (salto largo, zambullida, clavado), al tocar el suelo, el agua, una escalera...
    public static void tick() {
        ticks++;
        for (Map.Entry<AbstractClientPlayer, Active> entry : new ArrayList<>(ACTIVE.entrySet())) {
            AbstractClientPlayer player = entry.getKey();
            Active active = entry.getValue();
            if (player.isRemoved()) {
                ACTIVE.remove(player);
                continue;
            }
            long elapsed = ticks - active.startTick();
            if (active.move().isWallRun() && elapsed % WALL_STEP_TICKS == 0) {
                wallStep(player);
            }
            if (active.move() == Move.WALL_SLIDE && elapsed % WALL_SLIDE_FX_TICKS == 0) {
                wallSlideFx(player);
            }
            boolean finished;
            if (active.move() == Move.SLIDE) {
                // El deslizamiento dura lo que dure en movimiento (así se ve bien también en los demás jugadores)
                finished = (elapsed >= LANDING_GRACE_TICKS && !isSliding(player)) || elapsed >= MAX_HOLD_TICKS;
            } else if (active.move().holdsUntilLanding()) {
                // Agarrado a la pared se puede estar mucho rato: ahí no hay límite (termina con CLIMB_END o al tocar el suelo)
                finished = (elapsed >= LANDING_GRACE_TICKS && hasLanded(player))
                        || (elapsed >= MAX_HOLD_TICKS && !active.move().isClimb());
            } else {
                finished = elapsed >= MoveAnimations.lengthTicks(active.move()) - FADE_OUT_TICKS;
            }
            if (finished) {
                stop(player);
            }
        }
    }

    // ¿Tiene ahora mismo una animación de movimiento puesta (contando el fundido de salida)? Lo pregunta EmfCompat
    public static boolean isAnimating(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    // Para Comfy's Pack (el retrato del HUD, por reflexión: NO renombrar): ¿está ahora en la animación de la caída fuerte? Es una de las
    // pocas animaciones de Movements que el retrato enseña (las demás, como la zambullida, la escalada o el dash, lo sacarían de lugar)
    public static boolean isHardLanding(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active != null && active.move() == Move.HARD_LANDING;
    }

    public static void stop(AbstractClientPlayer player) {
        ACTIVE.remove(player);
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
        }
    }

    // Un paso sobre la pared, con el sonido de su bloque (piedra, madera...). Lo oye cada jugador en su ordenador, igual
    // que ve la animación: busca un bloque sólido justo al lado del jugador, a media altura
    private static void wallStep(AbstractClientPlayer player) {
        Level level = player.level();
        BlockPos middle = BlockPos.containing(player.getX(), player.getY() + 0.5, player.getZ());
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos pos = middle.relative(direction);
            BlockState state = level.getBlockState(pos);
            if (state.isCollisionShapeFullBlock(level, pos)) {
                SoundType sound = state.getSoundType();
                level.playLocalSound(player.getX(), player.getY(), player.getZ(), sound.getStepSound(), SoundSource.PLAYERS,
                        sound.getVolume() * 0.3f, sound.getPitch(), false);
                return;
            }
        }
    }

    // Sigue deslizándose si va por el suelo a buena velocidad (en bloques por tick; andando es ~0,1 y corriendo ~0,28)
    // Deslizándose pared abajo: polvo del bloque donde roza con las manos y un roce suave. Se mira el bloque que tiene
    // delante (el jugador está de cara a la pared), a la altura de las manos
    private static void wallSlideFx(AbstractClientPlayer player) {
        Level level = player.level();
        float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
        double forwardX = -Mth.sin(yaw);
        double forwardZ = Mth.cos(yaw);
        BlockPos pos = BlockPos.containing(player.getX() + forwardX * 0.65, player.getY() + 1.4, player.getZ() + forwardZ * 0.65);
        BlockState state = level.getBlockState(pos);
        if (!state.isCollisionShapeFullBlock(level, pos)) {
            return;
        }
        BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, state);
        for (int i = 0; i < 2; i++) {
            level.addParticle(dust, player.getX() + forwardX * 0.35 + (level.random.nextDouble() - 0.5) * 0.5,
                    player.getY() + 1.5 + level.random.nextDouble() * 0.3, player.getZ() + forwardZ * 0.35 + (level.random.nextDouble() - 0.5) * 0.5,
                    0.0, 0.0, 0.0);
        }
        SoundType sound = state.getSoundType();
        level.playLocalSound(player.getX(), player.getY() + 1.4, player.getZ(), sound.getHitSound(), SoundSource.PLAYERS,
                sound.getVolume() * 0.15f, sound.getPitch() * 0.8f, false);
    }

    private static boolean isSliding(AbstractClientPlayer player) {
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        return player.onGround() && dx * dx + dz * dz >= SLIDE_MIN_SPEED * SLIDE_MIN_SPEED;
    }

    private static boolean hasLanded(AbstractClientPlayer player) {
        return player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable() || player.isFallFlying()
                || player.isPassenger() || player.getAbilities().flying;
    }
}
