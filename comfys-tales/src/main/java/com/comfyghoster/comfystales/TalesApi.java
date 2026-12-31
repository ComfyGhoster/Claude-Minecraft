package com.comfyghoster.comfystales;

import net.minecraft.server.level.ServerPlayer;

// Lo que pueden preguntarle a Comfy's Tales los otros mods de la serie, por reflexión (buscando esta clase por su nombre), así que
// ninguno depende de Tales para funcionar: NO cambiar el nombre de la clase ni de los métodos. (La parte del cliente:
// client.ClientRaces.creatingCharacter)
public final class TalesApi {
    private TalesApi() {
    }

    // Comfy's Cinematics: ¿aún tiene que crear su personaje? (al empezar el mundo: la caída del cielo espera a que lo haga)
    public static boolean needsCharacter(ServerPlayer player) {
        return ServerRaces.raceOf(player).isEmpty();
    }

    // Comfy's Climate: cuánto abriga la ropa que lleva puesta (la suma de los puntos de abrigo de cada prenda, ver Garments)
    public static int warmth(ServerPlayer player) {
        return Garments.warmthOf(ServerWardrobe.dataOf(player));
    }

    // Comfy's Climate: cuánto refresca la ropa que lleva puesta (puntos) y la sombra contra el sol de su sombrero (de 0 a 1)
    public static int cooling(ServerPlayer player) {
        return Garments.coolingOf(ServerWardrobe.dataOf(player));
    }

    public static float shade(ServerPlayer player) {
        return Garments.shadeOf(ServerWardrobe.dataOf(player));
    }

    // Comfy's Climate: las prendas que lleva puestas (sus nombres, como "straw_hat"; para saber cuáles refrescan o dan sombra)
    public static java.util.List<String> garments(ServerPlayer player) {
        return java.util.List.copyOf(ServerWardrobe.dataOf(player).equipped().values());
    }

    // Comfy's Climate: su raza ("human", "elf"...; vacío si aún no la ha elegido)
    public static String race(ServerPlayer player) {
        return ServerRaces.raceOf(player);
    }
}
