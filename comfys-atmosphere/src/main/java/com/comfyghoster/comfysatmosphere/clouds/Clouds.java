package com.comfyghoster.comfysatmosphere.clouds;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL32;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// LAS NUBES DE COMFY'S ATMOSPHERE: nubes de vóxeles (cubitos) con volumen, torres de cúmulos, luz de verdad (arriba brillan, la base es
// azulada; doradas al atardecer, oscuras de noche y con tormenta) y un viento suave. Sustituyen a las nubes de Minecraft (y a las de
// Sodium, que dibuja las suyas en el mismo sitio).
//
// Cómo funciona:
//  - El cielo se parte en trozos de 256 x 256 bloques. Los cercanos se hacen con cubitos de 4 bloques, los de media distancia de 8 y
//    los lejanos de 16 (a lo lejos no se nota y cuestan mucho menos).
//  - Cada trozo lo construye un hilo aparte (CloudMesher), para no frenar el juego; aquí solo se suben a la gráfica (pocos por fotograma).
//  - El viento mueve el "mapa" de las nubes: los trozos no se rehacen al moverse, solo se desplazan al dibujarlos.
//  - Se dibujan después del terreno y del agua, con la profundidad de la escena: las montañas las tapan bien. Con "depth clamp" (una
//    opción de OpenGL) no se cortan aunque estén más lejos que la distancia de renderizado
public final class Clouds {
    public static ShaderInstance shader;
    // El de la primera pasada (solo profundidad): sin los cálculos de luz, que en esa pasada no se ven
    public static ShaderInstance depthShader;

    private static final int CHUNK = CloudMesher.CHUNK;
    // Bloques por tick que avanza el viento (hacia el este, como las nubes de Minecraft)
    static final double WIND = 0.06;
    // Hasta qué distancia del trozo (bloques) se usa cada tamaño de cubito
    private static final double NEAR = 448.0;
    private static final double MID = 1024.0;
    // Como mucho tantos trozos construyéndose a la vez y tantos subidos a la gráfica por fotograma
    private static final int MAX_IN_FLIGHT = 3;
    private static final int UPLOADS_PER_FRAME = 2;

    private static final class Chunk {
        final int cx;
        final int cz;
        VertexBuffer buffer;
        int voxel;
        int quads;
        int wanted;
        // Con qué versión de las opciones se construyó (si cambian, se rehace; mientras, se sigue dibujando el de antes)
        int builtVersion = -1;
        boolean building;
        // El "tiempo de las nubes" (minutos) con el que se construyó: las nubes cambian despacio, y cada trozo se rehace cada pocos segundos
        // (unos pocos por segundo, sin tirones)
        float builtTime = -1.0e9f;
        // La fuerza del evento de nubes con la que se construyó: mientras las nubes se apartan o vuelven, se rehace más a menudo
        float builtEvent;

        // (con el valor absoluto: si el tiempo va hacia atrás, con /time set, también se rehace; antes esos trozos se quedaban congelados en
        // otra hora y sus nubes ya no casaban con sus sombras, que siempre usan la hora de ahora, 2026-12-25)
        boolean needsBuild() {
            return !building && (voxel != wanted || builtVersion != version || Math.abs(cloudTime - builtTime) > REBUILD_MINUTES
                    || Math.abs(CloudEvents.strength() - builtEvent) > EVENT_STEP);
        }

        Chunk(int cx, int cz) {
            this.cx = cx;
            this.cz = cz;
        }
    }

    private record Built(long key, int voxel, int version, MeshData mesh, ByteBufferBuilder bytes, int quads) {
    }

    private static final Long2ObjectOpenHashMap<Chunk> CHUNKS = new Long2ObjectOpenHashMap<>();
    private static final ConcurrentLinkedQueue<Built> DONE = new ConcurrentLinkedQueue<>();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Comfy's Atmosphere clouds");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });
    private static int inFlight;
    // El viento del último fotograma (para la foto del evento de nubes de cada trozo que se construye)
    private static double lastWind;
    // LA NOCHE A TODA VELOCIDAD (Comfy's Cinematics, al dormir): los ticks de viento adelantados y en qué fotograma se pidió por última vez.
    // Mientras dura, la forma de las nubes se queda como está y solo se construyen los trozos que faltan: si no, cada pocos fotogramas todo lo
    // construido dejaría de valer (el sol gira y la hora corre) y el cielo se vaciaría
    private static double drift;
    private static int driftFrame = -1000;
    // Si cambian las opciones (altura, cantidad...), todo lo construido antes ya no vale
    static int version;
    // NUBES DINÁMICAS: el tiempo de las nubes en minutos de juego (con la hora del mundo: todos ven lo mismo) y cada cuánto se rehace cada trozo
    static volatile float cloudTime;
    private static final float REBUILD_MINUTES = 0.1f;
    // (cada cuánto cambio de la fuerza de un evento de nubes se rehace un trozo: unas 10 veces en la entrada de 30 s)
    private static final float EVENT_STEP = 0.1f;
    private static float builtAmount = -1.0f;
    private static float builtBase = Float.NaN;
    private static int frames;
    // ¿Se dibujaron nubes en el último fotograma? (si dejan de estar activas, se libera todo una vez, con cualquier estilo)
    private static boolean running;

    // Para las pruebas: cuántas caras se dibujaron en el último fotograma y cuántos trozos
    public static int drawnQuads;
    public static int drawnChunks;

    private static final Vector3f SUN = new Vector3f();
    // Hacia dónde estaba la luz cuando se construyeron los trozos (para sus sombras), y cuánto tiene que girar para rehacerlos (cos 4°)
    private static final Vector3f BUILT_LIGHT = new Vector3f(0.0f, 1.0f, 0.0f);
    private static final float LIGHT_TURN = 0.9976f;
    private static final Vector3f LIT = new Vector3f();
    private static final Vector3f SHADE = new Vector3f();
    // La neblina del estilo visual (se rellena en cada fotograma)
    private static final float[] STYLE_EXTRA = new float[4];

    private Clouds() {
    }

    // ¿Están nuestras nubes en lugar de las de Minecraft? (lo mira el Mixin que salta las nubes de Minecraft). En las dimensiones donde
    // las nuestras no se dibujan, no se quitan las suyas (una dimensión de otro mod puede tener nubes propias)
    public static boolean replacesVanilla() {
        ClientLevel level = Minecraft.getInstance().level;
        return available() && level != null && level.effects().skyType() == DimensionSpecialEffects.SkyType.NORMAL;
    }

    // Comfy's Cinematics, al dormir (por reflexión: NO renombrar): adelanta las nubes estos ticks de viento. false = ahora no las dibujamos nosotros
    public static boolean addDrift(double ticks) {
        if (!running) {
            return false;
        }
        drift += ticks;
        driftFrame = frames;
        return true;
    }

    private static boolean racing() {
        return frames - driftFrame < 5;
    }

    private static boolean available() {
        return Config.CUSTOM_CLOUDS.get() && shader != null && !IrisCompat.shaderPackInUse();
    }

    private static boolean active(ClientLevel level) {
        return available() && level != null && level.effects().skyType() == DimensionSpecialEffects.SkyType.NORMAL
                && Minecraft.getInstance().options.getCloudsType() != CloudStatus.OFF;
    }

    public static void render(Matrix4f modelView, Matrix4f projection, Camera camera, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (!active(level)) {
            if (running) {
                clear();
            }
            return;
        }
        running = true;
        // Los eventos de nubes: su fuerza en este fotograma (ver CloudEvents)
        CloudEvents.frame(level, partialTick);
        float amount = amount(level, partialTick);
        float base = Config.CLOUD_HEIGHT.get();
        boolean racing = racing() && builtAmount >= 0.0f;
        if (!racing) {
            cloudTime = (float) ((level.getDayTime() % 24_000_000L + partialTick) / 1200.0);
        }
        light(level, partialTick);
        // (la lluvia cambia la cantidad poco a poco: solo se rehace todo si cambia de verdad). Y las sombras que unas partes de la nube
        // dan a otras dependen de dónde esté el sol: cuando ha girado más de unos 4 grados, se rehacen (poco a poco, trozo a trozo)
        if (racing) {
            // (los trozos nuevos, con las sombras de la luz de ahora)
            BUILT_LIGHT.set(SUN);
        } else if (Math.abs(amount - builtAmount) > 0.04f || base != builtBase || SUN.dot(BUILT_LIGHT) < LIGHT_TURN) {
            builtAmount = amount;
            builtBase = base;
            BUILT_LIGHT.set(SUN);
            version++;
        }
        // (la velocidad del viento se elige en las opciones: 1 = la de antes)
        double wind = (level.getGameTime() % 100_000_000L + partialTick + drift) * WIND * Config.CLOUD_WIND_SPEED.get();
        lastWind = wind;
        Vec3 cam = camera.getPosition();
        double fx = cam.x + wind;
        double fz = cam.z;
        double radius = Config.CLOUD_DISTANCE.get();
        if (frames++ % (racing ? 2 : 10) == 0) {
            updateChunks(fx, fz, radius);
        }
        // ¿La cámara está dentro de una nube? (para la niebla espesa de dentro y para no ver los cubitos por dentro)
        float target = Config.CLOUD_INSIDE_FOG.get() ? insideAmount(fx, fz, cam.y, amount, base) : 0.0f;
        inside += (target - inside) * 0.12f;
        if (inside < 0.002f) {
            inside = 0.0f;
        }
        // Con Ceguera u Oscuridad no se ven (antes salían blancas en plena oscuridad); al pasarse, vuelven desde cerca hacia lejos
        float sight = com.comfyghoster.comfysatmosphere.fog.FogOnScreen.sight(camera);
        CloudShadows.tick(WORKER, cam, wind, amount, base, cloudTime, SUN.x, SUN.y, SUN.z, lastDay);
        // LOS OTROS ESTILOS (pixel art y realista): no usan los trozos de cubitos, sino el mapa de las nubes
        com.comfyghoster.comfysatmosphere.Config.CloudStyle style = Config.CLOUD_STYLE.get();
        if (style != com.comfyghoster.comfysatmosphere.Config.CloudStyle.CUBES && CloudStyles.shadersReady(style)) {
            if (!CHUNKS.isEmpty()) {
                for (Chunk chunk : CHUNKS.values()) {
                    close(chunk);
                }
                CHUNKS.clear();
                version++;
            }
            // (lo que aún estuviera construyendo el hilo se recoge y se tira)
            upload();
            CloudMap.tick(WORKER, cam, wind, amount, base, cloudTime, (int) radius);
            if (sight < 0.02f) {
                return;
            }
            CloudStyles.render(style, modelView, projection, cam, wind, radius * sight, Config.CLOUD_WIND_SPEED.get(), SUN, LIT, SHADE, glow, inside);
            return;
        }
        upload();
        if (sight < 0.02f) {
            return;
        }
        draw(modelView, projection, camera, cam, wind, radius * sight, level, partialTick);
    }

    // Más nubes con lluvia y con tormenta. TIEMPO DE CADA DÍA: cada día del juego tiene su cielo (casi siempre despejado o con algunas
    // nubes, de vez en cuando nublado) y se pasa de uno a otro poco a poco, así las nubes se forman y se deshacen
    static float amount(ClientLevel level, float partialTick) {
        float rain = level.getRainLevel(partialTick);
        float thunder = level.getThunderLevel(partialTick);
        float daily = 0.0f;
        if (Config.CLOUD_DAILY_VARIETY.get()) {
            double days = (level.getDayTime() + partialTick) / 24000.0 + 0.3;
            long d = (long) Math.floor(days);
            float f = (float) (days - d);
            f = f * f * (3.0f - 2.0f * f);
            daily = Mth.lerp(f, dayWeather(d), dayWeather(d + 1));
        }
        return Mth.clamp(Config.CLOUD_AMOUNT.get().floatValue() + daily + rain * 0.35f + thunder * 0.15f, 0.0f, 1.0f);
    }

    // Cuánto cambia la cantidad de nubes un día: de -0.25 (despejado) a +0.25 (nublado), casi siempre hacia lo despejado
    private static float dayWeather(long day) {
        long h = day * 0x9E3779B97F4A7C15L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        float r = (h >>> 40) / (float) (1L << 24);
        return -0.25f + 0.5f * r * r;
    }

    // Qué trozos hacen falta alrededor de la cámara (en el mapa de las nubes), con qué tamaño de cubito, y cuáles sobran
    private static void updateChunks(double fx, double fz, double radius) {
        int minX = Mth.floor((fx - radius) / CHUNK);
        int maxX = Mth.floor((fx + radius) / CHUNK);
        int minZ = Mth.floor((fz - radius) / CHUNK);
        int maxZ = Mth.floor((fz + radius) / CHUNK);
        double reach = radius + CHUNK * 0.75;
        boolean fine = com.comfyghoster.comfysatmosphere.Config.CLOUD_FINE_DETAIL.get();
        for (var it = CHUNKS.values().iterator(); it.hasNext();) {
            Chunk chunk = it.next();
            if (distance(chunk.cx, chunk.cz, fx, fz) > reach + CHUNK) {
                close(chunk);
                it.remove();
            }
        }
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                double d = distance(cx, cz, fx, fz);
                if (d > reach) {
                    continue;
                }
                long key = key(cx, cz);
                Chunk chunk = CHUNKS.get(key);
                if (chunk == null) {
                    chunk = new Chunk(cx, cz);
                    CHUNKS.put(key, chunk);
                }
                // (con las nubes finas, Alto/Máximo: cubitos de 2 bloques cerca, de 4 a media distancia y de 8 a lo lejos)
                chunk.wanted = fine ? (d < NEAR ? 2 : d < MID ? 4 : 8) : (d < NEAR ? 4 : d < MID ? 8 : 16);
            }
        }
        // Los que hay que (re)hacer, del más cercano al más lejano, sin pasarse de MAX_IN_FLIGHT a la vez
        while (inFlight < (racing() ? 2 * MAX_IN_FLIGHT : MAX_IN_FLIGHT)) {
            Chunk best = null;
            double bestD = Double.MAX_VALUE;
            for (Chunk chunk : CHUNKS.values()) {
                if (chunk.needsBuild()) {
                    double d = distance(chunk.cx, chunk.cz, fx, fz);
                    if (d < bestD) {
                        bestD = d;
                        best = chunk;
                    }
                }
            }
            if (best == null) {
                break;
            }
            submit(best);
        }
    }

    private static void submit(Chunk chunk) {
        chunk.building = true;
        inFlight++;
        int voxel = chunk.wanted;
        int v = version;
        float cloudT = cloudTime;
        chunk.builtTime = cloudT;
        double[] event = CloudEvents.fieldSnapshot(lastWind);
        chunk.builtEvent = CloudEvents.strength();
        float amount = builtAmount;
        float base = builtBase;
        float lx = BUILT_LIGHT.x;
        float ly = BUILT_LIGHT.y;
        float lz = BUILT_LIGHT.z;
        long key = key(chunk.cx, chunk.cz);
        double ox = (double) chunk.cx * CHUNK;
        double oz = (double) chunk.cz * CHUNK;
        WORKER.execute(() -> {
            ByteBufferBuilder bytes = null;
            try {
                bytes = new ByteBufferBuilder(64 * 1024);
                int[] quads = new int[1];
                CloudField.time = cloudT;
                CloudField.event = event;
                MeshData mesh = CloudMesher.build(ox, oz, voxel, amount, base, lx, ly, lz, bytes, quads);
                DONE.add(new Built(key, voxel, v, mesh, bytes, quads[0]));
            } catch (Throwable t) {
                ComfysAtmosphere.LOGGER.warn("Comfy's Atmosphere: could not build a cloud chunk", t);
                DONE.add(new Built(key, voxel, v, null, bytes, 0));
            }
        });
    }

    // Lo que ya construyó el hilo de las nubes, a la gráfica (pocos por fotograma: subir una malla grande tarda)
    private static void upload() {
        int uploads = 0;
        Built built;
        while (uploads < UPLOADS_PER_FRAME && (built = DONE.poll()) != null) {
            inFlight = Math.max(0, inFlight - 1);
            Chunk chunk = CHUNKS.get(built.key());
            try {
                if (chunk == null || built.version() != version) {
                    if (chunk != null) {
                        chunk.building = false;
                    }
                    continue;
                }
                chunk.building = false;
                chunk.voxel = built.voxel();
                chunk.builtVersion = built.version();
                if (built.mesh() == null) {
                    close(chunk);
                    continue;
                }
                chunk.quads = built.quads();
                if (chunk.buffer == null) {
                    chunk.buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                }
                chunk.buffer.bind();
                chunk.buffer.upload(built.mesh());
                VertexBuffer.unbind();
                uploads++;
            } finally {
                if (built.bytes() != null) {
                    built.bytes().close();
                }
            }
        }
    }

    private static void draw(Matrix4f modelView, Matrix4f projection, Camera camera, Vec3 cam, double wind, double radius, ClientLevel level,
            float partialTick) {
        drawnQuads = 0;
        drawnChunks = 0;
        if (CHUNKS.isEmpty()) {
            return;
        }
        GpuCost.begin(GpuCost.CLOUDS);
        float[] fog = RenderSystem.getShaderFogColor();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        // Sin esto, lo que está más lejos que la distancia de renderizado se cortaría
        GL11.glEnable(GL32.GL_DEPTH_CLAMP);

        // LA CPU TRABAJA PARA AHORRARLE A LA GRÁFICA: antes de dibujar se eligen los trozos que se ven y se ordenan de cerca a lejos.
        //  - Fuera de la pantalla (a los lados, arriba, abajo o detrás) no se mandan: la gráfica no procesa sus vértices. Se usan los
        //    planos de la vista SALVO el lejano: con el "depth clamp" las nubes se ven más allá de la distancia de renderizado.
        //  - De cerca a lejos: lo cercano escribe primero su profundidad y la gráfica descarta pronto (antes de calcular la luz) los
        //    puntos de las nubes de detrás que quedan tapados
        int visible = pickVisible(modelView, projection, cam, wind, (double) Config.CLOUD_HEIGHT.get());
        float fadeW = Math.min(1.0f, inside * 1.5f);

        // NUBES SEMITRANSPARENTES sin artefactos: primero solo la PROFUNDIDAD (sin color), así de cada nube queda solo su cara más cercana;
        // luego el COLOR con mezcla, solo en esas caras (las de detrás ya no pasan la prueba de profundidad y no se ven a través).
        // La primera pasada usa un programa mínimo (depthShader): solo el desvanecimiento, sin luz
        ShaderInstance first = depthShader != null ? depthShader : shader;
        first.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, Minecraft.getInstance().getWindow());
        first.safeGetUniform("Fade").set((float) (radius * 0.72), (float) radius, glow, fadeW);
        first.apply();
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.depthMask(true);
        drawVisible(first, visible, cam, wind);
        first.clear();

        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, Minecraft.getInstance().getWindow());
        shader.safeGetUniform("SunDir").set(SUN.x, SUN.y, SUN.z);
        shader.safeGetUniform("LitColor").set(LIT.x, LIT.y, LIT.z);
        shader.safeGetUniform("ShadeColor").set(SHADE.x, SHADE.y, SHADE.z);
        shader.safeGetUniform("SkyColor").set(fog[0], fog[1], fog[2]);
        shader.safeGetUniform("Fade").set((float) (radius * 0.72), (float) radius, glow, fadeW);
        // La neblina del estilo visual para las nubes más allá de la distancia de dibujado (la mezcla final las toma por cielo)
        float[] extra = STYLE_EXTRA;
        com.comfyghoster.comfysatmosphere.post.ColorStyle.extra(partialTick, extra);
        shader.safeGetUniform("StyleHaze").set(com.comfyghoster.comfysatmosphere.post.ColorStyle.HAZE_R,
                com.comfyghoster.comfysatmosphere.post.ColorStyle.HAZE_G, com.comfyghoster.comfysatmosphere.post.ColorStyle.HAZE_B,
                !com.comfyghoster.comfysatmosphere.IrisCompat.shaderPackInUse() ? extra[1] : 0.0f);
        shader.safeGetUniform("StyleFar").set(Minecraft.getInstance().gameRenderer.getDepthFar(), 0.0f, 0.0f, 0.0f);
        shader.apply();
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(false);
        drawnQuads = 0;
        drawnChunks = 0;
        drawVisible(shader, visible, cam, wind);
        for (int i = 0; i < visible; i++) {
            drawnQuads += VISIBLE[i].quads;
        }
        drawnChunks = visible;
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        VertexBuffer.unbind();
        shader.clear();

        GL11.glDisable(GL32.GL_DEPTH_CLAMP);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        GpuCost.end(GpuCost.CLOUDS);
    }

    // Los trozos que se dibujan este fotograma, ya ordenados de cerca a lejos (arrays fijos: sin basura por fotograma)
    private static Chunk[] VISIBLE = new Chunk[64];
    private static double[] VISIBLE_DIST = new double[64];
    private static final Matrix4f VIEW_PROJ = new Matrix4f();
    private static final org.joml.FrustumIntersection VIEW_CULL = new org.joml.FrustumIntersection();

    // Elige (en la CPU) los trozos que se ven y los ordena de cerca a lejos. Devuelve cuántos hay en VISIBLE
    private static int pickVisible(Matrix4f modelView, Matrix4f projection, Vec3 cam, double wind, double base) {
        // Las posiciones van relativas a la cámara (como en el shader: Position + ChunkOffset), así que basta proyección x vista
        VIEW_CULL.set(projection.mul(modelView, VIEW_PROJ), false);
        // Alto de la caja de cada trozo: de un poco por debajo de la base hasta lo más alto que puede llegar una torre (de sobra)
        float minY = (float) (base - 32.0 - cam.y);
        float maxY = (float) (base + 320.0 - cam.y);
        int n = 0;
        for (Chunk chunk : CHUNKS.values()) {
            if (chunk.buffer == null || chunk.quads <= 0) {
                continue;
            }
            float ox = (float) ((double) chunk.cx * CHUNK - wind - cam.x);
            float oz = (float) ((double) chunk.cz * CHUNK - cam.z);
            // PLANE_PZ = el plano lejano, que es el ÚLTIMO que se mira: si solo falla ese, el trozo está dentro de los demás y se ve
            // (por el depth clamp). Cualquier otro plano = fuera de la pantalla
            int hit = VIEW_CULL.intersectAab(ox, minY, oz, ox + CHUNK, maxY, oz + CHUNK);
            if (hit != org.joml.FrustumIntersection.INSIDE && hit != org.joml.FrustumIntersection.INTERSECT
                    && hit != org.joml.FrustumIntersection.PLANE_PZ) {
                continue;
            }
            // Distancia (en horizontal) al punto del trozo más cercano a la cámara
            double dx = Math.max(Math.max(ox, -(ox + CHUNK)), 0.0);
            double dz = Math.max(Math.max(oz, -(oz + CHUNK)), 0.0);
            double d = dx * dx + dz * dz;
            if (n == VISIBLE.length) {
                VISIBLE = java.util.Arrays.copyOf(VISIBLE, n * 2);
                VISIBLE_DIST = java.util.Arrays.copyOf(VISIBLE_DIST, n * 2);
            }
            // Ordenar al meter (por inserción: son pocas decenas de trozos)
            int i = n++;
            while (i > 0 && VISIBLE_DIST[i - 1] > d) {
                VISIBLE[i] = VISIBLE[i - 1];
                VISIBLE_DIST[i] = VISIBLE_DIST[i - 1];
                i--;
            }
            VISIBLE[i] = chunk;
            VISIBLE_DIST[i] = d;
        }
        // (no dejar trozos viejos colgando del array: si se borran, que se puedan liberar)
        for (int i = n; i < VISIBLE.length && VISIBLE[i] != null; i++) {
            VISIBLE[i] = null;
        }
        return n;
    }

    private static void drawVisible(ShaderInstance program, int visible, Vec3 cam, double wind) {
        Uniform offset = program.getUniform("ChunkOffset");
        for (int i = 0; i < visible; i++) {
            Chunk chunk = VISIBLE[i];
            if (offset != null) {
                offset.set((float) ((double) chunk.cx * CHUNK - wind - cam.x), (float) -cam.y, (float) ((double) chunk.cz * CHUNK - cam.z));
                offset.upload();
            }
            chunk.buffer.bind();
            chunk.buffer.draw();
        }
    }

    // De dónde viene la luz y de qué color son la parte iluminada y la base, según la hora y el tiempo
    private static void light(ClientLevel level, float partialTick) {
        float angle = level.getTimeOfDay(partialTick) * Mth.TWO_PI;
        // (el sol sale por el este, +X, y se pone por el oeste)
        float sx = -Mth.sin(angle);
        float sy = Mth.cos(angle);
        float day = CloudField.smooth(-0.22f, 0.3f, sy);
        lastDay = day;
        // El sol cerca del horizonte: luz cálida
        float sunset = (1.0f - CloudField.smooth(0.0f, 0.42f, Math.abs(sy))) * CloudField.smooth(-0.3f, 0.05f, sy);
        float rain = level.getRainLevel(partialTick);
        float thunder = level.getThunderLevel(partialTick);
        if (sy > -0.1f) {
            SUN.set(sx, sy, 0.0f).normalize();
        } else {
            // De noche, la luz de la luna (en el lado contrario)
            SUN.set(-sx, -sy, 0.0f).normalize();
        }
        LIT.set(NIGHT_LIT).lerp(DAY_LIT, day).lerp(SUNSET_LIT, sunset * 0.9f);
        SHADE.set(NIGHT_SHADE).lerp(DAY_SHADE, day).lerp(SUNSET_SHADE, sunset * 0.75f);
        // Con lluvia, grises; con tormenta, oscuras
        float grey = Mth.clamp(rain * 0.8f + thunder * 0.3f, 0.0f, 1.0f);
        float lum = (LIT.x + LIT.y + LIT.z) / 3.0f * 0.62f;
        LIT.lerp(GREY.set(lum, lum, lum * 1.04f), grey);
        lum = (SHADE.x + SHADE.y + SHADE.z) / 3.0f * 0.5f;
        SHADE.lerp(GREY.set(lum, lum, lum * 1.06f), grey);
        // El brillo a contraluz: algo de día, mucho al atardecer, casi nada de noche o con lluvia
        glow = (0.25f * day + 0.75f * sunset) * (1.0f - grey * 0.8f);
        // Luna de sangre: las nubes se tiñen de rojo oscuro (lo de arriba, con el brillo rojo del cielo)
        float blood = com.comfyghoster.comfysatmosphere.sky.LunarEvents.bloodMoonAmount(level, partialTick);
        if (blood > 0.001f) {
            LIT.lerp(GREY.set(0.42f, 0.07f, 0.06f), blood * 0.8f);
            SHADE.lerp(GREY.set(0.14f, 0.02f, 0.02f), blood * 0.7f);
        }
        // Luna zombie: nubes de un verde grisáceo apagado
        float zombie = com.comfyghoster.comfysatmosphere.sky.LunarEvents.zombieMoonAmount(level, partialTick);
        if (zombie > 0.001f) {
            LIT.lerp(GREY.set(0.24f, 0.32f, 0.22f), zombie * 0.75f);
            SHADE.lerp(GREY.set(0.07f, 0.10f, 0.06f), zombie * 0.65f);
        }
    }

    private static float glow;
    // Cuánto es de día (0 noche, 1 día), para la fuerza de las sombras de las nubes
    private static float lastDay = 1.0f;

    // Los colores de la luz y de la sombra de las nubes (de día, al atardecer, de noche), creados una vez
    private static final Vector3f DAY_LIT = new Vector3f(1.0f, 0.99f, 0.96f);
    private static final Vector3f SUNSET_LIT = new Vector3f(1.0f, 0.62f, 0.40f);
    private static final Vector3f NIGHT_LIT = new Vector3f(0.30f, 0.34f, 0.48f);
    private static final Vector3f DAY_SHADE = new Vector3f(0.56f, 0.60f, 0.80f);
    private static final Vector3f SUNSET_SHADE = new Vector3f(0.40f, 0.31f, 0.52f);
    private static final Vector3f NIGHT_SHADE = new Vector3f(0.09f, 0.11f, 0.18f);
    private static final Vector3f GREY = new Vector3f();

    private static double distance(int cx, int cz, double fx, double fz) {
        double dx = (cx + 0.5) * CHUNK - fx;
        double dz = (cz + 0.5) * CHUNK - fz;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    private static void close(Chunk chunk) {
        if (chunk.buffer != null) {
            chunk.buffer.close();
            chunk.buffer = null;
        }
        chunk.quads = 0;
    }

    // Al cambiar de mundo o recargar los recursos: se tira todo (lo que llegue del hilo después se descarta)
    public static void clear() {
        running = false;
        // (sin nubes no se está dentro de ninguna: si no, la niebla espesa se quedaba puesta para siempre)
        inside = 0.0f;
        CloudShadows.clear();
        CloudMap.clear();
        CloudStyles.clear();
        for (Chunk chunk : CHUNKS.values()) {
            close(chunk);
        }
        CHUNKS.clear();
        version++;
        builtAmount = -1.0f;
        Built built;
        while ((built = DONE.poll()) != null) {
            inFlight = Math.max(0, inFlight - 1);
            if (built.bytes() != null) {
                built.bytes().close();
            }
        }
    }

    // DENTRO DE UNA NUBE: 0 = fuera, 1 = bien metido. Se mira la columna de la cámara y cuatro a su alrededor (a 6 bloques) con el mismo
    // campo que dibuja las nubes y sus sombras: cuánto queda hasta la base y hasta la cima en cada una. Entra y sale suave al acercarse
    // al borde (unos pocos bloques)
    private static float inside;
    private static final float[] PROBE = new float[2];

    public static float inside() {
        return inside;
    }

    // El color de la niebla de dentro: el de la parte iluminada de la nube (blanco de día, gris con lluvia, oscuro de noche), algo
    // mezclado con el de la sombra
    public static float insideRed() {
        return LIT.x * 0.7f + SHADE.x * 0.3f;
    }

    public static float insideGreen() {
        return LIT.y * 0.7f + SHADE.y * 0.3f;
    }

    public static float insideBlue() {
        return LIT.z * 0.7f + SHADE.z * 0.3f;
    }

    private static float insideAmount(double x, double z, double y, float amount, float base) {
        if (y < base - 60.0 || y > base + 180.0) {
            return 0.0f;
        }
        // (con el evento de nubes de ahora: este hilo no usa el del hilo de las nubes)
        double[] event = CloudEvents.fieldSnapshot(lastWind);
        float sum = 0.0f;
        double[][] offsets = { { 0, 0 }, { 6, 0 }, { -6, 0 }, { 0, 6 }, { 0, -6 } };
        float[] weights = { 0.4f, 0.15f, 0.15f, 0.15f, 0.15f };
        for (int n = 0; n < offsets.length; n++) {
            if (CloudField.column(x + offsets[n][0], z + offsets[n][1], amount, base, PROBE, event)) {
                float depth = (float) Math.min(y - PROBE[0], PROBE[1] - y);
                sum += weights[n] * CloudField.smooth(-1.5f, 4.0f, depth);
            }
        }
        return sum;
    }
}
