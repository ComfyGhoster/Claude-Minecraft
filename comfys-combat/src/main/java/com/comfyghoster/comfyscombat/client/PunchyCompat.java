package com.comfyghoster.comfyscombat.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Compatibilidad con Punchy Moves (opción punchyAttacks). Punchy anima el ataque cuando se hace clic: se engancha al principio del ataque de
// Minecraft y suma uno a un contador (PlayerAnimationEngine.primaryActionTrigger), y al dibujar al jugador, si el contador cambió, empieza
// su animación de ataque. Pero se aparta en cuanto otra animación de Player Animator mueve el torso o las piernas: con las de aquí encima,
// su ataque no se veía. Con la opción (y Punchy instalado), cada golpe se anima de una de tres maneras:
// - PUNCHY: los puñetazos y tajos normales de los combos, en el suelo. Aquí no hay animación (solo la estela, el daño y la pausa de
//   impacto) y es Punchy quien anima el golpe
// - ARMS: los mismos golpes en el aire o los sueltos según hacia dónde se mira (el espadazo en diagonal, el de saltar y atacar...), que
//   Punchy no tiene: los brazos son los de aquí y el resto del cuerpo sigue con Punchy (salto, caída...)
// - COMBAT: las patadas y los golpes especiales (saltos, picados, volteretas, giros) y los del agua: la animación de aquí entera
// Y para que no se corte su animación (dura unos 16 ticks y los combos de aquí encadenan cada 4-7):
// - el clic ya no la empieza: se deshace lo que sumó Punchy al hacer clic y se suma justo cuando empieza de verdad cada golpe (un clic
//   durante un golpe se queda en cola y la animación empezaba antes de tiempo)
// - en ese modo los golpes PUNCHY no encadenan el siguiente hasta que su animación ha hecho el golpe (punchyAttackPace)
// Todo por reflexión: si Punchy cambia por dentro, solo se deja de controlar el contador (sus ataques se siguen viendo)
// Solo para tu personaje: los golpes de los demás jugadores siguen con la animación de aquí (Punchy no sabe de sus clics)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
final class PunchyCompat {
    enum Mode { PUNCHY, ARMS, COMBAT }

    // Lo que dura la animación de ataque de Punchy (paquete Fluid & Foolish): el puñetazo 0,79 s y el espadazo 0,83 s
    private static final double PUNCH_TICKS = 16.0;
    private static final double SWORD_TICKS = 17.0;

    private static Boolean present;
    private static boolean resolved;
    private static Field counter;
    private static Method trigger;
    // El contador de Punchy al empezar el tick (lo que sume un clic después se deshace)
    private static int lastSeen;

    private PunchyCompat() {
    }

    // ¿Está Punchy y se le dejan los ataques?
    static boolean active() {
        if (present == null) {
            present = ModList.get().isLoaded("punchy_moves");
        }
        return present && Config.PUNCHY_ATTACKS.get();
    }

    // Cómo se anima este golpe (combo -1 = golpe suelto)
    static Mode modeFor(AbstractClientPlayer player, Strike strike, int combo) {
        if (!active() || player != Minecraft.getInstance().player || WaterCombat.isKick(strike) || strike.isFlow() || strike.isShake()) {
            return Mode.COMBAT;
        }
        // Nadando, los golpes del agua son de aquí (solo brazos, sobre la pose de nado)
        if (WaterCombat.fighting(player) && Strike.isWaterCombo(combo)) {
            return Mode.COMBAT;
        }
        // Agachado o gateando, las animaciones propias de esa pose (LowStance): Punchy no las tiene
        if (LowStance.forStrike(player, strike) != LowStance.Mode.NONE) {
            return Mode.COMBAT;
        }
        boolean basic = switch (strike.power) {
            case NORMAL, FINISHER, SLASH, HEAVY, STAB, FLURRY -> true;
            default -> false;
        };
        if (!basic) {
            return Mode.COMBAT;
        }
        // En el aire o los golpes sueltos según hacia dónde se mira: Punchy no tiene esos ataques
        if (!player.onGround() || Strike.isSingleCombo(combo)) {
            return Mode.ARMS;
        }
        return Mode.PUNCHY;
    }

    // Ticks desde que empieza un golpe PUNCHY hasta poder lanzar el siguiente
    static int paceTicks(Strike strike) {
        double length = strike.kind == Strike.Kind.SWORD ? SWORD_TICKS : PUNCH_TICKS;
        return (int) Math.round(length * Config.PUNCHY_ATTACK_PACE.get());
    }

    // ¿Está Punchy Moves instalado? (aunque no anime los ataques: su andar y sus saltos se respetan)
    static boolean installed() {
        if (present == null) {
            present = ModList.get().isLoaded("punchy_moves");
        }
        return present;
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            Class<?> engine = Class.forName("punchymoves.client.PlayerAnimationEngine");
            counter = engine.getDeclaredField("primaryActionTrigger");
            counter.setAccessible(true);
            trigger = engine.getMethod("triggerPrimaryAction", AbstractClientPlayer.class);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            counter = null;
            trigger = null;
            ComfysCombat.LOGGER.warn("Could not reach Punchy Moves' attack trigger; its attack animations start on every click", e);
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Pre event) {
        if (!active()) {
            return;
        }
        resolve();
        if (counter != null) {
            try {
                lastSeen = counter.getInt(null);
            } catch (ReflectiveOperationException | RuntimeException e) {
                counter = null;
            }
        }
    }

    // Este mod se ha quedado con un clic de ataque (para su golpe): lo que sumó Punchy al hacer clic se deshace
    static void swallowClick() {
        if (!active() || counter == null) {
            return;
        }
        try {
            counter.setInt(null, lastSeen);
        } catch (ReflectiveOperationException | RuntimeException e) {
            counter = null;
        }
    }

    // Empieza de verdad un golpe que anima Punchy: su animación de ataque, ya
    static void strikeStarted(AbstractClientPlayer player) {
        resolve();
        if (trigger == null) {
            return;
        }
        try {
            trigger.invoke(null, player);
            if (counter != null) {
                lastSeen = counter.getInt(null);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            trigger = null;
        }
    }
}
