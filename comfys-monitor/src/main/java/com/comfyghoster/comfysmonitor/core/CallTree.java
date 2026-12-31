package com.comfyghoster.comfysmonitor.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

// ÁRBOL DE LLAMADAS de un mod (pestaña Mods, al desplegar un mod): qué funciones del mod llaman a cuáles y cuánto tiempo se lleva cada
// una. Se construye con las mismas fotos de la pila que ya hace el muestreador, solo para el mod que se está mirando:
//   (quién de Minecraft llama al mod) → función del mod → función que llama → ... → donde estaba trabajando de verdad
// Lo hace el hilo del muestreador (nunca el de dibujo), con un máximo de nodos, y una vez por segundo prepara la lista ya ordenada
// que dibuja el panel (CallTree.view)
public final class CallTree {
    private CallTree() {
    }

    // El mod que se mira (lo pone la pestaña Mods al desplegar uno; -1 = ninguno)
    public static volatile int focus = -1;

    private static final int MAX_NODES = 3000;
    private static final int MAX_DEPTH = 24;
    // (todo esto solo lo toca el hilo del muestreador)
    private static int current = -1;
    private static final int[] parent = new int[MAX_NODES];
    private static final int[] label = new int[MAX_NODES];
    private static final int[] count = new int[MAX_NODES];
    private static final int[] self = new int[MAX_NODES];
    private static int nodes;
    private static int samples;
    private static final HashMap<Long, Integer> CHILD = new HashMap<>();
    private static final HashMap<String, Integer> LABEL_ID = new HashMap<>();
    private static final List<String> LABELS = new ArrayList<>();

    // Una fila para el panel: profundidad, texto, % del tiempo del mod (con lo que llama) y % propio
    public record Row(int id, int depth, String label, float pct, float selfPct, boolean children) {
    }

    public record View(int mod, int samples, Row[] rows) {
    }

    public static volatile View view;

    // (hilo del muestreador) una foto de la pila que se le ha dado a "mod"
    static void add(StackTraceElement[] stack, int mod) {
        int f = focus;
        if (f != current) {
            reset(f);
        }
        if (f < 0 || mod != f) {
            return;
        }
        // La línea más EXTERIOR del mod: por donde entra Minecraft al mod
        int outer = -1;
        for (int i = stack.length - 1; i >= 0; i--) {
            int c = ModResolver.classify(stack[i]);
            if (c >= 0 && (c & ~ModResolver.WRAP) == f) {
                outer = i;
                break;
            }
        }
        if (outer < 0) {
            return;
        }
        samples++;
        // El primer nodo: "función del mod ← quién la llamó"
        String caller = outer + 1 < stack.length ? shortName(stack[outer + 1]) : "?";
        int node = child(-1, shortName(stack[outer]) + "  ←  " + caller);
        if (node < 0) {
            return;
        }
        count[node]++;
        int depth = 1;
        for (int i = outer - 1; i >= 0 && depth < MAX_DEPTH; i--, depth++) {
            int next = child(node, shortName(stack[i]));
            if (next < 0) {
                break;
            }
            node = next;
            count[node]++;
        }
        self[node]++;
    }

    private static int child(int parentNode, String text) {
        Integer id = LABEL_ID.get(text);
        if (id == null) {
            if (LABELS.size() >= 20_000) {
                return -1;
            }
            id = LABELS.size();
            LABELS.add(text);
            LABEL_ID.put(text, id);
        }
        long key = ((long) parentNode << 32) | (id & 0xFFFFFFFFL);
        Integer existing = CHILD.get(key);
        if (existing != null) {
            return existing;
        }
        if (nodes >= MAX_NODES) {
            return -1;
        }
        int n = nodes++;
        parent[n] = parentNode;
        label[n] = id;
        count[n] = 0;
        self[n] = 0;
        CHILD.put(key, n);
        return n;
    }

    // "com.autor.mod.render.Cosa.dibujar" -> "Cosa.dibujar"
    private static String shortName(StackTraceElement e) {
        String cls = e.getClassName();
        int dot = cls.lastIndexOf('.');
        return (dot >= 0 ? cls.substring(dot + 1) : cls) + "." + e.getMethodName();
    }

    private static void reset(int mod) {
        current = mod;
        nodes = 0;
        samples = 0;
        CHILD.clear();
        LABEL_ID.clear();
        LABELS.clear();
        view = null;
    }

    // (hilo del muestreador, una vez por segundo) la lista ya ordenada: cada nodo seguido de sus hijos, del que más gasta al que menos
    static void publish() {
        if (current < 0 || samples == 0) {
            return;
        }
        List<List<Integer>> kids = new ArrayList<>(nodes);
        List<Integer> roots = new ArrayList<>();
        for (int i = 0; i < nodes; i++) {
            kids.add(null);
        }
        for (int i = 0; i < nodes; i++) {
            if (parent[i] < 0) {
                roots.add(i);
            } else {
                List<Integer> list = kids.get(parent[i]);
                if (list == null) {
                    list = new ArrayList<>();
                    kids.set(parent[i], list);
                }
                list.add(i);
            }
        }
        List<Row> rows = new ArrayList<>();
        float total = samples;
        int minCount = Math.max(1, samples / 100);
        walk(roots, kids, 0, rows, total, minCount);
        view = new View(current, samples, rows.toArray(new Row[0]));
    }

    private static void walk(List<Integer> list, List<List<Integer>> kids, int depth, List<Row> rows, float total, int minCount) {
        if (list == null || depth > 16) {
            return;
        }
        list.sort((a, b) -> Integer.compare(count[b], count[a]));
        for (int n : list) {
            if (count[n] < minCount || rows.size() >= 90) {
                continue;
            }
            List<Integer> children = kids.get(n);
            rows.add(new Row(n, depth, LABELS.get(label[n]), count[n] * 100.0f / total, self[n] * 100.0f / total, children != null && !children.isEmpty()));
            walk(children, kids, depth + 1, rows, total, minCount);
        }
    }
}
