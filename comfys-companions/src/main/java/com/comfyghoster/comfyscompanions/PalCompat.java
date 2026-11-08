package com.comfyghoster.comfyscompanions;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad con Player Animation Library (zigythebird) y su parche "More Rotation" (kltyton): con los dos instalados
// los gestos se reproducen con ellos y el codo se dobla de verdad (sin esconder ni redibujar el brazo).
// Esta clase NO toca ninguna clase de esas librerías: solo comprueba si están y reenvía a PalImpl. Así Companions funciona
// igual sin ellas (PalImpl no llega a cargarse nunca) y los gestos se hacen con Player Animator como siempre.
// Solo existe en el cliente.
public final class PalCompat {
    private static Boolean installed;
    private static boolean failed;

    private PalCompat() {
    }

    // ¿Están las dos librerías? (se mira una vez)
    private static boolean isInstalled() {
        if (installed == null) {
            ModList mods = ModList.get();
            installed = mods.isLoaded("player_animation_library") && mods.isLoaded("playeranimationlibrarymorerotation");
        }
        return installed && !failed;
    }

    // ¿Se usan ahora las librerías nuevas para los gestos?
    public static boolean enabled() {
        return isInstalled() && Config.GESTURE_USE_PAL.get();
    }

    // Reproduce el gesto con la librería. false = no se ha podido (entonces se hace con Player Animator)
    public static boolean play(AbstractClientPlayer player, Gesture gesture, float speed) {
        if (!enabled()) {
            return false;
        }
        try {
            return PalImpl.play(player, gesture, speed);
        } catch (Throwable error) {
            disable(error);
            return false;
        }
    }

    // Cada tick: quita el modificador de velocidad cuando el gesto ha acabado
    public static void tick(AbstractClientPlayer player) {
        if (!isInstalled()) {
            return;
        }
        try {
            PalImpl.tick(player);
        } catch (Throwable error) {
            disable(error);
        }
    }

    // Si algo falla (otra versión de la librería, por ejemplo) se apaga la compatibilidad y se avisa una vez en el log
    private static void disable(Throwable error) {
        if (!failed) {
            failed = true;
            ComfysCompanions.LOGGER.warn("Los gestos con Player Animation Library fallaron; se usan los gestos de Player Animator", error);
        }
    }
}
