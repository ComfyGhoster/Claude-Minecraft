package com.comfyghoster.comfysmovements.client;

import java.util.ArrayList;
import java.util.Map;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.SpeedModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import com.comfyghoster.comfysmovements.PlayerMaps;
import com.comfyghoster.comfysmovements.PlayerStates;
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
    // Levantarse tras frenar del todo un deslizamiento: despacio (si se corta con velocidad, al saltar o atacar, el fundido corto de siempre)
    private static final int SLIDE_GET_UP_TICKS = 9;
    private static final double SLIDE_STOPPED_SPEED = 0.12;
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
    // Lo mínimo que dura la animación de un salto antes de poder cortarse al aterrizar
    private static final int JUMP_MIN_TICKS = 4;

    // freezeAt/freezeEnd: entre esos ticks la animación se queda congelada (el "impact frame" de un golpe); -1 = nunca
    // move: el movimiento de verdad; look: el que se dibuja (casi siempre el mismo: ver lookOf)
    private record Active(Move move, Move look, long startTick, long freezeAt, long freezeEnd) {
        long frozenTicks(long now) {
            return freezeAt < 0 || now <= freezeAt ? 0 : Math.min(now, freezeEnd) - freezeAt;
        }
    }

    // El golpe a una puerta: el brazo llega 2 ticks después de empezar y ahí se congela 2 ticks (lo mismo en
    // MovementController, que para al jugador en seco, y en WindFx, que pone el destello)
    public static final int DOOR_IMPACT_DELAY_TICKS = 2;
    public static final int DOOR_IMPACT_FREEZE_TICKS = 2;

    // Movimiento que está animando cada jugador ahora mismo
    // Desde qué altura empezó cada uno el trasero al suelo
    private static final Map<AbstractClientPlayer, Double> POUND_FROM = PlayerMaps.create();
    private static final Map<AbstractClientPlayer, Active> ACTIVE = PlayerMaps.create();
    // La velocidad de la animación de cada jugador (0 = congelada)
    private static final Map<AbstractClientPlayer, SpeedModifier> SPEEDS = PlayerMaps.create();
    // Cuánto mandan las piernas de la animación sobre lo que hay debajo (los pasos de StepAnimator): ver LegBlend
    private static final Map<AbstractClientPlayer, LegBlend> LEG_BLENDS = PlayerMaps.create();
    // Fundido de entrada de los aterrizajes anticipados (vienen de la pose de caer o del salto: más largo, para que no se note el cambio)
    private static final int EARLY_FADE_IN_TICKS = MoveAnimations.PREP_TICKS;
    private static long ticks;

    private MoveAnimator() {
    }

    // Se llama una vez al arrancar: crea la capa de animación para cada jugador que aparezca en el mundo
    public static void registerLayer() {
        // Con un control de velocidad, para poder congelar la animación en el impacto de un golpe
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, player -> {
            SpeedModifier speed = new SpeedModifier(1.0f);
            SPEEDS.put(player, speed);
            LegBlend legs = new LegBlend();
            LEG_BLENDS.put(player, legs);
            return new ModifierLayer<>(null, speed, legs, new SlideBrake(player));
        });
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
                stop(player, move == Move.SLIDE_END && speedOf(player) < SLIDE_STOPPED_SPEED ? SLIDE_GET_UP_TICKS : FADE_OUT_TICKS);
            }
            return;
        }
        if (move == Move.SWIM_FAST_START || move == Move.SWIM_FAST_END) {
            return;
        }
        if (move == Move.CANNONBALL_SPLASH) {
            // La bomba llega al agua: la salpicadura (cada ordenador la dibuja) y fuera la pose de bola
            JumpFx.splash(player);
            Active active = ACTIVE.get(player);
            if (active != null && active.move() == Move.CANNONBALL) {
                stop(player);
            }
            return;
        }
        if (move == Move.SWIM_DASH || move == Move.DOLPHIN_LEAP) {
            // El nado tiene su propia capa (SwimAnimator, procedural) y sus propios efectos (SwimFx): no usa fotogramas clave
            SwimAnimator.onMove(player, move);
            SwimFx.onMove(player, move);
            return;
        }
        if (move.isFlight()) {
            // Volando en creativo: su capa, calculada sobre la postura del vuelo
            FlyMoveLayer.play(player, move);
            return;
        }
        if (move == Move.GROUND_POUND) {
            POUND_FROM.put(player, player.getY());
        }
        if (move.isDash() || move == Move.GROUND_POUND || move == Move.DODGE_BALL) {
            // El viento del dash (y el del trasero al suelo y la bola): ondas, rachas, niebla y fantasmas (el tuyo y el de los demás)
            DashWindFx.start(player, move);
        }
        if (move.isJump() && TridentJump.holds(player)) {
            TridentJump.plant(player);
        }
        if (move == Move.DOUBLE_JUMP && TridentJump.holds(player)) {
            TridentJump.slash(player);
        } else if (move == Move.DOUBLE_JUMP || move == Move.WALL_BACKFLIP) {
            // Las rachas de viento del empujón (en vez de las nubecillas de Minecraft)
            WindFx.doubleJump(player);
        } else if (move == Move.DOOR_BASH) {
            // El destello del golpe en la puerta, como el de los golpes de Comfy's Combat (un poco después: al llegar el brazo)
            WindFx.doorBash(player);
        } else if (move == Move.GROUND_POUND_LAND) {
            WindFx.groundPound(player);
            Double from = POUND_FROM.remove(player);
            if (com.comfyghoster.comfysmovements.Config.GROUND_POUND_BLOCKS.get()) {
                // Los bloques saltan en una onda, como con el mazo: cuanto más ha caído, más altos y más lejos
                double power = Mth.clamp(((from == null ? player.getY() : from) - player.getY()) / 10.0, 0.0, 1.0);
                com.comfyghoster.comfyscore.api.client.GroundWave.add((net.minecraft.client.multiplayer.ClientLevel) player.level(), player.position(),
                        3.0 + 2.5 * power, 0.9, 0.4 + 0.45 * power);
            }
        }
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (move == Move.DODGE_BALL) {
            // La dibuja BallAnimator, partiendo de la pose del esquive que lleve (sin fotogramas clave)
            if (layer != null && com.comfyghoster.comfysmovements.Config.animationEnabled(move)) {
                Active dodge = ACTIVE.get(player);
                BallAnimator.start(player, dodge == null ? Move.DODGE_FORWARD : dodge.move());
                stop(player);
                ACTIVE.put(player, new Active(move, move, ticks, -1, -1));
            }
            return;
        }
        Move look = lookOf(player, move);
        KeyframeAnimation animation = MoveAnimations.get(look);
        // (apagada en los ajustes de Animaciones: el movimiento funciona igual, pero sin su animación)
        if (layer == null || animation == null || !com.comfyghoster.comfysmovements.Config.animationEnabled(move)) {
            return;
        }
        KeyframeAnimationPlayer animationPlayer = new KeyframeAnimationPlayer(animation);
        if (MoveAnimations.startsWithSpin(look)) {
            layer.setAnimation(animationPlayer);
        } else {
            int fadeIn = move.isEarlyLanding() ? EARLY_FADE_IN_TICKS : FADE_IN_TICKS;
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeIn, move.isEarlyLanding() ? Ease.INOUTSINE : Ease.OUTQUAD),
                    animationPlayer);
        }
        setSpeed(player, 1.0f);
        if (move == Move.DOOR_BASH) {
            long freezeAt = ticks + DOOR_IMPACT_DELAY_TICKS;
            ACTIVE.put(player, new Active(move, look, ticks, freezeAt, freezeAt + DOOR_IMPACT_FREEZE_TICKS));
        } else {
            ACTIVE.put(player, new Active(move, look, ticks, -1, -1));
        }
    }

    // La animación que se dibuja para un movimiento. Esquivar hacia atrás se ve igual que el dash hacia atrás de ese momento: en el
    // suelo, la voltereta apoyando las manos (si está activada en los ajustes); en el aire, el dash corto hacia atrás. Solo cambia el
    // dibujo: para el servidor sigue siendo un esquive (con su invulnerabilidad y su esquive perfecto)
    private static Move lookOf(AbstractClientPlayer player, Move move) {
        if (move == Move.DODGE_BACK) {
            return player.onGround() && com.comfyghoster.comfysmovements.Config.BACK_HANDSPRING.get() ? Move.BACK_HANDSPRING : Move.DASH_BACK;
        }
        if (TridentJump.holds(player) && (move == Move.DOUBLE_JUMP || move.isJump() && TridentJump.isPlanted(player))) {
            return TridentJump.look(player, move);
        }
        return move;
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
            // El impact frame: congelada entre freezeAt y freezeEnd (y ese rato no cuenta para su duración)
            boolean frozen = active.freezeAt() >= 0 && ticks >= active.freezeAt() && ticks < active.freezeEnd();
            setSpeed(player, frozen ? 0.0f : 1.0f);
            long elapsed = ticks - active.startTick() - active.frozenTicks(ticks);
            if (active.move().isWallRun() && elapsed % WALL_STEP_TICKS == 0) {
                wallStep(player);
            }
            if (active.move() == Move.WALL_SLIDE && elapsed % WALL_SLIDE_FX_TICKS == 0) {
                wallSlideFx(player);
            }
            if (active.move() == Move.SLIDE) {
                slideFx(player);
            }
            boolean finished;
            if (active.move() == Move.SLIDE) {
                // El deslizamiento dura lo que dure en movimiento (así se ve bien también en los demás jugadores)
                finished = (elapsed >= LANDING_GRACE_TICKS && !isSliding(player))
                        || (elapsed >= MAX_HOLD_TICKS && !PlayerStates.isSliding(player));
            } else if (active.move().holdsUntilLanding()) {
                // Agarrado a la pared se puede estar mucho rato: ahí no hay límite (termina con CLIMB_END o al tocar el suelo)
                finished = (elapsed >= LANDING_GRACE_TICKS && hasLanded(player))
                        || (elapsed >= MAX_HOLD_TICKS && !active.move().isClimb());
            } else {
                finished = elapsed >= MoveAnimations.lengthTicks(active.look()) - FADE_OUT_TICKS
                        // (un salto se corta al aterrizar: si sube a un bloque, el vuelo es más corto que la animación)
                        || (active.move().isJump() && elapsed >= JUMP_MIN_TICKS && hasLanded(player));
            }
            if (finished) {
                stop(player);
            }
        }
        updateLegBlends();
        FloorGuard.tickAll();
        BallAnimator.tickAll();
    }

    // Cada tick: el peso de las piernas de cada jugador (ver LegBlend). Con cualquier animación mandan del todo, salvo al aterrizar EN
    // MARCHA: entonces, a partir del golpe, las piernas absorben un instante y enseguida vuelven a dar los pasos de andar o correr
    private static void updateLegBlends() {
        for (Map.Entry<AbstractClientPlayer, LegBlend> entry : LEG_BLENDS.entrySet()) {
            AbstractClientPlayer player = entry.getKey();
            LegBlend blend = entry.getValue();
            Active active = ACTIVE.get(player);
            float target = 1.0f;
            if (active != null && active.move().isLanding()) {
                long elapsed = ticks - active.startTick();
                long contact = active.move().isEarlyLanding() ? MoveAnimations.PREP_TICKS : 0;
                double dx = player.getX() - player.xo;
                double dz = player.getZ() - player.zo;
                // (andando va a unos 0,2 bloques por tick y corriendo a 0,28; parado, nada: entonces el aterrizaje entero)
                float moving = Mth.clamp((float) ((Math.sqrt(dx * dx + dz * dz) - 0.06) / 0.12), 0.0f, 1.0f);
                if (elapsed >= contact) {
                    // Tras el golpe: un 60 % al principio que baja hasta 0 en unos 5 ticks
                    float after = Mth.clamp(0.6f - 0.12f * (elapsed - contact), 0.0f, 0.6f);
                    target = Mth.lerp(moving, 1.0f, after);
                }
            }
            blend.tick(target);
        }
    }

    // Cuánto lleva puesta la animación de este jugador (ticks; -1 si no tiene ninguna)
    public static long elapsed(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active == null ? -1 : ticks - active.startTick();
    }

    // Mezcla las PIERNAS (y la altura de la cadera) de la animación con lo que hay debajo (los pasos de StepAnimator, las piernas normales):
    // peso 1 = la animación, 0 = lo de debajo. Se interpola entre ticks, sin saltos
    private static final class LegBlend extends dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier {
        private float weight = 1.0f;
        private float weightOld = 1.0f;

        void tick(float target) {
            weightOld = weight;
            // (sube y baja suave: así el paso de "manda el aterrizaje" a "mandan los pasos" no da tirones)
            weight += (target - weight) * 0.5f;
            if (Math.abs(target - weight) < 0.01f) {
                weight = target;
            }
        }

        @Override
        public dev.kosmx.playerAnim.core.util.Vec3f get3DTransform(String modelName, dev.kosmx.playerAnim.api.TransformType type,
                float tickDelta, dev.kosmx.playerAnim.core.util.Vec3f value0) {
            dev.kosmx.playerAnim.core.util.Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
            boolean leg = "rightLeg".equals(modelName) || "leftLeg".equals(modelName);
            boolean hip = "body".equals(modelName) && type == dev.kosmx.playerAnim.api.TransformType.POSITION;
            if (!leg && !hip) {
                return value;
            }
            // Si la animación no fija la altura del cuerpo, Player Animator deja pasar la de debajo (la bajada de cadera de los pasos), pero
            // con las piernas de la animación, que están hechas para la altura normal: los pies se hundían en el suelo. Cuenta como altura 0
            if (hip && value.getY() == value0.getY()) {
                value = new dev.kosmx.playerAnim.core.util.Vec3f(value.getX(), 0.0f, value.getZ());
            }
            float w = Mth.lerp(tickDelta, weightOld, weight);
            if (w >= 0.999f) {
                return value;
            }
            return new dev.kosmx.playerAnim.core.util.Vec3f(Mth.lerp(w, value0.getX(), value.getX()), Mth.lerp(w, value0.getY(), value.getY()),
                    Mth.lerp(w, value0.getZ(), value.getZ()));
        }
    }

    // EL FRENADO DEL DESLIZAMIENTO: según pierde velocidad, el cuerpo se incorpora un poco y dobla las rodillas para clavar los pies. Se
    // calcula con la velocidad que se ve, así vale igual para los demás jugadores
    private static final class SlideBrake extends dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier {
        private static final float START_SPEED = 0.2f;
        private static final float END_SPEED = 0.04f;
        private final AbstractClientPlayer player;
        private float weight;
        private float weightOld;

        SlideBrake(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public void tick() {
            super.tick();
            weightOld = weight;
            Move move = current(player);
            if (move == Move.SLIDE && elapsed(player) > LANDING_GRACE_TICKS) {
                float target = Mth.clamp((START_SPEED - (float) speedOf(player)) / (START_SPEED - END_SPEED), 0.0f, 1.0f);
                weight += (target - weight) * 0.5f;
            } else {
                // (levantándose: se va con el fundido; con otro movimiento, enseguida)
                weight = Math.max(0.0f, weight - (move == null ? 1.0f / SLIDE_GET_UP_TICKS : 0.34f));
            }
        }

        @Override
        public dev.kosmx.playerAnim.core.util.Vec3f get3DTransform(String modelName, dev.kosmx.playerAnim.api.TransformType type,
                float tickDelta, dev.kosmx.playerAnim.core.util.Vec3f value0) {
            dev.kosmx.playerAnim.core.util.Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
            float w = Mth.lerp(tickDelta, weightOld, weight);
            if (w <= 0.001f) {
                return value;
            }
            if (type == dev.kosmx.playerAnim.api.TransformType.ROTATION && "body".equals(modelName)) {
                return new dev.kosmx.playerAnim.core.util.Vec3f(value.getX() * (1.0f - 0.22f * w), value.getY(), value.getZ());
            }
            if (type == dev.kosmx.playerAnim.api.TransformType.BEND) {
                float knee = "leftLeg".equals(modelName) ? 18.0f : "rightLeg".equals(modelName) ? 30.0f : 0.0f;
                if (knee > 0.0f) {
                    return new dev.kosmx.playerAnim.core.util.Vec3f(value.getX(), value.getY() + knee * w * Mth.DEG_TO_RAD, value.getZ());
                }
            }
            return value;
        }
    }

    // El movimiento que está animando ahora (null si ninguno)
    // Ticks que lleva el movimiento de ahora
    static long age(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active == null ? 0L : ticks - active.startTick();
    }

    static Move look(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active == null ? null : active.look();
    }

    public static Move current(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active == null ? null : active.move();
    }

    // ¿Tiene ahora mismo una animación de movimiento puesta (contando el fundido de salida)? Lo pregunta la compatibilidad con EMF de Comfy's Core
    public static boolean isAnimating(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        return layer != null && layer.isActive() || BallAnimator.isRolling(player) || FlyMoveLayer.isAnimating(player);
    }

    // ¿Está en un dash, un esquive, la bola o el trasero al suelo? Mientras, lo que lleve en las manos (el arco tensado de Comfy's Animations) deja ver
    // ese movimiento. Los que duran hasta caer, solo al principio: luego, en pleno vuelo, se puede volver a apuntar
    static boolean isDashing(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        if (active == null) {
            return BallAnimator.isRolling(player) || FlyMoveLayer.isAnimating(player);
        }
        Move move = active.move();
        return switch (move) {
            case DODGE_BALL, GROUND_POUND, GROUND_POUND_LAND, DIVE_ROLL, BREAKFALL, WALL_BACKFLIP -> true;
            default -> move.isDodge() || move.isDash() && (!move.holdsUntilLanding() || ticks - active.startTick() < DASH_LOOK_TICKS);
        };
    }

    private static final int DASH_LOOK_TICKS = 14;

    // Para Comfy's Combat (por reflexión: NO renombrar): ¿está haciendo una acción de verdad (dash, esquive, salto...)? Las poses pasivas
    // de caer y aterrizar no cuentan: si no, caer mientras se carga el giro contaría como un esquive
    public static boolean isActing(AbstractClientPlayer player) {
        if (!isAnimating(player)) {
            return false;
        }
        Active active = ACTIVE.get(player);
        if (active == null) {
            return true;
        }
        return switch (active.move()) {
            case FALLING, CANNONBALL, FALL_GLIDE, LAND_LIGHT, LAND_SOFT, LAND_HEAVY, LAND_LIGHT_EARLY, LAND_SOFT_EARLY, LAND_HEAVY_EARLY -> false;
            default -> true;
        };
    }

    // Para Comfy's HUD (el retrato del HUD, por reflexión: NO renombrar): ¿está ahora en la animación de la caída fuerte? Es una de las
    // pocas animaciones de Movements que el retrato enseña (las demás, como la zambullida, la escalada o el dash, lo sacarían de lugar)
    public static boolean isHardLanding(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active != null && active.move() == Move.HARD_LANDING;
    }

    private static void setSpeed(AbstractClientPlayer player, float value) {
        SpeedModifier speed = SPEEDS.get(player);
        if (speed != null) {
            speed.speed = value;
        }
    }

    public static void stop(AbstractClientPlayer player) {
        stop(player, FADE_OUT_TICKS);
    }

    private static double speedOf(AbstractClientPlayer player) {
        return Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
    }

    private static void stop(AbstractClientPlayer player, int fadeTicks) {
        ACTIVE.remove(player);
        setSpeed(player, 1.0f);
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeTicks, Ease.INOUTSINE), null);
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

    // Deslizándose: polvo del bloque que pisa, que sale hacia atrás y arriba, y rachas de viento (nubecillas que se quedan atrás)
    private static void slideFx(AbstractClientPlayer player) {
        Level level = player.level();
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        double speed = Math.sqrt(dx * dx + dz * dz);
        if (speed < 0.08) {
            return;
        }
        double bx = -dx / speed;
        double bz = -dz / speed;
        BlockState below = level.getBlockState(BlockPos.containing(player.getX(), player.getY() - 0.2, player.getZ()));
        var random = level.random;
        if (!below.isAir()) {
            BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, below);
            for (int i = 0; i < 3; i++) {
                level.addParticle(dust, player.getX() + (random.nextDouble() - 0.5) * 0.5 + bx * 0.2, player.getY() + 0.1,
                        player.getZ() + (random.nextDouble() - 0.5) * 0.5 + bz * 0.2, bx * 0.18 + (random.nextDouble() - 0.5) * 0.1,
                        0.1 + random.nextDouble() * 0.12, bz * 0.18 + (random.nextDouble() - 0.5) * 0.1);
            }
            if (random.nextFloat() < 0.35f) level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, player.getX() + bx * 0.4, player.getY() + 0.15, player.getZ() + bz * 0.4,
                    bx * 0.03, 0.012, bz * 0.03);
        }
        if (speed < SLIDE_MIN_SPEED) {
            // (acabando de frenar: solo el polvo, ya no hay viento)
            return;
        }
        // El viento: hilos de nube a la altura del torso y de las piernas, que salen disparados hacia atrás
        for (int i = 0; i < 2; i++) {
            level.addParticle(ParticleTypes.CLOUD, player.getX() + bx * 0.3 + (random.nextDouble() - 0.5) * 0.6,
                    player.getY() + 0.2 + random.nextDouble() * 0.6, player.getZ() + bz * 0.3 + (random.nextDouble() - 0.5) * 0.6,
                    bx * 0.3, 0.0, bz * 0.3);
        }
    }

    private static boolean isSliding(AbstractClientPlayer player) {
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        // (en el aire también, si va bajando: la bajada deslizándose no se corta)
        // (los demás jugadores: mientras frena va casi parado, pero sigue agachado hasta que el servidor avisa del final)
        return PlayerStates.isSliding(player) || player.getPose() == net.minecraft.world.entity.Pose.CROUCHING
                || ((player.onGround() || player.yo > player.getY()) && dx * dx + dz * dz >= SLIDE_MIN_SPEED * SLIDE_MIN_SPEED);
    }

    private static boolean hasLanded(AbstractClientPlayer player) {
        return player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable() || player.isFallFlying()
                || player.isPassenger() || player.getAbilities().flying;
    }
}
