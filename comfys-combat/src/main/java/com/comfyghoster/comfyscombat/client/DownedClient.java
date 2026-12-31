package com.comfyghoster.comfyscombat.client;

import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Downed;
import com.comfyghoster.comfyscombat.DownedPayload;
import com.comfyghoster.comfyscombat.ShovePayload;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// La parte del derribado que vive en tu ordenador (lo decide el servidor: ver Downed):
// - lo que el servidor cuenta de cada derribado (DownedPayload): para la postura, el HUD y la animación de quien reanima
// - derribado: no puedes atacar ni usar objetos, no corres, y Espacio da un empujón hacia delante en vez de saltar
// - reanimando (manteniendo clic derecho sobre un derribado): no te mueves, te arrodillas a su lado (RevivePose)
// - el HUD: tu estado si estás en el suelo, la barra de reanimar y el aviso "mantén clic derecho" al mirar a un derribado
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class DownedClient {
    // Ticks sin clic sobre el derribado tras los que dejas de reanimar (el clic se repite cada 4 mientras se mantiene)
    private static final int REVIVE_GAP_TICKS = 6;
    // El empujón es una voltereta por el suelo: mantiene la velocidad estos ticks, frenando un poco en cada uno (si no, el
    // rozamiento del suelo lo pararía enseguida)
    private static final int SHOVE_TICKS = 9;
    private static final double SHOVE_DECAY = 0.86;

    private record Info(float bleed, int reviverId, float progress, long receivedAt) {
    }

    private static final Map<Integer, Info> INFO = new HashMap<>();
    private static long ticks;
    private static long lastShove = Long.MIN_VALUE / 2;
    private static boolean wasJumpDown;
    // Hacia dónde va el empujón en marcha (null = ninguno)
    private static Vec3 shoveDirection;
    // A quién reanimas (número de entidad) y cuándo llegó tu último clic sobre él
    private static int reviveTarget = -1;
    private static long lastReviveClick = Long.MIN_VALUE / 2;
    // Solo para la prueba desde el proyecto (DevDownedTest): enseñar la pose de reanimar en tu personaje
    static boolean devForceRevive;

    private DownedClient() {
    }

    public static void onPayload(DownedPayload payload) {
        if (payload.downed()) {
            INFO.put(payload.entityId(), new Info(payload.bleed(), payload.reviverId(), payload.progress(), ticks));
            Downed.CLIENT_IDS.add(payload.entityId());
        } else {
            INFO.remove(payload.entityId());
            Downed.CLIENT_IDS.remove(payload.entityId());
            if (payload.entityId() == reviveTarget) {
                reviveTarget = -1;
            }
        }
    }

    // ¿Está reanimando a alguien ahora mismo? (para la animación de arrodillarse). Tú: mientras mantienes el clic sobre él;
    // los demás: según el servidor
    public static boolean isReviving(AbstractClientPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player && (isLocallyReviving() || devForceRevive)) {
            return true;
        }
        for (Info info : INFO.values()) {
            if (info.reviverId() == player.getId()) {
                return true;
            }
        }
        return false;
    }

    private static boolean isLocallyReviving() {
        return reviveTarget >= 0 && ticks - lastReviveClick <= REVIVE_GAP_TICKS && Minecraft.getInstance().options.keyUse.isDown();
    }

    // Lo que lleva la reanimación de este derribado (0 a 1), avanzando entre aviso y aviso del servidor
    private static float progressOf(Info info, float partial) {
        if (info.reviverId() < 0) {
            return 0.0f;
        }
        float elapsed = ticks - info.receivedAt() + partial;
        return Mth.clamp(info.progress() + elapsed / Config.toTicks(Config.REVIVE_SECONDS.get()), 0.0f, 1.0f);
    }

    // ---- Entrada

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        RevivePose.tick();
        DownedRoll.tick();
        // Si el derribado ya no está (murió lejos, salió...), se olvida
        INFO.keySet().removeIf(id -> {
            boolean gone = mc.level.getEntity(id) == null;
            if (gone) {
                Downed.CLIENT_IDS.remove(id);
            }
            return gone;
        });
        boolean jumpDown = mc.options.keyJump.isDown() && mc.screen == null;
        if (Downed.isDowned(player)) {
            player.setSprinting(false);
            if (jumpDown && !wasJumpDown && ticks - lastShove >= Config.toTicks(Config.SHOVE_COOLDOWN_SECONDS.get())
                    && player.onGround()) {
                lastShove = ticks;
                float yaw = player.getYRot() * Mth.DEG_TO_RAD;
                shoveDirection = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
                DownedRoll.play(player);
                // El servidor pone el sonido y el polvo, y avisa a los demás para que vean la voltereta
                PacketDistributor.sendToServer(ShovePayload.INSTANCE);
            }
        } else {
            shoveDirection = null;
        }
        updateShove(player);
        wasJumpDown = jumpDown;
    }

    // La voltereta te lleva hacia donde mirabas al empezarla. Se mueve aquí (tu ordenador manda en tu movimiento): la
    // velocidad se mantiene unos ticks, frenando poco a poco, y se corta si chocas con una pared
    private static void updateShove(LocalPlayer player) {
        if (shoveDirection == null) {
            return;
        }
        long elapsed = ticks - lastShove;
        if (elapsed >= SHOVE_TICKS || (elapsed > 0 && player.horizontalCollision)) {
            shoveDirection = null;
            return;
        }
        double speed = Config.SHOVE_POWER.get() * Math.pow(SHOVE_DECAY, elapsed);
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(shoveDirection.x * speed, motion.y, shoveDirection.z * speed);
    }

    // Derribado: Espacio no salta (empuja) ni se agacha. Reanimando: quieto
    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        Player player = event.getEntity();
        if (Downed.isDowned(player)) {
            event.getInput().jumping = false;
            event.getInput().shiftKeyDown = false;
        } else if (isLocallyReviving()) {
            event.getInput().forwardImpulse = 0.0f;
            event.getInput().leftImpulse = 0.0f;
            event.getInput().jumping = false;
        }
    }

    // Derribado no se ataca, ni se usa nada, ni se coge bloque con la rueda (lo comprueba también el servidor)
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && Downed.isDowned(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    // Tu clic derecho sobre un derribado: estás reanimándole (el servidor lleva la cuenta de verdad)
    @SubscribeEvent(receiveCanceled = true)
    static void onInteractEntity(PlayerInteractEvent.EntityInteract event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getEntity() != mc.player || !(event.getTarget() instanceof Player target) || !Downed.isDowned(target)
                || Downed.isDowned(mc.player)) {
            return;
        }
        reviveTarget = target.getId();
        lastReviveClick = ticks;
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        INFO.clear();
        Downed.CLIENT_IDS.clear();
        reviveTarget = -1;
    }

    // ---- HUD

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui || mc.level == null) {
            return;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        Info self = INFO.get(player.getId());
        if (self != null) {
            renderDowned(graphics, mc, player, self, partial);
            return;
        }
        if (isLocallyReviving()) {
            Entity target = mc.level.getEntity(reviveTarget);
            Info info = INFO.get(reviveTarget);
            if (target != null && info != null) {
                float progress = info.reviverId() == player.getId() ? progressOf(info, partial) : 0.0f;
                renderBar(graphics, mc.font, Component.translatable(ComfysCombat.MODID + ".downed.reviving", target.getDisplayName()),
                        progress, 0x55FF77, graphics.guiHeight() / 2 + 14);
                return;
            }
        }
        // Mirando a un derribado al alcance: el aviso de cómo reanimarle
        HitResult hit = mc.hitResult;
        if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof Player target && Downed.isDowned(target)
                && player.distanceTo(target) <= Config.REVIVE_RANGE.get()) {
            Component text = Component.translatable(ComfysCombat.MODID + ".downed.hint", mc.options.keyUse.getTranslatedKeyMessage(),
                    target.getDisplayName());
            graphics.drawCenteredString(mc.font, text, graphics.guiWidth() / 2, graphics.guiHeight() / 2 + 14, 0xFFFFFF);
        }
    }

    // Estás en el suelo: bordes rojos, "¡DERRIBADO!", lo que te queda y, si te están reanimando, quién y cuánto lleva
    private static void renderDowned(GuiGraphics graphics, Minecraft mc, LocalPlayer player, Info info, float partial) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        float pulse = 0.75f + 0.25f * Mth.sin((ticks + partial) * 0.15f);
        vignette(graphics, width, height, (int) (110 * pulse));

        Font font = mc.font;
        int top = height / 4;
        graphics.pose().pushPose();
        graphics.pose().translate(width / 2.0f, top, 0.0f);
        graphics.pose().scale(2.0f, 2.0f, 1.0f);
        Component title = Component.translatable(ComfysCombat.MODID + ".downed.title");
        graphics.drawString(font, title, -font.width(title) / 2, 0, 0xFF5555);
        graphics.pose().popPose();

        Entity reviver = info.reviverId() >= 0 ? mc.level.getEntity(info.reviverId()) : null;
        // Lo que le queda: el último dato del servidor, bajando entre aviso y aviso (si no le están reanimando)
        float elapsed = reviver != null ? 0.0f : ticks - info.receivedAt() + partial;
        float bleed = Mth.clamp(info.bleed() - elapsed / Config.toTicks(Config.DOWNED_SECONDS.get()), 0.0f, 1.0f);
        if (reviver != null) {
            renderBar(graphics, font, Component.translatable(ComfysCombat.MODID + ".downed.being_revived", reviver.getDisplayName()),
                    progressOf(info, partial), 0x55FF77, top + 30);
        } else {
            int seconds = Mth.ceil(bleed * Config.DOWNED_SECONDS.get());
            renderBar(graphics, font, Component.translatable(ComfysCombat.MODID + ".downed.bleed", seconds), bleed, 0xDD3333, top + 30);
            graphics.drawCenteredString(font, Component.translatable(ComfysCombat.MODID + ".downed.wait"), width / 2, top + 54,
                    0xDDDDDD);
        }
        graphics.drawCenteredString(font, Component.translatable(ComfysCombat.MODID + ".downed.shove",
                mc.options.keyJump.getTranslatedKeyMessage()), width / 2, height - 70, 0xAAAAAA);
    }

    // Un texto y debajo una barra que se llena (color = 0xRRGGBB)
    private static void renderBar(GuiGraphics graphics, Font font, Component text, float fill, int color, int y) {
        int width = graphics.guiWidth();
        int half = 50;
        int left = width / 2 - half;
        graphics.drawCenteredString(font, text, width / 2, y, 0xFFFFFF);
        int barTop = y + 11;
        graphics.fill(left - 1, barTop - 1, left + half * 2 + 1, barTop + 4, 0xAA000000);
        int filled = Math.round(half * 2 * Mth.clamp(fill, 0.0f, 1.0f));
        if (filled > 0) {
            graphics.fill(left, barTop, left + filled, barTop + 3, 0xFF000000 | color);
        }
    }

    // Bordes rojos que se desvanecen hacia el centro (arriba y abajo con un degradado; los lados, a franjas)
    private static void vignette(GuiGraphics graphics, int width, int height, int alpha) {
        int red = (alpha << 24) | 0x990000;
        int clear = 0x00990000;
        int band = height / 4;
        graphics.fillGradient(0, 0, width, band, red, clear);
        graphics.fillGradient(0, height - band, width, height, clear, red);
        int strips = 16;
        int side = width / 6;
        for (int i = 0; i < strips; i++) {
            int a = (int) (alpha * (1.0f - (float) i / strips));
            int color = (a << 24) | 0x990000;
            int x0 = side * i / strips;
            int x1 = side * (i + 1) / strips;
            graphics.fill(x0, 0, x1, height, color);
            graphics.fill(width - x1, 0, width - x0, height, color);
        }
    }
}
