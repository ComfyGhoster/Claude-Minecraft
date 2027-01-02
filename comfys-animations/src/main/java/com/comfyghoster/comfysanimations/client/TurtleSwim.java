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
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.fml.loading.FMLEnvironment;

// NADAR COMO UNA TORTUGA (2026-12-25). En vez del crol (el de Minecraft o el de Comfy's Movements), una brazada de tortuga, calculada con
// fórmulas en cada fotograma (sin fotogramas clave):
//  - LOS BRAZOS, como aletas: estirados al frente (el planeo), se abren hacia los lados, barren hacia atrás hasta la cadera y vuelven
//    por debajo del pecho con los codos muy doblados, para estirarse otra vez. Los dos a la vez (como las aletas delanteras)
//  - LAS PIERNAS, como aletas traseras: patean por turnos (en tijera): la rodilla se dobla al recoger y se estira de un latigazo
//  - EL RITMO va con la velocidad (rápido, ~0,7 s por brazada; despacio, ~1,5 s) y hay un DESLIZAMIENTO tras cada brazada (los brazos
//    estirados un momento, quietos)
//  - QUIETO en agua honda: se mantiene a flote ("treading water"): las piernas pedalean suave y los brazos reman despacio a los lados
//  - FLOTANDO en la superficie, medio cuerpo fuera: las manos dibujan ochos despacio a los lados, a ras de agua, las piernas giran por turnos como un batidor
//    (así se flota de verdad) y el cuerpo se mece. Unos segundos sin moverse y SE TUMBA BOCA ARRIBA, los brazos abiertos, a la deriva (haciendo el muerto)
//  - Nadando despacio (sin sprint) el cuerpo se inclina hacia donde va: tumbado al avanzar, de pie al subir y de cabeza al bajar. Nadando
//    rápido Minecraft ya lo tumba hacia donde mira: aquí solo se ondula un poco con cada brazada. La cabeza sigue mirando al frente
//  - Un brazo que golpea o usa algo se deja como venga
// Capa 946: justo encima del nado de Comfy's Movements (945), que queda debajo (su planeo tras el dash, que se deja ver, y el salto de
// delfín, que es fuera del agua). Sus estelas siguen a estas manos y pies (Movements pregunta swimLimbs). Debajo del gateo (950) y de los
// golpes de Combat (1040+). En primera persona: Comfy's First Person pregunta firstPerson y dibuja las manos entrando por los lados
public final class TurtleSwim {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "turtle_swim");
    private static final int LAYER_PRIORITY = 946;

    // Agua mínima (bloques) para nadar y no vadear (la misma que Movements)
    private static final double MIN_DEPTH = 1.2;
    // Tras un dash en el agua (Movements), lo que dura su planeo (ms): mientras, esta capa se aparta
    private static final long DASH_MILLIS = 900L;

    // LA BRAZADA (u: de 0 a 1 en el ciclo) → {u, pitch, apertura, codo} en grados, respecto al cuerpo. Pitch: 0 = pegado al cuerpo hacia los
    // pies, -90 = perpendicular (hacia el fondo si va tumbado boca abajo), -180 = estirado hacia la cabeza (al frente si va tumbado)
    private static final float[][] ARM = {
            { 0.00f, -166.0f, 10.0f, 6.0f },
            { 0.22f, -166.0f, 12.0f, 6.0f },
            { 0.40f, -142.0f, 62.0f, 14.0f },
            { 0.57f, -88.0f, 80.0f, 26.0f },
            { 0.69f, -36.0f, 42.0f, 42.0f },
            { 0.84f, -98.0f, 16.0f, 118.0f },
            { 1.00f, -166.0f, 10.0f, 6.0f } };
    // LA PATADA de cada pierna (la izquierda, medio ciclo después) → {u, muslo, rodilla, apertura} en grados. Muslo positivo = hacia la
    // espalda (hacia arriba si va boca abajo)
    private static final float[][] LEG = {
            { 0.00f, 12.0f, 6.0f, 3.0f },
            { 0.30f, 8.0f, 10.0f, 3.0f },
            { 0.55f, -22.0f, 82.0f, 10.0f },
            { 0.72f, 2.0f, 62.0f, 7.0f },
            { 0.86f, 19.0f, 10.0f, 3.0f },
            { 1.00f, 12.0f, 6.0f, 3.0f } };

    // NADAR DE ESPALDAS, hacia atrás: los brazos por turnos (el izquierdo, medio ciclo después). Del costado sube estirado por delante hasta pasar por encima de
    // la cabeza, y empuja el agua abriéndose por el lado hasta volver al costado. {u, pitch, apertura, codo}
    private static final float[][] BACK_ARM = {
            { 0.00f, -4.0f, 10.0f, 8.0f },
            { 0.24f, -88.0f, 6.0f, 4.0f },
            { 0.48f, -174.0f, 12.0f, 5.0f },
            { 0.62f, -150.0f, 48.0f, 28.0f },
            { 0.78f, -62.0f, 78.0f, 58.0f },
            { 0.92f, -14.0f, 34.0f, 26.0f },
            { 1.00f, -4.0f, 10.0f, 8.0f } };
    // Lo que se echa hacia atrás en la superficie y sumergido
    private static final float BACK_TILT = 64.0f;
    private static final float BACK_TILT_UNDER = 48.0f;

    // Ticks quieto en la superficie antes de tumbarse boca arriba, y lo que puede moverse por sí mismo sin dejar de estar quieto (bloques por tick)
    private static final int BACK_AFTER = 60;
    // LA ESTRELLA sale de vez en cuando: en cada vuelta de estos ticks hay un rato, al azar, en el que toca; el resto flota de pie. El azar sale del reloj del
    // mundo y del jugador, así que todos los que lo miran la ven a la vez
    private static final int STAR_CYCLE = 700;
    private static final double STILL = 0.02;
    // Lo inclinado que va tumbado (90 = del todo; las piernas, algo más hundidas) y lo que sube como mucho para quedar a ras de agua (más con armadura: flota más hundido)
    private static final float BACK_LEAN = 79.0f;
    private static final float BACK_RISE = 0.9f;

    // (SOLO para las pruebas)
    public static volatile String devState = "";

    private TurtleSwim() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Swim::new);
    }

    private static boolean starTime(AbstractClientPlayer player) {
        long time = player.level().getGameTime() + (player.getUUID().getLeastSignificantBits() & 1023L);
        java.util.Random random = new java.util.Random(player.getUUID().getMostSignificantBits() ^ Math.floorDiv(time, (long) STAR_CYCLE) * 0x9E3779B97F4A7C15L);
        int from = 120 + random.nextInt(260);
        int now = (int) Math.floorMod(time, (long) STAR_CYCLE);
        return now >= from && now < from + 160 + random.nextInt(150);
    }

    private static Swim of(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Swim s ? s : null;
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            Swim s = of(player);
            if (s != null) {
                s.update();
            }
        }
    }

    // Para Comfy's First Person (por reflexión; nombre y forma estables): {cuánto se ve (0 a 1), dónde va la brazada (0 a 1), cuánto se
    // mantiene a flote quieto (0 a 1), cuánto avanza (0 a 1)}. null si no se nada así
    public static float[] firstPerson(AbstractClientPlayer player, float delta) {
        Swim s = of(player);
        if (s == null || !s.isActive()) {
            return null;
        }
        s.compute(delta);
        // (tumbado boca arriba, los brazos quedan fuera de la vista)
        // (arrastrado por el agua: manotazos, la brazada adelante y atrás sin orden)
        float drag = Swim.smooth(Mth.lerp(delta, s.sweptO, s.swept));
        float wild = s.cycle + drag * (0.3f * Mth.sin((s.age + delta) * 0.5f) + 0.15f * Mth.sin((s.age + delta) * 0.83f));
        return new float[] { s.w * (1.0f - s.lying), wild - (float) Math.floor(wild), s.tread * (1.0f - drag), Math.max(s.mv, drag),
                // (y cuánto nada de espaldas: Comfy's First Person lo mira si está)
                Swim.smooth(Mth.lerp(delta, s.reverseO, s.reverse)) * (1.0f - drag) };
    }

    // Para las estelas de Comfy's Movements (por reflexión; nombre y forma estables): {pitch y apertura del brazo derecho, pitch y
    // apertura del izquierdo, pitch de la pierna derecha y de la izquierda}, en grados y con los mismos convenios que su nado. null si no
    public static float[] swimLimbs(AbstractClientPlayer player) {
        Swim s = of(player);
        if (s == null || !s.isActive() || s.w < 0.5f) {
            return null;
        }
        s.compute(1.0f);
        return new float[] { s.armPitch[0], s.armSigma[0], s.armPitch[1], s.armSigma[1], s.legPitch[0], s.legPitch[1] };
    }

    public static boolean isAnimating(AbstractClientPlayer player) {
        Swim s = of(player);
        return s != null && s.isActive();
    }

    private static final class Swim implements IAnimation {
        private final AbstractClientPlayer player;
        private int age;
        private float weight;
        private float weightO;
        // El ciclo de la brazada (0 a 1, sin dar la vuelta: se resta la parte entera al usarlo)
        private double phase;
        private double phaseO;
        // Cuánto avanza (0 quieto, 1 a buen ritmo) y si nada rápido (Minecraft lo tumba)
        private float move;
        private float moveO;
        private float fastW;
        private float fastWO;
        // Inclinación del cuerpo nadando despacio (grados hacia delante)
        private float lean;
        private float leanO;
        private final float[] armWeight = { 1.0f, 1.0f };
        private final float[] armWeightO = { 1.0f, 1.0f };

        // Lo del fotograma
        private float frameDelta = Float.NaN;
        private int frameAge = -1;
        private float w;
        private float cycle;
        private float tread;
        private float mv;
        private float bodyPitch;
        private float bodyRoll;
        private float bodyBob;
        private final Quaternionf bodyModel = new Quaternionf();
        // Flotando en la superficie (0 a 1), tumbado boca arriba (0 a 1) y los ticks que lleva quieto
        private float afloat;
        private float afloatO;
        private float back;
        private float backO;
        private int stillFor;
        // ARRASTRADO por un empujón brusco (0 a 1): hacia dónde lo lleva respecto a su cuerpo (de lado y de frente), y cuántos ticks dura ya
        private float swept;
        private float sweptO;
        private float sweptSide;
        private float sweptAhead;
        private int sweptFor;
        // Nadando hacia atrás (0 a 1)
        private float reverse;
        private float reverseO;
        // Lo que le cuesta nadar (0 a 1): brazadas más lentas y con todo el cuerpo
        private float effort;
        private final org.joml.Vector3f water = new org.joml.Vector3f();
        private float lying;
        private float bodyYaw;
        // A qué altura de su cuerpo le llega el agua
        private float waterline = 1.0f;
        private final float[] armPitch = new float[2];
        private final float[] armSigma = new float[2];
        private final float[] armYaw = new float[2];
        private final float[] armRoll = new float[2];
        private final float[] elbow = new float[2];
        private final float[] legPitch = new float[2];
        private final float[] legRoll = new float[2];
        private final float[] knee = new float[2];

        Swim(AbstractClientPlayer player) {
            this.player = player;
        }

        void update() {
            age++;
            weightO = weight;
            phaseO = phase;
            moveO = move;
            fastWO = fastW;
            leanO = lean;
            armWeightO[0] = armWeight[0];
            armWeightO[1] = armWeight[1];
            boolean valid = Config.TURTLE_SWIM.get() && player.isAlive() && !player.isSpectator() && !player.isPassenger() && !player.isSleeping()
                    && !player.isFallFlying() && !player.isAutoSpinAttack() && !player.getAbilities().flying && !player.onClimbable();
            boolean deep = player.isInWater() && (player.isSwimming() || player.isUnderWater() || player.getFluidHeight(FluidTags.WATER) >= MIN_DEPTH
                    // (flotando con medio cuerpo fuera: le llega a la barriga, pero debajo hay más)
                    || !player.onGround() && player.getFluidHeight(FluidTags.WATER) > 0.0
                            && player.level().getFluidState(player.blockPosition().below()).is(FluidTags.WATER));
            boolean fast = valid && deep && player.isSwimming();
            // (sumergiéndose a pico, la postura es la de bajar volando)
            boolean slow = valid && deep && !fast && !player.onGround() && !FlightPose.sinking(player);
            // (el planeo tras el dash de Movements, en el jugador propio: se le deja ver)
            if (player == Minecraft.getInstance().player && System.currentTimeMillis() - MovementsBridge.lastSwimDashMillis() < DASH_MILLIS) {
                fast = false;
                slow = false;
            }
            weight += Mth.clamp((fast || slow ? 1.0f : 0.0f) - weight, -0.2f, 0.25f);
            fastW += Mth.clamp((fast ? 1.0f : 0.0f) - fastW, -0.2f, 0.2f);

            double dx = player.getX() - player.xo;
            double dy = player.getY() - player.yo;
            double dz = player.getZ() - player.zo;
            // (lo que lo lleva la corriente no es nadar)
            com.comfyghoster.comfyscore.api.client.WorldWater.pushing(player, water);
            double horizontal = WaterBridge.ownMotion(water, dx, dz).length();
            // (de ti se sabe seguro: pulsando para nadar se ven brazadas, aunque el agua casi no te deje avanzar)
            boolean stroking = player instanceof net.minecraft.client.player.LocalPlayer me && !player.onGround() && (Math.abs(me.input.forwardImpulse) > 0.01f || Math.abs(me.input.leftImpulse) > 0.01f);
            if (stroking) {
                horizontal = Math.max(horizontal, 0.09);
            }
            double speed = Math.sqrt(horizontal * horizontal + dy * dy);
            if (speed > 1.5) {
                horizontal = 0.0;
                dy = 0.0;
                speed = 0.0;
            }
            // Flotando: en la superficie, sin nadar. Lo que sube y baja meciéndose tampoco es nadar
            boolean surface = slow && !player.isUnderWater();
            afloatO = afloat;
            afloat += ((surface ? 1.0f : 0.0f) - afloat) * 0.15f;
            if (surface && Math.abs(dy) < 0.09) {
                dy = 0.0;
                speed = horizontal;
            }
            sweep(fast || slow, stroking || fast);
            // (hacia atrás: las teclas, en ti; en los demás, lo que avanzan respecto a hacia donde miran)
            boolean backwards;
            if (player instanceof net.minecraft.client.player.LocalPlayer me) {
                backwards = me.input.forwardImpulse < -0.1f;
            } else {
                net.minecraft.world.phys.Vec3 own = WaterBridge.ownMotion(water, dx, dz);
                float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
                backwards = -own.x * Mth.sin(yaw) + own.z * Mth.cos(yaw) < -0.03;
            }
            reverseO = reverse;
            reverse += Mth.clamp((slow && backwards && !CombatBridge.isMidStrike(player) ? 1.0f : 0.0f) - reverse, -0.14f, 0.12f);
            effort += (MovementsBridge.swimEffort(player) - effort) * 0.15f;
            boolean fighting = CombatBridge.isMidStrike(player) || CombatBridge.isGuarding(player);
            boolean still = surface && Config.BACK_FLOAT.get() && !fighting && swept < 0.05f && horizontal < STILL && dy == 0.0 && !player.isCrouching() && !player.swinging && !player.isUsingItem()
                    && player.hurtTime == 0;
            stillFor = still ? stillFor + 1 : 0;
            if (surface) {
                waterline += ((float) player.getFluidHeight(FluidTags.WATER) - waterline) * 0.2f;
            }
            backO = back;
            // (peleando se incorpora en un momento, a su postura de flotar: los golpes se dan de pie)
            back = Mth.clamp(back + (stillFor > BACK_AFTER && starTime(player) ? 0.035f : fighting ? -0.34f : still ? -0.035f : -0.12f), 0.0f, 1.0f);
            float target = fast ? 1.0f : Mth.clamp((float) ((speed - 0.012) / 0.06), 0.0f, 1.0f);
            move += (target - move) * 0.15f;
            // El ritmo: una brazada cada 14 a 22 ticks nadando rápido; cada 24 a 34 despacio; a flote, una vuelta de pataleo cada 40
            float pace = Config.TURTLE_SWIM_PACE.get().floatValue();
            float length = fast ? Mth.lerp(Mth.clamp((float) (speed / 0.3), 0.0f, 1.0f), 22.0f, 14.0f)
                    : Mth.lerp(move, 40.0f, Mth.lerp(Mth.clamp((float) (speed / 0.1), 0.0f, 1.0f), 34.0f, 24.0f));
            phase += pace / length * (1.0f - 0.5f * effort);
            if (phase > 1000.0) {
                phase -= 1000.0;
                phaseO -= 1000.0;
            }
            // La inclinación nadando despacio: hacia donde va. Avanzando, tumbado (hasta 72°); subiendo en vertical, de pie; bajando, de
            // cabeza (hasta 130°). Quieto, casi de pie (12°)
            float travel = speed > 0.02 ? (float) Math.toDegrees(Math.atan2(dy, horizontal)) : 0.0f;
            float leanTarget;
            if (speed > 0.02) {
                leanTarget = Mth.clamp(90.0f - travel, 0.0f, 130.0f);
                // (avanzando en horizontal no se tumba del todo: la cabeza fuera para ver)
                leanTarget = Math.min(leanTarget, travel > -20.0f ? 72.0f : 130.0f);
            } else {
                leanTarget = 12.0f;
            }
            leanTarget = Mth.lerp(move, 12.0f, leanTarget);
            lean += (leanTarget - lean) * 0.12f;
            for (int i = 0; i < 2; i++) {
                float t = armBusy(i == 0) ? 0.0f : 1.0f;
                armWeight[i] += Mth.clamp(t - armWeight[i], -0.34f, 0.34f);
            }
            if (!FMLEnvironment.production && player == Minecraft.getInstance().player) {
                devState = String.format(java.util.Locale.ROOT, "peso=%.2f rapido=%.2f avanza=%.2f inclinacion=%.0f ciclo=%.2f vel=%.3f flota=%.2f tumbado=%.2f arrastrado=%.2f esfuerzo=%.2f",
                        weight, fastW, move, lean, phase - Math.floor(phase), speed, afloat, back, swept, effort);
            }
        }

        private boolean armBusy(boolean right) {
            HumanoidArm main = player.getMainArm();
            HumanoidArm arm = right ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
            if (player.swinging && (player.swingingArm == InteractionHand.MAIN_HAND ? main : main.getOpposite()) == arm) {
                return true;
            }
            return player.isUsingItem() && (player.getUsedItemHand() == InteractionHand.MAIN_HAND ? main : main.getOpposite()) == arm;
        }

        // EL EMPUJÓN BRUSCO (una ola, una corriente fuerte): lo voltea durante algo más de un segundo; si sigue nadando se rehace, y si no, sigue a merced del agua
        private void sweep(boolean swimming, boolean stroking) {
            sweptO = swept;
            float rough = swimming ? com.comfyghoster.comfyscore.api.client.WorldWater.rough(water) : 0.0f;
            sweptFor = rough > 0.4f ? sweptFor + 1 : Math.max(0, sweptFor > 40 ? 40 : sweptFor - 2);
            float target = rough > 0.4f && !(stroking && sweptFor > 26) ? rough : 0.0f;
            swept += Mth.clamp(target - swept, -0.1f, 0.3f);
            if (rough > 0.05f) {
                float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
                float speed = Math.max(1.0e-4f, water.length());
                sweptSide += ((-water.x * Mth.cos(yaw) - water.z * Mth.sin(yaw)) / speed - sweptSide) * 0.25f;
                sweptAhead += ((-water.x * Mth.sin(yaw) + water.z * Mth.cos(yaw)) / speed - sweptAhead) * 0.25f;
            }
        }

        @Override
        public boolean isActive() {
            return weight > 0.0f || weightO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
            compute(tickDelta);
        }

        private static float smooth(float x) {
            float c = Mth.clamp(x, 0.0f, 1.0f);
            return c * c * (3.0f - 2.0f * c);
        }

        private void compute(float delta) {
            if (delta == frameDelta && age == frameAge) {
                return;
            }
            frameDelta = delta;
            frameAge = age;
            w = smooth(Mth.lerp(delta, weightO, weight));
            double p = Mth.lerp(delta, phaseO, phase);
            cycle = (float) (p - Math.floor(p));
            float f = smooth(Mth.lerp(delta, fastWO, fastW));
            mv = Math.max(f, Mth.lerp(delta, moveO, move));
            tread = 1.0f - mv;
            // Brazos al ritmo de la brazada (sin avanzar, más cortas: el planeo pesa menos)
            float act = Mth.lerp(mv, 0.5f, 1.0f);
            float[] a = sample(ARM, cycle);
            for (int i = 0; i < 2; i++) {
                float side = i == 0 ? 1.0f : -1.0f;
                // La brazada (respecto al planeo con los brazos al frente, según lo que avanza)
                float sp = Mth.lerp(act, ARM[0][1], a[0]);
                float ss = Mth.lerp(act, ARM[0][2], a[1]);
                float se = Mth.lerp(act, ARM[0][3], a[2]);
                // A flote: los dos brazos a los lados, a la altura del pecho, remando despacio hacia fuera y hacia dentro (codos doblados)
                float scull = Mth.sin(cycle * Mth.TWO_PI);
                float tp = -52.0f + 8.0f * scull;
                float ts = 34.0f + 26.0f * scull;
                float te = 68.0f - 16.0f * scull;
                float pitch = Mth.lerp(tread, sp, tp);
                float sigma = Mth.lerp(tread, ss, ts);
                armPitch[i] = pitch;
                armSigma[i] = sigma;
                elbow[i] = Mth.lerp(tread, se, te);
                // Abrir el brazo según hacia dónde apunta: colgando se abre con "roll" y al frente con "yaw" (como el nado de Movements)
                double angle = Math.toRadians(pitch);
                armYaw[i] = side * (float) (-sigma * Math.sin(angle));
                armRoll[i] = side * (float) (sigma * Math.cos(angle));
                // Patadas por turnos (la izquierda medio ciclo después) y, a flote, pedaleo
                float u = cycle + (i == 0 ? 0.0f : 0.5f);
                u -= (float) Math.floor(u);
                float[] l = sample(LEG, u);
                float lp = Mth.lerp(act, LEG[0][1], l[0]);
                float lk = Mth.lerp(act, LEG[0][2], l[1]);
                float lr = Mth.lerp(act, LEG[0][3], l[2]);
                float pedal = u * Mth.TWO_PI;
                float tlp = -28.0f + 20.0f * Mth.sin(pedal);
                float tlk = 62.0f + 28.0f * Mth.cos(pedal);
                float tlr = 9.0f + 5.0f * Mth.sin(pedal);
                legPitch[i] = Mth.lerp(tread, lp, tlp);
                knee[i] = Mth.lerp(tread, lk, tlk);
                legRoll[i] = side * Mth.lerp(tread, lr, tlr);
            }
            // El cuerpo: despacio, inclinado hacia donde va (Minecraft lo deja de pie); rápido, ya tumbado por Minecraft. Con cada brazada
            // se impulsa (se endereza un poco al barrer y se hunde al recoger) y se mece un poco de lado
            float leanNow = Mth.lerp(delta, leanO, lean) * (1.0f - f);
            float surge = 3.5f * Mth.sin(cycle * Mth.TWO_PI - 1.2f) * mv;
            bodyPitch = -(leanNow + surge);
            bodyRoll = 2.0f * Mth.sin(cycle * Mth.TWO_PI * 2.0f) * mv * (1.0f - f) + 2.0f * Mth.sin(cycle * Mth.TWO_PI) * f;
            // A flote sube y baja un poco con cada pataleo
            bodyBob = 0.035f * Mth.sin(cycle * Mth.TWO_PI * 2.0f) * tread;
            bodyYaw = 0.0f;
            // ---- FLOTANDO: todo despacio, una vuelta cada 4 segundos
            float q = (age + delta) * 0.075f;
            float s = Mth.sin(q);
            float up = smooth(Mth.lerp(delta, afloatO, afloat)) * tread;
            lying = smooth(Mth.lerp(delta, backO, back)) * up;
            if (up > 0.0f) {
                for (int i = 0; i < 2; i++) {
                    float late = i * 0.5f;
                    // Los ochos de las manos: de lado a lado una vez mientras suben y bajan dos
                    float pitch = -44.0f + 11.0f * Mth.sin(2.0f * q + late);
                    float sigma = 56.0f + 21.0f * Mth.sin(q + late);
                    float bend = 30.0f - 14.0f * Mth.cos(q + late);
                    // El batidor de las piernas
                    float u = q * 1.7f + i * Mth.PI;
                    float thigh = -22.0f + 17.0f * Mth.sin(u);
                    float shin = 46.0f + 26.0f * Mth.cos(u);
                    float apart = 11.0f + 8.0f * Mth.sin(u + 0.8f);
                    // Boca arriba: brazos en cruz, a merced del agua, y las piernas sueltas, subiendo y bajando apenas
                    pitch = Mth.lerp(lying, pitch, 5.0f + 4.0f * Mth.sin(q * 0.8f + late));
                    sigma = Mth.lerp(lying, sigma, 82.0f + 7.0f * Mth.sin(q * 0.6f + late * 2.0f));
                    bend = Mth.lerp(lying, bend, 14.0f + 7.0f * Mth.sin(q * 0.7f + late));
                    thigh = Mth.lerp(lying, thigh, 2.0f + 5.0f * Mth.sin(q * 0.9f + i * 1.6f));
                    shin = Mth.lerp(lying, shin, 12.0f + 7.0f * Mth.sin(q * 0.9f + i * 1.6f + 1.0f));
                    apart = Mth.lerp(lying, apart, 9.0f + 2.0f * s);
                    float side = i == 0 ? 1.0f : -1.0f;
                    double angle = Math.toRadians(pitch);
                    armPitch[i] = Mth.lerp(up, armPitch[i], pitch);
                    armSigma[i] = Mth.lerp(up, armSigma[i], sigma);
                    armYaw[i] = Mth.lerp(up, armYaw[i], side * (float) (-sigma * Math.sin(angle)));
                    armRoll[i] = Mth.lerp(up, armRoll[i], side * (float) (sigma * Math.cos(angle)));
                    elbow[i] = Mth.lerp(up, elbow[i], bend);
                    legPitch[i] = Mth.lerp(up, legPitch[i], thigh);
                    knee[i] = Mth.lerp(up, knee[i], shin);
                    legRoll[i] = Mth.lerp(up, legRoll[i], side * apart);
                }
                // El cuerpo se mece; tumbado, hacia atrás y a ras de agua
                bodyPitch = Mth.lerp(up, bodyPitch, Mth.lerp(lying, -6.0f - 2.5f * s, BACK_LEAN + 2.0f * Mth.sin(q * 0.8f)));
                bodyRoll = Mth.lerp(up, bodyRoll, 3.0f * Mth.sin(q * 0.5f));
                bodyYaw = up * (1.0f - lying) * 4.0f * Mth.sin(q * 0.5f + 1.0f);
                bodyBob = Mth.lerp(up, bodyBob, 0.03f * s + Mth.clamp(waterline - 0.74f, 0.0f, BACK_RISE) * lying);
            }
            // ---- DE ESPALDAS
            float rev = smooth(Mth.lerp(delta, reverseO, reverse));
            if (rev > 0.0f) {
                float top = Mth.lerp(delta, afloatO, afloat);
                for (int i = 0; i < 2; i++) {
                    float side = i == 0 ? 1.0f : -1.0f;
                    float u = cycle + (i == 0 ? 0.0f : 0.5f);
                    u -= (float) Math.floor(u);
                    float[] b = sample(BACK_ARM, u);
                    double angle = Math.toRadians(b[0]);
                    armPitch[i] = Mth.lerp(rev, armPitch[i], b[0]);
                    armSigma[i] = Mth.lerp(rev, armSigma[i], b[1]);
                    armYaw[i] = Mth.lerp(rev, armYaw[i], side * (float) (-b[1] * Math.sin(angle)));
                    armRoll[i] = Mth.lerp(rev, armRoll[i], side * (float) (b[1] * Math.cos(angle)));
                    elbow[i] = Mth.lerp(rev, elbow[i], b[2]);
                    // Las piernas, un aleteo corto y seguido
                    float kick = Mth.sin(cycle * Mth.TWO_PI * 3.0f + i * Mth.PI);
                    legPitch[i] = Mth.lerp(rev, legPitch[i], -6.0f + 15.0f * kick);
                    knee[i] = Mth.lerp(rev, knee[i], 15.0f - 12.0f * kick);
                    legRoll[i] = Mth.lerp(rev, legRoll[i], side * 4.0f);
                }
                bodyPitch = Mth.lerp(rev, bodyPitch, Mth.lerp(top, BACK_TILT_UNDER, BACK_TILT) + 2.5f * Mth.sin(cycle * Mth.TWO_PI * 2.0f));
                // (los hombros acompañan al brazo que empuja)
                bodyYaw = Mth.lerp(rev, bodyYaw, 11.0f * Mth.sin(cycle * Mth.TWO_PI));
                bodyRoll = Mth.lerp(rev, bodyRoll, 4.0f * Mth.sin(cycle * Mth.TWO_PI));
                bodyBob = Mth.lerp(rev, bodyBob, Mth.clamp(waterline - 0.74f, 0.0f, BACK_RISE) * 0.75f * top);
            }
            // Costándole: cada brazada, con todo el cuerpo (se encoge y se estira más) y cabeceando
            if (effort > 0.01f) {
                bodyPitch += effort * mv * 7.0f * Mth.sin(cycle * Mth.TWO_PI - 0.6f);
                bodyRoll += effort * mv * 5.0f * Mth.sin(cycle * Mth.TWO_PI);
            }
            // ---- ARRASTRADO. De lado: el cuerpo se vuelca hacia allí, un brazo por encima de la cabeza y el otro cruzado. De espaldas al agua: la ola lo arquea hacia
            // delante, con los brazos y las piernas atrás. De cara: lo dobla por la cintura, con brazos y piernas por delante. Todo braceando sin control
            float drag = smooth(Mth.lerp(delta, sweptO, swept));
            if (drag > 0.0f) {
                float time = (age + delta) * 0.42f;
                float calm = 1.0f - f * 0.5f;
                bodyPitch = Mth.lerp(drag, bodyPitch, (-52.0f * sweptAhead + 13.0f * Mth.sin(time * 0.8f)) * calm);
                bodyRoll = Mth.lerp(drag, bodyRoll, (48.0f * sweptSide + 14.0f * Mth.sin(time * 0.63f + 1.0f)) * calm);
                bodyYaw = Mth.lerp(drag, bodyYaw, 24.0f * Mth.sin(time * 0.5f));
                for (int i = 0; i < 2; i++) {
                    float side = i == 0 ? 1.0f : -1.0f;
                    // (1 = el brazo del lado hacia el que lo llevan)
                    float leading = Mth.clamp(0.5f - 0.5f * side * sweptSide, 0.0f, 1.0f);
                    float flail = Mth.sin(time * 1.5f + i * 2.3f);
                    float pitch = Mth.lerp(0.5f + 0.5f * sweptAhead, -95.0f, 38.0f) - 70.0f * Math.abs(sweptSide) * leading + 30.0f * flail;
                    float sigma = 62.0f + 24.0f * Mth.sin(time * 1.15f + i * 1.7f);
                    double angle = Math.toRadians(pitch);
                    armPitch[i] = Mth.lerp(drag, armPitch[i], pitch);
                    armSigma[i] = Mth.lerp(drag, armSigma[i], sigma);
                    armYaw[i] = Mth.lerp(drag, armYaw[i], side * (float) (-sigma * Math.sin(angle)));
                    armRoll[i] = Mth.lerp(drag, armRoll[i], side * (float) (sigma * Math.cos(angle)));
                    elbow[i] = Mth.lerp(drag, elbow[i], 38.0f + 26.0f * Mth.sin(time * 1.3f + i * 2.0f));
                    float kick = Mth.sin(time * 1.25f + i * Mth.PI);
                    legPitch[i] = Mth.lerp(drag, legPitch[i], Mth.lerp(0.5f + 0.5f * sweptAhead, -48.0f, 26.0f) + 24.0f * kick);
                    knee[i] = Mth.lerp(drag, knee[i], 48.0f + 30.0f * Mth.cos(time * 1.25f + i * Mth.PI));
                    legRoll[i] = Mth.lerp(drag, legRoll[i], side * (14.0f + 6.0f * kick));
                }
            }
            bodyModel.rotationZYX(rad(bodyRoll) * w, -rad(bodyYaw) * w, -rad(bodyPitch) * w);
        }

        // El valor de una tabla {u, a, b, c} en u (de 0 a 1), pasando suave de una fila a la siguiente
        private static float[] sample(float[][] table, float u) {
            for (int k = 0; k < table.length - 1; k++) {
                float[] a = table[k];
                float[] b = table[k + 1];
                if (u <= b[0]) {
                    float t = (u - a[0]) / Math.max(1.0e-4f, b[0] - a[0]);
                    t = t * t * (3.0f - 2.0f * t);
                    return new float[] { Mth.lerp(t, a[1], b[1]), Mth.lerp(t, a[2], b[2]), Mth.lerp(t, a[3], b[3]) };
                }
            }
            float[] last = table[table.length - 1];
            return new float[] { last[1], last[2], last[3] };
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (type == TransformType.SCALE) {
                return value0;
            }
            compute(tickDelta);
            if (w <= 0.0f) {
                return value0;
            }
            switch (modelName) {
                case "body" -> {
                    if (type == TransformType.ROTATION) {
                        return mix(value0, w, rad(bodyPitch), value0.getY() + rad(bodyYaw), rad(bodyRoll));
                    }
                    if (type == TransformType.POSITION) {
                        return new Vec3f(value0.getX(), value0.getY() + bodyBob * w, value0.getZ());
                    }
                    return value0;
                }
                case "torso" -> {
                    // (los giros del tronco de otras capas, fuera: nadando el tronco va con el cuerpo)
                    if (type == TransformType.ROTATION || type == TransformType.BEND) {
                        return mix(value0, w, 0.0f, 0.0f, 0.0f);
                    }
                    return value0;
                }
                case "head" -> {
                    return type == TransformType.ROTATION ? head(value0, tickDelta) : value0;
                }
                case "rightArm", "leftArm" -> {
                    int i = "rightArm".equals(modelName) ? 0 : 1;
                    float aw = w * Mth.lerp(tickDelta, armWeightO[i], armWeight[i]);
                    if (type == TransformType.ROTATION) {
                        return mix(value0, aw, rad(armPitch[i]), rad(armYaw[i]), rad(armRoll[i]));
                    }
                    if (type == TransformType.BEND) {
                        // (el codo: bendy-lib lo dobla hacia delante con ángulo negativo)
                        return new Vec3f(Mth.lerp(aw, value0.getX(), 0.0f), Mth.lerp(aw, value0.getY(), -rad(elbow[i])), 0.0f);
                    }
                    return value0;
                }
                case "rightLeg", "leftLeg" -> {
                    int i = "rightLeg".equals(modelName) ? 0 : 1;
                    if (type == TransformType.ROTATION) {
                        return mix(value0, w, rad(legPitch[i]), 0.0f, rad(legRoll[i]));
                    }
                    if (type == TransformType.BEND) {
                        return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), rad(knee[i])), 0.0f);
                    }
                    return value0;
                }
                default -> {
                    return value0;
                }
            }
        }

        // La cabeza mira al frente aunque el cuerpo se incline (cuerpo⁻¹ · mirada), con el límite del cuello
        // (despacio, la mirada se toma del propio jugador: la cabeza que llega de abajo ya viene corregida para la inclinación del nado
        // de Movements y se corregiría dos veces; nadando rápido, la de Minecraft, que ya sabe que va tumbado)
        private Vec3f head(Vec3f value0, float delta) {
            float yawRel = Mth.wrapDegrees(Mth.rotLerp(delta, player.yHeadRotO, player.yHeadRot) - Mth.rotLerp(delta, player.yBodyRotO, player.yBodyRot))
                    * Mth.DEG_TO_RAD;
            float pitchNow = Mth.lerp(delta, player.xRotO, player.getXRot()) * Mth.DEG_TO_RAD;
            float f = smooth(Mth.lerp(delta, fastWO, fastW));
            Vec3f raw = new Vec3f(Mth.lerp(f, pitchNow, value0.getX()), Mth.lerp(f, yawRel, value0.getY()), Mth.lerp(f, 0.0f, value0.getZ()));
            Vec3f local = headLocal(raw);
            if (lying > 0.0f) {
                // (tumbado, la cabeza descansa en el agua mirando al cielo, y se ladea un poco hacia donde mire)
                local = mix(local, lying, -0.12f, Mth.clamp(yawRel, -0.5f, 0.5f) + 0.1f * Mth.sin((age + delta) * 0.03f), 0.0f);
            }
            return mix(value0, w, local.getX(), local.getY(), local.getZ());
        }

        private Vec3f headLocal(Vec3f value0) {
            Quaternionf look = new Quaternionf().rotationZYX(value0.getZ(), value0.getY(), value0.getX());
            Quaternionf local = new Quaternionf(bodyModel).conjugate().mul(look);
            Matrix3f m = local.get(new Matrix3f());
            float y = (float) Math.asin(Mth.clamp(-m.m02, -1.0f, 1.0f));
            float x = (float) Math.atan2(m.m12, m.m22);
            float z = (float) Math.atan2(m.m01, m.m00);
            return new Vec3f(Mth.clamp(x, -1.3f, 1.0f), Mth.clamp(y, -1.2f, 1.2f), Mth.clamp(z, -0.6f, 0.6f));
        }

        private static float rad(float degrees) {
            return degrees * Mth.DEG_TO_RAD;
        }

        private static Vec3f mix(Vec3f value0, float weight, float x, float y, float z) {
            return new Vec3f(Mth.lerp(weight, value0.getX(), x), Mth.lerp(weight, value0.getY(), y), Mth.lerp(weight, value0.getZ(), z));
        }
    }
}
