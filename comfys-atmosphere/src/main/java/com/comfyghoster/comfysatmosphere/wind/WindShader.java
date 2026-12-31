package com.comfyghoster.comfysatmosphere.wind;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryUtil;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GlHelp;
import com.comfyghoster.comfysatmosphere.IrisCompat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.AzaleaBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CaveVinesBlock;
import net.minecraft.world.level.block.CaveVinesPlantBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.KelpPlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

// LAS PLANTAS QUE SE MECEN, en el shader del terreno de Sodium (wind_vertex.glsl). Dos piezas:
//
// 1) LA MÁSCARA: el shader tiene que saber qué vértices son de una planta. Sodium no pasa el bloque al shader, pero sí la coordenada de
//    textura en el atlas de los bloques. Así que se hace una textura pequeña (una celda por cada 4 píxeles del atlas) que dice, para cada
//    trozo del atlas, si es de una planta y de qué tipo:
//      1 = planta anclada abajo (hierba, flores, cultivos, retoños, helechos, la mitad de abajo de las plantas dobles): se mueve lo de arriba
//      2 = la mitad de ARRIBA de una planta doble: se mueve entera (abajo lo mismo que el tope de la mitad de abajo, arriba el doble)
//      3 = hojas de árbol: un temblor leve de todos sus vértices
//      4 = lianas, cañas y algas: temblor como las hojas (son columnas apiladas: si se anclaran abajo se verían rotas)
//    Los sprites se sacan de los modelos de cada bloque. Para saber si un vértice es el de arriba o el de abajo de la textura se usa el
//    "bias" que Sodium guarda en cada vértice (hacia el centro del sprite): positivo en v = vértice de arriba.
//
// 2) LOS QUE EMPUJAN: hasta 16 entidades cerca de la cámara (jugadores, mobs, objetos tirados) y su RASTRO: al irse, cada punto por el que
//    pasaron sigue un rato y el shader hace que la planta vuelva con un REBOTE (muelle subamortiguado: se pasa al otro lado y oscila 2-3
//    veces, ~1 s en total)
public final class WindShader {
    // (una unidad de textura propia, lejos de las que usan Sodium, otros mods (Shine usa la 8 y la 11 para su máscara de brillo) y el resto de Atmosphere: 5, 6, 7)
    private static final int UNIT = 4;
    private static final int PUSHERS = 16;
    // Cuánto dura el rastro de una entidad (s) y cada cuánto deja un punto (s)
    private static final float TRAIL_LIFE = 1.2f;
    private static final float TRAIL_STEP = 0.12f;

    private static int maskTexture;
    private static int atlasWidth = 1;
    private static int atlasHeight = 1;
    private static boolean dirty = true;
    private static boolean warnedSway;
    public static int plantSprites;
    // Solo pruebas: todo se mueve como planta
    public static boolean debugAll;
    public static int uploads;
    public static int skipped;

    // Un punto que empuja: posición en el mundo, radio, fuerza, y hace cuánto se fue (0 = sigue ahí)
    private record Push(double x, double y, double z, float radius, float strength, float age) {
    }

    private static final class Trail {
        double lx;
        double ly;
        double lz;
        float sinceStep;
        final List<float[]> points = new ArrayList<>(); // {x, y, z, radius, strength, age}
    }

    private static final Map<Integer, Trail> TRAILS = new HashMap<>();
    private static final List<Push> ACTIVE = new ArrayList<>();

    // Empujadores que mandan OTROS mods (p. ej. la mano de Comfy's Animations al apartar la hierba de la cara): clave -> {x, y, z, radio,
    // fuerza, ticks sin renovar}. Si no se renuevan, se sueltan y la planta vuelve con el mismo rebote que tras pasar una entidad
    private static final Map<Long, double[]> EXTERNAL = new HashMap<>();
    private static final List<float[]> EXTERNAL_GONE = new ArrayList<>(); // {x, y, z, radio, fuerza, edad}

    private WindShader() {
    }

    // PARA OTROS MODS (por reflexión, nombre estable): un punto que aparta las plantas desde donde está, este tick. Hay que llamarlo
    // cada tick mientras empuje (clave: la que quiera el mod, una por empujador)
    public static void addPusher(long key, double x, double y, double z, float radius, float strength) {
        double[] p = EXTERNAL.computeIfAbsent(key, k -> new double[6]);
        p[0] = x;
        p[1] = y;
        p[2] = z;
        p[3] = Mth.clamp(radius, 0.1f, 3.0f);
        p[4] = Mth.clamp(strength, 0.0f, 2.0f);
        p[5] = 0.0;
    }

    // Al recargar los modelos (paquetes de recursos, F3+T) hay que rehacer la máscara
    public static void markDirty() {
        dirty = true;
    }

    public static void clear() {
        TRAILS.clear();
        ACTIVE.clear();
        EXTERNAL.clear();
        EXTERNAL_GONE.clear();
    }

    private static boolean swayOn() {
        return Config.WIND_SWAY.get() && !IrisCompat.shaderPackInUse();
    }

    // Una vez por tick (hilo de dibujo): la máscara si hace falta y los que empujan
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (!warnedSway && net.neoforged.fml.ModList.get().isLoaded("sway")) {
            warnedSway = true;
            ComfysAtmosphere.LOGGER.warn("Comfy's Atmosphere: the Sway mod is loaded. Atmosphere already moves plants with the wind and "
                    + "when touched; if they move twice, remove Sway or turn off windSway");
        }
        if (dirty && swayOn()) {
            dirty = false;
            try {
                buildMask(mc);
            } catch (RuntimeException e) {
                ComfysAtmosphere.LOGGER.error("Comfy's Atmosphere: could not build the plant mask", e);
            }
        }
        updatePushers(mc);
    }

    // ---- La máscara ----

    private static int kindOf(Block block) {
        if (block instanceof LeavesBlock || block.defaultBlockState().is(BlockTags.LEAVES)) {
            return 3;
        }
        if (block instanceof VineBlock || block instanceof SugarCaneBlock || block instanceof KelpBlock || block instanceof KelpPlantBlock
                || block instanceof CaveVinesBlock || block instanceof CaveVinesPlantBlock || block instanceof GrowingPlantBlock) {
            return 4;
        }
        if (block instanceof WaterlilyBlock || block instanceof AzaleaBlock) {
            return 0;
        }
        if (block instanceof BushBlock) {
            return 1;
        }
        return 0;
    }

    private static void buildMask(Minecraft mc) {
        int atlasId = mc.getTextureManager().getTexture(InventoryMenu.BLOCK_ATLAS).getId();
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlasId);
        atlasWidth = Math.max(1, GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH));
        atlasHeight = Math.max(1, GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT));
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        int cell = atlasWidth > 8192 || atlasHeight > 8192 ? 8 : 4;
        int w = Math.max(1, atlasWidth / cell);
        int h = Math.max(1, atlasHeight / cell);
        byte[] mask = new byte[w * h];

        BlockModelShaper shaper = mc.getBlockRenderer().getBlockModelShaper();
        RandomSource random = RandomSource.create(42L);
        Direction[] sides = { null, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN };
        // 1) Se apuntan los sprites de las plantas con su tipo, y aparte los que usa CUALQUIER bloque que no es planta (troncos, tablones,
        //    piedra...): un sprite que usa un bloque sólido NO se mueve nunca, aunque alguna planta lo use también (antes, un arbusto de
        //    Comfy's Vegetation con la textura de tronco hacía que todos los troncos se mecieran)
        java.util.Map<TextureAtlasSprite, Integer> plantKinds = new java.util.HashMap<>();
        java.util.Set<TextureAtlasSprite> solid = new java.util.HashSet<>();
        int sprites = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            int kind = kindOf(block);
            if (kind == 0) {
                // (solo los bloques que tapan la vista: troncos, tablones, piedra... Una maceta con una flor no cuenta)
                if (block.defaultBlockState().canOcclude()) {
                    collectSolid(shaper, block, sides, random, solid);
                }
                continue;
            }
            BakedModel last = null;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                BakedModel model = shaper.getBlockModel(state);
                if (model == last) {
                    continue;
                }
                last = model;
                int k = kind;
                if (block instanceof DoublePlantBlock && state.hasProperty(DoublePlantBlock.HALF)
                        && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) {
                    k = 2;
                }
                for (Direction side : sides) {
                    random.setSeed(42L);
                    List<BakedQuad> quads;
                    try {
                        quads = model.getQuads(state, side, random);
                    } catch (RuntimeException e) {
                        continue;
                    }
                    for (BakedQuad quad : quads) {
                        int qk = quadKind(quad, k);
                        if (qk > 0) {
                            plantKinds.merge(quad.getSprite(), qk, Math::min);
                        }
                    }
                }
            }
        }
        // 2) Se marcan solo los sprites de planta que ningún bloque sólido usa y que no son de madera
        for (java.util.Map.Entry<TextureAtlasSprite, Integer> e : plantKinds.entrySet()) {
            if (solid.contains(e.getKey()) || woody(e.getKey())) {
                continue;
            }
            if (mark(mask, w, h, cell, e.getKey(), e.getValue())) {
                sprites++;
            }
        }
        plantSprites = sprites;

        if (maskTexture == 0) {
            maskTexture = com.mojang.blaze3d.platform.TextureUtil.generateTextureId();
        }
        // RGBA de 8 bits (el valor en los cuatro canales): algunas gráficas AMD leen mal las texturas de un canal (R8) en el vertex shader
        ByteBuffer buffer = MemoryUtil.memAlloc(mask.length * 4);
        for (byte b : mask) {
            buffer.put(b).put(b).put(b).put((byte) 255);
        }
        buffer.flip();
        previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        // (enlaces directos con GL: la caché de GlStateManager puede creer que ya está enlazada y saltarse el cambio, y entonces se
        // escribiría en OTRA textura)
        // (si otro mod dejó un búfer de píxeles enlazado, la subida leería de él y no de nuestros datos: se quita mientras)
        int unpack = GL11.glGetInteger(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
        org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, maskTexture);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER, unpack);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        MemoryUtil.memFree(buffer);
        ComfysAtmosphere.LOGGER.debug("Comfy's Atmosphere: plant mask {}x{} (atlas {}x{}), {} plant faces", w, h, atlasWidth,
                atlasHeight, sprites);
    }

    // Los sprites de un bloque que no es planta (todas sus formas): esos nunca se mueven
    private static void collectSolid(BlockModelShaper shaper, Block block, Direction[] sides, RandomSource random,
            java.util.Set<TextureAtlasSprite> solid) {
        BakedModel last = null;
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            BakedModel model = shaper.getBlockModel(state);
            if (model == last) {
                continue;
            }
            last = model;
            for (Direction side : sides) {
                random.setSeed(42L);
                try {
                    for (BakedQuad quad : model.getQuads(state, side, random)) {
                        solid.add(quad.getSprite());
                    }
                } catch (RuntimeException e) {
                    // (algún modelo raro de otro mod: se ignora)
                }
            }
        }
    }

    // Texturas de madera: troncos, tallos, tablones, palos, ramas. Nunca se mecen
    private static boolean woody(TextureAtlasSprite sprite) {
        String n = sprite.contents().name().getPath();
        return n.contains("log") || n.contains("wood") || n.contains("stem") || n.contains("planks") || n.contains("stick")
                || n.contains("branch") || n.contains("trunk") || n.contains("bark") || n.contains("stripped") || n.contains("hyphae");
    }

    // El tipo de una cara de un arbusto (tipo 1): las hojas solo tiemblan; las caras verticales se mecen; el resto, nada
    private static int quadKind(BakedQuad quad, int kind) {
        if (kind != 1 && kind != 2) {
            return kind;
        }
        String n = quad.getSprite().contents().name().getPath();
        // Hojas dentro de un arbusto o arbolito: solo tiemblan como las hojas de los árboles (no se tumban enteras)
        if (n.contains("leaf") || n.contains("leaves") || n.contains("foliage")) {
            return 3;
        }
        // Caras verticales (en cruz como la hierba, o en "#" como los cultivos): se mecen; las horizontales (tapas, nenúfares, pétalos
        // planos) no
        return quad.getDirection().getAxis() != Direction.Axis.Y ? kind : 0;
    }

    // Marca las celdas del sprite con su tipo (si ya había otro tipo, se queda el menor: lo más prudente)
    private static boolean mark(byte[] mask, int w, int h, int cell, TextureAtlasSprite sprite, int kind) {
        int x0 = sprite.getX() / cell;
        int y0 = sprite.getY() / cell;
        int x1 = Math.min(w, (sprite.getX() + sprite.contents().width() + cell - 1) / cell);
        int y1 = Math.min(h, (sprite.getY() + sprite.contents().height() + cell - 1) / cell);
        byte value = (byte) Math.round(kind * 255.0f / 4.0f);
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                int i = y * w + x;
                int old = mask[i] & 0xFF;
                if (old == 0 || (value & 0xFF) < old) {
                    mask[i] = value;
                }
            }
        }
        return true;
    }

    // ---- Los que empujan ----

    private static void updatePushers(Minecraft mc) {
        ACTIVE.clear();
        if (!swayOn() || !Config.PLANT_INTERACTION.get()) {
            TRAILS.clear();
            EXTERNAL.clear();
            EXTERNAL_GONE.clear();
            return;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        // Los de otros mods van PRIMERO (son pocos y cercanos: la mano del jugador). Los que no se renovaron (más de 2 ticks) se sueltan
        EXTERNAL.values().removeIf(p -> {
            if (++p[5] > 2.0) {
                EXTERNAL_GONE.add(new float[] { (float) p[0], (float) p[1], (float) p[2], (float) p[3], (float) p[4], 0.0f });
                return true;
            }
            return false;
        });
        for (double[] p : EXTERNAL.values()) {
            if (ACTIVE.size() < PUSHERS / 4) {
                ACTIVE.add(new Push(p[0], p[1], p[2], (float) p[3], (float) p[4], 0.0f));
            }
        }
        List<Entity> near = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if ((e instanceof LivingEntity || e instanceof ItemEntity) && !e.isSpectator() && e.distanceToSqr(cam) < 32 * 32) {
                near.add(e);
            }
        }
        near.sort(Comparator.comparingDouble(e -> e.distanceToSqr(cam)));
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        float dt = 0.05f;
        for (int n = 0; n < near.size() && n < 24; n++) {
            Entity e = near.get(n);
            seen.add(e.getId());
            Trail trail = TRAILS.computeIfAbsent(e.getId(), k -> {
                Trail t = new Trail();
                t.lx = e.getX();
                t.ly = e.getY();
                t.lz = e.getZ();
                return t;
            });
            Vec3 v = e.getDeltaMovement();
            float speed = (float) Math.sqrt(v.x * v.x + v.z * v.z);
            float radius = e.getBbWidth() * 0.5f + 0.55f;
            // Más fuerte al correr o al caer encima
            float strength = Mth.clamp(0.55f + speed * 2.5f + (float) Math.max(0.0, -v.y) * 1.5f, 0.55f, 1.4f);
            if (e instanceof ItemEntity) {
                radius = 0.45f;
                strength = 0.4f;
            }
            ACTIVE.add(new Push(e.getX(), e.getY(), e.getZ(), radius, strength, 0.0f));
            // El rastro: un punto cada poco mientras se mueve; cada punto envejece y hace rebotar la planta al irse
            trail.sinceStep += dt;
            double moved = (e.getX() - trail.lx) * (e.getX() - trail.lx) + (e.getZ() - trail.lz) * (e.getZ() - trail.lz);
            if (trail.sinceStep >= TRAIL_STEP && moved > 0.04) {
                trail.points.add(new float[] { (float) trail.lx, (float) trail.ly, (float) trail.lz, radius, strength, 0.0f });
                trail.lx = e.getX();
                trail.ly = e.getY();
                trail.lz = e.getZ();
                trail.sinceStep = 0.0f;
            }
        }
        // Los rastros envejecen (también los de quien ya no está cerca)
        List<Push> trailPushes = new ArrayList<>();
        EXTERNAL_GONE.removeIf(p -> (p[5] += dt) > TRAIL_LIFE);
        for (float[] p : EXTERNAL_GONE) {
            trailPushes.add(new Push(p[0], p[1], p[2], p[3], p[4], p[5]));
        }
        Iterator<Map.Entry<Integer, Trail>> it = TRAILS.entrySet().iterator();
        while (it.hasNext()) {
            Trail trail = it.next().getValue();
            trail.points.removeIf(p -> (p[5] += dt) > TRAIL_LIFE);
            for (float[] p : trail.points) {
                trailPushes.add(new Push(p[0], p[1], p[2], p[3], p[4], p[5]));
            }
            if (trail.points.isEmpty() && trail.sinceStep > 5.0f) {
                it.remove();
            }
        }
        // Se quedan los más cercanos a la cámara: hasta la mitad de huecos para los que están, el resto para rastros recientes
        List<Push> current = new ArrayList<>(ACTIVE);
        ACTIVE.clear();
        for (int i = 0; i < current.size() && ACTIVE.size() < PUSHERS / 2; i++) {
            ACTIVE.add(current.get(i));
        }
        trailPushes.sort(Comparator.comparingDouble(p -> (p.x - cam.x) * (p.x - cam.x) + (p.z - cam.z) * (p.z - cam.z) + p.age * 40.0));
        for (int i = 0; i < trailPushes.size() && ACTIVE.size() < PUSHERS; i++) {
            ACTIVE.add(trailPushes.get(i));
        }
        TRAILS.keySet().removeIf(id -> !seen.contains(id) && TRAILS.get(id).points.isEmpty());
    }

    // ---- Los uniforms (lo llama SodiumPatch.applyUniforms cada vez que Sodium prepara su shader del terreno) ----

    // (los mismos arrays en cada pasada, en vez de crear dos nuevos)
    private static final float[] PUSH_POS = new float[PUSHERS * 4];
    private static final float[] PUSH_FORCE = new float[PUSHERS * 4];

    public static void upload(int program) {
        int wind = GlHelp.location(program, "ca_Wind");
        if (program == 0 || wind < 0) {
            return;
        }
        GL20.glUniform1i(GlHelp.location(program, "ca_WindMask"), UNIT);
        int camLoc = GlHelp.location(program, "ca_WindCam");
        Minecraft mc = Minecraft.getInstance();
        if (!swayOn() || mc.level == null || maskTexture == 0) {
            skipped++;
            GL20.glUniform4f(camLoc, 0.0f, 0.0f, 0.0f, 0.0f);
            return;
        }
        uploads++;
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 dir = Wind.direction(mc.level, partial);
        float strength = Wind.baseStrength(mc.level, partial);
        float time = (float) Wind.seconds(mc.level, partial);
        GL20.glUniform4f(wind, (float) dir.x, (float) dir.z, strength, time % 3600.0f);
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        GL20.glUniform4f(camLoc, (float) Mth.positiveModulo(cam.x, 4096.0), (float) cam.y, (float) Mth.positiveModulo(cam.z, 4096.0),
                Config.WIND_SWAY_STRENGTH.get().floatValue());
        GL20.glUniform4f(GlHelp.location(program, "ca_WindAtlas"), 0.0f, 0.0f, 1.0f / atlasWidth, 1.0f / atlasHeight);

        int count = Math.min(PUSHERS, ACTIVE.size());
        float[] pos = PUSH_POS;
        float[] force = PUSH_FORCE;
        java.util.Arrays.fill(pos, 0.0f);
        java.util.Arrays.fill(force, 0.0f);
        for (int i = 0; i < count; i++) {
            Push p = ACTIVE.get(i);
            pos[i * 4] = (float) (p.x - cam.x);
            pos[i * 4 + 1] = (float) (p.y - cam.y);
            pos[i * 4 + 2] = (float) (p.z - cam.z);
            pos[i * 4 + 3] = p.radius;
            force[i * 4] = p.strength;
            force[i * 4 + 1] = p.age;
        }
        int posLoc = GlHelp.location(program, "ca_Push");
        int forceLoc = GlHelp.location(program, "ca_PushF");
        if (posLoc >= 0) {
            GL20.glUniform4fv(posLoc, pos);
        }
        if (forceLoc >= 0) {
            GL20.glUniform4fv(forceLoc, force);
        }
        GL20.glUniform4f(GlHelp.location(program, "ca_PushInfo"), count, Config.PLANT_INTERACTION.get() ? 1.0f : 0.0f, debugAll ? 1.0f : 0.0f, 0.0f);

        GlHelp.bind2D(UNIT, maskTexture);
    }
}
