package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// FLOTAR UN INSTANTE EN LO ALTO DEL SALTO (escrito desde cero para Comfy's Movements, 2026-12-22): para que el salto no se sienta tan rápido.
// Justo en el punto más alto (cuando la velocidad vertical llega a ~0) la gravedad baja mucho unos pocos ticks (de serie 200 ms) y vuelve
// poco a poco a la normal; luego se cae como siempre.
//  - LA ALTURA NO CAMBIA: la gravedad solo se rebaja DESPUÉS del tick en que se alcanza la cima, así que no se sube ni un pelo más (un salto
//    sigue subiendo 1,25 bloques: no deja subir a sitios nuevos). Lo que crece es el tiempo en el aire (~2 ticks, 100 ms)
//  - LA DISTANCIA TAMPOCO (opción jumpHangKeepDistance): mientras flota, el aire frena un poco el avance, lo justo para que un salto
//    corriendo llegue igual de lejos que en vanilla (si no, ganaría ~0,6 bloques y se saltarían huecos de 5)
//  - Solo en saltos de verdad (desde el suelo con la tecla de saltar); el doble salto NO flota (antes sí, con la opción jumpHangDoubleJump,
//    que se quitó el 2026-12-24 a petición del usuario). Nunca en el agua, la
//    lava, escaleras o enredaderas, con élitros, volando, montado, con levitación o caída lenta, ni durante el dash, el esquive, el
//    deslizamiento, la valla, las paredes o cualquier otro movimiento de Movements. Si se choca con el techo, tampoco
// El movimiento del jugador lo calcula su propio cliente (el servidor acepta la posición), así que esto va solo en el cliente, para el
// jugador propio: el servidor no lo corrige ("moved wrongly" no sale; comprobado en DevHangTest) y los demás lo ven tal cual se mueve
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class JumpHang {
    // Por debajo de esto (bloques por tick) se considera que ya está en la cima
    private static final double APEX_SPEED = 0.03;
    // Al despegar, la velocidad hacia arriba mínima para que cuente como salto (un salto normal sale con 0,42)
    private static final double MIN_LAUNCH_SPEED = 0.2;
    // El freno del avance por cada tick flotando (con jumpHangKeepDistance): con 4 ticks deja la distancia de un salto corriendo como en vanilla
    private static final double AIR_BRAKE = 0.88;
    // Los ticks de referencia para AIR_BRAKE (si se flota más o menos tiempo, el freno se reparte para que el total sea parecido)
    private static final int AIR_BRAKE_TICKS = 4;

    // CON EL TRIDENTE no flota: al revés, desde la cima cae con algo más de gravedad hasta la altura de la que saltó, para poder encadenar saltos
    // rápido (2027-01-01, a petición). Más abajo de ahí cae como siempre
    private static final double TRIDENT_GRAVITY = 2.2;

    private enum Phase { NONE, RISING, HANG, DROP }

    private static Phase phase = Phase.NONE;
    // Ticks ya flotando y los que dura este (según la opción)
    private static int hangTick;
    private static int hangLength;
    private static boolean wasOnGround = true;
    // La altura desde la que saltó (la del último suelo)
    private static double launchY;
    // Para las pruebas: si no es null, manda sobre la opción jumpHang
    static Boolean devEnabled;

    private JumpHang() {
    }

    // El doble salto acaba de impulsar al jugador hacia arriba (DoubleJumpMove): ese arco NO flota (2026-12-24, a petición: solo flota el
    // primer salto). Si el primer salto aún iba subiendo o flotando, se corta aquí; al volver a tocar el suelo, el siguiente salto flota otra vez
    static void onDoubleJump() {
        phase = Phase.NONE;
    }

    // ¿Está flotando ahora en lo alto del salto? (para MovementsClientApi)
    static boolean isHanging() {
        return phase == Phase.HANG;
    }

    // Cuánto le queda de flotar (1 al empezar, 0 al acabar o sin flotar)
    static float hangAmount() {
        return phase == Phase.HANG && hangLength > 0 ? 1.0f - hangTick / (float) hangLength : 0.0f;
    }

    private static boolean enabled() {
        if (devEnabled != null) {
            return devEnabled;
        }
        return Config.CLIENT_SPEC.isLoaded() && Config.JUMP_HANG.get();
    }

    // Justo después de que el jugador se mueva este tick (y Minecraft le aplique la gravedad para el siguiente)
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) {
            return;
        }
        boolean onGround = player.onGround();
        boolean launched = wasOnGround && !onGround;
        wasOnGround = onGround;
        if (onGround) {
            launchY = player.getY();
        }
        // (con el doble salto ya hecho en este vuelo, no flota nada hasta volver al suelo: DoubleJumpMove lo olvida al aterrizar)
        if (!enabled() || onGround || !allowed(player) || DoubleJumpMove.isUsed()) {
            phase = Phase.NONE;
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        // Despegue: un salto de verdad (la tecla de saltar) desde el suelo
        if (launched && motion.y > MIN_LAUNCH_SPEED && player.input.jumping) {
            phase = Phase.RISING;
        }
        // Con el techo encima (la velocidad se cortó al chocar) no flota pegado a él
        if (player.verticalCollision && phase != Phase.NONE) {
            phase = Phase.NONE;
            return;
        }
        switch (phase) {
            case RISING -> {
                if (motion.y <= APEX_SPEED) {
                    if (TridentJump.carries(player)) {
                        phase = Phase.DROP;
                        return;
                    }
                    // En la cima. Este tick NO se toca: la gravedad de ahora decide el último tramo de subida; desde el siguiente ya baja
                    phase = Phase.HANG;
                    hangTick = 0;
                    hangLength = Math.max(1, Math.round(Config.JUMP_HANG_MILLIS.get() / 50.0f));
                }
            }
            case HANG -> {
                hangTick++;
                // La gravedad que queda: muy poca al principio y vuelve suave a la normal (curva cuadrática)
                double start = Config.JUMP_HANG_GRAVITY.get();
                double k = (hangTick - 1) / (double) hangLength;
                double kept = start + (1.0 - start) * k * k;
                // Minecraft ya restó la gravedad entera (y la multiplicó por 0,98): se devuelve la parte que no toca
                double refund = player.getGravity() * (1.0 - kept) * 0.98;
                double brake = Config.JUMP_HANG_KEEP_DISTANCE.get() ? Math.pow(AIR_BRAKE, AIR_BRAKE_TICKS / (double) hangLength) : 1.0;
                player.setDeltaMovement(motion.x * brake, motion.y + refund, motion.z * brake);
                if (hangTick >= hangLength) {
                    phase = Phase.NONE;
                }
            }
            case DROP -> {
                if (player.getY() <= launchY || !TridentJump.carries(player)) {
                    phase = Phase.NONE;
                } else {
                    player.setDeltaMovement(motion.x, motion.y - player.getGravity() * (TRIDENT_GRAVITY - 1.0), motion.z);
                }
            }
            default -> {
            }
        }
    }

    // ¿Tiene sentido flotar ahora? (lo mismo que pide cualquier movimiento, y además sin efectos que cambien la caída ni otro movimiento)
    private static boolean allowed(LocalPlayer player) {
        if (!MovementController.canMove(player) || player.isNoGravity() || player.hasEffect(MobEffects.LEVITATION)
                || player.hasEffect(MobEffects.SLOW_FALLING) || player.getAbilities().flying) {
            return false;
        }
        if (SlideMove.isSliding() || DodgeMove.isDodging() || MovementController.diving || DashMove.airDashedRecently() || ClimbController.isClimbing()
                || WallRunController.isRunning() || WallSlideController.isSliding()) {
            return false;
        }
        // Con una animación de Movements puesta, solo si es la de un salto, el doble salto o caer
        Move move = MoveAnimator.current(player);
        if (move == null || TridentJump.chains(player, move)) {
            return true;
        }
        return switch (move) {
            case JUMP_STAND, JUMP_WALK, JUMP_RUN, JUMP_FLIP, JUMP_STAND_MIRROR, JUMP_WALK_MIRROR, JUMP_RUN_MIRROR, JUMP_MARIO, JUMP_STAR,
                    JUMP_CHEER, DOUBLE_JUMP, FALLING, FALL_GLIDE -> true;
            default -> false;
        };
    }
}
