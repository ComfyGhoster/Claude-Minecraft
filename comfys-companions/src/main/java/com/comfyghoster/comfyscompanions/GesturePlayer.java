package com.comfyghoster.comfyscompanions;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import java.util.Map;
import java.util.WeakHashMap;

import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.SpeedModifier;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

// Pone los gestos en el jugador usando Player Animator, la misma librería que usa Emotecraft.
// Cada jugador tiene una "capa" de animación propia; aquí solo la creamos y le damos las animaciones.
// Solo existe en el cliente.
public final class GesturePlayer {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "gesture");
    // Prioridad de la capa: cuanto mayor, más "por encima" de las demás animaciones (Emotecraft usa 1000)
    private static final int LAYER_PRIORITY = 800;
    private static final int FADE_IN_TICKS = 5;
    private static final int FADE_OUT_TICKS = 8;

    // Con poca vida (modo urgente) el gesto es más rápido, con más apuro: 1,5 veces la velocidad normal
    private static final float URGENT_SPEED = 1.5f;
    // Si el jugador va corriendo, el gesto va 1,4 veces más rápido (se multiplica con el modo urgente)
    private static final float RUNNING_SPEED = 1.4f;

    // El modificador de velocidad de la capa de cada jugador
    private static final Map<ModifierLayer<IAnimation>, SpeedModifier> SPEED_MODIFIERS = new WeakHashMap<>();

    // El gesto que está haciendo ahora cada jugador (el tuyo y los de los demás que tienes a la vista)
    private static final Map<AbstractClientPlayer, Gesture> CURRENT = new WeakHashMap<>();

    private GesturePlayer() {
    }

    private static double gameTime(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0.0 : mc.level.getGameTime() + partialTick;
    }

    // Se llama una vez al arrancar: crea la capa de animación para cada jugador que aparezca en el mundo
    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, player -> {
            ModifierLayer<IAnimation> layer = new ModifierLayer<>();
            // El modificador de velocidad va el último (pegado a la animación): solo acelera el gesto, y el fundido de
            // entrada y salida, que va por delante, sigue a velocidad normal
            SpeedModifier speed = new SpeedModifier(1.0f);
            layer.addModifierLast(speed);
            SPEED_MODIFIERS.put(layer, speed);
            return layer;
        });
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    // Hace el gesto con el jugador local (el de tu pantalla)
    public static void play(Gesture gesture) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            play(mc.player, gesture);
        }
    }

    // Hace el gesto con cualquier jugador: el tuyo, o el de otro que lo ha hecho (llega del servidor: GesturePayload)
    public static void play(AbstractClientPlayer player, Gesture gesture) {
        Minecraft mc = Minecraft.getInstance();
        if (player == null || player.isSpectator() || !player.isAlive() || !Config.GESTURE_ANIMATIONS.get()) {
            return;
        }
        boolean local = player == mc.player;
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null) {
            return;
        }
        // Sin tocar la configuración de primera persona (se queda en NONE, el valor por defecto). Forzar
        // THIRD_PERSON_MODEL hacía que, con mods de cuerpo completo en primera persona como FirstPerson, desapareciera el
        // cuerpo y la armadura y solo se viera el brazo. Así el gesto lo dibuja cada mod de primera persona a su manera
        KeyframeAnimationPlayer animation = new KeyframeAnimationPlayer(gesture.animation());
        // Misma regla de peligro que usa el servidor para las frases y para hacer correr a la compañera
        boolean urgent = player.getHealth() <= Config.DANGER_HEALTH_POINTS.get();
        // Corriendo (esprintando) el brazo se mueve más rápido; en peligro también, y las dos cosas se suman
        float gestureSpeed = (urgent ? URGENT_SPEED : 1.0f) * (player.isSprinting() ? RUNNING_SPEED : 1.0f);
        // Con Player Animation Library + More Rotation el gesto (con el codo ya dentro) lo reproducen ellas; Player Animator
        // y el dibujo aparte del codo no se usan. Sin las librerías, o si fallan, sigue lo de siempre
        // (en otro jugador, a velocidad normal: la velocidad de esas librerías es una sola para todos)
        if (PalCompat.play(player, gesture, local ? gestureSpeed : 1.0f)) {
            layer.setAnimation(null);
            CURRENT.remove(player);
            return;
        }
        SpeedModifier speed = SPEED_MODIFIERS.get(layer);
        if (speed != null) {
            speed.speed = gestureSpeed;
        }
        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_IN_TICKS, Ease.OUTSINE), animation);
        CURRENT.put(player, gesture);
    }

    // Cada tick: cuando el gesto está acabando, se funde con la pose normal (así el brazo no "salta" al terminar)
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            PalCompat.tick(mc.player);
        }
        for (Map.Entry<AbstractClientPlayer, Gesture> entry : new java.util.ArrayList<>(CURRENT.entrySet())) {
            AbstractClientPlayer owner = entry.getKey();
            Gesture gesture = entry.getValue();
            ModifierLayer<IAnimation> layer = owner.isRemoved() ? null : layerOf(owner);
            if (layer == null || !(layer.getAnimation() instanceof KeyframeAnimationPlayer animation)) {
                CURRENT.remove(owner);
                continue;
            }
            if (animation.getCurrentTick() >= gesture.lengthTicks() - FADE_OUT_TICKS) {
                layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
                CURRENT.remove(owner);
            }
        }
    }
}
