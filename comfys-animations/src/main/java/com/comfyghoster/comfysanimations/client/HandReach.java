package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;

// MANOS QUE TOCAN LAS COSAS (escrito desde cero para Comfy's Movements):
//  - PAREDES: al andar pegado a una pared (o con una justo delante), la mano libre de ese lado se apoya en ella y la acompaña
//  - LO QUE USAS: al pulsar un botón, una palanca, abrir una puerta, una trampilla, una valla, un cofre, una mesa... la mano va hasta el
//    sitio exacto que tocas y vuelve
// Cada brazo apunta a su objetivo con un poco de cinemática inversa: si el sitio está cerca, el codo se dobla (ley de los cosenos, como
// las piernas de StepAnimator). Las paredes se calculan para todos los jugadores que se ven; lo que usas, solo para ti
public final class HandReach {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "hand_reach");
    // Encima de los pasos (650): manda sobre su balanceo de brazos. Las acciones (900), los golpes y las poses de Combat mandan sobre ella
    private static final int LAYER_PRIORITY = 660;
    // Medidas del brazo (bloques): altura del hombro, lo separado del centro y el largo de cada mitad (brazo y antebrazo)
    private static final double SHOULDER_Y = 1.37;
    private static final double SHOULDER_SNEAK_Y = 1.1;
    private static final double SHOULDER_SIDE = 0.33;
    private static final float HALF = 0.33f;
    // Hasta dónde busca la pared (bloques)
    private static final double WALL_REACH = 0.85;
    // Largo del brazo casi estirado (bloques)
    private static final double ARM = 0.6;
    // Lo que dura la mano yendo a lo que usas (ticks)
    private static final int USE_TICKS = 9;

    // El cofre (o barril, caja de shulker) que abriste: mientras su pantalla siga abierta, las dos manos en la tapa
    private static BlockPos openedContainer;
    // Ticks que se espera a que aparezca su pantalla (la abre el servidor, un poco después del clic)
    private static final int OPEN_WAIT = 20;
    private static int openWait;
    // Lo que acabas de usar (solo el jugador local): sitio, mano y ticks que quedan
    private static Vec3 useTarget;
    private static boolean useRight;
    private static int useTicks;

    private HandReach() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Reach::new);
    }

    // Cada tick (desde BodyTicker)
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            openedContainer = null;
            useTarget = null;
            useTicks = 0;
            return;
        }
        if (useTicks > 0) {
            useTicks--;
        }
        if (openedContainer != null) {
            if (containerScreen(mc)) {
                openWait = 0;
            } else if (--openWait <= 0) {
                openedContainer = null;
            }
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Reach reach) {
                reach.update(player == mc.player);
            }
        }
    }

    // ¿Está abierta la pantalla de un contenedor? (el inventario propio no cuenta)
    private static boolean containerScreen(Minecraft mc) {
        return mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                && !(mc.screen instanceof net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen<?>);
    }

    // Al pulsar "usar" sobre un bloque que se toca con la mano
    @EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
    static final class Input {
        @SubscribeEvent
        static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
            Minecraft mc = Minecraft.getInstance();
            if (!event.isUseItem() || mc.player == null || mc.level == null || !Config.HAND_REACH.get()
                    || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
                return;
            }
            if (mc.player.isShiftKeyDown() && !mc.player.getItemInHand(event.getHand()).isEmpty()) {
                return;
            }
            BlockPos pos = hit.getBlockPos();
            BlockState state = mc.level.getBlockState(pos);
            if (!touchable(state, pos)) {
                return;
            }
            boolean mainRight = mc.player.getMainArm() == HumanoidArm.RIGHT;
            useRight = event.getHand() == InteractionHand.MAIN_HAND ? mainRight : !mainRight;
            useTarget = hit.getLocation();
            useTicks = USE_TICKS;
            openedContainer = isContainer(state) ? pos : null;
            openWait = OPEN_WAIT;
        }

    // ¿Es un cofre, un barril o una caja de shulker (algo con tapa que se abre con las dos manos)?
    static boolean isContainer(BlockState state) {
        var block = state.getBlock();
        return block instanceof net.minecraft.world.level.block.ChestBlock || block instanceof net.minecraft.world.level.block.BarrelBlock
                || block instanceof net.minecraft.world.level.block.ShulkerBoxBlock || block instanceof net.minecraft.world.level.block.EnderChestBlock;
    }

    // ¿Algo que se toca con una mano al acercarse (botón, palanca, puerta, trampilla, valla)?
    static boolean isHandle(BlockState state) {
        var block = state.getBlock();
        return block instanceof ButtonBlock || block instanceof LeverBlock || block instanceof DoorBlock || block instanceof TrapDoorBlock
                || block instanceof FenceGateBlock;
    }

        private static boolean touchable(BlockState state, BlockPos pos) {
            var block = state.getBlock();
            return block instanceof ButtonBlock || block instanceof LeverBlock || block instanceof DoorBlock || block instanceof TrapDoorBlock
                    || block instanceof FenceGateBlock || block instanceof BellBlock || block instanceof NoteBlock || block instanceof DiodeBlock
                    || state.getMenuProvider(Minecraft.getInstance().level, pos) != null;
        }
    }

    // Qué hace ahora la mano DERECHA de las manos que tocan (para Comfy's First Person, que las encuadra en primera persona):
    // 0 nada, 1 pared, 2 lo que usas, 3 cofre abierto, 4 mirando un cofre de cerca, 5 mirando un botón o puerta, 6 visera al sol
    public static int mode(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Reach reach && reach.amount[0] > 0.05f ? reach.mode : 0;
    }

    private static final class Reach implements IAnimation {
        private final AbstractClientPlayer player;
        private int mode;
        // Por brazo (0 = derecho, 1 = izquierdo): cuánto se ve (0 a 1), su valor anterior, y el ángulo al que va (pitch, roll, codo)
        private final float[] amount = new float[2];
        private final float[] amountO = new float[2];
        private final float[][] angles = new float[2][3];
        private final float[][] anglesO = new float[2][3];

        Reach(AbstractClientPlayer player) {
            this.player = player;
        }

        void update(boolean local) {
            boolean enabled = Config.HAND_REACH.get() && player.isAlive() && !player.isSpectator() && !player.isSleeping()
                    && !player.isPassenger() && !player.isSwimming() && !player.isFallFlying() && !player.onClimbable()
                    && !player.isVisuallyCrawling();
            for (int arm = 0; arm < 2; arm++) {
                amountO[arm] = amount[arm];
                System.arraycopy(angles[arm], 0, anglesO[arm], 0, 3);
                boolean right = arm == 0;
                Vec3 target = null;
                boolean fromUse = false;
                float level = 0.85f;
                float[] direct = null;
                Vec3 container = enabled && local ? openContainerTarget(right) : null;
                Vec3 look = enabled && local && container == null ? lookTarget(right) : null;
                if (enabled && local && useTicks > 0 && useRight == right) {
                    target = useTarget;
                    fromUse = true;
                } else if (container != null) {
                    // Cofre abierto: las dos manos en la tapa
                    target = container;
                    level = 1.0f;
                } else if (look != null) {
                    // Mirando de cerca un cofre (las dos manos se acercan) o un botón o una puerta (la mano va hacia él)
                    target = look;
                    level = 0.55f;
                } else if (enabled && free(right)) {
                    target = wall(right);
                }
                if (target == null && enabled && right) {
                    direct = sunVisor();
                }
                if (right) {
                    mode = fromUse ? 2 : container != null ? 3 : look != null ? (Input.isContainer(lookState()) ? 4 : 5) : direct != null ? 6
                            : target != null ? 1 : 0;
                }
                float want = 0.0f;
                if (target != null || direct != null) {
                    float[] a = direct != null ? direct : aim(right, target);
                    if (a != null) {
                        // (lo que usas: la mano sale rápido y al final vuelve)
                        want = fromUse ? Math.min(1.0f, useTicks / 3.0f) : direct != null ? 0.9f : level;
                        float k = amount[arm] < 0.05f ? 1.0f : 0.4f;
                        for (int i = 0; i < 3; i++) {
                            angles[arm][i] += (a[i] - angles[arm][i]) * k;
                        }
                        if (amountO[arm] < 0.05f) {
                            System.arraycopy(angles[arm], 0, anglesO[arm], 0, 3);
                        }
                    }
                }
                float speed = fromUse ? 0.6f : 0.25f;
                amount[arm] += (want - amount[arm]) * speed;
                if (amount[arm] < 0.01f && want == 0.0f) {
                    amount[arm] = 0.0f;
                }
            }
        }

        // ---- COFRE ABIERTO: mientras su pantalla siga abierta, las dos manos sobre la tapa (algo separadas, una a cada lado)
        private Vec3 openContainerTarget(boolean right) {
            Minecraft mc = Minecraft.getInstance();
            if (!Config.CONTAINER_HANDS.get() || openedContainer == null || !containerScreen(mc)) {
                return null;
            }
            Vec3 top = Vec3.atCenterOf(openedContainer).add(0.0, 0.42, 0.0);
            return top.add(sideways(right, 0.22)).add(toward(top, 0.18));
        }

        // ---- MIRANDO DE CERCA: un cofre (las dos manos se acercan a su frente) o un botón / palanca / puerta (la mano que toca, hacia él)
        private Vec3 lookTarget(boolean right) {
            Minecraft mc = Minecraft.getInstance();
            if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || player.isUsingItem() || player.swinging) {
                return null;
            }
            Vec3 at = hit.getLocation();
            if (at.distanceTo(shoulder(right)) > 2.4) {
                return null;
            }
            BlockState state = player.level().getBlockState(hit.getBlockPos());
            if (Config.CONTAINER_HANDS.get() && Input.isContainer(state)) {
                // (un poco antes de la superficie, separadas a los lados)
                return at.add(sideways(right, 0.2)).add(toward(at, 0.12));
            }
            if (right && Config.LOOK_REACH.get() && Input.isHandle(state) && free(true)) {
                return at.add(toward(at, 0.1));
            }
            return null;
        }

        private BlockState lookState() {
            return Minecraft.getInstance().hitResult instanceof BlockHitResult hit ? player.level().getBlockState(hit.getBlockPos())
                    : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }

        // ---- VISERA AL SOL: mirando cerca del sol de día, con el cielo a la vista, el antebrazo sobre los ojos para taparse el brillo
        private float[] sunVisor() {
            if (!Config.SUN_SHADE.get() || player.isUsingItem() || player.swinging || player.isUnderWater()) {
                return null;
            }
            var level = player.level();
            if (level.dimensionType().hasCeiling() || level.isRaining()) {
                return null;
            }
            float angle = level.getSunAngle(1.0f);
            double sx = -Mth.sin(angle);
            double sy = Mth.cos(angle);
            if (sy < 0.12) {
                return null;
            }
            Vec3 view = Vec3.directionFromRotation(player.getXRot(), player.getYHeadRot());
            double dot = view.x * sx + view.y * sy;
            // (a menos de ~22 grados del sol y viendo el cielo desde los ojos)
            if (dot < 0.93 || !level.canSeeSky(BlockPos.containing(player.getEyePosition()))) {
                return null;
            }
            // El brazo arriba, cruzado hacia la frente y con el codo muy doblado: la mano queda sobre los ojos, como una visera
            float lookUp = Mth.clamp(-player.getXRot() * Mth.DEG_TO_RAD, 0.0f, 1.2f);
            return new float[] { -2.35f - lookUp * 0.35f, -0.55f, 1.9f };
        }

        // Un desplazamiento hacia el lado de esa mano (en el espacio del cuerpo) y hacia (o desde) un punto, a la altura de los hombros
        private Vec3 sideways(boolean right, double amount) {
            float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
            return new Vec3(-Mth.cos(yaw), 0.0, -Mth.sin(yaw)).scale(right ? amount : -amount);
        }

        private Vec3 toward(Vec3 point, double amount) {
            Vec3 d = point.subtract(player.getEyePosition());
            d = new Vec3(d.x, 0.0, d.z);
            return d.lengthSqr() < 1.0e-6 ? Vec3.ZERO : d.normalize().scale(-amount);
        }

        // ¿Esa mano está libre para apoyarse? (vacía y sin golpear ni usar nada)
        private boolean free(boolean right) {
            if (player.isUsingItem() || player.swinging) {
                return false;
            }
            boolean mainRight = player.getMainArm() == HumanoidArm.RIGHT;
            return (right == mainRight ? player.getMainHandItem() : player.getOffhandItem()).isEmpty();
        }

        private Vec3 shoulder(boolean right) {
            float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
            double rx = -Mth.cos(yaw);
            double rz = -Mth.sin(yaw);
            double s = right ? SHOULDER_SIDE : -SHOULDER_SIDE;
            return new Vec3(player.getX() + rx * s, player.getY() + (player.isCrouching() ? SHOULDER_SNEAK_Y : SHOULDER_Y), player.getZ() + rz * s);
        }

        // La pared: DELANTE (las dos manos se apoyan en ella) o AL LADO. Al lado, la mano no sube a la altura del hombro (se iba a la cara):
        // el brazo va casi estirado, abierto hacia la pared y bajando, y la mano roza la pared algo por detrás, como arrastrándola
        private Vec3 wall(boolean right) {
            float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
            Vec3 fwd = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
            Vec3 out = new Vec3(-Mth.cos(yaw), 0.0, -Mth.sin(yaw)).scale(right ? 1.0 : -1.0);
            Vec3 shoulder = shoulder(right);
            Vec3 from = shoulder.add(0.0, -0.15, 0.0);
            Vec3 front = fwd.add(out.scale(0.25)).normalize();
            BlockHitResult hit = player.level().clip(new ClipContext(from, from.add(front.scale(WALL_REACH)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                // (un pelín antes de la pared, para que la mano no la atraviese)
                return hit.getLocation().subtract(front.scale(0.06));
            }
            hit = player.level().clip(new ClipContext(shoulder, shoulder.add(out.scale(0.62)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                    player));
            if (hit.getType() != HitResult.Type.BLOCK) {
                return null;
            }
            double side = Math.max(0.05, hit.getLocation().subtract(shoulder).dot(out) - 0.05);
            double moving = Math.min(1.0, player.getDeltaMovement().horizontalDistance() / 0.1);
            double back = 0.14 * moving;
            double down = Math.sqrt(Math.max(0.0, ARM * ARM - side * side - back * back));
            return shoulder.add(out.scale(side)).add(fwd.scale(-back)).add(0.0, -down, 0.0);
        }

        // Los ángulos para que la mano llegue al sitio: pitch y roll del brazo y lo que se dobla el codo (radianes). null = muy lejos
        private float[] aim(boolean right, Vec3 target) {
            Vec3 d = target.subtract(shoulder(right));
            float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
            double f = -Mth.sin(yaw) * d.x + Mth.cos(yaw) * d.z;
            double s = (-Mth.cos(yaw) * d.x - Mth.sin(yaw) * d.z) * (right ? 1.0 : -1.0);
            double u = d.y;
            double dist = Math.sqrt(f * f + s * s + u * u);
            if (dist > 2.6 || dist < 1.0e-3) {
                return null;
            }
            // Cerca: el codo se dobla para que la mano llegue justo (ley de los cosenos); y el brazo se adelanta la mitad de ese doblez
            float reach = (float) Math.min(dist, 2.0f * HALF * 0.999f);
            float elbow = Mth.PI - (float) Math.acos(Mth.clamp((2.0f * HALF * HALF - reach * reach) / (2.0f * HALF * HALF), -1.0f, 1.0f));
            float pitch = -(float) Math.atan2(f, -u) + 0.0f;
            float roll = (float) Math.atan2(s, Math.sqrt(f * f + u * u));
            // (con el codo doblado el antebrazo vuelve hacia la línea: el brazo sube algo más para compensar)
            pitch -= elbow * 0.5f * (f >= 0.0 ? 1.0f : -1.0f);
            return new float[] { pitch, right ? roll : -roll, elbow };
        }

        @Override
        public boolean isActive() {
            return amount[0] > 0.0f || amount[1] > 0.0f || amountO[0] > 0.0f || amountO[1] > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            int arm = "rightArm".equals(modelName) ? 0 : "leftArm".equals(modelName) ? 1 : -1;
            if (arm < 0 || (type != TransformType.ROTATION && type != TransformType.BEND)) {
                return value0;
            }
            float w = Mth.lerp(tickDelta, amountO[arm], amount[arm]);
            if (w <= 0.001f) {
                return value0;
            }
            float pitch = Mth.lerp(tickDelta, anglesO[arm][0], angles[arm][0]);
            float roll = Mth.lerp(tickDelta, anglesO[arm][1], angles[arm][1]);
            float elbow = Mth.lerp(tickDelta, anglesO[arm][2], angles[arm][2]);
            if (type == TransformType.BEND) {
                return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), -elbow), 0.0f);
            }
            return new Vec3f(Mth.lerp(w, value0.getX(), pitch), Mth.lerp(w, value0.getY(), 0.0f), Mth.lerp(w, value0.getZ(), roll));
        }
    }
}
