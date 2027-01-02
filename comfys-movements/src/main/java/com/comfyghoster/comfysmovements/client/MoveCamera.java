package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

// EFECTOS DE CÁMARA de los movimientos:
// - golpe a una puerta (en primera y tercera persona): una sacudida corta al dar con el hombro, que se apaga en unos
//   ticks. Su fuerza tiene su propia opción (doorBashCameraShake; 0 = nada)
// Y solo en primera persona:
// - volteretas (la del final de la zambullida, la de aterrizaje con E y la del esquive hacia delante): una vuelta completa
//   en vertical, hacia delante, a la vez que la animación (10 ticks las de aterrizaje, 16 la del esquive). Tiene su
//   propia opción (diveRollCamera, encendida por defecto)
// - golpe de la caída fuerte: la cámara cae unos grados hacia abajo y vuelve poco a poco. Va con cameraEffects, apagada
//   por defecto para no pelear con mods de cámara como Punchy Moves
// (Antes estaba dentro de MovementController)
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
final class MoveCamera {
    // Caída fuerte: grados que baja la cámara con el golpe y ticks que tarda en volver
    private static final float LANDING_DIP_DEGREES = 7.0f;
    private static final double LANDING_DIP_TICKS = 10.0;
    // La vuelta de la cámara dura este tanto de la animación (0,65 = un 35 % menos): al mismo ritmo se sentía lenta
    private static final double CAMERA_SPIN_SPEEDUP = 0.65;
    // La sacudida de cámara del golpe a la puerta: cuánto dura (ticks) y cuántos grados como mucho en cada eje
    private static final double DOOR_SHAKE_TICKS = 6.0;
    private static final double DOOR_SHAKE_ROLL = 2.5;
    private static final double DOOR_SHAKE_PITCH = 1.5;
    private static final double DOOR_SHAKE_YAW = 1.0;

    // Cuándo empezó el giro de 360° (voltereta de la zambullida, de aterrizaje o el esquive hacia delante) y cuánto dura (ticks)
    private static long rollCameraStartedAt = Long.MIN_VALUE / 2;
    private static int rollCameraTicks = DashMove.DIVE_ROLL_TICKS;
    // Hacia dónde gira: de lado (esquives laterales) o hacia delante/atrás, y en qué sentido
    private static boolean rollCameraAxisRoll;
    private static int rollCameraSign = 1;

    private MoveCamera() {
    }

    // Empieza el giro de cámara de una voltereta (solo se ve en primera persona). axisRoll = gira de lado (alrededor de hacia
    // donde se mira) en vez de hacia delante; sign = sentido (1 = hacia delante / hacia la derecha, -1 = al revés); ticks = lo
    // que dura la animación (la cámara va más deprisa: CAMERA_SPIN_SPEEDUP)
    static void startSpin(int animationTicks, boolean axisRoll, int sign) {
        rollCameraStartedAt = MovementController.now();
        rollCameraTicks = Math.max(3, (int) Math.round(animationTicks * CAMERA_SPIN_SPEEDUP));
        rollCameraAxisRoll = axisRoll;
        rollCameraSign = sign;
    }

    // EL DOBLE SALTO CON EL TRIDENTE: el cuerpo se tumba mirando al suelo y la vista baja con él, y vuelve (solo la imagen: la puntería no se mueve)
    private static final double DOWN_TICKS = 15.0;
    private static final double DOWN_IN = 4.0;
    private static final double DOWN_HOLD = 8.0;
    private static final float DOWN_PITCH = 78.0f;
    private static long downStartedAt = Long.MIN_VALUE / 2;

    static void lookDown() {
        downStartedAt = MovementController.now();
    }

    // Cuántos grados baja ahora la vista por el doble salto con el tridente (lo usa también Comfy's First Person, para que los brazos bajen con ella)
    static float viewDrop(float partialTick) {
        var player = Minecraft.getInstance().player;
        if (player == null || !Config.TRIDENT_JUMP_CAMERA.get()) {
            return 0.0f;
        }
        double down = downShape(MovementController.now() + partialTick - downStartedAt);
        return (float) (Math.max(0.0f, DOWN_PITCH - player.getViewXRot(partialTick)) * down);
    }

    private static double downShape(double age) {
        if (age <= 0.0 || age >= DOWN_TICKS) {
            return 0.0;
        }
        double t = age < DOWN_IN ? age / DOWN_IN : age < DOWN_HOLD ? 1.0 : 1.0 - (age - DOWN_HOLD) / (DOWN_TICKS - DOWN_HOLD);
        return t * t * (3.0 - 2.0 * t);
    }

    static void cancelSpin() {
        rollCameraStartedAt = Long.MIN_VALUE / 2;
    }

    // DASH POTENCIADO (corriendo rápido): la vista se abre unos grados de golpe y vuelve en BOOST_FOV_TICKS (boostedDashFov; 0 = nada)
    private static final double BOOST_FOV_TICKS = 9.0;

    @SubscribeEvent
    static void onFov(ViewportEvent.ComputeFov event) {
        double kick = Config.BOOSTED_DASH_FOV.get();
        if (kick <= 0.0 || !event.usedConfiguredFov()) {
            return;
        }
        double age = MovementController.now() + event.getPartialTick() - Math.max(DashMove.boostedAt(), FlyMoves.dashedAt());
        if (age < 0.0 || age >= BOOST_FOV_TICKS) {
            return;
        }
        // Sube muy rápido (2 ticks) y baja despacio
        double shape = age < 2.0 ? age / 2.0 : 1.0 - (age - 2.0) / (BOOST_FOV_TICKS - 2.0);
        event.setFOV(event.getFOV() + kick * shape * shape);
    }

    // La sacudida de un golpe: age = ticks desde que dio, strength = su fuerza (0 = nada)
    private static void shake(ViewportEvent.ComputeCameraAngles event, double age, double power) {
        if (power <= 0.0 || age < 0.0 || age >= DOOR_SHAKE_TICKS) {
            return;
        }
        // Fuerte al principio y apagándose rápido; cada eje vibra a su ritmo para que no parezca un vaivén regular
        double left = 1.0 - age / DOOR_SHAKE_TICKS;
        double strength = power * left * left;
        event.setRoll(event.getRoll() + (float) (DOOR_SHAKE_ROLL * strength * Math.sin(age * 2.6)));
        event.setPitch(event.getPitch() + (float) (DOOR_SHAKE_PITCH * strength * Math.cos(age * 2.1)));
        event.setYaw(event.getYaw() + (float) (DOOR_SHAKE_YAW * strength * Math.sin(age * 3.3 + 1.0)));
    }

    @SubscribeEvent
    static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        double now = MovementController.now() + event.getPartialTick();
        shake(event, now - ObstacleMoves.lastDoorBash() - MoveAnimator.DOOR_IMPACT_DELAY_TICKS, Config.DOOR_BASH_CAMERA_SHAKE.get());
        shake(event, now - GroundPound.landedAt(), Config.GROUND_POUND_CAMERA_SHAKE.get());
        WaterPush.camera(event, now);
        if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            return;
        }
        float drop = viewDrop((float) event.getPartialTick());
        if (drop > 0.0f) {
            event.setPitch(event.getPitch() + drop);
        }
        double rollAge = now - rollCameraStartedAt;
        if (Config.DIVE_ROLL_CAMERA.get() && rollAge >= 0.0 && rollAge < rollCameraTicks) {
            // Empieza y termina despacio: así la vuelta enlaza con la vista normal sin tirones
            double eased = 0.5 - 0.5 * Math.cos(Math.PI * rollAge / rollCameraTicks);
            float turn = (float) (360.0 * eased) * rollCameraSign;
            if (rollCameraAxisRoll) {
                event.setRoll(event.getRoll() + turn);
            } else {
                event.setPitch(event.getPitch() + turn);
            }
        }
        double dipAge = now - StunState.stunStartedAt();
        if (Config.CAMERA_EFFECTS.get() && StunState.everStunned() && dipAge >= 0.0 && dipAge < LANDING_DIP_TICKS) {
            double left = 1.0 - dipAge / LANDING_DIP_TICKS;
            event.setPitch(event.getPitch() + (float) (LANDING_DIP_DEGREES * left * left));
        }
    }
}
