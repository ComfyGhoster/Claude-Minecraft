package com.comfyghoster.comfysmonitor.core;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfysmonitor.mixin.LevelTickersAccessor;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;

// PUNTOS CALIENTES: los chunks (trozos de 16x16 bloques) con más entidades, más objetos tirados y más bloques con datos que "piensan"
// (hornos, tolvas, máquinas...). En un mundo de un jugador, además, cuánto tarda cada chunk en cada tick (sumando lo que tardan sus
// entidades y bloques). Sirve para encontrar la granja de 500 vacas o la sala de máquinas que hace ir lento el mundo.
// Solo se calcula mientras la pestaña Mundo está abierta: el recuento se hace en el hilo dueño de los datos (el del servidor en un mundo
// de un jugador, o el de dibujo con el mundo que ve el cliente), una vez cada 2 segundos
public final class Hotspots {
    private Hotspots() {
    }

    public record Spot(int chunkX, int chunkZ, int x, int y, int z, int entities, int items, int blockEntities, float tickMs, String topEntity) {
    }

    public record View(long builtMs, boolean server, Spot[] spots, int totalEntities, int totalBlockEntities) {
    }

    public static volatile View view;
    // Mientras sea "true", los parches de tiempo de entidades y bloques suman lo que tarda cada chunk (hilo del servidor)
    public static volatile boolean tracking;
    private static volatile long lastRequest;
    private static volatile boolean wanted;
    private static long nextScan;

    // ---- Tiempo por chunk (solo lo toca el hilo del servidor)
    private static final Long2LongOpenHashMap CHUNK_NS = new Long2LongOpenHashMap();
    private static int windowTicks;
    // (al abrir la pestaña o cambiar de mundo o dimensión se empieza de cero: los tiempos viejos son de otros chunks)
    private static volatile boolean restart;
    private static net.minecraft.client.multiplayer.ClientLevel lastLevel;

    public static void addTick(int chunkX, int chunkZ, long ns) {
        CHUNK_NS.addTo(ChunkPos.asLong(chunkX, chunkZ), ns);
    }

    // La pestaña Mundo pide datos frescos (hilo de dibujo, cada fotograma que se ve: como mucho uno cada 2 s)
    public static void request() {
        long now = System.nanoTime();
        lastRequest = now;
        if (!tracking) {
            restart = true;
            tracking = true;
        }
        if (now >= nextScan) {
            nextScan = now + 2_000_000_000L;
            wanted = true;
        }
    }

    // Cada tick del cliente (hilo de dibujo): si hace falta, se lanza el recuento donde toca
    public static void clientTick(Minecraft mc) {
        if (tracking && System.nanoTime() - lastRequest > 5_000_000_000L) {
            // (se cerró la pestaña: se deja de medir por chunk)
            tracking = false;
        }
        if (mc.level != lastLevel) {
            // (otro mundo u otra dimensión: los puntos de antes ya no valen, y no hay que retener el mundo viejo)
            lastLevel = mc.level;
            view = null;
            restart = true;
        }
        if (!wanted || mc.level == null || mc.player == null) {
            return;
        }
        wanted = false;
        try {
            IntegratedServer server = mc.getSingleplayerServer();
            if (server != null) {
                ResourceKey<Level> dimension = mc.level.dimension();
                server.execute(() -> scanServer(server, dimension));
            } else {
                scanClient(mc);
            }
        } catch (Throwable t) {
            Monitor.LOG.debug("[Comfy's Monitor] Error buscando puntos calientes: {}", t.toString());
        }
    }

    // Cada tick del servidor (para saber entre cuántos ticks repartir el tiempo de cada chunk)
    public static void serverTick() {
        restartIfNeeded();
        if (tracking) {
            windowTicks++;
        }
    }

    // (hilo del servidor)
    private static void restartIfNeeded() {
        if (restart) {
            restart = false;
            CHUNK_NS.clear();
            windowTicks = 0;
        }
    }

    private static final class Counts {
        int entities;
        int items;
        int blocks;
        Long2LongOpenHashMap types;
        String topEntity;
        int topCount;
    }

    private static void scanServer(IntegratedServer server, ResourceKey<Level> dimension) {
        try {
            restartIfNeeded();
            ServerLevel level = server.getLevel(dimension);
            if (level == null) {
                return;
            }
            Long2ObjectOpenHashMap<Counts> chunks = new Long2ObjectOpenHashMap<>();
            int total = 0;
            for (Entity e : level.getAllEntities()) {
                count(chunks, e);
                total++;
            }
            int blocks = 0;
            for (TickingBlockEntity ticker : ((LevelTickersAccessor) level).comfysmonitor$tickers()) {
                BlockPos pos = ticker.getPos();
                chunks.computeIfAbsent(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4), k -> new Counts()).blocks++;
                blocks++;
            }
            // El tiempo de cada chunk en la última ventana, repartido por tick
            int ticks = Math.max(1, windowTicks);
            Long2LongOpenHashMap times = new Long2LongOpenHashMap(CHUNK_NS);
            CHUNK_NS.clear();
            windowTicks = 0;
            publish(chunks, times, ticks, level, true, total, blocks);
        } catch (Throwable t) {
            Monitor.LOG.debug("[Comfy's Monitor] Error buscando puntos calientes en el servidor: {}", t.toString());
        }
    }

    private static void scanClient(Minecraft mc) {
        Long2ObjectOpenHashMap<Counts> chunks = new Long2ObjectOpenHashMap<>();
        int total = 0;
        for (Entity e : mc.level.entitiesForRendering()) {
            count(chunks, e);
            total++;
        }
        int blocks = 0;
        for (TickingBlockEntity ticker : ((LevelTickersAccessor) mc.level).comfysmonitor$tickers()) {
            BlockPos pos = ticker.getPos();
            chunks.computeIfAbsent(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4), k -> new Counts()).blocks++;
            blocks++;
        }
        publish(chunks, null, 1, mc.level, false, total, blocks);
    }

    private static void count(Long2ObjectOpenHashMap<Counts> chunks, Entity e) {
        Counts c = chunks.computeIfAbsent(ChunkPos.asLong(e.getBlockX() >> 4, e.getBlockZ() >> 4), k -> new Counts());
        c.entities++;
        if (e instanceof ItemEntity) {
            c.items++;
        }
        if (c.types == null) {
            c.types = new Long2LongOpenHashMap();
        }
        // (el tipo que más se repite en el chunk: se guarda por el número del tipo en el registro)
        int typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getId(e.getType());
        long n = c.types.addTo(typeId, 1) + 1;
        if (n > c.topCount) {
            c.topCount = (int) n;
            c.topEntity = e.getType().getDescription().getString();
        }
    }

    private static void publish(Long2ObjectOpenHashMap<Counts> chunks, Long2LongOpenHashMap times, int ticks, Level level, boolean server, int total,
            int blocks) {
        List<Spot> spots = new ArrayList<>();
        if (times != null) {
            for (long key : times.keySet()) {
                chunks.computeIfAbsent(key, k -> new Counts());
            }
        }
        for (var entry : chunks.long2ObjectEntrySet()) {
            long key = entry.getLongKey();
            Counts c = entry.getValue();
            float ms = times == null ? 0 : times.get(key) / 1e6f / ticks;
            if (c.entities + c.blocks < 3 && ms < 0.05f) {
                continue;
            }
            int cx = ChunkPos.getX(key);
            int cz = ChunkPos.getZ(key);
            spots.add(new Spot(cx, cz, cx * 16 + 8, 0, cz * 16 + 8, c.entities, c.items, c.blocks, ms,
                    c.topEntity == null ? "" : c.topEntity + " ×" + c.topCount));
        }
        // Lo que más pesa primero: el tiempo (si se sabe) y si no, cuántas cosas hay
        spots.sort((a, b) -> Float.compare(score(b), score(a)));
        int n = Math.min(10, spots.size());
        Spot[] top = new Spot[n];
        for (int i = 0; i < n; i++) {
            Spot s = spots.get(i);
            int y;
            try {
                y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, s.x(), s.z());
            } catch (Throwable t) {
                y = 100;
            }
            top[i] = new Spot(s.chunkX(), s.chunkZ(), s.x(), y, s.z(), s.entities(), s.items(), s.blockEntities(), s.tickMs(), s.topEntity());
        }
        view = new View(System.currentTimeMillis(), server, top, total, blocks);
    }

    private static float score(Spot s) {
        return s.tickMs() * 40.0f + s.entities() + s.items() * 0.5f + s.blockEntities() * 0.7f;
    }
}
