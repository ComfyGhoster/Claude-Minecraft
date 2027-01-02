package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

// API PÚBLICA DE CLIENTE de Comfy's Movements: lo que otros mods (Comfy's Animations, Combat, First Person, Tales...) pueden preguntarle o
// pedirle. Solo en el cliente. Estos nombres y firmas son ESTABLES: no se renombran ni se quitan (otros mods los buscan por reflexión,
// para no depender de Movements). Todo lo demás del paquete es interno y puede cambiar.
// Para el servidor está com.comfyghoster.comfysmovements.MovementsApi
public final class MovementsClientApi {
    private MovementsClientApi() {
    }

    // ---- Estado de un jugador cualquiera (el propio o los que se ven)

    // ¿Tiene puesta ahora una animación de movimiento de Movements (dash, esquive, voltereta, paredes, aterrizaje...)?
    public static boolean isAnimating(AbstractClientPlayer player) {
        return MoveAnimator.isAnimating(player);
    }

    // ¿Está en pleno dash, esquive, bola o trasero al suelo? (Animations aparta la postura de tensar el arco para que se vea)
    public static boolean isDashing(AbstractClientPlayer player) {
        return MoveAnimator.isDashing(player);
    }

    // ¿Está gateando (con la animación de gateo)?
    public static boolean isCrawling(AbstractClientPlayer player) {
        return CrawlAnimator.isAnimating(player);
    }

    // PARA COMFY'S ANIMATIONS (por su nombre: no cambiar): cuánto le cuesta nadar ahora (0 a 1), contra la corriente o subiendo desde lo hondo
    public static float swimEffort(AbstractClientPlayer player) {
        return WaterPush.effort(player);
    }

    // ¿Está nadando con la animación de nado de Movements?
    public static boolean isSwimming(AbstractClientPlayer player) {
        return SwimAnimator.isAnimating(player);
    }

    // ¿Va "corriendo rápido" (la carrera de dibujo animado de Movements)? Animations le pone los brazos de dibujo animado
    public static boolean isFastSprinting(AbstractClientPlayer player) {
        return FastSprint.isFast(player);
    }

    // ¿Tiene hambre? Para el jugador propio lo sabe el cliente; para los demás, lo que avisa el servidor de Movements (Minecraft no lo
    // manda). Animations lo usa para la cojera por hambre
    public static boolean isHungry(Player player) {
        if (player instanceof LocalPlayer local) {
            return local.getFoodData().getFoodLevel() <= 6;
        }
        return OtherPlayersHunger.isHungry(player);
    }

    // ¿Le deja Movements correr aunque tenga hambre (opción hungrySprint)? Combat lo pregunta para cargar ataques corriendo
    public static boolean canSprintHungry(LocalPlayer player) {
        return HungrySprint.allows(player);
    }

    // ¿Dibuja Movements sus propias animaciones de caída y aterrizaje (opción fallAnimations)? Entonces Animations no hace su sacudida
    // tras una caída fuerte (si no, saldrían las dos)
    public static boolean animatesLandings() {
        return !Config.CLIENT_SPEC.isLoaded() || Config.FALL_ANIMATIONS.get();
    }

    // PARA COMFY'S COMBAT (por su nombre: no cambiar), que pone la otra mano en el asta. Saltando con el tridente: el giro de más del asta en la mano
    // { x, y, z, w } y los píxeles que ha resbalado hacia las puntas, si es el doble salto (1) o la pértiga (0), los ticks que lleva y los grados que baja la vista; null si no está en ese salto
    public static float[] tridentJump(net.minecraft.client.player.AbstractClientPlayer player, boolean firstPerson) {
        return TridentJump.inHand(player, firstPerson);
    }

    // ---- Solo el jugador propio (el que se controla)

    // Cuándo fue su último dash en el agua (System.currentTimeMillis; muy antiguo si no hubo). First Person lo usa para la brazada
    public static long lastSwimDashMillis() {
        return SwimController.lastDashMillis();
    }

    // ¿Está aturdido tras un aterrizaje muy fuerte (no puede moverse un momento)?
    public static boolean isStunned() {
        return MovementController.isStunned();
    }

    // ¿Está haciendo la voltereta de rebote (tras golpear desde arriba)?
    public static boolean isBounceFlipping() {
        return MovementController.isBounceFlipping();
    }

    // ¿Está deslizándose (slide)?
    public static boolean isSliding() {
        return MovementController.isSliding();
    }

    // ¿Está colgado de una pared, corriendo por ella o resbalando por ella?
    public static boolean isOnWall() {
        return ClimbController.isClimbing() || WallRunController.isRunning() || WallSlideController.isSliding();
    }

    // ¿Está flotando ahora en lo alto del salto (JumpHang)? Y cuánto le queda (1 al empezar a flotar, 0 al acabar o si no flota)
    public static boolean isJumpHanging() {
        return JumpHang.isHanging();
    }

    public static float jumpHangAmount() {
        return JumpHang.hangAmount();
    }

    // Aturde al jugador propio como tras un aterrizaje muy fuerte
    public static void startStun(LocalPlayer player) {
        MovementController.startStun(player);
    }

    // ¿Están listos el dash y el esquive (sin cooldown)?
    public static boolean dashReady() {
        return MovementController.dashCooldown().isReady(MovementController.now());
    }

    public static boolean dodgeReady() {
        return MovementController.dodgeCooldown().isReady(MovementController.now());
    }

    // Cuántos grados baja la vista en primera persona ahora mismo por un movimiento (el doble salto con el tridente); 0 = nada
    public static float viewDrop(float partialTick) {
        return MoveCamera.viewDrop(partialTick);
    }
}
