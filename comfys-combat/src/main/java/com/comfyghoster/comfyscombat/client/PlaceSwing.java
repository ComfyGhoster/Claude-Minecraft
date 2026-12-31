package com.comfyghoster.comfyscombat.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.FistPayload;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// COLOCAR UN BLOQUE: el brazo que lo lleva se recoge un instante, sale hacia donde se mira y lo asienta con un empujón corto; el hombro y el
// torso lo acompañan y, si es en el suelo, se doblan las rodillas. Solo se mueve ESE brazo: el otro sigue con lo suyo (una antorcha alzada...).
// Colocando seguido, cada bloque sale de donde estuviera el brazo, sin volver al reposo.
// Tu ordenador ve si el clic ha puesto un bloque DE VERDAD (abrir un cofre con un bloque en la mano no cuenta) y se lo cuenta a los demás
// (FistAction.BLOCK_PLACE). En primera persona, Comfy's First Person dibuja esta misma animación
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class PlaceSwing {
    public static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "place_swing");
    // Encima de los golpes al picar (1040 y 1045), debajo del escudo (1050) y de los golpes de combate (1100)
    private static final int LAYER_PRIORITY = 1047;
    // Ticks: hasta que acaba de recogerse, hasta que asienta el bloque, hasta que empieza a volver, y el total
    private static final float GATHER = 1.0f;
    private static final float PRESS = 2.6f;
    private static final float HOLD = 4.0f;
    private static final float LENGTH = 8.5f;

    // ---- El clic de este tick: lo que había donde podría ir el bloque
    private static BlockPos clicked;
    private static BlockPos beside;
    private static BlockState clickedState;
    private static BlockState besideState;
    private static final Block[] HELD = new Block[2];

    private PlaceSwing() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Layer::new);
    }

    private static Layer layerOf(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer layer ? layer : null;
    }

    public static boolean isAnimating(AbstractClientPlayer player) {
        Layer layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    // Para Comfy's First Person (por reflexión): qué brazo está colocando (1 = el derecho, -1 = el izquierdo, 0 = ninguno)
    public static int placingArm(AbstractClientPlayer player) {
        Layer layer = layerOf(player);
        // (al empezar a volver ya no: así la mano pasa directa a su sitio de reposo en pantalla, sin caer antes por debajo de la vista)
        return layer == null || !layer.isActive() || layer.age > HOLD + 1.0f ? 0 : layer.side;
    }

    // Otro jugador coloca un bloque (lo avisa el servidor)
    public static void playRemote(AbstractClientPlayer player, boolean left) {
        play(player, left);
    }

    private static boolean play(AbstractClientPlayer player, boolean left) {
        Layer layer = layerOf(player);
        if (layer == null || !Config.BLOCK_PLACE_SWING.get() || player.isSwimming() || player.isFallFlying() || player.isSleeping()) {
            return false;
        }
        layer.start(left ? -1 : 1);
        return true;
    }

    // Antes de que Minecraft haga el clic derecho: se apunta lo que hay
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onUseKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.isUseItem() || mc.player == null || mc.level == null || !(mc.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        ItemStack stack = mc.player.getItemInHand(event.getHand());
        if (!(stack.getItem() instanceof BlockItem item)) {
            return;
        }
        if (clicked == null) {
            clicked = hit.getBlockPos().immutable();
            beside = clicked.relative(hit.getDirection());
            clickedState = mc.level.getBlockState(clicked);
            besideState = mc.level.getBlockState(beside);
        }
        HELD[event.getHand().ordinal()] = item.getBlock();
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            clear();
            return;
        }
        if (clicked != null) {
            InteractionHand hand = mc.player.swingingArm;
            Block held = hand == null ? null : HELD[hand.ordinal()];
            if (held != null && (placed(clickedState, mc.level.getBlockState(clicked), held)
                    || placed(besideState, mc.level.getBlockState(beside), held))) {
                HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? mc.player.getMainArm() : mc.player.getMainArm().getOpposite();
                boolean left = arm == HumanoidArm.LEFT;
                if (play(mc.player, left)) {
                    PacketDistributor.sendToServer(new FistPayload(FistAction.BLOCK_PLACE.ordinal(), left ? 1 : 0, 0, -1));
                }
            }
            clear();
        }
    }

    private static void clear() {
        clicked = null;
        HELD[0] = null;
        HELD[1] = null;
    }

    // ¿Se ha puesto ahí un bloque? (una puerta o una palanca que cambia de posición es el mismo bloque de antes: no cuenta, salvo que lleves ese
    // mismo, como al completar una losa)
    private static boolean placed(BlockState before, BlockState after, Block held) {
        return before != after && !after.isAir() && (before.getBlock() != after.getBlock() || after.is(held));
    }

    private static final class Layer implements IAnimation {
        private final AbstractClientPlayer player;
        private int side = 1;
        // (LENGTH = acabado)
        private float age = LENGTH;
        private float still;
        private float stillO;
        private final MiningMoves.Pose start = new MiningMoves.Pose();
        private final MiningMoves.Pose gather = new MiningMoves.Pose();
        private final MiningMoves.Pose press = new MiningMoves.Pose();
        private final MiningMoves.Pose current = new MiningMoves.Pose();
        private float weight;
        private float fromWeight;

        Layer(AbstractClientPlayer player) {
            this.player = player;
        }

        void start(int newSide) {
            boolean running = isActive() && newSide == side;
            if (running) {
                compute(0.0f);
                start.set(current);
                fromWeight = weight;
            } else {
                fromWeight = 0.0f;
            }
            side = newSide;
            MiningMoves.placePoses(gather, press, side, player.getXRot(), running);
            if (!running) {
                start.set(gather);
            }
            age = 0.0f;
        }

        @Override
        public void tick() {
            // (la llama Player Animator cada tick)
            age = Math.min(LENGTH, age + 1.0f);
            stillO = still;
            boolean planted = player.onGround() && !player.isCrouching() && !player.isPassenger() && player.walkAnimation.speed() < 0.15f;
            still = Mth.clamp(still + (planted ? 0.25f : -0.34f), 0.0f, 1.0f);
        }

        @Override
        public boolean isActive() {
            return age < LENGTH;
        }

        @Override
        public void setupAnim(float tickDelta) {
            compute(tickDelta);
        }

        private void compute(float delta) {
            float t = Mth.clamp(age + delta, 0.0f, LENGTH);
            float in = Mth.lerp(Mth.clamp(t / 1.5f, 0.0f, 1.0f), fromWeight, 1.0f);
            float out = smooth(1.0f - Mth.clamp((t - HOLD) / (LENGTH - HOLD), 0.0f, 1.0f));
            weight = in * out;
            if (t < GATHER) {
                float k = t / GATHER;
                MiningMoves.Pose.lerp(current, start, gather, 1.0f - (1.0f - k) * (1.0f - k));
            } else {
                // La cadera primero, luego el brazo, y el codo se estira al final: ahí es cuando "asienta" el bloque
                float k = Mth.clamp((t - GATHER) / (PRESS - GATHER), 0.0f, 1.0f);
                MiningMoves.Pose.lerp(current, gather, press, 1.0f - (1.0f - k) * (1.0f - k), smooth(k), k);
            }
        }

        private static float smooth(float k) {
            return k * k * (3.0f - 2.0f * k);
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (type == TransformType.SCALE || !isActive()) {
                return value0;
            }
            compute(tickDelta);
            MiningMoves.Pose p = current;
            boolean riding = player.isPassenger();
            // (el torso, algo menos andando; montado, solo el brazo. Las piernas, solo parado)
            float legs = weight * Mth.lerp(tickDelta, stillO, still);
            float body = riding || player.isCrouching() ? 0.0f : Math.max(legs, weight * 0.6f);
            float pitch = p.bodyPitch * body;
            float yaw = p.bodyYaw * body;
            String arm = side > 0 ? "rightArm" : "leftArm";
            float[] a = side > 0 ? p.rightArm : p.leftArm;
            if (type == TransformType.BEND) {
                if (modelName.equals(arm)) {
                    return bend(value0, weight, -a[3]);
                }
                return switch (modelName) {
                    case "rightLeg" -> bend(value0, legs, p.rightLeg[3]);
                    case "leftLeg" -> bend(value0, legs, p.leftLeg[3]);
                    default -> value0;
                };
            }
            if (type == TransformType.POSITION) {
                return modelName.equals("body") ? new Vec3f(value0.getX(), value0.getY() - p.hipDrop() / 16.0f * legs, value0.getZ()) : value0;
            }
            if (type != TransformType.ROTATION) {
                return value0;
            }
            if (modelName.equals(arm)) {
                return mix(value0, weight, a[0] + pitch, a[1], a[2]);
            }
            return switch (modelName) {
                case "body" -> add(value0, pitch, yaw);
                // (la cabeza sigue mirando al bloque, y el otro brazo cuelga como estaba)
                case "head" -> add(value0, pitch, yaw);
                case "rightArm", "leftArm" -> add(value0, pitch, 0.0f);
                case "rightLeg" -> mix(value0, legs, p.rightLeg[0] + pitch, p.rightLeg[1] - yaw * 0.7f, p.rightLeg[2]);
                case "leftLeg" -> mix(value0, legs, p.leftLeg[0] + pitch, p.leftLeg[1] - yaw * 0.7f, p.leftLeg[2]);
                default -> value0;
            };
        }

        private static Vec3f add(Vec3f v, float pitch, float yaw) {
            return new Vec3f(v.getX() + pitch * Mth.DEG_TO_RAD, v.getY() + yaw * Mth.DEG_TO_RAD, v.getZ());
        }

        private static Vec3f mix(Vec3f v, float w, float x, float y, float z) {
            return new Vec3f(Mth.lerp(w, v.getX(), x * Mth.DEG_TO_RAD), Mth.lerp(w, v.getY(), y * Mth.DEG_TO_RAD), Mth.lerp(w, v.getZ(), z * Mth.DEG_TO_RAD));
        }

        private static Vec3f bend(Vec3f v, float w, float degrees) {
            return new Vec3f(Mth.lerp(w, v.getX(), 0.0f), Mth.lerp(w, v.getY(), degrees * Mth.DEG_TO_RAD), v.getZ());
        }
    }
}
