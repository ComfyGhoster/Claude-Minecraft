package com.comfyghoster.comfysanimations.client;

import java.io.File;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-montar.txt): el jugador a caballo quieto, al paso, al trote, al galope,
// saltando, frenando y dando tajos con la espada (vista de lado y de frente); un zombi a caballo con espada; cerdo, camello y barca; y
// por último un caballo ensillado llevado con el teclado (con salto cargado). Capturas montar-*.png en run/screenshots
public final class DevRideTest {
    private static final String WORLD = "comfysanimations-montar";
    private static int ticks = -1;
    private static BlockPos base;
    // Ids de las monturas de la prueba (en el servidor)
    private static int horseId = -1;
    private static int zombieHorseId = -1;
    // Desde dónde mira la cámara (grados respecto a hacia dónde va la montura): 90 = de lado, 35 = de frente en diagonal, 150 = de espaldas
    private static float camAngle = 90.0f;
    // La cámara de la prueba: una entidad invisible solo del cliente (no está en el mundo) que sigue al jinete
    private static net.minecraft.world.entity.decoration.ArmorStand cam;

    private DevRideTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysanimations-montar.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        int t = ticks;
        var p = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        mc.options.hideGui = true;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t == 5) {
            mc.getWindow().setWindowed(1600, 900);
        }
        if (t == 15) {
            base = p.blockPosition();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            BlockPos b = base;
            server.execute(() -> {
                ServerLevel level = server.overworld();
                level.setDayTime(6000);
                // Caballo domado SIN silla: lo guía el servidor y el jugador puede mirar a un lado (la cámara queda al costado)
                AbstractHorse horse = horse(level, b.getX() + 0.5, b.getY(), b.getZ() + 0.5, false);
                horseId = horse.getId();
                sp(server).startRiding(horse, true);
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        // La cámara: de lado (90), de frente en diagonal (35) o de espaldas en diagonal (150), siguiendo al jinete
        if (t > 16 && t < 345 && p.getVehicle() != null) {
            p.setYRot(p.getVehicle().getYRot());
            p.setYHeadRot(p.getVehicle().getYRot());
            p.setXRot(5.0f);
            follow(mc, p, camAngle, 2.8);
        }
        if (t > 16 && t < 430) {
            drive(server, t);
        }
        // Quieto (respira)
        if (t == 40 || t == 55) {
            shot(mc, "quieto-" + t);
        }
        // Al paso, al trote y al galope (el servidor lleva al caballo en línea recta hacia +Z)
        if (t == 60) {
            go(server, 0.35);
        }
        if (t >= 80 && t <= 108 && t % 4 == 0) {
            shot(mc, "paso-" + t);
        }
        if (t == 110) {
            go(server, 0.75);
        }
        if (t >= 125 && t <= 150 && t % 3 == 0) {
            shot(mc, "trote-" + t);
        }
        if (t == 152) {
            go(server, 1.5);
        }
        if (t >= 168 && t <= 196 && t % 3 == 0) {
            shot(mc, "galope-" + t);
        }
        // Salto del caballo (en plena carrera)
        if (t == 198) {
            server.execute(() -> {
                if (server.overworld().getEntity(horseId) instanceof AbstractHorse h) {
                    h.setDeltaMovement(h.getDeltaMovement().add(0.0, 0.75, 0.0));
                    h.hurtMarked = true;
                }
            });
        }
        if (t >= 199 && t <= 222 && t % 2 == 1) {
            shot(mc, "salto-" + t);
        }
        // Tajos con la espada al galope (derecho, revés, derecho...), de frente en diagonal
        if (t == 223) {
            camAngle = 35.0f;
            go(server, 1.5);
        }
        if (t == 228 || t == 238 || t == 248) {
            p.swing(InteractionHand.MAIN_HAND);
        }
        if (t >= 228 && t <= 258) {
            shot(mc, "tajo-galope-" + t);
        }
        // Frenar en seco y tajos parado (de lado)
        if (t == 260) {
            camAngle = 90.0f;
            stop(server);
        }
        if (t >= 261 && t <= 270 && t % 2 == 1) {
            shot(mc, "frenar-" + t);
        }
        if (t == 277 || t == 289) {
            p.swing(InteractionHand.MAIN_HAND);
        }
        if (t >= 277 && t <= 300 && t % 2 == 1) {
            shot(mc, "tajo-quieto-" + t);
        }
        // De espaldas, al galope y a puño
        if (t == 302) {
            camAngle = 150.0f;
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            go(server, 1.5);
        }
        if (t == 326) {
            p.swing(InteractionHand.MAIN_HAND);
        }
        if (t >= 315 && t <= 336 && t % 3 == 0) {
            shot(mc, "espalda-galope-" + t);
        }
        if (t == 338) {
            stop(server);
        }
        // Zombi a caballo con espada: el jugador baja y la cámara sigue al zombi
        if (t == 345) {
            BlockPos b = base;
            server.execute(() -> {
                ServerPlayer player = sp(server);
                player.stopRiding();
                ServerLevel level = server.overworld();
                Entity old = level.getEntity(horseId);
                if (old != null) {
                    old.discard();
                }
                double x = player.getX();
                double z = player.getZ();
                player.teleportTo(level, x - 8.0, b.getY(), z, -90.0f, 10.0f);
                AbstractHorse horse = horse(level, x + 6.0, b.getY(), z - 8.0, true);
                zombieHorseId = horse.getId();
                driveId = zombieHorseId;
                Mob zombie = EntityType.ZOMBIE.create(level);
                zombie.moveTo(x + 6.0, b.getY(), z - 8.0, 0.0f, 0.0f);
                zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                zombie.setNoAi(true);
                zombie.setPersistenceRequired();
                level.addFreshEntity(zombie);
                zombie.startRiding(horse, true);
            });
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            camAngle = 90.0f;
        }
        Entity zh = zombieHorseId >= 0 ? mc.level.getEntity(zombieHorseId) : null;
        if (t > 350 && t < 428 && zh != null) {
            follow(mc, zh, t < 395 ? camAngle : 35.0f, 3.0);
        }
        if (t >= 360 && t <= 372 && t % 4 == 0) {
            shot(mc, "zombi-quieto-" + t);
        }
        if (t == 375) {
            server.execute(() -> {
            });
            driveSpeed = 1.2;
        }
        if (t == 382 || t == 394 || t == 406 || t == 418) {
            server.execute(() -> {
                if (server.overworld().getEntity(zombieHorseId) instanceof AbstractHorse h && h.getFirstPassenger() instanceof Mob z) {
                    z.swing(InteractionHand.MAIN_HAND, true);
                }
            });
        }
        if (t >= 378 && t <= 426 && t % 2 == 0) {
            shot(mc, "zombi-" + t);
        }
        // Otras monturas: cerdo y camello (de frente en diagonal, quietos)
        if (t == 430) {
            mount(server, EntityType.PIG);
        }
        if (t > 432 && t < 472 && p.getVehicle() != null) {
            p.setYRot(p.getVehicle().getYRot());
            follow(mc, p.getVehicle(), 40.0f, 3.6);
        }
        if (t == 445) {
            shot(mc, "cerdo");
        }
        if (t == 450) {
            mount(server, EntityType.CAMEL);
        }
        if (t == 468) {
            shot(mc, "camello");
        }
        // Barca en una piscina: remar recto, girar (un solo remo) y golpear desde la barca (una mano en su remo)
        if (t == 472) {
            server.execute(() -> {
                ServerPlayer player = sp(server);
                ServerLevel level = server.overworld();
                Entity old = player.getVehicle();
                player.stopRiding();
                if (old != null) {
                    old.discard();
                }
                BlockPos c = player.blockPosition();
                for (int x = -20; x <= 20; x++) {
                    for (int z = -20; z <= 40; z++) {
                        level.setBlock(c.offset(x, -1, z), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 2);
                        level.setBlock(c.offset(x, -2, z), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 2);
                    }
                }
                Entity boat = EntityType.BOAT.create(level);
                boat.moveTo(c.getX() + 0.5, c.getY() - 0.5, c.getZ() + 0.5, 0.0f, 0.0f);
                level.addFreshEntity(boat);
                player.startRiding(boat, true);
            });
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        }
        if (t > 474 && t < 580 && p.getVehicle() != null) {
            follow(mc, p.getVehicle(), t < 540 ? 90.0f : 20.0f, 3.0);
        }
        if (t == 480) {
            shot(mc, "barca-quieta");
        }
        if (t == 484) {
            mc.options.keyUp.setDown(true);
        }
        if (t >= 492 && t <= 520 && t % 2 == 0) {
            shot(mc, "barca-remar-" + t);
        }
        if (t == 522) {
            mc.options.keyUp.setDown(false);
            mc.options.keyLeft.setDown(true);
        }
        if (t >= 526 && t <= 540 && t % 2 == 0) {
            shot(mc, "barca-girar-" + t);
        }
        if (t == 542) {
            mc.options.keyLeft.setDown(false);
            mc.options.keyUp.setDown(true);
        }
        if (t == 552 || t == 564) {
            p.swing(InteractionHand.MAIN_HAND);
        }
        if (t >= 552 && t <= 576 && t % 2 == 0) {
            shot(mc, "barca-tajo-" + t);
        }
        if (t == 578) {
            mc.options.keyUp.setDown(false);
        }
        // Caballo ensillado llevado con el teclado (cámara normal en tercera persona), con salto cargado y tajos
        if (t == 582) {
            mc.setCameraEntity(p);
            server.execute(() -> {
                ServerPlayer player = sp(server);
                Entity old = player.getVehicle();
                player.stopRiding();
                if (old != null) {
                    old.discard();
                }
                player.teleportTo(server.overworld(), player.getX() + 30.0, base.getY(), player.getZ(), 0.0f, 15.0f);
                AbstractHorse horse = horse(server.overworld(), player.getX(), base.getY(), player.getZ(), true);
                player.startRiding(horse, true);
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 590) {
            p.setYRot(0.0f);
            p.setXRot(15.0f);
            mc.options.keyUp.setDown(true);
        }
        if (t == 620) {
            mc.options.keyJump.setDown(true);
        }
        if (t == 632) {
            mc.options.keyJump.setDown(false);
        }
        if (t == 612 || t == 650) {
            p.swing(InteractionHand.MAIN_HAND);
        }
        if (t == 640) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t >= 605 && t <= 662 && t % 3 == 0) {
            shot(mc, "silla-" + t);
        }
        if (t == 664) {
            mc.options.keyUp.setDown(false);
        }
        if (t % 10 == 0 && p.getVehicle() != null) {
            Entity v = p.getVehicle();
            double s = Math.sqrt((v.getX() - v.xo) * (v.getX() - v.xo) + (v.getZ() - v.zo) * (v.getZ() - v.zo));
            ComfysAnimations.LOGGER.info("[DevRideTest] t={} velocidad de la montura={} b/t", t, String.format("%.3f", s));
        }
        if (t == 675 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }

    // Pone la cámara a "distance" bloques del objetivo, en el ángulo "angle" respecto a hacia dónde mira, y la apunta a él
    private static void follow(Minecraft mc, Entity target, float angle, double distance) {
        if (cam == null || cam.level() != mc.level) {
            cam = new net.minecraft.world.entity.decoration.ArmorStand(EntityType.ARMOR_STAND, mc.level);
            cam.setInvisible(true);
        }
        float yaw = target.getYRot() + angle;
        double rad = Math.toRadians(yaw);
        // (hacia donde mira una entidad con giro "yaw" es (-sin, cos); la cámara se pone en esa dirección girada "angle")
        double x = target.getX() - Math.sin(rad) * distance;
        double z = target.getZ() + Math.cos(rad) * distance;
        double y = target.getY() + 0.35;
        boolean first = mc.getCameraEntity() != cam;
        cam.setOldPosAndRot();
        cam.setPos(x, y, z);
        double dx = target.getX() - x;
        double dz = target.getZ() - z;
        double dy = target.getY() + 1.7 - (y + cam.getEyeHeight());
        float camYaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
        cam.setYRot(camYaw);
        // (la vista de una criatura sale del giro de su cabeza)
        cam.yHeadRotO = first ? camYaw : cam.yHeadRot;
        cam.setYHeadRot(camYaw);
        cam.setXRot((float) -(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0 / Math.PI));
        if (first) {
            cam.setOldPosAndRot();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setCameraEntity(cam);
        }
    }

    private static ServerPlayer sp(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    private static AbstractHorse horse(ServerLevel level, double x, double y, double z, boolean saddle) {
        AbstractHorse horse = EntityType.HORSE.create(level);
        horse.moveTo(x, y, z, 0.0f, 0.0f);
        horse.setTamed(true);
        horse.setPersistenceRequired();
        horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.30);
        horse.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(0.9);
        if (saddle) {
            horse.equipSaddle(new ItemStack(Items.SADDLE), SoundSource.NEUTRAL);
        }
        level.addFreshEntity(horse);
        return horse;
    }

    // El servidor lleva al caballo hacia +Z (velocidad = multiplicador de la del caballo; 0 = quieto). Se renueva cada tick en drive()
    private static double driveSpeed;
    private static int driveId = -1;

    private static void go(MinecraftServer server, double speed) {
        driveSpeed = speed;
        driveId = horseId;
    }

    private static void stop(MinecraftServer server) {
        driveSpeed = 0.0;
        server.execute(() -> {
            if (server.overworld().getEntity(driveId) instanceof AbstractHorse h) {
                h.getNavigation().stop();
                h.setDeltaMovement(0.0, h.getDeltaMovement().y, 0.0);
                h.hurtMarked = true;
            }
        });
    }

    private static void drive(MinecraftServer server, int t) {
        double speed = driveSpeed;
        int id = driveId;
        server.execute(() -> {
            if (!(server.overworld().getEntity(id) instanceof AbstractHorse h)) {
                return;
            }
            if (speed > 0.0) {
                if (h.getNavigation().isDone() || t % 20 == 0) {
                    h.getNavigation().moveTo(h.getX(), h.getY(), h.getZ() + 30.0, speed);
                }
            } else {
                h.getNavigation().stop();
            }
        });
    }

    // Baja de lo que monte, lo quita y sube a una montura nueva de este tipo (con silla si la admite)
    private static void mount(MinecraftServer server, EntityType<?> type) {
        server.execute(() -> {
            ServerPlayer player = sp(server);
            ServerLevel level = server.overworld();
            Entity old = player.getVehicle();
            player.stopRiding();
            if (old != null) {
                old.discard();
            }
            Entity e = type.create(level);
            e.moveTo(player.getX() + 2.0, player.getY(), player.getZ(), player.getYRot(), 0.0f);
            if (e instanceof net.minecraft.world.entity.Saddleable s && s.isSaddleable()) {
                s.equipSaddle(new ItemStack(Items.SADDLE), SoundSource.NEUTRAL);
            }
            if (e instanceof Mob m) {
                m.setNoAi(true);
            }
            level.addFreshEntity(e);
            player.startRiding(e, true);
        });
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.EASY, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "montar-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAnimations.LOGGER.info("[DevRideTest] {}", message.getString()));
    }
}
