package com.comfyghoster.comfysmovements;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;

// Lo que otros mods de la serie pueden pedirle a Comfy's Movements (lo usan por reflexión, así que no cambiar los nombres
// ni los parámetros de estos métodos):
// - Comfy's Scary Monsters: el salto de un zombi se esquiva con E
public final class MovementsApi {
    private MovementsApi() {
    }

    // ¿Está tensando un arco, cargando una ballesta o apuntando con un tridente (de Minecraft o de otro mod)? Esquivar y correr no se lo quitan
    public static boolean isDrawing(Player player) {
        if (!player.isUsingItem()) {
            return false;
        }
        UseAnim anim = player.getUseItem().getUseAnimation();
        return anim == UseAnim.BOW || anim == UseAnim.CROSSBOW || anim == UseAnim.SPEAR;
    }

    // Comfy's Combat: un bloqueo perfecto (el golpe llega justo al levantar la guardia) congela el entorno como un esquive perfecto
    // (zona lenta y "¡Esquivado!", con el mismo cooldown de la zona), SIN mover al jugador
    public static void perfectBlock(ServerPlayer player) {
        SlowMotion.perfectDodge(player);
    }

    // Lo mismo, eligiendo si sale el "¡Esquivado!" (text)
    public static void perfectBlock(ServerPlayer player, boolean text) {
        SlowMotion.perfectDodge(player, text);
    }

    // Algo "golpea" al jugador sin hacer daño normal (p. ej. un zombi que se le tira encima). Si el jugador está esquivando
    // en ese momento, devuelve true (y si es justo a tiempo, cuenta como esquive perfecto: cámara lenta y "¡Esquivado!")
    public static boolean tryDodge(ServerPlayer player) {
        return ServerDodge.tryDodge(player);
    }

    // Comfy's Thoughts (solo cliente) lo pregunta por reflexión: píxeles de interfaz que ocupa una barra de Movements desde el borde de
    // abajo de la pantalla, para subir sus subtítulos y no taparla. La única que había (el agarre de la escalada) se quitó: siempre 0.
    // Se conserva para que las versiones de Thoughts que lo buscan sigan funcionando (y sin llamar a nada del cliente: esta clase
    // también se carga en el servidor)
    public static int hudBarHeight() {
        return 0;
    }
}
