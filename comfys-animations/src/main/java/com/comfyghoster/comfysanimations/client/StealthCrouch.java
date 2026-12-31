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
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;

// AGACHADO EN SIGILO (como en los juegos de disparos tácticos), en lugar del agachado de Minecraft. Solo cambia la POSE: la caja de
// colisión y la velocidad son las de siempre.
//  - Rodillas muy dobladas y cadera baja; el torso inclinado hacia delante y algo girado (un hombro delante); la cabeza sigue mirando
//  - Quieto: respiración contenida y un leve vaivén del peso de una pierna a otra
//  - Andando: pasos cortos y cuidadosos (el pie se levanta poco, avanza y se apoya despacio), cadera estable y poco vaivén del torso;
//    hacia delante/atrás los muslos se balancean, de lado las piernas se cruzan un poco
//  - Brazos: a los costados, con los codos un poco doblados y un balanceo corto al andar; con un arma o herramienta en la mano, esa mano
//    algo más adelantada y lista. Con arco o ballesta, usando un objeto o golpeando, los brazos no se tocan (mandan sus propias poses)
// Va encima del agachado de Minecraft (le suma la postura) y por debajo de las manos que tocan, el equilibrio y las acciones. Para todos
// los jugadores que se ven: se calcula con lo que se ve de cada uno (agachado, velocidad)
public final class StealthCrouch {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "stealth_crouch");
    // Encima de los pasos (650) y por debajo de la cojera (655), las manos que tocan (660) y el equilibrio (665)
    private static final int LAYER_PRIORITY = 652;

    private StealthCrouch() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Crouch::new);
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Crouch crouch) {
                crouch.update();
            }
        }
    }

    // ¿Está en la pose de sigilo? (para la 1ª persona)
    public static float amount(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Crouch crouch ? crouch.amount : 0.0f;
    }

    // Cuánto está en sigilo y QUIETO (0 a 1; andando, 0): para FeetGuard
    static float stillness(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Crouch crouch ? crouch.amount * (1.0f - crouch.walk) : 0.0f;
    }

    private static final class Crouch implements IAnimation {
        private final AbstractClientPlayer player;
        private float amount;
        private float amountO;
        private float walk;
        private float walkO;
        private float phase;
        private float phaseO;
        private float time;
        private float timeO;
        // Hacia dónde anda respecto al cuerpo (1 = adelante, -1 = atrás; lado: 1 = derecha)
        private float forward = 1.0f;
        private float side;

        Crouch(AbstractClientPlayer player) {
            this.player = player;
        }

        void update() {
            amountO = amount;
            walkO = walk;
            phaseO = phase;
            timeO = time;
            time += 1.0f;
            boolean on = Config.STEALTH_CROUCH.get() && player.isCrouching() && player.onGround() && player.isAlive() && !player.isSwimming()
                    && !player.isVisuallyCrawling() && !player.isPassenger() && !player.isFallFlying() && !player.onClimbable()
                    && !player.isSleeping() && !player.isSpectator();
            amount += ((on ? 1.0f : 0.0f) - amount) * 0.25f;
            if (!on && amount < 0.01f) {
                amount = 0.0f;
            }
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            float speed = (float) Math.sqrt(dx * dx + dz * dz);
            walk += (Mth.clamp((speed - 0.003f) / 0.03f, 0.0f, 1.0f) - walk) * 0.3f;
            if (speed > 0.003f) {
                float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
                float f = (float) ((-Mth.sin(yaw) * dx + Mth.cos(yaw) * dz) / speed);
                float s = (float) ((-Mth.cos(yaw) * dx - Mth.sin(yaw) * dz) / speed);
                forward += (f - forward) * 0.35f;
                side += (s - side) * 0.35f;
                // Pasos lentos y largos, acordes a lo despacio que se va agachado: ~1 paso cada 0,7 bloques
                phase += Math.min(speed, 0.2f) * 4.5f;
            }
        }

        // ¿Puede tocar los brazos? (no con arco o ballesta, ni usando un objeto o golpeando)
        private boolean armsFree(float tickDelta) {
            if (player.isUsingItem() || player.getAttackAnim(tickDelta) > 0.0f) {
                return false;
            }
            for (ItemStack stack : new ItemStack[] { player.getMainHandItem(), player.getOffhandItem() }) {
                if (stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem) {
                    return false;
                }
            }
            return true;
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
            float w = Mth.lerp(tickDelta, amountO, amount);
            if (w <= 0.001f || type == TransformType.SCALE) {
                return value0;
            }
            float walking = Mth.lerp(tickDelta, walkO, walk);
            float p = Mth.lerp(tickDelta, phaseO, phase);
            float t = Mth.lerp(tickDelta, timeO, time);
            float breath = Mth.sin(t * 0.08f);
            // El vaivén del peso quieto (lento) y el paso al andar
            float sway = Mth.sin(t * 0.045f) * (1.0f - walking);
            float swing = Mth.sin(p);
            float lift = Math.max(0.0f, Mth.cos(p));
            boolean rotation = type == TransformType.ROTATION;
            switch (modelName) {
                case "body" -> {
                    if (rotation) {
                        // Más inclinado que el agachado normal, girado (hombro izquierdo delante) y casi sin vaivén
                        float pitch = 0.18f + 0.02f * breath;
                        float yaw = -0.22f + 0.04f * swing * walking;
                        float roll = 0.03f * sway + 0.02f * swing * walking;
                        return new Vec3f(value0.getX() + pitch * w, value0.getY() + yaw * w, value0.getZ() + roll * w);
                    }
                    if (type == TransformType.POSITION) {
                        // La cadera más baja
                        return new Vec3f(value0.getX(), value0.getY() - 0.08f * w, value0.getZ());
                    }
                    return value0;
                }
                case "rightLeg", "leftLeg" -> {
                    boolean right = "rightLeg".equals(modelName);
                    float s = right ? swing : -swing;
                    float l = right ? lift : Math.max(0.0f, -Mth.cos(p));
                    if (type == TransformType.BEND) {
                        // Rodillas muy dobladas; la pierna que avanza se dobla algo más (el pie apenas se levanta)
                        float knee = 1.05f + 0.25f * l * walking + 0.06f * (right ? sway : -sway);
                        return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), knee), 0.0f);
                    }
                    if (rotation) {
                        // Muslos adelantados para la postura baja, con el paso corto según la dirección; de lado, se cruzan un poco
                        float base = right ? -0.55f : -0.35f;
                        float pitch = base - s * 0.42f * forward * walking;
                        float roll = (right ? -1.0f : 1.0f) * (0.06f + 0.12f * Math.max(0.0f, s) * Math.abs(side) * walking);
                        float yaw = (right ? 0.08f : -0.12f);
                        return new Vec3f(Mth.lerp(w, value0.getX(), pitch), Mth.lerp(w, value0.getY(), yaw), Mth.lerp(w, value0.getZ(), roll));
                    }
                    return value0;
                }
                case "rightArm", "leftArm" -> {
                    if (!armsFree(tickDelta)) {
                        return value0;
                    }
                    boolean right = "rightArm".equals(modelName);
                    float sign = right ? 1.0f : -1.0f;
                    boolean mainRight = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
                    ItemStack held = right == mainRight ? player.getMainHandItem() : player.getOffhandItem();
                    boolean holding = !held.isEmpty();
                    if (type == TransformType.BEND) {
                        // A los costados, con los codos un poco doblados (algo más con algo en la mano, para llevarlo listo)
                        float elbow = (holding ? 0.45f : 0.3f) + 0.04f * breath;
                        return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), -elbow), 0.0f);
                    }
                    if (rotation) {
                        // Colgando junto al cuerpo (el torso ya va inclinado: el brazo apenas se adelanta), un poco separados del costado y
                        // con un balanceo corto al andar
                        float pitch = (holding ? -0.22f : -0.08f) + 0.02f * breath + 0.12f * swing * walking * sign;
                        float yaw = -0.05f * sign;
                        float roll = 0.1f * sign;
                        return new Vec3f(Mth.lerp(w, value0.getX(), pitch), Mth.lerp(w, value0.getY(), yaw), Mth.lerp(w, value0.getZ(), roll));
                    }
                    return value0;
                }
                default -> {
                    return value0;
                }
            }
        }
    }
}
