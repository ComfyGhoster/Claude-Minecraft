package com.comfyghoster.comfyscompat;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.StructureModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// COMFY'S COMPAT: arreglos de compatibilidad entre los mods del modpack. Por ahora, las ESTRUCTURAS:
//  - /comfycompat estructuras: un informe de qué estructuras pueden salir (o no) con los mods de biomas instalados (StructureReport)
//  - AutoSpawns + /comfycompat mobs: los biomas de mods reciben los mobs de mods de sus biomas equivalentes (y su informe)
//  - el arreglo automático: las estructuras limitadas a biomas de Minecraft también salen en los biomas equivalentes de otros mods
//    (AutoBiomes, un "modificador de estructuras" oficial de NeoForge)
@Mod(ComfysCompat.MODID)
public final class ComfysCompat {
    public static final String MODID = "comfyscompat";
    public static final Logger LOGGER = LogUtils.getLogger();

    // El tipo del modificador de estructuras (lo usa data/comfyscompat/neoforge/structure_modifier/auto_biomes.json)
    private static final DeferredRegister<MapCodec<? extends StructureModifier>> MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.STRUCTURE_MODIFIER_SERIALIZERS, MODID);

    // El tipo del modificador de biomas que copia las apariciones de mobs (data/comfyscompat/neoforge/biome_modifier/auto_spawns.json)
    private static final DeferredRegister<MapCodec<? extends BiomeModifier>> BIOME_MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, MODID);

    static {
        MODIFIERS.register("auto_biomes", () -> AutoBiomes.CODEC);
        BIOME_MODIFIERS.register("auto_spawns", () -> AutoSpawns.CODEC);
    }

    public ComfysCompat(IEventBus modBus, ModContainer container) {
        MODIFIERS.register(modBus);
        BIOME_MODIFIERS.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        // Copiar la opción de las hojas cuando se carga o cambia la config (la usan los mixins de Sodium muchísimas veces)
        modBus.addListener(net.neoforged.fml.event.config.ModConfigEvent.Loading.class, com.comfyghoster.comfyscompat.client.InnerLeaves::onConfig);
        modBus.addListener(net.neoforged.fml.event.config.ModConfigEvent.Reloading.class, com.comfyghoster.comfyscompat.client.InnerLeaves::onConfig);
        // El paquete interno que corrige texturas de otros mods que gastan memoria de más (ver MemoryPack)
        modBus.addListener(com.comfyghoster.comfyscompat.client.MemoryPack::onAddPackFinders);
        NeoForge.EVENT_BUS.addListener(StructureReport::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(MobReport::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(StructureReport::onServerStarted);
        NeoForge.EVENT_BUS.addListener(StructureReport::onPlayerLoggedIn);
    }
}
