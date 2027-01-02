package com.comfyghoster.comfysatmosphere.shadow;

import java.util.function.Consumer;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

// Las mallas de SOMBRA de las secciones de alrededor (ver SectionMesher), guardadas en la tarjeta gráfica. Se hacen poco a poco (un
// máximo de tiempo por fotograma, las más cercanas primero) y solo se rehacen las que cambian: al poner o quitar un bloque, o cuando llega
// el trozo de mundo de al lado (cambian los bordes)
public final class ShadowCasters {
    // Lo que se puede gastar en hacer mallas en cada fotograma (en nanosegundos): 2 ms
    private static final long BUDGET = 2_000_000L;
    // Cuántas secciones por debajo de la cámara se tienen en cuenta
    private static final int BELOW = 3;

    // Una sección ya hecha. buffer = null si no tiene nada que haga sombra
    public record Mesh(int x, int y, int z, VertexBuffer buffer, int quads) {
    }

    private static final Long2ObjectOpenHashMap<Mesh> MESHES = new Long2ObjectOpenHashMap<>();
    // Las que faltan por hacer (ordenadas: la más cercana al final) y las que hay que rehacer porque cambiaron
    static final LongArrayList QUEUE = new LongArrayList();
    private static final LongOpenHashSet QUEUED = new LongOpenHashSet();
    static final LongOpenHashSet DIRTY = new LongOpenHashSet();
    // Las que cambió el jugador (poner o quitar un bloque): van antes que nada, como mucho URGENT_MAX por fotograma
    private static final LongOpenHashSet URGENT = new LongOpenHashSet();
    private static final int URGENT_MAX = 4;
    // Al llegar trozos de mundo, el área se vuelve a recorrer como mucho cada tantos fotogramas (no en todos)
    private static final int RESCAN_SOON = 5;
    // Las mallas que quedaron lejos se liberan de la tarjeta gráfica poco a poco (al ir muy deprisa, o al teletransportarse, eran miles de
    // golpe): como mucho tantas por fotograma. Ya no se dibujan, así que da igual que tarden un poco en irse
    private static final java.util.ArrayDeque<VertexBuffer> TO_CLOSE = new java.util.ArrayDeque<>();
    private static final int CLOSE_PER_FRAME = 64;
    private static ByteBufferBuilder bytes;
    private static ClientLevel forLevel;
    private static int centerX = Integer.MIN_VALUE;
    private static int centerY;
    private static int centerZ;
    private static int radius;
    private static int rescan;
    // Sube cada vez que cambia alguna malla: el mapa de sombras sabe así que tiene que volver a dibujarse
    static long version;
    // ¿Hay entre los cambios alguno del jugador? (esos se ven enseguida)
    static boolean urgent;
    // Para las pruebas: cuántas caras hay en total
    static int quads;
    // Para las pruebas: lo que más ha tardado update en un fotograma (ns) y en cuántos fotogramas pasó de 10 ms, desde la última vez que
    // se leyó (lo lee la prueba "viaje": DevShadowStats, en src/dev)
    static long worstNs;
    static int slowFrames;

    private ShadowCasters() {
    }

    // Pone al día las mallas alrededor de la cámara (radio en bloques)
    static void update(ClientLevel level, Vec3 camera, int radiusBlocks) {
        long began = System.nanoTime();
        try {
            updateInner(level, camera, radiusBlocks);
        } finally {
            long took = System.nanoTime() - began;
            worstNs = Math.max(worstNs, took);
            if (took > 10_000_000L) {
                slowFrames++;
            }
        }
    }

    private static void updateInner(ClientLevel level, Vec3 camera, int radiusBlocks) {
        if (level != forLevel) {
            clear();
            forLevel = level;
        }
        int cx = SectionPos.blockToSectionCoord(camera.x);
        int cy = SectionPos.blockToSectionCoord(camera.y);
        int cz = SectionPos.blockToSectionCoord(camera.z);
        int r = (radiusBlocks + 15) >> 4;
        if (cx != centerX || cz != centerZ || cy != centerY || r != radius || --rescan <= 0) {
            scan(level, cx, cy, cz, r);
        }
        for (int i = 0; i < CLOSE_PER_FRAME && !TO_CLOSE.isEmpty(); i++) {
            TO_CLOSE.poll().close();
        }
        long start = System.nanoTime();
        // 1) Lo que cambió el jugador (poner o quitar un bloque): pocas secciones y se nota si tardan, así que van ya (como mucho
        //    URGENT_MAX por fotograma, aunque se pase del presupuesto)
        if (!URGENT.isEmpty()) {
            int done = 0;
            LongIterator pending = URGENT.iterator();
            while (pending.hasNext() && done < URGENT_MAX) {
                long key = pending.nextLong();
                pending.remove();
                if (MESHES.containsKey(key)) {
                    build(level, key);
                    urgent = true;
                    done++;
                }
            }
        }
        // 2) Las que faltan (ahí todavía no hay sombra), de la más cercana a la más lejana, dentro del presupuesto
        while (!QUEUE.isEmpty() && System.nanoTime() - start < BUDGET) {
            long key = QUEUE.removeLong(QUEUE.size() - 1);
            QUEUED.remove(key);
            if (inRange(key) && loaded(level, key)) {
                build(level, key);
            }
        }
        // 3) Las que hay que rehacer porque llegó el trozo de mundo de al lado (solo cambian sus bordes y mientras tanto se sigue viendo
        //    la sombra de antes): con lo que quede del presupuesto, las más cercanas primero. ANTES se rehacían todas de golpe en un solo
        //    fotograma y, al explorar (llegan muchos trozos a la vez), eso daba tirones de 100-300 ms
        if (!DIRTY.isEmpty() && System.nanoTime() - start < BUDGET) {
            long[] keys = DIRTY.toLongArray();
            LongArrays.quickSort(keys, (a, b) -> Integer.compare(distance(a), distance(b)));
            for (long key : keys) {
                if (System.nanoTime() - start >= BUDGET) {
                    break;
                }
                DIRTY.remove(key);
                if (MESHES.containsKey(key) && inRange(key)) {
                    build(level, key);
                }
            }
        }
    }

    // Recorre el área: quita las mallas que quedaron lejos y apunta las que faltan, de la más lejana a la más cercana
    private static void scan(ClientLevel level, int cx, int cy, int cz, int r) {
        centerX = cx;
        centerY = cy;
        centerZ = cz;
        radius = r;
        rescan = 40;
        MESHES.long2ObjectEntrySet().removeIf(entry -> {
            if (inRange(entry.getLongKey())) {
                return false;
            }
            closeLater(entry.getValue());
            return true;
        });
        QUEUE.clear();
        QUEUED.clear();
        int minY = Math.max(level.getMinSection(), cy - BELOW);
        int maxY = level.getMaxSection() - 1;
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                if (level.getChunkSource().getChunk(x, z, false) == null) {
                    continue;
                }
                for (int y = minY; y <= maxY; y++) {
                    long key = SectionPos.asLong(x, y, z);
                    if (!MESHES.containsKey(key) && QUEUED.add(key)) {
                        QUEUE.add(key);
                    }
                }
            }
        }
        QUEUE.sort((a, b) -> Integer.compare(distance(b), distance(a)));
    }

    private static int distance(long key) {
        int dx = SectionPos.x(key) - centerX;
        int dy = SectionPos.y(key) - centerY;
        int dz = SectionPos.z(key) - centerZ;
        return dx * dx + dy * dy * 4 + dz * dz;
    }

    private static boolean inRange(long key) {
        return Math.abs(SectionPos.x(key) - centerX) <= radius && Math.abs(SectionPos.z(key) - centerZ) <= radius
                && SectionPos.y(key) >= centerY - BELOW;
    }

    private static boolean loaded(ClientLevel level, long key) {
        return level.getChunkSource().getChunk(SectionPos.x(key), SectionPos.z(key), false) != null;
    }

    private static void build(ClientLevel level, long key) {
        if (bytes == null) {
            bytes = new ByteBufferBuilder(1 << 18);
        }
        int sx = SectionPos.x(key);
        int sy = SectionPos.y(key);
        int sz = SectionPos.z(key);
        MeshData data = SectionMesher.build(level, sx, sy, sz, bytes);
        VertexBuffer buffer = null;
        int count = 0;
        if (data != null) {
            count = data.drawState().vertexCount() / 4;
            buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            buffer.bind();
            buffer.upload(data);
            VertexBuffer.unbind();
        }
        Mesh old = MESHES.put(key, new Mesh(sx << 4, sy << 4, sz << 4, buffer, count));
        quads += count;
        if (old != null) {
            close(old);
        }
        if (buffer != null || (old != null && old.buffer() != null)) {
            version++;
        }
    }

    private static void closeLater(Mesh mesh) {
        if (mesh.buffer() != null) {
            quads -= mesh.quads();
            TO_CLOSE.add(mesh.buffer());
        }
    }

    private static void close(Mesh mesh) {
        if (mesh.buffer() != null) {
            quads -= mesh.quads();
            mesh.buffer().close();
        }
    }

    // Para dibujarlas (ShadowMap): todas las que tienen algo
    static void forEach(Consumer<Mesh> action) {
        for (Mesh mesh : MESHES.values()) {
            if (mesh.buffer() != null) {
                action.accept(mesh);
            }
        }
    }

    static int count() {
        return MESHES.size();
    }

    static int pending() {
        return QUEUE.size();
    }

    // Cambió un bloque: hay que rehacer su sección, y la de al lado si está en el borde (las caras que se tocan)
    public static void markBlock(BlockPos pos) {
        // (con las sombras apagadas no hay mallas: si se apuntara, la lista crecería sin fin)
        if (forLevel == null) {
            return;
        }
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        for (int dx = (x & 15) == 0 ? -1 : 0; dx <= ((x & 15) == 15 ? 1 : 0); dx++) {
            for (int dy = (y & 15) == 0 ? -1 : 0; dy <= ((y & 15) == 15 ? 1 : 0); dy++) {
                for (int dz = (z & 15) == 0 ? -1 : 0; dz <= ((z & 15) == 15 ? 1 : 0); dz++) {
                    URGENT.add(SectionPos.asLong((x >> 4) + dx, (y >> 4) + dy, (z >> 4) + dz));
                }
            }
        }
    }

    // Llegó un trozo de mundo: se rehacen poco a poco las secciones de los cuatro de al lado que tienen algo (sus caras del borde ya no se
    // ven; las vacías no cambian), y pronto se busca lo que falta
    public static void onChunkLoaded(ChunkPos chunk) {
        // (fastIterator: reutiliza el mismo objeto para cada entrada; el recorrido normal crea uno nuevo por entrada, basura)
        for (var it = MESHES.long2ObjectEntrySet().fastIterator(); it.hasNext();) {
            Long2ObjectMap.Entry<Mesh> entry = it.next();
            if (entry.getValue().buffer() == null) {
                continue;
            }
            long key = entry.getLongKey();
            int dx = Math.abs(SectionPos.x(key) - chunk.x);
            int dz = Math.abs(SectionPos.z(key) - chunk.z);
            if (dx + dz <= 1) {
                DIRTY.add(key);
            }
        }
        rescan = Math.min(rescan, RESCAN_SOON);
    }

    public static void clear() {
        while (!TO_CLOSE.isEmpty()) {
            TO_CLOSE.poll().close();
        }
        for (Mesh mesh : MESHES.values()) {
            close(mesh);
        }
        MESHES.clear();
        QUEUE.clear();
        QUEUED.clear();
        URGENT.clear();
        SectionMesher.forgetTypes();
        DIRTY.clear();
        forLevel = null;
        centerX = Integer.MIN_VALUE;
        quads = 0;
        version++;
    }
}
