package com.comfyghoster.comfysatmosphere.sky;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). En el mismo paquete que SkyExtras para usar lo que no es público
public final class DevSky {
    private DevSky() {
    }

    // Lanza unas cuantas estelas ya (una lluvia de estrellas a medio camino)
    public static void burst(int count) {
        for (int i = 0; i < count; i++) {
            SkyExtras.spawn(true, 7L);
            if (!SkyExtras.STREAKS.isEmpty()) {
                SkyExtras.Streak last = SkyExtras.STREAKS.get(SkyExtras.STREAKS.size() - 1);
                last.age = last.life * 0.4f;
            }
        }
    }
}
