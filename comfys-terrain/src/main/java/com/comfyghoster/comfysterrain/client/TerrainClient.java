package com.comfyghoster.comfysterrain.client;

import com.comfyghoster.comfysterrain.ComfysTerrain;
import com.comfyghoster.comfysterrain.worldgen.ComfysChunkGenerator;
import com.comfyghoster.comfysterrain.worldgen.ComfysWorldgen;
import com.comfyghoster.comfysterrain.worldgen.TerrainSettings;

import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterPresetEditorsEvent;

// La parte de cliente: apunta el editor ("Personalizar") para el tipo de mundo Comfy's Terrain y, solo al probar desde el
// proyecto, arranca las pruebas de desarrollo (src/dev/java, que no van dentro del jar publicado)
public final class TerrainClient {
    private TerrainClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterPresetEditorsEvent.class,
                event -> event.register(ComfysWorldgen.PRESET, (screen, context) -> new TerrainEditorScreen(screen, context)));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ScreenEvent.Init.Post.class, TerrainClient::onScreenInit);
        try {
            Class.forName("com.comfyghoster.comfysterrain.client.DevTerrainTest").getMethod("init").invoke(null);
        } catch (ClassNotFoundException e) {
            // (normal en el jar publicado: las pruebas no están)
        } catch (ReflectiveOperationException e) {
            ComfysTerrain.LOGGER.warn("Comfy's Terrain: no arrancaron las pruebas de desarrollo", e);
        }
    }

    // Al abrir "Crear mundo" por primera vez (con el tipo Normal), se elige Comfy's Terrain como tipo de partida (una sola vez por
    // pantalla: si el jugador cambia a otro tipo, se respeta). Se puede apagar en el config
    private static final java.util.Set<Object> PRESELECTED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private static void onScreenInit(net.neoforged.neoforge.client.event.ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen cws) || !PRESELECTED.add(cws)) {
            return;
        }
        try {
            if (!com.comfyghoster.comfysterrain.Config.PRESELECT_WORLD_TYPE.get()) {
                return;
            }
            var ui = cws.getUiState();
            var current = ui.getWorldType().preset();
            if (current == null || !current.is(net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL)) {
                return;
            }
            ui.getSettings().worldgenLoadContext().registryOrThrow(Registries.WORLD_PRESET).getHolder(ComfysWorldgen.PRESET)
                    .ifPresent(h -> ui.setWorldType(new net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.WorldTypeEntry(h)));
        } catch (RuntimeException e) {
            ComfysTerrain.LOGGER.warn("Comfy's Terrain: no se pudo preseleccionar el tipo de mundo", e);
        }
    }

    // Un generador Comfy's Terrain nuevo con los ajustes por defecto (por si el tipo de mundo elegido aún no lo era)
    static ComfysChunkGenerator defaultGenerator(WorldCreationContext context) {
        RegistryAccess.Frozen reg = context.worldgenLoadContext();
        return new ComfysChunkGenerator(context.selectedDimensions().overworld().getBiomeSource(),
                reg.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD), TerrainSettings.DEFAULT,
                reg.lookupOrThrow(Registries.DENSITY_FUNCTION), reg.lookupOrThrow(Registries.NOISE), reg.lookupOrThrow(Registries.BIOME));
    }
}
