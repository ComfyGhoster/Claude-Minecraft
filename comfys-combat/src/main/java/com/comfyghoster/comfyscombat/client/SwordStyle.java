package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Swords;

import net.minecraft.client.player.LocalPlayer;

// LOS DOS ESTILOS DE ESPADA (opción del servidor swordStanceStyle):
// - el clic izquierdo normal, SEGÚN LA POSTURA (SwordStance): quieto y con la otra mano libre, los tajos anchos y pesados a dos manos;
//   andando o con algo en la otra mano, los cortes rápidos a una mano que salen del costado; corriendo, el tajo al pasar
// - desde la GUARDIA (clic derecho mantenido + clic izquierdo), la ESGRIMA de siempre (vueltas, estocadas, la ráfaga...) junto a los combos
//   de la guardia; la guardia no se baja
// Con la opción apagada, todo como antes (la esgrima con el clic normal). El hacha no cambia
final class SwordStyle {
    private static int lastPick = -1;
    private static int lastGuardPick = -1;

    private SwordStyle() {
    }

    // ¿Pelea con los dos estilos? (con una espada; el hacha va aparte)
    static boolean on(LocalPlayer player) {
        return Config.SWORD_STANCE_STYLE.get() && Swords.isSword(player.getMainHandItem()) && !Swords.isAxe(player.getMainHandItem());
    }

    // El combo del clic normal según la postura
    static int pickByStance(LocalPlayer player) {
        List<Combo> pool = SwordStance.isTwoHanded(player) ? Combo.TWO_HANDED : Combo.ONE_HANDED;
        Combo pick = Combo.pickAvoiding(pool, lastPick, ThreadLocalRandom.current());
        lastPick = pick.id;
        return pick.id;
    }

    // El combo al atacar desde la guardia: la esgrima (y, si están activados, los combos de la guardia)
    static int pickFromGuard() {
        List<Combo> pool = new ArrayList<>(Combo.FENCING_COMBOS);
        if (Config.SWORD_GUARD_COMBOS.get()) {
            pool.addAll(Combo.SWORD_GUARD_OPENERS);
        }
        Combo pick = Combo.pickAvoiding(pool, lastGuardPick, ThreadLocalRandom.current());
        lastGuardPick = pick.id;
        return pick.id;
    }
}
