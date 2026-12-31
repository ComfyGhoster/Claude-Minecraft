package com.comfyghoster.comfysconnected;

import java.util.List;
import java.util.Set;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

// LAS TRANSICIONES DEL TERRENO: qué bloques "invaden" a sus vecinos (la hierba se mete un poco en la tierra, la piedra o la arena de al lado;
// la arena en la tierra, la piedra o la grava...) y con qué textura. El borde que invade se fabrica al cargar los recursos a partir de la
// textura de arriba del bloque que invade: la misma textura, pero solo una franja irregular de "dientes" pixelados pegada a un lado (y una
// manchita para las esquinas); el resto, transparente
public final class Terrain {
    // Un bloque que invade: su textura de arriba, si lleva el tinte del bioma (la hierba) y a qué bloques invade
    public record Spreader(Block block, ResourceLocation texture, boolean tinted, Set<Block> receivers) {
    }

    // El "tinte" de nuestras franjas de hierba: un número que no usan los modelos normales. Los bloques que la reciben (tierra, piedra...) no
    // tienen color propio, así que se les registra uno que, solo para este número, da el verde del bioma (ver ComfysConnected)
    public static final int GRASS_TINT = 77;

    private static final Set<Block> GROUND = Set.of(Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT, Blocks.STONE, Blocks.ANDESITE,
            Blocks.DIORITE, Blocks.GRANITE, Blocks.TUFF, Blocks.GRAVEL, Blocks.CLAY, Blocks.MUD);

    public static final List<Spreader> SPREADERS = List.of(
            new Spreader(Blocks.GRASS_BLOCK, ResourceLocation.withDefaultNamespace("block/grass_block_top"), true,
                    union(GROUND, Set.of(Blocks.SAND, Blocks.RED_SAND, Blocks.PODZOL))),
            new Spreader(Blocks.SAND, ResourceLocation.withDefaultNamespace("block/sand"), false, GROUND),
            new Spreader(Blocks.RED_SAND, ResourceLocation.withDefaultNamespace("block/red_sand"), false,
                    union(GROUND, Set.of(Blocks.TERRACOTTA))));

    // Los bloques con lateral "Better Grass": su lateral se cubre con la textura de arriba cuando la ladera sigue (el de abajo en diagonal es
    // igual). Se rellena al cargar los modelos con TODOS los bloques de hierba, micelio y podzol de cualquier mod (ver isGrass)
    public static final Set<Block> GRASSY_SIDES = new java.util.HashSet<>(Set.of(Blocks.GRASS_BLOCK, Blocks.MYCELIUM, Blocks.PODZOL));
    // Los suelos de cualquier mod que reciben franjas (tierra, limo, arcilla, permafrost... ver isGround). Se rellena al cargar los modelos
    public static final Set<Block> MOD_GROUND = new java.util.HashSet<>();

    // COMPATIBILIDAD CON OTROS MODS (Grounded, BOP, Regions Unexplored, Terralith...): ¿es un bloque de HIERBA? Por clase (GrassBlock o un
    // SpreadingSnowyDirtBlock que no sea micelio) o por el nombre (*grass_block, grassy_*). Se usa la franja de la hierba de Minecraft (con el
    // tinte del bioma), que es la que usan casi todos los mods en su cara de arriba
    public static boolean isGrass(Block block) {
        if (block == Blocks.GRASS_BLOCK) {
            return true;
        }
        if (block == Blocks.MYCELIUM) {
            return false;
        }
        String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath();
        if (path.contains("path") || path.contains("slab") || path.contains("stairs") || path.contains("farmland") || path.contains("wall")) {
            return false;
        }
        return block instanceof net.minecraft.world.level.block.GrassBlock
                || block instanceof net.minecraft.world.level.block.SpreadingSnowyDirtBlock && !path.contains("mycelium") && !path.contains("nylium")
                || path.endsWith("grass_block") || path.startsWith("grassy_");
    }

    // ¿Es un SUELO que recibe franjas de hierba y arena? Los de Minecraft (GROUND) y, de cualquier mod, los de nombre de tierra o suelo
    // (dirt, coarse_*, silt, loam, earthen_clay, sandy_dirt, permafrost, peat, soil...). Los caminos y las tierras de cultivo no (como en
    // Minecraft: no son bloques enteros)
    public static boolean isGround(Block block) {
        if (GROUND.contains(block)) {
            return true;
        }
        if (isGrass(block)) {
            return false;
        }
        String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath();
        if (path.contains("path") || path.contains("farmland") || path.contains("slab") || path.contains("stairs") || path.contains("wall")
                || path.contains("brick") || path.contains("tile")) {
            return false;
        }
        String base = path.startsWith("coarse_") ? path.substring(7) : path.startsWith("rooted_") ? path.substring(7) : path;
        return base.equals("dirt") || base.equals("silt") || base.equals("loam") || base.equals("earthen_clay") || base.equals("permafrost")
                || base.equals("peat") || base.equals("mud") || base.equals("clay") || base.equals("gravel") || base.endsWith("_dirt")
                || base.endsWith("_soil") || base.equals("soil");
    }

    // Al cargar los modelos: recorre los bloques de todos los mods y rellena GRASSY_SIDES y MOD_GROUND
    public static void scanModBlocks() {
        MOD_GROUND.clear();
        for (Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath();
            if (isGrass(block) || (block instanceof net.minecraft.world.level.block.MyceliumBlock) || path.equals("podzol")
                    || path.endsWith("_podzol")) {
                GRASSY_SIDES.add(block);
            } else if (isGround(block)) {
                MOD_GROUND.add(block);
            }
        }
    }

    // ¿Recibe "receiver" las franjas del que invade número "spreader"?
    private static boolean receives(int spreader, Block receiver) {
        if (SPREADERS.get(spreader).receivers().contains(receiver)) {
            return true;
        }
        return MOD_GROUND.contains(receiver);
    }

    // ¿Es "neighbour" el que invade número "spreader"? (la hierba: cualquier bloque de hierba de cualquier mod)
    private static boolean isSpreader(int spreader, Block neighbour) {
        if (spreader == 0) {
            return isGrass(neighbour) && GRASSY_SIDES.contains(neighbour);
        }
        return SPREADERS.get(spreader).block() == neighbour;
    }

    private Terrain() {
    }

    private static Set<Block> union(Set<Block> a, Set<Block> b) {
        java.util.HashSet<Block> all = new java.util.HashSet<>(a);
        all.addAll(b);
        return Set.copyOf(all);
    }

    // ¿Invade "spreader" a "receiver"? (el primero de la lista que valga: la hierba gana a la arena)
    public static int spreaderFor(Block neighbour, Block receiver) {
        for (int i = 0; i < SPREADERS.size(); i++) {
            Spreader s = SPREADERS.get(i);
            if (isSpreader(i, neighbour) && receives(i, receiver) && neighbour != receiver && enabled(i)) {
                return i;
            }
        }
        return -1;
    }

    public static boolean enabled(int spreader) {
        if (!Config.SPEC.isLoaded()) {
            return true;
        }
        return spreader == 0 ? Config.GRASS_EDGES.get() : Config.SAND_EDGES.get();
    }

    public static ResourceLocation edgeId(int spreader, boolean corner) {
        ResourceLocation tex = SPREADERS.get(spreader).texture();
        return ComfysConnected.id("gen/edge/" + tex.getNamespace() + "/" + tex.getPath() + (corner ? "_corner" : "_edge"));
    }

    // Un número "al azar" fijo para cada columna (así los dientes son siempre los mismos)
    private static int hash(int x, int salt) {
        int h = x * 374761393 + salt * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return h ^ (h >>> 16);
    }

    // La franja: la textura entera, pero solo opaca en los dientes pegados al borde de arriba (v = 0). Cada columna de "píxel de textura"
    // tiene su propia profundidad (de 2 a 5 píxeles en una textura de 16), con algún pixel suelto más abajo
    public static NativeImage edge(NativeImage source) {
        int n = source.getWidth();
        int s = Math.max(1, n / 16);
        NativeImage image = new NativeImage(n, n, true);
        for (int px = 0; px < 16; px++) {
            int depth = 2 + Math.floorMod(hash(px, 1), 4);
            int speck = Math.floorMod(hash(px, 2), 5) == 0 ? depth + 1 : -1;
            for (int py = 0; py < 16; py++) {
                boolean solid = py < depth || py == speck;
                for (int dy = 0; dy < s; dy++) {
                    for (int dx = 0; dx < s; dx++) {
                        int x = px * s + dx;
                        int y = py * s + dy;
                        image.setPixelRGBA(x, y, solid ? source.getPixelRGBA(x, y) | 0xFF000000 : 0);
                    }
                }
            }
        }
        return image;
    }

    // La manchita de la esquina (u = 0, v = 0): para cuando solo el vecino en diagonal invade
    public static NativeImage corner(NativeImage source) {
        int n = source.getWidth();
        int s = Math.max(1, n / 16);
        NativeImage image = new NativeImage(n, n, true);
        for (int py = 0; py < 16; py++) {
            for (int px = 0; px < 16; px++) {
                int reach = 4 + Math.floorMod(hash(px + py * 16, 3), 2);
                boolean solid = px + py < reach;
                for (int dy = 0; dy < s; dy++) {
                    for (int dx = 0; dx < s; dx++) {
                        int x = px * s + dx;
                        int y = py * s + dy;
                        image.setPixelRGBA(x, y, solid ? source.getPixelRGBA(x, y) | 0xFF000000 : 0);
                    }
                }
            }
        }
        return image;
    }
}
