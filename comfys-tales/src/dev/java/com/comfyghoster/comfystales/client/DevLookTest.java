package com.comfyghoster.comfystales.client;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfystales-aspecto.txt): la pausa con el muñeco y los iconos (uno a uno, como con el ratón encima), y "Personalizar": traer dos skins (de las del
// propio juego, copiadas a un archivo), ponérsela con su ropa, ocultar el casco, acercar y girar; y cómo queda en el mundo. Comprueba también lo que llega al servidor
public final class DevLookTest {
    private static int ticks = -1;
    private static boolean world;

    private DevLookTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!new File(mc.gameDirectory, "comfystales-aspecto.txt").exists()) {
            return;
        }
        if (!world) {
            if (mc.screen != null && mc.getOverlay() == null && mc.level == null) {
                world = true;
                mc.options.pauseOnLostFocus = false;
                DevCreatorTest.openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        int s = ticks - 60;
        if (s < 0) {
            if (mc.screen != null && ticks > 3) {
                mc.setScreen(null);
            }
            return;
        }
        try {
            step(mc, s);
        } catch (Exception e) {
            ComfysTales.LOGGER.error("[DevLookTest] fallo", e);
            mc.stop();
        }
    }

    private static Path sample(Minecraft mc, String name) throws Exception {
        Path file = Files.createTempFile(name + "-", ".png");
        Path named = file.resolveSibling(name + ".png");
        try (var in = mc.getResourceManager().getResourceOrThrow(ResourceLocation.withDefaultNamespace("textures/entity/player/" + (name.equals("noor") ? "slim/" : "wide/") + name + ".png")).open()) {
            Files.write(named, in.readAllBytes());
        }
        Files.deleteIfExists(file);
        return named;
    }

    private static void step(Minecraft mc, int s) throws Exception {
        if (s == 0) {
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
            });
        } else if (s == 20) {
            mc.setScreen(new PauseScreen(true));
        } else if (s == 55) {
            shot(mc, "pausa");
        } else if (s == 60 || s == 72 || s == 84) {
            // (una opción distinta cada vez, a mitad de su animación)
            int index = (s - 60) / 12 * 3 + 2;
            int i = 0;
            for (GuiEventListener child : mc.screen.children()) {
                if (child instanceof TalesPause.MenuButton && i++ == index) {
                    mc.screen.setFocused(child);
                }
            }
        } else if (s == 70 || s == 82 || s == 94) {
            shot(mc, "pausa-icono-" + s);
        } else if (s == 96) {
            mc.setScreen(new PersonalizeScreen(mc.screen));
        } else if (s == 120) {
            shot(mc, "menu");
            PersonalizeScreen screen = (PersonalizeScreen) mc.screen;
            screen.devChoose(sample(mc, "ari"));
            screen.devChoose(sample(mc, "noor"));
        } else if (s == 135) {
            ((PersonalizeScreen) mc.screen).devPress("option:helmet");
        } else if (s == 145) {
            shot(mc, "menu-noor");
            PersonalizeScreen screen = (PersonalizeScreen) mc.screen;
            screen.devPress("skin:ari");
            screen.devPress("option:chest");
            screen.mouseScrolled(mc.screen.width / 2.0, 50, 0, 5);
        } else if (s == 165) {
            shot(mc, "menu-ari-cerca");
            PersonalizeScreen screen = (PersonalizeScreen) mc.screen;
            screen.devPress("wear");
            ComfysTales.LOGGER.info("[DevLookTest] {}", screen.devState());
        } else if (s == 175) {
            shot(mc, "menu-puesta");
            mc.setScreen(null);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        } else if (s == 190) {
            shot(mc, "mundo");
            boolean helmet = !mc.player.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
            ComfysTales.LOGGER.info("[DevLookTest] skin en el mundo {} modelo {} casco en el inventario {} armadura {}", mc.player.getSkin().texture(), mc.player.getSkin().model(), helmet,
                    mc.player.getArmorValue());
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        } else if (s == 205) {
            shot(mc, "primera");
            // Lo que vería otro: un jugador que llega con el aspecto que reparte el servidor
            var other = new net.minecraft.client.player.RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes("otro".getBytes()), "Alex9"));
            other.setId(987654);
            var look = mc.player.getLookAngle();
            other.moveTo(mc.player.getX() + look.x * 3, mc.player.getY(), mc.player.getZ() + look.z * 3, mc.player.getYRot() + 180.0f, 0.0f);
            other.yBodyRot = other.yBodyRotO = other.yHeadRot = other.yHeadRotO = other.getYRot();
            mc.level.addEntity(other);
            ClientLooks.onSync(other.getUUID(), new com.comfyghoster.comfystales.Look(SkinFiles.read(SkinWardrobe.folder().resolve("noor.png")), true, true, 0));
        } else if (s == 220) {
            shot(mc, "otro-jugador");
        } else if (s == 226) {
            // (se deja como estaba: las skins de la prueba son copias suyas)
            SkinWardrobe.reload();
            for (var skin : java.util.List.copyOf(SkinWardrobe.skins())) {
                SkinWardrobe.remove(skin);
            }
            SkinWardrobe.wear("", false, 0);
            mc.stop();
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "aspecto-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
