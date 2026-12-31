package com.comfyghoster.comfysspawn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

// LA ZONA DE INICIO: construye la cúpula la primera vez que arranca un mundo NUEVO, y lleva al jugador dentro al entrar por primera
// vez (y al reaparecer si no tiene cama). Todo se hace por código, bloque a bloque, con un poco de "ruido" para que parezca natural.
//
// Medidas (en bloques, contadas desde el centro del suelo de la cúpula):
//   - interior: una media elipse de radio R a lo ancho y H de alto
//   - la pared: unos 3 bloques de grosor (con bultos)
//   - la puerta: hacia el SUR (+Z), en mitad de la pared, al final de un pasillo corto con su pórtico
public final class SpawnZone {
    private static final int R = 11;
    private static final int H = 10;
    private static final double SHELL = 3.2;
    // Dónde va el núcleo de la puerta (a lo largo del eje Z, desde el centro)
    private static final int DOOR_Z = R + 1;
    private static final String ARRIVED_TAG = "comfysspawn_llego";

    private SpawnZone() {
    }

    // ---------------------------------------------------------------- eventos

    // Al arrancar el servidor (también el "servidor integrado" de un mundo de un jugador). En un mundo recién creado el reloj del
    // mundo aún está a 0: solo entonces se construye
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        ServerLevel level = event.getServer().overworld();
        SpawnZoneData data = SpawnZoneData.of(level);
        if (data.checked) {
            return;
        }
        data.checked = true;
        data.setDirty();
        if (level.getGameTime() > 20 || !Config.GENERATE_SPAWN_ZONE.get()) {
            return;
        }
        try {
            build(level, data);
        } catch (Exception e) {
            ComfysSpawn.LOGGER.error("Comfy's Spawn: no se pudo construir la zona de inicio", e);
        }
    }

    // La primera vez que un jugador entra en el mundo, aparece dentro de la cúpula mirando a la puerta
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.getPersistentData().getBoolean(ARRIVED_TAG)) {
            player.getPersistentData().putBoolean(ARRIVED_TAG, true);
            sendInside(player);
        }
    }

    // Si muere y no tiene cama ni nexo de reaparición, vuelve a la cúpula (si no, el juego lo pondría ENCIMA de ella)
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered() && event.getEntity() instanceof ServerPlayer player && player.getRespawnPosition() == null
                && player.level().dimension() == Level.OVERWORLD) {
            sendInside(player);
        }
    }

    private static void sendInside(ServerPlayer player) {
        ServerLevel level = player.server.overworld();
        SpawnZoneData data = SpawnZoneData.of(level);
        if (data.built) {
            BlockPos s = data.spawn;
            player.teleportTo(level, s.getX() + 0.5, s.getY(), s.getZ() + 0.5, data.yaw, 0.0f);
        }
    }

    // ---------------------------------------------------------------- construcción

    private static void build(ServerLevel level, SpawnZoneData data) {
        long t0 = System.currentTimeMillis();
        // 1) Busca un sitio LLANO cerca del punto de aparición (en espiral, sin generar el mundo: solo pregunta al "ruido" del terreno)
        Site site = findSite(level, level.getSharedSpawnPos());
        int cx = site.x;
        int cz = site.z;
        Direction dir = site.dir;
        // Carga (y genera si hace falta) los trozos de mundo que va a tocar la cúpula y su falda
        int reach = R + 20;
        for (int x = (cx - reach) >> 4; x <= (cx + reach) >> 4; x++) {
            for (int z = (cz - reach) >> 4; z <= (cz + reach) >> 4; z++) {
                level.getChunk(x, z);
            }
        }
        // La altura del suelo: la mediana de varias muestras alrededor (así una roca suelta o un hoyo no la tuercen)
        int[] samples = new int[13];
        int k = 0;
        samples[k++] = surface(level, cx, cz);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6.0;
            int rr = i % 2 == 0 ? 5 : 10;
            samples[k++] = surface(level, cx + (int) Math.round(Math.cos(a) * rr), cz + (int) Math.round(Math.sin(a) * rr));
        }
        java.util.Arrays.sort(samples);
        int y0 = samples[6];
        Builder b = new Builder(level, new BlockPos(cx, y0, cz), dir);
        b.sampleBiomeBlocks();
        b.shell();
        b.skirt();
        b.corridor();
        b.decorate();
        b.chest(data);
        b.door();
        data.built = true;
        data.center = b.origin;
        data.door = b.at(0, 1, DOOR_Z);
        data.spawn = b.at(0, 1, 2);
        data.yaw = dir.toYRot(); // mirando hacia la puerta
        data.setDirty();
        level.setDefaultSpawnPos(data.spawn, data.yaw);
        ComfysSpawn.LOGGER.info("Comfy's Spawn: zona de inicio construida en {} mirando al {} (desnivel {}, {} ms)", b.origin, dir,
                site.range, System.currentTimeMillis() - t0);
    }

    private record Site(int x, int z, Direction dir, double cost, int range) {
    }

    // LA BÚSQUEDA DEL SITIO: prueba puntos en espiral (cada 24 bloques, hasta 192 de distancia). Para cada uno mira la altura del
    // terreno bajo la huella de la cúpula y delante de cada posible puerta, usando el GENERADOR (rápido: no crea trozos de mundo).
    // Puntuación (menos = mejor): desnivel + agua/lava + bosque espeso o río/océano + un poco por la distancia
    private static Site findSite(ServerLevel level, BlockPos spawn) {
        var gen = level.getChunkSource().getGenerator();
        var rs = level.getChunkSource().randomState();
        Site best = null;
        long start = System.currentTimeMillis();
        for (int ring = 0; ring <= 192; ring += 24) {
            int steps = ring == 0 ? 1 : (int) Math.ceil(2 * Math.PI * ring / 24.0);
            for (int i = 0; i < steps; i++) {
                double a = i * 2 * Math.PI / steps;
                int x = spawn.getX() + (int) Math.round(Math.cos(a) * ring);
                int z = spawn.getZ() + (int) Math.round(Math.sin(a) * ring);
                int min = Integer.MAX_VALUE;
                int max = Integer.MIN_VALUE;
                double sum = 0;
                int n = 0;
                int wet = 0;
                for (int dx = -15; dx <= 15; dx += 10) {
                    for (int dz = -15; dz <= 15; dz += 10) {
                        int h = gen.getBaseHeight(x + dx, z + dz, Heightmap.Types.OCEAN_FLOOR_WG, level, rs);
                        int top = gen.getBaseHeight(x + dx, z + dz, Heightmap.Types.WORLD_SURFACE_WG, level, rs);
                        if (top > h) {
                            wet++;
                        }
                        min = Math.min(min, h);
                        max = Math.max(max, h);
                        sum += h;
                        n++;
                    }
                }
                double mean = sum / n;
                // La mejor dirección para la puerta: donde el terreno de delante está a la misma altura que el suelo
                Direction bestDir = Direction.SOUTH;
                double bestFront = Double.MAX_VALUE;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    double f = 0;
                    for (int dist = 20; dist <= 30; dist += 10) {
                        int h = gen.getBaseHeight(x + d.getStepX() * dist, z + d.getStepZ() * dist, Heightmap.Types.OCEAN_FLOOR_WG, level, rs);
                        int top = gen.getBaseHeight(x + d.getStepX() * dist, z + d.getStepZ() * dist, Heightmap.Types.WORLD_SURFACE_WG, level,
                                rs);
                        f += Math.abs(h - mean) + (top > h ? 10 : 0);
                    }
                    if (f < bestFront) {
                        bestFront = f;
                        bestDir = d;
                    }
                }
                var biome = gen.getBiomeSource().getNoiseBiome((x >> 2), ((int) mean) >> 2, (z >> 2), rs.sampler());
                double penalty = 0;
                if (biome.is(net.minecraft.tags.BiomeTags.IS_OCEAN) || biome.is(net.minecraft.tags.BiomeTags.IS_RIVER)
                        || biome.is(net.minecraft.tags.BiomeTags.IS_BEACH)) {
                    penalty += 30;
                }
                if (biome.is(net.minecraft.tags.BiomeTags.IS_JUNGLE) || biome.is(net.minecraft.world.level.biome.Biomes.DARK_FOREST)) {
                    penalty += 6;
                } else if (biome.is(net.minecraft.tags.BiomeTags.IS_FOREST) || biome.is(net.minecraft.tags.BiomeTags.IS_TAIGA)) {
                    penalty += 2;
                }
                double cost = (max - min) * 1.5 + bestFront * 0.5 + wet * 8 + penalty + ring * 0.015;
                if (best == null || cost < best.cost) {
                    best = new Site(x, z, bestDir, cost, max - min);
                }
            }
            // Si ya hay un sitio muy bueno, no hace falta irse más lejos
            // Si ya hay un sitio muy bueno (o la búsqueda pasa de 5 segundos), no hace falta irse más lejos
            if (best != null && (best.cost < 4.5 || System.currentTimeMillis() - start > 5000)) {
                break;
            }
        }
        return best;
    }

    // La altura del suelo de verdad (el último bloque sólido, sin contar hojas ni agua)
    private static int surface(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        while (p.getY() > level.getMinBuildHeight()) {
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && !s.is(net.minecraft.tags.BlockTags.LOGS) && !s.is(net.minecraft.tags.BlockTags.LEAVES) && !s.canBeReplaced()
                    && !s.is(Blocks.BAMBOO) && !s.is(Blocks.CACTUS)) {
                return p.getY();
            }
            p.move(0, -1, 0);
        }
        return p.getY();
    }

    // El constructor: todas las coordenadas son RELATIVAS al centro del suelo (origin) y GIRADAS según la puerta:
    // z = hacia la puerta (dir), x = a su lado, y = altura. Así el mismo código sirve para una puerta al norte, sur, este u oeste
    private static final class Builder {
        final ServerLevel level;
        final BlockPos origin;
        final Direction dir;
        final Direction side;

        Builder(ServerLevel level, BlockPos origin, Direction dir) {
            this.level = level;
            this.origin = origin;
            this.dir = dir;
            this.side = dir.getCounterClockWise();
        }

        BlockPos at(int x, int y, int z) {
            return origin.offset(side.getStepX() * x + dir.getStepX() * z, y, side.getStepZ() * x + dir.getStepZ() * z);
        }


        // ---------------------------------------------------------------- adaptarse al bioma

        // Los bloques del terreno de alrededor: la superficie (hierba, arena, nieve...) y lo que hay debajo (tierra, arena...)
        BlockState topState = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState filler = Blocks.DIRT.defaultBlockState();
        boolean cold;
        boolean lush = true;

        // Mira 16 puntos alrededor (fuera de la cúpula) y se queda con la superficie más repetida
        void sampleBiomeBlocks() {
            java.util.Map<Block, Integer> tops = new java.util.HashMap<>();
            java.util.Map<Block, BlockState> under = new java.util.HashMap<>();
            int snow = 0;
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                int r = (int) (R + SHELL + 6 + (i % 3) * 4);
                BlockPos p = origin.offset((int) Math.round(Math.cos(a) * r), 0, (int) Math.round(Math.sin(a) * r));
                int h = ground(p.getX(), p.getZ());
                BlockPos t = new BlockPos(p.getX(), h, p.getZ());
                BlockState s = level.getBlockState(t);
                if (!level.getBlockState(t.above()).getFluidState().isEmpty() || !s.isSolidRender(level, t)) {
                    continue;
                }
                tops.merge(s.getBlock(), 1, Integer::sum);
                under.putIfAbsent(s.getBlock(), level.getBlockState(t.below(2)));
                if (level.getBlockState(t.above()).is(Blocks.SNOW) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.POWDER_SNOW)) {
                    snow++;
                }
            }
            Block best = null;
            int n = 0;
            for (var e : tops.entrySet()) {
                if (e.getValue() > n) {
                    n = e.getValue();
                    best = e.getKey();
                }
            }
            if (best != null) {
                topState = best == Blocks.POWDER_SNOW ? Blocks.SNOW_BLOCK.defaultBlockState() : best.defaultBlockState();
                BlockState u = under.get(best);
                if (u != null && u.isSolidRender(level, origin) && u.getFluidState().isEmpty() && !u.hasBlockEntity()) {
                    filler = u.getBlock().defaultBlockState();
                }
            }
            // Bajo la hierba, siempre tierra (aunque la muestra caiga en roca de una ladera)
            if (topState.is(Blocks.GRASS_BLOCK) || topState.is(Blocks.PODZOL) || topState.is(Blocks.MYCELIUM)) {
                filler = Blocks.DIRT.defaultBlockState();
            }
            cold = snow >= 5;
            lush = !cold && (topState.is(Blocks.GRASS_BLOCK) || topState.is(Blocks.MOSS_BLOCK) || topState.is(Blocks.PODZOL));
            ComfysSpawn.LOGGER.info("Comfy's Spawn: superficie {} / relleno {} / nieve {}", topState, filler, cold);
        }

        // La altura del SUELO de verdad en una columna (sin contar troncos, hojas, plantas ni nieve fina)
        int ground(int wx, int wz) {
            return surface(level, wx, wz);
        }

        // La superficie de fuera: la del bioma, con algo de musgo y tierra gruesa si es un bioma verde
        BlockState top(int x, int y, int z) {
            if (lush && !cold) {
                double r = rnd(x, y, z, 5);
                if (r < 0.18) {
                    return Blocks.MOSS_BLOCK.defaultBlockState();
                }
                if (r < 0.24) {
                    return Blocks.COARSE_DIRT.defaultBlockState();
                }
            }
            return topState;
        }

        // LA FALDA: el borde de la cúpula se funde con el terreno. En un anillo de ~7 bloques (irregular, con ruido) el suelo pasa
        // poco a poco de la altura de la cúpula a la del terreno: si el terreno está más bajo se rellena con tierra del bioma (una
        // ladera suave, nada de muros); si está más alto, solo DELANTE de la puerta se rebaja (sin cortes rectos), para que la
        // salida quede a nivel. Fuera de la falda no se toca nada (ni árboles ni plantas)
        void skirt() {
            double rOut = R + SHELL;
            int o = (int) (rOut + 18);
            for (int x = -o; x <= o; x++) {
                for (int z = -o; z <= o; z++) {
                    double rxz = Math.sqrt(x * x + z * z);
                    if (rxz < rOut + 0.3) {
                        continue;
                    }
                    boolean front = z > R && Math.abs(x) <= 5 + (z - R) * 0.7;
                    double width = (front ? 12.0 : 7.0) + (noise(x, 0, z, 5, 40) - 0.5) * 4.0;
                    double f = (rxz - rOut) / width;
                    if (f >= 1.0) {
                        continue;
                    }
                    f = f * f * (3 - 2 * f);
                    BlockPos col = at(x, 0, z);
                    int g = ground(col.getX(), col.getZ()) - origin.getY();
                    if (!level.getBlockState(at(x, g + 1, z)).getFluidState().isEmpty()) {
                        continue;
                    }
                    int t = (int) Math.round(g * f);
                    if (front && Math.abs(x) <= 6) {
                        // Delante de la puerta, justo frente al camino: quita los árboles que taparían la salida
                        for (int y = Math.max(g, t) + 1; y <= Math.max(g, t) + 24; y++) {
                            BlockState s = get(x, y, z);
                            if (s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.tags.BlockTags.LEAVES)) {
                                put(x, y, z, Blocks.AIR.defaultBlockState());
                            }
                        }
                    }
                    if (t > g) {
                        // Rellenar: ladera suave
                        for (int y = g + 1; y < t; y++) {
                            put(x, y, z, filler);
                        }
                        put(x, t, z, top(x, t, z));
                        put(x, t + 1, z, cold ? Blocks.SNOW.defaultBlockState() : Blocks.AIR.defaultBlockState());
                    } else if (t < g && front) {
                        // Rebajar delante de la puerta: quita el terreno (y lo que crezca encima) hasta la altura buscada
                        for (int y = g + 12; y > t; y--) {
                            BlockState s = get(x, y, z);
                            if (!s.isAir()) {
                                put(x, y, z, Blocks.AIR.defaultBlockState());
                            }
                        }
                        put(x, t, z, top(x, t, z));
                        if (cold) {
                            put(x, t + 1, z, Blocks.SNOW.defaultBlockState());
                        }
                    }
                }
            }
        }

        // Pone un bloque sin avisar a los vecinos (así las plantas y enredaderas no se caen mientras se construye)
        void put(int x, int y, int z, BlockState state) {
            level.setBlock(at(x, y, z), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        BlockState get(int x, int y, int z) {
            return level.getBlockState(at(x, y, z));
        }

        // Un número "al azar" pero FIJO para cada casilla (0..1): el mismo mundo da siempre la misma cúpula
        double rnd(int x, int y, int z, int salt) {
            long h = (origin.getX() + x) * 3129871L ^ (origin.getZ() + z) * 116129781L ^ (origin.getY() + y) * 2654435761L ^ salt * 0x9E3779B97F4A7C15L;
            h = h * h * 42317861L + h * 11L;
            h ^= h >>> 29;
            h *= 0xBF58476D1CE4E5B9L;
            h ^= h >>> 32;
            return (h & 0xFFFFFF) / (double) 0xFFFFFF;
        }

        // Ruido SUAVE en 3D (interpolado en una rejilla de "cell" bloques): bultos grandes y orgánicos en la pared
        double noise(double x, double y, double z, int cell, int salt) {
            int x0 = (int) Math.floor(x / cell);
            int y0 = (int) Math.floor(y / cell);
            int z0 = (int) Math.floor(z / cell);
            double fx = s(x / cell - x0);
            double fy = s(y / cell - y0);
            double fz = s(z / cell - z0);
            double v = 0;
            for (int i = 0; i < 2; i++) {
                for (int j = 0; j < 2; j++) {
                    for (int l = 0; l < 2; l++) {
                        double w = (i == 0 ? 1 - fx : fx) * (j == 0 ? 1 - fy : fy) * (l == 0 ? 1 - fz : fz);
                        v += w * rnd(x0 + i, y0 + j, z0 + l, salt);
                    }
                }
            }
            return v;
        }

        private static double s(double t) {
            return t * t * (3 - 2 * t);
        }

        // Distancia "normalizada" al centro: < 1 = dentro del hueco de la cúpula. Los bultos del ruido hacen la pared irregular
        double inner(int x, int y, int z) {
            double d = Math.sqrt(sq(x / (double) R) + sq(z / (double) R) + sq(Math.max(0, y) / (double) H));
            return d + (noise(x, y, z, 3, 1) - 0.5) * 0.12;
        }

        double outer(int x, int y, int z) {
            double d = Math.sqrt(sq(x / (R + SHELL)) + sq(z / (R + SHELL)) + sq(Math.max(0, y) / (H + SHELL)));
            return d + (noise(x, y, z, 4, 2) - 0.5) * 0.1;
        }

        static double sq(double v) {
            return v * v;
        }

        boolean isShell(int x, int y, int z) {
            return inner(x, y, z) >= 1.0 && outer(x, y, z) < 1.0;
        }

        // La piedra de la pared: mezcla de piedra, piedra musgosa, andesita, toba y musgo (más musgo cuanto más abajo y más adentro)
        BlockState wallStone(int x, int y, int z, boolean innerFace) {
            double r = rnd(x, y, z, 3);
            double mossy = (innerFace ? 0.35 : 0.15) + (y < 3 ? 0.2 : 0.0) + (noise(x, y, z, 4, 9) - 0.5) * 0.4;
            if (r < mossy * 0.5) {
                return Blocks.MOSS_BLOCK.defaultBlockState();
            }
            if (r < mossy) {
                return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            }
            double r2 = rnd(x, y, z, 4);
            if (r2 < 0.45) {
                return Blocks.STONE.defaultBlockState();
            }
            if (r2 < 0.65) {
                return Blocks.ANDESITE.defaultBlockState();
            }
            if (r2 < 0.8) {
                return Blocks.TUFF.defaultBlockState();
            }
            return Blocks.COBBLESTONE.defaultBlockState();
        }

        // 1) LA CÚPULA: vacía el interior, levanta la pared, pone el suelo y rellena por debajo hasta tocar tierra firme
        void shell() {
            int o = (int) Math.ceil(R + SHELL) + 1;
            for (int x = -o; x <= o; x++) {
                for (int z = -o; z <= o; z++) {
                    double rxz = Math.sqrt(x * x + z * z);
                    if (rxz > R + SHELL + 1) {
                        continue;
                    }
                    // Lo de arriba: hueco, pared o (fuera) quitar troncos y hojas de árboles que quedarían flotando
                    for (int y = H + 6; y >= 1; y--) {
                        if (inner(x, y, z) < 1.0) {
                            put(x, y, z, Blocks.AIR.defaultBlockState());
                        } else if (outer(x, y, z) < 1.0) {
                            boolean innerFace = inner(x, y, z) < 1.12;
                            boolean exposed = !isShell(x, y + 1, z) && inner(x, y + 1, z) >= 1.0;
                            BlockState st = wallStone(x, y, z, innerFace);
                            if (exposed) {
                                // La piel de fuera: la superficie del bioma (hierba, arena, nieve...), como una colina más
                                st = top(x, y, z);
                                if (cold && get(x, y + 1, z).isAir()) {
                                    put(x, y + 1, z, Blocks.SNOW.defaultBlockState());
                                }
                            } else if (!isShell(x, y + 1, z) || outer(x, y, z) > 0.86) {
                                st = rnd(x, y, z, 6) < 0.6 ? filler : st;
                            }
                            put(x, y, z, st);
                        } else {
                            BlockState old = get(x, y, z);
                            if (old.is(net.minecraft.tags.BlockTags.LOGS) || old.is(net.minecraft.tags.BlockTags.LEAVES)) {
                                put(x, y, z, Blocks.AIR.defaultBlockState());
                            }
                        }
                    }
                    // El suelo (y = 0)
                    if (rxz < R) {
                        put(x, 0, z, floor(x, z));
                    } else {
                        put(x, 0, z, wallStone(x, 0, z, false));
                    }
                    // Los cimientos: rellena hacia abajo lo que no sea sólido (aire, agua, plantas) hasta 24 bloques
                    for (int y = -1; y >= -24; y--) {
                        BlockState old = get(x, y, z);
                        FluidState fluid = old.getFluidState();
                        if (old.isSolidRender(level, at(x, y, z)) && fluid.isEmpty()) {
                            break;
                        }
                        put(x, y, z, y > -4 ? filler : Blocks.STONE.defaultBlockState());
                    }
                }
            }
        }

        // El suelo del interior: un camino de piedra hacia la puerta, y el resto musgo, tierra con raíces y algo de piedra
        BlockState floor(int x, int z) {
            if (Math.abs(x) <= 1 && z >= 1) {
                return path(x, 0, z);
            }
            double r = rnd(x, 0, z, 7);
            if (r < 0.55) {
                return Blocks.MOSS_BLOCK.defaultBlockState();
            }
            if (r < 0.7) {
                return Blocks.ROOTED_DIRT.defaultBlockState();
            }
            if (r < 0.8) {
                return Blocks.COARSE_DIRT.defaultBlockState();
            }
            if (r < 0.9) {
                return Blocks.PODZOL.defaultBlockState();
            }
            return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        }

        BlockState path(int x, int y, int z) {
            double r = rnd(x, y, z, 8);
            if (r < 0.45) {
                return Blocks.STONE_BRICKS.defaultBlockState();
            }
            if (r < 0.8) {
                return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            }
            return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        }

        // 2) EL PASILLO Y EL PÓRTICO de la puerta: un túnel de 5 x 7 que atraviesa la pared, con paredes de ladrillo musgoso,
        //    el marco de troncos de roble oscuro en el plano de la puerta y una boca exterior cubierta de musgo y hojas
        void corridor() {
            int end = DOOR_Z + 4;
            for (int z = 5; z <= end + 6; z++) {
                for (int x = -3; x <= 3; x++) {
                    boolean side = Math.abs(x) == 3;
                    for (int y = 0; y <= 9; y++) {
                        boolean interior = inner(x, Math.max(y, 1), z) < 1.0 && z < DOOR_Z - 1;
                        if (z > end) {
                            // Delante del pórtico: tres pasos de camino de piedra (el terreno ya lo ha igualado skirt())
                            if (y == 0 && !side && z <= end + 3) {
                                put(x, 0, z, path(x, 0, z));
                            } else if (y >= 1 && y <= 8 && z <= end + 3 && !get(x, y, z).isAir() && !get(x, y, z).is(net.minecraft.tags.BlockTags.REPLACEABLE)) {
                                put(x, y, z, Blocks.AIR.defaultBlockState());
                            }
                            continue;
                        }
                        if (y == 0) {
                            put(x, 0, z, side ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : path(x, 0, z));
                        } else if (!side && y <= 7) {
                            put(x, y, z, Blocks.AIR.defaultBlockState());
                        } else if (!interior && y <= 8) {
                            put(x, y, z, path(x, y, z));
                        } else if (y == 9 && !interior && z > R) {
                            // El techo del pórtico: musgo y hojas de azalea por encima, para que parezca parte de la colina
                            put(x, 9, z, top(x, 9, z));
                            if (lush && rnd(x, 10, z, 13) < 0.45 && get(x, 10, z).isAir()) {
                                put(x, 10, z, leaves(x, 10, z));
                            }
                        }
                    }
                }
            }
            // El marco en el plano de la puerta: dos columnas de tronco descortezado y un dintel de madera con la piedra cincelada
            for (int y = 0; y <= 8; y++) {
                put(-3, y, DOOR_Z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
                put(3, y, DOOR_Z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
            }
            for (int x = -3; x <= 3; x++) {
                put(x, 8, DOOR_Z, x == 0 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
                        : Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, dir.getCounterClockWise().getAxis()));
            }
            // La boca del pórtico: columnas de madera con raíces encima
            for (int y = 0; y <= 8; y++) {
                put(-3, y, end, Blocks.DARK_OAK_WOOD.defaultBlockState());
                put(3, y, end, Blocks.DARK_OAK_WOOD.defaultBlockState());
            }
            for (int x = -3; x <= 3; x++) {
                put(x, 8, end, Blocks.DARK_OAK_WOOD.defaultBlockState());
                if (get(x, 9, end).isAir() || get(x, 9, end).is(Blocks.MOSS_BLOCK) || get(x, 9, end).is(Blocks.GRASS_BLOCK)) {
                    put(x, 9, end, Blocks.MANGROVE_ROOTS.defaultBlockState());
                }
            }
            // Linternas colgadas: dentro del pasillo y en la boca (fuera de donde barren las hojas al abrirse)
            hangLantern(-2, 7, DOOR_Z - 2, 0);
            hangLantern(2, 7, DOOR_Z - 2, 0);
            hangLantern(-2, 7, end - 0, 0);
            hangLantern(2, 7, end - 0, 0);
        }

        BlockState leaves(int x, int y, int z) {
            Block b = rnd(x, y, z, 14) < 0.35 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES;
            return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        }

        // Una linterna colgada de una cadena: "top" = la casilla justo debajo del techo; "chain" = cuántos eslabones antes
        void hangLantern(int x, int top, int z, int chain) {
            for (int i = 0; i < chain; i++) {
                put(x, top - i, z, Blocks.CHAIN.defaultBlockState());
            }
            put(x, top - chain, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }

        // El primer bloque sólido por encima de (x, 1, z): el techo de la cúpula en esa columna
        int ceiling(int x, int z) {
            for (int y = 1; y <= H + 3; y++) {
                if (!get(x, y, z).isAir()) {
                    return y;
                }
            }
            return H;
        }

        boolean free(int x, int z) {
            double r = Math.sqrt(x * x + z * z);
            boolean pathArea = Math.abs(x) <= 1 && z >= 0;
            boolean center = r < 2.5;
            boolean chestArea = Math.abs(x) <= 3 && z <= -6;
            return !pathArea && !center && !chestArea;
        }

        // 3) LA DECORACIÓN del interior
        void decorate() {
            // a) Grandes RAÍCES que suben por la pared y se juntan en el centro del techo (como los nervios de una bóveda)
            double[] angles = { 0, 45, 135, 180, 225, 270, 315 };
            for (double deg : angles) {
                double a = Math.toRadians(deg + 8 * (rnd((int) deg, 0, 0, 15) - 0.5));
                for (double t = 0; t <= Math.PI / 2; t += 0.008) {
                    double s = (R - 0.9) * Math.cos(t);
                    double y = (H - 0.8) * Math.sin(t) + 0.6;
                    if (s < 1.0) {
                        break;
                    }
                    int x = (int) Math.round(Math.cos(a) * s);
                    int z = (int) Math.round(Math.sin(a) * s);
                    int yy = (int) Math.floor(y);
                    if (yy < 1) {
                        continue;
                    }
                    put(x, yy, z, Blocks.DARK_OAK_WOOD.defaultBlockState());
                    if (t < 0.35) {
                        // Base gruesa: un bloque más hacia dentro, y raíces de mangle alrededor del pie
                        int xi = (int) Math.round(Math.cos(a) * (s - 1));
                        int zi = (int) Math.round(Math.sin(a) * (s - 1));
                        if (yy <= 2) {
                            put(xi, yy, zi, Blocks.DARK_OAK_WOOD.defaultBlockState());
                        }
                        if (yy == 1) {
                            int xm = (int) Math.round(Math.cos(a) * (s - 2));
                            int zm = (int) Math.round(Math.sin(a) * (s - 2));
                            put(xm, 1, zm, Blocks.MANGROVE_ROOTS.defaultBlockState());
                            int xs = (int) Math.round(Math.cos(a + 0.18) * (s - 0.5));
                            int zs = (int) Math.round(Math.sin(a + 0.18) * (s - 0.5));
                            put(xs, 1, zs, Blocks.MANGROVE_ROOTS.defaultBlockState());
                        }
                    }
                }
            }
            // b) El NUDO del centro del techo, donde se juntan las raíces, con una gran linterna colgando
            int top = ceiling(0, 0);
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    put(x, top - 1, z, Blocks.DARK_OAK_WOOD.defaultBlockState());
                }
            }
            put(0, top - 2, 0, Blocks.DARK_OAK_WOOD.defaultBlockState());
            hangLantern(0, top - 3, 0, 2);
            // c) Cuatro linternas más, colgadas en las diagonales
            for (int i = 0; i < 4; i++) {
                double a = Math.toRadians(45 + 90 * i + 20);
                int x = (int) Math.round(Math.cos(a) * 6);
                int z = (int) Math.round(Math.sin(a) * 6);
                int c = ceiling(x, z);
                hangLantern(x, c - 1, z, 2);
            }
            // d) HONGOS LUMINOSOS: luz de hongo (shroomlight) metida en la pared, con setas al pie sobre podsol
            double[] glow = { 20, 110, 160, 200, 250, 340 };
            for (double deg : glow) {
                double a = Math.toRadians(deg);
                int y = 2 + (int) (rnd((int) deg, 1, 0, 16) * 3);
                for (double s = R - 3; s < R + 2; s += 0.5) {
                    int x = (int) Math.round(Math.cos(a) * s);
                    int z = (int) Math.round(Math.sin(a) * s);
                    if (!get(x, y, z).isAir()) {
                        put(x, y, z, Blocks.SHROOMLIGHT.defaultBlockState());
                        break;
                    }
                }
                int fx = (int) Math.round(Math.cos(a) * (R - 2.2));
                int fz = (int) Math.round(Math.sin(a) * (R - 2.2));
                if (get(fx, 1, fz).isAir() && free(fx, fz)) {
                    put(fx, 0, fz, Blocks.PODZOL.defaultBlockState());
                    put(fx, 1, fz, (deg % 20 == 0 ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM).defaultBlockState());
                }
            }
            // e) MATAS DE AZALEA junto a las paredes (volumen y verde)
            for (int i = 0; i < 12; i++) {
                double deg = i * 30 + 12 * (rnd(i, 2, 0, 17) - 0.5);
                if (Math.abs(deg - 90) < 28 || Math.abs(deg - 270) < 14) {
                    continue;
                }
                double a = Math.toRadians(deg);
                double s = R - 2.0;
                int bx = (int) Math.round(Math.cos(a) * s);
                int bz = (int) Math.round(Math.sin(a) * s);
                int size = 1 + (int) (rnd(i, 3, 0, 18) * 2);
                for (int x = bx - size; x <= bx + size; x++) {
                    for (int z = bz - size; z <= bz + size; z++) {
                        for (int y = 1; y <= size + 1; y++) {
                            double d = sq(x - bx) + sq(z - bz) + sq((y - 1) * 1.3);
                            if (d <= sq(size + 0.5) && get(x, y, z).isAir() && free(x, z) && rnd(x, y, z, 19) < 0.85) {
                                put(x, y, z, leaves(x, y, z));
                            }
                        }
                    }
                }
            }
            // f) Rocas musgosas sueltas
            double[] rocks = { 160, 20, 300 };
            for (double deg : rocks) {
                double a = Math.toRadians(deg);
                int bx = (int) Math.round(Math.cos(a) * 7);
                int bz = (int) Math.round(Math.sin(a) * 7);
                for (int x = bx - 1; x <= bx + 1; x++) {
                    for (int z = bz - 1; z <= bz; z++) {
                        if (free(x, z) && rnd(x, 1, z, 20) < 0.75) {
                            put(x, 1, z, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                            if (rnd(x, 2, z, 21) < 0.4) {
                                put(x, 2, z, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                            } else {
                                put(x, 2, z, Blocks.MOSS_CARPET.defaultBlockState());
                            }
                        }
                    }
                }
            }
            // g) El techo: raíces colgantes, enredaderas (sin bayas: nada de brillos) y tres flores de esporas
            int spores = 0;
            for (int x = -R; x <= R; x++) {
                for (int z = -R; z <= R; z++) {
                    if (x * x + z * z >= R * R) {
                        continue;
                    }
                    int c = ceiling(x, z);
                    int y = c - 1;
                    if (y < 4 || !get(x, y, z).isAir() || get(x, c, z).is(Blocks.LANTERN) || get(x, c, z).is(Blocks.CHAIN)) {
                        continue;
                    }
                    double r = rnd(x, y, z, 22);
                    if (r < 0.12) {
                        put(x, y, z, Blocks.HANGING_ROOTS.defaultBlockState());
                    } else if (r < 0.16) {
                        int len = 1 + (int) (rnd(x, y, z, 23) * 3);
                        for (int i = 0; i < len && y - i > 3; i++) {
                            boolean last = i == len - 1 || y - i - 1 <= 3;
                            put(x, y - i, z, (last ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).defaultBlockState()
                                    .setValue(CaveVines.BERRIES, false));
                            if (last) {
                                break;
                            }
                        }
                    } else if (r < 0.175 && spores < 3 && x * x + z * z < 36) {
                        put(x, y, z, Blocks.SPORE_BLOSSOM.defaultBlockState());
                        spores++;
                    }
                }
            }
            // h) Las plantas del suelo: alfombras de musgo, hierba, helechos y alguna flor
            for (int x = -R; x <= R; x++) {
                for (int z = -R; z <= R; z++) {
                    if (x * x + z * z >= (R - 1) * (R - 1) || !free(x, z) || !get(x, 1, z).isAir()) {
                        continue;
                    }
                    BlockState below = get(x, 0, z);
                    if (!below.is(Blocks.MOSS_BLOCK) && !below.is(Blocks.ROOTED_DIRT) && !below.is(Blocks.PODZOL)
                            && !below.is(Blocks.COARSE_DIRT)) {
                        continue;
                    }
                    double r = rnd(x, 1, z, 24);
                    if (r < 0.22 && below.is(Blocks.MOSS_BLOCK)) {
                        put(x, 1, z, Blocks.MOSS_CARPET.defaultBlockState());
                    } else if (r < 0.32) {
                        put(x, 1, z, Blocks.SHORT_GRASS.defaultBlockState());
                    } else if (r < 0.37) {
                        put(x, 1, z, Blocks.FERN.defaultBlockState());
                    } else if (r < 0.39) {
                        put(x, 1, z, (rnd(x, 1, z, 25) < 0.5 ? Blocks.LILY_OF_THE_VALLEY : Blocks.AZURE_BLUET).defaultBlockState());
                    }
                }
            }
        }

        // 4) EL COFRE DE REGALO, sobre un pedestal de ladrillo musgoso, con dos linternas y dos azaleas en flor a los lados
        void chest(SpawnZoneData data) {
            int cz = -8;
            for (int x = -2; x <= 2; x++) {
                for (int z = cz - 1; z <= cz + 1; z++) {
                    put(x, 0, z, Math.abs(x) <= 1 ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
                    put(x, 1, z, Blocks.AIR.defaultBlockState());
                }
            }
            put(0, 0, cz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
            put(-2, 1, cz, Blocks.LANTERN.defaultBlockState());
            put(2, 1, cz, Blocks.LANTERN.defaultBlockState());
            put(-3, 0, cz, Blocks.MOSS_BLOCK.defaultBlockState());
            put(3, 0, cz, Blocks.MOSS_BLOCK.defaultBlockState());
            put(-3, 1, cz, Blocks.FLOWERING_AZALEA.defaultBlockState());
            put(3, 1, cz, Blocks.FLOWERING_AZALEA.defaultBlockState());
            put(0, 1, cz, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, dir));
            BlockPos pos = at(0, 1, cz);
            data.chest = pos;
            if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
                // Primero el NOMBRE (aplicar componentes vacía el contenido), luego el regalo
                ItemStack named = new ItemStack(Items.CHEST);
                named.set(DataComponents.CUSTOM_NAME, Component.translatable("container.comfysspawn.regalo"));
                chest.applyComponentsFromItemStack(named);
                ItemStack[] kit = {
                        new ItemStack(Items.BREAD, 12), new ItemStack(Items.APPLE, 6), new ItemStack(Items.COOKED_COD, 6),
                        new ItemStack(Items.BAKED_POTATO, 6), new ItemStack(Items.TORCH, 32), new ItemStack(Items.STONE_SWORD),
                        new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_AXE), new ItemStack(Items.STONE_SHOVEL),
                        new ItemStack(Items.WOODEN_HOE), new ItemStack(Items.RED_BED), new ItemStack(Items.OAK_LOG, 16),
                        new ItemStack(Items.CRAFTING_TABLE), new ItemStack(Items.FURNACE), new ItemStack(Items.WHEAT_SEEDS, 8)
                };
                // Repartidos con gracia: comida arriba, herramientas en medio, el resto abajo
                int[] slots = { 0, 1, 2, 3, 8, 10, 11, 12, 13, 14, 22, 18, 19, 20, 26 };
                for (int i = 0; i < kit.length; i++) {
                    chest.setItem(slots[i], kit[i]);
                }
                chest.setChanged();
            }
        }

        // 5) LA GRAN PUERTA, cerrada, en el plano del marco
        void door() {
            BlockPos core = at(0, 1, DOOR_Z);
            level.setBlock(core, ComfysSpawn.GRAN_PUERTA.get().defaultBlockState().setValue(GranPuertaBlock.FACING, dir),
                    Block.UPDATE_ALL);
            GranPuertaBlock.fillGap(level, core, dir);
        }
    }
}
