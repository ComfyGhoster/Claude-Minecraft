package com.comfyghoster.comfystales.client;

import java.io.File;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.Garments;
import com.comfyghoster.comfystales.Races;
import com.comfyghoster.comfystales.ServerWardrobe;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO al lanzar el juego desde el proyecto (runClient) y si existe run/comfystales-orejas.txt. Como
// DevCreatorTest, pero para las orejas planas (CharacterEars): crea un mundo plano nuevo, prueba varios estilos de oreja en la vista previa
// de la pantalla de creación (de frente, de 3/4 y de lado), crea el personaje y lo fotografía en el mundo en tercera persona (de frente,
// de 3/4, de lado y de espaldas) y en primera persona. Al final le pone una sudadera y unos vaqueros, sin zapatos, para ver que las
// mangas largas dejan ver la mano y los pantalones el pie (herramientas/AcortarRopa.java). Capturas en run/screenshots/comfystales-orejas-*.png. Luego cierra el juego
public final class DevEarsTest {
    private static int ticks = -1;
    private static int screenAt = -1;
    // En el mundo: cuánto se gira el cuerpo respecto a la cámara (para verle de lado sin mover la cámara), o NaN si nada
    private static float turn = Float.NaN;

    private record Look(String name, Appearance appearance, String race, float yaw) {
    }

    // (custom, mujer, brazos finos, altura, músculo, piel, ojos, peinado, color de pelo, barba, orejas)
    private static final Look[] LOOKS = {
            new Look("redonda-frente", new Appearance(true, false, false, 1.0f, 0.4f, -1, 0, 0, 2, 0, 1), "human", 180.0f),
            new Look("redonda-34", new Appearance(true, false, false, 1.0f, 0.4f, -1, 0, 0, 2, 0, 1), "human", 225.0f),
            new Look("redonda-lado", new Appearance(true, false, false, 1.0f, 0.4f, -1, 0, 0, 2, 0, 1), "human", 270.0f),
            new Look("elfo-34", new Appearance(true, false, false, 1.0f, 0.4f, -1, 0, 5, 1, 0, 4), "human", 225.0f),
            new Look("elfo-lado", new Appearance(true, false, false, 1.0f, 0.4f, -1, 0, 5, 1, 0, 4), "human", 270.0f),
            new Look("elfo-frente", new Appearance(true, false, false, 1.0f, 0.4f, -1, 0, 5, 1, 0, 4), "human", 180.0f),
            new Look("caida-34", new Appearance(true, true, true, 0.95f, 0.3f, -1, 0, 8, 5, 0, 5), "human", 225.0f),
            new Look("puntiaguda-34", new Appearance(true, false, false, 1.0f, 0.4f, 4, 0, 6, 0, 0, 3), "human", 215.0f),
            new Look("pequena-34", new Appearance(true, false, false, 1.0f, 0.4f, 1, 0, 2, 7, 0, 2), "human", 225.0f),
            new Look("raza-elfo", new Appearance(true, false, false, 1.0f, 0.4f, -1, 0, 13, 6, 0, 4), "elf", 215.0f) };

    private DevEarsTest() {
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
                    && new File(mc.gameDirectory, "comfystales-orejas.txt").exists()) {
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
        if (!Float.isNaN(turn)) {
            var p = mc.player;
            p.yBodyRot = p.getYRot() + turn;
            p.yBodyRotO = p.yBodyRot;
            p.yHeadRot = p.yBodyRot;
            p.yHeadRotO = p.yBodyRot;
        }
        if (screenAt < 0) {
            if (mc.screen instanceof CharacterScreen) {
                screenAt = ticks;
            } else if (ticks > 400) {
                mc.stop();
            }
            return;
        }
        int t = ticks - screenAt;
        int index = t / 16;
        if (index < LOOKS.length && mc.screen instanceof CharacterScreen screen) {
            Look look = LOOKS[index];
            if (t % 16 == 2) {
                screen.devSet(look.appearance(), Races.byId(look.race()), "HAIR", 0, look.yaw());
            } else if (t % 16 == 12) {
                shot(mc, look.name());
            }
            return;
        }
        int after = t - LOOKS.length * 16;
        if (after == 2 && mc.screen instanceof CharacterScreen screen) {
            screen.devSet(LOOKS[0].appearance(), Races.byId("human"), "HAIR", 0, 180.0f);
            screen.devConfirm();
        } else if (after == 500) {
            if (mc.screen != null) {
                mc.setScreen(null);
            }
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.options.hideGui = true;
            mc.player.setXRot(5.0f);
        } else if (after == 515) {
            shot(mc, "mundo-frente");
        } else if (after == 520) {
            turn = 45.0f;
        } else if (after == 530) {
            shot(mc, "mundo-34");
        } else if (after == 535) {
            turn = 90.0f;
        } else if (after == 545) {
            shot(mc, "mundo-lado");
        } else if (after == 550) {
            turn = Float.NaN;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (after == 560) {
            shot(mc, "mundo-espalda");
        } else if (after == 565) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setXRot(0.0f);
        } else if (after == 575) {
            shot(mc, "primera-persona");
        } else if (after == 580) {
            // La ropa (mangas largas y pantalones largos, sin zapatos): se tienen que ver la mano y el pie
            var server = mc.getSingleplayerServer();
            var id = mc.player.getUUID();
            if (server != null) {
                server.execute(() -> {
                    var p = server.getPlayerList().getPlayer(id);
                    if (p != null) {
                        for (Garments.Garment g : new Garments.Garment[] { Garments.HOODIE, Garments.JEANS }) {
                            ServerWardrobe.wearFromHand(p, new ItemStack(g.item().get()));
                        }
                    }
                });
            }
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.player.setXRot(5.0f);
        } else if (after == 595) {
            shot(mc, "ropa-frente");
        } else if (after == 600) {
            turn = 90.0f;
        } else if (after == 610) {
            shot(mc, "ropa-lado");
        } else if (after == 615) {
            turn = Float.NaN;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (after == 625) {
            shot(mc, "ropa-espalda");
        } else if (after == 630) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setXRot(50.0f);
        } else if (after == 640) {
            shot(mc, "ropa-primera-persona");
        } else if (after == 645) {
            mc.player.setXRot(0.0f);
            mc.stop();
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfystales-orejas-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
