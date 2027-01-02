package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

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
import net.neoforged.fml.loading.FMLEnvironment;

// EN EL AIRE (2026-12-25). Tres posturas en una capa, todas calculadas con fórmulas en cada fotograma (sin fotogramas clave):
//  1) VOLAR (vuelo de creativo, avanzando), tres posturas según la tecla de correr:
//     - sin correr: el cuerpo a medio tumbar, los brazos sueltos hacia atrás algo abiertos y una rodilla recogida
//     - corriendo, COMO SUPERMAN: el cuerpo se tumba en la dirección del vuelo, con un puño estirado al frente (el de la mano principal) y
//       el otro brazo pegado al costado
//     - corriendo rápido (Comfy's Movements), los dos puños al frente
//     Las piernas juntas y estiradas hacia atrás, una rodilla algo doblada, ondulando como una capa al viento y vibrando un poco a toda
//     velocidad. Subiendo en vertical, del todo de pie con el puño hacia arriba. BAJANDO, erguido con los brazos en alto, abiertos en V, y una
//     rodilla recogida. Al subir o bajar el cuerpo cabecea (va hacia donde vuela: subiendo en vertical queda de pie con el puño hacia arriba) y al
//     girar se ladea hacia el giro (alabeo). La cabeza mira al frente (deshace la inclinación con un cuaternión, como el nado de Movements)
//  2) FLOTAR QUIETO (vuelo de creativo sin moverse, o yendo de lado o hacia atrás): levitar heroico. Erguido, las rodillas dobladas, una
//     pierna más adelantada, los brazos sueltos algo separados y un balanceo suave arriba y abajo (la respiración va encima: Breathing).
//     Volando de lado o hacia atrás, este mismo cuerpo se inclina hacia donde va (nunca tumbado de lado)
//  3) CAER DESDE MUY ALTO (sin volar): los brazos se abren para equilibrarse y las piernas pedalean un poco. Solo si Comfy's Movements no
//     está animando nada (su caída con aspavientos, su doble salto y sus aterrizajes mandan): así no se pelean
// Es solo visual: la caja del jugador (hitbox) y la cámara no cambian. Todo entra y sale suave (cada valor persigue su objetivo poco a
// poco y el muelle de SpringLayer lo remata). Capa 690: encima de los pasos, la postura heroica y las posturas de Combat (651-680),
// debajo de los gestos (800), los movimientos de Movements (900) y los golpes de Combat (1040+), que siguen viéndose al volar
public final class FlightPose {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "flight");
    private static final int LAYER_PRIORITY = 690;

    // Velocidades del vuelo de creativo (bloques por tick): normal ~0,55 y en sprint ~1,1
    private static final float FLY_SLOW = 0.12f;
    private static final float FLY_FAST = 1.0f;
    // Por encima de estas velocidades ya va corriendo, o corriendo rápido, aunque no se sepa por la tecla (subiendo en vertical Minecraft no
    // corre, y de los demás jugadores solo se ve cómo se mueven). Subiendo o bajando se mira solo la velocidad vertical
    private static final float RUN_SPEED = 0.8f;
    private static final float FAST_RUN_SPEED = 1.45f;
    private static final float FAST_RISE_SPEED = 0.95f;
    // Con un impulso (el dash de Movements), el cuerpo se pone enseguida hacia donde va
    private static final float BURST_SPEED = 1.6f;
    // Caída: ticks seguidos bajando a más de 0,45 bloques/tick antes de abrir los brazos (unos 4 o 5 bloques de caída)
    private static final int FALL_TICKS = 12;
    private static final float FALL_SPEED = 0.45f;
    // (los codos: bendy-lib los dobla hacia delante con ángulo negativo en los brazos)
    private static final float ARM_BEND_SIGN = -1.0f;

    // (SOLO para las pruebas: lo que calcula la capa del jugador local)
    public static volatile String devState = "";

    private FlightPose() {
    }

    // SUMERGIÉNDOSE A PICO (Comfy's Movements: agachado en el agua): la misma postura que al bajar volando
    static boolean sinking(AbstractClientPlayer player) {
        return player.isInWater() && player.isShiftKeyDown() && !player.isSwimming() && !player.onGround() && !player.isPassenger() && player.getY() - player.yo < -0.12;
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Flight::new);
    }

    private static Flight of(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Flight f ? f : null;
    }

    // Cada tick (desde BodyTicker)
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            Flight f = of(player);
            if (f != null) {
                f.update();
            }
        }
    }

    // Para Comfy's First Person (por reflexión; nombre y forma estables): {cuánto vuela como Superman (0 a 1), lo rápido que va (0 a 1),
    // cuánto lleva los dos puños delante (0 a 1), 1 si el puño estirado es el derecho, cuánto flota quieto (0 a 1),
    // cuánto va corriendo (0 a 1: lo primero cuenta también sin correr), cuánto baja con los brazos en alto (0 a 1)}. null si no hay nada
    public static float[] firstPerson(AbstractClientPlayer player, float delta) {
        Flight f = of(player);
        if (f == null || !f.isActive()) {
            return null;
        }
        f.compute(delta);
        return new float[] { f.w * f.sup, f.fast, f.both, f.leadRight ? 1.0f : 0.0f, f.w * f.flyW * (1.0f - f.sup), f.runW,
                f.w * f.downW };
    }

    // ¿Se ve ahora alguna de las posturas en el aire? (para otras capas que quieran apartarse)
    public static boolean isActive(AbstractClientPlayer player) {
        Flight f = of(player);
        return f != null && f.isActive();
    }

    private static final class Flight implements IAnimation {
        private final AbstractClientPlayer player;
        private int age;
        // Cuánto se ve el vuelo (0 a 1) y la caída
        private float fly;
        private float flyO;
        private float fall;
        private float fallO;
        private int fallTicks;
        // Cuánto va "de Superman" (avanzando) y la velocidad (0 a 1); los dos brazos delante (sprint volando)
        private float superman;
        private float supermanO;
        private float speed;
        private float speedO;
        private float twoArms;
        private float twoArmsO;
        // Corriendo (0 = la postura sin correr, 1 = la de Superman), bajando con los brazos en alto y subiendo en vertical
        private float run;
        private float runO;
        private float down;
        private float downO;
        // El cuerpo (radianes): cabeceo hacia delante (negativo = de cabeza), alabeo, y el rumbo respecto a la mirada (al volar en diagonal
        // el cuerpo va hacia donde vuela, no hacia donde mira)
        private float pitch;
        private float pitchO;
        private float bank;
        private float bankO;
        private float heading;
        private float headingO;
        // Inclinación al ir de lado o hacia atrás sin tumbarse (radianes: adelante/atrás y de lado)
        private float driftPitch;
        private float driftPitchO;
        private float driftRoll;
        private float driftRollO;
        // Velocidad suavizada respecto a la mirada (bloques por tick): adelante, a la derecha y arriba
        private float vForward;
        private float vRight;
        private float vUp;
        private float lastYaw = Float.NaN;
        private boolean leadRight = true;

        // Lo del fotograma
        private float frameDelta = Float.NaN;
        private int frameAge = -1;
        private float w;
        private float flyW;
        private float fallW;
        private float sup;
        private float fast;
        private float both;
        private float runW;
        private float downW;
        private float time;
        // El giro final del cuerpo (en el orden de Player Animator) y su versión en el espacio del modelo, para la cabeza
        private Vec3f bodyRot = Vec3f.ZERO;
        private final Quaternionf bodyModel = new Quaternionf();
        private float bodyLift;
        private float bodyBack;

        Flight(AbstractClientPlayer player) {
            this.player = player;
        }

        void update() {
            age++;
            flyO = fly;
            fallO = fall;
            supermanO = superman;
            speedO = speed;
            twoArmsO = twoArms;
            runO = run;
            downO = down;
            pitchO = pitch;
            bankO = bank;
            headingO = heading;
            driftPitchO = driftPitch;
            driftRollO = driftRoll;

            boolean valid = player.isAlive() && !player.isSpectator() && !player.isPassenger() && !player.isSleeping() && !player.isFallFlying()
                    && !player.isAutoSpinAttack() && !player.onClimbable();
            boolean flying = valid && Config.FLIGHT_ANIMATION.get() && (player.getAbilities().flying || sinking(player));
            // Lo que se movió este tick (un teletransporte no cuenta)
            double dx = player.getX() - player.xo;
            double dy = player.getY() - player.yo;
            double dz = player.getZ() - player.zo;
            if (dx * dx + dy * dy + dz * dz > 9.0) {
                dx = 0.0;
                dy = 0.0;
                dz = 0.0;
            }
            // Respecto a la mirada (yHeadRot: hacia donde mira la cámara en horizontal)
            float yaw = player.getYHeadRot() * Mth.DEG_TO_RAD;
            double fx = -Mth.sin(yaw);
            double fz = Mth.cos(yaw);
            float forward = (float) (dx * fx + dz * fz);
            float right = (float) (dx * -fz + dz * fx);
            vForward += (forward - vForward) * 0.35f;
            vRight += (right - vRight) * 0.35f;
            vUp += ((float) dy - vUp) * 0.35f;
            float horizontal = Mth.sqrt(vForward * vForward + vRight * vRight);
            float total = Mth.sqrt(horizontal * horizontal + vUp * vUp);

            // ---- Volando
            fly = approach(fly, flying ? 1.0f : 0.0f, flying ? 0.15f : 0.2f);
            // Hacia dónde vuela respecto a la mirada (grados: 0 = de frente, 90 = a la derecha)
            float rel = horizontal > 0.03f ? (float) Math.toDegrees(Math.atan2(vRight, vForward)) : 0.0f;
            // Superman: avanzando (hasta ~45° de la mirada del todo; a 70° ya nada) o subiendo deprisa
            float aligned = horizontal > 0.03f ? 1.0f - smooth((Math.abs(rel) - 40.0f) / 30.0f) : 0.0f;
            // EN PICADO (Comfy's Movements: volar hacia donde se mira): avanzando con la mirada hacia abajo, de cabeza y no erguido con los brazos en alto
            boolean ahead = !(player instanceof net.minecraft.client.player.LocalPlayer self) || self.input.forwardImpulse > 0.0f;
            float dive = flying && ahead && vUp < -0.04f ? smooth((player.getXRot() - 10.0f) / 20.0f) : 0.0f;
            float advance = Math.max(Math.max(horizontal * aligned, Math.max(0.0f, vUp - 0.05f) * 1.2f), -vUp * dive);
            float supTarget = flying ? smooth((advance - 0.04f) / FLY_SLOW) : 0.0f;
            superman = approach(superman, supTarget, supTarget > superman ? 0.12f : 0.09f);
            speed = approach(speed, smooth((total - 0.3f) / (FLY_FAST - 0.3f)), 0.1f);
            // Cuánto sube en vertical (sin apenas avanzar)
            float rise = flying ? smooth((vUp - 0.12f) / 0.2f) * (1.0f - smooth((horizontal - 0.12f) / 0.3f)) : 0.0f;
            boolean sprinting = flying && (player.isSprinting() || total > RUN_SPEED);
            // (con un impulso fuerte, enseguida)
            boolean burst = flying && dx * dx + dy * dy + dz * dz > BURST_SPEED * BURST_SPEED;
            run = approach(run, sprinting || burst ? 1.0f : rise, burst ? 0.4f : 0.14f);
            boolean fastRun = flying && (MovementsBridge.fastSprint(player) || total > FAST_RUN_SPEED || rise > 0.5f && vUp > FAST_RISE_SPEED);
            twoArms = approach(twoArms, fastRun ? 1.0f : 0.0f, 0.14f);
            down = approach(down, flying ? smooth((-vUp - 0.1f - horizontal * 0.25f) / 0.15f) * (1.0f - dive) : 0.0f, 0.15f);
            // El rumbo del cuerpo: si vuela en diagonal hacia delante, el cuerpo apunta adonde va; si no, adonde mira
            float headingTarget = aligned > 0.0f && horizontal > 0.05f ? Mth.clamp(rel, -50.0f, 50.0f) * Mth.DEG_TO_RAD * aligned : 0.0f;
            heading += (headingTarget - heading) * 0.2f;
            // El cabeceo: hacia donde vuela (en horizontal, casi tumbado; subiendo en vertical, de pie; bajando, de cabeza un poco más)
            float along = Math.max(0.05f, horizontal * aligned);
            float climb = (float) Math.toDegrees(Math.atan2(vUp, along));
            climb = Mth.clamp(climb, Mth.lerp(dive, -35.0f, -80.0f), 85.0f);
            // (despacio no se tumba del todo; y la opción flightLean)
            float lean = Mth.lerp(smooth(total / 0.45f), 0.55f, 1.0f) * Config.FLIGHT_LEAN.get().floatValue();
            // (sin correr, a medio tumbar; subiendo en vertical, recto: antes quedaba echado hacia delante y parecía subir en diagonal)
            lean *= Mth.lerp(Math.max(run, dive), 0.55f, 1.0f) * (1.0f - rise)
                    // (quieto, derecho: si no, al echar a subir o a bajar arrancaba tumbado y tardaba un segundo en enderezarse)
                    * Math.max(dive, smooth((horizontal * aligned - 0.02f) / 0.12f));
            float pitchTarget = -(90.0f - climb) * 0.94f * lean * Mth.DEG_TO_RAD;
            pitch += (pitchTarget - pitch) * (burst ? 0.4f : 0.14f);
            // El alabeo al girar: cuánto gira el cuerpo por tick (grados) → se ladea hacia el giro
            float yawNow = player.yBodyRot;
            float turn = Float.isNaN(lastYaw) ? 0.0f : Mth.wrapDegrees(yawNow - lastYaw);
            lastYaw = yawNow;
            float bankTarget = Mth.clamp(turn * 0.045f, -0.6f, 0.6f) * superman;
            bank += (bankTarget - bank) * 0.12f;
            // De lado o hacia atrás (y lo que sobra al avanzar despacio): solo se inclina hacia donde va
            float drift = flying ? 1.0f - superman : 0.0f;
            float dpTarget = -Mth.clamp(vForward / 0.5f, -1.0f, 1.0f) * 0.32f * drift;
            float drTarget = Mth.clamp(vRight / 0.5f, -1.0f, 1.0f) * 0.30f * drift;
            driftPitch += (dpTarget - driftPitch) * 0.12f;
            driftRoll += (drTarget - driftRoll) * 0.12f;
            // El puño que va delante: el de la mano principal; si esa mano golpea o usa algo, el otro
            leadRight = player.getMainArm() == HumanoidArm.RIGHT;

            // ---- Cayendo desde muy alto (sin volar ni planear): solo si Movements no anima nada
            boolean falling = valid && Config.AIR_IDLE.get() && !player.getAbilities().flying && !player.onGround() && !player.isInWater()
                    && !player.isInLava() && player.getDeltaMovement().y < -FALL_SPEED;
            fallTicks = falling ? fallTicks + 1 : 0;
            boolean fallOn = fallTicks > FALL_TICKS && !MovementsBridge.isAnimating(player);
            fall = approach(fall, fallOn ? 1.0f : 0.0f, fallOn ? 0.08f : 0.25f);

            if (!FMLEnvironment.production && player == Minecraft.getInstance().player) {
                devState = String.format(java.util.Locale.ROOT, "vuelo=%.2f superman=%.2f vel=%.2f corre=%.2f dos=%.2f baja=%.2f cabeceo=%.0f alabeo=%.0f rumbo=%.0f deriva=%.2f/%.2f caida=%.2f v=(%.2f,%.2f,%.2f)",
                        fly, superman, speed, run, twoArms, down, Math.toDegrees(pitch), Math.toDegrees(bank), Math.toDegrees(heading), driftPitch, driftRoll,
                        fall, vForward, vRight, vUp);
            }
        }

        private static float approach(float v, float target, float k) {
            float n = v + (target - v) * k;
            return Math.abs(n - target) < 0.005f ? target : n;
        }

        private static float smooth(float x) {
            float c = Mth.clamp(x, 0.0f, 1.0f);
            return c * c * (3.0f - 2.0f * c);
        }

        @Override
        public boolean isActive() {
            return fly > 0.0f || flyO > 0.0f || fall > 0.0f || fallO > 0.0f;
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
            flyW = smooth(Mth.lerp(delta, flyO, fly));
            fallW = smooth(Mth.lerp(delta, fallO, fall)) * (1.0f - flyW);
            w = Math.max(flyW, fallW);
            sup = smooth(Mth.lerp(delta, supermanO, superman)) * flyW;
            fast = Mth.lerp(delta, speedO, speed);
            both = smooth(Mth.lerp(delta, twoArmsO, twoArms));
            runW = smooth(Mth.lerp(delta, runO, run));
            downW = smooth(Mth.lerp(delta, downO, down)) * flyW;
            time = age + delta;
            if (w <= 0.0f) {
                return;
            }
            // El giro del cuerpo: primero el cabeceo (tumbarse), luego el alabeo alrededor del eje largo, luego el rumbo. Player Animator
            // gira el cuerpo con Z, Y, X (rotationZYX) en el espacio de la entidad: se compone con cuaterniones y se vuelve a pasar a esos
            // tres ángulos (si no, con el cuerpo tumbado, el alabeo y el rumbo saldrían cruzados)
            float p = Mth.lerp(delta, pitchO, pitch) * sup * (1.0f - 0.8f * downW);
            float b = Mth.lerp(delta, bankO, bank) * sup;
            float hd = Mth.lerp(delta, headingO, heading) * sup;
            float dp = Mth.lerp(delta, driftPitchO, driftPitch) * flyW;
            float dr = Mth.lerp(delta, driftRollO, driftRoll) * flyW;
            // (a toda velocidad, un temblor pequeño de todo el cuerpo)
            float shake = (Mth.sin(time * 2.3f) + Mth.sin(time * 3.7f + 1.0f)) * 0.5f * 0.012f * fast * sup;
            // (flotando quieto, el cuerpo apenas inclinado hacia delante; cayendo, algo hacia atrás)
            float hoverPitch = -0.06f * flyW * (1.0f - sup) + 0.08f * fallW;
            // El rumbo: el cuerpo de cara a la mirada (Minecraft lo gira hacia donde se mueve, hasta 75°: volando de lado quedaría de
            // lado) y luego hacia donde vuela si va en diagonal hacia delante
            float toLook = -Mth.wrapDegrees(Mth.rotLerp(delta, player.yHeadRotO, player.yHeadRot) - Mth.rotLerp(delta, player.yBodyRotO, player.yBodyRot))
                    * Mth.DEG_TO_RAD * flyW;
            Quaternionf total = new Quaternionf().rotationY(toLook - hd).mul(new Quaternionf().rotationZ(-b + dr + shake))
                    .mul(new Quaternionf().rotationX(p + dp + hoverPitch));
            Vec3f e = eulerZYX(total);
            bodyRot = e;
            // (lo mismo visto desde el modelo, que va con X e Y al revés: para la cabeza)
            bodyModel.rotationZYX(e.getZ(), -e.getY(), -e.getX());
            // Tumbado, el cuerpo gira alrededor de la cadera (a 0,7 del suelo): se sube un poco para que quede en el centro de la caja
            // del jugador, y flotando quieto sube y baja despacio
            float bob = Mth.sin(time * 0.08f) * 0.035f * flyW * (1.0f - sup);
            bodyLift = 0.28f * sup * Math.abs(Mth.sin(p)) + bob;
            bodyBack = 0.0f;
        }

        // Los ángulos (x, y, z) que, puestos con rotationZYX(z, y, x), dan ese giro (sacados de la matriz, como en Comfy's First Person:
        // el getEulerAnglesZYX de la JOML de Minecraft falla con giros grandes)
        private static Vec3f eulerZYX(Quaternionf q) {
            Matrix3f m = q.get(new Matrix3f());
            float y = (float) Math.asin(Mth.clamp(-m.m02, -1.0f, 1.0f));
            float x = (float) Math.atan2(m.m12, m.m22);
            float z = (float) Math.atan2(m.m01, m.m00);
            return new Vec3f(x, y, z);
        }

        // ¿Está ese brazo golpeando o usando algo? (entonces se deja como venga: el golpe, el escudo, el arco...)
        private boolean armBusy(boolean right) {
            HumanoidArm main = player.getMainArm();
            HumanoidArm arm = right ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
            if (player.swinging && (player.swingingArm == InteractionHand.MAIN_HAND ? main : main.getOpposite()) == arm) {
                return true;
            }
            return player.isUsingItem() && (player.getUsedItemHand() == InteractionHand.MAIN_HAND ? main : main.getOpposite()) == arm;
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (type == TransformType.SCALE) {
                return value0;
            }
            compute(tickDelta);
            if (w <= 0.001f) {
                return value0;
            }
            switch (modelName) {
                case "body" -> {
                    if (type == TransformType.ROTATION) {
                        return mix(value0, w, bodyRot.getX(), bodyRot.getY(), bodyRot.getZ());
                    }
                    if (type == TransformType.POSITION) {
                        return new Vec3f(value0.getX(), value0.getY() + bodyLift * w, value0.getZ() + bodyBack * w);
                    }
                    return value0;
                }
                case "torso" -> {
                    // Superman arquea un poco el pecho hacia arriba (doblez hacia atrás); flotando, el pecho algo erguido
                    if (type == TransformType.BEND) {
                        float arch = 0.14f * sup - 0.04f * fallW;
                        return new Vec3f(value0.getX(), value0.getY() + arch * w, value0.getZ());
                    }
                    if (type == TransformType.ROTATION) {
                        return new Vec3f(value0.getX() - 0.04f * flyW * (1.0f - sup), value0.getY(), value0.getZ());
                    }
                    return value0;
                }
                case "head" -> {
                    return type == TransformType.ROTATION ? head(value0) : value0;
                }
                case "rightArm", "leftArm" -> {
                    boolean right = "rightArm".equals(modelName);
                    if (armBusy(right)) {
                        return value0;
                    }
                    return limb(type, value0, arm(right, type == TransformType.BEND));
                }
                case "rightLeg", "leftLeg" -> {
                    return limb(type, value0, leg("rightLeg".equals(modelName), type == TransformType.BEND));
                }
                default -> {
                    return value0;
                }
            }
        }

        // Un brazo: {pitch, yaw, roll} o, para el codo, {0, doblez, 0} (radianes). Mezcla de las tres posturas
        private float[] arm(boolean right, boolean bend) {
            float side = right ? 1.0f : -1.0f;
            boolean lead = right == leadRight;
            float phase = right ? 0.0f : 1.7f;
            // FLOTAR: sueltos y algo separados, los codos un poco doblados, meciéndose con un pelín de retraso respecto al balanceo
            float sway = Mth.sin(time * 0.08f - 0.9f + phase * 0.3f);
            float hP = 0.06f + 0.05f * sway + (lead ? -0.08f : 0.04f);
            float hR = (0.26f + 0.04f * sway) * side;
            float hB = 0.36f + 0.06f * sway;
            // SUPERMAN: el puño estirado por encima de la cabeza (delante, con el cuerpo tumbado), apenas abierto; el otro pegado al
            // costado con el codo un poco doblado, o también delante a toda velocidad (en V). Vibran un poco a toda velocidad
            float jitter = (Mth.sin(time * 3.1f + phase) + Mth.sin(time * 4.7f + 2.0f * phase)) * 0.5f * 0.03f * fast;
            float otherForward = both;
            float sP = lead ? -2.95f + jitter : Mth.lerp(otherForward, 0.18f + 0.04f * Mth.sin(time * 0.3f), -2.88f + jitter);
            float sR = lead ? 0.1f * side : Mth.lerp(otherForward, 0.1f, 0.2f) * side;
            float sB = lead ? 0.05f : Mth.lerp(otherForward, 0.32f, 0.08f);
            // CAER: abiertos a los lados y algo arriba para equilibrarse, los codos doblados, aleteando un poco
            float flap = Mth.sin(time * 0.55f + phase);
            float fP = -0.45f + 0.18f * flap;
            float fR = (1.45f + 0.15f * flap) * side;
            float fB = 0.55f - 0.15f * flap;
            // SIN CORRER: los dos hacia atrás y algo abiertos, los codos un poco doblados, meciéndose con el aire
            float drag = Mth.sin(time * 0.22f + phase);
            sP = Mth.lerp(runW, (lead ? 0.5f : 0.66f) + 0.05f * drag, sP);
            sR = Mth.lerp(runW, (0.42f + 0.03f * drag) * side, sR);
            sB = Mth.lerp(runW, 0.5f + 0.06f * drag, sB);
            // BAJAR: en alto, abiertos en V, los codos algo doblados, temblando con el aire que sube
            float gust = Mth.sin(time * 0.9f + phase) * 0.05f;
            float pitch = Mth.lerp(downW, mix3(hP, sP, fP), (lead ? -2.85f : -2.6f) + gust);
            float roll = Mth.lerp(downW, mix3(hR, sR, fR), -0.5f * side);
            float b = Mth.lerp(downW, mix3(hB, sB, fB), 0.1f + gust);
            return bend ? new float[] { 0.0f, b * ARM_BEND_SIGN, 0.0f } : new float[] { pitch, 0.0f, roll };
        }

        // Una pierna: {pitch, yaw, roll} o {0, rodilla, 0}
        private float[] leg(boolean right, boolean bend) {
            float side = right ? 1.0f : -1.0f;
            boolean lead = right == leadRight;
            float phase = right ? 0.0f : Mth.PI;
            // FLOTAR: una pierna más adelantada y doblada, la otra algo atrás con la rodilla más doblada (el pie colgando); se mecen con el
            // balanceo. Volando de lado o hacia atrás, las piernas se quedan un poco atrás de la inclinación (arrastradas)
            float bob = Mth.sin(time * 0.08f);
            float trail = -driftPitch * 0.6f;
            float hP = (lead ? -0.30f : 0.16f) + 0.03f * bob + trail;
            float hR = 0.05f * side - driftRoll * 0.4f;
            float hB = (lead ? 0.42f : 0.78f) + 0.06f * bob;
            // SUPERMAN: juntas y estiradas hacia atrás (un poco más atrás que el cuerpo), una rodilla doblada; ondulan como una capa
            float wave = Mth.sin(time * (0.28f + 0.2f * fast) + phase) * (0.05f + 0.05f * fast);
            float sP = 0.1f + wave + (lead ? 0.0f : 0.05f);
            float sR = -0.025f * side;
            float sB = (lead ? 0.08f : 0.55f) + wave * 0.6f;
            // CAER: pedaleando (alternas, rodillas que suben y bajan)
            float pedal = Mth.sin(time * 0.42f + phase);
            float fP = -0.25f + 0.35f * pedal;
            float fR = 0.08f * side;
            float fB = 0.7f + 0.4f * Mth.cos(time * 0.42f + phase);
            // SIN CORRER: una estirada y la otra con la rodilla recogida. BAJAR: una rodilla arriba y la otra pierna casi recta
            sP = Mth.lerp(runW, (lead ? 0.14f : -0.28f) + wave, sP);
            sB = Mth.lerp(runW, (lead ? 0.3f : 1.1f) + wave * 0.6f, sB);
            float pitch = Mth.lerp(downW, mix3(hP, sP, fP), (lead ? -0.55f : 0.06f) + wave * 0.5f);
            float roll = mix3(hR, sR, fR);
            float b = Mth.lerp(downW, mix3(hB, sB, fB), lead ? 1.1f : 0.28f);
            return bend ? new float[] { 0.0f, b, 0.0f } : new float[] { pitch, 0.0f, roll };
        }

        // Mezcla flotar / Superman / caer según sus pesos (dentro del peso total de la capa)
        private float mix3(float hover, float superman, float falling) {
            float sum = flyW + fallW;
            if (sum <= 1.0e-4f) {
                return hover;
            }
            float flying = Mth.lerp(sup / Math.max(flyW, 1.0e-4f), hover, superman);
            return (flying * flyW + falling * fallW) / sum;
        }

        private Vec3f limb(TransformType type, Vec3f value0, float[] v) {
            if (type == TransformType.ROTATION) {
                return mix(value0, w, v[0], v[1], v[2]);
            }
            if (type == TransformType.BEND) {
                return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), v[1]), 0.0f);
            }
            return value0;
        }

        // La cabeza sigue mirando adonde mira el jugador aunque el cuerpo vaya tumbado: el giro que le toca respecto al cuerpo
        // (cuerpo⁻¹ · mirada). El cuello tiene un límite: tumbado del todo mira al frente arqueando el cuello, sin dar la vuelta
        private Vec3f head(Vec3f value0) {
            Quaternionf look = new Quaternionf().rotationZYX(value0.getZ(), value0.getY(), value0.getX());
            Quaternionf local = new Quaternionf(bodyModel).conjugate().mul(look);
            Vec3f e = eulerZYX(local);
            float x = Mth.clamp(e.getX(), -1.25f, 1.0f);
            float y = Mth.clamp(e.getY(), -1.2f, 1.2f);
            float z = Mth.clamp(e.getZ(), -0.6f, 0.6f);
            return mix(value0, w, x, y, z);
        }

        private static Vec3f mix(Vec3f value0, float weight, float x, float y, float z) {
            return new Vec3f(Mth.lerp(weight, value0.getX(), x), Mth.lerp(weight, value0.getY(), y), Mth.lerp(weight, value0.getZ(), z));
        }
    }
}
