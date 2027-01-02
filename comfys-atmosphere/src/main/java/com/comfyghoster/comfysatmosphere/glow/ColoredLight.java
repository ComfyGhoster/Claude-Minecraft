package com.comfyghoster.comfysatmosphere.glow;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL20;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GlHelp;
import com.comfyghoster.comfysatmosphere.IrisCompat;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

// LUZ DE COLORES: la luz de las antorchas y demás bloques ya no es siempre la misma luz anaranjada de Minecraft, sino del color de lo que
// la da: antorcha naranja, antorcha de almas azul, antorcha de redstone roja, farol del mar cian, piedra luminosa amarilla...
// Cómo: cada poco se buscan las fuentes de luz más cercanas a la cámara (hasta 32) con su color, y el shader del terreno tiñe la LUZ DE
// BLOQUES de cada píxel con la mezcla de los colores de las fuentes que tiene cerca (las más cercanas pesan más). Como solo se tiñe la luz
// que Minecraft ya calculó, detrás de una pared sigue oscuro (no se cuela el color)
public final class ColoredLight {
    public static final int MAX = 32;
    private static final double RANGE = 24.0;
    private static final Map<String, float[]> COLORS = new HashMap<>();

    static {
        color(1.0f, 0.49f, 0.06f, "torch", "wall_torch", "campfire", "fire", "lantern", "jack_o_lantern", "candle", "furnace", "blast_furnace",
                "smoker");
        color(0.3f, 0.75f, 1.0f, "soul_torch", "soul_wall_torch", "soul_lantern", "soul_campfire", "soul_fire");
        color(1.0f, 0.12f, 0.08f, "redstone_torch", "redstone_wall_torch", "redstone_ore", "deepslate_redstone_ore");
        color(1.0f, 0.78f, 0.42f, "redstone_lamp", "copper_bulb", "exposed_copper_bulb", "weathered_copper_bulb", "oxidized_copper_bulb");
        color(0.5f, 0.92f, 1.0f, "sea_lantern", "conduit", "beacon", "sea_pickle");
        color(1.0f, 0.84f, 0.5f, "glowstone", "ochre_froglight");
        color(1.0f, 0.5f, 0.25f, "shroomlight");
        color(0.5f, 1.0f, 0.55f, "verdant_froglight");
        color(1.0f, 0.6f, 1.0f, "pearlescent_froglight");
        color(0.95f, 0.92f, 1.0f, "end_rod");
        color(1.0f, 0.38f, 0.08f, "lava", "magma_block");
        color(0.6f, 0.2f, 1.0f, "crying_obsidian", "respawn_anchor", "nether_portal", "amethyst_cluster", "large_amethyst_bud");
        color(0.35f, 0.9f, 0.85f, "sculk_sensor", "calibrated_sculk_sensor", "sculk_catalyst", "glow_lichen");
        color(1.0f, 0.75f, 0.35f, "cave_vines", "cave_vines_plant");
        color(0.35f, 0.95f, 0.7f, "ender_chest");
        color(1.0f, 0.55f, 0.15f, "trial_spawner", "vault");
        color(0.25f, 0.55f, 0.75f, "end_portal", "end_gateway");
    }

    private static void color(float r, float g, float b, String... ids) {
        for (String id : ids) {
            COLORS.put("minecraft:" + id, new float[] { r, g, b });
        }
    }

    private record Source(double x, double y, double z, float radius, float r, float g, float b, double dist) {
    }

    private static final List<Source> NEAR = new ArrayList<>();
    private static long builtAt;
    private static long builtVersion = -1;
    private static Vec3 builtCam = Vec3.ZERO;

    private ColoredLight() {
    }

    // El color de lo que da luz: de la tabla; si no está, por su nombre (soul, redstone...) o por el color de su bloque en el mapa
    static float[] colorOf(BlockState state) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        float[] known = COLORS.get(id);
        if (known != null) {
            return known;
        }
        String path = id.substring(id.indexOf(':') + 1);
        // LAS TEÑIDAS (velas de colores, y los faroles, lámparas y antorchas de color de otros mods: red_candle, blue_lantern...): su tinte
        if (path.contains("candle") || path.contains("lantern") || path.contains("lamp") || path.contains("torch") || path.contains("light")) {
            float[] dyed = dyeOf(path);
            if (dyed != null) {
                return dyed;
            }
        }
        if (path.contains("soul")) {
            return COLORS.get("minecraft:soul_torch");
        }
        if (path.contains("redstone") || path.contains("ruby")) {
            return COLORS.get("minecraft:redstone_torch");
        }
        if (path.endsWith("torch") || path.contains("lantern") || path.contains("campfire") || path.contains("candle")) {
            return COLORS.get("minecraft:torch");
        }
        int rgb = state.getMapColor(Minecraft.getInstance().level, BlockPos.ZERO).col;
        float r = (rgb >> 16 & 255) / 255.0f;
        float g = (rgb >> 8 & 255) / 255.0f;
        float b = (rgb & 255) / 255.0f;
        float max = Math.max(0.05f, Math.max(r, Math.max(g, b)));
        // (la mitad de su color y la mitad de la luz cálida normal: así un bloque raro no tiñe de golpe)
        return new float[] { 0.5f * r / max + 0.5f, 0.5f * g / max + 0.25f, 0.5f * b / max + 0.03f };
    }

    // Los 16 tintes, ya como luz: su color bien vivo con algo de la luz cálida de la llama. Se recuerdan (se pregunta a menudo)
    private static final Map<String, float[]> DYED = new HashMap<>();

    private static float[] dyeOf(String path) {
        if (DYED.containsKey(path)) {
            return DYED.get(path);
        }
        float[] found = null;
        int longest = 0;
        for (net.minecraft.world.item.DyeColor dye : net.minecraft.world.item.DyeColor.values()) {
            String name = dye.getName();
            // (la más larga: "light_blue" antes que "blue")
            if (name.length() > longest && (path.startsWith(name + "_") || path.contains("_" + name + "_") || path.endsWith("_" + name))) {
                int rgb = dye.getTextureDiffuseColor();
                float r = (rgb >> 16 & 255) / 255.0f;
                float g = (rgb >> 8 & 255) / 255.0f;
                float b = (rgb & 255) / 255.0f;
                float max = Math.max(0.05f, Math.max(r, Math.max(g, b)));
                found = new float[] { 0.85f * r / max + 0.15f, 0.85f * g / max + 0.08f, 0.85f * b / max + 0.02f };
                longest = name.length();
            }
        }
        DYED.put(path, found);
        return found;
    }

    private static void rebuild(Vec3 cam) {
        NEAR.clear();
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        List<Source> all = new ArrayList<>();
        GlowTracker.forEachNear(cam.x, cam.y, cam.z, RANGE, pos -> {
            BlockPos p = BlockPos.of(pos);
            BlockState state = level.getBlockState(p);
            int emission = state.getLightEmission(level, p);
            if (emission < 5) {
                return;
            }
            double x = p.getX() + 0.5;
            double y = p.getY() + 0.5;
            double z = p.getZ() + 0.5;
            double d = cam.distanceToSqr(x, y, z);
            if (d > RANGE * RANGE) {
                return;
            }
            float[] c = colorOf(state);
            all.add(new Source(x, y, z, emission + 0.5f, c[0], c[1], c[2], d));
        });
        all.sort((a, b) -> Double.compare(a.dist, b.dist));
        for (int i = 0; i < all.size() && i < MAX; i++) {
            NEAR.add(all.get(i));
        }
    }

    // (los mismos arrays en cada pasada, en vez de crear dos nuevos)
    private static final float[] POSITIONS = new float[MAX * 4];
    private static final float[] TINTS = new float[MAX * 4];

    // Lo llama SodiumPatch cada vez que Sodium prepara su shader del terreno
    public static void upload(int program) {
        int info = GlHelp.location(program, "ca_CLight");
        if (program == 0 || info < 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!Config.COLORED_LIGHT.get() || IrisCompat.shaderPackInUse() || mc.level == null) {
            GL20.glUniform4f(info, 0.0f, 0.0f, skip(), 0.0f);
            return;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        long now = System.currentTimeMillis();
        if (GlowTracker.version != builtVersion || now - builtAt > 500L || cam.distanceToSqr(builtCam) > 4.0) {
            rebuild(cam);
            builtAt = now;
            builtVersion = GlowTracker.version;
            builtCam = cam;
        }
        int pos = GlHelp.location(program, "ca_CLPos");
        int col = GlHelp.location(program, "ca_CLCol");
        float[] p = POSITIONS;
        float[] c = TINTS;
        java.util.Arrays.fill(p, 0.0f);
        java.util.Arrays.fill(c, 0.0f);
        for (int i = 0; i < NEAR.size(); i++) {
            Source s = NEAR.get(i);
            p[i * 4] = (float) (s.x - cam.x);
            p[i * 4 + 1] = (float) (s.y - cam.y);
            p[i * 4 + 2] = (float) (s.z - cam.z);
            p[i * 4 + 3] = s.radius;
            c[i * 4] = s.r;
            c[i * 4 + 1] = s.g;
            c[i * 4 + 2] = s.b;
        }
        if (pos >= 0) {
            GL20.glUniform4fv(pos, p);
        }
        if (col >= 0) {
            GL20.glUniform4fv(col, c);
        }
        GL20.glUniform4f(info, Config.COLORED_LIGHT_STRENGTH.get().floatValue(), NEAR.size(), skip(), 0.0f);
    }

    // (z: 1 = el terreno se salta lo que no cambia nada, ver Culling)
    private static float skip() {
        return com.comfyghoster.comfysatmosphere.Culling.on() ? 1.0f : 0.0f;
    }
}
