package com.comfyghoster.comfysatmosphere.glow;

import java.util.HashMap;
import java.util.Map;
import java.util.function.LongConsumer;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

// Dónde hay bloques que BRILLAN en el mundo cargado (antorchas, faroles, piedra luminosa, sculk...), para el brillo de las fuentes de
// luz. Igual que FireTracker: al llegar un trozo de mundo se buscan (solo en las secciones que pueden tenerlos: Minecraft lo dice al
// momento con maybeHas) y se apunta cada uno que aparece o desaparece.
//
// Brilla un bloque que emite luz, o uno con la etiqueta comfysatmosphere:extra_glow (bloques que no emiten luz pero tienen partes
// luminosas, como el sculk; un paquete de datos puede añadir más). Cada uno tiene su fuerza y desde qué claridad brillan sus píxeles
public final class GlowTracker {
    public static final TagKey<Block> EXTRA_GLOW = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("comfysatmosphere", "extra_glow"));

    // Trozo de mundo (ChunkPos.toLong) -> posiciones de sus bloques que brillan (BlockPos.asLong)
    private static final Long2ObjectOpenHashMap<LongOpenHashSet> BY_CHUNK = new Long2ObjectOpenHashMap<>();
    // Sube cada vez que cambia algo: el brillo sabe así que tiene que rehacer su malla
    static long version;

    // Fuerza (0 a 1) y desde qué claridad brillan los píxeles de la textura (0 a 1), de los bloques más típicos. Los demás: según cuánta
    // luz dan. Valores propios de Comfy's Atmosphere
    private record Look(float strength, float threshold) {
    }

    private static final Map<String, Look> LOOKS = new HashMap<>();

    static {
        look(1.0f, 0.55f, "torch", "wall_torch", "soul_torch", "soul_wall_torch", "lantern", "soul_lantern", "campfire", "soul_campfire",
                "fire", "soul_fire", "end_rod", "beacon");
        look(0.85f, 0.6f, "glowstone", "shroomlight", "jack_o_lantern", "redstone_lamp", "ochre_froglight", "verdant_froglight",
                "pearlescent_froglight");
        look(0.7f, 0.62f, "sea_lantern", "sea_pickle", "conduit");
        look(0.8f, 0.5f, "redstone_torch", "redstone_wall_torch", "redstone_ore", "deepslate_redstone_ore");
        look(0.7f, 0.42f, "glow_lichen", "crying_obsidian", "respawn_anchor");
        look(0.65f, 0.34f, "sculk", "sculk_vein", "sculk_catalyst", "sculk_sensor", "calibrated_sculk_sensor", "sculk_shrieker");
        look(0.6f, 0.5f, "amethyst_cluster", "large_amethyst_bud", "medium_amethyst_bud", "small_amethyst_bud", "magma_block");
        look(0.75f, 0.5f, "cave_vines", "cave_vines_plant");
    }

    private static void look(float strength, float threshold, String... ids) {
        for (String id : ids) {
            LOOKS.put("minecraft:" + id, new Look(strength, threshold));
        }
    }

    private GlowTracker() {
    }

    public static boolean glows(BlockState state) {
        return state.getLightEmission() > 0 || state.is(EXTRA_GLOW);
    }

    // Lo fuerte que brilla (0 = nada)
    static float strength(BlockState state) {
        Look look = LOOKS.get(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        if (look != null) {
            return look.strength();
        }
        int light = state.getLightEmission();
        return light > 0 ? 0.35f + light / 15.0f * 0.5f : 0.6f;
    }

    // Desde qué claridad (el canal más claro de cada píxel, 0 a 1) brillan sus píxeles: la llama de la antorcha sí, el palo no
    static float threshold(BlockState state) {
        Look look = LOOKS.get(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        return look != null ? look.threshold() : 0.55f;
    }

    public static void onBlockChanged(BlockPos pos, BlockState oldState, BlockState newState) {
        boolean was = glows(oldState);
        boolean now = glows(newState);
        if (now) {
            add(pos.asLong());
            version++;
        } else if (was) {
            remove(pos.asLong());
            version++;
        }
    }

    public static void onChunkLoaded(LevelChunk chunk) {
        long key = chunk.getPos().toLong();
        BY_CHUNK.remove(key);
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir() || !section.maybeHas(GlowTracker::glows)) {
                continue;
            }
            int baseX = chunk.getPos().getMinBlockX();
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            int baseZ = chunk.getPos().getMinBlockZ();
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (glows(section.getBlockState(x, y, z))) {
                            add(BlockPos.asLong(baseX + x, baseY + y, baseZ + z));
                        }
                    }
                }
            }
        }
        version++;
    }

    public static void onChunkUnloaded(ChunkPos chunk) {
        if (BY_CHUNK.remove(chunk.toLong()) != null) {
            version++;
        }
    }

    public static void clear() {
        BY_CHUNK.clear();
        version++;
    }

    private static void add(long pos) {
        long chunk = ChunkPos.asLong(SectionPos.blockToSectionCoord(BlockPos.getX(pos)), SectionPos.blockToSectionCoord(BlockPos.getZ(pos)));
        BY_CHUNK.computeIfAbsent(chunk, k -> new LongOpenHashSet()).add(pos);
    }

    private static void remove(long pos) {
        long chunk = ChunkPos.asLong(SectionPos.blockToSectionCoord(BlockPos.getX(pos)), SectionPos.blockToSectionCoord(BlockPos.getZ(pos)));
        LongOpenHashSet set = BY_CHUNK.get(chunk);
        if (set != null) {
            set.remove(pos);
            if (set.isEmpty()) {
                BY_CHUNK.remove(chunk);
            }
        }
    }

    // Llama a "action" con cada bloque que brilla a menos de "radius" bloques de (x, y, z)
    public static void forEachNear(double x, double y, double z, double radius, LongConsumer action) {
        int cx = SectionPos.blockToSectionCoord(x);
        int cz = SectionPos.blockToSectionCoord(z);
        int r = (int) Math.ceil(radius / 16.0);
        double r2 = radius * radius;
        for (var it = BY_CHUNK.long2ObjectEntrySet().fastIterator(); it.hasNext();) {
            Long2ObjectMap.Entry<LongOpenHashSet> entry = it.next();
            long key = entry.getLongKey();
            if (Math.abs(ChunkPos.getX(key) - cx) > r || Math.abs(ChunkPos.getZ(key) - cz) > r) {
                continue;
            }
            var positions = entry.getValue().iterator();
            while (positions.hasNext()) {
                long pos = positions.nextLong();
                double dx = BlockPos.getX(pos) + 0.5 - x;
                double dy = BlockPos.getY(pos) + 0.5 - y;
                double dz = BlockPos.getZ(pos) + 0.5 - z;
                if (dx * dx + dy * dy + dz * dz <= r2) {
                    action.accept(pos);
                }
            }
        }
    }
}
