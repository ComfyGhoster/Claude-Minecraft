package com.comfyghoster.comfyscombat;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ShovelItem;

// LA EMBESTIDA CARGADA (lo que comparten el cliente y el servidor). Corriendo rápido (Comfy's Movements: la tecla de correr sostenida) con
// espada, hacha, escudo o pala, MANTENER el clic izquierdo carga una embestida; al soltar, el jugador se lanza hacia delante y golpea lo
// que tenga delante. Cada arma lo hace a su manera:
// - ESPADA: tajo horizontal amplio, rápido; golpea a todos los del arco
// - HACHA: tajo pesado de arriba abajo; más daño, menos alcance, y rompe la guardia y el escudo
// - ESCUDO: embestida de hombro con el escudo delante; poco daño y MUCHO empuje
// - PALA: barrido bajo que levanta a los enemigos por los aires
// Si el empujón estampa a un enemigo contra una pared, queda ATURDIDO un momento (ServerRush)
public final class Rush {
    // Las armas (su número viaja por la red)
    public static final int NONE = -1;
    public static final int SWORD = 0;
    public static final int AXE = 1;
    public static final int SHIELD = 2;
    public static final int SHOVEL = 3;

    // Lo que pasa (su número viaja por la red: añadir solo al final)
    public static final int CHARGE_START = 0;
    public static final int CHARGE_CANCEL = 1;
    public static final int RELEASE = 2;
    // (solo servidor -> clientes) golpeó a alguien / estampó a alguien contra una pared
    public static final int HIT = 3;
    public static final int SLAM = 4;

    // Lo que dura el impulso de la embestida (ticks) y lo que dura su animación de golpe
    public static final int LUNGE_TICKS = 8;
    public static final int RELEASE_ANIM_TICKS = 14;

    private Rush() {
    }

    // Con qué embiste este jugador: la mano principal manda (espada, hacha o pala); si no, un escudo en cualquiera de las dos manos
    public static int kindOf(Player player) {
        ItemStack main = player.getMainHandItem();
        if (Swords.isSword(main)) {
            return SWORD;
        }
        // (el mazo embiste como el hacha: el golpe enorme de arriba abajo al llegar)
        if (Swords.isAxe(main) || Weapons.isMaceWeapon(main)) {
            return AXE;
        }
        if (isShovel(main)) {
            return SHOVEL;
        }
        if (main.getItem() instanceof ShieldItem || player.getOffhandItem().getItem() instanceof ShieldItem) {
            return SHIELD;
        }
        return NONE;
    }

    public static boolean isShovel(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(ItemTags.SHOVELS) || stack.getItem() instanceof ShovelItem);
    }

    // Cuánto lleva cargado, de 0 (lo mínimo para soltarla) a 1 (carga completa)
    public static float power(int chargedTicks) {
        int min = minChargeTicks();
        int full = fullChargeTicks();
        if (full <= min) {
            return 1.0f;
        }
        return Math.max(0.0f, Math.min(1.0f, (chargedTicks - min) / (float) (full - min)));
    }

    // Lo mínimo que hay que cargar para que salga (antes, al soltar, se cancela) y la carga completa
    public static int minChargeTicks() {
        return Math.max(1, Math.round(fullChargeTicks() * 0.3f));
    }

    public static int fullChargeTicks() {
        return Config.toTicks(Config.RUSH_CHARGE_SECONDS.get());
    }

    // La velocidad del impulso (bloques por tick) según la carga y el arma: el escudo embiste más rápido, el hacha pesa más
    public static double speed(int kind, float power) {
        double full = Config.RUSH_SPEED.get();
        double base = full * (0.55 + 0.45 * power);
        return switch (kind) {
            case SHIELD -> base * 1.12;
            case AXE -> base * 0.9;
            default -> base;
        };
    }
}
