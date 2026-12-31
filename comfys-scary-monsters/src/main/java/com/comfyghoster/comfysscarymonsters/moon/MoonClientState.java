package com.comfyghoster.comfysscarymonsters.moon;

// Lo que el CLIENTE sabe del evento lunar del Overworld (lo manda el servidor con MoonSyncPayload). Clase común, sin nada del cliente:
// solo dos números. El evento vale para una noche concreta: si el reloj del cliente ya va por otra noche (y aún no llegó el mensaje
// nuevo), no cuenta
public final class MoonClientState {
    private static volatile long night = Long.MIN_VALUE;
    private static volatile byte event = MoonSyncPayload.NONE;

    private MoonClientState() {
    }

    public static void set(long syncedNight, byte syncedEvent) {
        night = syncedNight;
        event = syncedEvent;
    }

    public static void clear() {
        night = Long.MIN_VALUE;
        event = MoonSyncPayload.NONE;
    }

    public static boolean zombieMoon(long nightIndex) {
        return event == MoonSyncPayload.ZOMBIE_MOON && night == nightIndex;
    }
}
