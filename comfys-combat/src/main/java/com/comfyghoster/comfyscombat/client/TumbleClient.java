package com.comfyghoster.comfyscombat.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Tumble;
import com.comfyghoster.comfyscombat.Tumble.Phase;
import com.comfyghoster.comfyscombat.TumblePayload;
import com.comfyghoster.comfyscombat.TumbleRisePayload;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EL DERRIBO en tu ordenador: pone la animación de cada fase (TumbleAnimations) a quien sale despedido, y a ti te quita el control
// mientras dura. Tirado en el suelo, Espacio = levantarse de un salto (lo pide al servidor, que es quien decide).
// Mientras está derribado el cuerpo no gira con la cámara: se queda mirando hacia donde cayó
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class TumbleClient {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "tumble");
    // Por encima de todas las demás animaciones del cuerpo (combate, gateo, pasos...): derribado no se hace nada más
    private static final int LAYER_PRIORITY = 2100;

    // Cómo cayó cada jugador: de espaldas o boca abajo, y hacia dónde mira su cuerpo
    private record Fall(boolean front, float bodyYaw) {
    }

    private static final Map<Integer, Fall> FALLS = new ConcurrentHashMap<>();
    private static boolean jumpWasDown;

    private TumbleClient() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, player -> new ModifierLayer<>());
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    // La fase de cada jugador que se ve (por número de entidad), según lo que manda el servidor
    private static final java.util.Map<Integer, Phase> PHASES = new java.util.concurrent.ConcurrentHashMap<>();

    // (Tumble.phaseOf pregunta aquí en el cliente)
    public static Phase phaseOf(int entityId) {
        return PHASES.getOrDefault(entityId, Phase.NONE);
    }

    public static void onPayload(TumblePayload payload) {
        Phase phase = Phase.values()[Mth.clamp(payload.phase(), 0, Phase.values().length - 1)];
        Minecraft mc = Minecraft.getInstance();
        Entity entity = mc.level == null ? null : mc.level.getEntity(payload.entityId());
        if (phase == Phase.NONE) {
            PHASES.remove(payload.entityId());
            FALLS.remove(payload.entityId());
            if (entity instanceof AbstractClientPlayer player) {
                stop(player);
            }
            return;
        }
        PHASES.put(payload.entityId(), phase);
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        // LA RECUPERACIÓN: rueda (o se planta) y queda de pie. El cuerpo vuelve a mirar hacia donde mira el jugador
        if (phase == Phase.TECH) {
            FALLS.remove(payload.entityId());
            player.yBodyRot = payload.yaw();
            player.yBodyRotO = payload.yaw();
            KeyframeAnimation tech = switch (payload.variant()) {
                case Tumble.TECH_FORWARD -> TumbleAnimations.TECH_FORWARD;
                case Tumble.TECH_BACK -> TumbleAnimations.TECH_BACK;
                default -> TumbleAnimations.TECH_IN_PLACE;
            };
            play(player, tech, 1, 1.0f);
            if (player == mc.player) {
                CameraShake.kick(1);
            }
            return;
        }
        Fall fall = FALLS.get(payload.entityId());
        boolean sweep = payload.variant() == Tumble.VARIANT_SWEEP;
        if (phase == Phase.AIR || fall == null) {
            // Si sale despedido hacia donde mira, cae de bruces; si no, de espaldas. El cuerpo se gira hacia la línea del golpe.
            // La barrida siempre tira de espaldas (las piernas se van hacia delante)
            float diff = Mth.wrapDegrees(payload.yaw() - player.yBodyRot);
            boolean front = !sweep && Math.abs(diff) < 90.0f;
            fall = new Fall(front, front ? payload.yaw() : payload.yaw() + 180.0f);
            FALLS.put(payload.entityId(), fall);
        }
        KeyframeAnimation anim = switch (phase) {
            case AIR -> sweep ? TumbleAnimations.SWEEP_AIR : fall.front ? TumbleAnimations.AIR_FRONT : TumbleAnimations.AIR_BACK;
            case LYING -> fall.front ? TumbleAnimations.LAND_FRONT : TumbleAnimations.LAND_BACK;
            case RISING -> fall.front ? TumbleAnimations.RISE_FRONT : TumbleAnimations.RISE_BACK;
            default -> fall.front ? TumbleAnimations.QUICK_FRONT : TumbleAnimations.QUICK_BACK;
        };
        // El combate es frenético: levantarse va más deprisa que la animación original (16 ticks) para durar lo que dice el servidor
        float speed = switch (phase) {
            case RISING -> 16.0f / Math.max(4, com.comfyghoster.comfyscombat.Config.toTicks(
                    com.comfyghoster.comfyscombat.Config.KNOCKDOWN_RISE_SECONDS.get()));
            case QUICK_RISE -> 10.0f / 6.0f;
            default -> 1.0f;
        };
        play(player, anim, phase == Phase.AIR ? 2 : 1, speed);
        if (phase == Phase.LYING && player == mc.player) {
            // El golpe contra el suelo se nota en la cámara
            CameraShake.kick(2);
        }
    }

    // ¿Ha caído de bruces? (para la cámara: TumbleCamera)
    static boolean fellOnFace(Player player) {
        Fall fall = FALLS.get(player.getId());
        return fall != null && fall.front;
    }

    private static void play(AbstractClientPlayer player, KeyframeAnimation anim, int fade, float speed) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null) {
            return;
        }
        // Un fundido muy corto: las fases quedan enlazadas (cada una empieza donde acabó la anterior)
        IAnimation playing = new KeyframeAnimationPlayer(anim);
        if (Math.abs(speed - 1.0f) > 0.01f) {
            playing = new ModifierLayer<>(playing, new dev.kosmx.playerAnim.api.layered.modifier.SpeedModifier(speed));
        }
        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fade, Ease.INOUTSINE), playing);
    }

    private static void stop(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(3, Ease.INOUTSINE), null);
        }
    }

    // El cuerpo de quien está derribado no gira (si no, al mover la cámara el cuerpo tumbado daría vueltas en el suelo)
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (Map.Entry<Integer, Fall> entry : FALLS.entrySet()) {
            if (mc.level.getEntity(entry.getKey()) instanceof Player player) {
                player.yBodyRot = entry.getValue().bodyYaw;
                player.yBodyRotO = entry.getValue().bodyYaw;
            }
        }
        LocalPlayer player = mc.player;
        boolean jumpDown = mc.options.keyJump.isDown();
        if (player != null && Tumble.phaseOf(player) == Phase.LYING && jumpDown && !jumpWasDown) {
            PacketDistributor.sendToServer(new TumbleRisePayload());
        }
        jumpWasDown = jumpDown;
    }

    // Derribado, la tecla de ESQUIVAR (la de Movements) pide la recuperación al caer. Va ANTES que Movements (que lee la tecla al final del
    // tick): así se "come" la pulsación y no hace también una esquiva. Con las teclas de andar se elige hacia dónde rodar
    @SubscribeEvent
    static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null) {
            return;
        }
        Phase phase = Tumble.phaseOf(player);
        if (phase == Phase.NONE) {
            return;
        }
        boolean pressed = MovementsCompat.consumeDodgeClick();
        // (en el aire y justo al caer; tirado del todo ya no: ahí se levanta con Espacio)
        if (pressed && (phase == Phase.AIR || phase == Phase.LYING)) {
            int dir = mc.options.keyUp.isDown() ? Tumble.TECH_FORWARD : mc.options.keyDown.isDown() ? Tumble.TECH_BACK : Tumble.TECH_IN_PLACE;
            PacketDistributor.sendToServer(new com.comfyghoster.comfyscombat.TumbleTechPayload(dir, player.getYRot()));
        }
        // Volando derribado, un poco más de gravedad: el vuelo es corto y rápido (el movimiento del jugador lo calcula su propio cliente)
        if (phase == Phase.AIR && !player.onGround()) {
            double extra = com.comfyghoster.comfyscombat.Config.KNOCKDOWN_FLIGHT_GRAVITY.get();
            if (extra > 0.0) {
                player.setDeltaMovement(player.getDeltaMovement().add(0.0, -extra, 0.0));
            }
        }
    }

    // Derribado no se anda, ni se salta, ni se agacha
    @SubscribeEvent(priority = EventPriority.LOW)
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (Tumble.isTumbling(event.getEntity())) {
            event.getInput().forwardImpulse = 0.0f;
            event.getInput().leftImpulse = 0.0f;
            event.getInput().jumping = false;
            event.getInput().shiftKeyDown = false;
            event.getInput().up = false;
            event.getInput().down = false;
            event.getInput().left = false;
            event.getInput().right = false;
        }
    }

    // Ni se ataca ni se usa nada
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && Tumble.isTumbling(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    // Se olvida la caída de este jugador (al reaparecer: ClientReset)
    static void release(int id) {
        PHASES.remove(id);
        FALLS.remove(id);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        PHASES.clear();
        FALLS.clear();
        TumbleCamera.reset();
    }
}
