package com.comfyghoster.comfystales.client;

import java.io.File;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.Races;
import com.comfyghoster.comfystales.Tattoos;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y si existe run/comfystales-tatuajes.txt. Mundo nuevo: la pestaña "Tatuajes" del creador
// (de frente y de espaldas), y luego el jugador tatuado de frente, de espaldas, de lado, con el brazo doblado, en primera persona y con
// armadura encima. Capturas en run/screenshots/comfystales-tatuajes-*.png. Luego cierra el juego
public final class DevTattooTest {
    private static int ticks = -1;
    private static int screenAt = -1;
    private static int worldAt = -1;

    // Manga tribal en el brazo derecho, tribal de pecho y hombro, dragón en la espalda, banda celta en la pierna derecha, rombos en la
    // izquierda, zigzag en el antebrazo izquierdo, rosa en el brazo izquierdo y marca en la mejilla
    private static final Tattoos SET_A = Tattoos.NONE
            .with(Tattoos.RIGHT_ARM, Tattoos.pack(6, 0, false, false))
            .with(Tattoos.CHEST, Tattoos.pack(7, 0, false, false))
            .with(Tattoos.BACK, Tattoos.pack(34, 2, false, false))
            .with(Tattoos.RIGHT_LEG, Tattoos.pack(5, 0, false, false))
            .with(Tattoos.LEFT_LEG, Tattoos.pack(13, 1, false, false))
            .with(Tattoos.LEFT_FOREARM, Tattoos.pack(12, 0, true, false))
            .with(Tattoos.LEFT_ARM, Tattoos.pack(29, 2, false, false))
            .with(Tattoos.NECK, Tattoos.pack(24, 0, false, false))
            .with(Tattoos.FACE, Tattoos.pack(1, 0, false, false));
    // Geométricos
    private static final Tattoos SET_B = Tattoos.NONE
            .with(Tattoos.RIGHT_ARM, Tattoos.pack(11, 0, false, false))
            .with(Tattoos.RIGHT_FOREARM, Tattoos.pack(2, 0, false, false))
            .with(Tattoos.LEFT_ARM, Tattoos.pack(17, 4, false, false))
            .with(Tattoos.CHEST, Tattoos.pack(26, 6, false, false))
            .with(Tattoos.BELLY, Tattoos.pack(14, 0, false, false))
            .with(Tattoos.RIGHT_LEG, Tattoos.pack(30, 3, false, false))
            .with(Tattoos.LEFT_LEG, Tattoos.pack(10, 0, false, false));

    private DevTattooTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof StoryTitleScreen)
                    && new File(mc.gameDirectory, "comfystales-tatuajes.txt").exists()) {
                com.comfyghoster.comfystales.ComfysTales.LOGGER.info("DevTattooTest: creando mundo de pruebas");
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
        if (screenAt < 0) {
            if (mc.screen instanceof CharacterScreen) {
                screenAt = ticks;
            } else if (ticks > 400) {
                mc.stop();
            }
            return;
        }
        int t = ticks - screenAt;
        if (mc.screen instanceof CharacterScreen screen && worldAt < 0) {
            if (t == 2) {
                screen.devSet(new Appearance(true, false, false, 1.0f, 0.5f, 3, 0, 0, 2, 0), Races.byId("human"), "TATTOO", 0, 200.0f);
                screen.devTattoos(SET_A, Tattoos.RIGHT_ARM, 200.0f);
            } else if (t == 14) {
                shot(mc, "creador");
            } else if (t == 16) {
                screen.devTattoos(SET_A, Tattoos.BACK, 20.0f);
            } else if (t == 30) {
                shot(mc, "creador-espalda");
            } else if (t == 32) {
                screen.devTattoos(SET_A, Tattoos.RIGHT_ARM, 200.0f);
                screen.devConfirm();
            }
            return;
        }
        if (worldAt < 0) {
            worldAt = ticks;
        }
        int w = ticks - worldAt;
        var id = mc.player.getUUID();
        if (w == 300) {
            mc.setScreen(null);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.options.hideGui = true;
            mc.options.fov().set(40);
            mc.player.setXRot(0.0f);
        }
        step(mc, w, 320, "frente", () -> ClientTattoos.onSync(id, SET_A));
        step(mc, w, 340, "espalda", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        step(mc, w, 360, "lado", () -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.player.setYRot(mc.player.getYRot() + 70.0f);
            mc.player.yBodyRot = mc.player.getYRot();
        });
        step(mc, w, 380, "brazo-doblado", () -> {
            mc.player.setYRot(mc.player.getYRot() - 70.0f);
            mc.player.yBodyRot = mc.player.getYRot();
            mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        });
        step(mc, w, 400, "geometricos-frente", () -> ClientTattoos.onSync(id, SET_B));
        step(mc, w, 420, "geometricos-espalda", () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        step(mc, w, 440, "primera-persona", () -> {
            ClientTattoos.onSync(id, SET_A);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            mc.player.setXRot(20.0f);
        });
        step(mc, w, 460, "con-armadura", () -> {
            mc.options.hideGui = true;
            mc.player.setXRot(0.0f);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if (mc.getSingleplayerServer() != null) {
                var sp = mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                if (sp != null) {
                    sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,
                            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_CHESTPLATE));
                    sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS,
                            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_LEGGINGS));
                }
            }
        });
        if (w == 500) {
            mc.stop();
        }
    }

    private static void step(Minecraft mc, int w, int at, String name, Runnable setup) {
        if (w == at) {
            setup.run();
        } else if (w == at + 10) {
            shot(mc, name);
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfystales-tatuajes-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
