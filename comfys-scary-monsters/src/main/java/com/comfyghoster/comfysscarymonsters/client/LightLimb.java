package com.comfyghoster.comfysscarymonsters.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import io.github.kosmx.bendylib.ICuboidBuilder;
import io.github.kosmx.bendylib.ModelPartAccessor;
import io.github.kosmx.bendylib.MutableCuboid;
import io.github.kosmx.bendylib.impl.BendableCuboid;
import io.github.kosmx.bendylib.impl.IBendable;
import io.github.kosmx.bendylib.impl.ICuboid;
import io.github.kosmx.bendylib.impl.RememberingPos;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;

// UNA EXTREMIDAD DOBLADA, LIGERA. bendy-lib corta cada brazo y cada pierna en un cuadradito por píxel de su textura (224 por pieza; el torso,
// 352) y los recoloca y dibuja uno a uno: con una horda con armadura era la mitad del fotograma. El doblez, sin embargo, solo tiene un quiebro
// (el codo o la rodilla): con cada cara cortada en cuatro tramos sale la misma silueta con 18 cuadrados. Las cuentas del doblez siguen siendo
// las de bendy-lib; aquí solo cambia en cuántos trozos se corta la pieza. Solo para los modelos de los mobs: al jugador no se le toca.
// (Esta clase nombra clases de bendy-lib: solo se carga si está; ver Bends)
final class LightLimb extends BendableCuboid {
    private static final String BEND = "bend";
    // Cortes de cada cara a lo largo de la extremidad (0 = un extremo, 1 = el otro). El del medio es el codo o la rodilla
    private static final float[] CUTS = { 0.0F, 0.25F, 0.5F, 0.75F, 1.0F };
    private static final float[] WHOLE = { 0.0F, 1.0F };

    private float lastAxis = Float.NaN;
    private float lastBend = Float.NaN;
    private Matrix4f last;

    private LightLimb(Quad[] quads, RememberingPos[] positions, float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float fixX,
            float fixY, float fixZ, Direction direction, IBendable.Plane basePlane, IBendable.Plane otherPlane, float fullSize) {
        super(quads, positions, minX, minY, minZ, maxX, maxY, maxZ, fixX, fixY, fixZ, direction, basePlane, otherPlane, fullSize);
    }

    // El mismo doblez que ya tiene (las cuatro piezas de armadura copian del mismo cuerpo): no hay nada que recolocar
    @Override
    public Matrix4f applyBend(float axis, float bend) {
        if (last == null || axis != lastAxis || bend != lastBend) {
            last = super.applyBend(axis, bend);
            lastAxis = axis;
            lastBend = bend;
        }
        return last;
    }

    // Cambia el doblez de bendy-lib por este en una pieza de un modelo
    static void install(ModelPart part, Direction direction) {
        List<ModelPart.Cube> cubes = ModelPartAccessor.getCuboids(part);
        if (cubes == null || cubes.isEmpty() || !((Object) cubes.get(0) instanceof MutableCuboid cube) || !cube.hasMutator(BEND)) {
            return;
        }
        cube.unregisterMutator(BEND);
        cube.registerMutator(BEND, data -> build(data, direction));
    }

    private static ICuboid build(ICuboidBuilder.Data data, Direction direction) {
        // (las medidas, los planos y el punto de giro los calcula bendy-lib; sus trozos no se usan)
        return new Builder().setDirection(direction).build(data, (quads, positions, minX, minY, minZ, maxX, maxY, maxZ, fixX, fixY, fixZ, d, base,
                other, size) -> {
            List<Quad> light = new ArrayList<>();
            Map<Vector3f, RememberingPos> corners = new HashMap<>();
            cut(data, light, corners);
            return new LightLimb(light.toArray(new Quad[0]), corners.values().toArray(new RememberingPos[0]), minX, minY, minZ, maxX, maxY, maxZ, fixX,
                    fixY, fixZ, d, base, other, size);
        });
    }

    // Las seis caras de la caja, con la textura repartida como en Minecraft (y como en bendy-lib)
    private static void cut(ICuboidBuilder.Data data, List<Quad> quads, Map<Vector3f, RememberingPos> corners) {
        float x0 = data.x - data.extraX;
        float y0 = data.y - data.extraY;
        float z0 = data.z - data.extraZ;
        float x1 = data.x + data.sizeX + data.extraX;
        float y1 = data.y + data.sizeY + data.extraY;
        float z1 = data.z + data.sizeZ + data.extraZ;
        if (data.mirror) {
            float x = x0;
            x0 = x1;
            x1 = x;
        }
        int sx = (int) data.sizeX;
        int sy = (int) data.sizeY;
        int sz = (int) data.sizeZ;
        int u0 = data.u;
        int u1 = u0 + sz;
        int u2 = u1 + sx;
        int u3 = u2 + sz;
        int u4 = u2 + sx;
        int v0 = data.v;
        int v1 = v0 + sz;
        int v2 = v1 + sy;
        // (tapas de arriba y de abajo)
        face(data, quads, corners, WHOLE, x1, y0, z1, x0, y0, z1, x1, y0, z0, u1, v0, u2, v1);
        face(data, quads, corners, WHOLE, x1, y1, z0, x0, y1, z0, x1, y1, z1, u2, v1, u4, v0);
        // (los cuatro costados, de arriba abajo)
        face(data, quads, corners, CUTS, x0, y0, z0, x0, y0, z1, x0, y1, z0, u0, v1, u1, v2);
        face(data, quads, corners, CUTS, x1, y0, z0, x0, y0, z0, x1, y1, z0, u1, v1, u2, v2);
        face(data, quads, corners, CUTS, x1, y0, z1, x1, y0, z0, x1, y1, z1, u2, v1, u3, v2);
        face(data, quads, corners, CUTS, x0, y0, z1, x1, y0, z1, x0, y1, z1, u3, v1, u3 + sx, v2);
    }

    // Una cara: desde la esquina "o"; hacia "a" la textura va de uTo a uFrom, y hacia "b", de vFrom a vTo
    private static void face(ICuboidBuilder.Data data, List<Quad> quads, Map<Vector3f, RememberingPos> corners, float[] cuts, float ox, float oy,
            float oz, float ax, float ay, float az, float bx, float by, float bz, int uFrom, int vFrom, int uTo, int vTo) {
        if (uFrom == uTo || vFrom == vTo) {
            return;
        }
        for (int i = 0; i + 1 < cuts.length; i++) {
            float from = cuts[i];
            float to = cuts[i + 1];
            RememberingPos[] square = {
                    corner(corners, ox + (bx - ox) * from, oy + (by - oy) * from, oz + (bz - oz) * from),
                    corner(corners, ax + (bx - ox) * from, ay + (by - oy) * from, az + (bz - oz) * from),
                    corner(corners, ax + (bx - ox) * to, ay + (by - oy) * to, az + (bz - oz) * to),
                    corner(corners, ox + (bx - ox) * to, oy + (by - oy) * to, oz + (bz - oz) * to) };
            quads.add(new Quad(square, uFrom, vFrom + (vTo - vFrom) * from, uTo, vFrom + (vTo - vFrom) * to, data.textureWidth, data.textureHeight,
                    data.mirror));
        }
    }

    private static RememberingPos corner(Map<Vector3f, RememberingPos> corners, float x, float y, float z) {
        return corners.computeIfAbsent(new Vector3f(x, y, z), key -> new RememberingPos(x, y, z));
    }
}
