package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.FistPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Enganchado a un enemigo bajo el agua: tras un dash nadando, el primer golpe lo engancha (el servidor lo decide y lo avisa) y mientras dura
// el jugador se queda pegado a él, en el mismo sitio de donde lo golpeó, para encadenar combos. El enemigo ni se mueve ni reacciona (eso lo
// hace el servidor). Se suelta con Espacio (que ya es el dash: sales disparado), agachándose, saliendo del agua o si el enemigo desaparece
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
final class WaterLatch {
    private static int targetId = -1;
    // Dónde se queda respecto al enemigo: la dirección horizontal (de él hacia ti), la distancia y la altura
    private static Vec3 direction = Vec3.ZERO;
    private static double standoff;
    private static double height;
    // Fuerza con la que se acerca al sitio (fracción de la distancia que corrige cada tick) y velocidad máxima
    private static final double PULL = 0.4;
    private static final double MAX_SPEED = 0.55;

    private WaterLatch() {
    }

    static boolean active() {
        return targetId >= 0;
    }

    // El enemigo al que se está enganchado (null si ninguno)
    static LivingEntity target() {
        Minecraft mc = Minecraft.getInstance();
        if (targetId < 0 || mc.level == null) {
            return null;
        }
        Entity entity = mc.level.getEntity(targetId);
        return entity instanceof LivingEntity living && living.isAlive() ? living : null;
    }

    // El servidor avisa: te enganchaste (state 1) o te soltaste (0)
    static void onLatch(int id, int state) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (state == 0) {
            if (id == targetId) {
                targetId = -1;
            }
            return;
        }
        if (player == null || mc.level == null) {
            return;
        }
        Entity entity = mc.level.getEntity(id);
        if (entity == null) {
            return;
        }
        Vec3 away = new Vec3(player.getX() - entity.getX(), 0.0, player.getZ() - entity.getZ());
        if (away.lengthSqr() < 0.04) {
            Vec3 look = player.getLookAngle();
            away = new Vec3(-look.x, 0.0, -look.z);
        }
        direction = away.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : away.normalize();
        double min = entity.getBbWidth() / 2.0 + 0.7;
        standoff = Mth.clamp(away.length(), min, min + 0.7);
        height = Mth.clamp(player.getY() - entity.getY(), -1.0, 1.2);
        targetId = id;
    }

    private static void release(boolean tellServer) {
        targetId = -1;
        if (tellServer) {
            PacketDistributor.sendToServer(new FistPayload(FistAction.LATCH_RELEASE.ordinal(), 0, 0, -1));
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (targetId < 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.isPaused()) {
            return;
        }
        LivingEntity held = target();
        if (held == null || !player.isInWater() || mc.options.keyJump.isDown() || mc.options.keyShift.isDown()) {
            release(held != null);
            return;
        }
        Vec3 wanted = held.position().add(direction.scale(standoff)).add(0.0, height, 0.0);
        Vec3 pull = wanted.subtract(player.position()).scale(PULL);
        if (pull.length() > MAX_SPEED) {
            pull = pull.normalize().scale(MAX_SPEED);
        }
        player.setDeltaMovement(pull);
        player.resetFallDistance();
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        targetId = -1;
    }
}
