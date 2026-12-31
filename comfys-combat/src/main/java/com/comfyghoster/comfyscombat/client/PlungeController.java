package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.FistPayload;
import com.comfyghoster.comfyscombat.FistTargets;
import com.comfyghoster.comfyscombat.Fists;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// La estocada en picado con espada: en el aire, mirando bastante hacia abajo (plungeDegrees), el clic hace que el personaje
// agarre la espada con las dos manos y caiga en picado clavándola hacia abajo. Al tocar el suelo, o en cuanto tiene a alguien
// justo debajo, la espada se clava: el servidor golpea todo lo que haya debajo y alrededor y, si acierta, el personaje rebota
// hacia arriba con un mortal hacia atrás (como los demás martillazos; ver AirMoves.onBounce). La zambullida no hace daño de caída.
// Ir al agua, trepar, volar o soltar la espada la cancela
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class PlungeController {
    // Velocidad de bajada (bloques por tick; una caída normal llega a unos 3,9 como mucho) y cuánto se frena lo horizontal
    private static final double DIVE_SPEED = 1.1;
    private static final double HORIZONTAL_KEEP = 0.6;
    // Lo que tiene justo debajo para clavarle la espada sin esperar al suelo: radio y profundidad bajo los pies (bloques)
    private static final double BELOW_RADIUS = 0.7;
    private static final double BELOW_DEPTH = 0.6;
    // Ticks máximos cayendo antes de darlo por perdido (el servidor acepta hasta 120)
    private static final int MAX_TICKS = 100;

    private static boolean active;
    private static long startedAt;
    private static long ticks;
    // Al clavarla en algo en el aire, se queda en la pose esperando el rebote del servidor (como mucho WAIT_BOUNCE_TICKS)
    private static long landedAt = Long.MIN_VALUE / 2;
    private static boolean waitingBounce;
    private static final int WAIT_BOUNCE_TICKS = 5;

    private PlungeController() {
    }

    static boolean isActive() {
        return active;
    }

    // ¿Este clic es una estocada en picado? (en el aire, mirando bastante hacia abajo; con espada o, a mano, con el pie)
    static boolean wants(LocalPlayer player) {
        return Config.PLUNGE.get() && !active && !player.onGround() && player.getXRot() >= Config.PLUNGE_DEGREES.get()
                && Fists.kindOf(player.getMainHandItem()) != null
                && !com.comfyghoster.comfyscombat.Weapons.isToolOrShield(player.getMainHandItem()) && canKeep(player);
    }

    // ¿Este rebote es el de la estocada en picado? (lo pregunta AirMoves.onBounce). Si lo es, el rebote es el mortal hacia
    // atrás, con espada y a mano (el martillazo con el pie): lo pone FistController
    static boolean onBounce(LocalPlayer player) {
        if (ticks - landedAt > WAIT_BOUNCE_TICKS * 3L) {
            return false;
        }
        waitingBounce = false;
        landedAt = Long.MIN_VALUE / 2;
        return true;
    }

    private static boolean canKeep(LocalPlayer player) {
        return player.isAlive() && !player.isInWater() && !player.isSwimming() && !player.onClimbable() && !player.isPassenger()
                && !player.isFallFlying() && !player.getAbilities().flying && !player.isSleeping()
                && !MovementsCompat.isBusyInAir() && !com.comfyghoster.comfyscombat.Downed.isDowned(player);
    }

    static void start(LocalPlayer player) {
        active = true;
        startedAt = ticks;
        FistAnimator.playPlungeAir(player);
        send(FistAction.PLUNGE_START);
        dive(player);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            active = false;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        // Se clavó en algo en el aire y no llega el rebote (no acertó): fuera la pose
        if (waitingBounce && ticks - landedAt > WAIT_BOUNCE_TICKS) {
            waitingBounce = false;
            FistAnimator.stop(player);
        }
        if (!active) {
            return;
        }
        if (Fists.kindOf(player.getMainHandItem()) == null || !canKeep(player) || ticks - startedAt > MAX_TICKS) {
            cancel(player);
        } else if (player.onGround() || !FistTargets.findBelow(player, BELOW_RADIUS, BELOW_DEPTH).isEmpty()) {
            land(player);
        } else {
            dive(player);
        }
    }

    // Abajo, rápido y en línea recta
    private static void dive(LocalPlayer player) {
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x * HORIZONTAL_KEEP, Math.min(motion.y, -DIVE_SPEED), motion.z * HORIZONTAL_KEEP);
    }

    // La espada se clava: el servidor decide a quién alcanza y, si acierta, le manda el rebote (AirMoves.onBounce)
    private static void land(LocalPlayer player) {
        active = false;
        landedAt = ticks;
        // En el suelo: la espada clavada en el suelo. En el aire (sobre un enemigo): sigue en la pose esperando el rebote
        if (player.onGround()) {
            FistAnimator.playPlungeLand(player);
        } else {
            waitingBounce = true;
        }
        send(FistAction.PLUNGE_LAND);
    }

    // Se cancela: la pose se quita (y los demás dejan de verla)
    private static void cancel(LocalPlayer player) {
        active = false;
        FistAnimator.stop(player);
        send(FistAction.GUARD_STOP);
    }

    // Cayendo en picado no se dirige con las teclas: baja recto
    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (active) {
            event.getInput().forwardImpulse = 0.0f;
            event.getInput().leftImpulse = 0.0f;
        }
    }

    private static void send(FistAction action) {
        PacketDistributor.sendToServer(new FistPayload(action.ordinal(), 0, 0, -1));
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        active = false;
        waitingBounce = false;
        landedAt = Long.MIN_VALUE / 2;
    }
}
