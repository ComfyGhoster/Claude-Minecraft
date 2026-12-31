package com.comfyghoster.comfyscombat.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.joml.Quaternionf;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.KnockdownPayload;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

// LOS MOBS TIRADOS por la barrida (Knockdown), en tu ordenador: el modelo entero cae de espaldas hacia donde lo empujó la patada (en
// FALL_TICKS), se queda tumbado y, al final, se incorpora (en RISE_TICKS). Vale para cualquier mob (zombis, esqueletos, aldeanos,
// arañas...) sin animaciones propias: se gira el modelo completo al dibujarlo. También dice si un mob está tirado (para elegir los
// remates al suelo al mirar abajo)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class KnockdownClient {
    private static final int FALL_TICKS = 4;
    private static final int RISE_TICKS = 6;

    private record Down(long start, int ticks, float yaw, int style) {
    }

    private static final Map<Integer, Down> DOWN = new ConcurrentHashMap<>();
    // (para saber si hay que cerrar el giro en Post: solo si se abrió en Pre)
    private static final java.util.Set<Integer> PUSHED = ConcurrentHashMap.newKeySet();

    private KnockdownClient() {
    }

    public static void onPayload(KnockdownPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (payload.ticks() <= 0) {
            // Se acabó antes de tiempo (un lanzador lo levantó): se incorpora ya
            Down down = DOWN.get(payload.entityId());
            if (down != null) {
                long now = mc.level.getGameTime();
                long age = now - down.start;
                DOWN.put(payload.entityId(), new Down(down.start, (int) Math.min(down.ticks, age + RISE_TICKS), down.yaw, down.style));
            }
            return;
        }
        DOWN.put(payload.entityId(), new Down(mc.level.getGameTime() + (payload.style() == KnockdownPayload.STAR ? com.comfyghoster.comfyscombat.AirCombo.SCREEN_DELAY : 0), payload.ticks(), payload.yaw(), payload.style()));
    }

    // ¿Está tirado este mob? (sin contar lo que tarda en incorporarse: levantándose ya no es un "derribado")
    public static boolean isDown(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        Down down = DOWN.get(entityId);
        if (down == null || mc.level == null) {
            return false;
        }
        long age = mc.level.getGameTime() - down.start;
        return down.style != KnockdownPayload.STAR_FALL && age >= 0 && age < down.ticks - RISE_TICKS / 2;
    }

    // ---- EN ESTRELLA (estrellado desde el aire): brazos y piernas abiertos, y rebota contra el suelo
    // Cuánto se abre (0 = nada). La llama LivingEntityRendererMixin tras colocar el modelo
    public static void applyStar(net.minecraft.client.model.EntityModel<?> model, LivingEntity entity, float partialTick) {
        Down down = DOWN.isEmpty() ? null : DOWN.get(entity.getId());
        if (down == null || down.style == KnockdownPayload.BACK) {
            return;
        }
        float amount = Math.max(0.0f, amount(down, partialTick));
        if (amount <= 0.0f) {
            return;
        }
        // Al chocar, los brazos y las piernas dan un latigazo hacia arriba con el rebote
        float whip = down.style == KnockdownPayload.STAR ? bounce(down, partialTick) * 0.9f : 0.25f;
        if (model instanceof net.minecraft.client.model.HumanoidModel<?> body) {
            spread(body.rightArm, 2.15f, -whip, amount);
            spread(body.leftArm, -2.15f, -whip, amount);
            spread(body.rightLeg, 0.55f, -whip * 0.6f, amount);
            spread(body.leftLeg, -0.55f, -whip * 0.6f, amount);
            body.head.xRot = Mth.lerp(amount, body.head.xRot, -0.15f - whip * 0.4f);
            body.head.yRot = Mth.lerp(amount, body.head.yRot, 0.35f);
            body.hat.copyFrom(body.head);
        } else if (model instanceof net.minecraft.client.model.HierarchicalModel<?> other) {
            other.getAnyDescendantWithName("right_arm").ifPresent(p -> spread(p, 2.15f, -whip, 1.0f));
            other.getAnyDescendantWithName("left_arm").ifPresent(p -> spread(p, -2.15f, -whip, 1.0f));
            other.getAnyDescendantWithName("right_leg").ifPresent(p -> spread(p, 0.55f, -whip * 0.6f, 1.0f));
            other.getAnyDescendantWithName("left_leg").ifPresent(p -> spread(p, -0.55f, -whip * 0.6f, 1.0f));
        }
    }

    private static void spread(net.minecraft.client.model.geom.ModelPart part, float out, float up, float amount) {
        part.xRot = Mth.lerp(amount, part.xRot, up);
        part.yRot = Mth.lerp(amount, part.yRot, 0.0f);
        part.zRot = Mth.lerp(amount, part.zRot, out);
    }

    // La altura del rebote (bloques): uno grande y otro pequeño
    private static float bounce(Down down, float partialTick) {
        float age = (float) (Minecraft.getInstance().level.getGameTime() - down.start) + partialTick;
        float big = com.comfyghoster.comfyscombat.AirCombo.BOUNCE_TICKS;
        if (age < 0.0f || age > big * 1.6f) {
            return 0.0f;
        }
        return age < big ? 0.75f * Mth.sin(age / big * Mth.PI) : 0.2f * Mth.sin((age - big) / (big * 0.6f) * Mth.PI);
    }

    // Cuánto está tumbado ahora (0 = de pie, 1 = del todo en el suelo)
    private static float amount(Down down, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        float age = (float) (mc.level.getGameTime() - down.start) + partialTick;
        if (age < 0.0f && down.style == KnockdownPayload.STAR) {
            return 1.0f;
        }
        if (age < 0.0f || age >= down.ticks) {
            return age >= down.ticks ? -1.0f : 0.0f;
        }
        if (down.style == KnockdownPayload.STAR && age < FALL_TICKS) {
            return 1.0f;
        }
        if (age < FALL_TICKS) {
            // Cae con peso (acelera) y un pequeño rebote al final
            float t = age / FALL_TICKS;
            return t * t;
        }
        float left = down.ticks - age;
        if (left < RISE_TICKS) {
            float t = left / RISE_TICKS;
            return t * t * (3.0f - 2.0f * t);
        }
        // Tirado: un levísimo rebote tras el golpe
        float since = age - FALL_TICKS;
        return since < 3.0f ? 1.0f - 0.06f * Mth.sin(since / 3.0f * Mth.PI) : 1.0f;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onRenderPre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (DOWN.isEmpty() || entity instanceof Player) {
            return;
        }
        Down down = DOWN.get(entity.getId());
        if (down == null) {
            return;
        }
        float amount = amount(down, event.getPartialTick());
        if (amount < 0.0f || !entity.isAlive() || entity.deathTime > 0) {
            if (amount < 0.0f) {
                DOWN.remove(entity.getId());
            }
            return;
        }
        if (amount <= 0.0f) {
            return;
        }
        // Gira el modelo entero sobre el eje horizontal perpendicular a la caída: la cabeza va hacia "yaw" (de espaldas)
        double rad = Math.toRadians(down.yaw);
        float dx = (float) -Math.sin(rad);
        float dz = (float) Math.cos(rad);
        float bounce = down.style == KnockdownPayload.STAR ? bounce(down, event.getPartialTick()) : 0.0f;
        // (en el rebote, el cuerpo se arquea un poco)
        float angle = (amount * 88.0f - bounce * 22.0f) * Mth.DEG_TO_RAD;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        // (lo sube media anchura: si no, medio cuerpo quedaría bajo tierra)
        pose.translate(0.0, entity.getBbWidth() * 0.45 * Mth.sin(angle) + bounce, 0.0);
        pose.mulPose(new Quaternionf().rotationAxis(angle, dz, 0.0f, -dx));
        PUSHED.add(entity.getId());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onRenderPost(RenderLivingEvent.Post<?, ?> event) {
        if (PUSHED.remove(event.getEntity().getId())) {
            event.getPoseStack().popPose();
        }
    }

    // Los que ya se levantaron sin que nadie los dibujara (al dibujarlos se quitan solos)
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !DOWN.isEmpty()) {
            long now = mc.level.getGameTime();
            DOWN.values().removeIf(down -> now - down.start > down.ticks);
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        DOWN.clear();
        PUSHED.clear();
    }
}
