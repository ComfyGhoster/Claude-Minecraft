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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// POSTURA HEROICA AL ESTAR QUIETO. En vez de quedarse tieso, el personaje se planta: la pierna derecha un paso corto hacia atrás
// (apoyada, con la rodilla algo doblada), la izquierda delante cargando el peso, el hombro y el brazo derecho un poco hacia atrás (el
// brazo suelto, con el codo apenas doblado), el pecho abierto girando unos grados a la derecha y algo erguido, y la cabeza al frente.
// Respira despacio. Si es zurdo, en espejo.
//  - Solo de pie y quieto, con las manos vacías u objetos sin postura propia (espadas, herramientas, arcos, ballestas, escudos,
//    y tridentes tienen la suya). Con una antorcha o un farol SÍ, en la mano que sea: TorchLight, por encima, solo mueve ese brazo). Agachado, nadando, montado, durmiendo, trepando, en el aire, usando algo o golpeando: nada
//  - Entra en ~0,4 s al pararse y sale en ~0,2 s al empezar a andar (los pasos la tapan mientras se va)
//  - Capa NUEVA e independiente (no cambia ninguna otra animación): con peso 0 devuelve todo tal cual. Prioridad 651, justo encima de
//    los pasos (650), que de pie también fijan piernas y brazos y la taparían. Por debajo de comer con hambre, antorcha, acciones,
//    alcanzar cosas, equilibrio, hojas... (655+) y de Combat (651+ con objetos, que aquí no se aplica). Los gestos de espera (80) y las
//    reacciones (300) quedan debajo, así que mientras suenan esta postura se aparta sola (ver canStand)
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class HeroicStance {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "heroic_stance");
    private static final int LAYER_PRIORITY = 651;

    // La postura (radianes; brazo/pierna X positivo = hacia atrás, Z positivo en el derecho = hacia fuera)
    static final float BACK_LEG = 0.24f;
    static final float BACK_KNEE = 0.14f;
    static final float FRONT_LEG = -0.14f;
    static final float FRONT_KNEE = 0.10f;
    static final float LEG_SPREAD = 0.06f;
    static final float BACK_ARM = 0.32f;
    static final float BACK_ARM_OUT = 0.10f;
    static final float BACK_ELBOW = 0.22f;
    static final float FRONT_ARM = -0.06f;
    static final float FRONT_ARM_OUT = 0.07f;
    static final float FRONT_ELBOW = 0.14f;
    static final float TORSO_YAW = -0.17f;
    static final float CHEST_UP = -0.05f;
    // (los codos: bendy-lib los dobla hacia delante con ángulo negativo en los brazos)
    private static final float ARM_BEND_SIGN = -1.0f;

    private static final int STILL_DELAY = 6;
    // (SOLO para las pruebas: el peso de la postura del jugador local)
    public static volatile float devWeight;

    private HeroicStance() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Stance::new);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        boolean enabled = Config.HEROIC_STANCE.get();
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Stance stance) {
                stance.update(enabled && canStand(player) && !Breathing.isPanting(player));
            }
        }
    }

    // ¿De pie, quieto y con las manos libres de objetos con postura propia?
    private static boolean canStand(AbstractClientPlayer player) {
        return isStandingStill(player) && !ownPose(player.getMainHandItem()) && !ownPose(player.getOffhandItem());
    }

    // ¿De pie, quieto y sin hacer nada? (también lo usa la respiración, para encorvarse al jadear)
    static boolean isStandingStill(AbstractClientPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !player.onGround() || player.isCrouching() || player.isSleeping()
                || player.isPassenger() || player.isSwimming() || player.isInWater() || player.isFallFlying() || player.isUsingItem()
                || player.swinging || player.onClimbable() || player.isSprinting() || player.isVisuallyCrawling()) {
            return false;
        }
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        double dy = player.getY() - player.yo;
        if (dx * dx + dz * dz > 0.0001 || Math.abs(dy) > 0.02) {
            return false;
        }
        // El jugador local: tampoco si está pulsando moverse, saltar o agacharse (aunque aún no se haya movido)
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player) {
            var o = mc.options;
            if (o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown() || o.keyJump.isDown()
                    || o.keyShift.isDown()) {
                return false;
            }
        }
        // Los gestos de espera y las reacciones mandan (se mira si están en marcha, sin tocarlos)
        return !IdleAnimations.isPlaying(player) && !Reactions.isReacting(player);
    }

    // Objetos que ya tienen su propia postura en otra capa (y la mezcla con esta quedaría rara)
    private static boolean ownPose(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        var item = stack.getItem();
        return item instanceof net.minecraft.world.item.TieredItem || item instanceof net.minecraft.world.item.ProjectileWeaponItem
                || item instanceof net.minecraft.world.item.ShieldItem || item instanceof net.minecraft.world.item.TridentItem
                || item instanceof net.minecraft.world.item.MaceItem || StepAnimator.isAtlas(stack);
    }

    private static final class Stance implements IAnimation {
        private final AbstractClientPlayer player;
        private float weight;
        private float weightO;
        private int age;
        // (del fotograma)
        private float w;
        private float breath;
        private boolean mirror;

        Stance(AbstractClientPlayer player) {
            this.player = player;
        }

        void update(boolean on) {
            weightO = weight;
            age++;
            stillTicks = on ? stillTicks + 1 : 0;
            // SOLO QUIETO. Al moverse se va en 4 ticks (0,2 s). Al pararse espera 6 ticks (0,3 s: en las paradas cortas entre pasos no
            // asoma) y entra en 8 (0,4 s)
            if (!on) {
                weight = Math.max(0.0f, weight - 0.25f);
            } else if (stillTicks > STILL_DELAY) {
                weight = Math.min(1.0f, weight + 0.125f);
            }
            if (player == Minecraft.getInstance().player) {
                devWeight = weight;
            }
        }

        private int stillTicks;

        @Override
        public boolean isActive() {
            return weight > 0.0f || weightO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
            float raw = Mth.lerp(tickDelta, weightO, weight);
            // (curva suave, sin arranques bruscos)
            w = raw * raw * (3.0f - 2.0f * raw);
            // Respiración: un ciclo cada ~4 s
            breath = Mth.sin((age + tickDelta) * 0.075f);
            mirror = player.getMainArm() == HumanoidArm.LEFT;
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (w <= 0.001f || type == TransformType.SCALE) {
                return value0;
            }
            // (zurdo: la pierna y el brazo de atrás son los izquierdos, y los giros al revés)
            String name = mirror ? swap(modelName) : modelName;
            float s = mirror ? -1.0f : 1.0f;
            switch (name) {
                case "rightLeg" -> {
                    return limb(type, value0, BACK_LEG, 0.0f, LEG_SPREAD * s, BACK_KNEE + breath * 0.015f, false);
                }
                case "leftLeg" -> {
                    return limb(type, value0, FRONT_LEG, 0.0f, -LEG_SPREAD * s, FRONT_KNEE, false);
                }
                case "rightArm" -> {
                    return limb(type, value0, BACK_ARM + breath * 0.02f, 0.0f, BACK_ARM_OUT * s + breath * 0.01f * s, BACK_ELBOW, true);
                }
                case "leftArm" -> {
                    return limb(type, value0, FRONT_ARM - breath * 0.015f, 0.0f, -FRONT_ARM_OUT * s - breath * 0.01f * s, FRONT_ELBOW, true);
                }
                case "torso" -> {
                    // El pecho se abre girando hacia el lado de atrás
                    // y erguido, con el pecho algo hacia arriba ("torso", el tronco: "body" inclinaría al jugador entero con los pies)
                    if (type == TransformType.ROTATION) {
                        return new Vec3f(value0.getX() + (CHEST_UP - breath * 0.012f) * w, value0.getY() + TORSO_YAW * s * w, value0.getZ());
                    }
                }
                case "head" -> {
                    // La cabeza sigue mirando al frente (deshace el giro del pecho)
                    if (type == TransformType.ROTATION) {
                        return new Vec3f(value0.getX(), value0.getY() - TORSO_YAW * s * w, value0.getZ());
                    }
                }
                default -> {
                }
            }
            return value0;
        }

        private Vec3f limb(TransformType type, Vec3f value0, float x, float y, float z, float bend, boolean arm) {
            if (type == TransformType.ROTATION) {
                return new Vec3f(Mth.lerp(w, value0.getX(), x), Mth.lerp(w, value0.getY(), y), Mth.lerp(w, value0.getZ(), z));
            }
            if (type == TransformType.BEND) {
                float b = arm ? bend * ARM_BEND_SIGN : bend;
                return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), b), 0.0f);
            }
            return value0;
        }

        private static String swap(String name) {
            return switch (name) {
                case "rightLeg" -> "leftLeg";
                case "leftLeg" -> "rightLeg";
                case "rightArm" -> "leftArm";
                case "leftArm" -> "rightArm";
                default -> name;
            };
        }
    }
}
