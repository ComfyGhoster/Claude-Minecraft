package com.comfyghoster.comfysscarymonsters;

// Animaciones de los mobs que el servidor manda a los clientes (con MobAnimPayload). Un mob solo hace una a la vez
public final class MobAnim {
    public static final int NONE = 0;
    // Se para y ruge (fase 1)
    public static final int ROAR = 1;
    // Se agacha y salta hacia ti
    public static final int LUNGE = 2;
    // Te tiene agarrado: brazos alrededor, muerde
    public static final int GRAB = 3;
    // Retrocede tambaleándose (lo has empujado o ha chocado con tu escudo)
    public static final int STAGGER = 4;
    // (Para JUGADORES) le tiene agarrado un zombi: brazos arriba intentando quitárselo de encima
    public static final int GRABBED = 5;
    // Aporrea una puerta con los dos brazos (golpe cada DoorBashGoal.HIT_INTERVAL ticks)
    public static final int DOOR_BASH = 6;
    // Llama a una puerta con una mano: toc, toc, toc
    public static final int KNOCK = 7;
    // (Para JUGADORES) se ha soltado: agarra al zombi de su cabeza y lo lanza lejos hacia delante
    public static final int THROW_OFF = 8;
    // (Esqueletos) se echa la mano por encima del hombro: guarda el arco a la espalda o lo vuelve a sacar
    public static final int SWAP_WEAPON = 9;

    // (Creepers) corre / se abalanza con el torso derecho y las patas tiradas hacia delante
    public static final int CREEPER_RUN = 10;

    private MobAnim() {
    }
}
