package com.comfyghoster.comfyscompanions;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Las teclas de órdenes (se cambian en Opciones > Controles, categoría "Comfy's Companions")
@EventBusSubscriber(modid = ComfysCompanions.MODID, value = Dist.CLIENT)
public class ClientEvents {
    private static final String CATEGORY = "key.categories." + ComfysCompanions.MODID;

    // G = "Come on": llama a los compañeros
    public static final KeyMapping COME_ON_KEY = new KeyMapping("key." + ComfysCompanions.MODID + ".come_on",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);
    // B = "Go away": los manda lejos
    public static final KeyMapping GO_AWAY_KEY = new KeyMapping("key." + ComfysCompanions.MODID + ".go_away",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY);

    // (El inventario de Asha no tiene tecla: se abre con clic derecho mirándola. Antes era la V, la misma que gatear)

    private ClientEvents() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        // consumeClick() devuelve true una vez por cada pulsación
        // Cada tecla hace el gesto en tu personaje y avisa al servidor, que es quien mueve a los compañeros
        while (COME_ON_KEY.consumeClick()) {
            // En el AIRE no se llama a Asha (no sirve de nada): con Comfy's Vegetation, G ahí abre la hoja para planear
            net.minecraft.client.player.LocalPlayer self = net.minecraft.client.Minecraft.getInstance().player;
            if (self != null && !self.onGround() && !self.isInWater() && !self.onClimbable() && !self.isPassenger()
                    && net.neoforged.fml.ModList.get().isLoaded("comfysvegetation")) {
                continue;
            }
            GesturePlayer.play(Gesture.COME_ON);
            PacketDistributor.sendToServer(new CommandPayload(CommandPayload.COME_ON));
        }
        while (GO_AWAY_KEY.consumeClick()) {
            GesturePlayer.play(Gesture.GO_AWAY);
            PacketDistributor.sendToServer(new CommandPayload(CommandPayload.GO_AWAY));
        }
        GesturePlayer.tick();
        tickSitting();
        tickRestSong();
    }

    // Comfy's Melodies: cuando empieza o termina una canción para descansar, se avisa al servidor (Asha puede sentarse contigo)
    private static boolean wasRestSong;

    private static void tickRestSong() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null) {
            wasRestSong = false;
            return;
        }
        if (mc.player.tickCount % 10 != 0) {
            return;
        }
        boolean playing = com.comfyghoster.comfyscompanions.client.MelodiesCompat.restSongPlaying();
        if (playing != wasRestSong) {
            wasRestSong = playing;
            PacketDistributor.sendToServer(new CommandPayload(playing ? CommandPayload.MUSIC_REST_START : CommandPayload.MUSIC_REST_STOP));
        }
    }

    // Respaldo del clic derecho: se mira, con nuestro propio rayo desde los ojos, si el jugador apunta a Asha. Así el clic
    // funciona aunque otro mod cambie lo que Minecraft cree que hay en el punto de mira
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST, receiveCanceled = true)
    static void onUseKey(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return;
        }
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        net.minecraft.client.player.LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.screen != null) {
            return;
        }
        double reach = player.entityInteractionRange();
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
        net.minecraft.world.phys.Vec3 end = eye.add(player.getLookAngle().scale(reach));
        CompanionEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (CompanionEntity asha : mc.level.getEntitiesOfClass(CompanionEntity.class, player.getBoundingBox().inflate(reach + 1.0))) {
            java.util.Optional<net.minecraft.world.phys.Vec3> hit = asha.getBoundingBox().inflate(0.1).clip(eye, end);
            if (hit.isEmpty()) {
                continue;
            }
            double distance = eye.distanceToSqr(hit.get());
            // Un bloque por medio tapa a Asha
            net.minecraft.world.phys.BlockHitResult wall = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, hit.get(),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
            if (wall.getType() == net.minecraft.world.phys.HitResult.Type.MISS && distance < bestDistance) {
                best = asha;
                bestDistance = distance;
            }
        }
        // (con un monstruo encima, el clic derecho puede ser para cubrirse: entonces decide el camino normal del clic)
        if (best == null || !mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, player.getBoundingBox().inflate(5.0)).isEmpty()) {
            return;
        }
        if (backupLogs < 10) {
            backupLogs++;
            ComfysCompanions.LOGGER.info("[cliente] clic derecho: Asha en el punto de mira (Minecraft apunta a: {})",
                    mc.hitResult == null ? "nada" : mc.hitResult.getType() + (mc.crosshairPickEntity == null ? "" : " " + mc.crosshairPickEntity.getType()));
        }
        PacketDistributor.sendToServer(new CommandPayload(CommandPayload.INTERACT_BASE + best.getId()));
    }

    private static int backupLogs;

    // Take a Seat: cuando el jugador se sienta o se levanta, se avisa al servidor para que Asha se siente con él
    private static boolean wasSitting;

    private static void tickSitting() {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null) {
            wasSitting = false;
            return;
        }
        boolean sitting = com.comfyghoster.comfyscompanions.client.TakeASeatCompat.isSitting();
        if (sitting != wasSitting) {
            wasSitting = sitting;
            PacketDistributor.sendToServer(new CommandPayload(sitting ? CommandPayload.SIT_START : CommandPayload.SIT_STOP));
        }
    }
}
