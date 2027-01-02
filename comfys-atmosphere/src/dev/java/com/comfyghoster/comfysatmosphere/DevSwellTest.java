package com.comfyghoster.comfysatmosphere;

import java.util.UUID;

import com.comfyghoster.comfysatmosphere.water.Swell;
import com.comfyghoster.comfysatmosphere.wind.Wind;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS. Prueba "oleaje" (run/comfysatmosphere-oleaje.txt): las olas de agua con volumen en mar abierto, en calma, con viento y en tormenta; un barco
// vacío, animales y objetos flotando; en barca desde los ojos y desde fuera; y nadando. Apunta lo que sube y baja cada cosa
final class DevSwellTest {
    private static final float[] WIND = { 1.2f, 1.2f };
    private static final String[] NAMES = { "realista", "pixel" };
    private static final int EACH = 150;
    private static Vec3 spot;
    private static float yaw;
    private static double low;
    private static double high;
    private static double gap;
    private static double turn;
    private static float[] angles;
    private static float[] before;

    private DevSwellTest() {
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            Wind.forced = Wind.Event.NONE;
            Wind.forcedAngle = 0.5;
            Wind.forcedStrength = WIND[0];
            onServer(server, id, p -> {
                p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            });
            travel(server, id, Biomes.DEEP_OCEAN, 4000L);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles.class,
                    e -> angles = new float[] { e.getPitch(), e.getRoll() });
        }
        if (s < 90) {
            return;
        }
        if (s == 90) {
            spot = new Vec3(mc.player.getX(), 62.5, mc.player.getZ());
            Vec3 dir = Wind.direction(mc.level, 1.0f);
            yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)) + 60.0f;
        }
        int i = (s - 90) / EACH;
        int in = (s - 90) % EACH;
        if (i >= WIND.length) {
            mc.stop();
            return;
        }
        String name = NAMES[i];
        if (in == 0) {
            low = 9.0;
            high = -9.0;
            gap = 0.0;
            turn = 0.0;
            Wind.forcedStrength = WIND[i];
            Config.WATER_STYLE.set(i == 0 ? Config.WaterStyle.REALISTIC : Config.WaterStyle.PIXEL);
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            onServer(server, id, p -> {
                var level = p.serverLevel();
                level.setWeatherParameters(0, 6000, true, true);
                p.stopRiding();
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.setDeltaMovement(Vec3.ZERO);
                p.teleportTo(level, spot.x, 64.5, spot.z, yaw, 14.0f);
                level.getEntities(p, p.getBoundingBox().inflate(60.0), e -> true).forEach(Entity::discard);
                Vec3 ahead = Vec3.directionFromRotation(0.0f, yaw);
                Vec3 side = Vec3.directionFromRotation(0.0f, yaw + 90.0f);
                Boat boat = new Boat(level, spot.x + ahead.x * 6.0, 62.6, spot.z + ahead.z * 6.0);
                boat.setYRot(yaw + 50.0f);
                level.addFreshEntity(boat);
                for (int k = 0; k < 3; k++) {
                    Entity mob = (k == 0 ? EntityType.COW : k == 1 ? EntityType.PIG : EntityType.ZOMBIE).create(level);
                    double out = 7.0 + k * 2.5;
                    double right = (k - 1) * 4.5 + 2.0;
                    mob.moveTo(spot.x + ahead.x * out + side.x * right, 62.3, spot.z + ahead.z * out + side.z * right, yaw + 90.0f, 0.0f);
                    level.addFreshEntity(mob);
                }
                for (int k = 0; k < 4; k++) {
                    level.addFreshEntity(new ItemEntity(level, spot.x + ahead.x * 3.5 + side.x * (k - 1.5), 62.8, spot.z + ahead.z * 3.5 + side.z * (k - 1.5), new ItemStack(Items.BARREL)));
                }
            });
        }
        mc.player.setXRot(in < 50 ? 14.0f : 6.0f);
        if (in < 50) {
            mc.player.setYRot(yaw);
            if (in == 25 || in == 46) {
                shot(mc, "oleaje-" + name + "-fuera-" + in);
            }
        }
        // En barca: desde los ojos y desde fuera
        if (in == 50) {
            onServer(server, id, p -> {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.serverLevel().getEntitiesOfClass(Boat.class, p.getBoundingBox().inflate(40.0)).stream().findFirst().ifPresent(b -> p.startRiding(b, true));
            });
        }
        if (in == 78) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (in == 74 || in == 90 || in == 99) {
            shot(mc, "oleaje-" + name + "-barca-" + in);
        }
        // Nadando
        if (in == 100) {
            onServer(server, id, p -> {
                p.stopRiding();
                p.teleportTo(p.serverLevel(), spot.x, 61.9, spot.z, yaw, 6.0f);
            });
        }
        if (in >= 104) {
            mc.options.keyUp.setDown(in < 146);
        }
        if (in == 126) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (in == 112 || in == 122 || in == 132 || in == 145) {
            shot(mc, "oleaje-" + name + "-nado-" + in);
        }
        if (in > 10) {
            double lift = Swell.lift(mc.player, 1.0f);
            low = Math.min(low, lift);
            high = Math.max(high, lift);
            if (in > 120) {
                gap = Math.max(gap, Math.abs(lift - Swell.height(mc.level, mc.player.getX(), mc.player.getZ())));
            }
            float[] now = angles;
            if (now != null && before != null) {
                turn = Math.max(turn, Math.abs(now[0] - before[0] - (in == 50 ? now[0] - before[0] : 0.0f)) + Math.abs(now[1] - before[1]));
            }
            before = now;
        }
        if (in == EACH - 1) {
            ComfysAtmosphere.LOGGER.info("[DevTests] oleaje {}: el jugador sube de {} a {} bloques; nadando se separa de la ola {} como mucho; giro de camara maximo {} grados por tick; {} fps; en agua {}", name,
                    String.format(java.util.Locale.ROOT, "%.2f", low), String.format(java.util.Locale.ROOT, "%.2f", high), String.format(java.util.Locale.ROOT, "%.3f", gap), String.format(java.util.Locale.ROOT, "%.1f", turn), mc.getFps(), mc.player.isInWater());
        }
    }

    private static int i2(String name) {
        return java.util.List.of(NAMES).indexOf(name);
    }
}
