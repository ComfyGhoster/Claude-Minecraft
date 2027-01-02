package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.FistController.*;
import static com.comfyghoster.comfyscombat.client.AirMoves.*;
import static com.comfyghoster.comfyscombat.client.GuardClient.*;
import static com.comfyghoster.comfyscombat.client.FistInput.*;
import static com.comfyghoster.comfyscombat.client.ImpactPredictor.*;
import static com.comfyghoster.comfyscombat.client.StrikeSteps.*;

import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.Styles;

import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

// Qué combo o golpe suelto sale con cada clic (parte de FistController): el sorteo de combos, los gestos de la cámara (girarla
// rápido a un lado, subirla o bajarla de golpe, mirar arriba o abajo) y los combos cubierto (guardia con espada, boxeo)
final class ComboPicker {
    private ComboPicker() {
    }

    // ---- La cámara manda en la dirección del golpe: al atacar moviendo rápido la cámara de lado, el primer golpe es un tajo horizontal
    // (de espada, gancho o patada circular/barrido según el estilo) y moviéndola arriba o abajo, un tajo vertical. Se mide cuánto se movió
    // la cámara en los últimos ticks (unos 0,2 s)
    static final int CAMERA_WINDOW = 4;
    // (los movimientos horizontales y en diagonal de la cámara se detectan con poco movimiento; hacia arriba hace falta bastante más)
    static final double FLICK_YAW_DEGREES = 20.0;
    static final double FLICK_PITCH_DEGREES = 14.0;
    static final double FLICK_PITCH_UP_DEGREES = 34.0;
    // Extra sobre upAttackDegrees para el trompo hacia arriba tras el doble salto (los golpes mirando arriba no lo llevan)
    static final double UP_EXTRA_DEGREES = 20.0;
    // La patada de voltereta hacia delante: mirar abajo (>= 50°) y subir la cámara de golpe (>= 28° en la ventana) en un par de segundos
    static final double FLIP_LOOK_DOWN_DEGREES = 50.0;
    static final double FLIP_UP_FLICK_DEGREES = 28.0;
    static final int FLIP_WINDOW_TICKS = 16;
    static long lowPitchAt = Long.MIN_VALUE / 2;
    // La patada de voltereta hacia delante en curso: no se puede atacar hasta caer al suelo
    static boolean flipLock;
    static long flipStartedAt;

    static double upDegrees() {
        return Config.UP_ATTACK_DEGREES.get() + UP_EXTRA_DEGREES;
    }
    static final float[] YAW_DELTAS = new float[CAMERA_WINDOW];
    static final float[] PITCH_DELTAS = new float[CAMERA_WINDOW];
    static float lastYaw;
    static float lastPitch;
    static boolean cameraTracked;
    static int cameraSlot;

    static void trackCamera(LocalPlayer player) {
        if (cameraTracked) {
            YAW_DELTAS[cameraSlot] = net.minecraft.util.Mth.wrapDegrees(player.getYRot() - lastYaw);
            PITCH_DELTAS[cameraSlot] = player.getXRot() - lastPitch;
            cameraSlot = (cameraSlot + 1) % CAMERA_WINDOW;
        }
        lastYaw = player.getYRot();
        lastPitch = player.getXRot();
        cameraTracked = true;
        if (player.getXRot() >= FLIP_LOOK_DOWN_DEGREES) {
            lowPitchAt = ticks;
        }
    }

    // Mirar abajo y subir la cámara de golpe (lo que pide la patada de voltereta hacia delante)
    static boolean flipGesture(LocalPlayer player) {
        if (ticks - lowPitchAt > FLIP_WINDOW_TICKS) {
            return false;
        }
        double pitch = 0.0;
        for (int i = 0; i < CAMERA_WINDOW; i++) {
            pitch += PITCH_DELTAS[i];
        }
        return pitch <= -FLIP_UP_FLICK_DEGREES;
    }

    // El número de combo del golpe que pide el movimiento de la cámara, o -1 si no fue un movimiento rápido
    static int flickCombo(LocalPlayer player, boolean sword) {
        return flickCombo(player, sword, true);
    }

    // apply = false: solo mira si hay movimiento de cámara con intención (sin tocar nada)
    static int flickCombo(LocalPlayer player, boolean sword, boolean apply) {
        double yaw = 0.0;
        double pitch = 0.0;
        for (int i = 0; i < CAMERA_WINDOW; i++) {
            yaw += YAW_DELTAS[i];
            pitch += PITCH_DELTAS[i];
        }
        double absYaw = Math.abs(yaw);
        double absPitch = Math.abs(pitch);
        // Hacia arriba la cámara tiene que moverse bastante más que hacia abajo
        double pitchNeeded = pitch < 0.0 ? FLICK_PITCH_UP_DEGREES : FLICK_PITCH_DEGREES;
        // Horizontal: sobre todo de lado (aunque la cámara suba o baje algo). Diagonal: lado y vertical a la vez. Vertical: casi solo arriba/abajo
        boolean horizontal = absYaw >= FLICK_YAW_DEGREES && absYaw * 0.5 >= absPitch;
        boolean diagonal = !horizontal && absYaw >= FLICK_YAW_DEGREES * 0.7 && absPitch >= pitchNeeded * 0.7
                && absPitch <= absYaw * 2.0 && absYaw <= absPitch * 3.0;
        boolean vertical = !horizontal && !diagonal && absPitch >= pitchNeeded;
        if (!horizontal && !diagonal && !vertical) {
            return -1;
        }
        Strike.Kind kind = currentKind(player);
        Strike.Style style = Styles.local();
        if (apply) {
            FlickAim.set(yaw, pitch, player.level().getGameTime());
        }
        boolean flowing = kind == Strike.Kind.FIST && style == Strike.Style.DEFAULT && Config.FLOWING_FISTS.get();
        if (diagonal && flowing) {
            return pitch < 0.0 ? Combo.FLOW_FLICK_L.id : Combo.FLOW_DIAG_DOWN.id;
        }
        if (diagonal) {
            // En diagonal: el golpe nuevo hacia arriba o hacia abajo según hacia dónde va la cámara
            return Combo.diagonal(kind, style, pitch < 0.0 ? 1 : -1).id;
        }
        if (vertical) {
            // Arriba (el pitch baja) o abajo
            return Combo.directional(kind, style, pitch < 0.0 ? 1 : -1).id;
        }
        boolean toRight = yaw > 0.0;
        if (kind == Strike.Kind.SWORD) {
            // Cámara a la derecha: tajo de izquierda a derecha (SLASH_L); a la izquierda: de derecha a izquierda
            return toRight ? Combo.FLICK_SLASH_L.id : Combo.FLICK_SLASH_R.id;
        }
        if (style == Strike.Style.AGILE) {
            // Con las piernas: media (circular) o baja (barrido) según miras
            return player.getXRot() >= Config.DOWN_ATTACK_DEGREES.get() ? Combo.AGILE_DOWN.id : Combo.FLICK_AGILE.id;
        }
        if (flowing) {
            return toRight ? Combo.FLOW_FLICK_R.id : Combo.FLOW_FLICK_L.id;
        }
        // Cámara a la derecha: el derechazo (puño derecho); a la izquierda: el gancho de izquierda (como pidió el usuario)
        return toRight ? Combo.FLICK_RIGHT_HOOK.id : Combo.FLICK_HOOK.id;
    }

    // ¿Está apuntando a otro sitio que al frente? (mirando arriba/abajo o moviendo la cámara con intención): entonces no sale la pisada en diagonal
    static boolean aimingElsewhere(LocalPlayer player) {
        return lookDirection(player) != 0 || flickCombo(player, false, false) >= 0;
    }

    // 1 = mirando bastante hacia arriba, -1 = bastante hacia abajo, 0 = al frente (o con los ataques según la dirección
    // desactivados). En Minecraft, el pitch negativo es mirar hacia arriba
    static int lookDirection(LocalPlayer player) {
        if (!Config.DIRECTIONAL_ATTACKS.get()) {
            return 0;
        }
        float pitch = player.getXRot();
        if (pitch <= -Config.UP_ATTACK_DEGREES.get()) {
            return 1;
        }
        if (pitch >= Config.DOWN_ATTACK_DEGREES.get()) {
            return -1;
        }
        return 0;
    }

    // El combo de mirar arriba (1) o abajo (-1): en el suelo, el combo entero de esa dirección, haya o no un enemigo derribado; en el aire,
    // el golpe suelto
    static int lookCombo(LocalPlayer player, int direction) {
        Strike.Kind kind = currentKind(player);
        if (player.onGround() && direction > 0) {
            return Combo.skyward(kind, Styles.local()).id;
        }
        if (player.onGround() && Config.GROUND_COMBOS.get()) {
            return Combo.ground(kind, Styles.local()).id;
        }
        return Combo.directional(kind, Styles.local(), direction).id;
    }

    // ¿Se sigue mirando hacia ahí? Con un margen, para que un temblor de la mano no corte el combo a la mitad
    static final double LOOK_SLACK_DEGREES = 12.0;

    static boolean stillLooking(LocalPlayer player, int direction) {
        return direction > 0 ? player.getXRot() <= -(Config.UP_ATTACK_DEGREES.get() - LOOK_SLACK_DEGREES)
                : player.getXRot() >= Math.min(Config.DOWN_ATTACK_DEGREES.get(), Config.GROUND_COMBO_DEGREES.get()) - LOOK_SLACK_DEGREES;
    }

    // Un combo al azar de los de lo que se lleva en la mano, distinto del anterior
    static int pickCombo(Strike.Kind kind) {
        // Con espada y escudo: la mitad de las veces, un combo de espada y escudo
        LocalPlayer self = Minecraft.getInstance().player;
        boolean axe = self != null && kind == Strike.Kind.SWORD && com.comfyghoster.comfyscombat.Swords.isAxe(self.getMainHandItem());
        // Pico, pala, azada y escudo en la mano: los combos de cada uno (ver toolCombo)
        com.comfyghoster.comfyscombat.Weapons.Weapon weapon = self == null || kind != Strike.Kind.SWORD ? null
                : com.comfyghoster.comfyscombat.Weapons.of(self.getMainHandItem());
        if (weapon != null && (weapon.isTool() || weapon == com.comfyghoster.comfyscombat.Weapons.Weapon.SHIELD
                || weapon == com.comfyghoster.comfyscombat.Weapons.Weapon.MACE || weapon == com.comfyghoster.comfyscombat.Weapons.Weapon.TRIDENT
                || weapon == com.comfyghoster.comfyscombat.Weapons.Weapon.BOOK)) {
            return toolCombo(self, weapon).id;
        }
        if (kind == Strike.Kind.SWORD && !axe && self != null && Config.SHIELD_COMBOS.get() && hasShield(self)
                && ThreadLocalRandom.current().nextBoolean()) {
            return Combo.pickAvoiding(Combo.SHIELD_MIX, lastCombo, ThreadLocalRandom.current()).id;
        }
        // Con los dos estilos de espada: el clic normal da los combos según la postura (la esgrima del sorteo queda para la guardia)
        if (kind == Strike.Kind.SWORD && !axe && self != null && SwordStyle.on(self)) {
            return SwordStyle.pickByStance(self);
        }
        // A mano y sin guardia: el estilo que fluye (con el ágil, mezclado con sus patadas)
        if (kind == Strike.Kind.FIST && Config.FLOWING_FISTS.get()) {
            return Combo.pickAvoiding(Styles.local() == Strike.Style.AGILE ? Combo.AGILE_FLOW_COMBOS : Combo.FLOW_COMBOS, lastCombo,
                    ThreadLocalRandom.current()).id;
        }
        // A mano, los combos de tu estilo de combate (el que te dice Comfy's Tales según la raza); con espada, los de espada
        // (con hacha, los combos del hacha)
        int[] combos = Strike.combosOf(kind, Styles.local(), axe);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int lastIndex = -1;
        for (int i = 0; i < combos.length; i++) {
            if (combos[i] == lastCombo) {
                lastIndex = i;
            }
        }
        if (lastIndex < 0 || combos.length < 2) {
            return combos[random.nextInt(combos.length)];
        }
        int pick = random.nextInt(combos.length - 1);
        return combos[pick >= lastIndex ? pick + 1 : pick];
    }

    // Un combo del sorteo del pico, la pala, la azada o el escudo en la mano, distinto del anterior. Con el escudo en espera (tras la puerta),
    // el combo sin la puerta
    static Combo toolCombo(LocalPlayer self, com.comfyghoster.comfyscombat.Weapons.Weapon weapon) {
        if (weapon == com.comfyghoster.comfyscombat.Weapons.Weapon.SHIELD && self.getCooldowns().isOnCooldown(self.getMainHandItem().getItem())) {
            return Combo.SHIELD_BASHER;
        }
        // (el libro, muy de vez en cuando, acaba volando)
        if (weapon == com.comfyghoster.comfyscombat.Weapons.Weapon.BOOK && ThreadLocalRandom.current().nextDouble() < Config.BOOK_THROW_CHANCE.get()) {
            return Combo.BOOK_THE_END;
        }
        java.util.List<Combo> pool = Combo.drawable(weapon);
        if (pool.isEmpty()) {
            return Combo.SHIELD_BASHER;
        }
        return Combo.pickAvoiding(pool, lastCombo, ThreadLocalRandom.current());
    }

    // Con qué combos pelea ahora (puños, espada) o null si no pelea con ninguno
    static Strike.Kind currentKind(LocalPlayer player) {
        return Fists.kindOf(player.getMainHandItem());
    }
    static int swordGuardPick = -1;

    static int pickSwordGuardCombo() {
        if (riposteReady()) {
            riposteUntil = 0;
            return Combo.SWORD_RIPOSTE.id;
        }
        Combo pick = Combo.pickAvoiding(Combo.SWORD_GUARD_OPENERS, swordGuardPick, ThreadLocalRandom.current());
        swordGuardPick = pick.id;
        return pick.id;
    }

    static int boxingPick = -1;

    static int pickBoxingCombo() {
        Combo pick = Combo.pickAvoiding(Combo.BOXING_COMBOS, boxingPick, ThreadLocalRandom.current());
        boxingPick = pick.id;
        return pick.id;
    }
}
