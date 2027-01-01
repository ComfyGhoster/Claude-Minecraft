package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// TENSAR EL ARCO CON LAS DOS MANOS. Las manos se juntan delante, el arco pasa a la mano contraria a la principal, ese brazo lo sostiene hacia
// donde se mira y la mano principal coge la cuerda y la trae hasta la mejilla, según lo tensado que está DE VERDAD. El cuerpo se pone de
// perfil, el codo de la cuerda queda atrás y doblado, y con el arco a tope hay un temblor leve. Al soltar, la mano de la cuerda sale hacia
// atrás, vuelve al arco y todo regresa a la postura que hubiera. Solo se ve: ni el daño ni los tiempos cambian.
//  - El arco en la mano secundaria ya está en su sitio: la principal guarda lo que lleve y tira de la cuerda. Los zurdos, en espejo
//  - El cambio de mano no se nota: antes de cambiar, el arco ya está colocado donde va a estar (ver BowAim.hold), lo lleve la mano que lo lleve
//  - Dos capas con el mismo estado: la de TERCERA PERSONA (4420: justo encima del muelle, que la haría llegar tarde y torcería la flecha) y la de
//    PRIMERA PERSONA (5060: encima de la de Comfy's First Person o la de Comfy's Core, así se ve igual con los dos), con su propio encuadre
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class BowDraw {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "bow_draw");
    private static final ResourceLocation EYES_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "bow_draw_eyes");
    private static final int LAYER_PRIORITY = 4420;
    private static final int EYES_PRIORITY = 5060;
    // La capa de golpes de Comfy's Combat (la voltereta del disparo en el aire va ahí): si suena, el arco se aparta
    private static final ResourceLocation COMBAT_STRIKES = ResourceLocation.fromNamespaceAndPath("comfyscombat", "fists");

    // ---- La postura (píxeles del modelo, desde el cuello, para un diestro: x- = el lado de la cuerda)
    // El puño de la cuerda, sin tensar y a tope: junto a la mejilla
    private static final Vector3f STRING_START = new Vector3f(-5.0f, 1.6f, -6.4f);
    private static final Vector3f STRING_FULL = new Vector3f(-5.7f, 0.2f, -1.4f);
    // Hacia dónde queda el hombro del arco (radianes desde el frente de la mirada: 90 grados sería de perfil del todo)
    private static final float PROFILE_START = 0.65f;
    private static final float PROFILE_FULL = 1.12f;
    // Lo que gira el cuerpo entero (con los pies) quieto y andando; el resto lo pone el tronco
    private static final float TURN_STILL = 0.75f;
    private static final float TURN_WALK = 0.3f;
    private static final float MAX_TWIST = 0.75f;
    // Al entrar y al salir, el arco pasa apuntando así de bajo (radianes por debajo de la línea de mira)
    private static final float LOW_ENTRY = 0.9f;
    // Con las dos manos juntas en la empuñadura (al pasar el arco de una a otra), lo que queda la de la cuerda por detrás (píxeles)
    private static final float HANDS_TOGETHER = 1.6f;

    // ---- La de primera persona (desde los ojos)
    private static final float EYES = -3.64f;
    // (recogida hacia el cuerpo: más adelante, los antebrazos cruzaban media pantalla. A tope, el puño de la cuerda queda en el borde)
    private static final Vector3f EYES_STRING_START = new Vector3f(-6.0f, 3.0f, -14.0f);
    private static final Vector3f EYES_STRING_FULL = new Vector3f(-8.0f, 4.0f, -8.0f);
    // Los hombros, detrás de la vista
    private static final Vector3f EYES_BOW_SHOULDER = new Vector3f(5.0f, 11.0f, -2.0f);
    private static final Vector3f EYES_STRING_SHOULDER = new Vector3f(10.0f, 9.0f, 5.0f);
    // Las puntas del arco vienen hacia los ojos, y la perspectiva las abre hacia fuera: a plomo se vería tumbado. Se inclina esto al revés
    private static final float EYES_CANT_START = 0.07f;
    private static final float EYES_CANT_FULL = 0.15f;

    private static final int RELEASE_BACK = 3;
    private static final int RELEASE_RETURN = 8;

    private static final FirstPersonConfiguration BOTH_HANDS = new FirstPersonConfiguration(true, true, true, true);

    private BowDraw() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, player -> new Layer(new State(player), player, false));
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(EYES_ID, EYES_PRIORITY, player -> new Layer(null, player, true));
    }

    // El estado vive en la capa de tercera persona (un mapa con el jugador de clave falla: su hashCode cambia al recibir su número)
    @Nullable
    private static State state(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer layer ? layer.state : null;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        boolean enabled = Config.BOW_DRAW.get();
        for (AbstractClientPlayer player : mc.level.players()) {
            State state = state(player);
            if (state != null) {
                state.tick(enabled);
            }
        }
    }

    // Cuánto se ve la postura del arco en este jugador (0 a 1)
    public static float weight(AbstractClientPlayer player, float partial) {
        State state = state(player);
        return state == null ? 0.0f : state.weight(partial);
    }

    // LO QUE SE DIBUJA EN CADA MANO (ItemInHandLayerMixin): mientras el arco está en la mano contraria, sale en esa y no en la suya
    public static ItemStack shown(LivingEntity entity, ItemStack stack, HumanoidArm arm) {
        if (!(entity instanceof AbstractClientPlayer player)) {
            return stack;
        }
        State state = state(player);
        if (state == null || !state.swapped) {
            return stack;
        }
        return arm == player.getMainArm() ? ItemStack.EMPTY : player.getMainHandItem();
    }

    private static boolean isBow(ItemStack stack) {
        return !stack.isEmpty() && stack.getUseAnimation() == UseAnim.BOW;
    }

    // ¿Está el cuerpo de pie (o sentado)? Tumbado, nadando o planeando, el arco va como siempre
    private static boolean upright(AbstractClientPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isSleeping() && !player.isVisuallySwimming() && !player.isVisuallyCrawling()
                && !player.isFallFlying() && !player.isAutoSpinAttack();
    }

    private static final class State {
        final AbstractClientPlayer player;
        private float weight;
        private float weightO;
        // Lo tensado que está (0 a 1), y lo que se aparta la mano de la cuerda de la empuñadura (0 = cuerda en reposo, 1 = donde manda "pull")
        private float pull;
        private float pullO;
        private float held;
        private float heldO;
        // La mano de la cuerda, disparada hacia atrás al soltar
        private float recoil;
        private float recoilO;
        // Quieto (los pies también de perfil)
        private float still;
        private float stillO;
        // En pleno dash o esquive de Comfy's Movements: la postura se aparta (1) para que se vea, sin dejar de tensar
        private float aside;
        private float asideO;
        // Ticks desde que soltó (-1 = tensando) y ticks con el arco a tope
        private int released = -1;
        private int full;
        private boolean mainHand;
        // El arco (en la mano principal) se dibuja en la otra
        boolean swapped;

        State(AbstractClientPlayer player) {
            this.player = player;
        }

        float weight(float partial) {
            return smooth(Mth.lerp(partial, weightO, weight)) * (1.0f - smooth(aside(partial)));
        }

        float aside(float partial) {
            return Mth.lerp(partial, asideO, aside);
        }

        // El lado de la mano del arco: +1 el izquierdo (diestros)
        float bowSide() {
            return player.getMainArm() == HumanoidArm.RIGHT ? 1.0f : -1.0f;
        }

        ItemStack bow() {
            return mainHand ? player.getMainHandItem() : player.getOffhandItem();
        }

        void tick(boolean enabled) {
            weightO = weight;
            pullO = pull;
            heldO = held;
            recoilO = recoil;
            stillO = still;
            asideO = aside;
            // (se aparta en el acto, que un esquive dura poco, y vuelve sin prisa)
            boolean dashing = MovementsBridge.isDashing(player);
            aside = Mth.approach(aside, dashing ? 1.0f : 0.0f, dashing ? 0.5f : 0.2f);
            boolean can = enabled && upright(player);
            boolean drawing = can && player.isUsingItem() && isBow(player.getUseItem());
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            boolean stands = player.onGround() && !player.isPassenger() && !player.isCrouching() && dx * dx + dz * dz < 0.0004;
            still = Mth.approach(still, stands ? 1.0f : 0.0f, stands ? 0.15f : 0.25f);
            if (drawing) {
                boolean main = player.getUsedItemHand() == InteractionHand.MAIN_HAND;
                if (weight > 0.0f && main != mainHand) {
                    swapped = false;
                }
                mainHand = main;
                if (released >= 0 || weight <= 0.0f) {
                    full = 0;
                }
                released = -1;
                weight = Math.min(1.0f, weight + 0.25f);
                recoil = Mth.approach(recoil, 0.0f, 0.5f);
                pull = Mth.clamp(player.getTicksUsingItem() / 20.0f, 0.0f, 1.0f);
                // (con el arco en la principal, primero lo pone en la otra mano y luego coge la cuerda)
                if (!mainHand || weightO >= 1.0f) {
                    held = Math.min(1.0f, held + 0.34f);
                }
                full = pull >= 1.0f ? full + 1 : 0;
                if (mainHand && weightO >= 1.0f) {
                    swapped = true;
                }
                return;
            }
            full = 0;
            if (weight <= 0.0f) {
                swapped = false;
                released = -1;
                pull = held = recoil = 0.0f;
                return;
            }
            boolean busy = PlayerAnimationAccess.getPlayerAssociatedData(player).get(COMBAT_STRIKES) instanceof IAnimation strikes && strikes.isActive();
            if (!can || busy || player.swinging || !isBow(bow())) {
                swapped = false;
                weight = Math.max(0.0f, weight - 0.34f);
                held = Mth.approach(held, 0.0f, 0.34f);
                return;
            }
            released++;
            // (un toque que ni llegó a coger la cuerda: solo se deshace)
            if (weight < 1.0f && !swapped) {
                released = RELEASE_RETURN + 1;
            }
            if (released < RELEASE_BACK) {
                recoil = Math.min(1.0f, recoil + 0.6f) * (pull > 0.1f ? 1.0f : 0.0f);
            } else {
                recoil = Mth.approach(recoil, 0.0f, 0.3f);
                held = Mth.approach(held, 0.0f, 0.28f);
            }
            if (released > RELEASE_RETURN) {
                held = 0.0f;
                recoil = 0.0f;
                // (las dos manos ya están en el arco: vuelve a la suya, y desde el tick siguiente se deshace la postura)
                if (swapped) {
                    swapped = false;
                } else {
                    weight = Math.max(0.0f, weight - 0.17f);
                }
            }
        }
    }

    private static float smooth(float x) {
        return x * x * (3.0f - 2.0f * x);
    }

    // Una parte ya resuelta: posición, giro y doblez (o el objeto: desplazamiento y giro)
    private static final class Part {
        final Vector3f position = new Vector3f();
        final Quaternionf turn = new Quaternionf();
        float bend;
        // Mientras entra o sale la postura: cómo venía de las capas de abajo y cómo queda en este fotograma (ver Layer.enter)
        final Vector3f basePosition = new Vector3f();
        final Quaternionf baseTurn = new Quaternionf();
        float baseBend;
        boolean baseKnown;
        final Quaternionf nowTurn = new Quaternionf();
        float nowBend;
        boolean entering;
    }

    private static final class Layer implements IAnimation {
        // (la de primera persona lo pide a la otra la primera vez)
        private State state;
        private final AbstractClientPlayer player;
        private final boolean eyes;
        // De este dibujado
        private float w;
        private boolean fresh;
        private boolean solved;
        private float bodyTurn;
        private float twist;
        private float yaw;
        private float pitch;
        private float legs;
        private final Vector3f neck = new Vector3f();
        private final Part bowArm = new Part();
        private final Part stringArm = new Part();
        // El arco, y en qué brazo va
        private final Part bow = new Part();
        private boolean bowOnLeft;
        // Lo que viene de las capas de abajo para cada brazo de este dibujado (el hombro y el codo mezclados hacen falta para el arco)
        private float bowScale = 0.9f;
        private ItemTransform display;
        private BowShape shape = BowShape.VANILLA;
        private Quaternionf look = new Quaternionf();
        private boolean frozen;

        Layer(@Nullable State state, AbstractClientPlayer player, boolean eyes) {
            this.state = state;
            this.player = player;
            this.eyes = eyes;
        }

        private boolean ready() {
            if (state == null) {
                state = state(player);
            }
            return state != null;
        }

        @Override
        public boolean isActive() {
            if (!ready() || state.weight <= 0.0f && state.weightO <= 0.0f) {
                return false;
            }
            return !eyes || (player == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()
                    && !player.isScoping());
        }

        @Override
        public @NotNull FirstPersonMode getFirstPersonMode(float tickDelta) {
            return eyes ? FirstPersonMode.THIRD_PERSON_MODEL : FirstPersonMode.NONE;
        }

        @Override
        public @NotNull FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
            return BOTH_HANDS;
        }

        @Override
        public void setupAnim(float tickDelta) {
            fresh = true;
            solved = false;
            // (Player Animator prepara también las capas apagadas, y a un jugador recién llegado se le puede dibujar antes de su primer tick)
            w = ready() ? state.weight(tickDelta) : 0.0f;
            bowArm.entering = stringArm.entering = bow.entering = false;
            // Al empezar a tensar se parte de la pose que hubiera en ESE momento: si a la vez salta, los brazos ya no suben con el salto
            // (volviendo de un dash no: la pose de abajo sigue moviéndose)
            frozen = w > 0.0f && state.released < 0 && state.aside(tickDelta) <= 0.0f && (frozen || !bowArm.baseKnown);
            if (w <= 0.0f) {
                bowArm.baseKnown = stringArm.baseKnown = bow.baseKnown = false;
                return;
            }
            neck.set(0.0f);
            // Hacia dónde mira la cabeza respecto al cuerpo, como lo dibuja Minecraft (LivingEntityRenderer)
            float body = Mth.rotLerp(tickDelta, player.yBodyRotO, player.yBodyRot);
            float head = Mth.rotLerp(tickDelta, player.yHeadRotO, player.yHeadRot);
            float diff = Mth.wrapDegrees(head - body);
            if (player.isPassenger() && player.getVehicle() instanceof LivingEntity mount && player.getVehicle().shouldRiderSit()) {
                float f = Mth.clamp(Mth.wrapDegrees(head - Mth.rotLerp(tickDelta, mount.yBodyRotO, mount.yBodyRot)), -85.0f, 85.0f);
                diff = f * f > 2500.0f ? f * 0.8f : f;
            }
            float look = diff * Mth.DEG_TO_RAD;
            pitch = Mth.clamp(Mth.lerp(tickDelta, player.xRotO, player.getXRot()) * Mth.DEG_TO_RAD, -1.5f, 1.5f);
            float side = state.bowSide();
            float still = smooth(Mth.lerp(tickDelta, state.stillO, state.still));
            legs = still;
            float drawn = smooth(Mth.lerp(tickDelta, state.pullO, state.pull));
            // El cuerpo entero se gira para que el hombro del arco quede delante (sentado en una montura, no)
            bodyTurn = player.isPassenger() ? 0.0f : look + side * Mth.lerp(still, TURN_WALK, TURN_STILL);
            yaw = look - bodyTurn;
            twist = Mth.clamp(yaw + side * Mth.lerp(drawn, PROFILE_START, PROFILE_FULL), -MAX_TWIST, MAX_TWIST);
            if (eyes) {
                // (el cuerpo va con la vista)
                bodyTurn = look;
                yaw = 0.0f;
                twist = 0.0f;
            }
        }

        private void solve(float tickDelta, @Nullable Vec3f shoulder) {
            fresh = false;
            solved = true;
            float side = state.bowSide();
            float pull = Mth.lerp(tickDelta, state.pullO, state.pull);
            float held = smooth(Mth.lerp(tickDelta, state.heldO, state.held));
            float recoil = Mth.lerp(tickDelta, state.recoilO, state.recoil);
            ItemStack stack = state.bow();
            boolean mainLeft = player.getMainArm() == HumanoidArm.LEFT;
            // (el arco en la principal, antes de pasar a la otra mano, lo lleva el brazo de la cuerda)
            bowOnLeft = state.mainHand && !state.swapped ? mainLeft : !mainLeft;
            display = Minecraft.getInstance().getItemRenderer().getModel(stack, player.level(), player, 0).getTransforms()
                    .getTransform(bowOnLeft ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
            shape = BowShape.of(stack);
            bowScale = display.scale.x() * shape.size;
            look = BowAim.look(yaw, pitch);

            // ---- Dónde va cada puño
            float drawn = smooth(pull);
            Vector3f anchor = new Vector3f(eyes ? EYES_STRING_START : STRING_START).lerp(eyes ? EYES_STRING_FULL : STRING_FULL, drawn);
            anchor.x *= side;
            // Con el arco a tope, el pulso tiembla un poco
            float strain = Mth.clamp((state.full + tickDelta - 6.0f) / 30.0f, 0.0f, 1.0f) * (state.released < 0 ? 1.0f : 0.0f);
            float time = player.tickCount + tickDelta;
            anchor.x += strain * 0.09f * Mth.sin(time * 1.9f);
            anchor.y += strain * 0.12f * Mth.sin(time * 2.3f + 1.0f);
            Vector3f forward = new Vector3f(0.0f, 0.0f, -1.0f);
            Vector3f grip = new Vector3f(anchor).add(0.0f, 0.0f, -BowAim.stringGap(pull, bowScale));
            // (al soltar, el arco cabecea un poco)
            grip.y += recoil * 0.5f;
            float gap = Mth.lerp(held, state.mainHand ? HANDS_TOGETHER : BowAim.restGap(bowScale), BowAim.stringGap(pull, bowScale));
            Vector3f string = new Vector3f(grip).sub(new Vector3f(forward).mul(gap));
            // (montado, el tronco no llega a ponerse de perfil: hacia atrás chocaría con su propio hombro, así que sale hacia fuera)
            boolean seated = player.isPassenger() && !eyes;
            string.add(-side * (seated ? 4.5f : 1.2f) * recoil, (seated ? -0.4f : 0.6f) * recoil, (seated ? 0.8f : 3.2f) * recoil);
            Vector3f pivot = eyes ? new Vector3f(0.0f, EYES, 0.0f) : neck;
            look.transform(grip).add(pivot);
            look.transform(string).add(pivot);

            // ---- Los hombros, con el tronco girado
            Vector3f bowShoulder;
            Vector3f stringShoulder;
            if (eyes) {
                bowShoulder = look.transform(new Vector3f(EYES_BOW_SHOULDER).mul(side, 1.0f, 1.0f)).add(pivot);
                stringShoulder = look.transform(new Vector3f(EYES_STRING_SHOULDER).mul(-side, 1.0f, 1.0f)).add(pivot);
            } else {
                float y = shoulder == null ? 2.0f : shoulder.getY();
                float z = shoulder == null ? 0.0f : shoulder.getZ();
                Quaternionf turn = new Quaternionf().rotationY(twist);
                bowShoulder = turn.transform(new Vector3f(side * 5.0f, y, z));
                stringShoulder = turn.transform(new Vector3f(-side * 5.0f, y, z));
                // (apuntando arriba, el hombro del arco sube; abajo, baja)
                bowShoulder.y += Mth.sin(pitch) * 1.2f;
            }
            float shift = eyes ? 12.0f : 4.0f;
            // El codo del arco, abajo y hacia fuera; el de la cuerda, atrás y a la altura del hombro
            Vector3f bowPole = new Vector3f(side * 0.5f, 1.0f, 0.3f);
            Vector3f stringPole = eyes ? new Vector3f(-side * 0.8f, 0.7f, 0.6f) : look.transform(new Vector3f(-side * 0.55f, -0.05f, 1.0f));
            put(bowArm, bowShoulder, BowAim.reach(side, bowShoulder, grip, bowPole, shift));
            put(stringArm, stringShoulder, BowAim.reach(-side, stringShoulder, string, stringPole, shift));

            // ---- El arco, en la mano que lo lleva
            Part carrier = bowOnLeft == side > 0.0f ? bowArm : stringArm;
            BowAim.Item item = BowAim.hold(bowOnLeft, carrier.position, carrier.turn, carrier.bend, grip, look, eyes ? side * Mth.lerp(drawn, EYES_CANT_START, EYES_CANT_FULL) : 0.0f, display, shape);
            bow.position.set(item.offset);
            bow.turn.set(item.turn);
        }

        private static void put(Part part, Vector3f shoulder, BowAim.Arm arm) {
            part.position.set(shoulder).add(arm.shift);
            part.turn.set(arm.turn);
            part.bend = arm.bend;
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (w <= 0.0f || eyes != FirstPersonMode.isFirstPersonPass()) {
                return value0;
            }
            switch (modelName) {
                case "body" -> {
                    if (type == TransformType.ROTATION) {
                        // (el cuerpo entero gira al revés que las piezas del modelo)
                        return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), angle(value0.getY(), -bodyTurn), Mth.lerp(w, value0.getZ(), 0.0f));
                    }
                }
                case "head" -> {
                    if (type == TransformType.POSITION && fresh) {
                        neck.set(value0.getX(), value0.getY(), value0.getZ());
                    } else if (type == TransformType.ROTATION && !eyes) {
                        return new Vec3f(Mth.lerp(w, value0.getX(), pitch), angle(value0.getY(), yaw),
                                Mth.lerp(w, value0.getZ(), -state.bowSide() * 0.07f));
                    }
                }
                case "torso" -> {
                    if (type == TransformType.ROTATION && !eyes) {
                        return new Vec3f(value0.getX(), angle(value0.getY(), twist), Mth.lerp(w, value0.getZ(), 0.0f));
                    }
                }
                case "leftArm", "rightArm" -> {
                    if (type == TransformType.POSITION && fresh) {
                        solve(tickDelta, value0);
                    }
                    if (solved) {
                        return limb(modelName.equals("leftArm") == state.bowSide() > 0.0f ? bowArm : stringArm, type, value0);
                    }
                }
                case "leftItem", "rightItem" -> {
                    return item(modelName.equals("leftItem"), type, value0);
                }
                case "leftLeg", "rightLeg" -> {
                    return leg(modelName.equals("leftLeg"), type, value0);
                }
                default -> {
                }
            }
            return value0;
        }

        // ENTRANDO Y SALIENDO: el puño va en línea recta (por delante del cuerpo) de donde estaba a su sitio, con el codo doblándose lo justo. Mezclando
        // solo los giros, si el brazo venía alzado (en pleno salto) el arco pasaba por encima de la cabeza
        private void enter(Part part, Vec3f value0) {
            if (!frozen || !part.baseKnown) {
                part.baseTurn.set(BowAim.fromAngles(value0.getX(), value0.getY(), value0.getZ()));
            }
            part.entering = !eyes && w < 1.0f && part.baseKnown;
            if (!part.entering) {
                return;
            }
            float side = part == bowArm ? state.bowSide() : -state.bowSide();
            Vector3f from = BowAim.fist(side, part.basePosition, part.baseTurn, part.baseBend);
            Vector3f to = BowAim.fist(side, part.position, part.turn, part.bend);
            // (un brazo alzado por el salto baja enseguida a la línea de mira, y desde ahí va recto)
            from.y = Mth.lerp(quick(), from.y, Math.max(from.y, to.y + 1.0f));
            Vector3f fist = from.lerp(to, w).add(0.0f, 0.0f, -8.0f * w * (1.0f - w));
            Vector3f pole = part.baseTurn.transform(new Vector3f(0.0f, 0.0f, 1.0f)).lerp(part.turn.transform(new Vector3f(0.0f, 0.0f, 1.0f)), w);
            BowAim.Arm arm = BowAim.reach(side, new Vector3f(part.basePosition).lerp(part.position, w), fist, pole, 0.0f);
            part.nowTurn.set(arm.turn);
            part.nowBend = arm.bend;
        }

        // El arco, mientras tanto, gira por ABAJO hasta la línea de mira (nunca por encima de la cabeza), sin soltarse del puño.
        // Ojo: Player Animator pide el giro de un objeto ANTES que su sitio (al revés que en los brazos), así que se resuelve al pedir el giro
        private void enterBow(Vec3f value0) {
            Part carrier = bowOnLeft == state.bowSide() > 0.0f ? bowArm : stringArm;
            if (!frozen || !bow.baseKnown) {
                bow.baseTurn.set(BowAim.fromAngles(value0.getX(), value0.getY(), value0.getZ()));
                bow.baseKnown = true;
            }
            bow.entering = carrier.entering;
            if (!bow.entering) {
                return;
            }
            Quaternionf from = BowAim.carried(bowOnLeft, carrier.baseTurn, carrier.baseBend, bow.baseTurn, display);
            Quaternionf to = BowAim.carried(bowOnLeft, carrier.turn, carrier.bend, bow.turn, display);
            Quaternionf low = new Quaternionf(look).rotateX(LOW_ENTRY).mul(new Quaternionf(look).conjugate()).mul(to);
            Quaternionf now = BowAim.notAbove(BowAim.through(from, low, to, w), to, look.transform(new Vector3f(0.0f, 0.0f, -1.0f)), quick());
            bow.nowTurn.set(BowAim.inHand(bowOnLeft, carrier.nowTurn, carrier.nowBend, now, display));
        }

        // Dónde queda para que la empuñadura siga en el puño
        private Vec3f enterBowAt(Vec3f value0) {
            Vector3f grip = shape.gripInHand(bowOnLeft, display);
            Vector3f held = bow.baseTurn.transform(new Vector3f(grip)).add(value0.getX(), value0.getY(), value0.getZ());
            held.lerp(bow.turn.transform(new Vector3f(grip)).add(bow.position), w).sub(bow.nowTurn.transform(grip));
            return new Vec3f(held.x, held.y, held.z);
        }

        // Lo que corrige la entrada en cuanto empieza (entera con algo más de un tick)
        private float quick() {
            return smooth(Mth.clamp(w / 0.2f, 0.0f, 1.0f));
        }

        private Vec3f limb(Part part, TransformType type, Vec3f value0) {
            switch (type) {
                case POSITION -> {
                    if (!frozen || !part.baseKnown) {
                        part.basePosition.set(value0.getX(), value0.getY(), value0.getZ());
                    }
                    return new Vec3f(Mth.lerp(w, value0.getX(), part.position.x), Mth.lerp(w, value0.getY(), part.position.y),
                            Mth.lerp(w, value0.getZ(), part.position.z));
                }
                case ROTATION -> {
                    enter(part, value0);
                    if (part.entering) {
                        Vector3f a = BowAim.angles(part.nowTurn);
                        return new Vec3f(a.x, a.y, a.z);
                    }
                    return turned(value0, part.turn);
                }
                case BEND -> {
                    // (el codo se pide después que el giro: para el giro vale el del fotograma anterior)
                    if (!frozen || !part.baseKnown) {
                        part.baseBend = value0.getY();
                        part.baseKnown = true;
                    }
                    return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), part.entering ? part.nowBend : Mth.lerp(w, value0.getY(), part.bend), value0.getZ());
                }
                default -> {
                    // (el tamaño: Comfy's First Person cambia el de los brazos)
                    return toOne(value0, w);
                }
            }
        }

        private Vec3f item(boolean left, TransformType type, Vec3f value0) {
            if (!solved) {
                return value0;
            }
            if (left != bowOnLeft) {
                // Lo que lleve la otra mano se guarda mientras coge la cuerda o el arco
                if (type == TransformType.SCALE) {
                    float k = Math.max(0.001f, 1.0f - w * 1.4f);
                    return new Vec3f(value0.getX() * k, value0.getY() * k, value0.getZ() * k);
                }
                return value0;
            }
            if (type == TransformType.ROTATION) {
                enterBow(value0);
            }
            if (bow.entering && type == TransformType.ROTATION) {
                Vector3f a = BowAim.angles(bow.nowTurn);
                return new Vec3f(a.x, a.y, a.z);
            }
            if (bow.entering && type == TransformType.POSITION) {
                return enterBowAt(value0);
            }
            return switch (type) {
                case POSITION -> new Vec3f(Mth.lerp(w, value0.getX(), bow.position.x), Mth.lerp(w, value0.getY(), bow.position.y),
                        Mth.lerp(w, value0.getZ(), bow.position.z));
                case ROTATION -> turned(value0, bow.turn);
                case SCALE -> toOne(value0, w);
                default -> value0;
            };
        }

        // Quieto, los pies se abren en la línea del disparo: el del arco delante, el otro detrás
        private Vec3f leg(boolean left, TransformType type, Vec3f value0) {
            float k = eyes ? 0.0f : w * legs;
            if (k <= 0.0f) {
                return value0;
            }
            float side = left ? 1.0f : -1.0f;
            boolean front = side == state.bowSide();
            if (type == TransformType.ROTATION) {
                return new Vec3f(Mth.lerp(k, value0.getX(), front ? -0.2f : 0.2f), Mth.lerp(k, value0.getY(), front ? -side * 0.2f : side * -0.1f),
                        Mth.lerp(k, value0.getZ(), -side * 0.13f));
            }
            if (type == TransformType.BEND) {
                return new Vec3f(value0.getX(), Mth.lerp(k, value0.getY(), front ? 0.12f : 0.16f), value0.getZ());
            }
            return value0;
        }

        private Vec3f turned(Vec3f from, Quaternionf to) {
            if (w >= 1.0f) {
                Vector3f a = BowAim.angles(to);
                return new Vec3f(a.x, a.y, a.z);
            }
            Vector3f a = BowAim.angles(BowAim.fromAngles(from.getX(), from.getY(), from.getZ()).slerp(to, w));
            return new Vec3f(a.x, a.y, a.z);
        }

        private float angle(float from, float to) {
            return from + Mth.wrapDegrees((to - from) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * w;
        }

        private static Vec3f toOne(Vec3f value0, float w) {
            return new Vec3f(Mth.lerp(w, value0.getX(), 1.0f), Mth.lerp(w, value0.getY(), 1.0f), Mth.lerp(w, value0.getZ(), 1.0f));
        }
    }
}
