package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;
import com.comfyghoster.comfysmovements.PlayerStates;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

// GATEAR con V: pulsar para tumbarse y otra vez para levantarse (o solo mientras se mantiene, según la configuración).
// Si al levantarse hay un techo bajo, Minecraft lo deja gateando hasta que haya sitio. En el agua, volando, montado
// o durmiendo deja de gatear solo
// (Antes estaba dentro de MovementController)
final class CrawlMove {
    private static boolean wasCrawlDown;
    // Para levantarse al recibir un golpe (cuándo sube el contador de golpe de Minecraft) y, con la tecla en modo mantener, si
    // hay que soltarla antes de poder tumbarse otra vez
    private static int lastHurtTime;
    private static boolean crawlNeedsRelease;
    // Para levantarse al empezar a correr o al saltar: cómo estaban las teclas el tick anterior (cuenta el momento de PULSARLAS, no
    // tenerlas mantenidas) y cuándo se pulsó "adelante" por última vez (dos veces seguidas = correr)
    private static boolean crawlSprintWasDown;
    private static boolean crawlJumpWasDown;
    private static boolean crawlForwardWasDown;
    private static long crawlForwardPressedAt = -100;

    private CrawlMove() {
    }

    static void reset() {
        wasCrawlDown = MovementController.CRAWL_KEY.isDown();
    }

    static void update(Minecraft mc, LocalPlayer player) {
        boolean crawling = PlayerStates.isCrawling(player);
        boolean keyDown = MovementController.CRAWL_KEY.isDown();
        boolean wanted = crawling;
        if (mc.screen == null) {
            if (Config.CRAWL_TOGGLE.get()) {
                if (keyDown && !wasCrawlDown) {
                    wanted = !crawling;
                }
            } else {
                wanted = keyDown;
            }
        }
        wasCrawlDown = keyDown;
        if (player.isInWater() || player.isInLava() || player.getAbilities().flying || player.isFallFlying()
                || player.isPassenger() || player.isSleeping() || !player.isAlive() || !Config.CRAWL.get()) {
            wanted = false;
        }
        // Hacer algo con las manos (golpear, picar, colocar...), usar un objeto (comer, beber, tensar el arco, cubrirse...) o
        // recibir un golpe le levanta. Con la tecla en modo "mantener", hay que soltarla y volver a pulsarla para tumbarse otra vez
        boolean hurtNow = player.hurtTime > lastHurtTime;
        lastHurtTime = player.hurtTime;
        if (crawling && Config.CRAWL_INTERRUPT.get() && (player.swinging || player.isUsingItem() || hurtNow)) {
            wanted = false;
            crawlNeedsRelease = true;
        }
        // Empezar a correr (pulsar la tecla de correr, o dos veces "adelante" seguidas, como en Minecraft) o saltar también le levanta.
        // Solo cuenta el momento de pulsarlas: si ya corría al tumbarse, seguir con la tecla mantenida no le levanta
        boolean sprintKey = mc.options.keySprint.isDown();
        boolean jumpKey = mc.options.keyJump.isDown();
        boolean forwardKey = mc.options.keyUp.isDown();
        boolean doubleTap = false;
        if (forwardKey && !crawlForwardWasDown) {
            // (con el reloj del mod: el del jugador vuelve a 0 al reaparecer y la primera pulsación contaba como doble)
            doubleTap = MovementController.now() - crawlForwardPressedAt <= 7;
            crawlForwardPressedAt = MovementController.now();
        }
        if (crawling && mc.screen == null && Config.CRAWL_CANCEL_ON_MOVE.get()
                && (sprintKey && !crawlSprintWasDown || jumpKey && !crawlJumpWasDown || doubleTap)) {
            wanted = false;
            crawlNeedsRelease = true;
        }
        crawlSprintWasDown = sprintKey;
        crawlJumpWasDown = jumpKey;
        crawlForwardWasDown = forwardKey;
        if (crawlNeedsRelease) {
            if (keyDown && !Config.CRAWL_TOGGLE.get()) {
                wanted = false;
            } else {
                crawlNeedsRelease = false;
            }
        }
        if (wanted == crawling) {
            return;
        }
        if (wanted) {
            // Tumbarse corta lo que estuviera haciendo
            SlideMove.end(player);
            DodgeMove.cancel();
            DashMove.cancelHandspring();
            WallRunController.stop(player);
            ClimbController.release(player);
        }
        PlayerStates.setCrawling(player, wanted);
        MovementController.perform(player, wanted ? Move.CRAWL : Move.CRAWL_END);
    }
}
