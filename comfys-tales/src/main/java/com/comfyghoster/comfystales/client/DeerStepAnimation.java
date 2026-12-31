package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.DeerStep;
import com.comfyghoster.comfystales.RunStreak;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

// La carrera a saltitos de un jugador en el mundo (el tuyo y los de los demás), con Player Animator. No son fotogramas
// fijos: se calcula en cada fotograma con DeerStepMotion, igual que en la pantalla de elección.
//
// El estado avanza una vez por tick (tickState, desde DeerStepAnimator) y al dibujar se interpola entre el tick anterior
// y el actual para que vaya suave. Solo se ve en tercera persona y en los demás jugadores (en primera persona, Player
// Animator no toca tus brazos y la cámara no se mueve).
//
// Lo que cambia sobre la pose normal de Minecraft:
// - "body" (el personaje entero, girando desde la cintura): sube y baja con los brincos, se echa hacia atrás y se balancea
// - piernas: las del brinco en lugar de las de correr
// - brazos: abiertos y hacia atrás (o arriba al parar en el aire), salvo mientras ataca o usa algo
// - cabeza: sigue mirando donde mira el jugador, con un leve ladeo
final class DeerStepAnimation implements IAnimation {
    // Ticks de más en el aire (sobre lo que dura un brinco) a partir de los cuales es una caída y no un brinco
    private static final int LONG_FALL_MARGIN = 8;
    // Velocidad mínima (bloques por tick) para brincar: por debajo, aunque esté corriendo, se considera parado
    private static final float MIN_SPEED = 0.12f;

    private final DeerStepMotion now = new DeerStepMotion();
    private final DeerStepMotion before = new DeerStepMotion();
    private int airTicks;
    private int groundTicks;
    private boolean runningNow;
    private float arms = 1.0f;
    private float armsBefore = 1.0f;

    // Valores para este fotograma (setupAnim)
    private float phase;
    private float blend;
    private float flail;
    private float crouch;
    private float launch;
    private float armWeight;
    private float seconds;
    private int tickCount;

    void tickState(AbstractClientPlayer player) {
        before.copyFrom(now);
        armsBefore = arms;
        tickCount = player.tickCount;
        boolean onGround = player.onGround();
        if (onGround) {
            groundTicks++;
            airTicks = 0;
        } else {
            airTicks++;
            groundTicks = 0;
        }
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        float speed = (float) Math.sqrt(dx * dx + dz * dz);

        boolean eligible = DeerStep.canUse(player) && !player.isCrouching() && !player.isVisuallySwimming()
                && !MovementsCompat.isBusy(player);
        // Un vuelo mucho más largo que un brinco es una caída (de un borde, por ejemplo): ahí se apaga
        boolean longFall = airTicks > DeerStepMotion.EXPECTED_AIR_TICKS + LONG_FALL_MARGIN;
        // Solo brinca tras 8 segundos corriendo seguidos (RunStreak); antes, corre normal. La racha se cuenta SIEMPRE, cada tick
        // (y no dentro de la condición de abajo: si solo se mirara corriendo, nunca se enteraría de que paraste y se acumularía
        // entre carreras distintas)
        boolean hopsReady = RunStreak.hopsReady(player);
        boolean running = eligible && player.isSprinting() && speed > MIN_SPEED && !longFall && hopsReady;
        // Si deja de brincar porque cae desde alto, se mete en el agua, se pone armadura pesada o empieza un movimiento de
        // Comfy's Movements (como el doble salto), se apaga deprisa. Si deja de correr, termina el brinco con estilo
        boolean quickStop = !eligible || longFall;
        now.updateDriven(running, quickStop, onGround, groundTicks, airTicks, 0.05f);
        // Al pisar en cada brinco, las hojas caídas de Rustling Leaves saltan y le siguen
        if (now.landed) {
            LeavesCompat.hopLanding(player, dx, dz);
        }
        // Las hojas propias del elfo: se levantan del suelo al empezar a correr y le siguen mientras corre
        runningNow = running && now.blend > 0.3f;
        boolean startedRunning = now.launchTime >= 0.0f && before.launchTime < 0.0f;
        ElfLeaves.tick(player, runningNow, startedRunning);

        // Los brazos no se tocan mientras ataca, usa algo (comer, arco, escudo...) para no tapar esas animaciones
        boolean armsFree = !player.swinging && !player.isUsingItem();
        arms = DeerStepMotion.approach(arms, armsFree ? 1.0f : 0.0f, 0.34f);
    }

    // ¿Está corriendo a saltitos ahora mismo? (lo preguntan las hojas para seguirle)
    boolean isRunning() {
        return runningNow;
    }

    float devAir() {
        return now.blend > 0.0f ? DeerStepMotion.air(now.phase) : 0.0f;
    }

    @Override
    public boolean isActive() {
        // (apagada en los ajustes: el elfo corre con la animación normal, o la de otro mod; el brinco en sí sigue)
        return TalesClientConfig.deerStepAnimation() && (now.isActive() || before.isActive());
    }

    @Override
    public void setupAnim(float tickDelta) {
        phase = Mth.lerp(tickDelta, before.phase, now.phase);
        if (now.phase < before.phase) {
            // (Al apagarse del todo la fase vuelve a 0: no interpolar hacia atrás)
            phase = now.phase;
        }
        blend = Mth.lerp(tickDelta, before.blend, now.blend);
        flail = DeerStepMotion.smooth(Mth.lerp(tickDelta, before.flail, now.flail));
        float landTimer = now.landTimer < 0.0f ? -1.0f
                : before.landTimer < 0.0f ? now.landTimer * tickDelta : Mth.lerp(tickDelta, before.landTimer, now.landTimer);
        crouch = DeerStepMotion.landCrouch(landTimer);
        float launchTime = now.launchTime < 0.0f ? -1.0f
                : before.launchTime < 0.0f ? now.launchTime * tickDelta : Mth.lerp(tickDelta, before.launchTime, now.launchTime);
        launch = DeerStepMotion.launchWeight(launchTime) * blend;
        armWeight = Mth.lerp(tickDelta, armsBefore, arms);
        seconds = (tickCount + tickDelta) / 20.0f;
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value) {
        float s = Mth.sin(phase);
        float x = value.getX();
        float y = value.getY();
        float z = value.getZ();
        boolean position = type == TransformType.POSITION;
        boolean rotation = type == TransformType.ROTATION;
        switch (modelName) {
            case "body" -> {
                // El personaje entero (en bloques y radianes). Pitch positivo = hacia atrás. La altura del brinco es la
                // del salto de verdad: aquí solo el leve agacharse al pisar y el agachado al aterrizar tras parar
                if (position) {
                    float dip = Math.min(0.0f, DeerStepMotion.hop(phase)) * blend;
                    return new Vec3f(x, y + dip - DeerStepMotion.CROUCH_DROP * crouch, z);
                }
                if (rotation) {
                    return new Vec3f(x + DeerStepMotion.leanBack(phase) * blend + DeerStepMotion.LAUNCH_LEAN * launch, y,
                            z + 0.05f * s * blend);
                }
            }
            case "torso" -> {
                if (position) {
                    return new Vec3f(x, y + 3.2f * crouch, z);
                }
                if (rotation) {
                    // En el arranque el torso se arquea hacia atrás desde el cuello (la cadera va hacia delante)
                    return new Vec3f(x + 0.5f * crouch - DeerStepMotion.LAUNCH_TORSO_ARCH * launch, y, z);
                }
            }
            case "head" -> {
                if (position) {
                    return new Vec3f(x, y + 4.2f * crouch, z);
                }
                if (rotation) {
                    // Sigue mirando donde mira el jugador; algo hacia delante para compensar el cuerpo echado atrás
                    return new Vec3f(x + DeerStepMotion.leanBack(phase) * 0.8f * blend - 0.15f * flail
                            - DeerStepMotion.LAUNCH_HEAD_UP * launch, y, z + 0.08f * s * blend);
                }
            }
            case "rightArm", "leftArm" -> {
                boolean right = modelName.equals("rightArm");
                if (position) {
                    return new Vec3f(x, y + 3.2f * crouch, z);
                }
                if (rotation) {
                    float side = right ? 1.0f : -1.0f;
                    float w = blend * armWeight;
                    float armX = Mth.lerp(w, x, DeerStepMotion.armBack(phase) + side * DeerStepMotion.ARM_SWING * s);
                    float armZ = Mth.lerp(w, z, side * DeerStepMotion.armOpen(phase));
                    float armY = y;
                    // Arranque: los dos brazos echados hacia atrás y abiertos por detrás
                    float l = launch * armWeight;
                    if (l > 0.0f) {
                        armX = Mth.lerp(l, armX, DeerStepMotion.LAUNCH_ARM_BACK);
                        armY = Mth.lerp(l, armY, -side * DeerStepMotion.LAUNCH_ARM_SPREAD);
                        armZ = Mth.lerp(l, armZ, side * DeerStepMotion.LAUNCH_ARM_OPEN);
                    }
                    float f = flail * armWeight;
                    if (f > 0.0f) {
                        float wiggle = DeerStepMotion.flailWiggle(seconds);
                        armX = Mth.lerp(f, armX, DeerStepMotion.FLAIL_ARM_X + side * wiggle);
                        armZ = Mth.lerp(f, armZ, -side * DeerStepMotion.FLAIL_ARM_OPEN);
                    }
                    return new Vec3f(armX, armY, armZ);
                }
            }
            case "rightLeg", "leftLeg" -> {
                if (position) {
                    // (Con el torso arqueado en el arranque, las piernas se adelantan con la cadera)
                    float hipForward = 12.0f * Mth.sin(DeerStepMotion.LAUNCH_TORSO_ARCH * launch);
                    return new Vec3f(x, y + 0.2f * crouch, z + 4.0f * crouch - hipForward);
                }
                if (rotation) {
                    float legS = modelName.equals("rightLeg") ? s : -s;
                    return new Vec3f(Mth.lerp(blend, x, DeerStepMotion.legSwing(legS)), y, z);
                }
            }
            default -> {
            }
        }
        return value;
    }
}
