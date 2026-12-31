package com.comfyghoster.comfystales.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import com.comfyghoster.comfystales.GarmentShapes;

import dev.kosmx.playerAnim.core.impl.AnimationProcessor;
import dev.kosmx.playerAnim.core.util.Pair;
import dev.kosmx.playerAnim.impl.IMutableModel;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

// LA ROPA SE DOBLA CON LAS RODILLAS Y LOS CODOS. La librería de dobleces (bendy-lib) solo dobla la PRIMERA caja de cada pieza, y por su
// propio centro: un pantalón (toda la pierna, centro en la rodilla) se dobla bien, pero un zapato (solo la parte de abajo) se quedaba recto
// con el muslo mientras el pie se iba con la espinilla, y se veía el pie por detrás. Por eso las cajas que están enteras por debajo de la
// articulación cuelgan de una pieza hija con la bisagra en la rodilla (o el codo), que aquí se gira cada fotograma con el mismo doblez que
// la pierna o el brazo del que la lleva (el de sus animaciones de Player Animator)
public final class GarmentBend {
    // El nombre de la pieza hija
    public static final String LOWER = "lower";
    // Otra pieza hija, con la bisagra en el CENTRO de la primera caja de la pieza (donde la dobla bendy-lib) cuando ese centro no es la
    // rodilla ni el codo (botas que empiezan a media pierna...): de ella cuelga el relieve de debajo de ese centro (GarmentRelief)
    public static final String CENTER = "bend_center";

    private static boolean looked;
    private static MethodHandle gate;

    private GarmentBend() {
    }

    // Dónde está la articulación (en el espacio de la pieza): las piernas van de 0 a 12 (rodilla en 6) y los brazos de -2 a 10 (codo en 4)
    public static float joint(GarmentShapes.Part part) {
        return switch (part) {
            case RIGHT_LEG, LEFT_LEG -> 6.0f;
            case RIGHT_ARM, LEFT_ARM -> 4.0f;
            default -> 0.0f;
        };
    }

    // ¿Está esta caja entera por debajo de la articulación? (zapatos, botas bajas, guantes, pulseras...)
    public static boolean isLower(GarmentShapes.Box box) {
        return switch (box.part()) {
            case RIGHT_LEG, LEFT_LEG, RIGHT_ARM, LEFT_ARM -> box.y() >= joint(box.part());
            default -> false;
        };
    }

    // La primera caja de cada brazo y pierna (sin contar las de debajo de la articulación): la única que dobla bendy-lib, y por su centro
    public static java.util.Map<GarmentShapes.Part, GarmentShapes.Box> firstBoxes(GarmentShapes.Shape shape) {
        java.util.Map<GarmentShapes.Part, GarmentShapes.Box> first = new java.util.EnumMap<>(GarmentShapes.Part.class);
        for (GarmentShapes.Box box : shape.boxes()) {
            if (joint(box.part()) > 0.0f && !isLower(box)) {
                first.putIfAbsent(box.part(), box);
            }
        }
        return first;
    }

    // Dónde dobla bendy-lib esa caja (su centro, en el espacio de la pieza)
    public static float bendCenter(GarmentShapes.Box box) {
        return box.y() + box.h() / 2.0f;
    }

    // ¿Dobla bendy-lib esa caja en otro sitio que la articulación? (entonces su relieve cuelga de la pieza CENTER)
    public static boolean bendsOffJoint(GarmentShapes.Box box) {
        return Math.abs(bendCenter(box) - joint(box.part())) > 0.01f;
    }

    // La misma caja, medida desde la bisagra
    public static GarmentShapes.Box shifted(GarmentShapes.Box b) {
        return new GarmentShapes.Box(b.part(), b.x(), b.y() - joint(b.part()), b.z(), b.w(), b.h(), b.d(), b.grow(), b.u(), b.v(), b.ru(),
                b.rv(), b.depth());
    }

    // Antes de dibujar la prenda (con la postura ya copiada del cuerpo): gira la parte de abajo de cada pierna y brazo como la del cuerpo
    public static void apply(HumanoidModel<?> parent, HumanoidModel<?> garment) {
        AnimationProcessor anim = null;
        if (parent instanceof IMutableModel mutable && mutable.getEmoteSupplier() != null) {
            anim = mutable.getEmoteSupplier().get();
            if (anim != null && !anim.isActive()) {
                anim = null;
            }
        }
        set(garment.rightLeg, anim, "rightLeg");
        set(garment.leftLeg, anim, "leftLeg");
        set(garment.rightArm, anim, "rightArm");
        set(garment.leftArm, anim, "leftArm");
    }

    private static void set(ModelPart part, AnimationProcessor anim, String name) {
        if (!part.hasChild(LOWER)) {
            return;
        }
        ModelPart lower = part.getChild(LOWER);
        float axis = 0.0f;
        float value = 0.0f;
        if (anim != null) {
            Pair<Float, Float> bend = anim.getBend(name);
            if (bend != null) {
                axis = bend.getLeft();
                value = filter(bend.getRight());
            }
        }
        // El doblez de bendy-lib: gira la parte de abajo "value" alrededor de un eje horizontal que forma "axis" con el eje X
        lower.xRot = value * (float) Math.cos(axis);
        lower.zRot = value * (float) Math.sin(axis);
        if (part.hasChild(CENTER)) {
            ModelPart center = part.getChild(CENTER);
            center.xRot = lower.xRot;
            center.zRot = lower.zRot;
        }
    }

    // El mismo filtro que los dobleces del cuerpo (Comfy's Core: el botón global de dobleces, la distancia...), sin depender de ese mod
    private static float filter(float value) {
        if (!looked) {
            looked = true;
            try {
                Class<?> type = Class.forName("com.comfyghoster.comfyscore.api.client.LimbBends");
                gate = MethodHandles.publicLookup().findStatic(type, "filter", MethodType.methodType(float.class, float.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                gate = null;
            }
        }
        if (gate == null) {
            return value;
        }
        try {
            return (float) gate.invokeExact(value);
        } catch (Throwable e) {
            return value;
        }
    }
}
