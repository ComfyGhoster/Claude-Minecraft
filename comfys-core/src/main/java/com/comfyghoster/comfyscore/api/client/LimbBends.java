package com.comfyghoster.comfyscore.api.client;

import com.comfyghoster.comfyscore.client.BendGate;

// API PÚBLICA de Comfy's Core (nombres estables: no renombrar). Los dobleces de codos y rodillas.
// Otros mods pueden llamarla directamente (si dependen de Core) o por reflexión con este nombre de clase (Companions y Tales lo hacen así
// para no depender de Core). Solo en el cliente
public final class LimbBends {
    private LimbBends() {
    }

    // ¿Están activados los dobleces (opción limbBends de comfyscore-client.toml)?
    public static boolean enabled() {
        return BendGate.bendsEnabled();
    }

    // El mismo filtro que se aplica a todos los dobleces de Player Animator: 0 si están apagados, si el doblez es diminuto, si el ser que
    // se dibuja está lejos o mientras se dibujan las sombras de Comfy's Atmosphere. Para dobleces que un mod haga por su cuenta (ropa...)
    public static float filter(float rotation) {
        return BendGate.filter(rotation);
    }
}
