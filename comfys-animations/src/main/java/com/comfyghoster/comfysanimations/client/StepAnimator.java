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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// PASOS PROCEDURALES con cinemática inversa (IK): al caminar por el suelo, cada pie busca DÓNDE PISA (un rayo hacia abajo en el sitio
// al que va) y la pierna se dobla para llegar justo ahí. Así los pies se apoyan en escaleras, losas y bordes, y la cadera baja cuando un
// pie queda más abajo. No hay fotogramas clave: todo se calcula con fórmulas en cada fotograma (como el gateo, CrawlAnimator).
//
// El PASO: un "reloj" (phase) avanza con lo que recorre el jugador. Cada pie va adelante y atrás con un seno (el izquierdo medio ciclo
// después del derecho) y SE LEVANTA EN ARCO (otro seno) solo mientras va hacia delante: mientras va hacia atrás está apoyado, y como el
// largo del paso encaja con lo que avanza el cuerpo, el pie apoyado no patina.
//
// La IK de la pierna: la pierna de Minecraft tiene muslo y espinilla (6 píxeles cada uno; la rodilla la dobla bendy-lib). Sabiendo dónde
// está la cadera y dónde tiene que ir el pie, la LEY DE LOS COSENOS da el ángulo de la rodilla, y con él cuánto se adelanta el muslo.
// Los brazos se balancean al contrario que las piernas (salvo si están golpeando o usando algo).
//
// Es una capa de Player Animator de prioridad baja: los saltos, el gateo, los ataques y los gestos de los mods Comfy's mandan sobre ella.
// Con Punchy Moves, mientras se ve esta capa Punchy se aparta (ver PunchyCompat). Se puede apagar en las opciones (proceduralWalk)
public final class StepAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "steps");
    // Por encima de la postura de combate (600) y por debajo de la carrera de ciervo del elfo (700), los gestos (800), los movimientos
    // (900), el gateo (950) y los ataques (1050-1100)
    private static final int LAYER_PRIORITY = 650;

    // Medidas del jugador en bloques (el modelo se dibuja a 0,9375 de su tamaño): muslo y espinilla, altura de la cadera y separación
    // de las piernas
    private static final float SCALE = 0.9375f;
    private static final float THIGH = 6.0f / 16.0f * SCALE;
    private static final float SHIN = 6.0f / 16.0f * SCALE;
    private static final float HIP_HEIGHT = 12.0f / 16.0f * SCALE;
    private static final float HIP_SIDE = 1.9f / 16.0f * SCALE;
    // Lo más que se estira la pierna (casi recta: estirada del todo, el cálculo se vuelve inestable)
    private static final float REACH = (THIGH + SHIN) * 0.985f;

    // El ciclo completo de pasos (los dos pies) mide tantos bloques: andando y corriendo (con zancadas más largas). Con este ritmo dan
    // unos 4 pasos por segundo, como el caminar de Minecraft
    private static final float STRIDE_WALK = 2.2f;
    private static final float STRIDE_SPRINT = 2.8f;
    // Lo que se adelanta (y se atrasa) cada pie como mucho, andando y corriendo (bloques): una zancada de verdad (unos 32 y 40 grados)
    private static final float HALF_STEP_WALK = 0.36f;
    private static final float HALF_STEP_SPRINT = 0.46f;
    // Qué parte del ciclo pasa cada pie APOYADO (el resto va por el aire): andando más de la mitad (hay un momento con los dos pies en el
    // suelo); corriendo menos (hay un momento en el aire)
    private static final float STANCE_WALK = 0.6f;
    private static final float STANCE_RUN = 0.42f;
    // Todo el cuerpo acompaña al paso:
    // - se inclina hacia delante (radianes), más corriendo
    private static final float LEAN_WALK = 0.05f;
    private static final float LEAN_RUN = 0.16f;
    // - el peso pasa de un pie a otro: la cadera se mece de lado (bloques) y el cuerpo se ladea un poco hacia el pie que apoya
    // (andando, algo menos que antes: pedido del usuario "se balancea mucho al caminar"; corriendo se queda igual)
    private static final float SWAY_WALK = 0.03f;
    private static final float SWAY_RUN = 0.02f;
    private static final float SWAY_ROLL = 1.0f;
    // - la cadera gira con las piernas (radianes) y los hombros giran al contrario (la torsión de andar); la cabeza lo compensa
    private static final float PELVIS_TWIST_WALK = 0.052f;
    private static final float PELVIS_TWIST_RUN = 0.1f;
    private static final float TORSO_COUNTER = 2.2f;
    // - los brazos van un pelín retrasados respecto a las piernas (fracción del ciclo: la inercia) y, corriendo, algo abiertos (radianes)
    private static final float ARM_LAG = 0.04f;
    private static final float ARM_OPEN_RUN = 0.1f;
    // Lo que tarda la cadera en alcanzar al cuerpo al subir o bajar un escalón (fracción por tick): Minecraft sube al jugador de golpe,
    // así se ve subir con los pies ya apoyados
    private static final float STEP_SMOOTH = 0.35f;
    // Ticks en el aire que no cuentan como salto (bajar un escalón es una caída cortita)
    private static final int AIR_GRACE = 4;
    // Lo menos que la cadera queda por encima del suelo más alto que pisa (bloques)
    private static final float MIN_LEG = 0.5f;
    // Lo más que un pie baja a buscar el suelo, andando por un sitio llano sin bajar (bloques; parado, nada)
    private static final double STEP_DOWN_REACH = 0.3;
    private static final float WALK_SPEED = 0.216f;
    private static final float SPRINT_SPEED = 0.28f;
    // Lo alto que levanta el pie a mitad del paso (bloques): andando, lo justo; corriendo, rodillas altas
    private static final float LIFT_WALK = 0.08f;
    private static final float LIFT_SPRINT = 0.2f;
    // Velocidad (bloques por tick) a la que el paso ya tiene toda su amplitud
    private static final float FULL_SPEED = 0.1f;
    // Cuánto baja la cadera como mucho cuando un pie pisa más abajo (escalones, bordes) y el balanceo de arriba abajo al andar
    private static final float MAX_TERRAIN_DROP = 0.38f;
    private static final float BOB = 0.025f;
    // Hasta dónde busca el suelo cada pie: desde encima de los pies hasta bastante más abajo (bloques)
    private static final double PROBE_UP = 0.6;
    private static final double PROBE_DOWN = 1.1;
    // Si el rayo empieza dentro de un bloque (un peldaño más alto delante), se busca de nuevo desde aquí; y lo más alto que puede subir un pie
    // en un paso (dos medios peldaños de escalera)
    private static final double PROBE_UP_STAIRS = 1.25;
    private static final double MAX_STEP_UP = 1.1;
    // Lo más alto que se anticipa un pie por el aire (respecto a los pies del jugador): una losa o un peldaño, como la subida de Minecraft
    private static final double ANTICIPATE_MAX_UP = 0.6;
    // Brazos: cuánto se balancean (grados) y cuánto se doblan los codos (el codo se dobla con el signo contrario que la rodilla), andando
    // y corriendo. Corriendo van doblados y bombean; al ir hacia delante el codo se dobla más
    private static final float ARM_SWING_WALK = 28.0f;
    private static final float ARM_SWING_RUN = 70.0f;
    private static final float ELBOW_WALK = 12.0f;
    private static final float ELBOW_RUN = 70.0f;
    private static final float ELBOW_FORWARD_WALK = 26.0f;
    private static final float ELBOW_FORWARD_RUN = 30.0f;
    // Corriendo, los brazos suben más al ir hacia delante (fracción extra de su balanceo) y van algo más recogidos (grados)
    private static final float ARM_RAISE_RUN = 0.45f;
    private static final float ARM_CARRY_RUN = 8.0f;
    // CORRER RÁPIDO (el de Comfy's Movements, si está; ver MovementsBridge): brazos de dibujo animado. Balanceo (grados), cuánto se abren y cierran los codos hacia fuera y hacia
    // dentro (radianes), lo que se doblan los codos (de estirados a doblados, grados) y la inclinación extra del cuerpo
    // (pedido del usuario: brazos suaves, que lleguen bien atrás del torso y, al flexionar, el puño hasta el pecho)
    private static final float FAST_ARM_BACK = 85.0f;
    private static final float FAST_ARM_FORWARD = 55.0f;
    private static final float FAST_ARM_OPEN = 0.1f;
    private static final float FAST_ARM_CIRCLE = 0.08f;
    private static final float FAST_ARM_INWARD = 0.45f;
    private static final float FAST_ARM_LAG = 0.09f;
    private static final float FAST_ELBOW_MIN = 18.0f;
    private static final float FAST_ELBOW_MAX = 125.0f;
    private static final float FAST_LEAN = 0.12f;
    // CORRER DE DIBUJO ANIMADO (2026-12-28, pedido del usuario con imágenes): los brazos se lanzan hacia FUERA en diagonal, el de atrás largo y el
    // de delante con el codo doblado; el tronco se retuerce y se ladea con cada zancada, el cuerpo da un bote y los talones suben mucho por detrás.
    // Brazos: hacia atrás y hacia delante (grados), abiertos atrás y delante (radianes), hacia dentro al ir delante (radianes) y codos (grados)
    private static final float TOON_ARM_BACK = 48.0f;
    private static final float TOON_ARM_FORWARD = 42.0f;
    private static final float TOON_OPEN_BACK = 0.95f;
    private static final float TOON_OPEN_FORWARD = 0.5f;
    private static final float TOON_INWARD = 0.35f;
    private static final float TOON_ELBOW_BACK = 22.0f;
    private static final float TOON_ELBOW_FORWARD = 88.0f;
    private static final float TOON_ARM_LAG = 0.07f;
    // Cuerpo: torsión de los hombros y ladeo (radianes), bote (bloques), talón al trasero y pierna hacia fuera (radianes)
    private static final float TOON_TWIST = 0.3f;
    private static final float TOON_ROLL = 0.09f;
    private static final float TOON_HOP = 0.09f;
    private static final float TOON_HEEL = 0.85f;
    // Corriendo RÁPIDO (2026-12-29, pedido del usuario): la misma carrera con los brazos un poco más rápidos. Al ir más deprisa el
    // ritmo ya se acelera un 35 %: la zancada se alarga esta fracción y queda en un 25 % (brazos y piernas siempre a la vez)
    private static final float TOON_FAST_STRIDE = 0.08f;
    private static final float TOON_KNEE_MAX = 1.5f;
    private static final float TOON_THIGH_BACK = 0.45f;
    private static final float TOON_LEG_OUT = 0.14f;
    private static final float ARM_BEND_SIGN = -1.0f;
    private static final float BLEND_TICKS = 3.0f;
    // VADEAR (2026-12-25: agua por los pies o hasta la cintura, sin nadar). Agua mínima y máxima (bloques, dentro de la caja del jugador):
    // menos es un charco que ni moja; más, ya se nada (o la cabeza va bajo el agua)
    private static final double WADE_MIN = 0.1;
    private static final double WADE_MAX = 1.62;
    // Con el agua por las rodillas o más (un bloque de agua), todo el vadeo: cuánto más levanta el pie (fracción extra), cuánto más baja la
    // cadera en cada paso, la zancada algo más larga (pasos más lentos), la inclinación del torso (radianes), los brazos abiertos (radianes)
    // y algo adelantados (grados), los codos más doblados (grados) y lo que se reduce su balanceo
    private static final float WADE_FULL_DEPTH = 0.8f;
    private static final float WADE_LIFT = 2.3f;
    private static final float WADE_BOB = 2.2f;
    private static final float WADE_STRIDE = 0.22f;
    private static final float WADE_LEAN = 0.11f;
    private static final float WADE_ARM_OPEN = 0.3f;
    private static final float WADE_ARM_FORWARD = 9.0f;
    private static final float WADE_ELBOW = 22.0f;
    private static final float WADE_SWING_CUT = 0.4f;

    // CUBRIÉNDOSE (2026-12-29, pedido del usuario: "las piernas se mueven poco"): se anda al 40 % (con escudo, al 20 %), y con la zancada larga de
    // andar cada ciclo duraba más de un segundo. Pasos cortos, seguidos y algo más altos, como un luchador: medio paso (bloques) parado y a
    // GUARD_SPEED, y lo que levanta el pie. La zancada sale de ahí, para que el pie apoyado no patine
    private static final float GUARD_SPEED = 0.086f;
    private static final float GUARD_HALF_SLOW = 0.2f;
    private static final float GUARD_HALF = 0.32f;
    private static final float GUARD_LIFT = 0.13f;

    private static float guardHalf(float speed) {
        return Mth.lerp(Mth.clamp(speed / GUARD_SPEED, 0.0f, 1.0f), GUARD_HALF_SLOW, GUARD_HALF);
    }

    // Lo que mide el ciclo de pasos cubriéndose (el pie apoyado recorre dos medios pasos en su parte del ciclo)
    private static float guardStride(float speed) {
        return 2.0f * guardHalf(speed) / STANCE_WALK;
    }

    // Cuánto se anda (0 a 1): cubriéndose, el paso tiene toda su amplitud mucho antes
    private static float amountOf(float speed, float guard) {
        return Mth.clamp(speed / Mth.lerp(guard, FULL_SPEED, 0.03f), 0.0f, 1.0f);
    }

    private StepAnimator() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Steps::new);
    }

    private static Steps stepsOf(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Steps steps ? steps : null;
    }

    // Cada tick (desde BodyTicker): a todos los jugadores que se ven
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        boolean enabled = Config.PROCEDURAL_WALK.get();
        for (AbstractClientPlayer player : mc.level.players()) {
            Steps steps = stepsOf(player);
            if (steps != null) {
                steps.update(enabled);
            }
        }
    }

    // Para las pruebas: lo que está calculando para este jugador (suelo de cada pie respecto a los pies, bajadas)
    public static String debug(AbstractClientPlayer player) {
        Steps steps = stepsOf(player);
        if (steps == null) {
            return "-";
        }
        return String.format("pieD=%.3f pieI=%.3f terreno=%.3f retraso=%.3f bajada=%.3f peso=%.2f", steps.debugGroundRight, steps.debugGroundLeft,
                steps.debugTerrain, steps.debugLag, steps.debugDrop, steps.weight);
    }

    // ¿Se están viendo los pasos procedurales en este jugador? (PunchyCompat: entonces Punchy se aparta)
    public static boolean isAnimating(AbstractClientPlayer player) {
        Steps steps = stepsOf(player);
        return steps != null && steps.isActive();
    }

    // Lo que calculan los pasos en este fotograma, para la cojera por hambre (HungerLimp), que se monta encima y tiene que ir AL MISMO
    // RITMO: dónde va el pie derecho en su ciclo (0 a 1; el izquierdo, medio ciclo después), cuánto se ven los pasos (0 a 1), cuánto anda
    // (0 quieto, 1 a paso normal), qué parte del ciclo va apoyado cada pie, lo alto que levanta el pie, y el muslo (pitch) y la rodilla de
    // cada pierna. Solo lee: no cambia nada de los pasos. null si este jugador no tiene pasos
    public record Gait(float uRight, float weight, float amount, float stance, float lift, float rightPitch, float rightKnee, float leftPitch,
            float leftKnee) {
    }

    public static Gait gait(AbstractClientPlayer player, float delta) {
        Steps steps = stepsOf(player);
        if (steps == null) {
            return null;
        }
        steps.compute(delta);
        if (steps.w <= 0.0f) {
            return new Gait(0.0f, 0.0f, 0.0f, STANCE_WALK, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
        }
        float spd = Mth.lerp(delta, steps.speedO, steps.speed);
        float guard = Mth.lerp(delta, steps.guardO, steps.guard);
        float amount = amountOf(spd, guard);
        float run = Mth.clamp((spd - WALK_SPEED) / (SPRINT_SPEED - WALK_SPEED), 0.0f, 1.0f);
        double cycle = Mth.lerp(delta, steps.phaseO, steps.phase) / (Math.PI * 2.0);
        return new Gait((float) (cycle - Math.floor(cycle)), steps.w, amount, Mth.lerp(run, STANCE_WALK, STANCE_RUN),
                Mth.lerp(guard, Mth.lerp(run, LIFT_WALK, LIFT_SPRINT), GUARD_LIFT) * amount, steps.rightLegPitch, steps.rightKnee, steps.leftLegPitch, steps.leftKnee);
    }

    // El suelo de ese pie respecto a los pies del jugador, si queda más abajo (bajando un escalón; si no, 0): para FeetGuard
    static float floorOf(AbstractClientPlayer player, boolean right) {
        Steps steps = stepsOf(player);
        return steps == null || !steps.isActive() ? 0.0f : (float) Math.min(0.0, right ? steps.debugGroundRight : steps.debugGroundLeft);
    }

    // Para la primera persona (Comfy's First Person, por reflexión): cuánto se corre al estilo de dibujo animado (0 a 1) y cómo va cada brazo
    // (derecho e izquierdo: 1 = atrás del todo, -1 = delante del todo)
    public static float[] cartoonRun(AbstractClientPlayer player, float delta) {
        Steps steps = stepsOf(player);
        if (steps == null) {
            return new float[3];
        }
        steps.compute(delta);
        return steps.w <= 0.0f ? new float[3] : new float[] { steps.toon * steps.w, steps.toonRight, steps.toonLeft };
    }

    private static final class Steps implements IAnimation {
        private final AbstractClientPlayer player;
        private float weight;
        private float weightO;
        private double phase;
        private double phaseO;
        private float speed;
        private float speedO;
        // Hacia dónde camina respecto a donde mira el cuerpo (adelante y a la derecha; de largo 1)
        private float dirForward = 1.0f;
        private float dirRight;
        private int age;
        private int airTicks;
        // La altura "suavizada" del cuerpo (va detrás de la de verdad al subir o bajar un escalón)
        private double smoothY = Double.NaN;
        private double smoothYO;
        // Para las pruebas: lo último que se calculó (suelo de cada pie, bajada por el terreno, retraso del escalón y bajada total)
        private double debugGroundRight;
        private double debugGroundLeft;
        private float debugTerrain;
        private float debugLag;
        private float debugDrop;

        // Lo calculado para este fotograma
        private float frameDelta = Float.NaN;
        private int frameAge = -1;
        private float w;
        private float bodyY;
        private float rightLegPitch;
        private float rightLegRoll;
        private float rightKnee;
        private float leftLegPitch;
        private float leftLegRoll;
        private float leftKnee;
        private float rightArm;
        private float leftArm;
        private float rightElbow;
        private float leftElbow;
        private float armOpen;
        // Correr rápido: cuánto pesa (0 a 1) y el giro hacia dentro / la apertura de cada brazo
        private float fast;
        private float fastO;
        // Cubriéndose (0 a 1)
        private float guard;
        private float guardO;
        // Correr de dibujo animado: cuánto pesa en este fotograma, cómo va cada brazo y la torsión de hombros
        private float toon;
        private float toonRight;
        private float toonLeft;
        private float rightArmYaw;
        private float leftArmYaw;
        private float rightArmRoll;
        private float leftArmRoll;
        // El cuerpo entero (radianes y bloques): inclinación hacia delante, giro de la cadera, ladeo y balanceo de lado; los hombros
        // (torso) y la cabeza, que compensa para seguir mirando al frente
        private float bodyPitch;
        private float bodyYaw;
        private float bodyRoll;
        private float bodyX;
        private float torsoYaw;
        private float headPitch;
        private float headYaw;
        // Vadeando: cuánto (0 a 1, según lo hondo del agua y la opción) y el anterior
        private float wade;
        private float wadeO;

        Steps(AbstractClientPlayer player) {
            this.player = player;
        }

        void update(boolean enabled) {
            age++;
            weightO = weight;
            phaseO = phase;
            speedO = speed;
            // En el aire un momento sin haber saltado (bajando un escalón o un bordillo) sigue andando; si salta o cae de verdad, no
            airTicks = player.onGround() ? 0 : airTicks + 1;
            boolean grounded = player.onGround() || airTicks <= AIR_GRACE && player.getDeltaMovement().y <= 0.05;
            // En el agua solo se anda si es poco honda (vadear): por los pies o hasta la cintura, tocando el fondo, sin nadar ni con la cabeza
            // bajo el agua (más honda es cosa del nado)
            double waterDepth = player.isInWater() ? player.getFluidHeight(net.minecraft.tags.FluidTags.WATER) : 0.0;
            boolean shallow = player.isInWater() && Config.WADE_ANIMATION.get() && !player.isUnderWater() && waterDepth < WADE_MAX;
            boolean on = enabled && grounded && !player.isCrouching() && !player.isSwimming() && !player.isVisuallyCrawling()
                    && !player.isPassenger() && !player.isSleeping() && !player.isFallFlying() && !player.onClimbable()
                    && (!player.isInWater() || shallow) && !player.getAbilities().flying && !player.isSpectator();
            weight = on ? Math.min(1.0f, weight + 1.0f / BLEND_TICKS) : Math.max(0.0f, weight - 1.0f / BLEND_TICKS);
            wadeO = wade;
            float wadeTarget = shallow && waterDepth >= WADE_MIN
                    ? Mth.clamp((float) waterDepth / WADE_FULL_DEPTH, 0.35f, 1.0f) * Config.WADE_INTENSITY.get().floatValue() : 0.0f;
            wade += (wadeTarget - wade) * 0.15f;
            if (wade < 0.005f && wadeTarget == 0.0f) {
                wade = 0.0f;
            }
            fastO = fast;
            fast = MovementsBridge.fastSprint(player) ? Math.min(1.0f, fast + 0.25f) : Math.max(0.0f, fast - 0.25f);
            guardO = guard;
            guard = CombatBridge.isGuarding(player) ? Math.min(1.0f, guard + 0.25f) : Math.max(0.0f, guard - 0.25f);
            // La cadera alcanza poco a poco la altura del jugador (Minecraft lo sube de golpe al pisar un escalón). Si el salto de altura es
            // grande (teletransporte, caída) o no se está andando, se pone de una vez
            double y = player.getY();
            // (cayendo deprisa también: en un tick se baja más que cualquier escalón. Si no, al tocar el suelo el cuerpo se quedaba arriba y el jugador
            // flotaba un instante, hasta 0,2 bloques)
            if (Double.isNaN(smoothY) || Math.abs(y - smoothY) > 1.2 || player.yo - y > 0.62 || !on) {
                smoothY = y;
            }
            smoothYO = smoothY;
            smoothY += (y - smoothY) * STEP_SMOOTH;
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            double moved = Math.sqrt(dx * dx + dz * dz);
            if (moved > 0.6) {
                // Un teletransporte no es un paso
                moved = 0.0;
            }
            speed += ((float) moved - speed) * 0.4f;
            // La zancada crece al correr: el ritmo de pasos sube menos que la velocidad
            float run = Mth.clamp((speed - WALK_SPEED) / (SPRINT_SPEED - WALK_SPEED), 0.0f, 1.0f);
            float stride = Mth.lerp(run, STRIDE_WALK, STRIDE_SPRINT) * (1.0f + WADE_STRIDE * wade) * fastStride(fast);
            stride = Mth.lerp(guard, stride, guardStride(speed));
            double cycleBefore = phase / (Math.PI * 2.0);
            phase += moved / stride * Math.PI * 2.0;
            // Vadeando: una salpicadura en cada pisada (el derecho apoya al empezar su ciclo; el izquierdo, a mitad)
            if (wade > 0.2f && on && speed > 0.03f && Config.WADE_SPLASHES.get()) {
                double cycleNow = phase / (Math.PI * 2.0);
                if (Math.floor(cycleNow) > Math.floor(cycleBefore)) {
                    splash(true);
                }
                if (Math.floor(cycleNow + 0.5) > Math.floor(cycleBefore + 0.5)) {
                    splash(false);
                }
            }
            // Hacia dónde camina, visto desde el cuerpo (hacia atrás o de lado también)
            if (moved > 0.01) {
                float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
                double fx = -Mth.sin(yaw);
                double fz = Mth.cos(yaw);
                float forward = (float) ((dx * fx + dz * fz) / moved);
                float right = (float) ((dx * -fz + dz * fx) / moved);
                dirForward += (forward - dirForward) * 0.5f;
                dirRight += (right - dirRight) * 0.5f;
                float length = Mth.sqrt(dirForward * dirForward + dirRight * dirRight);
                if (length > 1.0e-3f) {
                    dirForward /= length;
                    dirRight /= length;
                }
            }
        }

        private static float fastStride(float fast) {
            return Config.cartoonRun() ? 1.0f + TOON_FAST_STRIDE * fast : 1.0f;
        }

        // Una salpicadura donde pisa ese pie, en la superficie del agua: unas gotas que saltan (solo se ve; el chapoteo ya lo suena Minecraft
        // al moverse por el agua). Solo cerca de la cámara
        private void splash(boolean right) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || player.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > 32.0 * 32.0) {
                return;
            }
            float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
            double fx = -Mth.sin(yaw);
            double fz = Mth.cos(yaw);
            double side = right ? HIP_SIDE : -HIP_SIDE;
            double x = player.getX() + fx * 0.15 - fz * side;
            double z = player.getZ() + fz * 0.15 + fx * side;
            // La superficie: la altura del agua del bloque de los pies (o del de encima, si también es agua)
            net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.containing(x, player.getY() + 0.05, z);
            if (mc.level.getFluidState(pos.above()).is(net.minecraft.tags.FluidTags.WATER)) {
                pos = pos.above();
            }
            net.minecraft.world.level.material.FluidState fluid = mc.level.getFluidState(pos);
            if (!fluid.is(net.minecraft.tags.FluidTags.WATER)) {
                return;
            }
            double y = pos.getY() + fluid.getHeight(mc.level, pos) + 0.02;
            var random = player.getRandom();
            int count = 4 + (int) (wade * 5.0f);
            for (int i = 0; i < count; i++) {
                double ox = (random.nextDouble() - 0.5) * 0.35;
                double oz = (random.nextDouble() - 0.5) * 0.35;
                mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.SPLASH, x + ox, y, z + oz, ox * 0.4, 0.12 + random.nextDouble() * 0.08,
                        oz * 0.4);
            }
            // (y un anillo de burbujitas en la superficie)
            for (int i = 0; i < 3; i++) {
                double a = random.nextDouble() * Math.PI * 2.0;
                mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP, x + Math.cos(a) * 0.25, y, z + Math.sin(a) * 0.25, 0.0, 0.0, 0.0);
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

        private void compute(float delta) {
            if (delta == frameDelta && age == frameAge) {
                return;
            }
            frameDelta = delta;
            frameAge = age;
            float blend = Mth.lerp(delta, weightO, weight);
            w = blend * blend * (3.0f - 2.0f * blend);
            if (w <= 0.0f) {
                return;
            }
            float spd = Mth.lerp(delta, speedO, speed);
            float gd = Mth.lerp(delta, guardO, guard);
            float amount = amountOf(spd, gd);
            float run = Mth.clamp((spd - WALK_SPEED) / (SPRINT_SPEED - WALK_SPEED), 0.0f, 1.0f);
            // Vadeando (0 a 1): pasos altos y pesados, como sacando las piernas del agua
            float wd = Mth.lerp(delta, wadeO, wade);
            float stride = Mth.lerp(run, STRIDE_WALK, STRIDE_SPRINT) * (1.0f + WADE_STRIDE * wd) * fastStride(Mth.lerp(delta, fastO, fast));
            stride = Mth.lerp(gd, stride, guardStride(spd));
            // Medio paso: lo que se adelanta (y se atrasa) cada pie respecto a la cadera
            float half = Mth.lerp(gd, Mth.lerp(run, HALF_STEP_WALK, HALF_STEP_SPRINT), guardHalf(spd)) * amount * (1.0f + 0.08f * wd);
            float lift = Mth.lerp(gd, Mth.lerp(run, LIFT_WALK, LIFT_SPRINT), GUARD_LIFT) * amount * (1.0f + WADE_LIFT * wd);
            float stance = Mth.lerp(run, STANCE_WALK, STANCE_RUN);
            double p = Mth.lerp(delta, phaseO, phase);
            // Dónde va cada pie en su ciclo (de 0 a 1; el izquierdo, medio ciclo después)
            double cycle = p / (Math.PI * 2.0);
            double uRight = cycle - Math.floor(cycle);
            double uLeft = uRight + 0.5 - Math.floor(uRight + 0.5);

            // Dónde está el jugador y hacia dónde mira su cuerpo en este fotograma
            double px = Mth.lerp(delta, player.xo, player.getX());
            double py = Mth.lerp(delta, player.yo, player.getY());
            double pz = Mth.lerp(delta, player.zo, player.getZ());
            float yaw = Mth.rotLerp(delta, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
            double fx = -Mth.sin(yaw);
            double fz = Mth.cos(yaw);
            // (a la derecha del jugador)
            double rx = -fz;
            double rz = fx;

            // Cada pie: APOYADO (se queda en el suelo y pasa por debajo del cuerpo, de delante a atrás, a ritmo constante) y luego POR EL
            // AIRE (se adelanta en un arco, despegando y aterrizando suave). Ver gaitStep y gaitLift
            float stepRight = gaitStep(uRight, stance) * half;
            float stepLeft = gaitStep(uLeft, stance) * half;
            float liftRight = gaitLift(uRight, stance) * lift;
            float liftLeft = gaitLift(uLeft, stance) * lift;
            // Dónde está cada pie ahora (en el mundo): su hueco a cada lado, más el paso en la dirección en que camina
            double rightX = px + fx * stepRight * dirForward + rx * (HIP_SIDE + stepRight * dirRight);
            double rightZ = pz + fz * stepRight * dirForward + rz * (HIP_SIDE + stepRight * dirRight);
            double leftX = px + fx * stepLeft * dirForward + rx * (-HIP_SIDE + stepLeft * dirRight);
            double leftZ = pz + fz * stepLeft * dirForward + rz * (-HIP_SIDE + stepLeft * dirRight);
            // La altura de cada pie, con ANTICIPACIÓN: el pie que va por el aire mira también dónde va a aterrizar
            double groundRight = footGround(rightX, rightZ, uRight, stance, half, stride, amount, py, fx, fz, rx, rz);
            double groundLeft = footGround(leftX, leftZ, uLeft, stance, half, stride, amount, py, fx, fz, rx, rz);
            // Un pie solo baja a buscar el suelo por debajo de donde está de pie si DE VERDAD está bajando (un escalón, una cuesta: Minecraft ya lo
            // ha bajado y la cadera va por detrás) o, andando, un poco. Parado junto a un borde, los pies cuelgan sobre el bloque de abajo pero
            // el jugador sigue de pie arriba: antes la cadera bajaba hasta 0,38 bloques y el cuerpo se hundía (también al girar la cámara, que
            // gira el cuerpo y mueve los pies sobre el borde)
            float lagNow = (float) (Mth.lerp(delta, smoothYO, smoothY) - py);
            boolean descending = lagNow > 0.01f || player.getDeltaMovement().y < -0.1;
            // (en llano, ya nada: buscar 0,3 bloques por debajo hacía que la cadera bajara sola al andar y el cuerpo se hundía)
            double reachDown = descending ? PROBE_DOWN : 0.0;
            groundRight = Math.max(groundRight, py - reachDown);
            groundLeft = Math.max(groundLeft, py - reachDown);

            // La cadera, como al andar de verdad: lo más ALTA cuando las piernas se cruzan (la de apoyo recta bajo el cuerpo) y lo más BAJA
            // cuando están abiertas, una delante y otra detrás (ahí baja lo justo para que lleguen). Corriendo va algo más baja (rodillas
            // dobladas). Baja además cuando un pie pisa más abajo que el jugador (escalón hacia abajo, borde), y va algo por detrás del
            // cuerpo al subir o bajar un escalón (smoothY: Minecraft sube al jugador de golpe, así la cadera llega con los pies apoyados)
            float needed = Math.max(0.0f, HIP_HEIGHT - Mth.sqrt(Math.max(0.0f, REACH * REACH * 0.97f - half * half)));
            float spread = half > 1.0e-3f ? Math.min(1.0f, Math.abs(stepRight - stepLeft) / (2.0f * half)) : 0.0f;
            float gaitDrop = (needed * Mth.lerp(run, 1.0f, 0.75f) + BOB * amount * (1.0f + WADE_BOB * wd)) * spread * spread + 0.03f * run * amount;
            float terrainDrop = (float) Mth.clamp(py - Math.min(groundRight, groundLeft), 0.0, MAX_TERRAIN_DROP);
            float lag = (float) (Mth.lerp(delta, smoothYO, smoothY) - py);
            float drop = gaitDrop + terrainDrop - lag;
            // Pero nunca tan baja que el pie del escalón de arriba quede a la altura de la cadera (la pierna se iría en horizontal)
            double highest = Math.max(groundRight, groundLeft);
            drop = (float) Math.min(drop, py + HIP_HEIGHT - (highest + MIN_LEG));
            // Opción "walkBodyDrop" apagada: el cuerpo nunca baja al andar (las piernas se apañan con la cadera a su altura normal)
            if (!com.comfyghoster.comfysanimations.Config.WALK_BODY_DROP.get()) {
                drop = Math.min(0.0f, drop);
            }
            debugGroundRight = groundRight - py;
            debugGroundLeft = groundLeft - py;
            debugTerrain = terrainDrop;
            debugLag = lag;
            debugDrop = drop;
            bodyY = -drop;
            double hipY = py + HIP_HEIGHT - drop;

            // El cuerpo entero acompaña al paso:
            // - inclinado hacia delante (más corriendo; hacia atrás si camina de espaldas)
            bodyPitch = -Mth.lerp(run, LEAN_WALK, LEAN_RUN) * amount * dirForward;
            // (vadeando, el torso va algo más inclinado, empujando contra el agua; parado en el agua, un poco)
            bodyPitch -= WADE_LEAN * wd * Mth.lerp(amount, 0.3f, 1.0f) * Math.max(0.0f, dirForward);
            // - el peso sobre el pie que apoya: la cadera se mece hacia ese lado (a mitad de su apoyo) y el cuerpo se ladea un poco
            // (vadeando, más: cada paso pesa)
            float sway = (float) Math.cos(Math.PI * 2.0 * (uRight - stance * 0.5)) * Mth.lerp(run, SWAY_WALK, SWAY_RUN) * amount
                    * (1.0f + 0.6f * wd);
            bodyX = sway;
            bodyRoll = -sway * SWAY_ROLL;
            // - la cadera gira con las piernas (adelanta el lado de la que va delante) y los hombros, al contrario; la cabeza lo deshace
            float twist = half > 1.0e-3f ? (stepRight - stepLeft) / (2.0f * half) : 0.0f;
            bodyYaw = twist * Mth.lerp(run, PELVIS_TWIST_WALK, PELVIS_TWIST_RUN) * amount * dirForward;
            // (OJO con los signos: el tronco y la cabeza giran en el espacio del modelo, que va AL REVÉS que el del cuerpo entero. Por eso el mismo
            // signo es girar al contrario. Y la cabeza no cuelga del tronco: solo tiene que deshacer el giro del cuerpo)
            torsoYaw = bodyYaw * TORSO_COUNTER;
            headYaw = bodyYaw;
            // (mismo signo que el cuerpo: la cabeza gira en el espacio del modelo, al revés; antes se agachaba el doble)
            // - la cabeza mira al frente aunque el cuerpo se incline, con un leve cabeceo a cada paso
            headPitch = bodyPitch * 0.85f + 0.025f * amount * (float) Math.sin(Math.PI * 4.0 * uRight);

            // La IK de cada pierna (el cuerpo inclinado también inclina las piernas: se les resta para que lleguen igual al suelo)
            float[] right = solveLeg(rightX - (px + rx * HIP_SIDE), groundRight + liftRight - hipY, rightZ - (pz + rz * HIP_SIDE), fx, fz, rx, rz);
            float[] left = solveLeg(leftX - (px - rx * HIP_SIDE), groundLeft + liftLeft - hipY, leftZ - (pz - rz * HIP_SIDE), fx, fz, rx, rz);
            rightLegPitch = right[0] - bodyPitch;
            rightLegRoll = right[1];
            rightKnee = right[2];
            leftLegPitch = left[0] - bodyPitch;
            leftLegRoll = left[1];
            leftKnee = left[2];

            // Los brazos, como péndulos al contrario que la pierna de su lado (pierna adelante, brazo atrás), un poco retrasados. El que va
            // hacia delante dobla más el codo; corriendo van doblados, bombeando, y algo abiertos
            float armSwing = Mth.lerp(run, ARM_SWING_WALK, ARM_SWING_RUN) * amount * dirForward;
            float backRight = (float) Math.cos(Math.PI * 2.0 * (uRight - ARM_LAG));
            float backLeft = (float) Math.cos(Math.PI * 2.0 * (uLeft - ARM_LAG));
            // Corriendo, el brazo que va hacia delante sube más (y el de atrás algo menos), y los dos van algo recogidos
            rightArm = armSwingAngle(backRight, armSwing, run) - ARM_CARRY_RUN * run * amount;
            leftArm = armSwingAngle(backLeft, armSwing, run) - ARM_CARRY_RUN * run * amount;
            float elbowBase = Mth.lerp(run, ELBOW_WALK, ELBOW_RUN) * Math.max(amount, 0.3f);
            float elbowForward = Mth.lerp(run, ELBOW_FORWARD_WALK, ELBOW_FORWARD_RUN) * amount;
            rightElbow = elbowBase + elbowForward * Math.max(0.0f, -backRight);
            leftElbow = elbowBase + elbowForward * Math.max(0.0f, -backLeft);
            armOpen = ARM_OPEN_RUN * run * amount;
            rightArmYaw = 0.0f;
            leftArmYaw = 0.0f;
            rightArmRoll = armOpen;
            leftArmRoll = -armOpen;
            // VADEANDO: los brazos se abren para equilibrarse (algo adelantados, los codos más doblados) y se balancean menos; con cada paso
            // el brazo del lado que apoya sube un poco (el equilibrio sobre esa pierna)
            if (wd > 0.0f) {
                float balance = (float) Math.cos(Math.PI * 2.0 * (uRight - stance * 0.5)) * amount;
                rightArm = rightArm * (1.0f - WADE_SWING_CUT * wd) - WADE_ARM_FORWARD * wd;
                leftArm = leftArm * (1.0f - WADE_SWING_CUT * wd) - WADE_ARM_FORWARD * wd;
                rightElbow += WADE_ELBOW * wd;
                leftElbow += WADE_ELBOW * wd;
                rightArmRoll += WADE_ARM_OPEN * wd * (1.0f + 0.25f * balance);
                leftArmRoll -= WADE_ARM_OPEN * wd * (1.0f - 0.25f * balance);
            }

            // CORRER RÁPIDO: brazos amplios pero SUAVES, como un velocista: hacia atrás el brazo llega muy por detrás del torso con el codo casi
            // estirado; hacia delante se dobla el codo y el puño sube hasta el pecho, cerrándose hacia el centro. Van al ritmo de las piernas pero
            // algo más retrasados y con la forma suavizada (sin el molinillo de antes, que se veía nervioso). El cuerpo va más inclinado
            float f = Mth.lerp(delta, fastO, fast);
            float fastK = f * f * (3.0f - 2.0f * f) * amount;
            // (con la carrera de dibujo animado encendida, estos brazos no se usan: solo queda la inclinación, y los brazos los pone ella)
            if (Config.cartoonRun()) {
                bodyPitch -= FAST_LEAN * fastK;
                headPitch -= FAST_LEAN * fastK * 0.85f;
            } else if (fastK > 0.0f) {
                double angleRight = Math.PI * 2.0 * (uRight - FAST_ARM_LAG);
                double angleLeft = Math.PI * 2.0 * (uLeft - FAST_ARM_LAG);
                float softRight = soft((float) Math.cos(angleRight));
                float softLeft = soft((float) Math.cos(angleLeft));
                float circleRight = (float) Math.sin(angleRight);
                float circleLeft = (float) Math.sin(angleLeft);
                rightArm = Mth.lerp(fastK, rightArm, softRight * (softRight > 0.0f ? FAST_ARM_BACK : FAST_ARM_FORWARD));
                leftArm = Mth.lerp(fastK, leftArm, softLeft * (softLeft > 0.0f ? FAST_ARM_BACK : FAST_ARM_FORWARD));
                // (el codo: estirado atrás, doblado del todo delante; con curva suave para que no "chasquee")
                float foldRight = smooth01(0.5f - 0.5f * softRight);
                float foldLeft = smooth01(0.5f - 0.5f * softLeft);
                rightElbow = Mth.lerp(fastK, rightElbow, Mth.lerp(foldRight, FAST_ELBOW_MIN, FAST_ELBOW_MAX));
                leftElbow = Mth.lerp(fastK, leftElbow, Mth.lerp(foldLeft, FAST_ELBOW_MIN, FAST_ELBOW_MAX));
                // (abrir: el derecho hacia +z y el izquierdo hacia -z; hacia dentro: el derecho gira a -y y el izquierdo a +y)
                rightArmRoll = Mth.lerp(fastK, rightArmRoll, FAST_ARM_OPEN + FAST_ARM_CIRCLE * circleRight);
                leftArmRoll = Mth.lerp(fastK, leftArmRoll, -(FAST_ARM_OPEN + FAST_ARM_CIRCLE * circleLeft));
                rightArmYaw = -FAST_ARM_INWARD * foldRight * fastK;
                leftArmYaw = FAST_ARM_INWARD * foldLeft * fastK;
                bodyPitch -= FAST_LEAN * fastK;
                headPitch -= FAST_LEAN * fastK * 0.85f;
            }

            // CORRER DE DIBUJO ANIMADO (corriendo hacia delante, normal o rápido; con hambre se cojea)
            toon = Config.cartoonRun() && !MovementsBridge.isHungry(player)
                    ? smooth01(run * 1.2f) * amount * Math.max(0.0f, dirForward) * (1.0f - wd) : 0.0f;
            if (toon > 0.0f) {
                toonRight = soft((float) Math.cos(Math.PI * 2.0 * (uRight - TOON_ARM_LAG)));
                toonLeft = -toonRight;
                float frontRight = smooth01(0.5f - 0.5f * toonRight);
                float frontLeft = 1.0f - frontRight;
                rightArm = Mth.lerp(toon, rightArm, toonRight * (toonRight > 0.0f ? TOON_ARM_BACK : TOON_ARM_FORWARD));
                leftArm = Mth.lerp(toon, leftArm, toonLeft * (toonLeft > 0.0f ? TOON_ARM_BACK : TOON_ARM_FORWARD));
                rightArmRoll = Mth.lerp(toon, rightArmRoll, Mth.lerp(frontRight, TOON_OPEN_BACK, TOON_OPEN_FORWARD));
                leftArmRoll = Mth.lerp(toon, leftArmRoll, -Mth.lerp(frontLeft, TOON_OPEN_BACK, TOON_OPEN_FORWARD));
                rightArmYaw = Mth.lerp(toon, rightArmYaw, -TOON_INWARD * frontRight);
                leftArmYaw = Mth.lerp(toon, leftArmYaw, TOON_INWARD * frontLeft);
                rightElbow = Mth.lerp(toon, rightElbow, Mth.lerp(frontRight, TOON_ELBOW_BACK, TOON_ELBOW_FORWARD));
                leftElbow = Mth.lerp(toon, leftElbow, Mth.lerp(frontLeft, TOON_ELBOW_BACK, TOON_ELBOW_FORWARD));
                // Los hombros se retuercen hacia el brazo que va atrás, y la cabeza sigue mirando al frente
                torsoYaw = Mth.lerp(toon, torsoYaw, TOON_TWIST * twist);
                // El cuerpo se vence hacia el pie que apoya y bota mientras los dos van por el aire (las piernas suben con él)
                float lean = (float) Math.cos(Math.PI * 2.0 * (uRight - stance * 0.5));
                bodyRoll -= TOON_ROLL * lean * toon;
                float hop = 0.5f + 0.5f * (float) Math.cos(Math.PI * 4.0 * (uRight - (stance + 0.5f) * 0.5f));
                bodyY += TOON_HOP * hop * hop * toon;
                // El talón al trasero al despegar, y la pierna un poco hacia fuera
                float heelRight = heel(uRight, stance) * toon;
                float heelLeft = heel(uLeft, stance) * toon;
                // (la rodilla, con tope: más doblada, el pantalón se deforma en pico; el muslo se echa atrás para que el talón suba igual)
                rightKnee = Math.max(rightKnee * (1.0f - toon), Math.min(rightKnee + TOON_HEEL * heelRight, TOON_KNEE_MAX));
                leftKnee = Math.max(leftKnee * (1.0f - toon), Math.min(leftKnee + TOON_HEEL * heelLeft, TOON_KNEE_MAX));
                rightLegPitch += TOON_THIGH_BACK * heelRight;
                leftLegPitch += TOON_THIGH_BACK * heelLeft;
                rightLegRoll += TOON_LEG_OUT * heelRight;
                leftLegRoll -= TOON_LEG_OUT * heelLeft;
            }
        }

        // Suaviza el balanceo: se queda un poco más en los extremos (atrás y delante) y pasa por el medio con calma, como un brazo con peso
        private static float soft(float c) {
            return Math.signum(c) * (float) Math.pow(Math.abs(c), 0.8);
        }

        // El talón que sube por detrás (0 a 1): en la primera parte del vuelo del pie
        private static float heel(double u, float stance) {
            double t = (u - stance) / (1.0 - stance);
            return t <= 0.0 || t >= 0.75 ? 0.0f : (float) Math.sin(Math.PI * t / 0.75);
        }

        private static float smooth01(float x) {
            x = Mth.clamp(x, 0.0f, 1.0f);
            return x * x * (3.0f - 2.0f * x);
        }

        // El ángulo de un brazo (grados; negativo = hacia delante) según su balanceo: corriendo, hacia delante sube más
        private static float armSwingAngle(float back, float swing, float run) {
            return back > 0.0f ? back * swing * (1.0f - 0.15f * run) : back * swing * (1.0f + ARM_RAISE_RUN * run);
        }

        // El paso de un pie (u: dónde va en su ciclo, de 0 a 1): cuánto va adelantado, de +1 (delante) a -1 (detrás).
        // Apoyado (la primera parte del ciclo) pasa de delante a atrás a ritmo constante, pegado al suelo; por el aire vuelve adelante
        // acelerando y frenando (suave)
        private static float gaitStep(double u, float stance) {
            if (u < stance) {
                return (float) (1.0 - 2.0 * u / stance);
            }
            double t = (u - stance) / (1.0 - stance);
            double eased = t * t * (3.0 - 2.0 * t);
            return (float) (-1.0 + 2.0 * eased);
        }

        // Cuánto se levanta un pie (de 0 a 1): nada mientras apoya; por el aire, un arco que sube deprisa al despegar (para no arrastrar
        // la punta) y baja suave hasta aterrizar
        private static float gaitLift(double u, float stance) {
            if (u < stance) {
                return 0.0f;
            }
            double t = (u - stance) / (1.0 - stance);
            return (float) Math.sin(Math.PI * Math.pow(t, 0.8));
        }

        // La altura del suelo para un pie. Apoyado (el coseno de su fase es negativo): el suelo justo debajo. Por el aire: también mira
        // DÓNDE VA A ATERRIZAR (por delante: lo que le queda de paso más lo que avanzará el cuerpo mientras tanto). Si ahí hay un escalón
        // más alto, sube hacia él desde la primera mitad del paso (así libra el borde); si es más bajo, se queda arriba hasta la mitad
        // y luego baja (así no atraviesa el borde del que sale)
        private double footGround(double x, double z, double u, float stance, float half, float stride, float amount, double py, double fx,
                double fz, double rx, double rz) {
            double here = ground(x, py, z);
            if (amount < 0.05f || u < stance) {
                return here;
            }
            // Cuánto lleva de vuelo (de 0 al despegar a 1 al aterrizar) y dónde aterrizará: lo que le queda al pie por adelantarse más lo
            // que avanzará el cuerpo mientras tanto
            double progress = (u - stance) / (1.0 - stance);
            double ahead = (1.0 - progress) * (half * 2.0 + stride * (1.0 - stance));
            double landX = x + (fx * dirForward + rx * dirRight) * ahead;
            double landZ = z + (fz * dirForward + rz * dirRight) * ahead;
            double land = ground(landX, py, landZ);
            // Solo se anticipa lo que el jugador puede subir andando: losas y peldaños (medio bloque, 0,6 con margen). Un bloque entero
            // no lo sube: antes el pie se levantaba hacia él y, al chocar, parecía que se elevaba en el aire
            if (land - py > ANTICIPATE_MAX_UP) {
                land = here;
            }
            if (land > here) {
                return Mth.lerp(Math.min(1.0, progress * 2.0), here, land);
            }
            return Mth.lerp(Math.max(0.0, progress * 2.0 - 1.0), here, land);
        }

        // Dónde está el suelo bajo ese punto (la altura de lo que pisa: losas, escaleras, el borde de un bloque...).
        // Si el rayo no encuentra nada (un pie sobre el vacío al borde de un bloque, o lo que pisa no es un bloque: un barco o una
        // estructura de Sable o de Create) o empieza dentro de un bloque (pegado a una pared): si está apoyado, el pie se queda a la altura
        // de sus pies (si no, la cadera bajaba para alcanzarlo y el cuerpo se hundía en el suelo); si no, más abajo (cuelga estirado)
        private double ground(double x, double y, double z) {
            BlockHitResult hit = player.level().clip(new ClipContext(new Vec3(x, y + PROBE_UP, z), new Vec3(x, y - PROBE_DOWN, z),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.isInside()) {
                // El rayo empezó DENTRO de un bloque: en una escalera, el pie que va por el aire mira dónde aterrizará y eso puede ser dos
                // peldaños más arriba (+1 bloque). Se vuelve a buscar desde más arriba: si ahí encima hay un suelo al alcance de un paso, el
                // pie se apoya en él (antes se quedaba a la altura de los pies y se metía dentro del peldaño)
                BlockHitResult high = player.level().clip(new ClipContext(new Vec3(x, y + PROBE_UP_STAIRS, z), new Vec3(x, y, z),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                if (high.getType() != HitResult.Type.MISS && !high.isInside() && high.getLocation().y <= y + ANTICIPATE_MAX_UP) {
                    return high.getLocation().y;
                }
            }
            if (hit.getType() == HitResult.Type.MISS || hit.isInside()) {
                return player.onGround() ? y : y - PROBE_DOWN;
            }
            return hit.getLocation().y;
        }

        // La IK de una pierna. (vx, vy, vz): del pivote de la cadera al pie, en el mundo; (fx, fz) hacia delante y (rx, rz) hacia la derecha
        // del cuerpo. Devuelve el giro del muslo hacia atrás (pitch, radianes: negativo = adelante), su giro hacia el lado (roll) y lo
        // que se dobla la rodilla (radianes)
        private static float[] solveLeg(double vx, double vy, double vz, double fx, double fz, double rx, double rz) {
            // Si el suelo queda fuera de su alcance (muy abajo o muy lejos), el pie no se va a buscarlo estirando la pierna de lado o hacia
            // atrás: cuelga casi recto hacia abajo
            float forward = Mth.clamp((float) (vx * fx + vz * fz), -0.55f, 0.55f);
            float side = Mth.clamp((float) (vx * rx + vz * rz), -0.25f, 0.25f);
            float down = Mth.clamp((float) -vy, 0.05f, REACH);
            // De lado: la pierna se abre (roll) hasta el pie; en ese plano inclinado, la distancia hacia abajo es un poco mayor
            float roll = (float) Math.atan2(side, down);
            float downInPlane = Mth.sqrt(down * down + side * side);
            // Distancia de la cadera al pie (no puede ser más que la pierna estirada ni casi nada)
            float distance = Mth.clamp(Mth.sqrt(forward * forward + downInPlane * downInPlane), 0.15f, REACH);
            // LEY DE LOS COSENOS (en el triángulo muslo - espinilla - línea cadera-pie):
            // - el ángulo de la rodilla (entre muslo y espinilla); lo que se dobla es lo que le falta para estar recta (180 grados)
            float kneeInside = (float) Math.acos(Mth.clamp((THIGH * THIGH + SHIN * SHIN - distance * distance) / (2.0f * THIGH * SHIN), -1.0f, 1.0f));
            float knee = Mth.PI - kneeInside;
            // - el ángulo entre el muslo y la línea cadera-pie: el muslo va un poco más adelantado que esa línea (la rodilla hacia delante)
            float thighOffset = (float) Math.acos(Mth.clamp((THIGH * THIGH + distance * distance - SHIN * SHIN) / (2.0f * THIGH * distance), -1.0f, 1.0f));
            // Hacia dónde apunta la línea cadera-pie (adelante = positivo), más lo que se adelanta el muslo. En Minecraft el giro de la
            // pierna hacia atrás es positivo: por eso el signo menos
            float pitch = -((float) Math.atan2(forward, downInPlane) + thighOffset);
            return new float[] { pitch, roll, knee };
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
            // Los brazos no se tocan si está golpeando o usando algo (arco, escudo, comer...), ni con una ballesta cargada en la mano (se
            // sostiene con los dos brazos hacia delante, la pose de Minecraft, sin "usarla")
            boolean armsFree = !player.isUsingItem() && player.getAttackAnim(tickDelta) <= 0.0f && !holdsLoadedCrossbow(player)
                    && !holdsAtlasTwoHanded(player);
            if (type == TransformType.BEND) {
                return switch (modelName) {
                    case "rightLeg" -> bend(value0, rightKnee);
                    case "leftLeg" -> bend(value0, leftKnee);
                    case "rightArm" -> armsFree ? bend(value0, rightElbow * Mth.DEG_TO_RAD * ARM_BEND_SIGN) : value0;
                    case "leftArm" -> armsFree ? bend(value0, leftElbow * Mth.DEG_TO_RAD * ARM_BEND_SIGN) : value0;
                    default -> value0;
                };
            }
            boolean rotation = type == TransformType.ROTATION;
            return switch (modelName) {
                // El cuerpo entero: inclinado, girado con la cadera y ladeado; de lado (el peso) y de arriba abajo (la cadera)
                case "body" -> rotation ? mix(value0, bodyPitch, bodyYaw, bodyRoll) : mix(value0, bodyX, bodyY, value0.getZ());
                // Los hombros giran al contrario que la cadera, y la cabeza lo compensa (sigue mirando a donde mira el jugador)
                case "torso" -> rotation ? new Vec3f(value0.getX(), value0.getY() + torsoYaw * w, value0.getZ()) : value0;
                case "head" -> rotation ? new Vec3f(value0.getX() + headPitch * w, value0.getY() + headYaw * w, value0.getZ()) : value0;
                case "rightLeg" -> rotation ? mix(value0, rightLegPitch, 0.0f, rightLegRoll) : value0;
                case "leftLeg" -> rotation ? mix(value0, leftLegPitch, 0.0f, leftLegRoll) : value0;
                case "rightArm" -> rotation && armsFree ? mix(value0, rightArm * Mth.DEG_TO_RAD, value0.getY() + rightArmYaw, rightArmRoll)
                        : shoulder(type, value0, 5.0f);
                case "leftArm" -> rotation && armsFree ? mix(value0, leftArm * Mth.DEG_TO_RAD, value0.getY() + leftArmYaw, leftArmRoll)
                        : shoulder(type, value0, -5.0f);
                default -> value0;
            };
        }

        // El hombro sigue al tronco cuando se retuerce (si no, el brazo se despegaría de él). side = su distancia al centro (píxeles)
        private Vec3f shoulder(TransformType type, Vec3f value0, float side) {
            return type == TransformType.POSITION
                    ? new Vec3f(value0.getX(), value0.getY(), value0.getZ() + side * Mth.sin(torsoYaw) * w) : value0;
        }

        // La doblez de una pieza: x = hacia dónde se dobla (0 = lo normal), y = cuánto
        private Vec3f bend(Vec3f value0, float radians) {
            return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), radians), 0.0f);
        }

        private Vec3f mix(Vec3f value0, float x, float y, float z) {
            return new Vec3f(Mth.lerp(w, value0.getX(), x), Mth.lerp(w, value0.getY(), y), Mth.lerp(w, value0.getZ(), z));
        }
    }

    // ¿Lleva una ballesta cargada en alguna mano?
    static boolean holdsLoadedCrossbow(net.minecraft.world.entity.player.Player player) {
        for (net.minecraft.world.item.ItemStack stack : new net.minecraft.world.item.ItemStack[] { player.getMainHandItem(), player.getOffhandItem() }) {
            if (stack.getItem() instanceof net.minecraft.world.item.CrossbowItem && net.minecraft.world.item.CrossbowItem.isCharged(stack)) {
                return true;
            }
        }
        return false;
    }

    // ¿Sostiene el Atlas (Comfy's Atlas) con las dos manos? Ese mod pone su propia postura de brazos (leer el libro): aquí no se pisa
    static boolean holdsAtlasTwoHanded(net.minecraft.world.entity.player.Player player) {
        return player.getOffhandItem().isEmpty() && isAtlas(player.getMainHandItem());
    }

    private static final net.minecraft.resources.ResourceLocation ATLAS = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("comfysatlas", "atlas");

    static boolean isAtlas(net.minecraft.world.item.ItemStack stack) {
        return !stack.isEmpty() && ATLAS.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
}
