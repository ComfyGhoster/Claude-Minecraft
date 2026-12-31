package com.comfyghoster.comfystales;

import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Los objetos del mod
public final class ModItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ComfysTales.MODID);

    // El Bastón élfico, el arma del elfo (ver ElfStaffItem y ElfStaff)
    public static final DeferredItem<ElfStaffItem> ELF_STAFF = ITEMS.register("elf_staff",
            () -> new ElfStaffItem(ElfStaffItem.properties()));

    // Las prendas (Garments): objetos normales del inventario (los sueltan los zombis) que se ponen en la barra de ropa
    public static final DeferredItem<GarmentItem> STRAW_HAT = ITEMS.register("straw_hat", () -> new GarmentItem("straw_hat"));
    public static final DeferredItem<GarmentItem> WOOL_CAP = ITEMS.register("wool_cap", () -> new GarmentItem("wool_cap"));
    public static final DeferredItem<GarmentItem> WOOL_SCARF = ITEMS.register("wool_scarf", () -> new GarmentItem("wool_scarf"));
    public static final DeferredItem<GarmentItem> LINEN_SHIRT = ITEMS.register("linen_shirt", () -> new GarmentItem("linen_shirt"));
    public static final DeferredItem<GarmentItem> ELF_MANTLE = ITEMS.register("elf_mantle", () -> new GarmentItem("elf_mantle"));
    public static final DeferredItem<GarmentItem> CLOTH_TROUSERS = ITEMS.register("cloth_trousers",
            () -> new GarmentItem("cloth_trousers"));
    public static final DeferredItem<GarmentItem> LEATHER_BOOTS = ITEMS.register("leather_boots",
            () -> new GarmentItem("leather_boots"));
    // Prendas nuevas: sombreros, ropa medieval y ropa urbana
    public static final DeferredItem<GarmentItem> COWBOY_HAT = garment("cowboy_hat");
    public static final DeferredItem<GarmentItem> WIZARD_HAT = garment("wizard_hat");
    public static final DeferredItem<GarmentItem> ADVENTURER_CAP = garment("adventurer_cap");
    public static final DeferredItem<GarmentItem> ARCHER_CAP = garment("archer_cap");
    public static final DeferredItem<GarmentItem> BARD_BERET = garment("bard_beret");
    public static final DeferredItem<GarmentItem> BASEBALL_CAP = garment("baseball_cap");
    public static final DeferredItem<GarmentItem> TUNIC = garment("tunic");
    public static final DeferredItem<GarmentItem> GAMBESON = garment("gambeson");
    public static final DeferredItem<GarmentItem> TALL_BOOTS = garment("tall_boots");
    public static final DeferredItem<GarmentItem> HOODIE = garment("hoodie");
    public static final DeferredItem<GarmentItem> LEATHER_JACKET = garment("leather_jacket");
    public static final DeferredItem<GarmentItem> FLANNEL_SHIRT = garment("flannel_shirt");
    public static final DeferredItem<GarmentItem> JEANS = garment("jeans");
    public static final DeferredItem<GarmentItem> OVERALLS = garment("overalls");
    public static final DeferredItem<GarmentItem> SNEAKERS = garment("sneakers");
    // La ropa de los personajes de siempre (Steve, Alex, Sunny, Ari, Zuri, Makena, Kai, Efe y Noor): ver Garments
    public static final DeferredItem<GarmentItem> STEVE_TSHIRT = garment("steve_tshirt");
    public static final DeferredItem<GarmentItem> ALEX_SHIRT = garment("alex_shirt");
    public static final DeferredItem<GarmentItem> SUNNY_TSHIRT = garment("sunny_tshirt");
    public static final DeferredItem<GarmentItem> ARI_TOP = garment("ari_top");
    public static final DeferredItem<GarmentItem> ZURI_TSHIRT = garment("zuri_tshirt");
    public static final DeferredItem<GarmentItem> MAKENA_SHIRT = garment("makena_shirt");
    public static final DeferredItem<GarmentItem> KAI_ROBE = garment("kai_robe");
    public static final DeferredItem<GarmentItem> EFE_BLOUSE = garment("efe_blouse");
    public static final DeferredItem<GarmentItem> NOOR_JACKET = garment("noor_jacket");
    public static final DeferredItem<GarmentItem> STEVE_JEANS = garment("steve_jeans");
    public static final DeferredItem<GarmentItem> ALEX_TROUSERS = garment("alex_trousers");
    public static final DeferredItem<GarmentItem> SUNNY_OVERALLS = garment("sunny_overalls");
    public static final DeferredItem<GarmentItem> ZURI_KHAKIS = garment("zuri_khakis");
    public static final DeferredItem<GarmentItem> MAKENA_TROUSERS = garment("makena_trousers");
    public static final DeferredItem<GarmentItem> PURPLE_TROUSERS = garment("purple_trousers");
    public static final DeferredItem<GarmentItem> NOOR_TROUSERS = garment("noor_trousers");
    public static final DeferredItem<GarmentItem> STEVE_SHOES = garment("steve_shoes");
    public static final DeferredItem<GarmentItem> ALEX_BOOTS = garment("alex_boots");
    public static final DeferredItem<GarmentItem> BLACK_SNEAKERS = garment("black_sneakers");
    public static final DeferredItem<GarmentItem> MAKENA_SNEAKERS = garment("makena_sneakers");
    public static final DeferredItem<GarmentItem> KAI_SHOES = garment("kai_shoes");
    public static final DeferredItem<GarmentItem> EFE_SHOES = garment("efe_shoes");
    // Ropa de camino y camisas de manga corta
    public static final DeferredItem<GarmentItem> WORN_BOOTS = garment("worn_boots");
    public static final DeferredItem<GarmentItem> PATCHED_TROUSERS = garment("patched_trousers");
    public static final DeferredItem<GarmentItem> SHORT_TUNIC = garment("short_tunic");
    public static final DeferredItem<GarmentItem> WORK_SHIRT = garment("work_shirt");
    public static final DeferredItem<GarmentItem> LUMBERJACK_SHIRT = garment("lumberjack_shirt");
    public static final DeferredItem<GarmentItem> PEASANT_BLOUSE = garment("peasant_blouse");
    public static final DeferredItem<GarmentItem> STRIPED_TEE = garment("striped_tee");
    public static final DeferredItem<GarmentItem> BUTTON_SHIRT = garment("button_shirt");
    public static final DeferredItem<GarmentItem> MOOR_PONCHO = garment("moor_poncho");
    public static final DeferredItem<GarmentItem> PEA_COAT = garment("pea_coat");
    public static final DeferredItem<GarmentItem> LAMPLIGHTER_COAT = garment("lamplighter_coat");
    public static final DeferredItem<GarmentItem> PILGRIM_CLOAK = garment("pilgrim_cloak");
    public static final DeferredItem<GarmentItem> WAYFARER_COAT = garment("wayfarer_coat");
    public static final DeferredItem<GarmentItem> SAILOR_BEANIE = garment("sailor_beanie");
    public static final DeferredItem<GarmentItem> PILGRIM_HOOD = garment("pilgrim_hood");
    public static final DeferredItem<GarmentItem> BOWLER_HAT = garment("bowler_hat");
    public static final DeferredItem<GarmentItem> MOOR_HAT = garment("moor_hat");
    public static final DeferredItem<GarmentItem> TRAMP_CAP = garment("tramp_cap");

    private static DeferredItem<GarmentItem> garment(String id) {
        return ITEMS.register(id, () -> new GarmentItem(id));
    }

    // (El guardarropa ya no es un objeto: la ropa se pone desde el inventario. El bloque sigue existiendo solo para los mundos que ya
    // tenían uno colocado: ver WardrobeBlock)

    private ModItems() {
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        // En creativo: el bastón con las armas y las prendas con los objetos
        modEventBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.COMBAT) {
                event.accept(ELF_STAFF.get());
            } else if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
                for (Garments.Garment garment : Garments.ALL) {
                    event.accept(garment.item().get());
                }
            }
        });
    }
}
