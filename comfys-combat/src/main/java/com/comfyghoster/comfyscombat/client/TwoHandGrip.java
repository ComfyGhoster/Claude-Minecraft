package com.comfyghoster.comfyscombat.client;

import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.AnimationStack;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// LAS DOS MANOS EN EL MANGO mientras se USA una herramienta de dos manos (hacha, pico, pala, azada): picando, cavando, golpeando al aire y
// en los combos (los del HACHA no: como arma va a UNA mano, igual que la espada; a dos solo al talar o picar). Las animaciones mueven el otro brazo "más o menos" cerca del mango, pero el mango va donde lo lleve la mano principal en
// cada fotograma (y en cada golpe es distinto): así la otra mano se quedaba en el aire. Esta capa va ENCIMA de todas (también de la de
// primera persona) y, cada fotograma:
// 1) lee dónde acaba de verdad la mano principal y hacia dónde apunta la herramienta (el resultado de todas las capas de animación)
// 2) calcula el punto del mango donde va la otra mano (un poco más abajo que la principal, hacia el extremo del mango)
// 3) dobla el codo lo justo para que la mano llegue (IK de dos huesos: hombro y codo, con el doblez de bendy-lib) y orienta el brazo hacia ese
//    punto con el codo hacia fuera y abajo
// Solo con la otra mano VACÍA (con escudo, antorcha o lo que sea en ella, se usa a una mano). Zurdos: en espejo. La postura de reposo con la
// herramienta (SwordStance) no se toca: solo mientras se usa
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class TwoHandGrip {
    public static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "two_hand_grip");
    // Encima de todo lo que mueve los brazos (golpes 1100, primera persona 5000) y debajo de la respiración (5100), que solo los mece un poco
    private static final int LAYER_PRIORITY = 5050;
    // Ticks de la entrada y de la salida del agarre
    private static final float BLEND_TICKS = 3.0f;
    // A cuántos píxeles de la mano principal, mango abajo, va la otra mano
    static final float GRIP_GAP = 4.0f;
    // Hasta dónde puede bajar o subir la mano por el mango si a GRIP_GAP no llega, y cuánto puede adelantar el hombro (como al estirarse
    // de verdad: el hombro rota hacia delante) para el resto
    private static final float GRIP_GAP_MIN = 1.5f;
    private static final float GRIP_GAP_MAX = 5.5f;
    private static final float SHOULDER_REACH = 3.0f;

    // Mientras se pregunta a las capas por la mano principal, esta capa no hace nada (si no, se preguntaría a sí misma)
    private static boolean computing;

    private TwoHandGrip() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Layer::new);
    }

    private static Layer layerOf(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer layer ? layer : null;
    }

    // (pruebas) El peso del agarre ahora (0 = suelto, 1 = las dos manos en el mango) y lo lejos que quedó la mano del mango (px)
    static String debug(AbstractClientPlayer player) {
        Layer layer = layerOf(player);
        return layer == null ? "sin capa" : String.format("agarre=%.2f 1p=%.2f error=%.2fpx codo=%.0f", layer.weight, layer.weightFp,
                layer.lastError, Math.toDegrees(layer.bend));
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            Layer layer = layerOf(player);
            if (layer != null) {
                layer.update();
            }
        }
    }

    // ¿Puede agarrar con las dos manos? (herramienta de dos manos y la otra mano libre y sin usar)
    private static boolean canGrip(AbstractClientPlayer player) {
        ToolKind kind = ToolKind.of(player.getMainHandItem());
        boolean shaft = kind != null && kind.twoHanded || com.comfyghoster.comfyscombat.Weapons.isTridentWeapon(player.getMainHandItem());
        return Config.TWO_HAND_GRIP.get() && shaft && player.getOffhandItem().isEmpty() && !player.isUsingItem()
                // (gateando, la otra mano está apoyada en el suelo)
                && !player.isSleeping() && !player.isSwimming() && !player.isVisuallyCrawling();
    }

    // ¿Usa ahora una herramienta de dos manos con la otra mano libre? (0 a 1: picando, el peso de la animación de picar)
    private static float wanted(AbstractClientPlayer player) {
        if (!canGrip(player)) {
            return 0.0f;
        }
        // El tridente: en la guardia, el parry, los giros, la ola y la postura de pelea (TideAnimations ya pone las dos manos; aquí se ajustan al asta)
        if (com.comfyghoster.comfyscombat.Weapons.isTridentWeapon(player.getMainHandItem()) && FistAnimator.strikeOf(player) == null) {
            return !HungerHand.occupied(player) && (FistAnimator.isGuarding(player) || SpinAnimator.isAnimating(player) || SwordStance.tridentReady(player)
                    // (y saltando con él: la pértiga y el tajo del doble salto de Comfy's Movements)
                    || MovementsCompat.tridentJump(player, false) != null) ? 1.0f : 0.0f;
        }
        Strike strike = FistAnimator.strikeOf(player);
        if (strike == Strike.TIDE_SLIDE) {
            // (a media patada suelta una mano: la lleva su animación)
            return 0.0f;
        }
        if (strike != null) {
            // (con hambre, a una mano: la otra no suelta la tripa)
            return strike.twoHanded() && !HungerHand.occupied(player) ? 1.0f : 0.0f;
        }
        return ToolSwing.twoHandWeight(player, 1.0f) > 0.05f ? 1.0f : 0.0f;
    }

    private static final class Layer implements IAnimation {
        private final AbstractClientPlayer player;
        private float weight;
        private float weightO;
        // (en primera persona, aparte: en los combos de hacha y mazo no se agarra; ver update)
        private float weightFp;
        private float weightFpO;
        // ---- Lo de este fotograma (se calcula una vez, al pedir el giro del brazo, y vale para su doblez)
        private float frameDelta = Float.NaN;
        private int frameTick = Integer.MIN_VALUE;
        private boolean frameFirstPerson;
        private boolean solved;
        private final Vec3f[] mainSeen = new Vec3f[3];
        private float mainSeenDelta = Float.NaN;
        private int mainSeenTick = Integer.MIN_VALUE;
        private boolean mainSeenFirstPerson;
        private Vec3f otherPos = new Vec3f(5.0f, 2.0f, 0.0f);
        private Vec3f rotation = Vec3f.ZERO;
        private Vec3f shoulderShift = Vec3f.ZERO;
        private float bend;
        private float lastError;

        // El tridente visto desde los ojos (va por encima de todo lo demás)
        private final TideFirstPerson tide;
        // (y apuntando con él: TridentAim)
        private float aim;
        private float aimO;

        Layer(AbstractClientPlayer player) {
            this.player = player;
            this.tide = new TideFirstPerson(player);
        }

        void update() {
            tide.update();
            aimO = aim;
            aim = Mth.clamp(aim + (TridentAim.isAiming(player) ? 0.25f : -0.25f), 0.0f, 1.0f);
            weightO = weight;
            float target = wanted(player);
            weight = target > weight ? Math.min(target, weight + 1.0f / BLEND_TICKS) : Math.max(target, weight - 1.0f / BLEND_TICKS);
            // En primera persona, picando y en los combos de pico, pala y azada se ve la animación de tercera persona tal cual (Poses.realArm de
            // Comfy's First Person): el agarre vale igual, aunque el brazo tape la vista. En los combos de hacha y mazo, que van encuadrados,
            // se suelta (el otro brazo cruzaría la pantalla pegado a la cámara) y cada brazo va con su encuadre
            weightFpO = weightFp;
            Strike strike = FistAnimator.strikeOf(player);
            String name = strike == null ? "" : strike.name();
            boolean real = strike == null || name.startsWith("TIDE_") || name.startsWith("PICK_") || name.startsWith("SHOVEL_") || name.startsWith("HOE_");
            float fpTarget = real ? target : 0.0f;
            weightFp = fpTarget > weightFp ? Math.min(fpTarget, weightFp + 1.0f / BLEND_TICKS) : Math.max(fpTarget, weightFp - 1.0f / BLEND_TICKS);
        }

        @Override
        public boolean isActive() {
            // (mientras se pregunta a las capas de debajo, como si no estuviera)
            return !computing && (tide.isActive() || aim > 0.0f || aimO > 0.0f || weight > 0.0f || weightO > 0.0f || weightFp > 0.0f || weightFpO > 0.0f);
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull FirstPersonMode getFirstPersonMode(float tickDelta) {
            // (en primera persona manda lo que digan las capas de debajo: esta solo corrige el brazo)
            return below(stack -> stack.getFirstPersonMode(tickDelta), FirstPersonMode.NONE);
        }

        @Override
        public @NotNull dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
            var configuration = below(stack -> stack.getFirstPersonConfiguration(tickDelta), new dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration());
            if (!computing && tide.isActive() && tide.bothHands()) {
                // (las dos manos en el asta: se ven las dos, aunque lleve la otra vacía)
                return new dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration(true, true, configuration.isShowRightItem(), configuration.isShowLeftItem());
            }
            return configuration;
        }

        private <T> T below(java.util.function.Function<AnimationStack, T> ask, T fallback) {
            AnimationStack stack = PlayerAnimationAccess.getPlayerAnimLayer(player);
            if (stack == null || computing) {
                return fallback;
            }
            computing = true;
            try {
                T value = ask.apply(stack);
                return value == null ? fallback : value;
            } finally {
                computing = false;
            }
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (computing) {
                return value0;
            }
            if (FirstPersonMode.isFirstPersonPass() && type == TransformType.POSITION && (aim > 0.0f || aimO > 0.0f)) {
                value0 = TridentAim.seenFromEyes(player, modelName, value0, Mth.lerp(tickDelta, aimO, aim));
            }
            if (FirstPersonMode.isFirstPersonPass() && tide.isActive()) {
                return tide.transform(modelName, type, tickDelta, grip(modelName, type, tickDelta, value0));
            }
            return grip(modelName, type, tickDelta, value0);
        }

        // La otra mano, al mango
        private Vec3f grip(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            boolean left = player.getMainArm() == HumanoidArm.LEFT;
            String mainName = left ? "leftArm" : "rightArm";
            String otherName = left ? "rightArm" : "leftArm";
            boolean firstPerson = FirstPersonMode.isFirstPersonPass();
            // (la mano principal, si ya pasó por aquí en este fotograma: los zurdos piden el brazo izquierdo, el suyo, antes que el derecho)
            if (modelName.equals(mainName)) {
                int slot = slot(type);
                if (slot >= 0) {
                    if (mainSeenDelta != tickDelta || mainSeenTick != player.tickCount || mainSeenFirstPerson != firstPerson) {
                        mainSeen[0] = mainSeen[1] = mainSeen[2] = null;
                        mainSeenDelta = tickDelta;
                        mainSeenTick = player.tickCount;
                        mainSeenFirstPerson = firstPerson;
                    }
                    mainSeen[slot] = value0;
                }
                return value0;
            }
            if (!modelName.equals(otherName)) {
                return value0;
            }
            if (type != TransformType.POSITION && type != TransformType.ROTATION && type != TransformType.BEND) {
                return value0;
            }
            if (type == TransformType.POSITION) {
                otherPos = value0;
            }
            float w = firstPerson ? Mth.lerp(tickDelta, weightFpO, weightFp) : Mth.lerp(tickDelta, weightO, weight);
            if (w <= 0.0f) {
                return value0;
            }
            w = w * w * (3.0f - 2.0f * w);
            if (frameDelta != tickDelta || frameTick != player.tickCount || frameFirstPerson != firstPerson) {
                frameDelta = tickDelta;
                frameTick = player.tickCount;
                frameFirstPerson = firstPerson;
                solved = solve(left, mainName, tickDelta, firstPerson);
            }
            if (!solved) {
                return value0;
            }
            if (type == TransformType.POSITION) {
                return new Vec3f(value0.getX() + shoulderShift.getX() * w, value0.getY() + shoulderShift.getY() * w, value0.getZ() + shoulderShift.getZ() * w);
            }
            if (type == TransformType.ROTATION) {
                return new Vec3f(angleLerp(value0.getX(), rotation.getX(), w), angleLerp(value0.getY(), rotation.getY(), w),
                        angleLerp(value0.getZ(), rotation.getZ(), w));
            }
            return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), bend), value0.getZ());
        }

        private static int slot(TransformType type) {
            return switch (type) {
                case POSITION -> 0;
                case ROTATION -> 1;
                case BEND -> 2;
                default -> -1;
            };
        }

        // Dónde está y cómo va la mano principal (lo que sale de todas las capas) y la IK del otro brazo. false si no se puede
        private boolean solve(boolean left, String mainName, float tickDelta, boolean firstPerson) {
            AnimationStack stack = PlayerAnimationAccess.getPlayerAnimLayer(player);
            if (stack == null) {
                return false;
            }
            Vec3f pos;
            Vec3f rot;
            Vec3f mainBend;
            Vec3f itemRot;
            Vec3f itemPos;
            Vec3f armScale;
            Vec3f itemScale;
            boolean seen = mainSeenDelta == tickDelta && mainSeenTick == player.tickCount && mainSeenFirstPerson == firstPerson
                    && mainSeen[0] != null && mainSeen[1] != null && mainSeen[2] != null;
            String itemName = left ? "leftItem" : "rightItem";
            computing = true;
            try {
                if (seen) {
                    pos = mainSeen[0];
                    rot = mainSeen[1];
                    mainBend = mainSeen[2];
                } else {
                    // (lo que pone Minecraft en ese brazo este fotograma: es lo que reciben las capas de debajo)
                    ModelPart part = vanillaArm(left);
                    Vec3f pos0 = part == null ? new Vec3f(left ? 5.0f : -5.0f, 2.0f, 0.0f) : new Vec3f(part.x, part.y, part.z);
                    Vec3f rot0 = part == null ? Vec3f.ZERO : new Vec3f(part.xRot, part.yRot, part.zRot);
                    pos = stack.get3DTransform(mainName, TransformType.POSITION, tickDelta, pos0);
                    rot = stack.get3DTransform(mainName, TransformType.ROTATION, tickDelta, rot0);
                    mainBend = stack.get3DTransform(mainName, TransformType.BEND, tickDelta, Vec3f.ZERO);
                }
                itemRot = stack.get3DTransform(itemName, TransformType.ROTATION, tickDelta, Vec3f.ZERO);
                itemPos = stack.get3DTransform(itemName, TransformType.POSITION, tickDelta, Vec3f.ZERO);
                // (en primera persona los brazos y el objeto se dibujan a otro tamaño: la IK trabaja en píxeles del brazo sin escalar)
                Vec3f one = new Vec3f(1.0f, 1.0f, 1.0f);
                armScale = stack.get3DTransform(mainName, TransformType.SCALE, tickDelta, one);
                itemScale = stack.get3DTransform(itemName, TransformType.SCALE, tickDelta, one);
            } finally {
                computing = false;
            }
            // ---- 1) La mano principal y el mango, en el espacio del cuerpo (píxeles)
            float handSide = left ? 1.0f : -1.0f;
            Quaternionf armRot = new Quaternionf().rotationZYX(rot.getZ(), rot.getY(), rot.getX());
            Quaternionf elbowRot = bendOf(mainBend);
            // Minecraft: giro X -90°, giro Y 180° y el punto de la mano; luego el desplazamiento y el giro del objeto de la animación
            Quaternionf fixed = new Quaternionf().rotationX((float) (-Math.PI / 2.0)).rotateY((float) Math.PI);
            Vector3f inHand = fixed.transform(new Vector3f(-handSide + itemPos.getX(), 2.0f + itemPos.getY(), -10.0f + itemPos.getZ()));
            Vector3f handArm = elbowRot.transform(inHand.sub(0.0f, ArmIk.ELBOW, 0.0f)).add(0.0f, ArmIk.ELBOW, 0.0f);
            Quaternionf itemOrient = new Quaternionf(elbowRot).mul(fixed)
                    .mul(new Quaternionf().rotationZYX(itemRot.getZ(), itemRot.getY(), itemRot.getX()));
            // (clavado en el suelo para saltar, el asta la orienta Comfy's Movements al dibujarla: hacia dónde y cuánto ha resbalado)
            float[] planted = MovementsCompat.tridentJump(player, firstPerson);
            if (planted != null) {
                itemOrient.mul(new Quaternionf(planted[0], planted[1], planted[2], planted[3]));
            }
            Vector3f handleArm = itemOrient.transform(new Vector3f(0.0f, 1.0f, 0.0f));
            Vector3f shoulder0 = new Vector3f(otherPos.getX(), otherPos.getY(), otherPos.getZ());
            float armS = Math.max(0.05f, armScale == null ? 1.0f : armScale.getY());
            float itemS = Math.max(0.05f, itemScale == null ? 1.0f : itemScale.getY());
            float otherSide = -handSide;
            float reach = ArmIk.REACH;
            // El punto del mango: a GRIP_GAP por debajo de la mano principal si llega; si no, el punto alcanzable más cercano a ese (y si
            // ninguno llega, el más cercano al hombro)
            Vector3f target = null;
            float best = Float.MAX_VALUE;
            Vector3f nearest = null;
            float nearestDistance = Float.MAX_VALUE;
            for (float gap = GRIP_GAP_MIN; gap <= GRIP_GAP_MAX + 1.0E-3f; gap += 0.5f) {
                Vector3f gripArm = new Vector3f(handArm).sub(new Vector3f(handleArm).mul(gap * itemS));
                // (el punto, visto desde el hombro del otro brazo, en píxeles sin escalar)
                Vector3f point = armRot.transform(gripArm.mul(armS)).add(pos.getX(), pos.getY(), pos.getZ()).sub(shoulder0).div(armS).add(shoulder0);
                float dist = point.distance(shoulder0);
                if (dist <= reach && Math.abs(gap - GRIP_GAP) < best) {
                    best = Math.abs(gap - GRIP_GAP);
                    target = point;
                }
                if (dist < nearestDistance) {
                    nearestDistance = dist;
                    nearest = point;
                }
            }
            if (target == null) {
                target = nearest;
            }
            // (el asta del tridente es larga: las manos bien separadas, y nunca dentro del pecho)
            if (com.comfyghoster.comfyscombat.Weapons.isTridentWeapon(player.getMainHandItem())) {
                // (la mano de verdad: lo que el asta haya resbalado por ella no cuenta)
                float slide = (float) Math.sqrt(itemPos.getX() * itemPos.getX() + itemPos.getY() * itemPos.getY() + itemPos.getZ() * itemPos.getZ())
                        + (planted == null ? 0.0f : planted[4]);
                Vector3f palm = elbowRot.transform(new Vector3f(handSide * ArmIk.HAND_X, ArmIk.HAND_Y - ArmIk.ELBOW, ArmIk.HAND_Z)).add(0.0f, ArmIk.ELBOW, 0.0f);
                Vector3f grip = armRot.transform(palm.mul(armS)).add(pos.getX(), pos.getY(), pos.getZ());
                target = TideRig.otherGrip(grip, armRot.transform(new Vector3f(handleArm)).normalize(), shoulder0, slide,
                        planted != null && planted[5] < 0.5f ? 2.5 : 4.0, planted != null && planted[5] < 0.5f ? 2.5 : TideRig.GAP);
                if (planted != null && planted[5] < 0.5f && target != null) {
                    // (la pértiga: el brazo recto del todo, aunque la mano pase un pelo del asta)
                    Vector3f reachOut = new Vector3f(target).sub(shoulder0);
                    float length = reachOut.length();
                    if (length > 6.5f && length < ArmIk.REACH) {
                        target = reachOut.mul(ArmIk.REACH / length).add(shoulder0);
                    }
                }
            }
            // ---- 2) IK del otro brazo: el doblez del codo para llegar, y el giro del brazo hacia el punto (si aun así no llega, el hombro se
            // adelanta hacia el mango)
            ArmIk.Solution arm = ArmIk.solve(shoulder0, target, otherSide, SHOULDER_REACH);
            if (arm == null) {
                return false;
            }
            // (el hombro se mueve en píxeles del modelo: escalado)
            shoulderShift = new Vec3f(arm.push().x * armS, arm.push().y * armS, arm.push().z * armS);
            rotation = new Vec3f(arm.rotation().x, arm.rotation().y, arm.rotation().z);
            bend = arm.bend();
            // (lo que le falta a la mano para llegar, si el mango queda fuera de su alcance)
            lastError = arm.error();
            return true;
        }

        // El brazo de la mano principal tal y como lo deja Minecraft este fotograma (antes de las animaciones)
        private ModelPart vanillaArm(boolean left) {
            if (Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer) {
                PlayerModel<AbstractClientPlayer> model = renderer.getModel();
                return left ? model.leftArm : model.rightArm;
            }
            return null;
        }
    }

    // El doblez del codo (bendy-lib): un giro de "bend" radianes alrededor del eje (cos eje, 0, sen eje), con centro en el codo
    private static Quaternionf bendOf(Vec3f bend) {
        float axis = bend.getX();
        return new Quaternionf().rotateAxis(bend.getY(), (float) Math.cos(axis), 0.0f, (float) Math.sin(axis));
    }

    // Mezcla dos ángulos (radianes) por el camino corto
    private static float angleLerp(float from, float to, float t) {
        return from + Mth.wrapDegrees((to - from) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * t;
    }
}
