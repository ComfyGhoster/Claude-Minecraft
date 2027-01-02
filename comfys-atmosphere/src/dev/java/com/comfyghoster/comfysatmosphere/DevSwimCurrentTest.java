package com.comfyghoster.comfysatmosphere;

import java.util.UUID;

import com.comfyghoster.comfysatmosphere.water.ShoreWaves;
import com.comfyghoster.comfysatmosphere.water.WaterCurrent;
import com.comfyghoster.comfysatmosphere.wind.Wind;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS. Prueba "nado" (run/comfysatmosphere-nado.txt), con Comfy's Movements y Comfy's Animations en run/mods: NADAR CON CORRIENTE. En un río,
// en el mar con vendaval y entre olas de choque; en contra y a favor, despacio y rápido, y sin corriente para comparar. Cuenta los ticks que el nado se corta
final class DevSwimCurrentTest {
    private record Case(int place, boolean against, boolean fast, boolean water) {
    }

    private static final String[] PLACES = { "rio", "vendaval", "olas" };
    private static final Case[] CASES = { new Case(0, true, false, true), new Case(0, true, false, false), new Case(0, false, false, true), new Case(0, true, true, true),
            new Case(0, true, true, false), new Case(1, true, false, true), new Case(1, true, true, true), new Case(2, true, false, true), new Case(2, true, true, true),
            new Case(2, false, true, true) };
    private static final int TRAVEL = 90;
    private static final int EACH = 75;
    private static int which;
    private static int in;
    private static int place = -1;
    private static int traveling;
    private static int waited;
    private static Vec3 spot;
    private static Vec3 toward;
    private static Vec3 from;
    private static int cut;
    private static int out;
    private static double slowest;

    private DevSwimCurrentTest() {
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        var player = mc.player;
        if (which >= CASES.length) {
            mc.stop();
            return;
        }
        Case c = CASES[which];
        if (c.place != place) {
            if (traveling++ == 0) {
                keys(mc, false, false);
                Wind.forced = Wind.Event.NONE;
                Wind.forcedAngle = 0.5;
                Wind.forcedStrength = c.place == 1 ? 1.3f : c.place == 2 ? 0.9f : 0.22f;
                Config.SHORE_WAVES.set(true);
                Config.SHORE_WAVE_BLOCKS.set(true);
                onServer(server, id, p -> {
                    p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                });
                travel(server, id, c.place == 0 ? Biomes.RIVER : c.place == 1 ? Biomes.DEEP_OCEAN : Biomes.BEACH, 6000L);
            }
            if (traveling < TRAVEL || !find(mc, c.place)) {
                return;
            }
            place = c.place;
            traveling = 0;
            in = 0;
        }
        Vec3 dir = c.against ? toward.scale(-1.0) : toward;
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        if (in == 0) {
            keys(mc, false, false);
            Config.WATER_CURRENT.set(c.water && c.place != 2 ? 1.0 : 0.0);
            Config.SHORE_WAVE_PUSH.set(c.place == 2);
            onServer(server, id, p -> {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), spot.x, 61.9, spot.z, yaw, 5.0f);
            });
        }
        look(player, yaw);
        if (in >= 12) {
            keys(mc, true, c.fast && in >= 14);
        }
        if (in == 30) {
            from = player.position();
            cut = out = 0;
            slowest = 9.0;
        }
        if (in > 30) {
            if (c.fast && !player.isSwimming()) {
                cut++;
            }
            if (!player.isInWater()) {
                out++;
            }
            slowest = Math.min(slowest, new Vec3(player.getX() - player.xo, 0.0, player.getZ() - player.zo).dot(dir));
        }
        if (in == 45) {
            shot(mc, "nado-" + which);
        }
        if (++in >= EACH) {
            ComfysAtmosphere.LOGGER.info("[DevTests] nado {} {} {} {}: {} bloques/s (lo mas lento {}), nado cortado {} ticks, fuera del agua {}, orilla={} de {}", PLACES[c.place],
                    c.against ? "en contra" : "a favor", c.fast ? "rapido" : "normal", c.water ? "con corriente" : "sin corriente",
                    f(player.position().subtract(from).dot(dir) * 20.0 / (EACH - 31)), f(slowest * 20.0), cut, out, player.onGround(), EACH - 31);
            in = 0;
            which++;
        }
        if (in == 40 || in == 60) {
            Vec3 now = WaterCurrent.at(mc.level, player.getX(), player.getZ());
            ComfysAtmosphere.LOGGER.info("[DevTests] nado   caso {} tick {}: en {} {} {}, corriente {} ({}, {}), teclas {}, velocidad {}", which, in, f(player.getX()), f(player.getY()), f(player.getZ()), f(now.length() * 20.0),
                    f(now.x * 20.0), f(now.z * 20.0), player.input.forwardImpulse, f(player.getDeltaMovement().length() * 20.0));
        }
    }

    private static void look(net.minecraft.client.player.LocalPlayer player, float yaw) {
        player.setYRot(yaw);
        player.setXRot(5.0f);
    }

    private static void keys(Minecraft mc, boolean forward, boolean sprint) {
        mc.options.keyUp.setDown(forward);
        mc.options.keySprint.setDown(sprint);
    }

    // El sitio: donde más corre (con agua honda), o en la costa, mar adentro
    private static boolean find(Minecraft mc, int place) {
        Vec3 at = mc.player.position();
        if (place == 2) {
            int[] shore = ShoreWaves.offshore(at.x, at.z);
            if (shore == null) {
                return waited++ > 400;
            }
            spot = new Vec3(shore[0] + 0.5, 0.0, shore[1] + 0.5);
            toward = new Vec3(shore[2] / 100.0, 0.0, shore[3] / 100.0);
            return true;
        }
        double best = -1.0;
        for (int dx = -48; dx <= 48; dx += 4) {
            for (int dz = -48; dz <= 48; dz += 4) {
                BlockPos pos = BlockPos.containing(at.x + dx, 62, at.z + dz);
                Vec3 current = WaterCurrent.at(mc.level, pos.getX(), pos.getZ());
                if (current.length() <= best || current.lengthSqr() < 1.0e-8) {
                    continue;
                }
                Vec3 to = current.normalize();
                boolean clear = true;
                for (int k = -12; k <= 12 && clear; k++) {
                    BlockPos p = BlockPos.containing(pos.getX() + to.x * k, 62, pos.getZ() + to.z * k);
                    clear = mc.level.getFluidState(p).is(FluidTags.WATER) && mc.level.getFluidState(p.below()).is(FluidTags.WATER) && mc.level.getBlockState(p.above()).isAir();
                }
                if (clear) {
                    best = current.length();
                    spot = Vec3.atBottomCenterOf(pos);
                    toward = to;
                }
            }
        }
        if (best < 0.0) {
            ComfysAtmosphere.LOGGER.info("[DevTests] nado: sin sitio largo en {}", PLACES[place]);
            spot = at;
            toward = new Vec3(1.0, 0.0, 0.0);
        } else {
            ComfysAtmosphere.LOGGER.info("[DevTests] nado {}: corriente de {} bloques/s", PLACES[place], f(best * 20.0));
        }
        return true;
    }

    private static String f(double v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }
}
