package com.comfyghoster.comfysmonitor.core;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

// "ESTOS MODS TOCAN EL MISMO CÓDIGO": muchos mods cambian clases de Minecraft con "mixins" (parches). Cuando tres o más mods parchean la
// misma clase importante (la que dibuja el mundo, la que mueve las partículas...), es más fácil que choquen o que se pisen el trabajo.
// Mixin guarda, para cada clase que ha parcheado, la lista de parches que le aplicó: se lee por reflexión (es una parte interna de
// Mixin), UNA vez y fuera del hilo de dibujo. Si no se puede leer (otra versión de Mixin), simplemente no sale nada
public final class MixinOverlap {
    private MixinOverlap() {
    }

    // Una clase parcheada por varios mods
    public record Target(String className, String simpleName, boolean hot, String[] mods, int patches) {
    }

    // Las clases "calientes": las que trabajan en cada fotograma o en cada tick
    static final Set<String> HOT = Set.of("net.minecraft.client.renderer.LevelRenderer", "net.minecraft.client.renderer.GameRenderer",
            "net.minecraft.client.particle.ParticleEngine", "net.minecraft.client.renderer.entity.EntityRenderDispatcher",
            "net.minecraft.client.renderer.entity.LivingEntityRenderer", "net.minecraft.server.level.ServerLevel",
            "net.minecraft.server.level.ChunkMap", "net.minecraft.client.gui.Gui", "net.minecraft.client.renderer.FogRenderer",
            "net.minecraft.client.renderer.LightTexture", "net.minecraft.world.entity.LivingEntity", "net.minecraft.world.entity.Entity",
            "net.minecraft.client.Minecraft", "net.minecraft.world.level.Level", "net.minecraft.client.renderer.ItemInHandRenderer",
            "net.minecraft.client.renderer.entity.player.PlayerRenderer", "net.minecraft.client.multiplayer.ClientLevel",
            "net.minecraft.client.renderer.chunk.SectionRenderDispatcher", "net.minecraft.client.model.HumanoidModel",
            "net.minecraft.client.renderer.ScreenEffectRenderer", "net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher");

    public static volatile List<Target> result;
    public static volatile String error;

    // (lo llama el hilo de los consejos; tarda poco, pero solo se hace una vez por partida)
    public static synchronized void scan() {
        if (result != null) {
            return;
        }
        List<Target> out = new ArrayList<>();
        Map<String, Map<String, Integer>> byMod = new java.util.HashMap<>();
        try {
            Class<?> classInfo = Class.forName("org.spongepowered.asm.mixin.transformer.ClassInfo");
            Method applied = classInfo.getMethod("getAppliedMixins");
            Method name = classInfo.getMethod("getName");
            Collection<?> infos = allInfos(classInfo);
            // 1) Todos los parches que Mixin ha aplicado (cada parche se apunta en su propia ficha)
            Set<IMixinInfo> all = new LinkedHashSet<>();
            for (Object info : infos) {
                try {
                    @SuppressWarnings("unchecked")
                    Set<IMixinInfo> mixins = (Set<IMixinInfo>) applied.invoke(info);
                    if (mixins != null) {
                        all.addAll(List.copyOf(mixins));
                    }
                } catch (Throwable ignored) {
                    // (una ficha rara: se salta)
                }
            }
            // 2) Cada parche dice a qué clases de Minecraft va: se agrupan por clase y por mod
            Map<String, Set<String>> modsByClass = new java.util.HashMap<>();
            Map<String, Integer> patchesByClass = new java.util.HashMap<>();
            for (IMixinInfo mixin : all) {
                try {
                    int mod = ModResolver.ofClassName(mixin.getClassName());
                    String modId;
                    String modName;
                    if (mod >= ModResolver.FIRST_MOD) {
                        modId = ModResolver.id(mod);
                        modName = ModResolver.name(mod);
                    } else {
                        // (si no se sabe el mod por el paquete, se usa el nombre del archivo de parches: "mimod.mixins.json")
                        String config = mixin.getConfig() == null ? "?" : mixin.getConfig().getName();
                        modId = config.replace(".mixins.json", "").replace(".json", "");
                        modName = modId;
                    }
                    for (String target : mixin.getTargetClasses()) {
                        String className = target.replace('/', '.');
                        modsByClass.computeIfAbsent(className, k -> new LinkedHashSet<>()).add(modName);
                        patchesByClass.merge(className, 1, Integer::sum);
                        // (para el Análisis: qué clases de Minecraft parchea cada mod, y cuántas veces)
                        byMod.computeIfAbsent(modId, k -> new java.util.HashMap<>()).merge(className, 1, Integer::sum);
                    }
                } catch (Throwable ignored) {
                    // (un parche raro: se salta)
                }
            }
            postSites(all);
            for (Map.Entry<String, Set<String>> e : modsByClass.entrySet()) {
                String className = e.getKey();
                if (e.getValue().size() >= 2 && (className.startsWith("net.minecraft.") || className.startsWith("com.mojang."))) {
                    String simple = className.substring(className.lastIndexOf('.') + 1).replace('$', '.');
                    out.add(new Target(className, simple, HOT.contains(className), e.getValue().toArray(new String[0]), patchesByClass.get(className)));
                }
            }
            Monitor.LOG.info("[Comfy's Monitor] Parches (mixins): {} parches en {} clases, {} clases tocadas por 2 mods o más", all.size(), modsByClass.size(),
                    out.size());
            out.sort((a, b) -> {
                int c = Integer.compare(b.mods().length, a.mods().length);
                return c != 0 ? c : Boolean.compare(b.hot(), a.hot());
            });
            error = null;
        } catch (Throwable t) {
            error = t.getClass().getSimpleName();
            Monitor.LOG.info("[Comfy's Monitor] No se pudieron leer los parches (mixins) aplicados: {}", t.toString());
        }
        result = out.subList(0, Math.min(60, out.size()));
        BY_MOD = byMod;
    }

    // ---- QUIÉN PARCHEA CADA TROZO DE "MANO Y POST-PROCESO" (ver GpuTimer). Para cada parche de GameRenderer, LevelRenderer, Gui... se
    // lee su clase (los bytes del parche, con ASM) y se miran sus anotaciones: @Inject, @Redirect, @WrapOperation... dicen en qué método
    // y en qué sitio (@At) meten código. Con eso se decide en qué trozo cae. Es aproximado (no se sabe el orden exacto entre parches en el
    // mismo sitio), pero dice a quién mirar. POST_SITES[i] = texto del trozo i ("" = nadie); POST_UNSORTED = parches dentro de
    // GameRenderer.render que no se sabe en qué trozo caen
    public static volatile String[] POST_SITES = new String[GpuTimer.POST_SUBS];
    public static volatile String POST_UNSORTED = "";
    private static final Set<String> POST_CLASSES = Set.of("net.minecraft.client.renderer.GameRenderer",
            "net.minecraft.client.renderer.LevelRenderer", "net.minecraft.client.gui.Gui", "net.neoforged.neoforge.client.gui.GuiLayerManager",
            "net.minecraft.client.renderer.PostChain");

    static {
        java.util.Arrays.fill(POST_SITES, "");
    }

    private static void postSites(Set<IMixinInfo> all) {
        List<Map<String, Set<String>>> byTrozo = new ArrayList<>();
        for (int i = 0; i <= GpuTimer.POST_SUBS; i++) {
            byTrozo.add(new java.util.LinkedHashMap<>());
        }
        for (IMixinInfo mixin : all) {
            try {
                if (mixin.getClassName().startsWith("com.comfyghoster.comfysmonitor.")) {
                    // (los del propio monitor: son las marcas, no cuestan)
                    continue;
                }
                Set<String> targets = new java.util.HashSet<>();
                for (String t : mixin.getTargetClasses()) {
                    String c = t.replace('/', '.');
                    if (POST_CLASSES.contains(c)) {
                        targets.add(c);
                    }
                }
                if (targets.isEmpty()) {
                    continue;
                }
                org.objectweb.asm.tree.ClassNode node = mixinNode(mixin);
                if (node == null || node.methods == null) {
                    continue;
                }
                String mod = modName(mixin);
                for (org.objectweb.asm.tree.MethodNode m : node.methods) {
                    for (org.objectweb.asm.tree.AnnotationNode a : annotations(m)) {
                        siteOf(targets, m, a, mod, byTrozo);
                    }
                }
            } catch (Throwable ignored) {
                // (un parche que no se puede leer: se salta)
            }
        }
        String[] out = new String[GpuTimer.POST_SUBS];
        for (int i = 0; i < GpuTimer.POST_SUBS; i++) {
            out[i] = join(byTrozo.get(i));
        }
        POST_UNSORTED = join(byTrozo.get(GpuTimer.POST_SUBS));
        POST_SITES = out;
    }

    // "Mod (@Inject renderLevel TAIL, @WrapOperation render bindWrite); Otro (...)"
    private static String join(Map<String, Set<String>> byMod) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Set<String>> e : byMod.entrySet()) {
            if (sb.length() > 0) {
                sb.append("; ");
            }
            sb.append(e.getKey()).append(" (").append(String.join(", ", e.getValue())).append(')');
        }
        return sb.toString();
    }

    private static String modName(IMixinInfo mixin) {
        int mod = ModResolver.ofClassName(mixin.getClassName());
        if (mod >= ModResolver.FIRST_MOD) {
            return ModResolver.name(mod);
        }
        String config = mixin.getConfig() == null ? "?" : mixin.getConfig().getName();
        return config.replace(".mixins.json", "").replace(".json", "");
    }

    // La clase del parche tal como viene en el mod (Mixin la guarda; si no, se leen sus bytes del .jar)
    private static org.objectweb.asm.tree.ClassNode mixinNode(IMixinInfo mixin) {
        try {
            org.objectweb.asm.tree.ClassNode node = mixin.getClassNode(0);
            if (node != null) {
                return node;
            }
        } catch (Throwable ignored) {
            // (se prueba leyendo el archivo)
        }
        String path = mixin.getClassName().replace('.', '/') + ".class";
        try (java.io.InputStream in = MixinOverlap.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(in.readAllBytes()).accept(node, org.objectweb.asm.ClassReader.SKIP_CODE);
            return node;
        } catch (Throwable t) {
            return null;
        }
    }

    private static List<org.objectweb.asm.tree.AnnotationNode> annotations(org.objectweb.asm.tree.MethodNode m) {
        List<org.objectweb.asm.tree.AnnotationNode> list = new ArrayList<>();
        if (m.visibleAnnotations != null) {
            list.addAll(m.visibleAnnotations);
        }
        if (m.invisibleAnnotations != null) {
            list.addAll(m.invisibleAnnotations);
        }
        return list;
    }

    private static Object value(org.objectweb.asm.tree.AnnotationNode a, String key) {
        if (a.values == null) {
            return null;
        }
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (key.equals(a.values.get(i))) {
                return a.values.get(i + 1);
            }
        }
        return null;
    }

    // Un parche (una anotación de un método del parche): en qué trozo cae
    private static void siteOf(Set<String> targets, org.objectweb.asm.tree.MethodNode m, org.objectweb.asm.tree.AnnotationNode a, String mod,
            List<Map<String, Set<String>>> byTrozo) {
        String desc = a.desc == null ? "" : a.desc;
        String kind = desc.substring(desc.lastIndexOf('/') + 1).replace(";", "");
        List<String> methods = new ArrayList<>();
        if ("Overwrite".equals(kind)) {
            methods.add(m.name);
        } else {
            Object v = value(a, "method");
            if (v instanceof List<?> l) {
                for (Object o : l) {
                    methods.add(String.valueOf(o));
                }
            } else if (v instanceof String s) {
                methods.add(s);
            } else {
                return;
            }
        }
        // El sitio (@At): para @Inject es una lista; para los demás, uno solo
        Object at = value(a, "at");
        if (at instanceof List<?> l && !l.isEmpty()) {
            at = l.get(0);
        }
        String atValue = "";
        String atTarget = "";
        boolean after = false;
        if (at instanceof org.objectweb.asm.tree.AnnotationNode an) {
            Object v = value(an, "value");
            atValue = v == null ? "" : String.valueOf(v);
            Object t = value(an, "target");
            atTarget = t == null ? "" : String.valueOf(t);
            Object shift = value(an, "shift");
            after = shift instanceof String[] sh && sh.length > 1 && "AFTER".equals(sh[1]);
        }
        boolean wraps = kind.equals("Redirect") || kind.startsWith("Wrap") || kind.startsWith("Modify");
        for (String raw : methods) {
            String name = raw;
            int paren = name.indexOf('(');
            if (paren >= 0) {
                name = name.substring(0, paren);
            }
            name = name.substring(name.lastIndexOf(';') + 1).replace("*", "");
            for (String target : targets) {
                int trozo = trozo(target, name, kind, atValue, atTarget, after, wraps);
                if (trozo < 0) {
                    continue;
                }
                String simple = target.substring(target.lastIndexOf('.') + 1);
                String where = atTarget.isEmpty() ? atValue : shortTarget(atTarget) + (after ? " (después)" : "");
                String text = "@" + kind + " " + simple + "." + name + (where.isEmpty() ? "" : " " + where);
                byTrozo.get(trozo).computeIfAbsent(mod, k -> new LinkedHashSet<>()).add(text);
            }
        }
    }

    // "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V" -> "RenderTarget.bindWrite"
    private static String shortTarget(String target) {
        String t = target;
        int paren = t.indexOf('(');
        if (paren >= 0) {
            t = t.substring(0, paren);
        }
        int semi = t.lastIndexOf(';');
        String owner = semi > 0 ? t.substring(0, semi) : "";
        String method = semi >= 0 ? t.substring(semi + 1) : t;
        owner = owner.substring(owner.lastIndexOf('/') + 1);
        return owner.isEmpty() ? method : owner + "." + method;
    }

    // En qué trozo (0..POST_SUBS-1) cae un parche; POST_SUBS = dentro de GameRenderer.render pero sin saber dónde; -1 = fuera del post
    private static int trozo(String cls, String method, String kind, String atValue, String target, boolean after, boolean wraps) {
        boolean head = "HEAD".equals(atValue);
        boolean tail = "TAIL".equals(atValue) || "RETURN".equals(atValue);
        boolean whole = "Overwrite".equals(kind) || "WrapMethod".equals(kind);
        switch (cls) {
            case "net.minecraft.client.renderer.LevelRenderer":
                return "doEntityOutline".equals(method) ? 3 : -1;
            case "net.minecraft.client.gui.Gui":
            case "net.neoforged.neoforge.client.gui.GuiLayerManager":
                return "render".equals(method) && (head || whole) ? 5 : -1;
            case "net.minecraft.client.renderer.PostChain":
                // (PostChain se usa en muchos sitios; aquí solo cuenta el efecto de cámara del trozo 4)
                return "process".equals(method) ? 4 : -1;
            default:
                break;
        }
        if ("renderItemInHand".equals(method)) {
            return 1;
        }
        if ("renderLevel".equals(method)) {
            if (whole) {
                return GpuTimer.POST_SUBS;
            }
            if (target.contains("dispatchRenderStage")) {
                return after ? 1 : 0;
            }
            if (tail || target.contains("renderItemInHand") || target.contains("RenderSystem;clear")) {
                return 1;
            }
            // (lo demás de renderLevel va ANTES del mundo: no es de esta fase)
            return -1;
        }
        if (!"render".equals(method)) {
            return -1;
        }
        if (whole) {
            return GpuTimer.POST_SUBS;
        }
        if (head || tail) {
            // (al principio del fotograma o después de la interfaz: no es de esta fase)
            return -1;
        }
        if (target.contains("GameRenderer;renderLevel")) {
            return after || wraps ? 2 : -1;
        }
        if (target.contains("tryTakeScreenshotIfNeeded")) {
            return 2;
        }
        if (target.contains("doEntityOutline")) {
            return after ? 4 : 3;
        }
        if (target.contains("PostChain;process") || target.contains("disableBlend") || target.contains("disableDepthTest")
                || target.contains("resetTextureMatrix")) {
            return 4;
        }
        if (target.contains("Gui;render")) {
            return after ? -1 : 5;
        }
        if (target.contains("bindWrite") || target.contains("RenderSystem;clear") || target.contains("setOrtho")
                || target.contains("setProjectionMatrix") || target.contains("applyModelViewMatrix") || target.contains("Matrix4fStack")
                || target.contains("Lighting;setupFor3DItems") || target.contains("GuiGraphics;<init>") || target.contains("renderConfusionOverlay")
                || target.contains("renderItemActivationAnimation") || target.contains("getGuiFarPlane")) {
            return 5;
        }
        if (target.contains("Overlay") || target.contains("drawScreen") || target.contains("Screen") || target.contains("Toast")
                || target.contains("renderDebug") || target.contains("pauseGame") || target.contains("isWindowActive")) {
            // (pantallas, avisos y lo de antes del mundo: fuera de esta fase)
            return -1;
        }
        return GpuTimer.POST_SUBS;
    }

    // (para el Análisis) id del mod -> clase de Minecraft que parchea -> cuántos parches
    public static volatile Map<String, Map<String, Integer>> BY_MOD = Map.of();

    // Todas las clases que Mixin conoce (su caché interno); si no se puede, solo las calientes, una a una
    private static Collection<?> allInfos(Class<?> classInfo) throws Exception {
        try {
            Field cache = classInfo.getDeclaredField("cache");
            cache.setAccessible(true);
            Map<?, ?> map = (Map<?, ?>) cache.get(null);
            for (int attempt = 0; attempt < 3; attempt++) {
                try {
                    return new ArrayList<>(map.values());
                } catch (java.util.ConcurrentModificationException e) {
                    Thread.sleep(20);
                }
            }
        } catch (Throwable ignored) {
            // (no se puede abrir el caché: se piden las clases calientes de una en una)
        }
        Method fromCache = classInfo.getMethod("fromCache", String.class);
        List<Object> list = new ArrayList<>();
        for (String hot : HOT) {
            Object info = fromCache.invoke(null, hot.replace('.', '/'));
            if (info != null) {
                list.add(info);
            }
        }
        return list;
    }

    // Para los consejos: las clases calientes parcheadas por 3 mods o más
    static List<Target> hotOverlaps() {
        List<Target> list = new ArrayList<>();
        List<Target> all = result;
        if (all != null) {
            for (Target t : all) {
                if (t.hot() && t.mods().length >= 3) {
                    list.add(t);
                }
            }
        }
        return list;
    }
}
