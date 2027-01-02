package com.comfyghoster.comfysatmosphere;

import java.util.UUID;

import com.comfyghoster.comfysatmosphere.water.ShoreWaves;
import com.comfyghoster.comfysatmosphere.water.WaterCurrent;
import com.comfyghoster.comfysatmosphere.wind.Wind;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS. Prueba "corriente" (run/comfysatmosphere-corriente.txt): sin tocar ninguna tecla, cuánto lleva el agua al jugador, a un objeto y a
// una barca vacía: en un río, en el mar con calma y con vendaval, y en la costa, con las olas de choque
final class DevCurrentTest {
    private static final String[] PLACES = { "rio", "mar en calma", "mar con vendaval", "costa con olas", "costa sin empuje" };
    private static final int EACH = 230;
    private static Vec3 from;
    private static Vec3 toward = Vec3.ZERO;
    private static volatile Entity item;
    private static volatile Entity boat;
    private static Vec3 itemFrom;
    private static Vec3 boatFrom;
    private static double highest;
    private static double lowest;

    private DevCurrentTest() {
    }

    // (la costa tarda en conocerse: la prueba se para hasta encontrarla)
    private static int waited;

    static void run(Minecraft mc, MinecraftServer server, UUID id, int real) {
        // (con «costa» en el archivo, solo la costa)
        int s = real - waited + (new java.io.File(mc.gameDirectory, "comfysatmosphere-corriente.txt").length() > 2 ? 3 * EACH : 0);
        int i = s / EACH;
        int in = s % EACH;
        var player = mc.player;
        if (i >= PLACES.length) {
            mc.stop();
            return;
        }
        boolean coast = i >= 3;
        if (in == 0) {
            Wind.forced = Wind.Event.NONE;
            Wind.forcedAngle = 0.5;
            Wind.forcedStrength = i == 2 ? 1.3f : i == 3 || i == 4 ? 0.9f : 0.22f;
            Config.SHORE_WAVES.set(true);
            Config.SHORE_WAVE_BLOCKS.set(true);
            Config.SHORE_WAVE_PUSH.set(i != 4);
            Config.WATER_CURRENT.set(coast ? 0.0 : 1.0);
            from = null;
            onServer(server, id, p -> {
                p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            });
            if (i != 2 && i != 4) {
                travel(server, id, i == 0 ? Biomes.RIVER : i == 1 ? Biomes.DEEP_OCEAN : Biomes.BEACH, 6000L);
            }
        } else if (in == 90) {
            // El sitio: en el río, donde más corra de por aquí; en la costa, 6 bloques mar adentro
            Vec3 at = player.position();
            toward = Vec3.ZERO;
            if (coast) {
                int[] shore = ShoreWaves.offshore(at.x, at.z);
                if (shore == null && waited < 400) {
                    waited++;
                    return;
                }
                if (shore != null) {
                    at = new Vec3(shore[0] + 0.5, 0.0, shore[1] + 0.5);
                    toward = new Vec3(shore[2] / 100.0, 0.0, shore[3] / 100.0);
                }
            } else {
                double best = -1.0;
                Vec3 found = at;
                for (int dx = -48; dx <= 48; dx += 4) {
                    for (int dz = -48; dz <= 48; dz += 4) {
                        BlockPos pos = BlockPos.containing(at.x + dx, 62, at.z + dz);
                        double speed = WaterCurrent.at(mc.level, pos.getX(), pos.getZ()).length();
                        if (speed > best && mc.level.getFluidState(pos).is(FluidTags.WATER) && mc.level.getFluidState(pos.below()).is(FluidTags.WATER)
                                && mc.level.getBlockState(pos.above()).isAir()) {
                            best = speed;
                            found = Vec3.atBottomCenterOf(pos);
                        }
                    }
                }
                at = found;
                Vec3 current = WaterCurrent.at(mc.level, at.x, at.z);
                toward = current.lengthSqr() > 0.0 ? current.normalize() : Vec3.ZERO;
                ComfysAtmosphere.LOGGER.info("[DevTests] corriente {}: {} bloques/s hacia ({}, {})", PLACES[i], f(current.length() * 20.0), f(toward.x), f(toward.z));
            }
            Vec3 there = at;
            onServer(server, id, p -> {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(p.serverLevel(), there.x, 62.2, there.z, (float) Math.toDegrees(Math.atan2(-toward.x, toward.z)), 20.0f);
                ItemEntity stick = new ItemEntity(p.serverLevel(), there.x + 1.0, 62.6, there.z, new ItemStack(Items.STICK));
                stick.setDeltaMovement(Vec3.ZERO);
                stick.setNeverPickUp();
                p.serverLevel().addFreshEntity(stick);
                Entity raft = EntityType.BOAT.create(p.serverLevel());
                raft.setPos(there.x - 2.0, 62.9, there.z);
                p.serverLevel().addFreshEntity(raft);
                item = stick;
                boat = raft;
            });
        } else if (in == 110) {
            from = player.position();
            itemFrom = item.position();
            boatFrom = boat.position();
            highest = -100.0;
            lowest = 1000.0;
        } else if (in > 110 && in <= 210) {
            highest = Math.max(highest, player.getY());
            lowest = Math.min(lowest, player.getY());
            if (in == 130 || in == 170) {
                shot(mc, "corriente-" + i + "-" + in);
            }
            if (in == 210) {
                ComfysAtmosphere.LOGGER.info("[DevTests] corriente {} en 5 s: jugador {}, objeto {}, barca {} bloques en su direccion (jugador: sube y baja {})", PLACES[i],
                        f(player.position().subtract(from).dot(toward)), f(item.position().subtract(itemFrom).dot(toward)),
                        f(boat.position().subtract(boatFrom).dot(toward)), f(highest - lowest));
                Entity stick = item;
                Entity raft = boat;
                // (en el hilo del servidor: desde este se le rompia la lista de entidades)
                server.execute(() -> {
                    stick.discard();
                    raft.discard();
                });
            }
        }
    }

    private static String f(double v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }
}
