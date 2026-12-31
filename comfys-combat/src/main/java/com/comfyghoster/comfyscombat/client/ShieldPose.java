package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;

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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.ItemAbilities;

// La pose de cubrirse con el escudo (la tuya y la de los demás jugadores), con Player Animator:
// - las piernas abiertas y el cuerpo agachado e inclinado, como al cargar el giro (algo menos), con el lado del escudo delante
// - el brazo del escudo al frente, TEMBLANDO un poco (aguantando)
// - el otro brazo estirado en diagonal hacia abajo
// Vale con el escudo en cualquier mano: todo se pone en espejo según qué brazo lo lleve. Mientras se mantiene el clic derecho
// con el escudo; al soltarlo vuelve la pose normal con un fundido
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class ShieldPose {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "shield");
    // Por encima de la postura de combate (600), de Comfy's Movements (900) y de Emotecraft (1000); por debajo de los golpes
    // y del empujón con el escudo (1100), que se ven encima
    private static final int LAYER_PRIORITY = 1050;
    private static final int FADE_IN_TICKS = 3;
    private static final int FADE_OUT_TICKS = 4;

    // Cuerpo: inclinado adelante, agachado (bloques) y girado para adelantar el lado del escudo (grados)
    private static final double BODY_PITCH = -12;
    private static final double BODY_DROP = -0.14;
    private static final double BODY_YAW = 15;
    // Piernas: la postura retadora de cubrirse (como la guardia de puños, FistAnimations.challengeStance), algo más agachada aguantando el
    // escudo: en "U" invertida, separadas, con las dos rodillas dobladas y hacia fuera. Muslo 30 grados adelante y rodilla 60: el pie queda
    // bajo la cadera, que baja unos 0,14 bloques (BODY_DROP). Al muslo se le resta la inclinación del cuerpo (que inclina las piernas)
    private static final double LEG_THIGH = -30;
    private static final double LEG_KNEE = 60;
    private static final double LEG_OPEN = 22;
    private static final double LEG_KNEES_OUT = 45;
    // El brazo libre: un poco hacia atrás y abierto en diagonal hacia abajo
    private static final double FREE_ARM_PITCH = 15;
    private static final double FREE_ARM_ROLL = 40;
    // El brazo del escudo: al frente (algo por debajo de la horizontal) y hacia dentro, para tapar el cuerpo
    private static final double SHIELD_PITCH = -70;
    private static final double SHIELD_YAW = 28;
    // El temblor: un ciclo de 6 ticks con un pequeño cambio cada tick (grados). El primero y el último son iguales (bucle)
    private static final int LOOP_TICKS = 6;
    private static final double[] TREMBLE_PITCH = { 0, -2.5, 1.5, -1.8, 2.2, -1.2, 0 };
    private static final double[] TREMBLE_YAW = { 0, 1.2, -1.0, 1.5, -0.8, 0.6, 0 };
    private static final double[] TREMBLE_ROLL = { 0, -1.5, 1.0, -0.8, 1.6, -1.0, 0 };

    private static final KeyframeAnimation SHIELD_LEFT = create(true);
    private static final KeyframeAnimation SHIELD_RIGHT = create(false);

    // Qué brazo lleva el escudo en cada jugador con la pose puesta (true = el izquierdo)
    private static final Map<AbstractClientPlayer, Boolean> POSED = ByIdentity.map();
    // Y con qué pose del cuerpo se puso (de pie, agachado o gateando: ver LowStance)
    private static final Map<AbstractClientPlayer, LowStance.Mode> MODE = ByIdentity.map();

    private ShieldPose() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY,
                // (con los pasos al moverse cubriéndose: ver GuardStride)
                player -> new ModifierLayer<>(null, new GuardStride(player, () -> true)));
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    // ¿Tiene la pose puesta (contando el fundido de salida)? Lo pregunta la compatibilidad con EMF de Comfy's Core
    public static boolean isAnimating(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    static boolean isPosed(AbstractClientPlayer player) {
        return POSED.containsKey(player);
    }

    // Gateando con el escudo por delante: el brazo que lo lleva (LowStance.bit); 0 si no
    static int crawlArmOf(AbstractClientPlayer player) {
        Boolean left = POSED.get(player);
        return left != null && MODE.get(player) == LowStance.Mode.CRAWL ? LowStance.bit(left) : 0;
    }

    // Cada tick, para cada jugador que se ve: si empieza o deja de cubrirse con el escudo (o se lo cambia de mano)
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            POSED.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            Boolean shieldLeft = shieldArm(player);
            Boolean current = POSED.get(player);
            LowStance.Mode low = LowStance.of(player);
            if (shieldLeft == null ? current == null : shieldLeft.equals(current) && low == MODE.get(player)) {
                continue;
            }
            ModifierLayer<IAnimation> layer = layerOf(player);
            if (layer == null) {
                continue;
            }
            if (shieldLeft == null) {
                POSED.remove(player);
                layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
            } else {
                POSED.put(player, shieldLeft);
                MODE.put(player, low);
                KeyframeAnimation pose = shieldLeft ? SHIELD_LEFT : SHIELD_RIGHT;
                if (low != LowStance.Mode.NONE) {
                    pose = LowStance.shield(pose, shieldLeft, low);
                }
                layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_IN_TICKS, Ease.OUTQUAD),
                        new KeyframeAnimationPlayer(pose), true);
            }
        }
    }

    // Con qué brazo se cubre: true = izquierdo, false = derecho, null = no se está cubriendo con un escudo
    private static Boolean shieldArm(AbstractClientPlayer player) {
        // Nadando no hay pose de escudo: lo pondría de pie mientras su cuerpo sigue tumbado (gateando sí: tiene la suya, LowStance)
        if (!player.isUsingItem() || player.isVisuallySwimming() && !player.isVisuallyCrawling() || !com.comfyghoster.comfyscombat.Config.SHIELD_POSE.get()) {
            return null;
        }
        ItemStack used = player.getUseItem();
        if (used.isEmpty() || !used.canPerformAction(ItemAbilities.SHIELD_BLOCK)) {
            return null;
        }
        HumanoidArm arm = player.getUsedItemHand() == InteractionHand.MAIN_HAND ? player.getMainArm()
                : player.getMainArm().getOpposite();
        return arm == HumanoidArm.LEFT;
    }

    // La pose, para el escudo en el brazo izquierdo o (en espejo) en el derecho
    private static KeyframeAnimation create(boolean shieldLeft) {
        // s = 1 con el escudo a la izquierda, -1 a la derecha (los giros hacia los lados cambian de signo)
        double s = shieldLeft ? 1.0 : -1.0;
        return SpinAnimations.buildLoop(shieldLeft ? "shield_left" : "shield_right", LOOP_TICKS, a -> {
            var shieldArm = shieldLeft ? a.leftArm : a.rightArm;
            var freeArm = shieldLeft ? a.rightArm : a.leftArm;
            for (int tick : new int[] { 0, LOOP_TICKS }) {
                key(a.body.pitch, tick, BODY_PITCH, Ease.LINEAR);
                key(a.body.y, tick, BODY_DROP, Ease.LINEAR);
                // (yaw positivo = girar a la izquierda: con el escudo a la izquierda se gira a la derecha para adelantarlo)
                key(a.body.yaw, tick, -BODY_YAW * s, Ease.LINEAR);
                for (var leg : new dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection[] { a.rightLeg, a.leftLeg }) {
                    double side = leg == a.rightLeg ? 1.0 : -1.0;
                    key(leg.pitch, tick, LEG_THIGH - BODY_PITCH, Ease.LINEAR);
                    key(leg.roll, tick, LEG_OPEN * side, Ease.LINEAR);
                    key(leg.yaw, tick, -LEG_KNEES_OUT * side, Ease.LINEAR);
                    key(leg.bend, tick, LEG_KNEE, Ease.LINEAR);
                }
                key(freeArm.pitch, tick, FREE_ARM_PITCH, Ease.LINEAR);
                // (roll positivo abre hacia fuera el brazo derecho; en el izquierdo, negativo)
                key(freeArm.roll, tick, FREE_ARM_ROLL * s, Ease.LINEAR);
            }
            // El brazo del escudo: hacia dentro es yaw positivo en el brazo izquierdo y negativo en el derecho
            for (int tick = 0; tick <= LOOP_TICKS; tick++) {
                key(shieldArm.pitch, tick, SHIELD_PITCH + TREMBLE_PITCH[tick], Ease.INOUTSINE);
                key(shieldArm.yaw, tick, (SHIELD_YAW + TREMBLE_YAW[tick]) * s, Ease.INOUTSINE);
                key(shieldArm.roll, tick, TREMBLE_ROLL[tick] * s, Ease.INOUTSINE);
            }
        });
    }
}
