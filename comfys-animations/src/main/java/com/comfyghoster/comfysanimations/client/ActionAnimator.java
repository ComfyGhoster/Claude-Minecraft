package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.UseAnim;

// Animaciones de ACCIONES cotidianas, con todo el cuerpo (y los codos y rodillas doblados con bendy-lib):
// - COMER y BEBER: el brazo de la mano que lo sostiene lleva la comida a la boca (codo doblado) y la mueve al masticar; la cabeza asiente al
//   ritmo de los mordiscos y el cuerpo se inclina un poco. Bebiendo, el brazo sube la botella y la cabeza se va echando atrás. Las piernas
//   siguen con su caminar (se puede comer andando)
// - ESCALERAS DE MANO (y lianas, andamios...: todo lo que se trepa): mano sobre mano y pie sobre pie, en diagonal (brazo derecho con
//   pierna izquierda), al ritmo de lo que sube o baja; el cuerpo pegado a la escalera y la cabeza mirando hacia donde va. Quieto en la
//   escalera: agarrado con las dos manos, respirando
// Es una capa de Player Animator justo por encima de los pasos (650) y por debajo de los gestos, movimientos y ataques
public final class ActionAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "actions");
    // 658: justo DEBAJO de las manos que tocan (HandReach, 660). Antes compartían el 660 y el orden dependía de cuál se registraba
    // primero (salía este debajo): ahora es fijo y se ve igual
    private static final int LAYER_PRIORITY = 658;
    private static final float BLEND_TICKS = 4.0f;
    // Comiendo: un mordisco cada tantos ticks (Minecraft suena cada 4)
    private static final float CHEW_PERIOD = 8.0f;
    // Trepando: un ciclo completo (las dos manos) cada tantos bloques de subida
    private static final float CLIMB_CYCLE = 1.6f;
    // El codo se dobla con el signo contrario que la rodilla (como en StepAnimator)
    private static final float ARM_BEND_SIGN = -1.0f;
    // El brazo que come, colgando delante (para escribir su giro con los ángulos más parecidos a estos)
    private static final org.joml.Vector3f RAISED = new org.joml.Vector3f(-1.2f, 0.0f, 0.0f);

    private ActionAnimator() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Actions::new);
    }

    private static Actions of(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Actions actions ? actions : null;
    }

    // Cada tick (desde BodyTicker): a todos los jugadores que se ven
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            Actions actions = of(player);
            if (actions != null) {
                actions.update();
            }
        }
    }

    // Para las pruebas
    public static String debug(AbstractClientPlayer player) {
        Actions a = of(player);
        return a == null ? "-" : String.format("comer=%.2f beber=%.2f trepar=%.2f fase=%.2f", a.eat, a.drink, a.climb, a.climbPhase);
    }

    private static final class Actions implements IAnimation {
        private final AbstractClientPlayer player;
        // Lo que pesa cada acción (0 a 1, para entrar y salir suave) y su valor en el tick anterior
        private float eat;
        private float eatO;
        private float drink;
        private float drinkO;
        private float climb;
        private float climbO;
        // Comer: con qué brazo (true = el derecho del modelo)
        private boolean rightHand = true;
        private int useTicks;
        // Trepar: la fase del ciclo (avanza con lo que sube; hacia atrás al bajar) y hacia dónde va (+1 sube, -1 baja, 0 quieto)
        private double climbPhase;
        private double climbPhaseO;
        private float climbDir;
        private float climbDirO;
        private int age;

        // Lo calculado para este fotograma
        private float frameDelta = Float.NaN;
        private int frameAge = -1;
        private float wEat;
        private float wClimb;
        private float armPitchR;
        private float armYawR;
        private float armRollR;
        private float elbowR;
        private float armPitchL;
        private float armYawL;
        private float armRollL;
        private float elbowL;
        private float legPitchR;
        private float legPitchL;
        private float kneeR;
        private float kneeL;
        private float bodyPitch;
        private float headPitch;

        Actions(AbstractClientPlayer player) {
            this.player = player;
        }

        private org.joml.Vector3f eatShift = new org.joml.Vector3f();
        // Dónde están la cara y los hombros, para llevar la comida a la boca de verdad
        private final HandToFace face = new HandToFace();

        void update() {
            age++;
            eatO = eat;
            drinkO = drink;
            climbO = climb;
            climbPhaseO = climbPhase;
            climbDirO = climbDir;
            // Comer o beber
            UseAnim use = player.isUsingItem() ? player.getUseItem().getUseAnimation() : UseAnim.NONE;
            boolean eating = Config.EAT_ANIMATION.get() && use == UseAnim.EAT && !player.isSleeping();
            boolean drinking = Config.EAT_ANIMATION.get() && use == UseAnim.DRINK && !player.isSleeping();
            if (eating || drinking) {
                HumanoidArm arm = player.getUsedItemHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
                rightHand = arm == HumanoidArm.RIGHT;
                useTicks = player.getTicksUsingItem();
            }
            eat = approach(eat, eating ? 1.0f : 0.0f);
            drink = approach(drink, drinking ? 1.0f : 0.0f);
            // Trepar (escaleras, lianas, andamios): agarrado y sin estar de pie en el suelo
            boolean climbing = Config.LADDER_ANIMATION.get() && player.onClimbable() && !player.onGround() && !player.isSwimming()
                    && !player.isPassenger() && !player.getAbilities().flying && !player.isSpectator();
            climb = approach(climb, climbing ? 1.0f : 0.0f);
            double dy = player.getY() - player.yo;
            if (climbing && Math.abs(dy) < 0.6) {
                climbPhase += dy / CLIMB_CYCLE * Math.PI * 2.0;
                float want = Math.abs(dy) < 0.02 ? 0.0f : (float) Math.signum(dy);
                climbDir += (want - climbDir) * 0.3f;
            }
        }

        private static float approach(float value, float target) {
            return value < target ? Math.min(target, value + 1.0f / BLEND_TICKS) : Math.max(target, value - 1.0f / BLEND_TICKS);
        }

        @Override
        public boolean isActive() {
            return eat > 0.0f || eatO > 0.0f || drink > 0.0f || drinkO > 0.0f || climb > 0.0f || climbO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
            compute(tickDelta);
        }

        private static float smooth(float x) {
            return x * x * (3.0f - 2.0f * x);
        }

        private void compute(float delta) {
            if (delta == frameDelta && age == frameAge) {
                return;
            }
            frameDelta = delta;
            frameAge = age;
            float e = smooth(Mth.lerp(delta, eatO, eat));
            float d = smooth(Mth.lerp(delta, drinkO, drink));
            wEat = Math.max(e, d);
            wClimb = smooth(Mth.lerp(delta, climbO, climb));
            bodyPitch = 0.0f;
            headPitch = 0.0f;
            if (wEat > 0.0f) {
                computeEat(delta, e, d);
            }
            if (wClimb > 0.0f) {
                computeClimb(delta);
            }
        }

        // Comer y beber. El brazo que lo sostiene lleva la COMIDA a la boca, esté como esté la cabeza (HandToFace); al masticar sube y baja un
        // poco. El otro brazo, suelto con el codo algo doblado
        private void computeEat(float delta, float e, float d) {
            float t = useTicks + delta;
            float chew = Mth.sin(t / CHEW_PERIOD * Mth.TWO_PI);
            // Comiendo: la mano en la boca, mordiendo. Bebiendo: el brazo sube más (inclina la botella) y la cabeza se echa atrás poco a poco
            float tilt = Mth.clamp(t / 20.0f, 0.0f, 1.0f);
            BowAim.Arm arm = face.eat(rightHand, d / Math.max(e + d, 1.0e-3f), tilt, chew);
            org.joml.Vector3f turn = BowAim.anglesNear(arm.turn, RAISED);
            eatShift = arm.shift;
            if (rightHand) {
                armPitchR = turn.x;
                armYawR = turn.y;
                armRollR = turn.z;
                elbowR = arm.bend;
                armPitchL = -0.15f;
                armYawL = 0.1f;
                armRollL = -0.08f;
                elbowL = 0.3f * ARM_BEND_SIGN;
            } else {
                armPitchL = turn.x;
                armYawL = turn.y;
                armRollL = turn.z;
                elbowL = arm.bend;
                armPitchR = -0.15f;
                armYawR = -0.1f;
                armRollR = 0.08f;
                elbowR = 0.3f * ARM_BEND_SIGN;
            }
            // La cabeza: algo inclinada hacia la comida, asintiendo con cada mordisco; bebiendo, echada atrás. El cuerpo, un pelín adelante
            headPitch += e * (0.12f + 0.06f * Math.max(0.0f, chew)) - d * 0.45f * tilt;
            bodyPitch += -0.05f * e;
        }

        // Trepar. Cada brazo sube estirado hasta arriba (alcanza el peldaño) y baja tirando con el codo doblado; cada pierna sube con la
        // rodilla muy doblada (pisa el peldaño de arriba) y empuja hasta estirarse. En diagonal: brazo derecho con pierna izquierda
        private void computeClimb(float delta) {
            double p = Mth.lerp(delta, climbPhaseO, climbPhase);
            float moving = Math.abs(Mth.lerp(delta, climbDirO, climbDir));
            float dir = Mth.lerp(delta, climbDirO, climbDir);
            // 1 = esa mano arriba del todo; -1 = abajo (a la altura del hombro)
            float reachR = (float) Math.sin(p);
            float reachL = -reachR;
            // Quieto: las dos manos agarradas (una algo más alta) y una respiración lenta
            float breath = Mth.sin((age + delta) * 0.08f) * 0.03f;
            float holdR = 0.35f;
            float holdL = -0.2f;
            reachR = Mth.lerp(moving, holdR, reachR);
            reachL = Mth.lerp(moving, holdL, reachL);
            float aPitchR = Mth.lerp((reachR + 1.0f) * 0.5f, -1.75f, -2.85f) + breath;
            float aPitchL = Mth.lerp((reachL + 1.0f) * 0.5f, -1.75f, -2.85f) + breath;
            float aElbowR = Mth.lerp((reachR + 1.0f) * 0.5f, 1.45f, 0.25f) * ARM_BEND_SIGN;
            float aElbowL = Mth.lerp((reachL + 1.0f) * 0.5f, 1.45f, 0.25f) * ARM_BEND_SIGN;
            // Pierna: la contraria al brazo (brazo derecho arriba = pierna izquierda arriba)
            float stepL = reachR;
            float stepR = reachL;
            float lPitchR = Mth.lerp((stepR + 1.0f) * 0.5f, -0.15f, -1.05f);
            float lPitchL = Mth.lerp((stepL + 1.0f) * 0.5f, -0.15f, -1.05f);
            float lKneeR = Mth.lerp((stepR + 1.0f) * 0.5f, 0.3f, 1.75f);
            float lKneeL = Mth.lerp((stepL + 1.0f) * 0.5f, 0.3f, 1.75f);
            // Si comiendo a la vez (raro), trepar manda
            armPitchR = mixTo(armPitchR, aPitchR);
            armPitchL = mixTo(armPitchL, aPitchL);
            armYawR = mixTo(armYawR, -0.08f);
            armYawL = mixTo(armYawL, 0.08f);
            armRollR = mixTo(armRollR, 0.12f);
            armRollL = mixTo(armRollL, -0.12f);
            elbowR = mixTo(elbowR, aElbowR);
            elbowL = mixTo(elbowL, aElbowL);
            legPitchR = lPitchR;
            legPitchL = lPitchL;
            kneeR = lKneeR;
            kneeL = lKneeL;
            // El cuerpo pegado a la escalera (algo inclinado hacia ella) y la cabeza mirando hacia donde va
            bodyPitch = Mth.lerp(wClimb, bodyPitch, -0.12f);
            headPitch = Mth.lerp(wClimb, headPitch, -0.35f * Math.max(0.0f, dir) + 0.45f * Math.max(0.0f, -dir) - 0.1f);
        }

        // Pasa de lo de comer a lo de trepar según lo que pese trepar
        private float mixTo(float eatValue, float climbValue) {
            float k = wEat > 0.0f ? wClimb / Math.max(wClimb, Math.max(wEat, 1.0e-3f)) : 1.0f;
            return Mth.lerp(Math.min(1.0f, k), eatValue, climbValue);
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (type == TransformType.SCALE) {
                return value0;
            }
            if (type == TransformType.POSITION && !dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode.isFirstPersonPass()) {
                int i = "rightArm".equals(modelName) ? 0 : "leftArm".equals(modelName) ? 1 : -1;
                if (i >= 0) {
                    HandToFace.set(face.shoulder[i], value0);
                } else if ("head".equals(modelName)) {
                    HandToFace.set(face.neck, value0);
                }
            }
            compute(tickDelta);
            float wArms = Math.max(wEat, wClimb);
            if (wArms <= 0.0f) {
                return value0;
            }
            // Comiendo sin trepar, solo los brazos de la mano que come (el otro brazo queda con su caminar)
            boolean otherArmFree = wClimb <= 0.0f;
            boolean eatsRight = rightHand;
            if (type == TransformType.BEND) {
                return switch (modelName) {
                    case "rightArm" -> otherArmFree && !eatsRight ? value0 : bend(value0, elbowR, wArms);
                    case "leftArm" -> otherArmFree && eatsRight ? value0 : bend(value0, elbowL, wArms);
                    case "rightLeg" -> wClimb > 0.0f ? bend(value0, kneeR, wClimb) : value0;
                    case "leftLeg" -> wClimb > 0.0f ? bend(value0, kneeL, wClimb) : value0;
                    default -> value0;
                };
            }
            if (type == TransformType.POSITION && wEat > 0.0f && wClimb <= 0.0f && (eatsRight ? "rightArm" : "leftArm").equals(modelName)) {
                // (si no llega, el hombro sube un poco)
                return new Vec3f(value0.getX() + eatShift.x * wEat, value0.getY() + eatShift.y * wEat, value0.getZ() + eatShift.z * wEat);
            }
            if (type != TransformType.ROTATION) {
                return value0;
            }
            if ("head".equals(modelName)) {
                Vec3f turned = new Vec3f(value0.getX() + headPitch * wArms, value0.getY(), value0.getZ());
                if (!dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode.isFirstPersonPass()) {
                    HandToFace.set(face.head, turned);
                }
                return turned;
            }
            return switch (modelName) {
                case "rightArm" -> otherArmFree && !eatsRight ? value0 : mix(value0, armPitchR, armYawR, armRollR, wArms);
                case "leftArm" -> otherArmFree && eatsRight ? value0 : mix(value0, armPitchL, armYawL, armRollL, wArms);
                case "rightLeg" -> wClimb > 0.0f ? mix(value0, legPitchR, 0.0f, 0.04f, wClimb) : value0;
                case "leftLeg" -> wClimb > 0.0f ? mix(value0, legPitchL, 0.0f, -0.04f, wClimb) : value0;
                // El cuerpo y la cabeza: se SUMA a lo que ya traían (los pasos siguen meciéndolos)
                case "body" -> new Vec3f(value0.getX() + bodyPitch * wArms, value0.getY(), value0.getZ());
                default -> value0;
            };
        }

        // La doblez de una pieza: x = hacia dónde se dobla (0 = lo normal), y = cuánto
        private static Vec3f bend(Vec3f value0, float radians, float w) {
            return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), radians), 0.0f);
        }

        private static Vec3f mix(Vec3f value0, float x, float y, float z, float w) {
            return new Vec3f(Mth.lerp(w, value0.getX(), x), Mth.lerp(w, value0.getY(), y), Mth.lerp(w, value0.getZ(), z));
        }
    }
}
