package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.buildLoop;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.TridentThrow;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.TridentItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// APUNTANDO CON EL TRIDENTE (clic derecho mantenido), como con el mazo alzado: se anda y se corre a velocidad normal (LocalPlayerTridentMixin), con el
// tridente por encima del hombro como una jabalina y el otro brazo señalando adonde se mira. El asta está VIVA (Sway): se balancea con cada paso, más
// corriendo, se queda atrás al girar y cabecea al saltar y caer. Mientras se prepara, el torso se va enroscando.
// Lo que usa cada jugador ya lo sabe todo el mundo, así que se ve igual en los demás sin mensajes. El latigazo de lanzarlo es el del mazo
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class TridentAim {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "trident_aim");
    // Justo debajo del mazo (1090): el latigazo manda
    private static final int LAYER_PRIORITY = 1089;
    private static final int FADE_IN_TICKS = 5;
    private static final int FADE_OUT_TICKS = 5;
    private static final KeyframeAnimation RIGHT = create(false);
    private static final KeyframeAnimation LEFT = create(true);

    // Quién apunta, y si es con la mano izquierda
    private static final Map<AbstractClientPlayer, Boolean> ACTIVE = ByIdentity.map();

    private TridentAim() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY,
                // (andando o corriendo, el torso y las piernas se sueltan hacia los pasos)
                player -> new ModifierLayer<>(null, new Sway(player), new GuardStride(player, () -> true, () -> 0.0, -1.0f)));
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    // ¿Apuntar no le frena ni le impide correr?
    public static boolean movesFreely(LocalPlayer player) {
        return !player.isPassenger() && player.isUsingItem() && player.getUseItem().getItem() instanceof TridentItem;
    }

    public static boolean isAiming(AbstractClientPlayer player) {
        return ACTIVE.containsKey(player);
    }

    // Desde los ojos: el brazo entra por la esquina, más abajo y más afuera, para que se vea el tridente entero por encima del puño
    static Vec3f seenFromEyes(AbstractClientPlayer player, String part, Vec3f position, float weight) {
        boolean left = Boolean.TRUE.equals(ACTIVE.get(player)) || !ACTIVE.containsKey(player) && player.getMainArm() == HumanoidArm.LEFT;
        if (part.equals(left ? "leftArm" : "rightArm")) {
            return position.add(new Vec3f((left ? 2.5f : -2.5f) * weight, 5.0f * weight, -1.0f * weight));
        }
        return part.equals(left ? "rightArm" : "leftArm") ? position.add(new Vec3f((left ? -1.0f : 1.0f) * weight, 1.0f * weight, 0.0f)) : position;
    }

    private static boolean wanted(AbstractClientPlayer player) {
        return player.isUsingItem() && player.getUseItem().getItem() instanceof TridentItem && player.isAlive() && !player.isPassenger()
                && !player.isSwimming() && !player.isVisuallyCrawling() && !player.isFallFlying() && !player.isAutoSpinAttack();
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            Boolean now = ACTIVE.get(player);
            if (!wanted(player)) {
                if (now != null) {
                    ACTIVE.remove(player);
                    ModifierLayer<IAnimation> layer = layerOf(player);
                    if (layer != null) {
                        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
                    }
                }
                continue;
            }
            boolean left = (player.getMainArm() == HumanoidArm.LEFT) == (player.getUsedItemHand() == InteractionHand.MAIN_HAND);
            if (now == null || now != left) {
                ACTIVE.put(player, left);
                ModifierLayer<IAnimation> layer = layerOf(player);
                if (layer != null) {
                    layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_IN_TICKS, Ease.OUTQUAD),
                            new KeyframeAnimationPlayer(left ? LEFT : RIGHT));
                }
            }
        }
    }

    // La postura (en bucle, respirando): el tridente por encima del hombro, tumbado y con las puntas al frente (el asta va cruzada con el antebrazo:
    // con el antebrazo de pie queda horizontal)
    private static KeyframeAnimation create(boolean left) {
        double m = left ? -1.0 : 1.0;
        int length = 32;
        return buildLoop("trident_aim_" + (left ? "left" : "right"), length, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var frontLeg = left ? a.rightLeg : a.leftLeg;
            var backLeg = left ? a.leftLeg : a.rightLeg;
            double half = length / 2.0;
            track(main.pitch, 0, -142, half, -145, length, -142);
            track(main.yaw, 0, -22 * m, length, -22 * m);
            track(main.roll, 0, 10 * m, length, 10 * m);
            track(main.bend, 0, 40 * Taijutsu.ARM_BEND, half, 43 * Taijutsu.ARM_BEND, length, 40 * Taijutsu.ARM_BEND);
            track(other.pitch, 0, -82, half, -85, length, -82);
            track(other.yaw, 0, -28 * m, length, -28 * m);
            track(other.bend, 0, 14 * Taijutsu.ARM_BEND, half, 18 * Taijutsu.ARM_BEND, length, 14 * Taijutsu.ARM_BEND);
            track(a.body.yaw, 0, -30 * m, length, -30 * m);
            track(a.body.pitch, 0, 5, half, 7, length, 5);
            track(a.body.y, 0, -0.07, half, -0.09, length, -0.07);
            track(frontLeg.pitch, 0, -22, length, -22);
            track(frontLeg.yaw, 0, -8 * m, length, -8 * m);
            track(frontLeg.bend, 0, 28, half, 33, length, 28);
            track(backLeg.pitch, 0, 16, length, 16);
            track(backLeg.yaw, 0, 12 * m, length, 12 * m);
            track(backLeg.bend, 0, 24, half, 28, length, 24);
        });
    }

    private static void track(State axis, double... tickAndValue) {
        for (int i = 0; i + 1 < tickAndValue.length; i += 2) {
            key(axis, (int) tickAndValue[i], tickAndValue[i + 1], Ease.INOUTSINE);
        }
    }

    // El peso del asta: unos muelles que siguen los pasos, los giros y los saltos, y la puntería
    private static final class Sway extends AbstractModifier {
        private static final float STIFFNESS = 0.22f;
        private static final float DAMPING = 0.72f;

        private final AbstractClientPlayer player;
        private final Pace pace = new Pace();
        private float stride;
        private float phase;
        private float lastYaw;
        private double lastY;
        private int lastTick = Integer.MIN_VALUE / 2;
        // {valor, velocidad, valor anterior}: cabeceo de los pasos, vaivén de lado, retraso al girar, cabeceo al subir y caer, y lo enroscado que está
        private final float[][] springs = new float[5][3];

        Sway(AbstractClientPlayer player) {
            this.player = player;
        }

        private void follow(int i, float target) {
            float[] s = springs[i];
            s[2] = s[0];
            s[1] = (s[1] + (target - s[0]) * STIFFNESS) * DAMPING;
            s[0] += s[1];
        }

        private float at(int i, float tickDelta) {
            return Mth.lerp(tickDelta, springs[i][2], springs[i][0]);
        }

        @Override
        public void tick() {
            super.tick();
            float speed = (float) Math.min(0.45, pace.step(player));
            boolean known = player.tickCount - lastTick == 1;
            float turn = known ? Mth.clamp(Mth.wrapDegrees(player.getYRot() - lastYaw), -40.0f, 40.0f) * Mth.DEG_TO_RAD : 0.0f;
            float rise = known ? (float) Mth.clamp(player.getY() - lastY, -0.8, 0.8) : 0.0f;
            lastYaw = player.getYRot();
            lastY = player.getY();
            lastTick = player.tickCount;
            stride += ((player.onGround() ? speed : 0.0f) - stride) * 0.3f;
            // (un ciclo, dos pasos: el mismo ritmo que las piernas de Minecraft; en radianes por bloque)
            phase += Math.min(0.9f, speed * 2.66f);
            float force = Mth.clamp(stride / 0.28f, 0.0f, 1.3f);
            // (quieto también flota un poco: pesa)
            float idle = player.tickCount * 0.11f;
            follow(0, Mth.sin(phase * 2.0f) * 0.34f * force + Mth.sin(idle) * 0.05f);
            follow(1, Mth.sin(phase) * 0.30f * force + Mth.sin(idle * 0.7f + 1.0f) * 0.04f);
            follow(2, -turn * 1.5f);
            follow(3, rise * 1.1f);
            follow(4, Mth.clamp(player.getTicksUsingItem() / (float) TridentThrow.READY_TICKS, 0.0f, 1.0f));
        }

        @Override
        public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
            Boolean side = ACTIVE.get(player);
            if (side == null || type != TransformType.ROTATION) {
                return value;
            }
            float m = side ? -1.0f : 1.0f;
            float bob = at(0, tickDelta);
            float sway = at(1, tickDelta);
            float lag = at(2, tickDelta);
            float rise = at(3, tickDelta);
            float coil = at(4, tickDelta);
            float look = Mth.lerp(tickDelta, player.xRotO, player.getXRot()) * Mth.DEG_TO_RAD;
            if (modelName.equals(side ? "leftArm" : "rightArm")) {
                // (el asta gira con el antebrazo: así las puntas miran adonde se mira)
                return value.add(new Vec3f(look * 0.75f + bob * 0.35f + rise * 0.3f - 0.1f * coil, sway * 0.35f + lag * 0.4f, sway * 0.25f));
            }
            if (modelName.equals(side ? "rightArm" : "leftArm")) {
                return value.add(new Vec3f(look * 0.85f - bob * 0.3f - rise * 0.35f, sway * 0.3f + lag * 0.25f, 0.0f));
            }
            if (modelName.equals(side ? "leftItem" : "rightItem")) {
                // El balancín: las puntas suben y bajan y van de lado a lado
                return value.add(new Vec3f(bob * 0.55f - rise * 0.5f, sway * 0.6f + lag * 0.7f, 0.0f));
            }
            if (modelName.equals("body")) {
                return value.add(new Vec3f(0.0f, -0.14f * m * (coil - 1.0f), 0.0f));
            }
            return value;
        }
    }
}
