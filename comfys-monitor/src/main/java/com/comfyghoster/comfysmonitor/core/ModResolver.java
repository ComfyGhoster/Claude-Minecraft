package com.comfyghoster.comfysmonitor.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;

// "¿De qué mod es este trozo de código?". Es la pieza clave para repartir el trabajo del juego entre los mods.
//
// Una "pila de llamadas" (stack trace) es la lista de funciones que se están ejecutando en un momento, de la más interna (la que trabaja
// ahora mismo) a la más externa (la que empezó todo). Cada línea dice la clase, el método y el "módulo": en NeoForge cada mod es su propio
// módulo, así que el módulo nos dice el mod. Además, los Mixins (parches) meten métodos de un mod DENTRO de clases de Minecraft, con
// nombres como "handler$idh000$diegesis$fill": el tercer trozo es el id del mod que puso el parche.
//
// Cada mod recibe un número (índice) para guardar los datos en tablas de números (rápidas y sin crear objetos). Todo lo que se calcula
// una vez se guarda en un "caché" (ConcurrentHashMap: un diccionario que pueden usar varios hilos a la vez), para no repetirlo nunca
public final class ModResolver {
    public static final int MAX = 1100;
    // Entradas fijas (no son mods de verdad, pero ayudan a entender a dónde va el tiempo)
    public static final int VANILLA = 0;
    public static final int WAIT = 1;
    public static final int IDLE = 2;
    public static final int GC = 3;
    public static final int OTHER = 4;
    public static final int FIRST_MOD = 5;

    public static final byte KIND_PSEUDO = 0;
    public static final byte KIND_MOD = 1;
    public static final byte KIND_LIBRARY_MOD = 2;
    public static final byte KIND_LIBRARY = 3;
    public static final byte KIND_VANILLA = 4;

    // Resultados de "classify": SKIP = no cuenta (Java por dentro o una librería de Minecraft); WRAP = es un parche que "envuelve" a la
    // función original (mientras la original trabaja, el parche sigue en la pila sin hacer nada: no hay que culparle)
    static final int SKIP = -1;
    static final int NOT_MIXIN = Integer.MIN_VALUE;
    static final int WRAP = 1 << 30;

    private static final String[] NAMES = new String[MAX];
    private static final String[] IDS = new String[MAX];
    private static final byte[] KINDS = new byte[MAX];
    private static final String[] PARENTS = new String[MAX];
    private static volatile int count;

    private static final ConcurrentHashMap<String, Integer> BY_MODULE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Integer> BY_METHOD = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Integer> BY_CLASS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Integer> BY_MOD_ID = new ConcurrentHashMap<>();

    private static volatile boolean ready;
    private static final Map<String, String> MODULE_TO_MOD_ID = new HashMap<>();
    private static final Set<String> GAME_MODULES = new HashSet<>();
    private static volatile Map<String, String> packageToModule;
    private static int installed;

    // Mods que son librerías (dan herramientas a otros mods): se marcan como tales para que se entienda que su gasto puede venir de
    // los mods que las usan
    private static final Set<String> KNOWN_LIBRARIES = Set.of("architectury", "kotlinforforge", "kfflang", "kfflib", "kffmod", "geckolib",
            "cloth_config", "playeranimator", "bendylib", "balm", "puzzleslib", "moonlight", "resourcefullib", "framework", "citadel",
            "terrablender", "lithostitched", "yungsapi", "collective", "bookshelf", "prism", "zeta", "creativecore", "fzzy_config", "owo",
            "supermartijn642corelib", "cristellib", "mixinextras", "connectormod", "forgified_fabric_api", "fabric_api", "sinytra_connector",
            "ftblibrary", "curios", "iceberg", "konkrete", "melody", "fancymenu", "jamlib", "midnightlib", "yacl", "placebo", "patchouli");

    static {
        add(VANILLA, "minecraft", "Minecraft", KIND_VANILLA);
        add(WAIT, "#wait", "Esperando a la gráfica", KIND_PSEUDO);
        add(IDLE, "#idle", "Servidor en reposo", KIND_PSEUDO);
        add(GC, "#gc", "Recolector de basura (Java)", KIND_PSEUDO);
        add(OTHER, "#other", "Otros", KIND_PSEUDO);
        count = FIRST_MOD;
    }

    private ModResolver() {
    }

    private static void add(int index, String id, String name, byte kind) {
        IDS[index] = id;
        NAMES[index] = name;
        KINDS[index] = kind;
    }

    // Se prepara UNA vez, en el hilo del muestreador (no en el de dibujo: así abrir el panel no cuesta nada). Recorre la lista de mods
    // de NeoForge: cada archivo de mod dice su módulo y los mods que trae
    public static synchronized void init() {
        if (ready) {
            return;
        }
        BY_MOD_ID.put("minecraft", VANILLA);
        BY_MOD_ID.put("neoforge", VANILLA);
        try {
            ModuleLayer layer = ModResolver.class.getModule().getLayer();
            if (layer != null) {
                for (Module module : layer.modules()) {
                    GAME_MODULES.add(module.getName());
                }
            }
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pudo leer la capa de módulos: {}", t.toString());
        }
        int index = count;
        for (IModFileInfo file : ModList.get().getModFiles()) {
            String module;
            try {
                module = file.moduleName();
            } catch (Throwable t) {
                module = null;
            }
            for (IModInfo mod : file.getMods()) {
                String id = mod.getModId();
                if (BY_MOD_ID.containsKey(id)) {
                    continue;
                }
                installed++;
                if (index >= MAX) {
                    BY_MOD_ID.put(id, OTHER);
                    continue;
                }
                String lower = id.toLowerCase(Locale.ROOT);
                String display = mod.getDisplayName();
                String lowerName = display == null ? "" : display.toLowerCase(Locale.ROOT);
                boolean library = KNOWN_LIBRARIES.contains(lower) || lower.startsWith("fabric_") || lower.endsWith("lib")
                        || lower.endsWith("_api") || lowerName.endsWith(" lib") || lowerName.contains("library") || lowerName.endsWith(" api");
                add(index, id, display == null || display.isBlank() ? id : display, library ? KIND_LIBRARY_MOD : KIND_MOD);
                try {
                    var parent = file.getFile().getDiscoveryAttributes().parent();
                    if (parent != null && !parent.getModFileInfo().getMods().isEmpty()) {
                        PARENTS[index] = parent.getModFileInfo().getMods().get(0).getDisplayName();
                    }
                } catch (Throwable ignored) {
                    // (versiones de NeoForge sin esta información: no pasa nada)
                }
                BY_MOD_ID.put(id, index);
                index++;
            }
            if (module != null && !file.getMods().isEmpty()) {
                MODULE_TO_MOD_ID.put(module, file.getMods().get(0).getModId());
            }
        }
        count = index;
        ready = true;
        Monitor.LOG.info("[Comfy's Monitor] {} mods conocidos, {} módulos en el juego", installed, GAME_MODULES.size());
    }

    public static boolean ready() {
        return ready;
    }

    public static int count() {
        return count;
    }

    public static int installed() {
        return installed;
    }

    public static String name(int index) {
        return index >= 0 && index < count ? NAMES[index] : "?";
    }

    public static String id(int index) {
        return index >= 0 && index < count ? IDS[index] : "?";
    }

    public static byte kind(int index) {
        return index >= 0 && index < count ? KINDS[index] : KIND_PSEUDO;
    }

    public static String parent(int index) {
        return index >= 0 && index < count ? PARENTS[index] : null;
    }

    public static int byModId(String modId) {
        Integer v = BY_MOD_ID.get(modId);
        return v == null ? -1 : v;
    }

    // ---- ¿De quién es esta línea de la pila?

    // Devuelve el índice del mod, SKIP (no cuenta) o VANILLA (Minecraft o NeoForge). Puede llevar la marca WRAP
    static int classify(StackTraceElement frame) {
        String method = frame.getMethodName();
        if (method.indexOf('$') > 0) {
            int owner = mixinOwner(method);
            if (owner != NOT_MIXIN) {
                return owner;
            }
        }
        String module = frame.getModuleName();
        if (module == null) {
            return unnamed(frame.getClassName());
        }
        Integer cached = BY_MODULE.get(module);
        if (cached == null) {
            cached = resolveModule(module);
            BY_MODULE.put(module, cached);
        }
        return cached;
    }

    // Lo mismo para las pilas de JFR (allí no viene el módulo: se busca por el paquete de la clase)
    static int classifyClass(String className, String method) {
        if (method != null && method.indexOf('$') > 0) {
            int owner = mixinOwner(method);
            if (owner != NOT_MIXIN) {
                return owner;
            }
        }
        Integer cached = BY_CLASS.get(className);
        if (cached != null) {
            return cached;
        }
        int result;
        if (className.startsWith("java.") || className.startsWith("jdk.") || className.startsWith("sun.") || className.startsWith("com.sun.")) {
            result = SKIP;
        } else {
            int dot = className.lastIndexOf('.');
            String module = dot > 0 ? packages().get(className.substring(0, dot)) : null;
            if (module == null) {
                result = unnamed(className);
            } else {
                Integer byModule = BY_MODULE.get(module);
                if (byModule == null) {
                    byModule = resolveModule(module);
                    BY_MODULE.put(module, byModule);
                }
                result = byModule;
            }
        }
        if (BY_CLASS.size() < 200_000) {
            BY_CLASS.put(className, result);
        }
        return result;
    }

    // ---- Ayudas públicas (partículas, sonidos, registro, memoria...): ¿de qué mod es esta clase / esta línea de la pila?
    // Devuelven el índice del mod, VANILLA (Minecraft / NeoForge) o -1 si no cuenta (Java por dentro, librerías)

    // Una línea de la pila vista con StackWalker (clase de verdad + nombre del método, que puede ser el de un parche: "handler$...$mod$...")
    public static int ofFrame(Class<?> type, String method) {
        if (!ready) {
            return -1;
        }
        if (method != null && method.indexOf('$') > 0) {
            int owner = mixinOwner(method);
            if (owner != NOT_MIXIN) {
                // (un parche que "envuelve" a la función original no cuenta: mientras la original trabaja, él solo espera)
                return (owner & WRAP) != 0 ? -1 : owner;
            }
        }
        return ofClass(type);
    }

    public static int ofClass(Class<?> type) {
        if (!ready || type == null) {
            return -1;
        }
        String module = type.getModule().getName();
        if (module == null) {
            return unnamed(type.getName());
        }
        Integer cached = BY_MODULE.get(module);
        if (cached == null) {
            cached = resolveModule(module);
            BY_MODULE.put(module, cached);
        }
        return cached;
    }

    // Por el nombre de una clase (o de un paquete, o de un "logger" con forma de clase)
    public static int ofClassName(String className) {
        if (!ready || className == null) {
            return -1;
        }
        int result = classifyClass(className, null);
        return result < 0 ? -1 : result & ~WRAP;
    }

    // Por el "espacio de nombres" de un id (minecraft:flame -> minecraft, alexsmobs:... -> alexsmobs)
    public static int ofNamespace(String namespace) {
        if (namespace == null) {
            return -1;
        }
        if (namespace.equals("minecraft") || namespace.equals("neoforge") || namespace.equals("c")) {
            return VANILLA;
        }
        int index = byModId(namespace);
        return index >= 0 ? index : OTHER;
    }

    // El mapa paquete -> módulo de todos los mods (para la memoria por mod)
    public static String moduleOfPackage(String pkg) {
        return packages().get(pkg);
    }

    public static int ofModule(String module) {
        if (module == null) {
            return -1;
        }
        Integer cached = BY_MODULE.get(module);
        if (cached == null) {
            cached = resolveModule(module);
            BY_MODULE.put(module, cached);
        }
        return cached;
    }

    // Clases sin módulo: solo cuentan si son de Minecraft
    private static int unnamed(String className) {
        return className.startsWith("net.minecraft.") || className.startsWith("com.mojang.") ? VANILLA : SKIP;
    }

    private static int resolveModule(String module) {
        if (module.startsWith("java.") || module.startsWith("jdk.")) {
            return SKIP;
        }
        if (module.equals("minecraft") || module.equals("neoforge")) {
            return VANILLA;
        }
        String modId = MODULE_TO_MOD_ID.get(module);
        if (modId != null) {
            Integer index = BY_MOD_ID.get(modId);
            return index == null ? OTHER : index;
        }
        if (GAME_MODULES.contains(module)) {
            // Una librería metida dentro de un mod (jar-in-jar) que no es un mod: sale con su propio nombre
            return registerLibrary(module);
        }
        // Librerías del propio Minecraft (LWJGL, Guava, Netty...) y de NeoForge por dentro: no se culpan, se mira la línea siguiente
        return SKIP;
    }

    private static synchronized int registerLibrary(String module) {
        Integer existing = BY_MOD_ID.get("lib:" + module);
        if (existing != null) {
            return existing;
        }
        int index = count;
        if (index >= MAX) {
            return OTHER;
        }
        add(index, "lib:" + module, module, KIND_LIBRARY);
        PARENTS[index] = guessLibraryParent(module);
        BY_MOD_ID.put("lib:" + module, index);
        count = index + 1;
        return index;
    }

    // ¿En qué mod viene esta librería? Se mira la ruta del archivo (las librerías metidas en un mod van en su carpeta META-INF/jarjar)
    private static String guessLibraryParent(String module) {
        try {
            ModuleLayer layer = ModResolver.class.getModule().getLayer();
            var location = layer.configuration().findModule(module).flatMap(m -> m.reference().location());
            if (location.isEmpty()) {
                return null;
            }
            String text = java.net.URLDecoder.decode(location.get().toString(), java.nio.charset.StandardCharsets.UTF_8);
            int jij = text.indexOf("META-INF/jarjar");
            if (jij < 0) {
                return null;
            }
            String before = text.substring(0, jij);
            int jar = before.lastIndexOf(".jar");
            if (jar < 0) {
                return null;
            }
            int slash = Math.max(before.lastIndexOf('/', jar), before.lastIndexOf('\\', jar));
            String parentFile = before.substring(slash + 1, jar + 4);
            for (IModFileInfo file : ModList.get().getModFiles()) {
                if (file.getFile().getFilePath().getFileName().toString().equals(parentFile) && !file.getMods().isEmpty()) {
                    return file.getMods().get(0).getDisplayName();
                }
            }
        } catch (Throwable ignored) {
            // (es solo una ayuda: si no se sabe, se enseña el nombre de la librería)
        }
        return null;
    }

    // Los Mixins: "<tipo>$<código>$<mod>$<método>" (p. ej. "handler$idh000$diegesis$fill" o "wrapOperation$jlo000$punchy_moves$control").
    // También la costumbre de llamar a los métodos de un mod "<mod>$<método>"
    private static int mixinOwner(String method) {
        Integer cached = BY_METHOD.get(method);
        if (cached != null) {
            return cached;
        }
        int result = parseMixin(method);
        if (BY_METHOD.size() < 200_000) {
            BY_METHOD.put(method, result);
        }
        return result;
    }

    private static int parseMixin(String method) {
        String s = method.startsWith("lambda$") ? method.substring(7) : method;
        int a = s.indexOf('$');
        if (a <= 0) {
            return NOT_MIXIN;
        }
        int b = s.indexOf('$', a + 1);
        if (b > a + 1 && looksLikeMixinCode(s, a + 1, b)) {
            int c = s.indexOf('$', b + 1);
            if (c > b + 1) {
                Integer index = BY_MOD_ID.get(s.substring(b + 1, c));
                if (index != null && index != VANILLA) {
                    String kind = s.substring(0, a);
                    boolean wrap = kind.startsWith("wrap") || kind.equals("redirect");
                    return wrap ? index | WRAP : index;
                }
            }
            return NOT_MIXIN;
        }
        Integer index = BY_MOD_ID.get(s.substring(0, a));
        if (index != null && index != VANILLA) {
            return index;
        }
        return NOT_MIXIN;
    }

    // El código de los Mixins: unas letras y unos números ("idh000", "zop000"...)
    private static boolean looksLikeMixinCode(String s, int from, int to) {
        int length = to - from;
        if (length < 4 || length > 8) {
            return false;
        }
        int digits = 0;
        for (int i = from; i < to; i++) {
            char c = s.charAt(i);
            if (Character.isDigit(c)) {
                digits++;
            } else if (!Character.isLetter(c) || digits > 0) {
                return false;
            }
        }
        return digits >= 2;
    }

    // Paquete -> módulo (solo para JFR). Se construye una vez, la primera vez que hace falta
    private static Map<String, String> packages() {
        Map<String, String> map = packageToModule;
        if (map == null) {
            synchronized (ModResolver.class) {
                map = packageToModule;
                if (map == null) {
                    map = new HashMap<>();
                    try {
                        ModuleLayer layer = ModResolver.class.getModule().getLayer();
                        for (Module module : layer.modules()) {
                            for (String pkg : module.getPackages()) {
                                map.putIfAbsent(pkg, module.getName());
                            }
                        }
                    } catch (Throwable t) {
                        Monitor.LOG.warn("[Comfy's Monitor] No se pudieron leer los paquetes de los mods: {}", t.toString());
                    }
                    packageToModule = map;
                }
            }
        }
        return map;
    }

    // Busca un mod cuyo id o nombre aparezca en un texto (para adivinar de quién es un hilo por su nombre)
    static int findModInText(String lowerText) {
        int best = -1;
        int bestLength = 0;
        for (int i = FIRST_MOD; i < count; i++) {
            String id = IDS[i];
            if (KINDS[i] == KIND_LIBRARY || id.length() < 4) {
                continue;
            }
            if (id.length() > bestLength && lowerText.contains(id.toLowerCase(Locale.ROOT))) {
                best = i;
                bestLength = id.length();
            }
            String name = NAMES[i];
            if (name != null && name.length() >= 5 && name.length() > bestLength && lowerText.contains(name.toLowerCase(Locale.ROOT))) {
                best = i;
                bestLength = name.length();
            }
        }
        return best;
    }
}
