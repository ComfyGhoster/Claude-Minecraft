package com.comfyghoster.comfysmonitor.core;

// La GRAVEDAD de una sesión guardada: Bien (verde), Atención (ámbar) o Crítico (rojo). Se calcula UNA vez, al guardar la sesión, y se
// guarda en su .json (el histórico no la vuelve a calcular).
//
// Se mira lo que más se nota al jugar:
// - tirones por minuto: cuántas veces se congela el juego
// - el peor tirón (ms): un tirón de un cuarto de segundo (250 ms) ya se nota muchísimo
// - el 1 % bajo (FPS): los fotogramas más lentos; por debajo de 20 el juego va "a saltos"
// - los FPS medios
// - el recolector de basura: su pausa más larga y cuántos ms por minuto para el juego en total
// - el TPS del servidor (20 = sano): si el mundo va lento, los mobs, las máquinas y los cultivos van "a cámara lenta"
// - si la sesión acabó mal (crash, cierre de golpe o cuelgue)
//
// Umbrales (pensados para un modpack grande en un PC normal; 60 FPS = 16,7 ms por fotograma):
//   CRÍTICO si se cumple CUALQUIERA de estos:
//     - 6 o más tirones por minuto (uno cada 10 s o menos)
//     - algún tirón de 250 ms o más
//     - 1 % bajo por debajo de 20 FPS
//     - FPS medios por debajo de 25
//     - alguna pausa del recolector de 100 ms o más
//     - 1000 ms o más de pausas del recolector por minuto (el juego parado más de un 1,6 % del tiempo)
//     - TPS medio por debajo de 10, o la mitad del tiempo (o más) por debajo de 15 TPS
//     - la sesión acabó con un crash (hay informe de error de Minecraft)
//   ATENCIÓN si se cumple cualquiera de estos (y no es crítico):
//     - 1,5 o más tirones por minuto
//     - algún tirón de 120 ms o más
//     - 1 % bajo por debajo de 40 FPS
//     - FPS medios por debajo de 45
//     - alguna pausa del recolector de 50 ms o más
//     - 300 ms o más de pausas del recolector por minuto
//     - TPS medio por debajo de 17, o un 20 % del tiempo (o más) por debajo de 15 TPS
//     - la sesión se interrumpió (el juego se cerró de golpe o se congeló), aunque no haya informe de error
//   BIEN: todo lo demás
public final class Severity {
    public static final int GOOD = 0;
    public static final int WARN = 1;
    public static final int CRITICAL = 2;

    private Severity() {
    }

    // tps: el TPS medio (o -1 si no se sabe); below15: qué parte del tiempo (0 a 1) estuvo por debajo de 15 TPS
    public static int compute(float stuttersPerMin, float worstStutterMs, float low1, float fps, float gcMax, float gcMsPerMin, float tps,
            float below15) {
        boolean hasFps = fps > 0;
        boolean hasTps = tps >= 0;
        if (stuttersPerMin >= 6.0f || worstStutterMs >= 250.0f || (hasFps && low1 < 20.0f) || (hasFps && fps < 25.0f) || gcMax >= 100.0f
                || gcMsPerMin >= 1000.0f || (hasTps && (tps < 10.0f || below15 >= 0.5f))) {
            return CRITICAL;
        }
        if (stuttersPerMin >= 1.5f || worstStutterMs >= 120.0f || (hasFps && low1 < 40.0f) || (hasFps && fps < 45.0f) || gcMax >= 50.0f
                || gcMsPerMin >= 300.0f || (hasTps && (tps < 17.0f || below15 >= 0.2f))) {
            return WARN;
        }
        return GOOD;
    }

    // Rellena la gravedad de un resumen de sesión
    static void apply(Snapshot s) {
        float minutes = Math.max(0.1f, s.durationS / 60.0f);
        s.stuttersPerMin = s.stutterCount / minutes;
        s.gcMsPerMin = s.gcMs60 / minutes;
        float below15 = s.durationS > 0 ? Math.min(1.0f, s.tpsBelow15S / (float) s.durationS) : 0.0f;
        s.severity = compute(s.stuttersPerMin, s.worstStutter, s.low1, s.fps, s.gcMax60, s.gcMsPerMin, s.tpsKnown ? s.tps : -1.0f, below15);
        // Una sesión que acabó mal es, como poco, de "atención"; si hubo crash (con su informe de error), crítica
        if (s.interrupted) {
            s.severity = Math.max(s.severity, WARN);
        }
        if (s.crashFile != null) {
            s.severity = CRITICAL;
        }
    }

    public static String spanishName(int severity) {
        return severity == CRITICAL ? "CRÍTICO" : severity == WARN ? "ATENCIÓN" : "BIEN";
    }
}
