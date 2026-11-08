package com.comfyghoster.comfyscompanions;

import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ComfysCompanions.MODID);

    // Huevo de aparición para pruebas en creativo. La compañera de verdad aparece sola la primera vez que entras a un mundo
    public static final DeferredItem<DeferredSpawnEggItem> COMPANION_SPAWN_EGG = ITEMS.register("companion_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.COMPANION, 0x3A5BA0, 0xD8B08C, new Item.Properties()));

    private ModItems() {
    }
}
