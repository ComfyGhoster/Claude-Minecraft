package com.comfyghoster.comfysmonitor.core;

// Un "resumen" de todo lo medido, listo para enseñar: lo prepara el muestreador (en su hilo) unas 4 veces por segundo y lo deja en
// Monitor.snapshot. La pantalla solo LEE resúmenes ya hechos (nunca calcula nada pesado mientras dibuja), así el panel no frena el juego.
// Una vez publicado, un resumen no cambia (salvo los campos "cache..." que usa la pantalla para no repetir textos)
public final class Snapshot {
    public static final Snapshot EMPTY = new Snapshot();

    // ---- Un mod en la lista
    public static final class ModRow {
        public int index;
        public String name;
        public String id;
        public byte kind;
        public String parent;
        // % del tiempo del hilo de dibujo y del servidor (últimos 10 s y 60 s)
        public float render10;
        public float render60;
        public float server10;
        public float server60;
        // Tirones: en cuántos fue el principal culpable, en cuántos salió y cuántos ms le tocan en total
        public int stutterTop;
        public int stutterAny;
        public float stutterMs;
        // Basura que crea (MB por segundo), si JFR está activo
        public float allocMBs;
        public float score;
        public MethodRow[] methods = new MethodRow[0];
        public int samples60;
        // (solo para la pantalla)
        public String cacheLine;
        public String cacheRender;
        public String cacheServer;
        public String cacheStutter;
        public String cacheAlloc;
        public String cacheKey;
        public String cacheNameFit;
        public String cacheLineFit;
        public int cacheRoom = -1;
    }

    // Un método "caliente" de un mod: clase.método y qué parte de las fotos de ese mod salió en él
    public record MethodRow(String name, float pct, int samples) {
    }

    // ---- Un tirón (fotograma o tick lento) y quién estaba trabajando
    // "names": en las sesiones guardadas, los nombres de los mods van escritos (los números de los mods cambian de una partida a otra);
    // en directo es null y el nombre se busca por su número
    public record Stutter(long wallMs, long endNs, float ms, byte thread, float gcMs, String gcName, int[] mods, float[] pct, int samples,
            String topMethod, byte cause, String[] names) {
        public static final byte CAUSE_MODS = 0;
        public static final byte CAUSE_GC = 1;
        public static final byte CAUSE_NO_SAMPLES = 2;

        public int culprit() {
            if (cause == CAUSE_GC) {
                return ModResolver.GC;
            }
            return mods.length > 0 ? mods[0] : -1;
        }

        // El nombre del mod número "i" del tirón (si el mod ya no está instalado, el que quedó escrito)
        public String name(int i) {
            if (i < mods.length && mods[i] >= 0) {
                return ModResolver.name(mods[i]);
            }
            return names != null && i < names.length ? names[i] : "?";
        }
    }

    // ---- Un tipo de entidad o de bloque con datos
    public static final class TypeRow {
        public Object type;
        public String id;
        public String namespace;
        public String modName;
        public boolean block;
        // Cuántos se dibujan por fotograma y cuántos piensan por tick (de media)
        public float renderCount;
        public float tickCount;
        // ms por fotograma (dibujo) y ms por tick (lógica: del servidor si lo hay; si no, del cliente)
        public float renderMs;
        public float tickMs;
        public boolean clientTick;
        public String cacheName;
    }

    // ---- Suma por mod de sus entidades
    public record NamespaceRow(String namespace, String modName, float renderMs, float tickMs, float count) {
    }

    public record GcRow(long wallMs, float ms, String name, String cause, boolean pause) {
    }

    public record ThreadRow(String label, String modName, int threads, float cpuPct, float allocMBs) {
    }

    public record AllocRow(int index, String name, float mbs) {
    }

    // ---- Lo que más frena ahora
    public enum Verdict {
        WAITING, SMOOTH, LIMIT, GPU, CPU, SERVER, MEMORY, STUTTERS
    }

    // ===== Datos =====
    public boolean ready;
    public long builtNs;
    public long wallMs;
    public int intervalMs;
    public long totalSamples;
    public float samplerCostPct;

    // Fotogramas (últimos 10 s)
    public float fps;
    public float low1;
    public float medianMs;
    public float avgMs;
    public float worstMs;
    public int stutters10;
    public int fpsLimit;

    // Procesador y memoria
    public float processCpu = -1;
    public int cores;
    public float javaInternalPct;
    public long heapUsed;
    public long heapMax;
    public long heapCommitted;
    // La RAM del PC entero (bytes; -1 = no se sabe): la libre en el peor momento y de media en la sesión, y la total
    public long sysFreeMin = -1;
    public long sysFreeAvg = -1;
    public long sysTotal = -1;
    // Minecraft entero (Java + lo de fuera) en el peor momento, lo de fuera de Java en el peor momento, y lo mínimo que dejó ocupado una
    // limpieza de Java (= lo que el modpack necesita de verdad). Bytes; -1 = no se sabe
    public long processMax = -1;
    public long outsideJavaMax = -1;
    public long liveMin = -1;
    public float allocMBs;
    public float[] heapHistory = new float[0];

    // Reparto de los hilos (últimos 10 s)
    public int renderSamples10;
    public int serverSamples10;
    public float waitPct10;
    public float serverIdlePct10;

    // Servidor integrado
    public boolean server;
    public float msptAvg;
    public float msptMax;
    public float tps;
    public int tickSpikes60;

    // Gráfica (por fases)
    public boolean gpuOk;
    public String gpuStatus = "off";
    public float gpuFrameMs;
    public float cpuFrameMs;
    public float cpuTickMs;
    public float[] gpuPhase = new float[GpuTimer.PHASES];
    // La gráfica efecto a efecto (ver GpuSpans): el nombre de cada efecto y sus ms de gráfica por fotograma, del que más al que menos
    public String[] spanNames = new String[0];
    public float[] spanMs = new float[0];
    // En qué fase o trozo se dibujó cada efecto de spanNames (GpuTimer.zone; -1 = no se sabe)
    public int[] spanZone = new int[0];
    // El desglose de "Mano y post-proceso" (ver GpuTimer.POST_SUB_IDS): ms por fotograma de cada trozo, en la gráfica y en el procesador
    public float[] postGpu = new float[GpuTimer.POST_SUBS];
    public float[] postCpu = new float[GpuTimer.POST_SUBS];
    // Qué marcas del desglose llegaron (bits de GpuTimer); 0 = no hay desglose
    public int postSeen;
    // Los mods con parches en cada trozo (MixinOverlap.POST_SITES) y los de GameRenderer.render sin sitio claro
    public String[] postMods = new String[GpuTimer.POST_SUBS];
    public String postUnsorted = "";
    // Modo diagnóstico (glFinish) encendido en la sesión, y cuánto esperó por fotograma (ms)
    public boolean postSync;
    public float postSyncWaitMs;
    public float[] cpuPhase = new float[GpuTimer.PHASES];

    // Veredicto
    public Verdict verdict = Verdict.WAITING;
    public String verdictMod = "";
    public float verdictValue;

    // Listas
    public ModRow[] mods = new ModRow[0];
    public ModRow[] culprits = new ModRow[0];
    public int[] sortScore = new int[0];
    public int[] sortRender = new int[0];
    public int[] sortServer = new int[0];
    public int[] sortStutter = new int[0];
    public int[] sortAlloc = new int[0];
    public Stutter[] stutters = new Stutter[0];
    public float stutterMsTotal;
    public TypeRow[] entities = new TypeRow[0];
    public TypeRow[] blockEntities = new TypeRow[0];
    public NamespaceRow[] entityMods = new NamespaceRow[0];
    public int entityTypes;
    public float entitiesRendered;
    public GcRow[] gc = new GcRow[0];
    public int gcCount60;
    public float gcMs60;
    public float gcMax60;
    public ThreadRow[] threads = new ThreadRow[0];
    public AllocRow[] alloc = new AllocRow[0];
    public String jfrStatus = "off";
    public String jfrError = "";
    public int modsInstalled;
    public int modsActive;

    // ===== Solo en el resumen de una SESIÓN (guardada al acabar, o abierta desde el histórico) =====
    public boolean session;
    // (true si se abrió desde el histórico: se enseña "solo para mirar")
    public boolean past;
    public byte sessionType;
    public long startMs;
    public long endMs;
    public int durationS;
    public boolean complete = true;
    public String endReason = "";
    public int stutterCount;
    public float worstStutter;
    public float stuttersPerMin;
    public float gcMsPerMin;
    public int severity;
    public String culprit = "";
    public String fileBase = "";
    // Línea de tiempo de la sesión: el fotograma más lento de cada trocito (de "timelineBucketS" segundos), si hubo tirón, y la RAM (MB)
    public float[] timeline = new float[0];
    public boolean[] timelineStutter = new boolean[0];
    public float[] heapTimeline = new float[0];
    // La RAM libre del PC (MB) en cada trocito: la mínima (0 = sin dato)
    public float[] freeTimeline = new float[0];
    public int timelineBucketS = 1;

    // ===== TPS (ticks del servidor por segundo; lo sano son 20) =====
    // tpsKnown: hay dato. tpsEstimated: es un servidor ajeno y se estima por la hora del mundo
    public boolean tpsKnown;
    public boolean tpsEstimated;
    // (el juego está en pausa: el servidor de un jugador no hace ticks)
    public boolean tpsPaused;
    public float tpsMin;
    public int tpsBelow15S;
    public float[] tpsTimeline = new float[0];

    // ===== Sesiones interrumpidas (el juego se cerró de golpe, se congeló o tuvo un crash) =====
    public boolean interrupted;
    public String crashFile;
    public String crashPath;
    public String crashDesc;
    public String crashLines;
    // "Lo último antes del cierre": un texto ya preparado (en español) con los últimos 30 s
    public String lastSeconds;
    // La línea del juego (versiones, ventana...) para rehacer el informe de una sesión recuperada
    public String gameInfo;
    // Los mods de la sesión ("id@versión"), o null en sesiones antiguas
    public String[] modList;
}
