package com.comfyghoster.comfysatmosphere.clouds;

import java.nio.ByteBuffer;
import java.util.concurrent.Executor;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryUtil;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GlHelp;
import com.comfyghoster.comfysatmosphere.IrisCompat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

// LAS SOMBRAS DE LAS NUBES SOBRE EL TERRENO. Un mapa 2D (256 x 256 de 4 bloques, o 128 x 128 de 8 sin el modo detallado, cubriendo SPAN bloques alrededor de la cámara) de lo cubierto que está
// el cielo en cada punto: 0 = cielo despejado, 1 = nube gruesa. Se calcula con el mismo campo de nubes que las dibuja (CloudField), en el
// hilo de las nubes, una vez por segundo; entre medias se desplaza con el viento igual que las nubes, así que las manchas se mueven solas.
// El shader del terreno (ca_cloudSun en terrain_fragment.glsl) mira desde cada píxel hacia el sol hasta la altura de las nubes y oscurece
// solo la luz del sol/cielo, nunca la de las antorchas.
//
// Unidad de textura: la 9 (las otras de Atmosphere: 4 la máscara del viento, 5 sombras del terreno, 6 de las entidades, 7 la profundidad
// del agua; Shine usa la 8, la 11 y la 14)
public final class CloudShadows {
    private static final int UNIT = 9;
    private static final float HEIGHT_RANGE = 208.0f;
    // El ancho del difuminado del borde (sigma, en bloques): la penumbra queda de unos 3 x BLUR bloques de degradado
    private static final float BLUR = 11.0f;
    private static final float SPAN = 1024.0f;
    private static final long REFRESH_MS = 1000L;

    private static int texture = -1;
    private static boolean ready;
    // La esquina del mapa en coordenadas del CAMPO de nubes (= mundo + viento) y la altura media de las nubes
    private static double originX;
    private static double originZ;
    private static float cloudY;
    private static float baseY;
    private static int texRes;
    private static volatile int pendingRes;
    // Lo que acaba de calcular el hilo de las nubes, pendiente de subir a la gráfica
    private static volatile byte[] pending;
    private static volatile double pendingX;
    private static volatile double pendingZ;
    private static volatile boolean busy;
    private static long lastStart;
    // Cuándo se subió el último mapa (el shader pasa del anterior al nuevo en REFRESH_MS) y el último calculado (solo el hilo de las nubes)
    private static long uploadedAt;
    private static float[] prevCover;
    private static double prevX;
    private static double prevZ;
    private static int prevRes;
    // Estado de este fotograma (lo pone tick, antes de dibujar el terreno)
    private static double wind;
    private static Vec3 cam = Vec3.ZERO;
    private static float sunX;
    private static float sunY = 1.0f;
    private static float sunZ;
    private static float strength;

    private CloudShadows() {
    }

    static boolean enabled() {
        return Config.CLOUD_SHADOWS.get() && !IrisCompat.shaderPackInUse();
    }

    // Cada fotograma, desde Clouds.render (las nubes se dibujan antes que el terreno). light = hacia el sol (o la luna), day = 1 de día
    static void tick(Executor worker, Vec3 camera, double windNow, float amount, float base, float time, float lx, float ly, float lz,
            float day) {
        if (!enabled()) {
            strength = 0.0f;
            return;
        }
        wind = windNow;
        cam = camera;
        sunX = lx;
        sunY = ly;
        sunZ = lz;
        cloudY = base + 12.0f;
        baseY = base;
        // LA FUERZA SEGÚN LA HORA Y EL TIEMPO: solo con el SOL (de noche, con la luna, nada); al amanecer y al atardecer, el sol bajo
        // atraviesa mucho aire y la sombra se diluye (se apaga suave); con lluvia el cielo es una capa gris uniforme y casi no hay manchas;
        // y con el cielo casi todo cubierto, la sombra también se suaviza (todo está igual de oscuro, sin contraste)
        float high = CloudField.smooth(0.06f, 0.5f, ly);
        float sunUp = day * day;
        float rain = 0.0f;
        if (Minecraft.getInstance().level != null) {
            rain = Minecraft.getInstance().level.getRainLevel(1.0f);
        }
        float overcast = 1.0f - 0.6f * CloudField.smooth(0.55f, 0.9f, lastCover);
        float target = Config.CLOUD_SHADOW_STRENGTH.get().floatValue() * high * sunUp * (1.0f - 0.85f * rain) * overcast;
        // (sin saltos: se acerca poco a poco al valor nuevo)
        strength += (target - strength) * 0.05f;
        if (Math.abs(target - strength) < 0.002f) {
            strength = target;
        }
        boolean detail = Config.CLOUD_SHADOW_DETAIL.get();
        long now = System.currentTimeMillis();
        if (!busy && now - lastStart > REFRESH_MS) {
            busy = true;
            lastStart = now;
            // Detallado: 256 x 256 de 4 bloques (como los cubitos cercanos de las nubes); normal: 128 x 128 de 8 (como los de media distancia)
            int res = detail ? 256 : 128;
            float cell = SPAN / res;
            // (la esquina, pegada a la rejilla de las nubes: así cada pixel del mapa es siempre el mismo trozo de nube y no "nada")
            double ox = Math.floor((camera.x + windNow - SPAN * 0.5) / cell) * cell;
            double oz = Math.floor((camera.z - SPAN * 0.5) / cell) * cell;
            // (los eventos de nubes: una foto para el hilo, que deforma el campo igual que para las nubes)
            double[] event = CloudEvents.fieldSnapshot(windNow);
            worker.execute(() -> {
                try {
                    CloudField.time = time;
                    CloudField.event = event;
                    float[] out = new float[2];
                    float[] cover = new float[res * res];
                    float[] mid = new float[res * res];
                    for (int j = 0; j < res; j++) {
                        for (int i = 0; i < res; i++) {
                            int k = j * res + i;
                            if (CloudField.column(ox + (i + 0.5) * cell, oz + (j + 0.5) * cell, amount, base, out)) {
                                // (una capa fina tapa poco; una nube gruesa, casi todo)
                                cover[k] = Math.min(1.0f, 0.25f + (out[1] - out[0]) / 14.0f);
                                mid[k] = (out[0] + out[1]) * 0.5f;
                            } else {
                                mid[k] = Float.NaN;
                            }
                        }
                    }
                    // EL BORDE SUAVE DE VERDAD: un desenfoque gaussiano grande (unos BLUR bloques), aquí y no en el shader. Así la penumbra
                    // es un degradado ancho y continuo, sin la forma de los bloques de la nube ni manchas, trazos o contornos
                    float[] height = new float[res * res];
                    for (int k = 0; k < res * res; k++) {
                        height[k] = Float.isNaN(mid[k]) ? base + 12.0f : mid[k];
                    }
                    blur(cover, res, BLUR / cell);
                    blur(height, res, BLUR / cell);
                    // El mapa anterior en esta misma rejilla (los dos están pegados a la rejilla del campo: es mover pixeles enteros), para
                    // pasar de uno a otro poco a poco en el shader
                    float[] before = shifted(res, cell, ox, oz);
                    byte[] data = new byte[res * res * 4];
                    float sum = 0.0f;
                    for (int k = 0; k < res * res; k++) {
                        float c = cover[k];
                        if (debugPattern) {
                            int i = k % res;
                            int j = k / res;
                            c = ((i / 8 + j / 8) & 1) == 0 ? 1.0f : 0.0f;
                        }
                        // G: la altura de la nube (mitad), de base-48 a base+160; sin nube, la altura media
                        float h = height[k];
                        float g = Math.max(0.0f, Math.min(1.0f, (h - base + 48.0f) / HEIGHT_RANGE));
                        data[k * 4] = (byte) (int) (c * 255.0f);
                        data[k * 4 + 1] = (byte) (int) (g * 255.0f);
                        data[k * 4 + 2] = (byte) (int) (Math.min(1.0f, before[k]) * 255.0f);
                        data[k * 4 + 3] = (byte) 255;
                        sum += c;
                    }
                    lastCover = sum / (res * res);
                    prevCover = cover;
                    prevX = ox;
                    prevZ = oz;
                    prevRes = res;
                    pendingX = ox;
                    pendingZ = oz;
                    pendingRes = res;
                    pending = data;
                } finally {
                    busy = false;
                }
            });
        }
        byte[] data = pending;
        if (data != null) {
            pending = null;
            int res = pendingRes;
            if (res != texRes) {
                allocated = false;
                texRes = res;
            }
            uploadTexture(data, res);
            uploadedAt = System.currentTimeMillis();
            originX = pendingX;
            originZ = pendingZ;
            ready = true;
        }
    }

    // Desenfoque gaussiano separable (primero en x, luego en z) de sigma pixeles del mapa; fuera del mapa se repite el borde
    private static void blur(float[] v, int res, float sigma) {
        int r = Math.max(1, (int) Math.ceil(sigma * 2.5f));
        float[] w = new float[r + 1];
        float sum = 0.0f;
        for (int i = 0; i <= r; i++) {
            w[i] = (float) Math.exp(-0.5 * i * i / (sigma * sigma));
            sum += i == 0 ? w[i] : 2.0f * w[i];
        }
        for (int i = 0; i <= r; i++) {
            w[i] /= sum;
        }
        float[] tmp = new float[res * res];
        for (int j = 0; j < res; j++) {
            for (int i = 0; i < res; i++) {
                float a = v[j * res + i] * w[0];
                for (int o = 1; o <= r; o++) {
                    a += (v[j * res + Math.max(i - o, 0)] + v[j * res + Math.min(i + o, res - 1)]) * w[o];
                }
                tmp[j * res + i] = a;
            }
        }
        for (int j = 0; j < res; j++) {
            for (int i = 0; i < res; i++) {
                float a = tmp[j * res + i] * w[0];
                for (int o = 1; o <= r; o++) {
                    a += (tmp[Math.max(j - o, 0) * res + i] + tmp[Math.min(j + o, res - 1) * res + i]) * w[o];
                }
                v[j * res + i] = a;
            }
        }
    }

    // El mapa anterior (ya difuminado) colocado en la rejilla del nuevo; lo que no tenía, 0
    private static float[] shifted(int res, float cell, double ox, double oz) {
        float[] out = new float[res * res];
        float[] old = prevCover;
        if (old == null || prevRes != res) {
            return out;
        }
        int di = (int) Math.round((ox - prevX) / cell);
        int dj = (int) Math.round((oz - prevZ) / cell);
        for (int j = 0; j < res; j++) {
            int sj = j + dj;
            if (sj < 0 || sj >= res) {
                continue;
            }
            for (int i = 0; i < res; i++) {
                int si = i + di;
                if (si >= 0 && si < res) {
                    out[j * res + i] = old[sj * res + si];
                }
            }
        }
        return out;
    }

    // OJO (crash del driver de AMD, atio6axx.dll, en glTexImage2D): otros mods (Sodium, Distant Horizons, Diorama...) suben texturas con un
    // "pixel unpack buffer" enlazado o dejan cambiados ROW_LENGTH / SKIP_PIXELS / SKIP_ROWS. Si al subir la nuestra siguen así, el driver lee
    // fuera de nuestra memoria y tumba el juego. Por eso: se guarda ese estado, se pone limpio, se sube y se deja como estaba. Además la
    // textura se crea UNA vez (glTexImage2D) y después solo se actualiza (glTexSubImage2D), y se comprueba el tamaño de los datos
    private static boolean allocated;

    private static void uploadTexture(byte[] data, int res) {
        if (data == null || data.length != res * res * 4) {
            return;
        }
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int previousPbo = GL11.glGetInteger(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
        int rowLength = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
        int skipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
        int skipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
        int alignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
        if (texture < 0) {
            texture = GL11.glGenTextures();
            allocated = false;
        }
        ByteBuffer buffer = MemoryUtil.memAlloc(data.length);
        try {
            buffer.put(data).flip();
            org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            if (!allocated) {
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, res, res, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                allocated = true;
            } else {
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, res, res, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
            }
            // (sin mipmaps: el mapa ya va difuminado y el shader lo lee con una curva bicúbica; los mipmaps dejaban bandas y manchas)
        } finally {
            MemoryUtil.memFree(buffer);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, rowLength);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, skipPixels);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, skipRows);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, alignment);
            org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER, previousPbo);
        }
    }

    // Dónde están los uniforms de la sombra de las nubes en un programa: {info, mapa, suave, sampler}, o null si no los tiene
    public static int[] locate(int program) {
        int info = program == 0 ? -1 : GL20.glGetUniformLocation(program, "ca_CloudShadowInfo");
        if (info < 0) {
            return null;
        }
        return new int[] { info, GL20.glGetUniformLocation(program, "ca_CloudShadowMap"), GL20.glGetUniformLocation(program, "ca_CloudShadowSoft"),
                GL20.glGetUniformLocation(program, "ca_CloudShadow") };
    }

    private static final int[] TERRAIN = new int[4];

    // Lo llama SodiumPatch cada vez que Sodium prepara su shader del terreno
    public static void upload(int program) {
        // (lo mismo que locate, pero recordando dónde está cada cosa en los programas de Sodium)
        int info = program == 0 ? -1 : GlHelp.location(program, "ca_CloudShadowInfo");
        if (info < 0) {
            return;
        }
        TERRAIN[0] = info;
        TERRAIN[1] = GlHelp.location(program, "ca_CloudShadowMap");
        TERRAIN[2] = GlHelp.location(program, "ca_CloudShadowSoft");
        TERRAIN[3] = GlHelp.location(program, "ca_CloudShadow");
        uploadTo(TERRAIN, false);
    }

    // Con el programa ya en uso. entity = un shader de entidades de Minecraft (ShaderInstanceMixin): la misma sombra, si la opción lo permite
    public static void uploadTo(int[] at, boolean entity) {
        if (at == null) {
            return;
        }
        // (el sampler siempre en su unidad, aunque esté apagado: dos samplers en la misma unidad dan problemas en algunas tarjetas)
        GL20.glUniform1i(at[3], UNIT);
        boolean off = !ready || strength <= 0.001f || Minecraft.getInstance().level == null || sunY < 0.05f
                || entity && !Config.CLOUD_SHADOWS_ENTITIES.get();
        if (off) {
            GL20.glUniform4f(at[0], 0.0f, SPAN, 0.0f, !entity && (debugPattern || maskView) ? 1.0f : 0.0f);
            return;
        }
        GlHelp.bind2D(UNIT, texture);
        // (la fuerza, escalada: con la opción de serie, 0.7, una nube espesa a mediodía quita casi todo el sol directo, como la sombra de
        // un árbol; antes se quedaba en un tercio y apenas se notaba)
        GL20.glUniform4f(at[0], Math.min(1.0f, strength * 1.4f), SPAN, (float) (cloudY - cam.y), !entity && (debugPattern || maskView) ? 1.0f : 0.0f);
        GL20.glUniform4f(at[1], (float) (originX - wind - cam.x), (float) (originZ - cam.z), sunX / sunY, sunZ / sunY);
        // x: bloques por pixel del mapa; z: del mapa anterior al nuevo (0 a 1, en REFRESH_MS desde que se subió); w: la base de las nubes
        // respecto a la cámara (para leer la altura guardada en el canal G)
        float blend = Math.min(1.0f, (System.currentTimeMillis() - uploadedAt) / (float) REFRESH_MS);
        GL20.glUniform4f(at[2], SPAN / Math.max(texRes, 1), 0.0f, blend, (float) (baseY - cam.y));
    }

    // Para las pruebas
    public static String debug() {
        return "sombraNubes listo=" + ready + " fuerza=" + strength + " sol=" + sunX + "," + sunY + "," + sunZ + " nubesY-cam=" + (cloudY - cam.y)
                + " origen=" + (originX - wind - cam.x) + "," + (originZ - cam.z) + " tex=" + texture + " cobertura=" + lastCover;
    }

    static volatile float lastCover;
    // Para las pruebas: un tablero de ajedrez en vez de las nubes (para ver que el terreno lee el mapa)
    public static volatile boolean debugPattern;
    // Para las pruebas: el terreno pinta solo la máscara de la sombra (rojo = sombra), con las nubes de verdad
    public static volatile boolean maskView;

    // Al cambiar de mundo: el mapa viejo ya no vale
    static void clear() {
        ready = false;
        pending = null;
    }
}
