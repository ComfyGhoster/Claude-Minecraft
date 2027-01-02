package com.comfyghoster.comfyscombat;

import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.client.LegSweepEvents;
import com.comfyghoster.comfyscombat.client.SpinController;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

// Lo que pueden preguntarle a Comfy's Combat los otros mods de la serie. La llaman por reflexión (buscando esta clase por
// su nombre), así que ninguno depende de Combat para funcionar: NO cambiar el nombre de la clase ni de los métodos.
public final class CombatApi {
    private CombatApi() {
    }

    // Solo en el cliente. Comfy's Voice: ¿el jugador mantiene el botón de atacar para cargar el giro? (entonces no se
    // repite el gruñido de ataque mientras lo mantiene)
    public static boolean isChargingSpin() {
        return SpinController.isBusy();
    }

    // Solo en el servidor. Comfy's Tales: el estilo de combate a mano de un jugador ("default" o "agile": el ágil pelea con las
    // piernas: patadas, barridos y voltereta). Hay que mandarlo al entrar el jugador (no se guarda); un id que no existe
    // vale como "default". Comfy's Combat no sabe de razas: quien llama decide qué estilo corresponde a cada una
    public static void setFightingStyle(ServerPlayer player, String styleId) {
        Styles.set(player, Strike.Style.byId(styleId));
    }

    // Solo en el cliente. Comfy's Tales: recibir un aviso cada vez que un jugador (tú o los demás) hace un barrido de pierna,
    // para añadir efectos propios (p. ej. levantar hojas). El aviso lleva el jugador (Entity)
    public static void addLegSweepListener(Consumer<Entity> listener) {
        LegSweepEvents.add(listener);
    }

    // Solo en el cliente. Comfy's Voice: ¿el jugador pelea ahora a puñetazos (mano vacía o algo que no es un arma)? Entonces
    // mantener el botón de atacar no encadena golpes y no se repite el gruñido
    public static boolean fightsWithFists() {
        Minecraft mc = Minecraft.getInstance();
        // También con espada: sus combos dan un golpe por clic, igual que los puños
        return mc.player != null && Fists.kindOf(mc.player.getMainHandItem()) != null;
    }

    // Solo en el servidor. Comfy's Scary Monsters: el jugador se quita de encima al que se le ha subido, con el gesto del arma que lleva (lo ven
    // todos). Devuelve { ticks hasta que sale despedido, velocidad al frente, hacia arriba, hacia la izquierda }; en ese tick, shakeOffImpact
    public static double[] shakeOff(ServerPlayer player) {
        return ShakeOff.start(player);
    }

    public static void shakeOffImpact(ServerPlayer player, net.minecraft.world.entity.LivingEntity thrown) {
        ShakeOff.impact(player, thrown);
    }

    // Solo en el cliente. Comfy's Voice: ¿la voz de los ataques la pide cada golpe (ClientVoiceApi.strike)? Entonces no suena con el clic
    public static boolean strikesSpeak() {
        return com.comfyghoster.comfyscombat.client.StrikeVoice.ownsClicks();
    }
}
