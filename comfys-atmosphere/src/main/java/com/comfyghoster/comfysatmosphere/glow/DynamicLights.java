package com.comfyghoster.comfysatmosphere.glow;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryUtil;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GlHelp;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.GlowSquid;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.SpectralArrow;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

// LUCES DINÁMICAS PROPIAS (2026-12-22). Lo que da luz y SE MUEVE: la antorcha o el farol que lleva un jugador (o un mob) en la mano, una
// antorcha tirada en el suelo, un mob ardiendo, un blaze, una bola de fuego... ilumina el terreno a su alrededor, del color de su luz.
//
// En qué se diferencia de LambDynamicLights (que sube los números de luz de los bloques y obliga a Minecraft a REHACER los trozos de mundo):
//  1) AQUÍ (procesador): cuando una luz se mueve, se calcula hasta dónde llega IGUAL que la luz de Minecraft (se expande de bloque en bloque y
//     pierde 1 nivel en cada paso; los bloques opacos la cortan, el agua y las hojas la frenan) → un muro la para de verdad. La luz sale de la
//     posición EXACTA de la llama (con decimales), no del centro de un bloque: al andar crece y decrece suave, sin saltos
//  2) El resultado se guarda en una TEXTURA 3D: una caja de 64 x 64 x 64 bloques alrededor de la cámara con la luz (y su color) de cada bloque.
//     Solo se vuelve a subir la parte que cambió
//  3) El shader del terreno de Sodium (terrain_fragment.glsl, ca_dynamicLight) la lee en cada píxel, suavizada entre bloques por la tarjeta
//     gráfica: si es más fuerte que la luz de bloques que ya tiene, el píxel se ilumina con la curva de luz de Minecraft (noche, brillo...)
//     y el color de la fuente. Ningún trozo de mundo se rehace
// Con un shaderpack de Iris no hace nada (el shaderpack manda). Con LambDynamicLights también instalado, gana la más fuerte de las dos
public final class DynamicLights {
    // El tamaño de la caja (bloques por lado), cuánto se mueve la cámara antes de recolocarla y el máximo de luces a la vez
    private static final int N = 64;
    private static final int RECENTER = 8;
    private static final int MAX = 16;
    // Hasta qué distancia de la cámara cuenta una luz (bloques) y su alcance máximo (nivel 15 = 15 bloques)
    private static final double RANGE = 30.0;
    private static final int REACH = 16;
    private static final int UNIT = 11;

    private record Source(long key, double x, double y, double z, float level, float r, float g, float b) {
    }

    private static final float[] ORANGE = { 1.0f, 0.49f, 0.06f };
    private static final float[] YELLOW = { 1.0f, 0.84f, 0.5f };
    private static final float[] CYAN = { 0.35f, 0.9f, 0.85f };
    private static final float[] WHITE = { 1.0f, 0.97f, 0.92f };

    // Lo que da cada objeto en la mano (nivel y color), apuntado la primera vez que se pregunta
    private static final Map<Item, float[]> ITEMS = new IdentityHashMap<>();
    private static final float[] NONE = new float[0];

    // La caja: esquina (coordenadas del mundo), la luz combinada de cada bloque por canal (niveles 0-15) y lo que frena la luz cada bloque
    // (-1 = aún no mirado)
    private static int ox;
    private static int oy;
    private static int oz;
    private static boolean placed;
    private static final float[] LR = new float[N * N * N];
    private static final float[] LG = new float[N * N * N];
    private static final float[] LB = new float[N * N * N];
    private static final byte[] OPACITY = new byte[N * N * N];
    // La luz de una fuente mientras se calcula (una caja de 33 x 33 x 33 a su alrededor) y la cola de bloques por visitar
    private static final int S = REACH * 2 + 1;
    private static final float[] LOCAL = new float[S * S * S];
    private static final int[] QUEUE = new int[S * S * S];
    private static final boolean[] QUEUED = new boolean[S * S * S];

    private static List<Source> current = new ArrayList<>();
    // La zona que hay que rehacer en este fotograma (en coordenadas de la caja; min > max = nada)
    private static int dx0;
    private static int dy0;
    private static int dz0;
    private static int dx1 = -1;
    private static int dy1 = -1;
    private static int dz1 = -1;

    private static int texture;
    private static ByteBuffer buffer;
    private static boolean active;
    private static float flicker = 1.0f;
    private static Vec3 camera = Vec3.ZERO;
    // Para las pruebas: cuántas luces hay y cuánto tardó el último cálculo
    private static long lastNanos;

    // Comfy's Animations (opcional, por reflexión): cuánto alza un jugador la antorcha de cada mano (la llama sube y se adelanta)
    private static boolean torchLooked;
    private static java.lang.reflect.Method torchRaised;
    private static java.lang.reflect.Method torchRaisedMain;

    private DynamicLights() {
    }

    // ---- Cada fotograma, antes de dibujar el terreno (AtmosphereEvents, AFTER_SKY)
    public static void frame(Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        active = level != null && Config.DYNAMIC_LIGHTS.get() && !IrisCompat.shaderPackInUse();
        if (!active) {
            if (!current.isEmpty()) {
                current = new ArrayList<>();
                placed = false;
            }
            return;
        }
        camera = cam;
        long start = System.nanoTime();
        ensureTexture();
        // ¿Hay que recolocar la caja? (la cámara se alejó de su centro): todo de nuevo
        int wantX = Mth.floor(cam.x) - N / 2;
        int wantY = Mth.floor(cam.y) - N / 2;
        int wantZ = Mth.floor(cam.z) - N / 2;
        boolean full = !placed || Math.abs(wantX - ox) >= RECENTER || Math.abs(wantY - oy) >= RECENTER || Math.abs(wantZ - oz) >= RECENTER;
        if (full) {
            ox = wantX;
            oy = wantY;
            oz = wantZ;
            placed = true;
            Arrays.fill(OPACITY, (byte) -1);
            markAll();
        }
        List<Source> next = gather(level, cam, partial);
        // Lo que cambió: las luces que aparecen, desaparecen o se mueven marcan su zona (la de antes y la de ahora)
        if (!full) {
            for (Source s : next) {
                Source old = find(current, s.key);
                if (old == null) {
                    markAround(s);
                } else if (Math.abs(old.x - s.x) > 0.01 || Math.abs(old.y - s.y) > 0.01 || Math.abs(old.z - s.z) > 0.01
                        || Math.abs(old.level - s.level) > 0.02) {
                    markAround(old);
                    markAround(s);
                }
            }
            for (Source old : current) {
                if (find(next, old.key) == null) {
                    markAround(old);
                }
            }
        }
        current = next;
        if (dx0 <= dx1 && dy0 <= dy1 && dz0 <= dz1) {
            rebuild(level);
            upload();
            dx1 = -1;
            dy1 = -1;
            dz1 = -1;
            dx0 = N;
            dy0 = N;
            dz0 = N;
        }
        // El parpadeo de las llamas (todas a la vez: suave, nunca se apaga)
        float t = (com.comfyghoster.comfysatmosphere.GameClock.millis() % 100000L) / 1000.0f;
        flicker = 0.955f + 0.025f * Mth.sin(t * 7.3f) + 0.02f * Mth.sin(t * 13.1f + 1.7f);
        lastNanos = System.nanoTime() - start;
    }

    // Un bloque cambió (ClientLevelMixin): lo que frena la luz ahí se vuelve a mirar, y las luces de alrededor se recalculan
    public static void onBlockChanged(BlockPos pos) {
        if (!placed) {
            return;
        }
        int x = pos.getX() - ox;
        int y = pos.getY() - oy;
        int z = pos.getZ() - oz;
        if (x < 0 || y < 0 || z < 0 || x >= N || y >= N || z >= N) {
            return;
        }
        OPACITY[x + N * (y + N * z)] = -1;
        for (Source s : current) {
            if (Math.abs(s.x - pos.getX()) <= REACH && Math.abs(s.y - pos.getY()) <= REACH && Math.abs(s.z - pos.getZ()) <= REACH) {
                markAround(s);
            }
        }
    }

    // ---- Para las ENTIDADES (fase 3): mobs, jugadores, lo que llevan en la mano, los brazos en primera persona, los cofres y las partículas
    // reciben su luz de Minecraft como un número de 0 a 15 calculado en el procesador. Los mixins (EntityRendererMixin, LevelRendererLightMixin)
    // se quedan con el mayor entre ese número y la luz dinámica de aquí. El COLOR lo pone luego el shader de entidades (entity_vertex.glsl)

    // La luz dinámica en ese punto del mundo (0-15), suavizada entre los bloques de alrededor como la lee la tarjeta gráfica. Solo desde el
    // hilo de dibujo (la caja se rehace en él)
    public static float levelAt(double x, double y, double z) {
        if (!active || !placed || current.isEmpty()) {
            return 0.0f;
        }
        double fx = x - ox - 0.5;
        double fy = y - oy - 0.5;
        double fz = z - oz - 0.5;
        int x0 = Mth.floor(fx);
        int y0 = Mth.floor(fy);
        int z0 = Mth.floor(fz);
        if (x0 < 0 || y0 < 0 || z0 < 0 || x0 + 1 >= N || y0 + 1 >= N || z0 + 1 >= N) {
            return 0.0f;
        }
        float tx = (float) (fx - x0);
        float ty = (float) (fy - y0);
        float tz = (float) (fz - z0);
        float sum = 0.0f;
        for (int i = 0; i < 8; i++) {
            int cx = x0 + (i & 1);
            int cy = y0 + (i >> 1 & 1);
            int cz = z0 + (i >> 2 & 1);
            int gi = cx + N * (cy + N * cz);
            float w = ((i & 1) == 0 ? 1.0f - tx : tx) * ((i >> 1 & 1) == 0 ? 1.0f - ty : ty) * ((i >> 2 & 1) == 0 ? 1.0f - tz : tz);
            sum += w * Math.max(LR[gi], Math.max(LG[gi], LB[gi]));
        }
        return sum;
    }

    // El nivel de luz de bloques que debe usar Minecraft: el suyo o el dinámico, el mayor
    public static int boost(int vanilla, double x, double y, double z) {
        if (vanilla >= 15 || !active || current.isEmpty() || !RenderSystem.isOnRenderThread()) {
            return vanilla;
        }
        return Math.max(vanilla, Math.min(15, Math.round(levelAt(x, y, z))));
    }

    // Los datos del shader de entidades: dónde está cada uniforme en ese programa (se busca una vez) y subirlos en cada uso
    public static int[] locate(int program) {
        return new int[] { GL20.glGetUniformLocation(program, "ca_DynLight"), GL20.glGetUniformLocation(program, "ca_DLInfo"),
                GL20.glGetUniformLocation(program, "ca_DLOrigin") };
    }

    public static void uploadEntity(int[] at, boolean inLevel) {
        if (at == null || at[1] < 0) {
            return;
        }
        // (el sampler, siempre en su propia unidad aunque esté apagado: dos samplers de distinto tipo en la misma unidad no dibujan nada)
        GL20.glUniform1i(at[0], UNIT);
        if (!inLevel || !active || texture == 0 || current.isEmpty()) {
            GL20.glUniform4f(at[1], 0.0f, 1.0f, 0.0f, 0.0f);
            return;
        }
        GlHelp.bind3D(UNIT, texture);
        float color = Config.COLORED_LIGHT.get() ? Config.COLORED_LIGHT_STRENGTH.get().floatValue() : 0.0f;
        GL20.glUniform4f(at[1], 1.0f, flicker, color, 0.0f);
        GL20.glUniform4f(at[2], (float) (ox - camera.x), (float) (oy - camera.y), (float) (oz - camera.z), N);
    }

    public static void clear() {
        current = new ArrayList<>();
        placed = false;
    }

    public static String debug() {
        return String.format("luces=%d calculo=%.2fms caja=%d,%d,%d", current.size(), lastNanos / 1.0e6, ox, oy, oz);
    }

    // ---- Qué da luz ahora

    private static List<Source> gather(ClientLevel level, Vec3 cam, float partial) {
        List<Source> all = new ArrayList<>();
        boolean entities = Config.DYNAMIC_LIGHTS_ENTITIES.get();
        for (Entity e : level.entitiesForRendering()) {
            if (e.distanceToSqr(cam) > RANGE * RANGE || e.isRemoved() || e.isSpectator()) {
                continue;
            }
            Vec3 p = e.getPosition(partial);
            long id = (long) e.getId() << 3;
            if (e instanceof LivingEntity living) {
                if (living.isInvisible() && !(living instanceof AbstractClientPlayer)) {
                    continue;
                }
                held(all, living, InteractionHand.MAIN_HAND, p, partial, id);
                held(all, living, InteractionHand.OFF_HAND, p, partial, id | 1);
            } else if (e instanceof ItemEntity item) {
                float[] light = itemLight(item.getItem());
                if (light.length > 0) {
                    all.add(source(id, p.x, p.y + 0.25, p.z, light, cam));
                }
            } else if (e instanceof FallingBlockEntity falling) {
                BlockState state = falling.getBlockState();
                int emission = state.getLightEmission();
                if (emission > 0) {
                    float[] c = ColoredLight.colorOf(state);
                    all.add(source(id, p.x, p.y + 0.5, p.z, new float[] { emission, c[0], c[1], c[2] }, cam));
                }
            }
            if (!entities) {
                continue;
            }
            // Lo que piden otros mods (api.EntityLights)
            float[] asked = com.comfyghoster.comfysatmosphere.api.EntityLights.of(e);
            if (asked != null) {
                all.add(source(id | 3, p.x + asked[4], p.y + asked[5], p.z + asked[6], asked, cam));
            }
            // Mobs y cosas que brillan solas, y lo que arde
            float[] own = null;
            if (e instanceof Blaze) {
                own = new float[] { 10.0f, ORANGE[0], ORANGE[1], ORANGE[2] };
            } else if (e instanceof MagmaCube) {
                own = new float[] { 8.0f, ORANGE[0], ORANGE[1], ORANGE[2] };
            } else if (e instanceof GlowSquid) {
                own = new float[] { 6.0f, CYAN[0], CYAN[1], CYAN[2] };
            } else if (e instanceof AbstractHurtingProjectile) {
                // (bolas de fuego del ghast y del blaze, la del dragón...)
                own = new float[] { 12.0f, ORANGE[0], ORANGE[1], ORANGE[2] };
            } else if (e instanceof SpectralArrow) {
                own = new float[] { 8.0f, YELLOW[0], YELLOW[1], YELLOW[2] };
            } else if (e.displayFireAnimation()) {
                own = new float[] { 12.0f, ORANGE[0], ORANGE[1], ORANGE[2] };
            }
            if (own != null) {
                all.add(source(id | 2, p.x, p.y + e.getBbHeight() * 0.5, p.z, own, cam));
            }
        }
        // Las más cercanas a la cámara (no hacen falta más: lejos no se aprecian)
        all.sort((a, b) -> Double.compare(dist(a, cam), dist(b, cam)));
        return all.size() > MAX ? new ArrayList<>(all.subList(0, MAX)) : all;
    }

    private static double dist(Source s, Vec3 cam) {
        return cam.distanceToSqr(s.x, s.y, s.z);
    }

    private static Source source(long key, double x, double y, double z, float[] light, Vec3 cam) {
        return new Source(key, x, y, z, light[0], light[1], light[2], light[3]);
    }

    private static Source find(List<Source> list, long key) {
        for (Source s : list) {
            if (s.key == key) {
                return s;
            }
        }
        return null;
    }

    // Lo que lleva en esa mano: la llama va donde está la mano (a la altura de la cadera, algo adelantada y a su lado), o alzada delante si
    // Comfy's Animations alza la antorcha
    private static void held(List<Source> all, LivingEntity living, InteractionHand hand, Vec3 p, float partial, long key) {
        float[] light = itemLight(living.getItemInHand(hand));
        if (light.length == 0) {
            return;
        }
        boolean rightSide = (living.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
        float yaw = Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot) * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw);
        double fz = Mth.cos(yaw);
        // (mirando al sur, la derecha del cuerpo es el oeste)
        double rx = -Mth.cos(yaw);
        double rz = -Mth.sin(yaw);
        double side = rightSide ? 0.38 : -0.38;
        float h = living.getBbHeight();
        double up = h * 0.5;
        double ahead = 0.25;
        if (living instanceof AbstractClientPlayer player) {
            float raised = raised(player, hand, partial);
            up += raised * h * 0.27;
            ahead += raised * 0.3;
            side *= 1.0 - raised * 0.4;
        }
        all.add(new Source(key, p.x + fx * ahead + rx * side, p.y + up, p.z + fz * ahead + rz * side, light[0], light[1], light[2], light[3]));
    }

    private static float raised(AbstractClientPlayer player, InteractionHand hand, float partial) {
        if (!torchLooked) {
            torchLooked = true;
            try {
                torchRaised = Class.forName("com.comfyghoster.comfysanimations.client.TorchLight").getMethod("raised", AbstractClientPlayer.class,
                        float.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                torchRaised = null;
            }
            try {
                // (aparte: un Comfy's Animations anterior solo tiene la de la segunda mano)
                torchRaisedMain = Class.forName("com.comfyghoster.comfysanimations.client.TorchLight").getMethod("raisedMain",
                        AbstractClientPlayer.class, float.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                torchRaisedMain = null;
            }
        }
        java.lang.reflect.Method method = hand == InteractionHand.MAIN_HAND ? torchRaisedMain : torchRaised;
        if (method == null) {
            return 0.0f;
        }
        try {
            return (Float) method.invoke(null, player, partial);
        } catch (ReflectiveOperationException | RuntimeException e) {
            torchRaised = null;
            torchRaisedMain = null;
            return 0.0f;
        }
    }

    // { nivel, r, g, b } de un objeto, o vacío si no da luz. Un bloque que da luz (antorcha, farol, piedra luminosa...) da la suya; algunos
    // objetos que no son bloques también (cubo de lava, vara de blaze...)
    private static float[] itemLight(ItemStack stack) {
        if (stack.isEmpty()) {
            return NONE;
        }
        return ITEMS.computeIfAbsent(stack.getItem(), DynamicLights::lightOf);
    }

    private static float[] lightOf(Item item) {
        if (item instanceof BlockItem block) {
            BlockState state = block.getBlock().defaultBlockState();
            int emission = state.getLightEmission();
            if (emission <= 0) {
                return NONE;
            }
            float[] c = ColoredLight.colorOf(state);
            return new float[] { emission, c[0], c[1], c[2] };
        }
        if (item == Items.LAVA_BUCKET) {
            return light(15, ORANGE);
        }
        if (item == Items.BLAZE_ROD || item == Items.FIRE_CHARGE) {
            return light(10, ORANGE);
        }
        if (item == Items.BLAZE_POWDER || item == Items.MAGMA_CREAM) {
            return light(7, ORANGE);
        }
        if (item == Items.GLOWSTONE_DUST || item == Items.GLOW_BERRIES) {
            return light(8, YELLOW);
        }
        if (item == Items.GLOW_INK_SAC || item == Items.PRISMARINE_CRYSTALS) {
            return light(7, CYAN);
        }
        if (item == Items.NETHER_STAR || item == Items.BEACON) {
            return light(12, WHITE);
        }
        if (item == Items.SPECTRAL_ARROW) {
            return light(6, YELLOW);
        }
        return NONE;
    }

    private static float[] light(int level, float[] color) {
        return new float[] { level, color[0], color[1], color[2] };
    }

    // ---- El cálculo de la luz

    private static void markAll() {
        dx0 = 0;
        dy0 = 0;
        dz0 = 0;
        dx1 = N - 1;
        dy1 = N - 1;
        dz1 = N - 1;
    }

    private static void markAround(Source s) {
        int cx = Mth.floor(s.x) - ox;
        int cy = Mth.floor(s.y) - oy;
        int cz = Mth.floor(s.z) - oz;
        dx0 = Math.max(0, Math.min(dx0, cx - REACH));
        dy0 = Math.max(0, Math.min(dy0, cy - REACH));
        dz0 = Math.max(0, Math.min(dz0, cz - REACH));
        dx1 = Math.min(N - 1, Math.max(dx1, cx + REACH));
        dy1 = Math.min(N - 1, Math.max(dy1, cy + REACH));
        dz1 = Math.min(N - 1, Math.max(dz1, cz + REACH));
    }

    // Rehace la zona marcada: se borra y se vuelve a llenar con todas las luces que llegan a ella
    private static void rebuild(ClientLevel level) {
        for (int z = dz0; z <= dz1; z++) {
            for (int y = dy0; y <= dy1; y++) {
                int row = N * (y + N * z);
                Arrays.fill(LR, row + dx0, row + dx1 + 1, 0.0f);
                Arrays.fill(LG, row + dx0, row + dx1 + 1, 0.0f);
                Arrays.fill(LB, row + dx0, row + dx1 + 1, 0.0f);
            }
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Source s : current) {
            int cx = Mth.floor(s.x) - ox;
            int cy = Mth.floor(s.y) - oy;
            int cz = Mth.floor(s.z) - oz;
            if (cx + REACH < dx0 || cx - REACH > dx1 || cy + REACH < dy0 || cy - REACH > dy1 || cz + REACH < dz0 || cz - REACH > dz1) {
                continue;
            }
            spread(level, pos, s, cx, cy, cz);
        }
    }

    // La luz de una fuente, como la de Minecraft: desde los 8 bloques que rodean la llama (cada uno con la fuerza que le toca por su
    // distancia exacta a ella), se expande de bloque en bloque perdiendo 1 nivel por paso (más en el agua y las hojas). Se queda con el mejor
    // camino a cada bloque, así rodea las esquinas igual que la luz de verdad. Luego se suma (el máximo, por canal) a la luz de la caja
    private static void spread(ClientLevel level, BlockPos.MutableBlockPos pos, Source s, int cx, int cy, int cz) {
        Arrays.fill(LOCAL, 0.0f);
        // (la esquina de la caja local, en coordenadas de la caja grande)
        int bx = cx - REACH;
        int by = cy - REACH;
        int bz = cz - REACH;
        int head = 0;
        int tail = 0;
        int baseX = Mth.floor(s.x - 0.5);
        int baseY = Mth.floor(s.y - 0.5);
        int baseZ = Mth.floor(s.z - 0.5);
        for (int i = 0; i < 8; i++) {
            int x = baseX + (i & 1);
            int y = baseY + (i >> 1 & 1);
            int z = baseZ + (i >> 2 & 1);
            double ddx = x + 0.5 - s.x;
            double ddy = y + 0.5 - s.y;
            double ddz = z + 0.5 - s.z;
            float lv = s.level - (float) Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
            int lx = x - ox - bx;
            int ly = y - oy - by;
            int lz = z - oz - bz;
            if (lv <= 0.0f || !insideLocal(lx, ly, lz) || !insideBox(x - ox, y - oy, z - oz) || opacity(level, pos, x - ox, y - oy, z - oz) >= 15) {
                continue;
            }
            int li = lx + S * (ly + S * lz);
            if (lv > LOCAL[li]) {
                LOCAL[li] = lv;
                if (!QUEUED[li]) {
                    QUEUED[li] = true;
                    QUEUE[tail] = li;
                    tail = (tail + 1) % QUEUE.length;
                }
            }
        }
        while (head != tail) {
            int li = QUEUE[head];
            head = (head + 1) % QUEUE.length;
            QUEUED[li] = false;
            float lv = LOCAL[li];
            int lx = li % S;
            int ly = (li / S) % S;
            int lz = li / (S * S);
            for (int d = 0; d < 6; d++) {
                int nx = lx + (d == 0 ? 1 : d == 1 ? -1 : 0);
                int ny = ly + (d == 2 ? 1 : d == 3 ? -1 : 0);
                int nz = lz + (d == 4 ? 1 : d == 5 ? -1 : 0);
                if (!insideLocal(nx, ny, nz) || !insideBox(nx + bx, ny + by, nz + bz)) {
                    continue;
                }
                int o = opacity(level, pos, nx + bx, ny + by, nz + bz);
                if (o >= 15) {
                    continue;
                }
                float nl = lv - Math.max(1, o);
                int ni = nx + S * (ny + S * nz);
                if (nl > 0.0f && nl > LOCAL[ni] + 0.01f) {
                    LOCAL[ni] = nl;
                    if (!QUEUED[ni]) {
                        QUEUED[ni] = true;
                        QUEUE[tail] = ni;
                        tail = (tail + 1) % QUEUE.length;
                    }
                }
            }
        }
        // A la caja grande (solo la zona que se está rehaciendo)
        int x0 = Math.max(dx0, bx);
        int y0 = Math.max(dy0, by);
        int z0 = Math.max(dz0, bz);
        int x1 = Math.min(dx1, bx + S - 1);
        int y1 = Math.min(dy1, by + S - 1);
        int z1 = Math.min(dz1, bz + S - 1);
        for (int z = z0; z <= z1; z++) {
            for (int y = y0; y <= y1; y++) {
                int li = (x0 - bx) + S * ((y - by) + S * (z - bz));
                int gi = x0 + N * (y + N * z);
                for (int x = x0; x <= x1; x++, li++, gi++) {
                    float lv = LOCAL[li];
                    if (lv <= 0.0f) {
                        continue;
                    }
                    LR[gi] = Math.max(LR[gi], lv * s.r);
                    LG[gi] = Math.max(LG[gi], lv * s.g);
                    LB[gi] = Math.max(LB[gi], lv * s.b);
                }
            }
        }
    }

    private static boolean insideLocal(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < S && y < S && z < S;
    }

    private static boolean insideBox(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < N && y < N && z < N;
    }

    // Cuánto frena la luz ese bloque (0 aire, 1 agua u hojas, 15 opaco), mirado una vez y guardado
    private static int opacity(ClientLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        int i = x + N * (y + N * z);
        byte o = OPACITY[i];
        if (o < 0) {
            pos.set(x + ox, y + oy, z + oz);
            BlockState state = level.getBlockState(pos);
            o = (byte) Mth.clamp(state.getLightBlock(level, pos), 0, 15);
            OPACITY[i] = o;
        }
        return o;
    }

    // ---- La textura

    private static void ensureTexture() {
        if (texture != 0) {
            return;
        }
        texture = GL11.glGenTextures();
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);
        int old = GL11.glGetInteger(GL12.GL_TEXTURE_BINDING_3D);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        GlHelp.cleanUpload(() -> GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL11.GL_RGBA8, N, N, N, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE,
                (ByteBuffer) null));
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL12.GL_CLAMP_TO_EDGE);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, old);
        GL13.glActiveTexture(active);
        buffer = MemoryUtil.memAlloc(N * N * N * 4);
        placed = false;
    }

    // Sube a la tarjeta gráfica solo la zona rehecha (cada canal: nivel 0-15 → 0-255)
    private static void upload() {
        int w = dx1 - dx0 + 1;
        int h = dy1 - dy0 + 1;
        int d = dz1 - dz0 + 1;
        buffer.clear();
        for (int z = dz0; z <= dz1; z++) {
            for (int y = dy0; y <= dy1; y++) {
                int gi = dx0 + N * (y + N * z);
                for (int x = 0; x < w; x++, gi++) {
                    buffer.put(encode(LR[gi]));
                    buffer.put(encode(LG[gi]));
                    buffer.put(encode(LB[gi]));
                    buffer.put((byte) 255);
                }
            }
        }
        buffer.flip();
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);
        int old = GL11.glGetInteger(GL12.GL_TEXTURE_BINDING_3D);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        // (con el modo de lectura de píxeles limpio: otro código puede haberlo dejado cambiado)
        GlHelp.cleanUpload(() -> GL12.glTexSubImage3D(GL12.GL_TEXTURE_3D, 0, dx0, dy0, dz0, w, h, d, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer));
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, old);
        GL13.glActiveTexture(active);
    }

    private static byte encode(float level) {
        return (byte) Math.round(Mth.clamp(level / 15.0f, 0.0f, 1.0f) * 255.0f);
    }

    // ---- Lo que recibe el shader (SodiumPatch, cada vez que Sodium prepara su shader del terreno)
    public static void upload(int program) {
        int info = GlHelp.location(program, "ca_DLInfo");
        if (program == 0 || info < 0) {
            return;
        }
        GL20.glUniform1i(GlHelp.location(program, "ca_DynLight"), UNIT);
        if (!active || texture == 0 || current.isEmpty()) {
            GL20.glUniform4f(info, 0.0f, 1.0f, 0.0f, 0.0f);
            return;
        }
        GlHelp.bind3D(UNIT, texture);
        float color = Config.COLORED_LIGHT.get() ? Config.COLORED_LIGHT_STRENGTH.get().floatValue() : 0.0f;
        GL20.glUniform4f(info, 1.0f, flicker, color, 0.0f);
        GL20.glUniform4f(GlHelp.location(program, "ca_DLOrigin"), (float) (ox - camera.x), (float) (oy - camera.y),
                (float) (oz - camera.z), N);
    }
}
