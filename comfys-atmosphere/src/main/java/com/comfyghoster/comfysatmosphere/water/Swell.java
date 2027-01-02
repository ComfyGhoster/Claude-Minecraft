package com.comfyghoster.comfysatmosphere.water;

import org.joml.Quaternionf;
import org.lwjgl.opengl.GL20;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GameClock;
import com.comfyghoster.comfysatmosphere.GlHelp;
import com.mojang.blaze3d.vertex.PoseStack;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

// EL OLEAJE: las olas de agua con VOLUMEN. La superficie del mar sube y baja de verdad (casi nada en calma, más de un bloque en una tormenta), y con ella todo lo
// que flota: jugadores, animales, objetos y barcas, que además se inclinan, y la cámara.
//
// - La misma cuenta está aquí y en water_swell.glsl (la que mueve los vértices): si se cambia una, cambiar la otra.
// - El reloj es el del MUNDO: en un servidor todos ven la misma ola en el mismo sitio.
// - Subir y bajar es solo DIBUJO: para el juego, cada uno sigue a la altura del agua de Minecraft (si lo subiéramos de verdad, el juego creería que ha salido del
//   agua y le cortaría el nado). El vaivén de lado a lado sí es real (WaterCurrent.at suma drift).
// - En estilo REALISTA la superficie es lisa (y las olas de choque levantan esa misma agua); en PIXEL va en BLOQUES: cada cuadro sube entero (SwellSides)
// - Cerca de la orilla y donde cubre poco, las olas se apagan (el mapa de WaterWaves dice cuánto sitio hay)
@EventBusSubscriber(modid = ComfysAtmosphere.MODID, value = Dist.CLIENT)
public final class Swell {
    // Tres trenes de olas: de 22, 14 y 7,4 bloques de largo. K: 2π / largo; PACE: lo deprisa que pasan (radianes por segundo); TURN: cuánto se apartan del viento
    private static final double[] K = { 0.285, 0.46, 0.85 };
    private static final double[] PACE = { 0.85, 1.15, 1.7 };
    private static final double[] TURN = { 0.25, -0.5, 0.9 };
    private static final double[] SHARE = { 0.5, 0.32, 0.18 };
    // Las olas vienen en tandas: unas cuantas grandes y luego unas más bajas
    private static final double SET_K = 0.05;
    private static final double SET_PACE = 0.16;
    // El agua de Minecraft no llega arriba del bloque
    private static final double TOP = 8.0 / 9.0;
    // Hasta dónde llegan (bloques desde la cámara). EL ESTILO DEL AGUA NO CAMBIA NADA de aquí: ni tamaño, ni ritmo, ni empuje (pedido por el usuario)
    private static final double FAR = SwellSides.REACH;

    // Todo lo que hace falta para saber la altura en un sitio (lo lee también el mundo propio, que va en otro hilo)
    private record Sea(ResourceKey<Level> dimension, double clock, double ax, double az, double bx, double bz, double turned, double height, int originX, int originZ,
            int size, float[] room, double camX, double camZ, double surface, double far) {
    }

    private static volatile Sea sea;
    private static double clock = Double.NaN;
    private static long lastMillis;

    private Swell() {
    }

    static void off() {
        sea = null;
    }

    // Una vez por programa y fotograma (WaterWaves.upload). wind: 0 a 1,5
    static void upload(int program, Minecraft mc, float wind, double angleFrom, double angleTo, double turned, int originX, int originZ, int size, float[] room,
            Vec3 camera) {
        ClientLevel level = mc.level;
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        // El reloj del mundo, sin los saltitos de cuando el servidor lo corrige
        long now = GameClock.millis();
        double world = (level.getGameTime() + partial) / 20.0;
        clock += (now - lastMillis) / 1000.0;
        lastMillis = now;
        clock = Double.isNaN(clock) || Math.abs(world - clock) > 1.0 ? world : clock + (world - clock) * 0.02;
        double rough = Mth.clamp(wind - 0.2, 0.0, 1.0);
        double height = (0.05 + 0.9 * Math.pow(rough, 1.2) + 0.2 * level.getThunderLevel(partial)) * (Config.WATER_SWELL.get() ? Config.WATER_SWELL_HEIGHT.get() : 0.0);
        Sea s = new Sea(level.dimension(), clock, Math.cos(angleFrom), Math.sin(angleFrom), Math.cos(angleTo), Math.sin(angleTo), turned, height, originX, originZ, size,
                room, camera.x, camera.z, level.getSeaLevel() - 1 + TOP, FAR);
        sea = height > 0.0 ? s : null;
        phases(A, s, s.ax, s.az);
        phases(B, s, s.bx, s.bz);
        put(INFO, height, s.surface - TOP - camera.y, camera.x - originX, camera.z - originZ);
        put(MAP_AT, camera.x - originX, camera.z - originZ, 1.0 / (size * 4.0), s.far);
        put(WAVES, 0.0, wind, s.ax, s.az);
        put(WAVES_TURN, s.bx, s.bz, turned, 0.0);
        sendSwell(program);
    }

    private static final float[] A = new float[4];
    private static final float[] B = new float[4];
    private static final float[] INFO = new float[4];
    private static final float[] MAP_AT = new float[4];
    private static final float[] WAVES = new float[4];
    private static final float[] WAVES_TURN = new float[4];

    private static void put(float[] to, double a, double b, double c, double d) {
        to[0] = (float) a;
        to[1] = (float) b;
        to[2] = (float) c;
        to[3] = (float) d;
    }

    private static void send(int program, String name, float[] v) {
        GL20.glUniform4f(GlHelp.location(program, name), v[0], v[1], v[2], v[3]);
    }

    private static void sendSwell(int program) {
        send(program, "ca_SwellA", A);
        send(program, "ca_SwellB", B);
        send(program, "ca_SwellInfo", INFO);
        send(program, "ca_WaterMapAt", MAP_AT);
        ShoreWaves.sendHeights(program);
    }

    // A otro programa de dibujo (SwellSides), lo mismo que al agua en este fotograma
    static void send(int program) {
        sendSwell(program);
        send(program, "ca_Waves", WAVES);
        send(program, "ca_WavesTurn", WAVES_TURN);
        WaterWaves.sampler(program);
    }

    static boolean pixel() {
        return Config.WATER_STYLE.get() == Config.WaterStyle.PIXEL;
    }

    // ¿Hay oleaje en bloques que dibujar? (con menos de medio píxel de alto, no)
    static boolean blocks() {
        Sea s = sea;
        return s != null && s.height > 0.03 && pixel();
    }

    // (por dónde va cada tren en la esquina del mapa: el shader cuenta desde ahí, con números pequeños)
    private static void phases(float[] out, Sea s, double dx, double dz) {
        for (int i = 0; i < 4; i++) {
            out[i] = (float) Mth.positiveModulo(phase(s, i, s.originX, s.originZ, dx, dz), Math.PI * 2.0);
        }
    }

    private static double phase(Sea s, int i, double x, double z, double dx, double dz) {
        if (i == 3) {
            return (x * dx + z * dz) * SET_K - s.clock * SET_PACE;
        }
        double c = Math.cos(TURN[i]);
        double n = Math.sin(TURN[i]);
        return (x * (dx * c - dz * n) + z * (dx * n + dz * c)) * K[i] - s.clock * PACE[i];
    }

    // Cuánto sitio hay para las olas: 0 junto a la orilla, 1 en mar abierto y hondo (como lo lee el shader: mezclando los cuatro cuadros de alrededor)
    private static double room(Sea s, double x, double z) {
        double u = Mth.clamp((x - s.originX) / 4.0 - 0.5, 0.0, s.size - 1.001);
        double v = Mth.clamp((z - s.originZ) / 4.0 - 0.5, 0.0, s.size - 1.001);
        int i = (int) u;
        int j = (int) v;
        int k = j * s.size + i;
        double near = Mth.lerp(v - j, Mth.lerp(u - i, s.room[k], s.room[k + 1]), Mth.lerp(u - i, s.room[k + s.size], s.room[k + s.size + 1]));
        double far = Mth.clamp((Math.sqrt((x - s.camX) * (x - s.camX) + (z - s.camZ) * (z - s.camZ)) - s.far * 0.76) / (s.far * 0.24), 0.0, 1.0);
        return near * (1.0 - far * far * (3.0 - 2.0 * far));
    }

    private static double train(Sea s, double x, double z, double dx, double dz) {
        double h = 0.0;
        for (int i = 0; i < 3; i++) {
            double w = Math.sin(phase(s, i, x, z, dx, dz));
            // (crestas algo más altas y estrechas que los valles)
            h += SHARE[i] * (w + 0.25 * w * w - 0.125);
        }
        return h * (0.8 + 0.2 * Math.sin(phase(s, 3, x, z, dx, dz)));
    }

    private static double raw(Sea s, double x, double z) {
        double a = train(s, x, z, s.ax, s.az);
        return s.turned > 0.0 ? Mth.lerp(s.turned, a, train(s, x, z, s.bx, s.bz)) : a;
    }

    // ---- La altura de la ola ----

    // Cuántos bloques está el agua por encima (o por debajo) de su sitio
    public static double height(Level level, double x, double z) {
        Sea s = sea;
        return s == null || s.dimension != level.dimension() ? 0.0 : raw(s, x, z) * s.height * room(s, x, z);
    }

    // Lo que cuesta nadar en contra con este oleaje (0 = en calma, 1 = tormenta)
    static double roughness() {
        Sea s = sea;
        return s == null ? 0.0 : Math.min(1.0, s.height);
    }

    // El vaivén: en la cresta el agua va con la ola, y en el valle vuelve (bloques por tick)
    static Vec3 drift(Level level, double x, double z) {
        Sea s = sea;
        if (s == null || s.dimension != level.dimension()) {
            return Vec3.ZERO;
        }
        double size = s.height * room(s, x, z);
        if (size < 0.02) {
            return Vec3.ZERO;
        }
        double dx = Mth.lerp(s.turned, s.ax, s.bx);
        double dz = Mth.lerp(s.turned, s.az, s.bz);
        double speed = raw(s, x, z) * size * PACE[0] / 20.0;
        return new Vec3(dx * speed, 0.0, dz * speed);
    }

    // ---- Lo que flota ----

    // Cuánto sigue cada uno a la ola (0 = nada, 1 = del todo): el de antes y el de este tick, y cuándo se apuntó
    private static final class Float {
        float before;
        float now;
        int tick;
    }

    private static final Int2ObjectOpenHashMap<Float> FLOATS = new Int2ObjectOpenHashMap<>();
    private static ClientLevel floatsOf;
    private static int ticks;

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        ticks++;
        ClientLevel level = Minecraft.getInstance().level;
        if (level != floatsOf) {
            floatsOf = level;
            FLOATS.clear();
            sea = null;
        } else if (ticks % 100 == 0) {
            FLOATS.values().removeIf(f -> ticks - f.tick > 40);
        }
    }

    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (!entity.level().isClientSide || entity.isPassenger()) {
            return;
        }
        Sea s = sea;
        Float f = FLOATS.get(entity.getId());
        float target = s == null ? 0.0f : follows(entity, s);
        if (f == null) {
            if (target <= 0.0f) {
                return;
            }
            f = new Float();
            // (lo que aparece ya flotando no da un salto)
            f.now = entity.tickCount < 5 || entity == Minecraft.getInstance().player ? 0.0f : target;
            FLOATS.put(entity.getId(), f);
        }
        f.before = f.now;
        f.now += (target - f.now) * 0.2f;
        if (f.now < 0.002f && target <= 0.0f) {
            f.now = 0.0f;
        }
        f.tick = ticks;
    }

    private static float follows(Entity entity, Sea s) {
        if (entity.isSpectator() || entity.noPhysics || Math.abs(entity.getY() - s.surface) > 12.0) {
            return 0.0f;
        }
        BlockPos at = BlockPos.containing(entity.getX(), entity.getY() + (entity instanceof Boat ? -0.1 : 0.05), entity.getZ());
        if (!entity.level().getFluidState(at).is(FluidTags.WATER)) {
            return 0.0f;
        }
        // (cuanto más hondo, menos se nota la ola: a 6 bloques, nada)
        double deep = Mth.clamp((s.surface - entity.getY() - entity.getBbHeight()) / 6.0, 0.0, 1.0);
        return (float) ((1.0 - deep) * (1.0 - deep));
    }

    private static float follow(Entity root, float partial) {
        Float f = FLOATS.get(root.getId());
        return f == null || ticks - f.tick > 2 ? 0.0f : Mth.lerp(partial, f.before, f.now);
    }

    // Lo que sube (o baja) al dibujarlo. Quien va montado, lo de su montura
    public static double lift(Entity entity, float partial) {
        Entity root = entity.getRootVehicle();
        float follow = follow(root, partial);
        return follow <= 0.0f ? 0.0 : follow * height(root.level(), Mth.lerp(partial, root.xo, root.getX()), Mth.lerp(partial, root.zo, root.getZ()));
    }

    // Al dibujar una entidad (EntityRenderDispatcherMixin), ya en su sitio: a la altura de la ola, y las barcas, inclinadas con ella (con quien va dentro)
    public static void place(Entity entity, float partial, PoseStack pose) {
        if (sea == null || !entity.level().isClientSide) {
            return;
        }
        double lift = lift(entity, partial);
        if (lift == 0.0) {
            return;
        }
        pose.translate(0.0, lift, 0.0);
        Entity root = entity.getRootVehicle();
        if (root instanceof Boat) {
            double x = Mth.lerp(partial, root.xo, root.getX());
            double z = Mth.lerp(partial, root.zo, root.getZ());
            double px = x - Mth.lerp(partial, entity.xo, entity.getX());
            double py = Mth.lerp(partial, root.yo, root.getY()) - Mth.lerp(partial, entity.yo, entity.getY());
            double pz = z - Mth.lerp(partial, entity.zo, entity.getZ());
            float follow = follow(root, partial) * 0.85f;
            float gx = (float) slope(root.level(), x, z, 1.0, 0.0) * follow;
            float gz = (float) slope(root.level(), x, z, 0.0, 1.0) * follow;
            float length = Mth.sqrt(gx * gx + gz * gz + 1.0f);
            pose.translate(px, py, pz);
            pose.mulPose(new Quaternionf().rotationTo(0.0f, 1.0f, 0.0f, -gx / length, 1.0f / length, -gz / length));
            pose.translate(-px, -py, -pz);
        }
    }

    // La cuesta del agua en esa dirección (bloques que sube por bloque), medida a lo largo de una barca
    private static double slope(Level level, double x, double z, double dx, double dz) {
        return (height(level, x + dx * 0.8, z + dz * 0.8) - height(level, x - dx * 0.8, z - dz * 0.8)) / 1.6;
    }

    // ---- La cámara ----

    // Hay mar en esa columna
    private static boolean wet(Level level, Sea s, double x, double z) {
        return level.getFluidState(BlockPos.containing(x, s.surface - 0.5, z)).is(FluidTags.WATER);
    }

    // La cámara sube con quien mira. Y si estaba fuera del agua, no se la traga la ola de al lado (CameraMixin)
    public static Vec3 camera(Vec3 pos, Entity entity, float partial) {
        Sea s = sea;
        if (s == null || entity.level().dimension() != s.dimension) {
            return pos;
        }
        double y = pos.y + lift(entity, partial);
        double above = pos.y - s.surface;
        if (above > 0.0 && above < 4.0 && wet(entity.level(), s, pos.x, pos.z)) {
            y = Math.max(y, s.surface + height(entity.level(), pos.x, pos.z) + Math.min(0.25, above));
        }
        return y == pos.y ? pos : new Vec3(pos.x, y, pos.z);
    }

    // Si la cámara está bajo el agua, contando la ola
    public static FogType fluid(Camera camera, FogType known) {
        Sea s = sea;
        Minecraft mc = Minecraft.getInstance();
        Vec3 pos = camera.getPosition();
        if (s == null || mc.level == null || known != FogType.WATER && known != FogType.NONE || Math.abs(pos.y - s.surface) > 4.0 || !wet(mc.level, s, pos.x, pos.z)) {
            return known;
        }
        double h = height(mc.level, pos.x, pos.z);
        return Math.abs(h) < 0.01 ? known : pos.y < s.surface + h ? FogType.WATER : FogType.NONE;
    }

    // La vista se inclina con la ola, despacio y solo un poco (en barca, más)
    @SubscribeEvent
    static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Entity entity = event.getCamera().getEntity();
        if (sea == null || entity == null) {
            return;
        }
        Entity root = entity.getRootVehicle();
        float partial = (float) event.getPartialTick();
        float follow = follow(root, partial);
        if (follow <= 0.0f) {
            return;
        }
        double k = follow * (root instanceof Boat ? 0.45 : 0.25) * (event.getCamera().isDetached() ? 0.35 : 1.0);
        double x = Mth.lerp(partial, root.xo, root.getX());
        double z = Mth.lerp(partial, root.zo, root.getZ());
        float yaw = event.getYaw() * Mth.DEG_TO_RAD;
        double ahead = slope(root.level(), x, z, -Mth.sin(yaw), Mth.cos(yaw));
        double right = slope(root.level(), x, z, -Mth.cos(yaw), -Mth.sin(yaw));
        event.setPitch(event.getPitch() - (float) (Math.toDegrees(Math.atan(ahead)) * k));
        event.setRoll(event.getRoll() - (float) (Math.toDegrees(Math.atan(right)) * k));
    }
}
