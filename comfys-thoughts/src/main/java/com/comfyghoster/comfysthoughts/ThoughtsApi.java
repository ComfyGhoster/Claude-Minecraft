package com.comfyghoster.comfysthoughts;

// Puerta de entrada para que OTROS mods hablen con Comfy's Thoughts sin depender de él al compilar:
// Comfy's Voice la busca por su nombre (con reflexión) solo si Thoughts está instalado.
// Si cambias el nombre de esta clase o de sus métodos, hay que cambiarlo también en Comfy's Voice (ThoughtsCompat).
// Solo debe llamarse desde el cliente.
public final class ThoughtsApi {
    private ThoughtsApi() {
    }

    // Se llama cada vez que el jugador ataca (clic o botón mantenido), ANTES de que Voice reproduzca su gruñido.
    // Devuelve true si ahora suena (o acaba de empezar) un grito de combate de Thoughts: en ese caso Voice no debe
    // reproducir su sonido de ataque para que no suenen dos voces a la vez
    public static boolean onAttackClick() {
        return ThoughtTriggers.onAttack();
    }

    // Lo llama Comfy's Tales (con reflexión) cuando sabe cómo es tu personaje: false = sin voz (de momento, un personaje de mujer:
    // aún no hay voz femenina grabada). Sin voz no suenan los pensamientos (los textos que manda Companions sí se ven)
    public static void setVoiced(boolean voiced) {
        ThoughtManager.setVoiced(voiced);
    }

    // Lo llama Comfy's Tales (con reflexión) cada tick: el texto de la frase que está sonando ahora, o null si no suena ninguna. Con él
    // mueve la boca del personaje al ritmo de la frase
    public static String speakingText() {
        return ThoughtManager.speakingText();
    }

    // Lo llama Comfy's Companions (con reflexión) cuando el jugador grita una orden ("Come on", "Go away"):
    // corta el pensamiento que esté sonando y no deja empezar otro durante "blockTicks" ticks (20 = 1 s)
    public static void yieldTo(int blockTicks) {
        ThoughtManager.yieldTo(blockTicks);
    }

    // Lo llama Comfy's Companions cuando habla Asha (no el jugador): no corta ningún pensamiento en curso y deja pasar
    // siempre la herramienta rota; solo evita que empiecen pensamientos normales mientras ella habla
    public static void yieldSoft(int blockTicks) {
        ThoughtManager.yieldSoft(blockTicks);
    }

    // Lo llama Comfy's Companions: un pensamiento SOLO DE TEXTO (sin audio ni efectos de cine) con el estilo del subtítulo
    // de Thoughts, durante "durationTicks" ticks. Ej.: "Sientes que Asha está cerca". Si suena un pensamiento, espera a que acabe
    public static void showText(net.minecraft.network.chat.Component text, int durationTicks) {
        ThoughtManager.showText(text, durationTicks);
    }

    // Lo llama Comfy's Cinematics (con reflexión) al empezar la cinemática de entrada al mundo: suena la frase de bienvenida
    // (JOIN_WORLD) acompañando a la animación. Con Cinematics instalado, Thoughts ya no la lanza por su cuenta al entrar
    public static void playJoinWorld() {
        ThoughtTriggers.cancelJoin();
        ThoughtManager.forceUnlessOff(Thought.JOIN_WORLD);
    }

    // Lo llama Comfy's Cinematics al empezar la cinemática de reaparecer: suena la frase de reaparición (RESPAWN). Con Cinematics
    // instalado, Thoughts ya no la lanza por su cuenta al reaparecer
    public static void playRespawn() {
        ThoughtTriggers.cancelRespawn();
        ThoughtManager.forceUnlessOff(Thought.RESPAWN);
    }
}