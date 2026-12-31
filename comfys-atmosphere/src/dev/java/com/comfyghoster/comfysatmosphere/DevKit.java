package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;
import com.comfyghoster.comfysatmosphere.shadow.ShadowCasters;
import com.comfyghoster.comfysatmosphere.shadow.ShadowMap;
import com.mojang.datafixers.util.Pair;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Lo que comparten las pruebas de DevTests: el estado (dónde está la
// escena, el giro de la cámara, la niebla leída...) y las ayudas (capturas, viajar, la hora, mirar hacia algo). Las pruebas lo usan con
// "import static ...DevKit.*"
final class DevKit {
    private DevKit() {
    }

    static int ticks = -1;

    static BlockPos spot;

    static boolean spinning;

    // (cuánto se gira en cada fotograma mientras "spinning", en unidades del ratón: 40 = unos 6 grados)
    static double spinSpeed = 40.0;

    // Pone al jugador (la cámara) en ese sitio respecto al centro de la escena, mirando hacia (yaw, pitch)
    static void look(MinecraftServer server, UUID id, double x, double y, double z, float yaw, float pitch) {
        onServer(server, id, p -> {
            if (spot != null) {
                p.teleportTo(p.serverLevel(), spot.getX() + x, spot.getY() + y, spot.getZ() + z, yaw, pitch);
            }
        });
    }

    static float fogStart;

    static float fogEnd;

    static float[] fogColor = new float[4];

    static void skyShot(Minecraft mc, String name) {
        ComfysAtmosphere.LOGGER.info("[DevTests] {}: fps {} · {}", name, mc.getFps(), GpuCost.takeReport());
        shot(mc, name);
    }

    static void rimShot(Minecraft mc, String name) {
        ComfysAtmosphere.LOGGER.info("[DevTests] {}: fps {} · {}", name, mc.getFps(), GpuCost.takeReport());
        shot(mc, name);
    }

    // LAS FRANJAS (2026-12-21): el jugador veía rayas finas fijas en la pantalla, "de televisor viejo", al mover la cámara en Medio/Alto/
    // Máximo y no en Rendimiento. Eran del desenfoque de movimiento (ver motion_blur.fsh). En un bosque con un estanque delante (copiar
    // antes la config del jugador a run/config): una captura quieta y luego, desde la misma vista y girando los mismos fotogramas, el
    // desenfoque nuevo, el de antes (MotionBlur.oldNoiseForTests), otra vez los dos, y sin desenfoque
    static int spinFrames;

    static String spinShot = "";

    static void turn(MinecraftServer server, UUID id, float yaw, float pitch) {
        onServer(server, id, p -> p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), yaw, pitch));
    }

    static void cloudShot(Minecraft mc, String name) {
        ComfysAtmosphere.LOGGER.info("[DevTests] {}: fps {} · {} trozos, {} caras · {}", name, mc.getFps(),
                com.comfyghoster.comfysatmosphere.clouds.Clouds.drawnChunks, com.comfyghoster.comfysatmosphere.clouds.Clouds.drawnQuads,
                GpuCost.takeReport());
        shot(mc, name);
    }

    static void logPreset(Minecraft mc, String when) {
        ComfysAtmosphere.LOGGER.info("[DevTests] preset {} -> {} distancia={} resolucion={} sombrasEntidades={} (max {}) luna={} bloom={} rayos={} desenfoque={} causticas={} ondas={} humo={} fps={}",
                when, Config.GRAPHICS_PRESET.get(), Config.SHADOW_DISTANCE.get(), Config.SHADOW_RESOLUTION.get(), Config.ENTITY_SHADOWS.get(),
                Config.ENTITY_SHADOW_COUNT.get(), Config.MOON_SHADOWS.get(), Config.BLOOM.get(),
                Config.SUN_RAYS.get(), Config.MOTION_BLUR.get(), Config.CAUSTICS.get(), Config.UNDERWATER_WAVES.get(), Config.FIRE_SMOKE_AMOUNT.get(),
                mc.getFps());
    }

    static void travel(MinecraftServer server, UUID id, ResourceKey<Biome> biome, long time) {
        onServer(server, id, p -> {
            ServerLevel level = p.serverLevel();
            Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(holder -> holder.is(biome), p.blockPosition(), 6400, 32, 64);
            if (found == null) {
                ComfysAtmosphere.LOGGER.info("[DevTests] no se encontró {}", biome.location());
                return;
            }
            BlockPos at = found.getFirst();
            int y = level.getChunk(at).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX() & 15, at.getZ() & 15) + 1;
            spot = new BlockPos(at.getX(), y, at.getZ());
            p.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0.0f, 25.0f);
            level.setDayTime(time);
        });
    }

    static void cow(ServerLevel level, BlockPos at, float yaw) {
        Cow cow = EntityType.COW.create(level);
        if (cow != null) {
            cow.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0.0f);
            cow.setYHeadRot(yaw);
            cow.setYBodyRot(yaw);
            cow.setNoAi(true);
            level.addFreshEntity(cow);
        }
    }

    // La cámara: al norte de la escena, algo elevada, mirando al sur hacia ella
    static void view(MinecraftServer server, UUID id) {
        onServer(server, id, p -> {
            if (spot != null) {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), spot.getX() + 0.5, spot.getY() + 6, spot.getZ() - 13.5, 0.0f, 22.0f);
            }
        });
    }

    static void time(MinecraftServer server, UUID id, long time) {
        onServer(server, id, p -> p.serverLevel().setDayTime(time));
    }

    static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    static int menuTicks = -1;

    // Los números de OpenGL del búfer con el que Minecraft dibuja "al vuelo" ese formato, y si siguen existiendo
    static String describeImmediate(com.mojang.blaze3d.vertex.VertexFormat format) {
        try {
            java.lang.reflect.Field f = com.mojang.blaze3d.vertex.VertexFormat.class.getDeclaredField("immediateDrawVertexBuffer");
            f.setAccessible(true);
            Object vb = f.get(format);
            if (vb == null) {
                return "sin crear";
            }
            int vbo = field(vb, "vertexBufferId");
            int ibo = field(vb, "indexBufferId");
            int vao = field(vb, "arrayObjectId");
            return "vbo " + vbo + " (" + org.lwjgl.opengl.GL15.glIsBuffer(vbo) + ") ibo " + ibo + " (" + org.lwjgl.opengl.GL15.glIsBuffer(ibo)
                    + ") vao " + vao + " (" + org.lwjgl.opengl.GL30.glIsVertexArray(vao) + ")";
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "? " + e;
        }
    }

    static int field(Object owner, String name) throws ReflectiveOperationException {
        java.lang.reflect.Field f = owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.getInt(owner);
    }

    static void shot(Minecraft mc, String name) {
        ComfysAtmosphere.LOGGER.info("[DevTests] {} ({} fps): {} | {}", name, mc.getFps(), ShadowMap.stats(), com.comfyghoster.comfysatmosphere.blur.MotionBlur.stats() + " | " + com.comfyghoster.comfysatmosphere.post.CinematicLight.stats());
        Screenshot.grab(mc.gameDirectory, "comfysatmosphere-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAtmosphere.LOGGER.info("[DevTests] {}", message.getString()));
    }
}
