package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.SpinAction;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

// Pone las animaciones del giro en los jugadores (el tuyo y los de los demás) con Player Animator. Solo existe en el cliente
public final class SpinAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "spin");
    // Por encima de las poses de Better Combat al llevar un arma y de los movimientos de Comfy's Movements (900)
    private static final int LAYER_PRIORITY = 1100;
    private static final int FADE_IN_TICKS = 3;
    private static final int FADE_OUT_TICKS = 4;
    // Cargando: velocidad (bloques por tick) a partir de la cual cuenta como "andando", cuántos ticks seguidos tiene que
    // durar el cambio para pasar de una pose a otra (así no parpadea con pasitos sueltos) y fundido entre ellas
    private static final double WALKING_SPEED = 0.01;
    private static final int SWITCH_TICKS = 3;
    private static final int SWITCH_FADE_TICKS = 4;

    // Animación puesta en cada jugador. Mientras carga: si está con la variante de andar y cuántos ticks lleva pidiendo cambiar
    private static final class Active {
        final SpinAction action;
        final long startTick;
        boolean walking;
        int switchTicks;

        Active(SpinAction action, long startTick, boolean walking) {
            this.action = action;
            this.startTick = startTick;
            this.walking = walking;
        }
    }

    private static final Map<AbstractClientPlayer, Active> ACTIVE = new WeakHashMap<>();
    private static long ticks;

    private SpinAnimator() {
    }

    // Se llama una vez al arrancar: crea la capa de animación para cada jugador que aparezca en el mundo
    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, player -> new ModifierLayer<>());
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    // Carga y giros. CHARGE_CANCEL quita la pose de carga
    public static void play(AbstractClientPlayer player, SpinAction action) {
        if (action == SpinAction.CHARGE_CANCEL) {
            stop(player);
            return;
        }
        ModifierLayer<IAnimation> layer = layerOf(player);
        // Al empezar a cargar, la pose de quieto o la de andar según se esté moviendo
        boolean walking = action.isChargeStart() && isWalking(player);
        KeyframeAnimation animation = walking ? chargeWalkOf(action) : SpinAnimations.get(action);
        if (layer == null || animation == null) {
            return;
        }
        KeyframeAnimationPlayer animationPlayer = new KeyframeAnimationPlayer(animation);
        if (action.isChargeStart()) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_IN_TICKS, Ease.OUTQUAD), animationPlayer);
        } else {
            // El giro empieza justo en la pose de carga: sin fundido (un fundido pasaría por ángulos intermedios del giro)
            layer.setAnimation(animationPlayer);
        }
        ACTIVE.put(player, new Active(action, ticks, walking));
    }

    private static KeyframeAnimation chargeWalkOf(SpinAction action) {
        return action.isKick() ? SpinAnimations.kickChargeWalk() : SpinAnimations.chargeWalk();
    }

    // ¿Se está desplazando? (lo que avanzó en el último tick; vale igual para el jugador propio que para los demás)
    private static boolean isWalking(AbstractClientPlayer player) {
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        return dx * dx + dz * dz > WALKING_SPEED * WALKING_SPEED;
    }

    // Cargando: pasa de la pose de quieto a la de andar (o al revés) cuando el cambio dura unos ticks, con un fundido suave
    private static void updateChargeVariant(AbstractClientPlayer player, Active active) {
        boolean walking = isWalking(player);
        if (walking == active.walking) {
            active.switchTicks = 0;
            return;
        }
        if (++active.switchTicks < SWITCH_TICKS) {
            return;
        }
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null) {
            return;
        }
        active.walking = walking;
        active.switchTicks = 0;
        KeyframeAnimation animation = walking ? chargeWalkOf(active.action) : SpinAnimations.get(active.action);
        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(SWITCH_FADE_TICKS, Ease.INOUTSINE),
                new KeyframeAnimationPlayer(animation));
    }

    // Cada tick: los giros terminan solos con un fundido; la carga dura hasta que llega su fin (giro o cancelación)
    public static void tick() {
        ticks++;
        for (Map.Entry<AbstractClientPlayer, Active> entry : new ArrayList<>(ACTIVE.entrySet())) {
            AbstractClientPlayer player = entry.getKey();
            Active active = entry.getValue();
            if (player.isRemoved()) {
                ACTIVE.remove(player);
                continue;
            }
            if (HIDDEN.contains(player)) {
                // Oculta durante un esquive o un dash: no se toca la animación (ni se cambia de pose) hasta que termine
                if (!active.action.isChargeStart() && ticks - active.startTick >= SpinAnimations.lengthTicks(active.action)) {
                    ACTIVE.remove(player);
                }
                continue;
            }
            if (active.action.isChargeStart()) {
                updateChargeVariant(player, active);
            } else if (ticks - active.startTick >= SpinAnimations.lengthTicks(active.action) - FADE_OUT_TICKS) {
                stop(player);
            }
        }
    }

    // ¿Tiene ahora mismo una animación del giro puesta (contando el fundido de salida)? Lo pregunta EmfCompat
    public static boolean isAnimating(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    // Jugadores cuya animación del giro está oculta ahora mismo (ver suspend)
    private static final java.util.Set<AbstractClientPlayer> HIDDEN = java.util.Collections.newSetFromMap(new WeakHashMap<>());

    // Oculta (hide = true) o repone (false) la animación de carga SIN cortar la carga. Se usa mientras dura un esquive o un dash de
    // Comfy's Movements: nuestra capa va por encima de la suya (1100 contra 900) y taparía su animación, pero la carga sigue por
    // debajo (el estado se mantiene en ACTIVE). Al terminar el movimiento vuelve la pose de carga con un fundido corto
    public static void suspend(AbstractClientPlayer player, boolean hide) {
        if (hide == HIDDEN.contains(player)) {
            return;
        }
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (hide) {
            HIDDEN.add(player);
            if (layer != null) {
                layer.setAnimation(null);
            }
            return;
        }
        HIDDEN.remove(player);
        Active active = ACTIVE.get(player);
        if (layer != null && active != null && active.action.isChargeStart()) {
            KeyframeAnimation animation = active.walking ? chargeWalkOf(active.action) : SpinAnimations.get(active.action);
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_IN_TICKS, Ease.OUTQUAD),
                    new KeyframeAnimationPlayer(animation));
        }
    }

    public static void stop(AbstractClientPlayer player) {
        ACTIVE.remove(player);
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
        }
    }
}
