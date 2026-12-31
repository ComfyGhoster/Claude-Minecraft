package com.comfyghoster.comfystales.client;

import java.io.File;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.Face;
import com.comfyghoster.comfystales.Races;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y si existe run/comfystales-caras.txt. Mundo nuevo, la pestaña "Cara" del creador
// (captura), crea el personaje y, de frente y con mucho zoom, fotografía la cara: propia (neutral, hablando, parpadeo y cada expresión)
// y la de la skin (hablando y parpadeando). Capturas en run/screenshots/comfystales-caras-*.png. Luego cierra el juego
public final class DevFaceTest {
    private static int ticks = -1;
    private static int screenAt = -1;
    private static int worldAt = -1;

    private static final Face CUSTOM = new Face(true, 0, 4, true, 1, 0, 0, true);

    private DevFaceTest() {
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
                    && new File(mc.gameDirectory, "comfystales-caras.txt").exists()) {
                com.comfyghoster.comfystales.ComfysTales.LOGGER.info("DevFaceTest: creando mundo de pruebas");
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
        if (ticks % 40 == 0) {
            com.comfyghoster.comfystales.ComfysTales.LOGGER.info("DevFaceTest t={} screen={}", ticks, mc.screen);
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
        if (mc.screen instanceof CharacterScreen screen && worldAt < 0) {
            if (t == 2) {
                screen.devSet(new Appearance(true, false, false, 1.0f, 0.4f, -1, 0, 0, 2, 0), Races.byId("human"), "FACE", 0, 180.0f);
                screen.devSetFace(CUSTOM);
            } else if (t == 14) {
                shot(mc, "creador");
            } else if (t == 16) {
                screen.devFacePart(1);
            } else if (t == 26) {
                shot(mc, "creador-boca");
            } else if (t == 28) {
                screen.devFacePart(2);
            } else if (t == 38) {
                shot(mc, "creador-probar");
            } else if (t == 42) {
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
            mc.options.fov().set(30);
            mc.player.setXRot(0.0f);
            ClientFaces.onSync(id, CUSTOM);
        }
        step(mc, w, 320, "propia-neutral", () -> {
        });
        step(mc, w, 340, "propia-hablando", () -> ClientFaces.say(mc.player, "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", 4000));
        step(mc, w, 360, "propia-parpadeo", () -> {
            ClientFaces.say(mc.player, null, 1);
            ClientFaces.devBlink = true;
        });
        ClientFaces.Expression[] list = { ClientFaces.Expression.ANGRY, ClientFaces.Expression.FEAR, ClientFaces.Expression.HAPPY,
                ClientFaces.Expression.PAIN, ClientFaces.Expression.SURPRISE, ClientFaces.Expression.TIRED };
        for (int i = 0; i < list.length; i++) {
            ClientFaces.Expression e = list[i];
            step(mc, w, 380 + i * 20, "propia-" + e.name().toLowerCase(), () -> {
                ClientFaces.devBlink = false;
                ClientFaces.forceExpression(id, e);
            });
        }
        step(mc, w, 520, "estilo-grandes", () -> {
            ClientFaces.forceExpression(id, null);
            ClientFaces.onSync(id, new Face(true, 1, 3, true, 2, 3, 1, true));
        });
        step(mc, w, 540, "skin-hablando", () -> {
            ClientFaces.onSync(id, Face.DEFAULT);
            ClientFaces.say(mc.player, "oooooooooooooooooooooooooooooooooooooo", 4000);
        });
        step(mc, w, 560, "skin-parpadeo", () -> {
            ClientFaces.say(mc.player, null, 1);
            ClientFaces.devBlink = true;
        });
        if (w == 600) {
            mc.stop();
        }
    }

    // A los "at" ticks hace "setup" y 8 ticks después saca la foto
    private static void step(Minecraft mc, int w, int at, String name, Runnable setup) {
        if (w == at) {
            setup.run();
        } else if (w == at + 8) {
            shot(mc, name);
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfystales-caras-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
