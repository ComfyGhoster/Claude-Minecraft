package com.comfyghoster.comfystales.client;

import java.io.File;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.Garments;
import com.comfyghoster.comfystales.ModAttachments;
import com.comfyghoster.comfystales.Races;
import com.comfyghoster.comfystales.ServerWardrobe;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y si existe run/comfystales-pelo-fisica.txt. Fotografía en SECUENCIA, de perfil y siguiendo al
// jugador, el pelo largo (HairPhysics): quieto, corriendo, parando, cayendo, girando de golpe, agachado, mirando arriba y mirando abajo; con
// melena, coleta alta y trenzas, y con abrigo, pechera y casco. Capturas en run/screenshots/comfystales-fisica-*.png
public final class DevHairMoveTest {
    // (con "elfo" en el archivo: solo melena, primero con el manto del Elfo y luego con élitros, y al final la primera persona)
    private static boolean elf;
    private static final String[] STYLES = { "long", "high_ponytail", "braids", "painted_long" };
    private static final String[] ACTS = { "quieto", "corriendo", "parando", "cayendo", "girando", "agachado", "arriba", "abajo" };
    private static final int[][] SHOTS = { { 20, 30 }, { 6, 14, 22, 30 }, { 1, 4, 8, 14 }, { 6, 12, 18, 23, 26, 32 }, { 1, 3, 6, 10, 18 }, { 6, 16, 26 },
            { 4, 12, 28 }, { 4, 12, 28 } };
    private static final int ACT = 36;
    private static int ticks = -1;
    private static int screenAt = -1;
    private static int worldAt = -1;
    private static ArmorStand camera;

    private DevHairMoveTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static Appearance look(int i) {
        if (elf) {
            i = 0;
        }
        return DevHairTest.look(i != 2, java.util.Arrays.asList(Appearance.HAIR_STYLES).indexOf(STYLES[i]), new int[] { 7, 5, 4, 8 }[i], 0, 0);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof StoryTitleScreen) && new File(mc.gameDirectory, "comfystales-pelo-fisica.txt").exists()) {
                ticks = 0;
                elf = new File(mc.gameDirectory, "comfystales-pelo-fisica.txt").length() > 0;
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
        if (screenAt < 0) {
            if (mc.screen instanceof CharacterScreen screen) {
                screenAt = ticks;
                screen.devSet(look(0), Races.byId(elf ? "elf" : "human"), "HAIR", 0, 200.0f);
            } else if (ticks > 400) {
                mc.stop();
            }
            return;
        }
        int inScreen = ticks - screenAt;
        if (inScreen <= 60 && mc.screen instanceof CharacterScreen screen) {
            // En el creador: se gira el muñeco de golpe (como arrastrándolo) y se para
            if (inScreen >= 30 && inScreen <= 36) {
                screen.devSet(look(0), Races.byId(elf ? "elf" : "human"), "HAIR", 0, 200.0f + (inScreen - 29) * 25.0f);
            }
            if (inScreen == 28 || inScreen == 33 || inScreen == 37 || inScreen == 41 || inScreen == 58) {
                shot(mc, "creador-" + inScreen);
            }
            if (inScreen == 60) {
                screen.devConfirm();
            }
            return;
        }
        var server = mc.getSingleplayerServer();
        var id = player.getUUID();
        if (worldAt < 0) {
            if (inScreen > 510) {
                worldAt = ticks;
                mc.setScreen(null);
                mc.options.hideGui = true;
                mc.options.fov().set(45);
                mc.options.gamma().set(1.0);
                mc.options.particles().set(ParticleStatus.MINIMAL);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                camera = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
                camera.setInvisible(true);
                camera.setNoGravity(true);
                camera.setPos(player.position());
                mc.level.addEntity(camera);
                mc.setCameraEntity(camera);
            }
            return;
        }
        int t = ticks - worldAt - 1;
        int run = t / (ACT * ACTS.length + 10);
        int local = t % (ACT * ACTS.length + 10) - 10;
        if (elf && run >= 2) {
            // Primera persona: quieto, corriendo y mirando abajo y arriba (el pelo no puede tapar la vista)
            if (run > 2 || local > 110) {
                mc.options.keyUp.setDown(false);
                mc.stop();
                return;
            }
            mc.setCameraEntity(player);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            boolean go = local > 30 && local < 60;
            mc.options.keyUp.setDown(go);
            mc.options.keySprint.setDown(go);
            player.setXRot(local < 60 ? 0.0f : local < 85 ? 70.0f : -70.0f);
            if (local == 25 || local == 50 || local == 63 || local == 80 || local == 88 || local == 105) {
                shot(mc, "primera-" + local);
            }
            return;
        }
        if (run >= STYLES.length) {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            mc.options.keyShift.setDown(false);
            mc.setCameraEntity(player);
            mc.stop();
            return;
        }
        if (local == -10) {
            ClientAppearance.setPreview(id, look(run));
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                var data = ServerWardrobe.dataOf(p);
                for (Garments.Slot slot : Garments.Slot.values()) {
                    data = data.takeOff(slot);
                }
                p.setData(ModAttachments.WARDROBE, data);
                p.setItemSlot(EquipmentSlot.CHEST, elf && run == 1 ? new ItemStack(Items.ELYTRA) : run == 2 ? new ItemStack(Items.IRON_CHESTPLATE) : ItemStack.EMPTY);
                p.setItemSlot(EquipmentSlot.HEAD, run == 2 ? new ItemStack(Items.IRON_HELMET) : ItemStack.EMPTY);
                if (run != 2 && !(elf && run == 1)) {
                    ServerWardrobe.wearFromHand(p, new ItemStack((elf ? Garments.ELF_MANTLE : run == 0 ? Garments.LINEN_SHIRT : run == 1 ? Garments.WAYFARER_COAT : Garments.HOODIE).item().get()));
                }
                ServerWardrobe.wearFromHand(p, new ItemStack(Garments.JEANS.item().get()));
                ServerWardrobe.wearFromHand(p, new ItemStack(Garments.LEATHER_BOOTS.item().get()));
            });
        }
        int act = Math.max(0, local) / ACT;
        int in = Math.max(0, local) % ACT;
        String name = ACTS[act];
        if (in == 0 && !name.equals("parando")) {
            teleport(server, id, 0.0);
        }
        boolean running = name.equals("corriendo") || name.equals("parando") && in == 0;
        mc.options.keyUp.setDown(running);
        mc.options.keySprint.setDown(running);
        mc.options.keyShift.setDown(name.equals("agachado"));
        if (running) {
            player.zza = 1.0f;
            player.setSprinting(true);
        }
        if (name.equals("cayendo") && in == 2) {
            teleport(server, id, 22.0);
        }
        float yaw = name.equals("girando") && in >= 1 ? 170.0f : 0.0f;
        float pitch = name.equals("arriba") ? -75.0f : name.equals("abajo") ? 75.0f : 0.0f;
        player.setYRot(yaw);
        player.setXRot(pitch);
        if (name.equals("girando")) {
            player.yHeadRot = yaw;
            player.yBodyRot = yaw;
        }
        camera.setOldPosAndRot();
        camera.setPos(player.getX() + 3.0, player.getY() + 1.15 - camera.getEyeHeight(), player.getZ());
        camera.setYRot(90.0f);
        camera.setXRot(0.0f);
        camera.yRotO = 90.0f;
        camera.xRotO = 0.0f;
        camera.setYHeadRot(90.0f);
        if (local >= 0) {
            for (int at : SHOTS[act]) {
                if (in == at) {
                    shot(mc, (elf ? run == 0 ? "manto" : "elitros" : STYLES[run]) + "-" + act + name + "-" + (at < 10 ? "0" : "") + at);
                }
            }
        }
    }

    private static void teleport(net.minecraft.server.MinecraftServer server, java.util.UUID id, double up) {
        server.execute(() -> {
            var p = server.getPlayerList().getPlayer(id);
            p.setHealth(p.getMaxHealth());
            p.setInvulnerable(true);
            p.teleportTo(p.serverLevel(), 0.5, -60.0 + up, 0.5, 0.0f, 0.0f);
        });
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfystales-fisica-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
