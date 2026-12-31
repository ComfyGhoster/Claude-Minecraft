package com.comfyghoster.comfyscore.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import com.comfyghoster.comfyscore.CoreConfig;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

// DOBLECES MÁS BARATOS (y el interruptor de los dobleces). Doblar un codo o una rodilla (bendy-lib) es caro: hay que recalcular todos los
// vértices de esa pieza en cada dibujado. Player Animator se salta ese cálculo cuando el doblez es 0, así que aquí se manda un 0:
//  - si los dobleces están apagados en los ajustes (opción limbBends),
//  - si el doblez es muy pequeño (menos de bendMinAngle grados, 2 de serie),
//  - si el ser está lejos de la cámara (más de bendMaxDistance bloques, 32 de serie: a esa distancia una rodilla doblada son un par de
//    píxeles),
//  - y mientras Comfy's Atmosphere dibuja las sombras de las entidades (la sombra de un brazo doblado y la de uno recto casi no se
//    distinguen, y así cada ser con dobleces no se recalcula dos veces por fotograma).
// Lo usa BendHelperMixin, en el único sitio por donde pasan TODOS los dobleces (BendHelper de Player Animator): vale para las animaciones
// de todos los mods Comfy's, los emotes de Emotecraft y las de cualquier otro mod que use Player Animator.
// (Desde otros mods se usa a través de api.client.LimbBends)
public final class BendGate {
    // Los valores de serie, mientras no se haya cargado la config
    private static final double DEFAULT_MIN_DEGREES = 2.0;
    private static final double DEFAULT_FAR = 32.0;

    private static boolean looked;
    private static MethodHandle shadowsRendering;

    private BendGate() {
    }

    public static float filter(float rotation) {
        if (!bendsEnabled()) {
            return 0.0f;
        }
        if (Math.abs(rotation) < minBend()) {
            return 0.0f;
        }
        if (atmosphereShadows()) {
            return 0.0f;
        }
        LivingEntity entity = RenderTracker.entity();
        if (entity != null) {
            Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            if (camera.isInitialized() && entity.distanceToSqr(camera.getPosition()) > square(far())) {
                return 0.0f;
            }
        }
        return rotation;
    }

    // El doblez más pequeño que se dibuja (radianes) y la distancia máxima (bloques): opciones bendMinAngle y bendMaxDistance
    private static float minBend() {
        double degrees = CoreConfig.CLIENT_SPEC.isLoaded() ? CoreConfig.BEND_MIN_ANGLE.get() : DEFAULT_MIN_DEGREES;
        return (float) degrees * Mth.DEG_TO_RAD;
    }

    private static double far() {
        return CoreConfig.CLIENT_SPEC.isLoaded() ? CoreConfig.BEND_MAX_DISTANCE.get() : DEFAULT_FAR;
    }

    private static double square(double v) {
        return v * v;
    }

    // ¿Están activados los dobleces? (antes de cargar la config, sí)
    public static boolean bendsEnabled() {
        return !CoreConfig.CLIENT_SPEC.isLoaded() || CoreConfig.LIMB_BENDS.get();
    }

    // ¿Está Comfy's Atmosphere dibujando ahora las sombras de las entidades? (se pregunta por su nombre, sin depender de ese mod)
    private static boolean atmosphereShadows() {
        if (!looked) {
            looked = true;
            try {
                Class<?> type = Class.forName("com.comfyghoster.comfysatmosphere.shadow.EntityShadows");
                shadowsRendering = MethodHandles.publicLookup().findStatic(type, "isRendering", MethodType.methodType(boolean.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                shadowsRendering = null;
            }
        }
        if (shadowsRendering == null) {
            return false;
        }
        try {
            return (boolean) shadowsRendering.invokeExact();
        } catch (Throwable t) {
            shadowsRendering = null;
            return false;
        }
    }
}
