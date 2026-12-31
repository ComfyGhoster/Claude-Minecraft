package com.comfyghoster.comfystales.client;

import io.github.kosmx.bendylib.ModelPartAccessor;
import io.github.kosmx.bendylib.impl.BendableCuboid;

import net.minecraft.client.model.geom.ModelPart;

// Lo único que se toca de bendy-lib (la librería que dobla codos y rodillas), aparte para que solo se cargue si está instalada
final class BendyBridge {
    private BendyBridge() {
    }

    // El doblez que tiene AHORA MISMO esa pieza del cuerpo (el que se está dibujando): eje y ángulo, o false si está recta
    static boolean read(ModelPart part, float[] out) {
        var cuboid = ModelPartAccessor.optionalGetCuboid(part, 0).orElse(null);
        var active = cuboid == null ? null : cuboid.getActiveMutator();
        if (active == null || !(active.getB() instanceof BendableCuboid bend)) {
            return false;
        }
        out[0] = bend.getBendAxis();
        out[1] = bend.getBend();
        return true;
    }
}
