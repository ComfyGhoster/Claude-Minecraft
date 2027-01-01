package com.comfyghoster.comfystales.client;

import java.io.File;
import java.util.Locale;

import org.joml.Vector3f;

import com.comfyghoster.comfyscore.api.client.WorldWind;
import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Garments;
import com.comfyghoster.comfystales.Races;
import com.comfyghoster.comfystales.ServerWardrobe;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA DEL VIENTO (run/comfystales-viento.txt, con Comfy's Atmosphere, Sodium y Comfy's Animations en run/mods): un elfo de pelo largo y manto
// junto a una bandera y una hoguera, en calma, en un vendaval, en PAUSA (dos fotos separadas: tienen que ser iguales), detrás de un muro y bajo
// techo. En el registro, a qué velocidad va el aire en cada sitio
public final class DevWindTest {
    private static int ticks = -1;
    private static int worldAt = -1;
    private static ArmorStand camera;
    private static double frozen;

    private DevWindTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void event(String name) {
        try {
            Class<?> type = Class.forName("com.comfyghoster.comfysatmosphere.wind.Wind$Event");
            // (de cara al jugador, que mira al sur: de perfil a la cámara)
            Class.forName("com.comfyghoster.comfysatmosphere.wind.Wind").getField("forcedAngle").setDouble(null, -Math.PI / 2.0);
            Class.forName("com.comfyghoster.comfysatmosphere.wind.Wind").getField("forced").set(null, type.getField(name).get(null));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof StoryTitleScreen) && new File(mc.gameDirectory, "comfystales-viento.txt").exists()) {
                ticks = 0;
                DevCreatorTest.openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        var player = mc.player;
        var server = mc.getSingleplayerServer();
        var id = player.getUUID();
        Appearance look = DevHairTest.look(true, java.util.Arrays.asList(Appearance.HAIR_STYLES).indexOf("long"), 7, 0, 0);
        if (worldAt < 0) {
            if (mc.screen instanceof CharacterScreen screen) {
                screen.devSet(look, Races.byId("elf"), "HAIR", 0, 200.0f);
                screen.devConfirm();
                worldAt = ticks + 60;
            } else if (ticks > 400) {
                worldAt = ticks;
            }
            return;
        }
        int t = ticks - worldAt;
        if (t < 0) {
            return;
        }
        if (t < 140 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t == 2) {
            mc.options.hideGui = true;
            mc.options.fov().set(45);
            ClientAppearance.setPreview(id, look);
            event("NONE");
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                var level = p.serverLevel();
                level.setDayTime(5000L);
                p.setInvulnerable(true);
                p.teleportTo(level, 0.5, -60.0, 0.5, 0.0f, 0.0f);
                level.setBlockAndUpdate(new BlockPos(-2, -60, 2), Blocks.RED_BANNER.defaultBlockState().setValue(net.minecraft.world.level.block.BannerBlock.ROTATION, 8));
                level.setBlockAndUpdate(new BlockPos(-3, -60, 1), Blocks.CAMPFIRE.defaultBlockState());
                ServerWardrobe.wearFromHand(p, new ItemStack(Garments.ELF_MANTLE.item().get()));
            });
            camera = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
            camera.setInvisible(true);
            camera.setNoGravity(true);
            camera.setPos(3.4, -58.7 - camera.getEyeHeight(), -2.4);
            camera.setYRot(45.0f);
            camera.yRotO = 45.0f;
            camera.setYHeadRot(45.0f);
            mc.level.addEntity(camera);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setCameraEntity(camera);
        }
        // (siempre de perfil a la cámara)
        player.setYRot(0.0f);
        player.yBodyRot = player.yHeadRot = 0.0f;
        switch (t) {
            case 70 -> shot(mc, "1-calma");
            case 71 -> event("GALE");
            case 130, 136, 142 -> shot(mc, "2-vendaval-" + t);
            case 145 -> mc.setScreen(new PauseScreen(false));
            case 150 -> {
                frozen = WorldWind.seconds();
                shot(mc, "3-pausa-a");
            }
            case 190 -> {
                ComfysTales.LOGGER.info("[DevWindTest] en pausa={} el reloj del viento avanzo {} s", mc.isPaused(), WorldWind.seconds() - frozen);
                shot(mc, "3-pausa-b");
            }
            case 192 -> mc.setScreen(null);
            case 196 -> shot(mc, "4-sigue");
            case 200 -> server.execute(() -> {
                // Un muro rodeándolo (menos por el lado de la cámara), sin techo
                for (int a = -2; a <= 2; a++) {
                    for (int y = -60; y < -56; y++) {
                        for (BlockPos p : new BlockPos[] { new BlockPos(a, y, -2), new BlockPos(a, y, 2), new BlockPos(-1, y, a), new BlockPos(7, y, a) }) {
                            server.overworld().setBlockAndUpdate(p, Blocks.STONE_BRICKS.defaultBlockState());
                        }
                    }
                }
            });
            case 250 -> shot(mc, "5-muro");
            case 251 -> server.execute(() -> {
                for (int x = -1; x <= 7; x++) {
                    for (int z = -2; z <= 2; z++) {
                        server.overworld().setBlockAndUpdate(new BlockPos(x, -56, z), Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
            });
            case 300 -> shot(mc, "6-techo");
            case 305 -> {
                mc.setCameraEntity(player);
                mc.stop();
            }
            default -> {
            }
        }
    }

    private static void shot(Minecraft mc, String name) {
        Vector3f air = WorldWind.at(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(), new Vector3f());
        ComfysTales.LOGGER.info(String.format(Locale.ROOT, "[DevWindTest] %s: aire %.2f bloques/s (%.1f, %.1f) capa %.2f", name, air.length(), air.x, air.z,
                Math.hypot(mc.player.xCloak - mc.player.getX(), mc.player.zCloak - mc.player.getZ())));
        Screenshot.grab(mc.gameDirectory, "comfystales-viento-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
