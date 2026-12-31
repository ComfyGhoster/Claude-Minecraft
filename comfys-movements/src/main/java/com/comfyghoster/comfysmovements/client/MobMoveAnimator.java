package com.comfyghoster.comfysmovements.client;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Las MISMAS animaciones de movimiento del jugador (dash, esquives, saltos, caídas, deslizamiento...) puestas a un mob humanoide, con Mob
// Player Animator (si no está, no se hace nada). Las pide el servidor con MobMoves (Asha, de Comfy's Companions, se mueve como tú).
// Su capa va por debajo de la de los golpes de Comfy's Combat (1000): si pega mientras se mueve, manda el golpe. Todo por reflexión
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class MobMoveAnimator {
    private static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "mob_move");
    private static final int LAYER_PRIORITY = 900;
    private static final int FADE_IN_TICKS = 2;
    private static final int FADE_OUT_TICKS = 4;
    // Los saltos se cortan al aterrizar (como en el jugador), pero no antes de esto
    private static final int JUMP_MIN_TICKS = 4;
    // Las que se mantienen (caer desde alto...) se quitan al tocar el suelo o el agua, y como mucho tras esto
    private static final int MAX_HOLD_TICKS = 200;

    private static boolean available;
    private static Method getData;
    private static Method dataGet;

    private record Active(Move move, long startTick) {
    }

    private static final Map<Mob, Active> ACTIVE = new WeakHashMap<>();
    private static long ticks;

    private MobMoveAnimator() {
    }

    // Una capa propia en la pila de animaciones de cada mob (se registra al arrancar el cliente)
    public static void register() {
        if (!ModList.get().isLoaded("mobplayeranimator")) {
            return;
        }
        try {
            Class<?> factoryType = Class.forName("me.Thelnfamous1.mobplayeranimator.api.MobAnimationFactory");
            Object holder = factoryType.getField("ANIMATION_DATA_FACTORY").get(null);
            Object factory = Proxy.newProxyInstance(factoryType.getClassLoader(), new Class<?>[] { factoryType }, (proxy, method, args) -> {
                if (method.getName().equals("invoke")) {
                    return new ModifierLayer<IAnimation>(null);
                }
                return method.getDeclaringClass() == Object.class ? method.invoke(proxy, args) : null;
            });
            holder.getClass().getMethod("registerFactory", ResourceLocation.class, int.class, factoryType).invoke(holder, LAYER, LAYER_PRIORITY,
                    factory);
            Class<?> access = Class.forName("me.Thelnfamous1.mobplayeranimator.api.MobAnimationAccess");
            getData = access.getMethod("getMobAssociatedData", Mob.class);
            dataGet = Class.forName("me.Thelnfamous1.mobplayeranimator.api.MobAnimationAccess$MobAssociatedAnimationData")
                    .getMethod("get", ResourceLocation.class);
            available = true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            available = false;
            ComfysMovements.LOGGER.warn("Mob Player Animator is installed but could not be used; mobs will not use the movement animations", e);
        }
    }

    // Sin Mob Player Animator, otro mod (Comfy's Scary Monsters, por reflexión) puede dar la pila de animaciones de cada mob (o null)
    private static java.util.function.Function<Mob, dev.kosmx.playerAnim.api.layered.AnimationStack> stacks;
    private static final Map<dev.kosmx.playerAnim.api.layered.AnimationStack, ModifierLayer<IAnimation>> STACK_LAYERS = new WeakHashMap<>();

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
                ModifierLayer<IAnimation> layer = new ModifierLayer<>(null);
                s.addAnimLayer(LAYER_PRIORITY, layer);
                return layer;
            });
        }
        try {
            Object data = getData.invoke(null, mob);
            return data == null ? null : (ModifierLayer<IAnimation>) dataGet.invoke(data, LAYER);
        } catch (ReflectiveOperationException | RuntimeException e) {
            available = false;
            ComfysMovements.LOGGER.warn("Asking Mob Player Animator for the movement layer failed; disabling it", e);
            return null;
        }
    }

    // El mob hace este movimiento (si está su animación y no se ha desactivado en las opciones de animaciones)
    public static void play(Mob mob, Move move) {
        if (move.isDash()) {
            // El viento del dash también para Asha (aunque su animación esté apagada)
            DashWindFx.start(mob, move);
        }
        // Montado no hay esquives ni saltos a pie (la postura de jinete manda)
        if (mob.isPassenger()) {
            return;
        }
        if (!Config.animationEnabled(move)) {
            return;
        }
        ModifierLayer<IAnimation> layer = layerOf(mob);
        KeyframeAnimation animation = MoveAnimations.get(move);
        if (layer == null || animation == null) {
            return;
        }
        // Los giros enteros entran al instante (un fundido los giraría a medias)
        int fade = MoveAnimations.startsWithSpin(move) ? 0 : FADE_IN_TICKS;
        if (fade <= 0) {
            layer.setAnimation(new KeyframeAnimationPlayer(animation));
        } else {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fade, Ease.OUTQUAD), new KeyframeAnimationPlayer(animation));
        }
        ACTIVE.put(mob, new Active(move, ticks));
    }

    public static void stop(Mob mob) {
        ACTIVE.remove(mob);
        ModifierLayer<IAnimation> layer = layerOf(mob);
        if (layer != null && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
        }
    }

    // Cada tick: las de duración fija acaban solas con un fundido; los saltos, al aterrizar; las que se mantienen, al tocar el suelo
    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            if (mc.level == null) {
                ACTIVE.clear();
            }
            return;
        }
        ticks++;
        if (ACTIVE.isEmpty()) {
            return;
        }
        for (Map.Entry<Mob, Active> entry : new ArrayList<>(ACTIVE.entrySet())) {
            Mob mob = entry.getKey();
            Active active = entry.getValue();
            long elapsed = ticks - active.startTick();
            Move move = active.move();
            boolean landed = mob.onGround() || mob.isInWater();
            boolean finished;
            if (mob.isRemoved() || !mob.isAlive()) {
                finished = true;
            } else if (move.holdsUntilLanding()) {
                finished = (elapsed >= 3 && landed) || elapsed >= MAX_HOLD_TICKS;
            } else {
                finished = elapsed >= MoveAnimations.lengthTicks(move) - FADE_OUT_TICKS
                        || (move.isJump() && elapsed >= JUMP_MIN_TICKS && landed);
            }
            if (finished) {
                if (mob.isRemoved()) {
                    ACTIVE.remove(mob);
                } else {
                    stop(mob);
                }
            }
        }
    }
}
