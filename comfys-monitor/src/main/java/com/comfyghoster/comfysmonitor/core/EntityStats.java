package com.comfyghoster.comfysmonitor.core;

import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntityType;

// Cuánto tarda cada TIPO de entidad (vacas, zombis, mobs de otros mods...) y de bloque con datos (cofres, hornos, máquinas...) en
// dibujarse y en "pensar" (su tick). Lo cronometran los mixins con System.nanoTime() (un reloj muy preciso) solo si el monitor mira con
// detalle. Cada tipo tiene su ficha (TypeStat); cada número de la ficha lo escribe un solo hilo:
// - dibujo: el hilo de dibujo
// - tick del servidor: el hilo del servidor
// - tick del cliente: el hilo de dibujo
// El resumen (en el hilo del muestreador) solo lee esas fichas y calcula cuánto han subido desde la última vez
public final class EntityStats {
    public static final class TypeStat {
        public final Object type;
        public final boolean block;
        public final String id;
        public final String namespace;
        long renderNs;
        long renderCalls;
        long tickNs;
        long tickCalls;
        long clientTickNs;
        long clientTickCalls;
        // (lo siguiente solo lo usa el muestreador: valores de la vez anterior y medias suavizadas)
        long prevRenderNs;
        long prevRenderCalls;
        long prevTickNs;
        long prevTickCalls;
        long prevClientTickNs;
        long prevClientTickCalls;
        float renderMsPerFrame;
        float renderPerFrame;
        float tickMsPerTick;
        float tickPerTick;
        float clientTickMsPerTick;
        float clientTickPerTick;
        long lastSeenNs;

        TypeStat(Object type, boolean block, ResourceLocation key) {
            this.type = type;
            this.block = block;
            this.id = key == null ? "?" : key.toString();
            this.namespace = key == null ? "?" : key.getNamespace();
        }
    }

    static final ConcurrentHashMap<Object, TypeStat> STATS = new ConcurrentHashMap<>(256);
    private static final int MAX_TYPES = 4096;

    // Profundidad: si un dibujo llama a otro dibujo (una entidad dentro de otra), solo se cuenta el de fuera, para no contarlo dos veces
    private static int entityRenderDepth;
    private static long entityRenderStart;
    private static int blockRenderDepth;
    private static long blockRenderStart;
    private static int serverEntityDepth;
    private static long serverEntityStart;
    private static int clientEntityDepth;
    private static long clientEntityStart;
    private static int serverBlockDepth;
    private static long serverBlockStart;
    private static int clientBlockDepth;
    private static long clientBlockStart;

    private EntityStats() {
    }

    private static TypeStat stat(Object type, boolean block) {
        TypeStat stat = STATS.get(type);
        if (stat == null && STATS.size() < MAX_TYPES) {
            ResourceLocation key = block ? BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey((BlockEntityType<?>) type)
                    : BuiltInRegistries.ENTITY_TYPE.getKey((EntityType<?>) type);
            stat = STATS.computeIfAbsent(type, t -> new TypeStat(t, block, key));
        }
        return stat;
    }

    // Al empezar cada fotograma: por si algo falló a medias (una excepción no llega al final del método)
    public static void resetRenderDepth() {
        entityRenderDepth = 0;
        blockRenderDepth = 0;
        clientEntityDepth = 0;
        clientBlockDepth = 0;
    }

    static void resetServerDepth() {
        serverEntityDepth = 0;
        serverBlockDepth = 0;
    }

    // ---- Dibujo (hilo de dibujo)

    public static void entityRenderStart() {
        if (entityRenderDepth++ == 0) {
            entityRenderStart = System.nanoTime();
        }
    }

    public static void entityRenderEnd(EntityType<?> type) {
        if (entityRenderDepth <= 0) {
            entityRenderDepth = 0;
            return;
        }
        if (--entityRenderDepth == 0) {
            long dt = System.nanoTime() - entityRenderStart;
            TypeStat stat = stat(type, false);
            if (stat != null) {
                stat.renderNs += dt;
                stat.renderCalls++;
            }
        }
    }

    public static void blockRenderStart() {
        if (blockRenderDepth++ == 0) {
            blockRenderStart = System.nanoTime();
        }
    }

    public static void blockRenderEnd(BlockEntityType<?> type) {
        if (blockRenderDepth <= 0) {
            blockRenderDepth = 0;
            return;
        }
        if (--blockRenderDepth == 0) {
            long dt = System.nanoTime() - blockRenderStart;
            TypeStat stat = stat(type, true);
            if (stat != null) {
                stat.renderNs += dt;
                stat.renderCalls++;
            }
        }
    }

    // ---- Ticks de entidades (servidor o cliente)

    public static void entityTickStart(boolean client) {
        if (client) {
            if (clientEntityDepth++ == 0) {
                clientEntityStart = System.nanoTime();
            }
        } else if (serverEntityDepth++ == 0) {
            serverEntityStart = System.nanoTime();
        }
    }

    // (devuelve lo que tardó, en ns, o -1: lo usa el mapa de puntos calientes)
    public static long entityTickEnd(boolean client, EntityType<?> type) {
        if (client) {
            if (clientEntityDepth <= 0) {
                clientEntityDepth = 0;
                return -1;
            }
            if (--clientEntityDepth == 0) {
                long dt = System.nanoTime() - clientEntityStart;
                TypeStat stat = stat(type, false);
                if (stat != null) {
                    stat.clientTickNs += dt;
                    stat.clientTickCalls++;
                }
                return dt;
            }
        } else {
            if (serverEntityDepth <= 0) {
                serverEntityDepth = 0;
                return -1;
            }
            if (--serverEntityDepth == 0) {
                long dt = System.nanoTime() - serverEntityStart;
                TypeStat stat = stat(type, false);
                if (stat != null) {
                    stat.tickNs += dt;
                    stat.tickCalls++;
                }
                return dt;
            }
        }
        return -1;
    }

    // ---- Ticks de bloques con datos (servidor o cliente)

    public static void blockTickStart(boolean client) {
        if (client) {
            if (clientBlockDepth++ == 0) {
                clientBlockStart = System.nanoTime();
            }
        } else if (serverBlockDepth++ == 0) {
            serverBlockStart = System.nanoTime();
        }
    }

    public static long blockTickEnd(boolean client, BlockEntityType<?> type) {
        if (client) {
            if (clientBlockDepth <= 0) {
                clientBlockDepth = 0;
                return -1;
            }
            if (--clientBlockDepth == 0) {
                long dt = System.nanoTime() - clientBlockStart;
                TypeStat stat = stat(type, true);
                if (stat != null) {
                    stat.clientTickNs += dt;
                    stat.clientTickCalls++;
                }
                return dt;
            }
        } else {
            if (serverBlockDepth <= 0) {
                serverBlockDepth = 0;
                return -1;
            }
            if (--serverBlockDepth == 0) {
                long dt = System.nanoTime() - serverBlockStart;
                TypeStat stat = stat(type, true);
                if (stat != null) {
                    stat.tickNs += dt;
                    stat.tickCalls++;
                }
                return dt;
            }
        }
        return -1;
    }
}
