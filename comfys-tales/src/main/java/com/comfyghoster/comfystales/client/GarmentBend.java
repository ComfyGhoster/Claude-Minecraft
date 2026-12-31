package com.comfyghoster.comfystales.client;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.GarmentShapes;
import com.mojang.blaze3d.vertex.PoseStack;

import dev.kosmx.playerAnim.core.impl.AnimationProcessor;
import dev.kosmx.playerAnim.impl.IMutableModel;
import dev.kosmx.playerAnim.impl.animation.IBendHelper;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.neoforged.fml.ModList;

// LA ROPA SE DOBLA CON EL CUERPO. La librería de dobleces (bendy-lib) dobla la PRIMERA caja de cada pieza y por el centro DE ESA CAJA: una
// pernera entera (centro en la rodilla) se doblaba bien, pero una bota a media pierna se doblaba por el tobillo, un faldón por el muslo y la
// cinturilla de un pantalón por la cadera, y las demás cajas y el relieve se quedaban rectos.
// Por eso la ropa ya no usa la geometría de bendy-lib: se lee el doblez que tiene en este momento la pierna, el brazo o el torso que lleva la
// prenda y se aplica A CADA VÉRTICE de la prenda la misma deformación que bendy-lib le hace a esa pieza del cuerpo, con la bisagra en la
// articulación de verdad (rodilla, codo o cintura). Vale para cualquier prenda, sea cual sea su largo, y para su relieve
public final class GarmentBend {
    private static Boolean available;

    // El doblez leído (eje y ángulo, en radianes)
    private final float[] read = new float[2];
    // La articulación, los extremos de la pieza del cuerpo y lo ya calculado
    private boolean active;
    private boolean body;
    private float joint;
    private float centerX;
    private float axisX;
    private float axisZ;
    private float sin;
    private float cos;
    private float tan;

    // Dónde está la articulación (en el espacio de la pieza): las piernas y el torso van de 0 a 12 (rodilla y cintura en 6) y los brazos de
    // -2 a 10 (codo en 4)
    public static float joint(GarmentShapes.Part part) {
        return switch (part) {
            case RIGHT_LEG, LEFT_LEG, BODY -> 6.0f;
            case RIGHT_ARM, LEFT_ARM -> 4.0f;
            case HEAD -> 0.0f;
        };
    }

    // Lee el doblez de la pieza del cuerpo "limb". Devuelve si hay algo que doblar
    boolean load(GarmentShapes.Part part, ModelPart limb) {
        active = part != GarmentShapes.Part.HEAD && available() && BendyBridge.read(limb, read) && Math.abs(read[1]) > 1.0e-4f;
        if (active) {
            body = part == GarmentShapes.Part.BODY;
            joint = joint(part);
            centerX = switch (part) {
                case RIGHT_ARM -> -1.0f;
                case LEFT_ARM -> 1.0f;
                default -> 0.0f;
            };
            axisX = (float) Math.cos(read[0]);
            axisZ = (float) Math.sin(read[0]) * (body ? -1.0f : 1.0f);
            sin = (float) Math.sin(read[1]);
            cos = (float) Math.cos(read[1]);
            tan = (float) Math.tan(read[1] / 2.0f);
        }
        return active;
    }

    // ¿Está esta altura en la mitad que gira? (la de abajo en brazos y piernas; en el torso, la de arriba: el pecho)
    boolean moves(float y) {
        return body ? y < joint : y > joint;
    }

    // Dobla un punto (píxeles, espacio de la pieza). "moving": en qué mitad está su cara
    void point(Vector3f p, boolean moving) {
        // Cuánto se aleja del eje del doblez: por un lado la pieza se estira y por el otro se encoge, y así las dos mitades casan en la
        // articulación, en bisel. Va de nada en los extremos de la pieza a todo en la articulación
        float side = axisX * p.z - axisZ * (p.x - centerX);
        float near = 1.0f - Math.abs(p.y - joint) / 6.0f;
        float shear = near * tan * side;
        if (moving) {
            p.y += shear;
            rotate(p, centerX, joint);
        } else {
            p.y -= shear;
        }
    }

    // La normal de una cara de la mitad que gira
    void normal(Vector3f n) {
        rotate(n, 0.0f, 0.0f);
    }

    // Gira alrededor del eje (axisX, 0, axisZ) que pasa por (cx, cy, 0): la fórmula de Rodrigues
    private void rotate(Vector3f p, float cx, float cy) {
        float x = p.x - cx;
        float y = p.y - cy;
        float z = p.z;
        float dot = (axisX * x + axisZ * z) * (1.0f - cos);
        p.x = cx + x * cos - axisZ * y * sin + axisX * dot;
        p.y = cy + y * cos + (axisZ * x - axisX * z) * sin;
        p.z = z * cos + axisX * y * sin + axisZ * dot;
    }

    // Lo que cuelga del pecho sin ser una prenda con forma de caja (el pecho de las mujeres, las puntas de la bufanda): se coloca el
    // PoseStack (ya en el espacio del torso) en la mitad de arriba del torso doblado
    static void followChest(PoseStack pose, ModelPart torso) {
        GarmentBend bend = new GarmentBend();
        if (bend.load(GarmentShapes.Part.BODY, torso)) {
            pose.translate(0.0f, 6.0f / 16.0f, 0.0f);
            pose.mulPose(new Quaternionf().rotateAxis(bend.read[1], bend.axisX, 0.0f, bend.axisZ));
            pose.translate(0.0f, -6.0f / 16.0f, 0.0f);
        }
    }

    // El doblez "body" de Player Animator (algunos emotes): cabeza y brazos giran con el pecho. Player Animator se lo aplica entero a las
    // capas de dibujo que no se apartan (IUpperPartHelper); la de la ropa se aparta y se lo pone aquí solo a lo de arriba
    static void upperBody(PoseStack pose, HumanoidModel<?> parent) {
        if (parent instanceof IMutableModel mutable && mutable.getEmoteSupplier() != null) {
            AnimationProcessor animation = mutable.getEmoteSupplier().get();
            if (animation != null && animation.isActive() && available()) {
                var bend = animation.getBend("body");
                if (bend != null && Math.abs(bend.getRight()) > 1.0e-4f) {
                    IBendHelper.rotateMatrixStack(pose, bend);
                }
            }
        }
    }

    private static boolean available() {
        if (available == null) {
            available = ModList.get().isLoaded("bendylib");
            if (available) {
                try {
                    BendyBridge.read(new ModelPart(java.util.List.of(), java.util.Map.of()), new float[2]);
                } catch (LinkageError | RuntimeException e) {
                    ComfysTales.LOGGER.warn("bendy-lib is installed but its bends could not be read: garments will stay straight", e);
                    available = false;
                }
            }
        }
        return available;
    }
}
