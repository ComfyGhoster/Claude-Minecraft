package com.comfyghoster.comfyscombat.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Hunger;
import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// ATACAR CON HAMBRE: UN BRAZO NO SUELTA LA TRIPA. Sin atacar, la mano en la tripa la pone la cojera de Comfy's Animations (HungerLimp), pero
// los ataques mueven los dos brazos y la tapaban. Esta capa va encima de todos los ataques de Combat y, mientras dura uno (o su carga), deja
// ese brazo en la misma pose que la cojera; el ataque lo hace el otro solo:
// - con arma, el brazo libre es el contrario al del arma, y a dos manos no se puede coger nada (SwordStance, TwoHandGrip)
// - a puñetazos, el izquierdo: los golpes de izquierda (jab y gancho) se dan en espejo, con el derecho (FistAnimator, "swap")
// Si esa mano lleva algo (escudo, antorcha...), no va a la tripa. El daño lo baja el servidor (Hunger)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class HungerHand {
    public static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "hunger_hand");
    // Encima de los golpes, los giros y la embestida (1100 y 1101); debajo de los derribos (2100) y de la primera persona (5000)
    private static final int LAYER_PRIORITY = 1150;
    // Ticks que aguanta al acabar el ataque: mientras, la cojera vuelve a llevar la mano por debajo y no se nota el relevo
    private static final int HOLD_TICKS = 10;

    // Sin Comfy's Animations no hay cojera y la mano viene de otro sitio: entonces entra poco a poco
    private static final boolean LIMP_INSTALLED = ModList.get().isLoaded("comfysanimations");

    private static boolean resolved;
    private static MethodHandle othersHungry;

    private HungerHand() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Layer::new);
    }

    // ¿Tiene ahora un brazo ocupado en la tripa? (con hambre y esa mano libre)
    public static boolean occupied(AbstractClientPlayer player) {
        return isWeak(player) && itemIn(player, bellyArm(player)).isEmpty();
    }

    // Cuánto manda la mano en la tripa durante un ataque (0 a 1), con signo: negativo = la izquierda, positivo = la derecha. Lo pregunta
    // Comfy's First Person por reflexión, para encuadrarla desde los ojos
    public static float weight(AbstractClientPlayer player, float tickDelta) {
        if (!(PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer layer)) {
            return 0.0f;
        }
        float w = layer.weight(tickDelta);
        return layer.left ? -w : w;
    }

    // A puñetazos con el brazo izquierdo en la tripa, los golpes de izquierda pasan a ser su igual de derecha (null = no cambia)
    static Strike swap(AbstractClientPlayer player, Strike strike) {
        if (strike != Strike.JAB && strike != Strike.HOOK || !occupied(player)) {
            return null;
        }
        return strike == Strike.JAB ? Strike.CROSS : Strike.RIGHT_HOOK;
    }

    // El brazo que va a la tripa: con arma, el que no la lleva; a puñetazos, el izquierdo (los golpes a mano son siempre los de un diestro)
    private static HumanoidArm bellyArm(AbstractClientPlayer player) {
        return player.getMainHandItem().isEmpty() ? HumanoidArm.LEFT : player.getMainArm().getOpposite();
    }

    private static net.minecraft.world.item.ItemStack itemIn(AbstractClientPlayer player, HumanoidArm arm) {
        return player.getMainArm() == arm ? player.getMainHandItem() : player.getOffhandItem();
    }

    // El hambre propia la sabe el cliente; la de los demás solo llega si está Comfy's Movements
    private static boolean isWeak(AbstractClientPlayer player) {
        if (player == Minecraft.getInstance().player) {
            return Hunger.isWeak(player);
        }
        if (!Config.HUNGRY_ATTACKS.get() || player.isCreative() || player.isSpectator()) {
            return false;
        }
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    othersHungry = MethodHandles.publicLookup().findStatic(Class.forName("com.comfyghoster.comfysmovements.client.MovementsClientApi"),
                            "isHungry", MethodType.methodType(boolean.class, Player.class));
                } catch (ReflectiveOperationException | LinkageError e) {
                    othersHungry = null;
                }
            }
        }
        if (othersHungry == null) {
            return false;
        }
        try {
            return (boolean) othersHungry.invokeExact((Player) player);
        } catch (Throwable t) {
            othersHungry = null;
            return false;
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer layer) {
                layer.update();
            }
        }
    }

    private static final class Layer implements IAnimation {
        private final AbstractClientPlayer player;
        private boolean left = true;
        private float amount;
        private float amountO;
        private int hold;

        Layer(AbstractClientPlayer player) {
            this.player = player;
        }

        void update() {
            amountO = amount;
            boolean attacking = FistAnimator.isStriking(player) || SpinAnimator.isAnimating(player) || RushAnimator.isAnimating(player)
                    || MaceThrowClient.isHolding(player);
            boolean busy = occupied(player);
            hold = !busy ? 0 : attacking ? HOLD_TICKS : Math.max(0, hold - 1);
            if (hold > 0) {
                left = bellyArm(player) == HumanoidArm.LEFT;
                if (amount == 0.0f && LIMP_INSTALLED) {
                    // La cojera ya tenía la mano en la tripa: se toma el relevo de golpe (si no, el ataque la sacaba un instante)
                    amount = 1.0f;
                    amountO = 1.0f;
                }
            }
            // (entra en 2 ticks, antes de que el ataque se lleve el brazo, y sale en 5)
            amount = hold > 0 ? Math.min(1.0f, amount + 0.5f) : Math.max(0.0f, amount - 0.2f);
        }

        float weight(float tickDelta) {
            float a = Mth.lerp(tickDelta, amountO, amount);
            return a * a * (3.0f - 2.0f * a);
        }

        @Override
        public boolean isActive() {
            return amount > 0.0f || amountO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (!(left ? "leftArm" : "rightArm").equals(modelName)) {
                return value0;
            }
            float w = weight(tickDelta);
            float side = left ? 1.0f : -1.0f;
            // (la misma pose que HungerLimp: el brazo pegado al cuerpo, el antebrazo cruzado y la mano sobre el ombligo)
            return switch (type) {
                case ROTATION -> new Vec3f(Mth.lerp(w, value0.getX(), -0.26f), Mth.lerp(w, value0.getY(), 0.84f * side),
                        Mth.lerp(w, value0.getZ(), 0.04f * side));
                case BEND -> new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), -1.0f), 0.0f);
                // (el hombro, en su sitio de siempre: la posición se cuenta desde el cuello, y a cero el brazo salía del centro del pecho)
                case POSITION -> new Vec3f(Mth.lerp(w, value0.getX(), 5.0f * side), Mth.lerp(w, value0.getY(), player.isCrouching() ? 5.2f : 2.0f),
                        Mth.lerp(w, value0.getZ(), 0.0f));
                default -> value0;
            };
        }
    }
}
