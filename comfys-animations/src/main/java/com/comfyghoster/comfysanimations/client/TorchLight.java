package com.comfyghoster.comfysanimations.client;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

// ALUMBRAR EL CAMINO CON LA ANTORCHA (escrito desde cero para Comfy's Animations, 2026-12-22).
// Con una antorcha (o un farol, o la antorcha de otro mod: ver la opción torchLightItems) en la SEGUNDA mano o en la PRINCIPAL (desde el
// 2026-12-28; con una en cada mano se alza solo la segunda), el brazo de esa mano se alza
// delante, a la altura del pecho, con el codo un poco doblado (bendy-lib) y la luz algo por delante, como quien alumbra por dónde va:
//  - VIVO: respira, se mece con cada paso (más corriendo), sigue un poco la mirada (arriba/abajo y hacia los lados) para "apuntar la luz"
//    adonde miras, y llega con un pequeño rebote (un muelle) al sacar la antorcha; al guardarla baja suave
//  - SE BAJA cuando no tiene sentido: nadando, gateando, durmiendo, montado, en escaleras de mano, planeando, tensando un arco (que usa las
//    dos manos), con la ballesta cargada, y un instante cuando esa mano golpea o coloca la antorcha
//  - La mano que la lleva: la segunda es la izquierda y la principal la derecha (al revés si el jugador es zurdo). Se ve en todos los jugadores, no solo en el tuyo
// CAPA: comfysanimations:torch_light, prioridad 657. SOLO toca el brazo que alumbra (ni el otro brazo, ni el torso, ni las piernas).
// Por encima de los pasos (650), el sigilo (652) y la cojera (655), que balancean los brazos; por DEBAJO de todo lo que tiene que mandar
// sobre ella: comer y trepar (658), las manos que tocan (660: un cofre abierto se coge con las dos manos), el equilibrio (665), la vegetación
// (670), la ballesta de Combat (680), los movimientos de Movements (900+) y los golpes, el minado y las guardias de Combat (1040+). Si Combat
// quiere dejar alzada la antorcha mientras anima el otro brazo, solo tiene que no tocar este brazo (o mirar raised() por reflexión).
// En PRIMERA PERSONA: Comfy's First Person la dibuja ENCUADRADA desde los ojos (la antorcha alzada a la izquierda de la vista, meciéndose),
// leyendo raised(player, tickDelta) y raisedMain(player, tickDelta) por reflexión. La pose de aquí también llega allí, para cuando los brazos cuelgan del cuerpo (mirando abajo)
public final class TorchLight {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "torch_light");
    // Ver el comentario de la clase: por encima de los brazos que andan, por debajo de las acciones, las manos que tocan y Combat
    private static final int LAYER_PRIORITY = 657;

    // La postura (radianes): el brazo adelantado casi en horizontal, el codo algo doblado (la antorcha queda a la altura del pecho y un poco
    // por delante), un poco hacia dentro (la luz delante del cuerpo, no al lado) y apenas abierto
    private static final float ARM_PITCH = -1.3f;
    private static final float ARM_INWARD = 0.08f;
    private static final float ARM_OPEN = 0.05f;
    private static final float ELBOW = 0.32f;
    // Cuánto sigue a la mirada: arriba/abajo (parte del cabeceo de la cabeza) y a los lados (parte del giro de la cabeza respecto al cuerpo)
    private static final float FOLLOW_PITCH = 0.35f;
    private static final float FOLLOW_YAW = 0.4f;
    // Agachado el torso se inclina: el brazo lo acompaña (como hace Minecraft con los brazos)
    private static final float CROUCH_PITCH = 0.32f;
    // El vaivén al andar y al correr (radianes a toda velocidad) y la respiración
    private static final float WALK_SWAY = 0.09f;
    private static final float RUN_SWAY = 0.14f;
    private static final float RUN_LOWER = 0.16f;
    private static final float BREATH = 0.025f;
    // El muelle que sigue a la postura: fuerza y freno (con estos, llega con un pequeño rebote y se asienta)
    private static final float SPRING = 0.34f;
    private static final float DAMPING = 0.56f;
    // Lo que tarda en alzarse (por tick, hacia 1) y en bajar al ceder (golpe con esa mano: más rápido)
    private static final float RAISE_SPEED = 0.2f;
    private static final float YIELD_SPEED = 0.45f;

    // Qué objetos son "de alumbrar" (se recalcula al cambiar la opción, y cada tanto por si cambian las etiquetas)
    private static final Map<Item, Boolean> LIGHTS = new IdentityHashMap<>();
    private static List<? extends String> lightsFrom;
    private static int lightsAge;

    private TorchLight() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Raise::new);
    }

    private static Raise of(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Raise raise ? raise : null;
    }

    // Cada tick (desde BodyTicker): a todos los jugadores que se ven
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (++lightsAge > 200) {
            lightsAge = 0;
            LIGHTS.clear();
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            Raise raise = of(player);
            if (raise != null) {
                raise.update();
            }
        }
    }

    // PARA OTROS MODS (Comfy's Combat, First Person...; por reflexión, nombre estable): cuánto está alzada ahora la antorcha de ese jugador
    // (0 = nada, 1 = del todo). Con más de 0, el brazo de la segunda mano está ocupado alumbrando
    public static float raised(AbstractClientPlayer player) {
        Raise raise = of(player);
        return raise == null ? 0.0f : raise.off.weight;
    }

    // Lo mismo, para la mano PRINCIPAL
    public static float raisedMain(AbstractClientPlayer player) {
        Raise raise = of(player);
        return raise == null ? 0.0f : raise.main.weight;
    }

    // PARA COMFY'S FIRST PERSON (por reflexión, nombre estable): lo mismo, suavizado entre ticks (para cada fotograma) y con la curva suave
    public static float raised(AbstractClientPlayer player, float tickDelta) {
        Raise raise = of(player);
        return raise == null ? 0.0f : raise.off.shown(tickDelta);
    }

    // Lo mismo, para la mano PRINCIPAL (también lo lee Comfy's Atmosphere, para poner la luz donde está la llama)
    public static float raisedMain(AbstractClientPlayer player, float tickDelta) {
        Raise raise = of(player);
        return raise == null ? 0.0f : raise.main.shown(tickDelta);
    }

    // PARA OTROS MODS: ¿lleva este jugador un objeto de alumbrar en la segunda mano (aunque ahora no lo alce, p. ej. nadando)?
    public static boolean holdsLight(AbstractClientPlayer player) {
        return isLight(player.getOffhandItem());
    }

    // Para las pruebas
    public static String debug(AbstractClientPlayer player) {
        Raise r = of(player);
        return r == null ? "-" : r.off.debug("alzada") + " | " + r.main.debug("principal");
    }

    // ¿Es un objeto de alumbrar (según la opción torchLightItems)?
    public static boolean isLight(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        List<? extends String> list = Config.TORCH_LIGHT_ITEMS.get();
        if (list != lightsFrom) {
            lightsFrom = list;
            LIGHTS.clear();
        }
        Item item = stack.getItem();
        Boolean known = LIGHTS.get(item);
        if (known == null) {
            known = matches(stack, list);
            LIGHTS.put(item, known);
        }
        return known;
    }

    // Las entradas: "ns:objeto", "#ns:etiqueta", "*final" (el id acaba así) y "!" delante para excluir (la exclusión manda)
    private static boolean matches(ItemStack stack, List<? extends String> list) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        boolean yes = false;
        for (String raw : list) {
            String entry = raw.trim();
            boolean exclude = entry.startsWith("!");
            if (exclude) {
                entry = entry.substring(1).trim();
            }
            if (entry.isEmpty() || !entryMatches(entry, stack, id)) {
                continue;
            }
            if (exclude) {
                return false;
            }
            yes = true;
        }
        return yes;
    }

    private static boolean entryMatches(String entry, ItemStack stack, ResourceLocation id) {
        if (entry.startsWith("*")) {
            return id.getPath().endsWith(entry.substring(1));
        }
        if (entry.startsWith("#")) {
            ResourceLocation tag = ResourceLocation.tryParse(entry.substring(1));
            return tag != null && stack.is(TagKey.create(Registries.ITEM, tag));
        }
        return id.toString().equals(entry);
    }

    // La capa: un brazo por mano, cada uno con su muelle
    private static final class Raise implements IAnimation {
        private final Arm off;
        private final Arm main;

        Raise(AbstractClientPlayer player) {
            off = new Arm(player, InteractionHand.OFF_HAND);
            main = new Arm(player, InteractionHand.MAIN_HAND);
        }

        void update() {
            off.update();
            main.update();
        }

        @Override
        public boolean isActive() {
            return off.isActive() || main.isActive();
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            return main.transform(modelName, type, tickDelta, off.transform(modelName, type, tickDelta, value0));
        }
    }

    private static final class Arm {
        private final AbstractClientPlayer player;
        private final InteractionHand hand;
        // Cuánto se ve (0 a 1) y su valor del tick anterior
        private float weight;
        private float weightO;
        // La postura que lleva el muelle: [0] pitch, [1] giro, [2] apertura, [3] codo; su velocidad y el valor del tick anterior
        private final float[] angle = new float[4];
        private final float[] angleO = new float[4];
        private final float[] speed = new float[4];
        // El brazo que lleva la luz en el último tick (por si cambia la mano principal)
        private boolean leftArm = true;
        private int age;

        Arm(AbstractClientPlayer player, InteractionHand hand) {
            this.player = player;
            this.hand = hand;
        }

        float shown(float tickDelta) {
            return Pose.smooth(Mth.lerp(tickDelta, weightO, weight));
        }

        String debug(String name) {
            return String.format("%s=%.2f pitch=%.2f giro=%.2f codo=%.2f", name, weight, angle[0], angle[1], angle[3]);
        }

        // ¿Lleva luz esta mano, y le toca alzarla? La principal, solo si no alumbra ya la segunda y cuando la mano ha salido del bolsillo
        private boolean holding() {
            if (!Config.TORCH_LIGHT.get() || !isLight(player.getItemInHand(hand))) {
                return false;
            }
            return hand == InteractionHand.OFF_HAND || !isLight(player.getOffhandItem()) && !EquipDraw.inPocket(player);
        }

        void update() {
            age++;
            weightO = weight;
            System.arraycopy(angle, 0, angleO, 0, 4);
            leftArm = (player.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.OFF_HAND);
            boolean swinging = player.swinging && player.swingingArm == hand;
            boolean want = holding() && fits() && !swinging;
            float target = want ? 1.0f : 0.0f;
            weight += (target - weight) * (want ? RAISE_SPEED : YIELD_SPEED);
            if (Math.abs(target - weight) < 0.005f) {
                weight = target;
            }
            if (weight <= 0.0f && !want) {
                // (sin mostrarse: la próxima vez sale desde el brazo bajado, para que se vea cómo lo alza)
                angle[0] = -0.35f;
                angle[1] = 0.0f;
                angle[2] = 0.0f;
                angle[3] = 0.25f;
                java.util.Arrays.fill(speed, 0.0f);
                System.arraycopy(angle, 0, angleO, 0, 4);
                return;
            }
            float[] goal = goal();
            for (int i = 0; i < 4; i++) {
                speed[i] = speed[i] * DAMPING + (goal[i] - angle[i]) * SPRING;
                angle[i] += speed[i];
            }
        }

        // ¿Tiene sentido alzarla ahora?
        private boolean fits() {
            if (!player.isAlive() || player.isSpectator() || player.isSleeping() || player.isPassenger() || player.isSwimming()
                    || player.isVisuallySwimming() || player.isVisuallyCrawling() || player.isFallFlying() || player.onClimbable()
                    || player.isAutoSpinAttack()) {
                return false;
            }
            // Tensando un arco, apuntando con el tridente o cargando la ballesta: las dos manos van al arma
            if (player.isUsingItem()) {
                UseAnim anim = player.getUseItem().getUseAnimation();
                if (anim == UseAnim.BOW || anim == UseAnim.SPEAR || anim == UseAnim.CROSSBOW || anim == UseAnim.BRUSH
                        || player.getUsedItemHand() == hand) {
                    return false;
                }
            }
            // Con la ballesta cargada Minecraft la sujeta con las dos manos
            ItemStack other = player.getItemInHand(hand == InteractionHand.OFF_HAND ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
            return !(other.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(other));
        }

        // La postura a la que va el muelle en este tick
        private float[] goal() {
            float look = Mth.clamp(player.getXRot() * Mth.DEG_TO_RAD, -1.2f, 1.1f);
            float headYaw = Mth.clamp(Mth.wrapDegrees(player.getYHeadRot() - player.yBodyRot) * Mth.DEG_TO_RAD, -1.0f, 1.0f);
            float pitch = ARM_PITCH + look * FOLLOW_PITCH;
            // Mirando arriba el codo se estira un poco (la luz sube); mirando abajo se dobla algo más (la antorcha no baja tanto)
            // (el antebrazo queda casi horizontal: así la antorcha va derecha y no se inclina hacia la cara)
            float elbow = Math.max(0.05f, ELBOW + Math.max(0.0f, look) * 0.25f - Math.max(0.0f, -look) * 0.25f);
            if (player.isCrouching()) {
                pitch += CROUCH_PITCH;
            }
            if (player.isSprinting()) {
                // Corriendo, la antorcha va algo más baja y pegada (pero sigue delante)
                pitch += RUN_LOWER;
                elbow += 0.2f;
            }
            float side = leftArm ? 1.0f : -1.0f;
            float yaw = side * ARM_INWARD + headYaw * FOLLOW_YAW;
            float open = -side * ARM_OPEN;
            return new float[] { pitch, yaw, open, elbow };
        }

        boolean isActive() {
            return weight > 0.0f || weightO > 0.0f;
        }

        // (si no toca nada devuelve el mismo value0: el retrato de Comfy's HUD lo usa para saber qué brazo alumbra)
        Vec3f transform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            if (!(leftArm ? "leftArm" : "rightArm").equals(modelName) || (type != TransformType.ROTATION && type != TransformType.BEND)) {
                return value0;
            }
            float w = shown(tickDelta);
            if (w <= 0.001f) {
                return value0;
            }
            float pitch = Mth.lerp(tickDelta, angleO[0], angle[0]);
            float yaw = Mth.lerp(tickDelta, angleO[1], angle[1]);
            float open = Mth.lerp(tickDelta, angleO[2], angle[2]);
            float elbow = Mth.lerp(tickDelta, angleO[3], angle[3]);
            // Lo que va por fotograma (más suave que por tick): el vaivén de los pasos y la respiración
            float walkPos = player.walkAnimation.position(tickDelta);
            float walkAmount = Math.min(1.0f, player.walkAnimation.speed(tickDelta));
            float sway = (player.isSprinting() ? RUN_SWAY : WALK_SWAY) * walkAmount;
            float t = age + tickDelta;
            pitch += Mth.sin(walkPos * 0.6662f) * sway + Mth.sin(t * 0.09f) * BREATH;
            // (al pisar, el codo se encoge un poco: la llama "rebota" con el paso)
            elbow += Math.abs(Mth.cos(walkPos * 0.6662f)) * sway * 0.6f;
            if (type == TransformType.BEND) {
                // (bendy-lib: los codos se doblan en negativo)
                return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), -elbow), 0.0f);
            }
            return new Vec3f(Mth.lerp(w, value0.getX(), pitch), Mth.lerp(w, value0.getY(), yaw), Mth.lerp(w, value0.getZ(), open));
        }
    }
}
