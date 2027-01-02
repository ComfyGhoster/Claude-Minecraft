package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Tumble;
import com.comfyghoster.comfyscombat.Tumble.Phase;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

// LA CÁMARA CAE CONTIGO cuando te derriban (antes se quedaba de pie, mirando al frente, con el cuerpo en el suelo): vuela hacia atrás, baja hasta el suelo
// con un rebote y, tirado, mira al CIELO; al levantarte vuelve a tu vista.
// - primera persona: los ojos quedan a un palmo del suelo. Si caes de bruces, primero ves la hierba y luego ruedas la cabeza hasta mirar arriba
// - tercera: baja a ras de suelo y mira hacia arriba por encima de tu cuerpo
// El ratón sigue girando la vista, y un poco la inclina. Solo es la cámara: la mirada de verdad del jugador no se toca
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class TumbleCamera {
    // A qué altura del suelo quedan los ojos tirado, y cuánto baja la cámara de tercera persona (bloques)
    private static final double EYES_ABOVE_GROUND = 0.3;
    private static final double OUTSIDE_DROP = 1.0;
    private static final float SKY_EYES = -76.0f;
    private static final float SKY_OUTSIDE = -30.0f;
    // De bruces: los ticks que se queda con la cara en la hierba, y los que tarda en darse la vuelta
    private static final double FACE_DOWN_TICKS = 4.0;
    private static final double ROLL_OVER_TICKS = 5.0;

    private static long lastNanos;
    private static Phase phase = Phase.NONE;
    private static double phaseAt;
    // Cuánto manda esta cámara (0 a 1), cuánto ha bajado (0 a 1), y hacia dónde mira y se ladea (grados)
    private static float weight;
    private static float lowered;
    private static float pitch;
    private static float roll;

    private TumbleCamera() {
    }

    static void reset() {
        phase = Phase.NONE;
        weight = lowered = roll = 0.0f;
    }

    private static float follow(float now, float target, float speed, float dt) {
        return now + (target - now) * (1.0f - (float) Math.exp(-speed * dt));
    }

    private static void update(LocalPlayer player, boolean eyes, float aimed) {
        long nanos = System.nanoTime();
        float dt = Mth.clamp((nanos - lastNanos) / 1.0e9f, 0.0f, 0.1f);
        lastNanos = nanos;
        if (Minecraft.getInstance().isPaused()) {
            return;
        }
        Phase now = Config.TUMBLE_CAMERA.get() && player.isAlive() ? Tumble.phaseOf(player) : Phase.NONE;
        if (now != phase) {
            if (phase == Phase.NONE && weight < 0.01f) {
                pitch = aimed;
            }
            phase = now;
            phaseAt = FxClock.now();
        }
        double age = FxClock.now() - phaseAt;
        boolean front = TumbleClient.fellOnFace(player);
        float sky = eyes ? SKY_EYES : SKY_OUTSIDE;
        switch (phase) {
            case AIR -> {
                // Sale despedido: la vista se va hacia donde se cae
                weight = follow(weight, 1.0f, 14.0f, dt);
                lowered = follow(lowered, 0.3f, 7.0f, dt);
                pitch = follow(pitch, front ? eyes ? 48.0f : 18.0f : sky * 0.62f, 8.0f, dt);
                roll = follow(roll, front ? -14.0f : 12.0f, 6.0f, dt);
            }
            case LYING -> {
                weight = follow(weight, 1.0f, 20.0f, dt);
                // (rebota una vez contra el suelo)
                float bounce = (float) (Math.exp(-age * 0.45) * Math.sin(age * 0.95) * 0.16);
                lowered = follow(lowered, 1.0f - Math.max(0.0f, bounce), 24.0f, dt);
                boolean down = front && age < FACE_DOWN_TICKS;
                boolean turning = front && !down && age < FACE_DOWN_TICKS + ROLL_OVER_TICKS;
                pitch = follow(pitch, down ? eyes ? 66.0f : 12.0f : turning ? sky * 0.45f : sky, down ? 20.0f : 11.0f, dt);
                roll = follow(roll, turning ? eyes ? 64.0f : 10.0f : 4.0f, turning ? 16.0f : 9.0f, dt);
            }
            default -> {
                // Se levanta (despacio, de un salto o rodando) o ya está: todo vuelve a su sitio
                float speed = phase == Phase.RISING ? 7.0f : 13.0f;
                weight = follow(weight, 0.0f, speed, dt);
                lowered = follow(lowered, 0.0f, speed, dt);
                roll = follow(roll, 0.0f, speed, dt);
                if (phase == Phase.NONE && weight < 0.002f && lowered < 0.002f) {
                    reset();
                }
            }
        }
    }

    // (el último: después de la cámara de otros mods)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.getCameraEntity() != player) {
            return;
        }
        boolean eyes = mc.options.getCameraType().isFirstPerson();
        update(player, eyes, event.getPitch());
        if (weight <= 0.001f) {
            return;
        }
        // (el ratón aún la inclina un poco)
        float wanted = Mth.clamp(pitch + Mth.clamp(event.getPitch(), -60.0f, 60.0f) * 0.2f, -89.0f, 89.0f);
        event.setPitch(Mth.lerp(weight, event.getPitch(), wanted));
        event.setRoll(event.getRoll() + roll * weight);
    }

    // Dónde va la cámara (la llama CameraMixin cuando ya está colocada): más abajo, sin atravesar el suelo ni los bloques. null = donde está
    public static Vec3 lower(Entity entity, Vec3 at, boolean detached, float partialTick) {
        if (lowered <= 0.001f || entity != Minecraft.getInstance().player) {
            return null;
        }
        double feet = Mth.lerp((double) partialTick, entity.yo, entity.getY());
        double drop = detached ? OUTSIDE_DROP : Math.max(0.0, at.y - feet - EYES_ABOVE_GROUND);
        Vec3 to = at.add(0.0, -drop * lowered, 0.0);
        double gap = detached ? 0.25 : 0.2;
        HitResult ground = entity.level().clip(new ClipContext(at, to.add(0.0, -gap, 0.0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
        return ground.getType() == HitResult.Type.MISS ? to : new Vec3(at.x, Math.min(at.y, ground.getLocation().y + gap), at.z);
    }

    // ¿Está caída la cámara? (Comfy's First Person esconde entonces el cuerpo: no cambiar el nombre)
    public static boolean isDown() {
        return weight > 0.05f;
    }

    // (pruebas)
    static String debug() {
        return String.format("fase=%s peso=%.2f bajada=%.2f", phase, weight, lowered);
    }
}
