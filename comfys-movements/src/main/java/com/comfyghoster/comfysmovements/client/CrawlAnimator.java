package com.comfyghoster.comfysmovements.client;

import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// Gatear A CUATRO PATAS (manos y rodillas, 2026-11-25, según las referencias del usuario): torso casi horizontal y bajo, cabeza
// levantada mirando al frente, brazos casi verticales con las manos en el suelo delante de los hombros, muslos verticales con las
// rodillas en el suelo bajo la cadera y las espinillas tendidas hacia atrás. Al avanzar, paso CRUZADO (mano derecha con rodilla
// izquierda, luego al revés) con balanceo de hombros y cadera. Antes (2026-11-19) era arrastrándose tumbado. Solo cambia el DIBUJO:
// la postura de verdad sigue siendo la de gatear de Minecraft (0,6 bloques de alto, cabe por huecos de 1 bloque).
// Sirve para cualquier jugador que gatee en tierra: con la tecla V, o cuando Minecraft lo obliga en un hueco bajo.
//
// No usa fotogramas clave: es una animación "procedural", calculada con fórmulas en cada fotograma. Así el paso de
// manos y rodillas va al ritmo de lo que avanza el jugador de verdad (quieto respira; más rápido, más pasos).
// Dos piezas de Minecraft hacen posible el truco:
// - LivingEntitySwimMixin: mientras gatea en tierra, Minecraft cree que no está "nadando" al dibujarlo y no lo tumba
// - esta capa de Player Animator inclina el cuerpo entero hacia delante y pone brazos y piernas hasta el suelo
//
// Ángulos (todos en grados en las constantes y en radianes al devolverlos, que es lo que usa Minecraft):
// - "visible" = el ángulo que se ve en el mundo, contando la inclinación del cuerpo. Brazos: negativo = mano hacia delante.
//   Piernas: positivo = rodilla hacia atrás
// - la pieza en sí lleva ese ángulo MENOS la inclinación del cuerpo (porque va pegada a él)
public final class CrawlAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "crawl");
    // Por encima de los movimientos (900) y de los gestos de Companions (800); por debajo de los ataques de Comfy's Combat
    // (1050-1100) y de los bailes de Emotecraft (1000)
    private static final int LAYER_PRIORITY = 950;

    // Las medidas de la pose A CUATRO PATAS. Todo el modelo gira alrededor de la cadera (a 0,75 bloques del suelo de pie): se baja la
    // cadera a ~0,47 (muslo de 0,375 + rodilla) y el torso se inclina hasta que los hombros quedan a la altura de un brazo (0,75).
    // Así manos y rodillas tocan el suelo: torso casi horizontal (84 grados) con los codos doblados ~50 grados para bajar los hombros a ~0,6 (el brazo mide lo mismo que la pierna entera)
    // Inclinación del cuerpo hacia delante (90 = horizontal): algo menos, los hombros un poco más altos que la cadera
    private static final float BODY_PITCH = 84.0f;
    // Cuánto baja la cadera (bloques)
    private static final float BODY_DROP = 0.23f;
    // Cuánto se echa hacia atrás el dibujo (bloques), para que quede centrado sobre su caja de choque
    private static final float BODY_BACK = 0.3f;
    // Brazos (ángulo visible: 0 = vertical hacia el suelo, negativo = mano hacia delante): casi verticales, la mano algo adelantada;
    // al dar el paso la mano avanza y vuelve. Codos apenas doblados (más al levantar la mano)
    private static final float ARM_BASE = 14.0f;
    private static final float ARM_SWING = 12.0f;
    private static final float ELBOW_REST = 50.0f;
    private static final float ELBOW_LIFT = 15.0f;
    private static final float ARM_SPREAD = 8.0f;
    // Piernas: muslo vertical (0), rodilla doblada 90 grados con la espinilla tendida atrás en el suelo; el muslo avanza y vuelve
    private static final float LEG_BASE = -12.0f;
    private static final float LEG_SWING = 14.0f;
    private static final float KNEE_REST = 90.0f;
    private static final float KNEE_LIFT = 18.0f;
    private static final float LEG_SPREAD = 5.0f;
    // En los brazos, el codo se dobla con el signo contrario que la rodilla (como en Comfy's Combat)
    private static final float ARM_BEND_SIGN = -1.0f;
    // La cabeza no mira más arriba ni más abajo que esto (grados)
    private static final float HEAD_UP_LIMIT = 45.0f;
    private static final float HEAD_DOWN_LIMIT = 60.0f;

    // Paso: un ciclo completo (los dos brazos) cada tantos bloques recorridos
    private static final double STRIDE_BLOCKS = 0.8;
    // Velocidad (bloques por tick) a la que el paso ya se ve con toda su amplitud (gateando se va a unos 0,065)
    private static final double FULL_SPEED = 0.06;
    // Al avanzar: balanceo de hombros, giro de cintura y el cuerpo que se arrastra un poco adelante y atrás con cada tirón (bloques)
    private static final float BODY_SWAY = 5.0f;
    private static final float BODY_TWIST = 6.0f;
    private static final float BODY_SURGE = 0.025f;
    private static final float BODY_BOB = 0.02f;
    // Ondulación del torso (grados) y, quieto, el peso que pasa despacio de un lado a otro (grados de ladeo)
    private static final float BODY_WAVE = 3.0f;
    private static final float IDLE_SHIFT = 2.0f;
    // Quieto: respira (bloques y ticks por respiración)
    private static final float BREATH = 0.012f;
    private static final float BREATH_TICKS = 50.0f;

    // Lo que tarda en ponerse a gatas o levantarse (ticks)
    private static final float BLEND_IN_TICKS = 4.0f;
    private static final float BLEND_OUT_TICKS = 4.0f;
    // Al levantarse, Minecraft tarda unos 11 ticks en "dejar de nadar" del todo: mientras tanto seguimos sin dejar que lo
    // tumbe (si no, se vería un instante tumbado al ponerse de pie)
    private static final int PRONE_HIDE_TICKS = 13;

    private CrawlAnimator() {
    }

    // Se llama una vez al arrancar: cada jugador que aparezca tendrá su propia capa de gateo
    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, CrawlPose::new);
    }

    private static CrawlPose poseOf(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof CrawlPose pose ? pose : null;
    }

    // Cada tick (lo llama MovementController): actualiza a todos los jugadores que se ven, el tuyo y los demás
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        boolean enabled = Config.CRAWL_ALL_FOURS.get();
        for (AbstractClientPlayer player : mc.level.players()) {
            CrawlPose pose = poseOf(player);
            if (pose != null) {
                pose.update(enabled);
            }
        }
    }

    // ¿Está ahora a gatas (contando cuando se pone o se levanta)? Lo pregunta la compatibilidad con EMF de Comfy's Core
    public static boolean isAnimating(AbstractClientPlayer player) {
        CrawlPose pose = poseOf(player);
        return pose != null && pose.isActive();
    }

    // ¿Hay que esconderle a Minecraft que está "nadando" para que no lo dibuje tumbado? Lo pregunta LivingEntitySwimMixin
    public static boolean hidesProne(AbstractClientPlayer player) {
        CrawlPose pose = poseOf(player);
        return pose != null && pose.hidesProne();
    }

    // La capa de un jugador. Player Animator le pregunta en cada fotograma dónde va cada pieza ("get3DTransform"), dándole
    // la posición que ya tenía (la de Minecraft y las capas de debajo): aquí se mezcla con la pose a gatas según "weight"
    // (0 = nada, 1 = a gatas del todo)
    private static final class CrawlPose implements IAnimation {
        private final AbstractClientPlayer player;
        private float weight;
        private float weightO;
        private double phase;
        private double phaseO;
        private float speed;
        private float speedO;
        private int age;
        private int sinceCrawl = Integer.MAX_VALUE;
        // Lo calculado para el fotograma actual (se rehace si cambia el instante entre ticks)
        private float frameDelta = Float.NaN;
        private int frameAge = -1;
        private float w;
        private float bodyPitch;
        private float bodyYaw;
        private float bodyRoll;
        private float bodyY;
        private float bodyZ;
        private float rightArm;
        private float leftArm;
        private float rightLeg;
        private float leftLeg;
        private float rightElbow;
        private float leftElbow;
        private float rightKnee;
        private float leftKnee;

        CrawlPose(AbstractClientPlayer player) {
            this.player = player;
        }

        void update(boolean enabled) {
            age++;
            weightO = weight;
            phaseO = phase;
            speedO = speed;
            boolean crawling = enabled && player.isVisuallyCrawling() && !player.isPassenger() && !player.isSleeping();
            sinceCrawl = crawling ? 0 : sinceCrawl == Integer.MAX_VALUE ? sinceCrawl : sinceCrawl + 1;
            weight = crawling ? Math.min(1.0f, weight + 1.0f / BLEND_IN_TICKS) : Math.max(0.0f, weight - 1.0f / BLEND_OUT_TICKS);
            // Lo que avanzó en horizontal este tick: mueve el paso (hacia atrás también cuenta)
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            double moved = Math.sqrt(dx * dx + dz * dz);
            if (moved > 0.5) {
                // Un teletransporte o un salto grande de posición no es un paso
                moved = 0.0;
            }
            phase += moved / STRIDE_BLOCKS * Math.PI * 2.0;
            float target = (float) Math.min(1.0, moved / FULL_SPEED);
            speed += (target - speed) * 0.35f;
        }

        // Gateando, y unos ticks después de levantarse (salvo si se mete en el agua: ahí sí nada como siempre)
        boolean hidesProne() {
            return sinceCrawl <= PRONE_HIDE_TICKS && !player.isInWater();
        }

        @Override
        public boolean isActive() {
            return weight > 0.0f || weightO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
            compute(tickDelta);
        }

        private void compute(float delta) {
            if (delta == frameDelta && age == frameAge) {
                return;
            }
            frameDelta = delta;
            frameAge = age;
            float blend = Mth.lerp(delta, weightO, weight);
            // Curva suave (empieza y termina despacio)
            w = blend * blend * (3.0f - 2.0f * blend);
            float move = Mth.lerp(delta, speedO, speed);
            double p = Mth.lerp(delta, phaseO, phase);
            float s = (float) Math.sin(p);
            float c = (float) Math.cos(p);
            // Respiración cuando está quieto (se apaga al moverse)
            float breath = (float) Math.sin((age + delta) * Math.PI * 2.0 / BREATH_TICKS) * BREATH * (1.0f - move);

            // Quieto: el peso pasa despacio de un lado a otro (se apaga al moverse)
            float idle = (float) Math.sin((age + delta) * Math.PI * 2.0 / (BREATH_TICKS * 2.4f)) * (1.0f - move);
            // Paso CRUZADO: s > 0 = la mano derecha y la rodilla izquierda van hacia delante; s < 0, al revés
            float k = s * move;
            // La mano y la rodilla que avanzan se levantan (solo en la mitad del ciclo en que van hacia delante)
            float liftR = Math.max(0.0f, c) * move;
            float liftL = Math.max(0.0f, -c) * move;
            bodyPitch = -(BODY_PITCH + BODY_WAVE * (float) Math.sin(p * 2.0) * move);
            // Hombros y cadera se balancean hacia el lado que apoya; la cintura gira con el brazo que avanza
            bodyRoll = BODY_SWAY * k + IDLE_SHIFT * idle;
            bodyYaw = BODY_TWIST * k;
            bodyY = -BODY_DROP + BODY_BOB * Math.abs(c) * move + breath;
            bodyZ = BODY_BACK + BODY_SURGE * c * move;
            // Brazos: casi verticales; la mano derecha delante cuando s > 0
            rightArm = ARM_BASE - ARM_SWING * k;
            leftArm = ARM_BASE + ARM_SWING * k;
            rightElbow = ELBOW_REST + ELBOW_LIFT * liftR;
            leftElbow = ELBOW_REST + ELBOW_LIFT * liftL;
            // Piernas: la rodilla izquierda avanza con la mano derecha (negativo = muslo hacia delante)
            leftLeg = LEG_BASE - LEG_SWING * k;
            rightLeg = LEG_BASE + LEG_SWING * k;
            leftKnee = KNEE_REST + KNEE_LIFT * liftR;
            rightKnee = KNEE_REST + KNEE_LIFT * liftL;
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta,
                @NotNull Vec3f value0) {
            if (type == TransformType.SCALE) {
                return value0;
            }
            compute(tickDelta);
            if (w <= 0.0f) {
                return value0;
            }
            // La doblez (con bendy-lib): codos y rodillas
            if (type == TransformType.BEND) {
                return switch (modelName) {
                    case "rightArm" -> bend(value0, rightElbow * ARM_BEND_SIGN);
                    case "leftArm" -> bend(value0, leftElbow * ARM_BEND_SIGN);
                    case "rightLeg" -> bend(value0, rightKnee);
                    case "leftLeg" -> bend(value0, leftKnee);
                    default -> value0;
                };
            }
            boolean rotation = type == TransformType.ROTATION;
            return switch (modelName) {
                case "body" -> rotation
                        ? mix(value0, rad(bodyPitch), rad(bodyYaw), rad(bodyRoll))
                        : mix(value0, 0.0f, bodyY, bodyZ);
                case "rightArm" -> rotation ? limb(value0, rightArm, ARM_SPREAD, 0.0f) : value0;
                case "leftArm" -> rotation ? limb(value0, leftArm, -ARM_SPREAD, 0.0f) : value0;
                case "rightLeg" -> rotation ? limb(value0, rightLeg, 0.0f, LEG_SPREAD) : value0;
                case "leftLeg" -> rotation ? limb(value0, leftLeg, 0.0f, -LEG_SPREAD) : value0;
                case "head" -> rotation ? head(value0) : value0;
                default -> value0;
            };
        }

        // Una extremidad: su ángulo visible, menos la inclinación del cuerpo. Abrir los brazos se hace girando en "yaw"
        // (con el brazo ya apuntando hacia el suelo, es lo que lo separa del cuerpo); las piernas, en "roll"
        private Vec3f limb(Vec3f value0, float visible, float yaw, float roll) {
            return mix(value0, rad(visible - BODY_PITCH), rad(yaw), rad(roll));
        }

        // La doblez de una pieza: x = hacia dónde se dobla (0 = lo normal), y = cuánto
        private Vec3f bend(Vec3f value0, float degrees) {
            return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), rad(degrees)), 0.0f);
        }

        // Mezcla lo que ya había con la pose a gatas, según cuánto está a gatas (w)
        private Vec3f mix(Vec3f value0, float x, float y, float z) {
            return new Vec3f(Mth.lerp(w, value0.getX(), x), Mth.lerp(w, value0.getY(), y), Mth.lerp(w, value0.getZ(), z));
        }

        // La cabeza sigue mirando adonde mira el jugador, pero hay que deshacer la inclinación del cuerpo. Con los giros en
        // cadena (cuerpo y luego cabeza) no basta con restar ángulos: se calcula el giro final con un cuaternión (una forma
        // de guardar giros que no se lía con el orden) y se vuelve a pasar a los tres ángulos que entiende Minecraft
        private Vec3f head(Vec3f value0) {
            float lookPitch = Mth.clamp(value0.getX(), rad(-HEAD_UP_LIMIT), rad(HEAD_DOWN_LIMIT));
            // Dentro del modelo, X e Y van al revés que en el giro del cuerpo entero (Minecraft da la vuelta al modelo para
            // dibujarlo): por eso aquí la inclinación del cuerpo cambia de signo
            Quaternionf body = new Quaternionf().rotationZYX(rad(bodyRoll) * w, -rad(bodyYaw) * w, -rad(bodyPitch) * w);
            Quaternionf look = new Quaternionf().rotationZYX(value0.getZ(), value0.getY(), Mth.lerp(w, value0.getX(), lookPitch));
            Quaternionf local = body.conjugate().mul(look);
            Vector3f euler = local.getEulerAnglesZYX(new Vector3f());
            return new Vec3f(euler.x, euler.y, euler.z);
        }

        private static float rad(float degrees) {
            return degrees * Mth.DEG_TO_RAD;
        }
    }
}
