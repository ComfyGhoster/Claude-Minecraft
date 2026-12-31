package com.comfyghoster.comfyscombat.client;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import com.comfyghoster.comfyscombat.ComfysCombat;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.SpeedModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.neoforged.fml.ModList;

// Las MISMAS animaciones de Player Animator que usa el jugador (golpes, guardia, esquives), puestas a los mobs con Mob Player Animator (un
// mod que deja usar Player Animator en mobs humanoides). Si ese mod no está, no se hace nada y los zombis llevan las posturas sencillas de
// DuelClient. Todo por reflexión: no es una dependencia
public final class MobAnimator {
    private static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "mob_duel");
    private static boolean available;
    private static Method getData;
    private static Method dataGet;
    // Cada capa lleva un modificador de velocidad (los zombis rápidos y lentos animan a su ritmo)
    private static final java.util.Map<ModifierLayer<IAnimation>, SpeedModifier> SPEEDS = new java.util.WeakHashMap<>();

    private MobAnimator() {
    }

    public static boolean available() {
        return available;
    }

    // Una capa propia en la pila de animaciones de cada mob (se pide el crear al registrar)
    @SuppressWarnings("unchecked")
    public static void register() {
        if (!ModList.get().isLoaded("mobplayeranimator")) {
            return;
        }
        try {
            Class<?> factoryType = Class.forName("me.Thelnfamous1.mobplayeranimator.api.MobAnimationFactory");
            Object holder = factoryType.getField("ANIMATION_DATA_FACTORY").get(null);
            Object factory = Proxy.newProxyInstance(factoryType.getClassLoader(), new Class<?>[] { factoryType }, (proxy, method, args) -> {
                if (method.getName().equals("invoke")) {
                    return newLayer(args != null && args.length > 0 && args[0] instanceof net.minecraft.world.entity.Entity entity ? entity : null);
                }
                return method.getDeclaringClass() == Object.class ? method.invoke(proxy, args) : null;
            });
            holder.getClass().getMethod("registerFactory", ResourceLocation.class, int.class, factoryType).invoke(holder, LAYER, 1000, factory);
            Class<?> access = Class.forName("me.Thelnfamous1.mobplayeranimator.api.MobAnimationAccess");
            getData = access.getMethod("getMobAssociatedData", Mob.class);
            dataGet = Class.forName("me.Thelnfamous1.mobplayeranimator.api.MobAnimationAccess$MobAssociatedAnimationData")
                    .getMethod("get", ResourceLocation.class);
            available = true;
            ComfysCombat.LOGGER.info("Mob Player Animator found: duelist zombies use the player animations");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            available = false;
            ComfysCombat.LOGGER.warn("Mob Player Animator is installed but could not be used; zombies keep the simple poses", e);
        }
    }

    private static ModifierLayer<IAnimation> newLayer(net.minecraft.world.entity.Entity entity) {
        SpeedModifier speed = new SpeedModifier(1.0f);
        // (la pausa de impacto también congela al mob un instante al acertar o recibir, como al jugador)
        ModifierLayer<IAnimation> layer = entity != null
                ? new ModifierLayer<>(null, new HitStopModifier(entity), speed,
                        new dev.kosmx.playerAnim.api.layered.modifier.AdjustmentModifier(part -> BladeLockClient.adjust(entity, part)))
                : new ModifierLayer<>(null, speed);
        SPEEDS.put(layer, speed);
        return layer;
    }

    // Sin Mob Player Animator, otro mod (Comfy's Scary Monsters, por reflexión) puede dar la pila de animaciones de cada mob: "stacks" devuelve
    // la suya o null si ese mob no puede llevarlas ahora
    private static java.util.function.Function<Mob, dev.kosmx.playerAnim.api.layered.AnimationStack> stacks;
    private static final java.util.Map<dev.kosmx.playerAnim.api.layered.AnimationStack, ModifierLayer<IAnimation>> STACK_LAYERS = new java.util.WeakHashMap<>();

    public static void useStacks(java.util.function.Function<Mob, dev.kosmx.playerAnim.api.layered.AnimationStack> function) {
        if (!available) {
            stacks = function;
            available = true;
        }
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(Mob mob) {
        if (!available) {
            return null;
        }
        if (stacks != null) {
            dev.kosmx.playerAnim.api.layered.AnimationStack stack = stacks.apply(mob);
            return stack == null ? null : STACK_LAYERS.computeIfAbsent(stack, s -> {
                ModifierLayer<IAnimation> layer = newLayer(mob);
                s.addAnimLayer(1000, layer);
                return layer;
            });
        }
        try {
            Object data = getData.invoke(null, mob);
            return data == null ? null : (ModifierLayer<IAnimation>) dataGet.invoke(data, LAYER);
        } catch (ReflectiveOperationException | RuntimeException e) {
            available = false;
            ComfysCombat.LOGGER.warn("Asking Mob Player Animator for the animation layer failed; disabling it", e);
            return null;
        }
    }

    // Pone la animación al mob (con un fundido corto). false si no se pudo
public static boolean play(Mob mob, KeyframeAnimation animation, int fadeTicks) {
    return play(mob, animation, fadeTicks, 1.0f);
}

// speed = 1 normal; menos = más lenta
public static boolean play(Mob mob, KeyframeAnimation animation, int fadeTicks, float speed) {
    ModifierLayer<IAnimation> layer = layerOf(mob);
    if (layer == null || animation == null) {
        return false;
    }
    SpeedModifier modifier = SPEEDS.get(layer);
    if (modifier != null) {
        modifier.speed = speed;
    }
        animation = withSmallStretch(animation);
        if (fadeTicks <= 0) {
            layer.setAnimation(new KeyframeAnimationPlayer(animation));
        } else {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeTicks, Ease.OUTQUAD), new KeyframeAnimationPlayer(animation));
        }
        return true;
    }

    // Cuánto del estirado de dibujos animados de los golpes (LimbStretch y Expressive: el brazo que golpea se alarga hasta x1,9 y engorda
    // x1,5) se queda en los mobs. En el jugador queda bien (dura un instante y se ve de espaldas), pero en un zombi, que se ve de frente y
    // ya lleva los brazos al frente, las extremidades parecían enormes. 0,2 = un brazo llega a x1,18 de largo y x1,1 de grueso
    private static final float MOB_STRETCH = 0.2f;
    // (se guarda la copia "suave" de cada animación: así no se rehace en cada golpe)
    private static final java.util.Map<KeyframeAnimation, KeyframeAnimation> SMALL_STRETCH = new java.util.WeakHashMap<>();

    // La animación con el estirado reducido: cada clave de escala se acerca a 1 (tamaño normal)
    private static KeyframeAnimation withSmallStretch(KeyframeAnimation animation) {
        KeyframeAnimation cached = SMALL_STRETCH.get(animation);
        if (cached != null) {
            return cached;
        }
        KeyframeAnimation result = animation;
        try {
            KeyframeAnimation.AnimationBuilder b = animation.mutableCopy();
            boolean changed = false;
            for (KeyframeAnimation.StateCollection part : new KeyframeAnimation.StateCollection[] { b.rightArm, b.leftArm, b.rightLeg,
                    b.leftLeg, b.body, b.torso, b.head }) {
                for (KeyframeAnimation.StateCollection.State state : new KeyframeAnimation.StateCollection.State[] { part.scaleX, part.scaleY,
                        part.scaleZ }) {
                    changed |= shrink(state);
                }
            }
            if (changed) {
                result = b.build();
            }
        } catch (RuntimeException e) {
            result = animation;
        }
        SMALL_STRETCH.put(animation, result);
        return result;
    }

    private static boolean shrink(KeyframeAnimation.StateCollection.State state) {
        if (!state.isEnabled()) {
            return false;
        }
        java.util.List<KeyframeAnimation.KeyFrame> frames = state.getKeyFrames();
        boolean changed = false;
        for (int i = 0; i < frames.size(); i++) {
            KeyframeAnimation.KeyFrame frame = frames.get(i);
            if (frame.value != 1.0f) {
                float value = 1.0f + (frame.value - 1.0f) * MOB_STRETCH;
                frames.set(i, new KeyframeAnimation.KeyFrame(frame.tick, value, frame.ease, frame.easingArg));
                changed = true;
            }
        }
        return changed;
    }

    // Quita la animación (se funde con la pose normal)
    public static void stop(Mob mob, int fadeTicks) {
        ModifierLayer<IAnimation> layer = layerOf(mob);
        if (layer != null && layer.isActive()) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(Math.max(1, fadeTicks), Ease.INOUTSINE), null);
        }
    }
}
