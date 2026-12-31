package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;
import com.comfyghoster.comfysmovements.PlayerStates;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

// EL DESLIZAMIENTO (slide): al pulsar agacharse mientras corre por el suelo. Sale con la velocidad que llevaba (o la del config, si es
// mayor) en la dirección en la que iba. Como en Fortnite: soltar la tecla NO lo detiene; cuesta abajo coge velocidad
// (Antes estaba dentro de MovementController)
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
final class SlideMove {
    // Se frena un poco cada tick y termina al bajar de esta velocidad
    private static final double SLIDE_DECAY = 0.9;
    private static final double SLIDE_MIN_SPEED = 0.2;
    // Acaba de terminar una bajada: en llano se frena rápido (SLIDE_STOP_DECAY) en vez de seguir deslizando
    private static final double SLIDE_STOP_DECAY = 0.78;
    private static final int SLIDE_DOWNHILL_GRACE_TICKS = 6;
    private static final double SLIDE_DOWNHILL_MIN_SPEED = 0.4;
    private static final double SLIDE_DOWNHILL_MAX_SPEED = 0.85;
    private static final double SLIDE_DOWNHILL_BOOST = 1.02;

    // Deslizamiento en curso (null = ninguno)
    private static Vec3 slideDirection;
    private static long slideStartedAt;
    // Espacio durante el deslizamiento (para terminarlo al pulsarlo, no al mantenerlo)
    private static boolean slideJumpWasDown = true;
    private static double slideSpeed;
    private static long slideReadyAt;
    // Bajando (cuesta, escalón o caída) mientras se desliza: hasta qué tick cuenta como 'bajando' (un margen para los baches) y los
    // ticks que lleva deslizándose en llano (solo esos gastan la duración)
    private static long slideDownhillUntil;
    private static long slideFlatTicks;
    private static double slideLastY;
    private static boolean slideWasDownhill;
    // EL FRENADO FINAL: al agotarse el deslizamiento sigue resbalando un poco más mientras pierde la velocidad que le queda, y entonces se
    // levanta. Ticks que lleva frenando (0 = aún no) y la velocidad con la que empezó a frenar
    private static int brakeTicks;
    private static double brakeFrom;
    private static long brakeStartedAt;
    // Tras frenar del todo, los ticks que tarda en levantarse: mientras, las teclas de andar recuperan su fuerza poco a poco
    private static final int GET_UP_TICKS = 7;
    private static long gotStoppedAt = -100;
    // Más despacio que esto ya no "resbala": frenando, un bache no le hace volver a coger velocidad
    private static final double SLIDE_REGAIN_SPEED = 0.12;

    private SlideMove() {
    }

    // Al reaparecer: se olvida (sin avisar a nadie: es un jugador nuevo)
    static void reset() {
        slideDirection = null;
    }

    static boolean isSliding() {
        return slideDirection != null;
    }

    static double speedNow() {
        return slideSpeed;
    }

    // wasSprinting: si corría el tick anterior (al pulsar agacharse, Minecraft ya ha dejado de correr)
    static void trySlide(LocalPlayer player, boolean wasSprinting) {
        long ticks = MovementController.now();
        if (!Config.SLIDE.get() || slideDirection != null || DodgeMove.isDodging() || ticks < slideReadyAt
                || !MovementController.canMove(player) || !player.onGround() || !(wasSprinting || player.isSprinting())) {
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        Vec3 horizontal = new Vec3(motion.x, 0.0, motion.z);
        slideDirection = horizontal.lengthSqr() > 1.0E-4 ? horizontal.normalize() : MovementController.forward(player);
        slideSpeed = Math.max(Config.SLIDE_SPEED.get(), horizontal.length());
        slideStartedAt = ticks;
        slideJumpWasDown = Minecraft.getInstance().options.keyJump.isDown();
        slideDownhillUntil = 0;
        slideWasDownhill = false;
        slideFlatTicks = 0;
        brakeTicks = 0;
        slideLastY = player.getY();
        DashMove.cancelHandspring();
        // Encoge al jugador para que quepa por huecos de 1 bloque mientras se desliza (el servidor hace lo mismo al recibir SLIDE)
        PlayerStates.setSliding(player, true);
        player.setDeltaMovement(slideDirection.x * slideSpeed, motion.y, slideDirection.z * slideSpeed);
        MovementController.perform(player, Move.SLIDE);
    }

    // Mientras se desliza: mantiene la velocidad frenándola poco a poco. Termina al agotarse (en llano), al SALTAR (el salto conserva el
    // impulso), al chocar o al dejar de poder moverse (agua, escalera...). Mientras baja bloques (una montaña, escalones, una caída)
    // no se detiene y además no se frena: así se puede bajar una montaña entera deslizándose
    static void updateSlide(LocalPlayer player) {
        if (slideDirection == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        long ticks = MovementController.now();
        boolean jumpDown = mc.options.keyJump.isDown();
        boolean jumped = jumpDown && !slideJumpWasDown && mc.screen == null && ticks - slideStartedAt > 1;
        slideJumpWasDown = jumpDown;
        if (jumped && !player.horizontalCollision && MovementController.canMove(player)) {
            // SALTAR DESLIZÁNDOSE: un pequeño impulso hacia delante (la velocidad del deslizamiento más un empujón, en su dirección)
            double push = slideSpeed + Config.SLIDE_JUMP_BOOST.get();
            Vec3 dir = slideDirection;
            Vec3 m = player.getDeltaMovement();
            end(player);
            player.setDeltaMovement(dir.x * push, player.onGround() ? Math.max(m.y, 0.42) : m.y, dir.z * push);
            return;
        }
        if (jumped || player.horizontalCollision || !MovementController.canMove(player)) {
            end(player);
            return;
        }
        boolean descending = !player.onGround() || player.getY() < slideLastY - 0.02;
        slideLastY = player.getY();
        if (descending && (brakeTicks == 0 || slideSpeed >= SLIDE_REGAIN_SPEED)) {
            brakeTicks = 0;
            slideDownhillUntil = ticks + SLIDE_DOWNHILL_GRACE_TICKS;
            slideWasDownhill = true;
        }
        if (ticks < slideDownhillUntil) {
            // Cuesta abajo: coge algo de velocidad (como en Fortnite), sin pasar del máximo
            slideSpeed = Math.min(SLIDE_DOWNHILL_MAX_SPEED, Math.max(slideSpeed, SLIDE_DOWNHILL_MIN_SPEED) * SLIDE_DOWNHILL_BOOST);
        } else if (brakeTicks > 0) {
            // Frenando: pierde la misma velocidad en cada tick (como el roce del suelo) hasta pararse
            int total = (int) Math.round(Config.SLIDE_BRAKE_SECONDS.get() * 20.0);
            if (++brakeTicks >= total) {
                gotStoppedAt = ticks;
                end(player);
                return;
            }
            slideSpeed = brakeFrom * (1.0 - brakeTicks / (double) total);
        } else {
            // En llano se frena poco a poco y acaba al agotarse la duración o la velocidad
            slideFlatTicks++;
            // (tras bajar una montaña y tocar suelo firme, se detiene deprisa)
            slideSpeed *= slideWasDownhill ? SLIDE_STOP_DECAY : SLIDE_DECAY;
            if (slideFlatTicks >= Config.toTicks(Config.SLIDE_MAX_SECONDS.get()) || slideSpeed < SLIDE_MIN_SPEED) {
                if (Config.SLIDE_BRAKE_SECONDS.get() < 0.1) {
                    end(player);
                    return;
                }
                // Aún lleva velocidad: no se levanta de golpe, empieza el frenado
                brakeTicks = 1;
                brakeFrom = slideSpeed;
                brakeStartedAt = ticks;
            }
        }
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(slideDirection.x * slideSpeed, motion.y, slideDirection.z * slideSpeed);
    }

    // Frenando, las teclas de andar también pierden fuerza: si no, con W pulsada los pasos se suman al deslizamiento y nunca llega a pararse
    // (no llega a cero: Minecraft creería que ha soltado la tecla y dejaría de correr)
    @SubscribeEvent
    static void onInput(MovementInputUpdateEvent event) {
        if (slideDirection != null && brakeTicks > 0 && brakeFrom > 0.0) {
            float k = Math.max(0.02f, (float) (slideSpeed / brakeFrom));
            event.getInput().forwardImpulse *= k;
            event.getInput().leftImpulse *= k;
            return;
        }
        long up = MovementController.now() - gotStoppedAt;
        if (up >= 0 && up < GET_UP_TICKS && !event.getInput().jumping) {
            float k = 0.1f + 0.9f * up / GET_UP_TICKS;
            event.getInput().forwardImpulse *= k;
            event.getInput().leftImpulse *= k;
        }
    }

    static void end(LocalPlayer player) {
        if (slideDirection == null) {
            return;
        }
        slideDirection = null;
        // (la espera cuenta desde que se agotó, no desde que acabó de frenar: deslizarse otra vez no tarda más que antes)
        slideReadyAt = (brakeTicks > 0 ? brakeStartedAt : MovementController.now()) + Config.toTicks(Config.SLIDE_COOLDOWN_SECONDS.get());
        // Vuelve a su tamaño (si se ha quedado bajo un hueco, gateando) y avisa al servidor y a los demás
        PlayerStates.setSliding(player, false);
        MovementController.perform(player, Move.SLIDE_END);
    }
}
