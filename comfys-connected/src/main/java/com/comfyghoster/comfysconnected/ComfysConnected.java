package com.comfyghoster.comfysconnected;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent;

// COMFY'S CONNECTED: texturas conectadas AUTOMÁTICAS para cualquier bloque cúbico completo (vidrio, librerías, piedra lisa...), sin
// necesitar un paquete de recursos. Funciona en tres pasos:
//  1. Al cargar las texturas (ConnectedSpriteSource), se mira cada textura de bloque y se busca su "marco" (el borde que la rodea). A las
//     que lo tienen se les fabrican 4 versiones: sin el borde de arriba/abajo, sin el de los lados, sin ninguno, y sin ninguno pero con las
//     esquinitas (FrameAnalyzer). Se meten en el atlas de bloques como texturas normales.
//  2. Al preparar los modelos (ModelWrapping), los bloques que usan esas texturas se envuelven en un ConnectedModel.
//  3. Al dibujar cada bloque, ConnectedModel mira qué vecinos son del mismo bloque y parte cada cara en 4 cuartos: cada cuarto usa la versión
//     de la textura que le toca (con borde, sin borde...), así el marco solo se ve en el contorno del conjunto.
// Es solo de cliente (no cambia el mundo): se puede poner o quitar cuando quieras
@Mod(value = ComfysConnected.MODID, dist = Dist.CLIENT)
public final class ComfysConnected {
    public static final String MODID = "comfysconnected";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysConnected(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        modBus.addListener(ComfysConnected::registerSpriteSource);
        modBus.addListener(ModelEvent.ModifyBakingResult.class, ModelWrapping::onModifyBakingResult);
        modBus.addListener(ComfysConnected::registerColors);
        DevConnectedTest.init();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    // El verde del bioma para las franjas de hierba que se pintan sobre la tierra, la piedra, la arena... (esos bloques no tienen color propio:
    // solo se da color a nuestro número de tinte; con cualquier otro, blanco = sin cambio)
    private static void registerColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        java.util.Set<net.minecraft.world.level.block.Block> receivers = new java.util.HashSet<>();
        for (Terrain.Spreader spreader : Terrain.SPREADERS) {
            if (spreader.tinted()) {
                receivers.addAll(spreader.receivers());
            }
        }
        // (y los suelos de otros mods: tierra, limo, permafrost... para que su franja de hierba también lleve el verde del bioma)
        Terrain.scanModBlocks();
        receivers.addAll(Terrain.MOD_GROUND);
        event.register((state, level, pos, tint) -> tint == Terrain.GRASS_TINT && level != null && pos != null
                ? net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(level, pos) : -1,
                receivers.toArray(new net.minecraft.world.level.block.Block[0]));
    }

    // Nuestro "tipo" de fuente de texturas: el atlas de bloques lo usa porque lo pide assets/minecraft/atlases/blocks.json de este mod
    private static void registerSpriteSource(RegisterSpriteSourceTypesEvent event) {
        ConnectedSpriteSource.TYPE = new SpriteSourceType(ConnectedSpriteSource.CODEC);
        event.register(id("connected"), ConnectedSpriteSource.TYPE);
    }
}
