package com.comfyghoster.comfystales.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Face;
import com.comfyghoster.comfystales.PlayerRaces;
import com.comfyghoster.comfystales.Races;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y si existe run/comfystales-caras-mc.txt. Las caras de Minecraft: láminas con las 9 (con su
// pelo, con peinados 3D, calvas, con barba y orejas, con otro tono de piel, parpadeando y hablando), la pestaña "Cara" del creador, un
// personaje con una de ellas en el mundo (de frente y en primera persona) y, tras guardar, salir y volver a entrar, otra vez.
// Capturas en run/screenshots/comfystales-caras-mc-*.png
public final class DevMinecraftFaceTest {
    private static final String[] HAIR = { "short", "quiff", "bob", "messy", "wavy", "curly", "ponytail", "long", "slicked" };
    private static int ticks = -1;
    private static int screenAt = -1;
    private static int phase;
    private static int phaseAt;
    private static String world;
    private static List<Sheet> sheets;

    record Figure(Appearance look, Face face, float yaw, String race) {
    }

    record Sheet(String name, List<Figure> figures) {
    }

    private DevMinecraftFaceTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static int style(String name) {
        return java.util.Arrays.asList(Appearance.HAIR_STYLES).indexOf(name);
    }

    private static Appearance look(boolean female, int tone, int hair, int color, int beard, int ears) {
        return new Appearance(true, female, female, 1.0f, 0.3f, tone, 0, hair, color, beard, ears);
    }

    private static boolean woman(int preset) {
        return preset == 2 || preset == 3 || preset == 6 || preset == 7 || preset == 9;
    }

    private static List<Sheet> build() {
        List<Sheet> out = new ArrayList<>();
        List<Figure> a = new ArrayList<>();
        List<Figure> b = new ArrayList<>();
        List<Figure> c = new ArrayList<>();
        for (int row = 0; row < 4; row++) {
            for (int i = 1; i <= 9; i++) {
                Face face = Face.DEFAULT.withPreset(i);
                float yaw = row % 2 == 0 ? 205.0f : row == 1 ? 180.0f : 330.0f;
                a.add(new Figure(look(woman(i), -1, row < 2 ? 0 : style(HAIR[i - 1]), 2 + i % 6, 0, 0), face, yaw, "human"));
                b.add(new Figure(row == 0 ? look(woman(i), -1, 1, 3, 0, 0)
                        : row == 1 ? look(false, -1, style("short"), 3, 2 + i % 5, 1 + i % 5)
                                : row == 2 ? look(woman(i), -1, 0, 3, 0, 0) : look(woman(i), -1, style("quiff"), 5, 0, 0),
                        face, 190.0f, row == 2 ? "elf" : "human"));
                c.add(new Figure(look(woman(i), row == 0 ? 0 : row == 1 ? 1 : row == 2 ? Appearance.SKIN_TONES.length - 1 : 3,
                        row % 2 == 0 ? 0 : style(HAIR[i - 1]), 4, 0, 0), face, 195.0f, "human"));
            }
        }
        out.add(new Sheet("nueve", a));
        out.add(new Sheet("variado", b));
        out.add(new Sheet("tonos", c));
        out.add(new Sheet("parpadeo", a));
        out.add(new Sheet("hablando", a));
        return out;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof StoryTitleScreen)
                    && new File(mc.gameDirectory, "comfystales-caras-mc.txt").exists()) {
                ticks = 0;
                // Un personaje de antes: sin el campo nuevo, igual que siempre
                Face old = Face.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"custom\":true,\"eye_style\":2,\"eye_color\":4}")).getOrThrow();
                Face oldSkin = Face.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"lashes\":false}")).getOrThrow();
                Face future = Face.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"minecraft\":77}")).getOrThrow();
                var saved = Face.CODEC.encodeStart(JsonOps.INSTANCE, Face.DEFAULT.withPreset(9)).getOrThrow();
                ComfysTales.LOGGER.info("[CARAS] antiguos {} | {} | desconocida {} | guardada {} -> {}", old, oldSkin, future.preset(), saved,
                        Face.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().preset());
                DevCreatorTest.openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            if (phase == 4 && (mc.screen instanceof TitleScreen || mc.screen instanceof StoryTitleScreen)) {
                next();
                mc.createWorldOpenFlows().openWorld(world, () -> mc.setScreen(new TitleScreen()));
            }
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        int t = ticks - phaseAt;
        switch (phase) {
            case 0 -> {
                if (mc.screen instanceof CharacterScreen) {
                    world = mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize().getFileName().toString();
                    sheets = build();
                    next();
                } else if (ticks > 400) {
                    mc.stop();
                }
            }
            case 1 -> {
                int n = random(mc) ? sheets.size() : t / 12;
                if (n >= sheets.size()) {
                    ClientFaces.devBlink = false;
                    mc.setScreen(new CharacterScreen(true));
                    next();
                } else if (t % 12 == 1) {
                    mc.setScreen(new SheetScreen(sheets.get(n)));
                    ClientFaces.devBlink = sheets.get(n).name().equals("parpadeo");
                } else if (t % 12 == 10) {
                    shot(mc, sheets.get(n).name());
                }
            }
            case 2 -> {
                if (!(mc.screen instanceof CharacterScreen screen)) {
                    return;
                }
                boolean alex = mc.getUser().getName().startsWith("Alex");
                Appearance own = look(alex, -1, 0, 3, 0, 0);
                Appearance hair = look(alex, -1, style("messy"), 4, 0, 0);
                Face custom = new Face(true, 0, 4, true, 1, 0, 0, true);
                if (random(mc)) {
                    // Con la palabra "azar" en el archivo: solo el botón "Aleatorio", pulsado de verdad ocho veces
                    if (t == 2) {
                        creator(screen, own, Face.DEFAULT, "FACE", null);
                    } else if (t >= 10 && t % 10 == 0 && t <= 80) {
                        ComfysTales.LOGGER.info("[CARAS] pulsado: {}", screen.mouseClicked(screen.width / 2.0 - 102.0, screen.height - 20.0, 0));
                    } else if (t > 10 && t % 10 == 8 && t <= 88) {
                        shot(mc, "azar-" + t / 10);
                    } else if (t == 95) {
                        mc.stop();
                    }
                    return;
                }
                if (t == 2) {
                    creator(screen, own, Face.DEFAULT, "FACE", "creador-skin");
                } else if (t == 14) {
                    creator(screen, hair, Face.DEFAULT.withPreset(5), "FACE", "creador-kai");
                } else if (t == 26) {
                    creator(screen, hair, custom, "FACE", "creador-propia");
                } else if (t == 38) {
                    creator(screen, own, Face.DEFAULT.withPreset(9), "HAIR", "creador-pelo");
                } else if (t == 50) {
                    creator(screen, own, Face.DEFAULT.withPreset(9), "BODY", "creador-cuerpo");
                } else if (t == 62) {
                    mc.getWindow().setWindowed(1708, 960);
                    mc.options.guiScale().set(4);
                    mc.resizeDisplay();
                } else if (t == 66) {
                    creator(screen, hair, custom, "FACE", "creador-chico-propia");
                    screen.devFacePart(2);
                } else if (t == 78) {
                    creator(screen, hair, Face.DEFAULT.withPreset(8), "FACE", "creador-chico-sunny");
                } else if (t == 92) {
                    creator(screen, look(alex, -1, 0, 3, 0, 0), Face.DEFAULT.withPreset(alex ? 3 : 5), "FACE", null);
                    screen.devConfirm();
                    next();
                }
                if (t % 12 == 0 && pending != null) {
                    shot(mc, pending);
                    pending = null;
                }
            }
            case 3 -> {
                inWorld(mc, t - 280, "mundo");
                if (t == 380) {
                    mc.level.disconnect();
                    mc.disconnect(new TitleScreen());
                    next();
                }
            }
            case 5 -> {
                if (t == 1) {
                    ComfysTales.LOGGER.info("[CARAS] al volver a entrar");
                }
                inWorld(mc, t - 80, "vuelta");
                if (t == 180) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static String pending;

    private static boolean random(Minecraft mc) {
        try {
            return java.nio.file.Files.readString(new File(mc.gameDirectory, "comfystales-caras-mc.txt").toPath()).contains("azar");
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static void creator(CharacterScreen screen, Appearance look, Face face, String tab, String name) {
        screen.devSet(look, Races.byId("human"), tab, 0, 195.0f);
        screen.devSetFace(face);
        pending = name;
    }

    private static void inWorld(Minecraft mc, int t, String name) {
        if (t == 0) {
            mc.setScreen(null);
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setXRot(0.0f);
            ComfysTales.LOGGER.info("[CARAS] {}: cara {} | textura {} | tono {}", name, ClientFaces.of(mc.player).preset(), mc.player.getSkin().texture(),
                    Integer.toHexString(NakedSkins.toneOf(mc.player)));
        } else if (t == 10) {
            shot(mc, name + "-primera");
        } else if (t == 12) {
            mc.setScreen(new InventoryScreen(mc.player));
        } else if (t == 22) {
            shot(mc, name + "-inventario");
        } else if (t == 24) {
            mc.setScreen(null);
            mc.options.hideGui = true;
            mc.options.fov().set(30);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        } else if (t == 50) {
            shot(mc, name + "-frente");
            ClientFaces.say(mc.player, "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", 4000);
        } else if (t == 60) {
            shot(mc, name + "-hablando");
            mc.options.fov().set(70);
        }
    }

    private static void next() {
        phase++;
        phaseAt = ticks;
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfystales-caras-mc-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }

    // Una lámina: 9 columnas (una por cara) y 4 filas. Cada figura pasa por el mismo camino que un jugador de verdad (el mixin de getSkin)
    private static final class SheetScreen extends Screen {
        private final Sheet sheet;
        private final List<RemotePlayer> players = new ArrayList<>();

        SheetScreen(Sheet sheet) {
            super(Component.literal("caras"));
            this.sheet = sheet;
        }

        @Override
        protected void init() {
            if (!players.isEmpty()) {
                return;
            }
            int id = -5000;
            for (Figure f : sheet.figures()) {
                RemotePlayer p = new RemotePlayer(Minecraft.getInstance().level, new GameProfile(UUID.randomUUID(), "x")) {
                    @Override
                    public boolean isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart part) {
                        return true;
                    }
                };
                p.setId(id--);
                ClientAppearance.setPreview(p.getUUID(), f.look());
                ClientFaces.setPreview(p.getUUID(), f.face());
                PlayerRaces.setKnown(p.getUUID(), f.race());
                if (sheet.name().equals("hablando")) {
                    ClientFaces.say(p, "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", 4000);
                }
                players.add(p);
            }
        }

        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            g.fill(0, 0, width, height, 0xFF6E7480);
            float w = width / 9.0f;
            float h = height / 4.0f;
            for (int i = 0; i < players.size(); i++) {
                RemotePlayer p = players.get(i);
                Figure f = sheet.figures().get(i);
                float cx = w * (i % 9 + 0.5f);
                float top = h * (i / 9);
                float size = Math.min(w, h) * 1.05f;
                p.yBodyRot = p.yBodyRotO = p.yHeadRot = p.yHeadRotO = p.yRotO = f.yaw();
                p.setYRot(f.yaw());
                Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
                Quaternionf camera = new Quaternionf().rotateX(-10.0f * Mth.DEG_TO_RAD);
                pose.mul(camera);
                g.enableScissor((int) (cx - w / 2) + 1, (int) top + 1, (int) (cx + w / 2) - 1, (int) (top + h) - 1);
                InventoryScreen.renderEntityInInventory(g, cx, top + size * 2.12f, size, new Vector3f(), pose, camera, p);
                g.disableScissor();
                g.drawString(font, Face.MINECRAFT[f.face().preset() - 1], (int) (cx - w / 2) + 3, (int) top + 3, 0xFFFFFFFF);
            }
        }
    }
}
