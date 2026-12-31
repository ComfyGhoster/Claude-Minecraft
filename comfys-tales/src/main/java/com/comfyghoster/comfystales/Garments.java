package com.comfyghoster.comfystales;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;

// Las prendas de Comfy's Tales. No ocupan sitio en el inventario: se APRENDEN (al recoger la que suelta un zombi, o la capa del
// elfo al ser elfo) y se ponen y quitan en el Guardarropa. Cada una va en un hueco del cuerpo y en cada hueco solo se lleva una.
// El jugador empieza el mundo sin ninguna (en ropa interior): las prendas abrigan (warmth), unas más que otras, y con Comfy's
// Climate eso se nota en el frío (TalesApi.warmth; también con Cold Sweat, ver ServerWardrobe). Para añadir más prendas: una línea aquí, su objeto (ModItems), su modelo
// (client/GarmentModels), sus texturas (herramientas/GenerarGuardarropa) y sus textos
public final class Garments {
    // Los huecos, que son también los separadores del guardarropa (en este orden)
    public enum Slot {
        HEAD("head"),
        NECK("neck"),
        TORSO("torso"),
        BACK("back"),
        LEGS("legs"),
        FEET("feet");

        public final String id;

        Slot(String id) {
            this.id = id;
        }

        public String nameKey() {
            return "wardrobe." + ComfysTales.MODID + ".slot." + id;
        }

        @Nullable
        public static Slot byId(String id) {
            for (Slot slot : values()) {
                if (slot.id.equals(id)) {
                    return slot;
                }
            }
            return null;
        }
    }

    // item = el objeto de la prenda (su icono, y lo que suelta el zombi). warmth = cuánto abriga (0 = nada). zombieSlot = en qué
    // hueco del equipo la lleva un zombi (así Minecraft la sincroniza y la suelta al morir); null = los zombis no la llevan
    public record Garment(String id, Slot slot, Supplier<? extends Item> item, int warmth, @Nullable EquipmentSlot zombieSlot) {
        public String nameKey() {
            return "item." + ComfysTales.MODID + "." + id;
        }

        public boolean fromZombies() {
            return zombieSlot != null;
        }
    }

    // Sombrero de paja: no abriga (es para el sol)
    public static final Garment STRAW_HAT = new Garment("straw_hat", Slot.HEAD, ModItems.STRAW_HAT, 0, EquipmentSlot.HEAD);
    // Gorro de lana con pompón
    public static final Garment WOOL_CAP = new Garment("wool_cap", Slot.HEAD, ModItems.WOOL_CAP, 2, EquipmentSlot.HEAD);
    // Bufanda de lana: abriga mucho para lo que es
    public static final Garment WOOL_SCARF = new Garment("wool_scarf", Slot.NECK, ModItems.WOOL_SCARF, 2, EquipmentSlot.CHEST);
    // Camisa de lino: la ropa de diario, abriga poco
    public static final Garment LINEN_SHIRT = new Garment("linen_shirt", Slot.TORSO, ModItems.LINEN_SHIRT, 1, EquipmentSlot.CHEST);
    // La capa del elfo: la aprende al ser elfo (y la lleva puesta hasta que se la quite en el guardarropa)
    public static final Garment ELF_MANTLE = new Garment("elf_mantle", Slot.BACK, ModItems.ELF_MANTLE, 2, null);
    // Pantalones de tela
    public static final Garment CLOTH_TROUSERS = new Garment("cloth_trousers", Slot.LEGS, ModItems.CLOTH_TROUSERS, 1, EquipmentSlot.LEGS);
    // Botas de cuero
    public static final Garment LEATHER_BOOTS = new Garment("leather_boots", Slot.FEET, ModItems.LEATHER_BOOTS, 1, EquipmentSlot.FEET);

    // ---- Sombreros
    public static final Garment COWBOY_HAT = new Garment("cowboy_hat", Slot.HEAD, ModItems.COWBOY_HAT, 0, EquipmentSlot.HEAD);
    public static final Garment WIZARD_HAT = new Garment("wizard_hat", Slot.HEAD, ModItems.WIZARD_HAT, 1, EquipmentSlot.HEAD);
    public static final Garment ADVENTURER_CAP = new Garment("adventurer_cap", Slot.HEAD, ModItems.ADVENTURER_CAP, 1, EquipmentSlot.HEAD);
    public static final Garment BARD_BERET = new Garment("bard_beret", Slot.HEAD, ModItems.BARD_BERET, 1, EquipmentSlot.HEAD);
    // El gorrito de arquero (verde, con pluma)
    public static final Garment ARCHER_CAP = new Garment("archer_cap", Slot.HEAD, ModItems.ARCHER_CAP, 1, EquipmentSlot.HEAD);
    public static final Garment BASEBALL_CAP = new Garment("baseball_cap", Slot.HEAD, ModItems.BASEBALL_CAP, 0, EquipmentSlot.HEAD);
    // ---- Ropa medieval
    public static final Garment TUNIC = new Garment("tunic", Slot.TORSO, ModItems.TUNIC, 1, EquipmentSlot.CHEST);
    // El gambesón (acolchado): el que más abriga del torso
    public static final Garment GAMBESON = new Garment("gambeson", Slot.TORSO, ModItems.GAMBESON, 3, EquipmentSlot.CHEST);
    public static final Garment TALL_BOOTS = new Garment("tall_boots", Slot.FEET, ModItems.TALL_BOOTS, 2, EquipmentSlot.FEET);
    // ---- Ropa urbana
    public static final Garment HOODIE = new Garment("hoodie", Slot.TORSO, ModItems.HOODIE, 2, EquipmentSlot.CHEST);
    public static final Garment LEATHER_JACKET = new Garment("leather_jacket", Slot.TORSO, ModItems.LEATHER_JACKET, 2, EquipmentSlot.CHEST);
    public static final Garment FLANNEL_SHIRT = new Garment("flannel_shirt", Slot.TORSO, ModItems.FLANNEL_SHIRT, 1, EquipmentSlot.CHEST);
    public static final Garment JEANS = new Garment("jeans", Slot.LEGS, ModItems.JEANS, 1, EquipmentSlot.LEGS);
    public static final Garment OVERALLS = new Garment("overalls", Slot.LEGS, ModItems.OVERALLS, 1, EquipmentSlot.LEGS);
    public static final Garment SNEAKERS = new Garment("sneakers", Slot.FEET, ModItems.SNEAKERS, 1, EquipmentSlot.FEET);

    // ---- La ropa de los personajes de siempre: inspirada en lo que llevan las skins oficiales de Minecraft (Steve, Alex y los siete
    // nuevos), pero dibujada con el estilo de estas prendas. Las piezas que comparten dos personajes son la misma prenda (los vaqueros
    // de Ari son los JEANS de arriba, las zapatillas de Sunny son las SNEAKERS...). Ver OUTFITS, más abajo
    // Camisetas y camisas
    public static final Garment STEVE_TSHIRT = new Garment("steve_tshirt", Slot.TORSO, ModItems.STEVE_TSHIRT, 0, EquipmentSlot.CHEST);
    public static final Garment ALEX_SHIRT = new Garment("alex_shirt", Slot.TORSO, ModItems.ALEX_SHIRT, 1, EquipmentSlot.CHEST);
    public static final Garment SUNNY_TSHIRT = new Garment("sunny_tshirt", Slot.TORSO, ModItems.SUNNY_TSHIRT, 0, EquipmentSlot.CHEST);
    public static final Garment ARI_TOP = new Garment("ari_top", Slot.TORSO, ModItems.ARI_TOP, 0, EquipmentSlot.CHEST);
    public static final Garment ZURI_TSHIRT = new Garment("zuri_tshirt", Slot.TORSO, ModItems.ZURI_TSHIRT, 0, EquipmentSlot.CHEST);
    public static final Garment MAKENA_SHIRT = new Garment("makena_shirt", Slot.TORSO, ModItems.MAKENA_SHIRT, 1, EquipmentSlot.CHEST);
    // La túnica de Kai y la chaqueta de Noor abrigan como la sudadera
    public static final Garment KAI_ROBE = new Garment("kai_robe", Slot.TORSO, ModItems.KAI_ROBE, 2, EquipmentSlot.CHEST);
    public static final Garment EFE_BLOUSE = new Garment("efe_blouse", Slot.TORSO, ModItems.EFE_BLOUSE, 1, EquipmentSlot.CHEST);
    public static final Garment NOOR_JACKET = new Garment("noor_jacket", Slot.TORSO, ModItems.NOOR_JACKET, 2, EquipmentSlot.CHEST);
    // Pantalones (los morados son de Kai y de Efe)
    public static final Garment STEVE_JEANS = new Garment("steve_jeans", Slot.LEGS, ModItems.STEVE_JEANS, 1, EquipmentSlot.LEGS);
    public static final Garment ALEX_TROUSERS = new Garment("alex_trousers", Slot.LEGS, ModItems.ALEX_TROUSERS, 1, EquipmentSlot.LEGS);
    public static final Garment SUNNY_OVERALLS = new Garment("sunny_overalls", Slot.LEGS, ModItems.SUNNY_OVERALLS, 1, EquipmentSlot.LEGS);
    public static final Garment ZURI_KHAKIS = new Garment("zuri_khakis", Slot.LEGS, ModItems.ZURI_KHAKIS, 1, EquipmentSlot.LEGS);
    public static final Garment MAKENA_TROUSERS = new Garment("makena_trousers", Slot.LEGS, ModItems.MAKENA_TROUSERS, 1, EquipmentSlot.LEGS);
    public static final Garment PURPLE_TROUSERS = new Garment("purple_trousers", Slot.LEGS, ModItems.PURPLE_TROUSERS, 1, EquipmentSlot.LEGS);
    public static final Garment NOOR_TROUSERS = new Garment("noor_trousers", Slot.LEGS, ModItems.NOOR_TROUSERS, 1, EquipmentSlot.LEGS);
    // Calzado (las zapatillas negras son de Ari y de Noor; las botas altas de Alex abrigan más)
    public static final Garment STEVE_SHOES = new Garment("steve_shoes", Slot.FEET, ModItems.STEVE_SHOES, 1, EquipmentSlot.FEET);
    public static final Garment ALEX_BOOTS = new Garment("alex_boots", Slot.FEET, ModItems.ALEX_BOOTS, 2, EquipmentSlot.FEET);
    public static final Garment BLACK_SNEAKERS = new Garment("black_sneakers", Slot.FEET, ModItems.BLACK_SNEAKERS, 1, EquipmentSlot.FEET);
    public static final Garment MAKENA_SNEAKERS = new Garment("makena_sneakers", Slot.FEET, ModItems.MAKENA_SNEAKERS, 1, EquipmentSlot.FEET);
    public static final Garment KAI_SHOES = new Garment("kai_shoes", Slot.FEET, ModItems.KAI_SHOES, 1, EquipmentSlot.FEET);
    public static final Garment EFE_SHOES = new Garment("efe_shoes", Slot.FEET, ModItems.EFE_SHOES, 1, EquipmentSlot.FEET);

    // ---- Ropa de camino (atuendos rústicos de época) y camisas de manga corta
    public static final Garment TRAMP_CAP = g("tramp_cap", Slot.HEAD, ModItems.TRAMP_CAP, 1, EquipmentSlot.HEAD);
    public static final Garment MOOR_HAT = g("moor_hat", Slot.HEAD, ModItems.MOOR_HAT, 1, EquipmentSlot.HEAD);
    public static final Garment BOWLER_HAT = g("bowler_hat", Slot.HEAD, ModItems.BOWLER_HAT, 1, EquipmentSlot.HEAD);
    public static final Garment PILGRIM_HOOD = g("pilgrim_hood", Slot.HEAD, ModItems.PILGRIM_HOOD, 2, EquipmentSlot.HEAD);
    public static final Garment SAILOR_BEANIE = g("sailor_beanie", Slot.HEAD, ModItems.SAILOR_BEANIE, 2, EquipmentSlot.HEAD);
    public static final Garment WAYFARER_COAT = g("wayfarer_coat", Slot.TORSO, ModItems.WAYFARER_COAT, 3, EquipmentSlot.CHEST);
    public static final Garment PILGRIM_CLOAK = g("pilgrim_cloak", Slot.TORSO, ModItems.PILGRIM_CLOAK, 3, EquipmentSlot.CHEST);
    public static final Garment LAMPLIGHTER_COAT = g("lamplighter_coat", Slot.TORSO, ModItems.LAMPLIGHTER_COAT, 2, EquipmentSlot.CHEST);
    public static final Garment PEA_COAT = g("pea_coat", Slot.TORSO, ModItems.PEA_COAT, 3, EquipmentSlot.CHEST);
    public static final Garment MOOR_PONCHO = g("moor_poncho", Slot.TORSO, ModItems.MOOR_PONCHO, 2, EquipmentSlot.CHEST);
    public static final Garment BUTTON_SHIRT = g("button_shirt", Slot.TORSO, ModItems.BUTTON_SHIRT, 0, EquipmentSlot.CHEST);
    public static final Garment STRIPED_TEE = g("striped_tee", Slot.TORSO, ModItems.STRIPED_TEE, 0, EquipmentSlot.CHEST);
    public static final Garment PEASANT_BLOUSE = g("peasant_blouse", Slot.TORSO, ModItems.PEASANT_BLOUSE, 0, EquipmentSlot.CHEST);
    public static final Garment LUMBERJACK_SHIRT = g("lumberjack_shirt", Slot.TORSO, ModItems.LUMBERJACK_SHIRT, 1, EquipmentSlot.CHEST);
    public static final Garment WORK_SHIRT = g("work_shirt", Slot.TORSO, ModItems.WORK_SHIRT, 0, EquipmentSlot.CHEST);
    public static final Garment SHORT_TUNIC = g("short_tunic", Slot.TORSO, ModItems.SHORT_TUNIC, 1, EquipmentSlot.CHEST);
    public static final Garment PATCHED_TROUSERS = g("patched_trousers", Slot.LEGS, ModItems.PATCHED_TROUSERS, 1, EquipmentSlot.LEGS);
    public static final Garment WORN_BOOTS = g("worn_boots", Slot.FEET, ModItems.WORN_BOOTS, 1, EquipmentSlot.FEET);

    private static Garment g(String id, Slot slot, Supplier<? extends Item> item, int warmth, EquipmentSlot zombie) {
        return new Garment(id, slot, item, warmth, zombie);
    }

    public static final List<Garment> ALL = List.of(STRAW_HAT, WOOL_CAP, COWBOY_HAT, WIZARD_HAT, ADVENTURER_CAP, ARCHER_CAP, BARD_BERET, BASEBALL_CAP,
            WOOL_SCARF, LINEN_SHIRT, TUNIC, GAMBESON, HOODIE, LEATHER_JACKET, FLANNEL_SHIRT, ELF_MANTLE, CLOTH_TROUSERS, JEANS, OVERALLS,
            LEATHER_BOOTS, TALL_BOOTS, SNEAKERS,
            // (los personajes de siempre)
            STEVE_TSHIRT, ALEX_SHIRT, SUNNY_TSHIRT, ARI_TOP, ZURI_TSHIRT, MAKENA_SHIRT, KAI_ROBE, EFE_BLOUSE, NOOR_JACKET,
            STEVE_JEANS, ALEX_TROUSERS, SUNNY_OVERALLS, ZURI_KHAKIS, MAKENA_TROUSERS, PURPLE_TROUSERS, NOOR_TROUSERS,
            STEVE_SHOES, ALEX_BOOTS, BLACK_SNEAKERS, MAKENA_SNEAKERS, KAI_SHOES, EFE_SHOES,
            // (ropa de camino y camisas de manga corta)
            TRAMP_CAP, MOOR_HAT, BOWLER_HAT, PILGRIM_HOOD, SAILOR_BEANIE, WAYFARER_COAT, PILGRIM_CLOAK, LAMPLIGHTER_COAT, PEA_COAT,
            MOOR_PONCHO, BUTTON_SHIRT, STRIPED_TEE, PEASANT_BLOUSE, LUMBERJACK_SHIRT, WORK_SHIRT, SHORT_TUNIC, PATCHED_TROUSERS, WORN_BOOTS);

    // Un conjunto completo: lo que lleva un personaje de los de siempre (torso, piernas y pies). Los zombis a veces aparecen vestidos
    // con uno entero (ServerWardrobe), y la prueba de desarrollo DevOutfitTest los fotografía
    public record Outfit(String name, List<Garment> pieces) {
    }

    public static final List<Outfit> OUTFITS = List.of(
            new Outfit("steve", List.of(STEVE_TSHIRT, STEVE_JEANS, STEVE_SHOES)),
            new Outfit("alex", List.of(ALEX_SHIRT, ALEX_TROUSERS, ALEX_BOOTS)),
            new Outfit("sunny", List.of(SUNNY_TSHIRT, SUNNY_OVERALLS, SNEAKERS)),
            new Outfit("ari", List.of(ARI_TOP, JEANS, BLACK_SNEAKERS)),
            new Outfit("zuri", List.of(ZURI_TSHIRT, ZURI_KHAKIS, LEATHER_BOOTS)),
            new Outfit("makena", List.of(MAKENA_SHIRT, MAKENA_TROUSERS, MAKENA_SNEAKERS)),
            new Outfit("kai", List.of(KAI_ROBE, PURPLE_TROUSERS, KAI_SHOES)),
            new Outfit("efe", List.of(EFE_BLOUSE, PURPLE_TROUSERS, EFE_SHOES)),
            new Outfit("noor", List.of(NOOR_JACKET, NOOR_TROUSERS, BLACK_SNEAKERS)),
            // (ropa de camino)
            new Outfit("vagabundo", List.of(TRAMP_CAP, WAYFARER_COAT, PATCHED_TROUSERS, WORN_BOOTS)),
            new Outfit("cazador", List.of(MOOR_HAT, MOOR_PONCHO, CLOTH_TROUSERS, TALL_BOOTS)),
            new Outfit("farolero", List.of(BOWLER_HAT, LAMPLIGHTER_COAT, PATCHED_TROUSERS, LEATHER_BOOTS)),
            new Outfit("peregrino", List.of(PILGRIM_HOOD, PILGRIM_CLOAK, CLOTH_TROUSERS, WORN_BOOTS)),
            new Outfit("marinero", List.of(SAILOR_BEANIE, PEA_COAT, PATCHED_TROUSERS, LEATHER_BOOTS)),
            // (camisas de manga corta, con pantalón y calzado sencillos)
            new Outfit("camisa-lino", List.of(BUTTON_SHIRT, CLOTH_TROUSERS, LEATHER_BOOTS)),
            new Outfit("camiseta-rayas", List.of(STRIPED_TEE, PATCHED_TROUSERS, WORN_BOOTS)),
            new Outfit("blusa-campesina", List.of(PEASANT_BLOUSE, CLOTH_TROUSERS, WORN_BOOTS)),
            new Outfit("camisa-lenador", List.of(LUMBERJACK_SHIRT, JEANS, TALL_BOOTS)),
            new Outfit("camisa-trabajo", List.of(WORK_SHIRT, PATCHED_TROUSERS, LEATHER_BOOTS)),
            new Outfit("tunica-corta", List.of(SHORT_TUNIC, CLOTH_TROUSERS, WORN_BOOTS)));

    private Garments() {
    }

    @Nullable
    public static Garment byId(String id) {
        for (Garment garment : ALL) {
            if (garment.id().equals(id)) {
                return garment;
            }
        }
        return null;
    }

    @Nullable
    public static Garment byItem(Item item) {
        for (Garment garment : ALL) {
            if (garment.item().get() == item) {
                return garment;
            }
        }
        return null;
    }

    public static List<Garment> ofSlot(Slot slot) {
        List<Garment> result = new ArrayList<>();
        for (Garment garment : ALL) {
            if (garment.slot() == slot) {
                result.add(garment);
            }
        }
        return result;
    }

    public static List<Garment> fromZombies() {
        return ALL.stream().filter(Garment::fromZombies).toList();
    }

    // ---- El clima (Comfy's Climate). Cada punto de abrigo o de frescor son DEGREES_PER_POINT grados de su temperatura. El abrigo es el
    // "warmth" de cada prenda; el frescor (lo que ayuda con el calor) y la sombra contra el sol (de 0 a 1, los sombreros) van aquí
    public static final int DEGREES_PER_POINT = 4;
    private static final java.util.Map<String, float[]> COOLING = java.util.Map.ofEntries(
            java.util.Map.entry("straw_hat", new float[] { 3, 1.0f }),
            java.util.Map.entry("cowboy_hat", new float[] { 3, 1.0f }),
            java.util.Map.entry("wizard_hat", new float[] { 2, 0.8f }),
            java.util.Map.entry("baseball_cap", new float[] { 2, 0.6f }),
            java.util.Map.entry("adventurer_cap", new float[] { 1, 0.5f }),
            java.util.Map.entry("archer_cap", new float[] { 1, 0.5f }),
            java.util.Map.entry("bard_beret", new float[] { 1, 0.4f }),
            java.util.Map.entry("linen_shirt", new float[] { 2, 0.0f }),
            java.util.Map.entry("tunic", new float[] { 1, 0.0f }),
            java.util.Map.entry("cloth_trousers", new float[] { 1, 0.0f }),
            java.util.Map.entry("overalls", new float[] { 1, 0.0f }),
            java.util.Map.entry("sneakers", new float[] { 1, 0.0f }),
            // (los personajes de siempre: las camisetas y las blusas son frescas; lo remangado y las zapatillas, un poco)
            java.util.Map.entry("steve_tshirt", new float[] { 2, 0.0f }),
            java.util.Map.entry("sunny_tshirt", new float[] { 2, 0.0f }),
            java.util.Map.entry("ari_top", new float[] { 2, 0.0f }),
            java.util.Map.entry("zuri_tshirt", new float[] { 2, 0.0f }),
            java.util.Map.entry("alex_shirt", new float[] { 1, 0.0f }),
            java.util.Map.entry("makena_shirt", new float[] { 1, 0.0f }),
            java.util.Map.entry("efe_blouse", new float[] { 1, 0.0f }),
            java.util.Map.entry("sunny_overalls", new float[] { 1, 0.0f }),
            java.util.Map.entry("makena_trousers", new float[] { 1, 0.0f }),
            java.util.Map.entry("black_sneakers", new float[] { 1, 0.0f }),
            java.util.Map.entry("makena_sneakers", new float[] { 1, 0.0f }),
            java.util.Map.entry("kai_shoes", new float[] { 1, 0.0f }));

    // Cuánto refresca una prenda (puntos)
    public static int coolingOf(String id) {
        float[] cool = COOLING.get(id);
        return cool != null ? Math.round(cool[0]) : 0;
    }

    // La sombra contra el sol que da una prenda (de 0 a 1)
    public static float shadeOf(String id) {
        float[] cool = COOLING.get(id);
        return cool != null ? cool[1] : 0.0f;
    }

    // Cuánto refresca todo lo que lleva puesto
    public static int coolingOf(WardrobeData data) {
        int cooling = 0;
        for (String id : data.equipped().values()) {
            cooling += coolingOf(id);
        }
        return cooling;
    }

    // La sombra de lo que lleva puesto (la del mejor sombrero)
    public static float shadeOf(WardrobeData data) {
        float shade = 0.0f;
        for (String id : data.equipped().values()) {
            shade = Math.max(shade, shadeOf(id));
        }
        return shade;
    }

    // Cuánto abriga todo lo que lleva puesto
    public static int warmthOf(WardrobeData data) {
        int warmth = 0;
        for (String id : data.equipped().values()) {
            Garment garment = byId(id);
            if (garment != null) {
                warmth += garment.warmth();
            }
        }
        return warmth;
    }

    // Lo que abriga la ropa más abrigada de cada hueco (el máximo posible)
    public static int maxWarmth() {
        int total = 0;
        for (Slot slot : Slot.values()) {
            total += ofSlot(slot).stream().mapToInt(Garment::warmth).max().orElse(0);
        }
        return total;
    }
}
