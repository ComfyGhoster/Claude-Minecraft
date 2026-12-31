package com.comfyghoster.comfysscarymonsters.client;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyscore.api.client.LimbBends;
import com.mojang.blaze3d.vertex.PoseStack;

import dev.kosmx.playerAnim.core.util.Pair;
import dev.kosmx.playerAnim.impl.animation.IBendHelper;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

// CODOS Y RODILLAS de los mobs humanoides. Cada postura (cojear, gatear, abalanzarse, las del jugador...) apunta aquí cuánto dobla cada
// extremidad, y al final del fotograma se doblan las piezas del modelo de una vez (apply). Hace falta un sitio común porque Minecraft usa UN
// solo modelo para todos los zombis: si uno se dobla y el siguiente no dice nada, el siguiente saldría doblado también.
// El doblez lo hace bendy-lib a través de Player Animator (los trae Comfy's Core); sin bendy-lib no pasa nada: extremidades rectas.
// Signos: rodilla positiva = el talón hacia atrás; codo negativo = la mano hacia delante
public final class Bends {
    public static final int RIGHT_ARM = 0;
    public static final int LEFT_ARM = 1;
    public static final int RIGHT_LEG = 2;
    public static final int LEFT_LEG = 3;
    public static final int TORSO = 4;

    // De quién son los dobleces de ahora (el mob que se está dibujando)
    private static LivingEntity owner;
    private static final float[] AXIS = new float[5];
    private static final float[] ANGLE = new float[5];
    // Los modelos que han llevado una postura nuestra: hay que devolverlos a su sitio antes de dibujar al siguiente
    private static final Set<HumanoidModel<?>> TOUCHED = Collections.newSetFromMap(new WeakHashMap<>());

    // Los que tienen ahora alguna pieza doblada (también los de la armadura y la ropa)
    private static final Set<HumanoidModel<?>> BENT = Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean ownerBent;

    // DOBLAR CUESTA: bendy-lib rehace cada vértice de la pieza y de su armadura. Se doblan los más cercanos; en una horda, a los de atrás se les
    // van estirando codos y rodillas con la distancia (no se nota) y se dibujan como en Minecraft
    private static final int MAX_BENT = 12;
    private static final float FAR = 24.0F;
    private static final float FADE = 3.0F;
    private static final float[] DISTANCES = new float[64];
    private static int drawn;
    private static float reach = FAR;

    private Bends() {
    }

    // Los modelos que ya tienen el doblez ligero (LightLimb): se les cambia la primera vez que se van a doblar
    private static final Set<HumanoidModel<?>> LIGHT = Collections.newSetFromMap(new WeakHashMap<>());
    // (sin bendy-lib no hay dobleces, ni nada que aligerar)
    private static boolean light = !(IBendHelper.INSTANCE instanceof IBendHelper.DummyBendable);

    private static void lighten(HumanoidModel<?> model) {
        if (!light || !LIGHT.add(model)) {
            return;
        }
        try {
            LightLimb.install(model.rightArm, Direction.UP);
            LightLimb.install(model.leftArm, Direction.UP);
            LightLimb.install(model.rightLeg, Direction.UP);
            LightLimb.install(model.leftLeg, Direction.UP);
            LightLimb.install(model.body, Direction.DOWN);
            if (model instanceof PlayerModel<?> player) {
                LightLimb.install(player.rightSleeve, Direction.UP);
                LightLimb.install(player.leftSleeve, Direction.UP);
                LightLimb.install(player.rightPants, Direction.UP);
                LightLimb.install(player.leftPants, Direction.UP);
                LightLimb.install(player.jacket, Direction.DOWN);
            }
        } catch (RuntimeException | LinkageError e) {
            // (otra versión de bendy-lib: se queda el doblez de siempre, que solo es más lento)
            light = false;
            com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters.LOGGER.warn("Light limb bends are not available with this bendy-lib", e);
        }
    }

    // Cada tick: hasta qué distancia se dobla, según cuántos se están dibujando
    public static void tick() {
        float target = FAR;
        if (drawn > MAX_BENT) {
            Arrays.sort(DISTANCES, 0, drawn);
            target = Math.min(FAR, DISTANCES[MAX_BENT]);
        }
        reach += Mth.clamp(target - reach, -1.0F, 0.5F);
        drawn = 0;
        COUNTED.clear();
    }

    private static final Set<Integer> COUNTED = new java.util.HashSet<>();

    // Cuánto se dobla este mob (1 = del todo, 0 = recto)
    private static float detail(LivingEntity entity) {
        float distance = (float) Math.sqrt(entity.distanceToSqr(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()));
        if (distance < FAR && drawn < DISTANCES.length && COUNTED.add(entity.getId())) {
            DISTANCES[drawn++] = distance;
        }
        return Mth.clamp((reach - distance) / FADE, 0.0F, 1.0F);
    }

    // Empieza el dibujo de un mob: nada doblado, y el modelo como recién hecho (tamaño y posición de cada pieza)
    public static void begin(HumanoidModel<?> model, LivingEntity entity) {
        owner = entity;
        ownerBent = false;
        Arrays.fill(AXIS, 0.0F);
        Arrays.fill(ANGLE, 0.0F);
        if (TOUCHED.contains(model)) {
            for (ModelPart part : new ModelPart[] { model.head, model.hat, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg }) {
                part.resetPose();
            }
        }
    }

    // Mezcla el doblez de ahora con este (amount: 0 = se queda como estaba, 1 = este)
    static void blend(int limb, float amount, float angle) {
        blend(limb, amount, 0.0F, angle);
    }

    // axis = hacia dónde se dobla (radianes; 0 = hacia delante o atrás, como un codo o una rodilla)
    static void blend(int limb, float amount, float axis, float angle) {
        // (el eje de una extremidad recta no significa nada: se coge el nuevo, para que no gire a medio camino)
        AXIS[limb] = Math.abs(ANGLE[limb]) < 1.0E-3F ? axis : Mth.lerp(amount, AXIS[limb], axis);
        ANGLE[limb] = Mth.lerp(amount, ANGLE[limb], angle);
    }

    static void add(int limb, float angle) {
        ANGLE[limb] += angle;
    }

    static float angle(int limb) {
        return ANGLE[limb];
    }

    static float axis(int limb) {
        return AXIS[limb];
    }

    // Fin de la postura: dobla las piezas del modelo
    public static void apply(HumanoidModel<?> model, boolean posed) {
        boolean bent = false;
        for (float angle : ANGLE) {
            bent |= angle != 0.0F;
        }
        if (bent || posed) {
            TOUCHED.add(model);
        } else if (!TOUCHED.contains(model)) {
            return;
        }
        float detail = bent ? detail(owner) : 0.0F;
        ownerBent = detail > 0.0F;
        for (int i = 0; i < ANGLE.length; i++) {
            ANGLE[i] *= detail;
        }
        if (ownerBent) {
            lighten(model);
            BENT.add(model);
        } else if (!BENT.remove(model)) {
            // (ya estaba recto)
            return;
        }
        // (un codo o una rodilla no dan más de sí: más doblados, la manga se deforma en pico)
        bend(model.rightArm, RIGHT_ARM);
        bend(model.leftArm, LEFT_ARM);
        bend(model.rightLeg, RIGHT_LEG);
        bend(model.leftLeg, LEFT_LEG);
        bend(model.body, TORSO);
    }

    private static void bend(ModelPart part, int limb) {
        ANGLE[limb] = Mth.clamp(ANGLE[limb], -2.4F, 2.4F);
        IBendHelper.INSTANCE.bend(part, new Pair<>(AXIS[limb], ANGLE[limb]));
    }

    // La armadura y la ropa copian la postura del cuerpo. Es lo de Minecraft (copyPropertiesTo), pero los dobleces solo en las piezas que se van a
    // ver (slot; null = todas): Minecraft copia el cuerpo entero para cada una de las cuatro piezas de armadura
    public static void dress(HumanoidModel<?> from, HumanoidModel<?> to, EquipmentSlot slot) {
        // (ropa que se quedó doblada de otro mob y este va recto: se estira entera de una vez)
        boolean all = slot == null || !ownerBent;
        // (si ni el cuerpo ni la ropa están doblados, no hay dobleces que copiar)
        boolean bends = ownerBent || BENT.contains(to);
        if (ownerBent) {
            lighten(to);
            BENT.add(to);
        } else {
            BENT.remove(to);
        }
        copy(from.head, to.head, false);
        copy(from.hat, to.hat, false);
        copy(from.body, to.body, bends && (all || slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS));
        copy(from.rightArm, to.rightArm, bends && (all || slot == EquipmentSlot.CHEST));
        copy(from.leftArm, to.leftArm, bends && (all || slot == EquipmentSlot.CHEST));
        copy(from.rightLeg, to.rightLeg, bends && (all || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET));
        copy(from.leftLeg, to.leftLeg, bends && (all || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET));
    }

    private static void copy(ModelPart from, ModelPart to, boolean bend) {
        if (bend) {
            to.copyFrom(from);
            return;
        }
        to.x = from.x;
        to.y = from.y;
        to.z = from.z;
        to.xRot = from.xRot;
        to.yRot = from.yRot;
        to.zRot = from.zRot;
        to.xScale = from.xScale;
        to.yScale = from.yScale;
        to.zScale = from.zScale;
    }

    // Lo que lleva en la mano sigue al antebrazo doblado (para los jugadores lo hace Player Animator; para los mobs, nadie)
    public static void followElbow(LivingEntity entity, boolean left, PoseStack pose) {
        if (entity != owner) {
            return;
        }
        int limb = left ? LEFT_ARM : RIGHT_ARM;
        float angle = LimbBends.filter(ANGLE[limb]);
        if (angle == 0.0F) {
            return;
        }
        float axis = -AXIS[limb];
        pose.translate(0.0F, 0.25F, 0.0F);
        pose.mulPose(new Quaternionf().rotateAxis(angle, new Vector3f(Mth.cos(axis), 0.0F, Mth.sin(axis))));
        pose.translate(0.0F, -0.25F, 0.0F);
    }

    // ¿Es este el mob que se está dibujando (con su postura puesta en el modelo)?
    public static boolean isCurrent(LivingEntity entity) {
        return entity == owner;
    }

    // Al salir del mundo: soltar al último mob (guarda el mundo entero)
    public static void clear() {
        owner = null;
    }
}
