package com.comfyghoster.comfyscombat.client;

import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.StuckTrident;
import com.comfyghoster.comfyscombat.ThrownMace;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscombat-tridente.txt): tridentes lanzados a un TECHO (y tirado con un mazo lanzado) y a una PARED (que se suelta solo a los 15 s).
// Apunta cuándo se clavan, se sueltan y caen, en el servidor y en el cliente, y hace capturas del rastro y la baliza (de día y de noche)
public final class DevTridentTest {
    private static int ticks = -1;
    private static int roof = -1;
    private static int wall = -1;
    private static final String[] last = { "", "", "", "" };

    private DevTridentTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null
                    && new File(mc.gameDirectory, "comfyscombat-tridente.txt").exists()) {
                ticks = 0;
                DevFastTest.openWorld(mc, "comfyscombat-tridente");
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        if (ticks >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        int s = ticks - 60;
        if (s < 0) {
            return;
        }
        var server = mc.getSingleplayerServer();
        try {
            if (java.nio.file.Files.readString(new File(mc.gameDirectory, "comfyscombat-tridente.txt").toPath()).startsWith("luz")) {
                glowShots(mc, s);
                return;
            }
        } catch (java.io.IOException e) {
            return;
        }
        // (con "nunca" dentro del archivo: solo si desaparece con el tiempo y si vuelve del vacío)
        if (new File(mc.gameDirectory, "comfyscombat-tridente.txt").length() > 2) {
            forever(mc, s);
            return;
        }
        if (s == 0) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
                var level = p.serverLevel();
                p.setInvulnerable(true);
                BlockPos.betweenClosed(-3, -49, 1, 4, -49, 9).forEach(b -> level.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState()));
                BlockPos.betweenClosed(10, -60, -4, 10, -50, 6).forEach(b -> level.setBlockAndUpdate(b, Blocks.STONE_BRICKS.defaultBlockState()));
                p.teleportTo(level, 0.5, -60.0, 0.5, -20.0f, -60.0f);
            });
        } else if (s == 30) {
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
                roof = throwAt(p, -62.0f, 0.0f);
                wall = throwAt(p, -28.0f, -90.0f);
            });
        } else if (s == 36 || s == 42 || s == 75) {
            shot(mc, "techo-" + s);
        } else if (s == 78) {
            mc.player.setYRot(-90.0f);
            mc.player.setXRot(-25.0f);
        } else if (s == 86) {
            shot(mc, "pared");
            mc.player.setYRot(0.0f);
            mc.player.setXRot(-50.0f);
        } else if (s == 100) {
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
                if (p.serverLevel().getEntity(roof) instanceof ThrownTrident t) {
                    Vec3 to = StuckTrident.tail(t).subtract(p.getEyePosition()).normalize();
                    p.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
                    p.setXRot((float) -Math.toDegrees(Math.asin(to.y)) - 3.0f);
                    p.serverLevel().addFreshEntity(ThrownMace.shoot(p, new ItemStack(Items.MACE), -1, true));
                }
            });
        } else if (s == 106 || s == 110 || s == 116) {
            shot(mc, "mazazo-" + s);
        } else if (s == 150) {
            mc.player.setXRot(10.0f);
            server.execute(() -> server.overworld().setDayTime(18000L));
        } else if (s == 165) {
            shot(mc, "suelo-noche");
            mc.player.setYRot(-90.0f);
            mc.player.setXRot(-20.0f);
        } else if (s == 180) {
            shot(mc, "pared-noche");
        } else if (s == 322 || s == 328) {
            shot(mc, "suelta-" + s);
        } else if (s == 390) {
            mc.stop();
        }
        if (s > 30) {
            server.execute(() -> {
                note(0, "techo SERVIDOR", server.overworld().getEntity(roof));
                note(1, "pared SERVIDOR", server.overworld().getEntity(wall));
            });
            note(2, "techo cliente", mc.level.getEntity(roof));
            note(3, "pared cliente", mc.level.getEntity(wall));
        }
    }

    // (con "luz" dentro del archivo: el resplandor en el techo y en la pared, de día y de noche, de cerca y de lejos)
    private static void glowShots(Minecraft mc, int s) {
        var server = mc.getSingleplayerServer();
        if (s == 0) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
                var level = p.serverLevel();
                BlockPos.betweenClosed(-5, -54, 1, 6, -54, 14).forEach(b -> level.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState()));
                BlockPos.betweenClosed(7, -60, 1, 7, -54, 14).forEach(b -> level.setBlockAndUpdate(b, Blocks.STONE_BRICKS.defaultBlockState()));
                p.teleportTo(level, 0.5, -60.0, -2.5, 0.0f, 0.0f);
            });
        } else if (s == 20) {
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
                roof = throwAt(p, -30.0f, 5.0f);
                wall = throwAt(p, -6.0f, -45.0f);
            });
            mc.player.setYRot(-18.0f);
            mc.player.setXRot(-14.0f);
        } else if (s == 50) {
            shot(mc, "luz-dia");
            server.execute(() -> server.overworld().setDayTime(18000L));
        } else if (s == 75) {
            shot(mc, "luz-noche");
            server.execute(() -> server.getPlayerList().getPlayer(mc.player.getUUID()).teleportTo(server.overworld(), -6.5, -60.0, -26.5, -18.0f, -6.0f));
        } else if (s == 100) {
            shot(mc, "luz-lejos");
            mc.stop();
        }
    }

    private static int copy;
    private static int abyss;

    private static void forever(Minecraft mc, int s) {
        var server = mc.getSingleplayerServer();
        if (s == 0 || s == 30 || s == 80) {
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
                var level = p.serverLevel();
                try {
                    if (s == 0) {
                        roof = throwAt(p, 30.0f, 0.0f);
                        copy = throwAt(p, 30.0f, 90.0f);
                        ((ThrownTrident) level.getEntity(copy)).pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.CREATIVE_ONLY;
                        abyss = throwAt(p, 30.0f, 180.0f);
                        level.getEntity(abyss).setPos(p.getX(), -140.0, p.getZ());
                    } else if (s == 30) {
                        // (como si llevaran casi un minuto)
                        var life = net.minecraft.world.entity.projectile.AbstractArrow.class.getDeclaredField("life");
                        life.setAccessible(true);
                        life.setInt(level.getEntity(roof), 1190);
                        life.setInt(level.getEntity(copy), 1190);
                    } else {
                        ComfysCombat.LOGGER.info("[DevTridentTest] tras un minuto: el del jugador {} | la copia {} | el del vacio {} y en el inventario {}",
                                level.getEntity(roof) != null ? "SIGUE" : "BORRADO", level.getEntity(copy) != null ? "sigue" : "borrada",
                                level.getEntity(abyss) != null ? "sigue" : "recogido", p.getInventory().countItem(Items.TRIDENT));
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    ComfysCombat.LOGGER.error("[DevTridentTest] fallo", e);
                }
            });
        } else if (s > 100) {
            mc.stop();
        }
    }

    private static int throwAt(ServerPlayer p, float pitch, float yaw) {
        ThrownTrident t = new ThrownTrident(p.level(), p, new ItemStack(Items.TRIDENT));
        t.shootFromRotation(p, pitch, yaw, 0.0f, 2.5f, 0.0f);
        p.serverLevel().addFreshEntity(t);
        return t.getId();
    }

    // (solo cuando cambia)
    private static void note(int slot, String name, Entity e) {
        String now = e instanceof StuckTrident t ? (t.comfyscombat$stuck() ? "clavado en " + t.comfyscombat$face() : "suelto") : "no esta";
        if (!now.equals(last[slot])) {
            last[slot] = now;
            ComfysCombat.LOGGER.info("[DevTridentTest] t={} {}: {} {}", ticks - 60, name, now, e == null ? "" : String.format("%.1f %.1f %.1f brilla=%s", e.getX(), e.getY(), e.getZ(), e.isCurrentlyGlowing()));
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "tridente-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
