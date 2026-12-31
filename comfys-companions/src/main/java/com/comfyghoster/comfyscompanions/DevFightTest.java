package com.comfyghoster.comfyscompanions;

import java.io.File;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO al lanzar el juego desde el proyecto (runClient) y si existe run/comfyscompanions-pelea.txt. Abre un mundo
// plano, pone a Asha a pelear contra zombis (con espada, luego a mano, luego rodeada y con uno a media distancia), hace capturas en
// run/screenshots/ (comfyscompanions-pelea-*.png), apunta lo que hace en run/comfyscompanions-pelea.log y cierra el juego
public final class DevFightTest {
    private static final String WORLD = "comfyscompanions-pelea";
    private static int ticks = -1;
    private static String mode = "";
    private static final StringBuilder LOG = new StringBuilder();

    private DevFightTest() {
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
            File marker = new File(mc.gameDirectory, "comfyscompanions-pelea.txt");
            if (mc.screen instanceof TitleScreen && marker.exists()) {
                try {
                    mode = java.nio.file.Files.readString(marker.toPath()).trim();
                } catch (java.io.IOException e) {
                    mode = "";
                }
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
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        java.util.UUID id = mc.player.getUUID();
        if (t == 2) {
            server.execute(() -> server.tickRateManager().setTickRate(10.0f));
        }
        if (t == 5) {
            mc.options.hideGui = true;
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                ServerLevel level = player.serverLevel();
                server.setDifficulty(Difficulty.NORMAL, true);
                player.setGameMode(GameType.CREATIVE);
                level.setDayTime(6000L);
                for (int dx = -10; dx <= 10; dx++) {
                    for (int dz = -10; dz <= 10; dz++) {
                        BlockPos pos = new BlockPos(-40 + dx, -61, -42 + dz);
                        level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                        for (int up = 1; up <= 6; up++) {
                            level.setBlock(pos.above(up), Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
                player.teleportTo(level, -33.5, -60.0, -42.5, 90.0f, 12.0f);
            });
        }
        if (mode.startsWith("movimientos")) {
            moves(mc, server, id, t);
            return;
        }
        if (t == 30) {
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                ServerLevel level = player.serverLevel();
                CompanionEntity asha = asha(level);
                if (asha == null) {
                    asha = ModEntities.COMPANION.get().create(level);
                    asha.moveTo(-40.5, -60.0, -40.5, 180.0f, 0.0f);
                    level.addFreshEntity(asha);
                } else {
                    asha.teleportTo(-40.5, -60.0, -40.5);
                }
                asha.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                asha.setHealth(asha.getMaxHealth());
                zombie(level, -40.5, -44.0);
            });
            log("=== espada ===");
        }
        if (t == 180) {
            server.execute(() -> {
                ServerLevel level = server.getPlayerList().getPlayer(id).serverLevel();
                CompanionEntity asha = asha(level);
                if (asha != null) {
                    asha.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                }
                zombie(level, -40.5, -44.0);
            });
            log("=== a mano ===");
        }
        if (t == 300) {
            server.execute(() -> {
                ServerLevel level = server.getPlayerList().getPlayer(id).serverLevel();
                for (Zombie old : level.getEntitiesOfClass(Zombie.class, new AABB(-60, -70, -60, -20, -40, -20))) {
                    old.discard();
                }
                CompanionEntity asha = asha(level);
                if (asha != null) {
                    asha.teleportTo(-40.5, -60.0, -40.5);
                }
                // Rodeada por tres, y uno a media distancia
                zombie(level, -42.0, -41.5);
                zombie(level, -39.0, -41.5);
                zombie(level, -40.5, -38.8);
                zombie(level, -40.5, -46.0);
            });
            log("=== rodeada ===");
        }
        // Capturas
        if ((t >= 50 && t <= 170 && t % 6 == 2) || (t >= 196 && t <= 290 && t % 6 == 2) || (t >= 306 && t <= 400 && t % 6 == 0)) {
            Screenshot.grab(mc.gameDirectory, "comfyscompanions-pelea-" + t + ".png", mc.getMainRenderTarget(), message -> {
            });
        }
        // Lo que hace cada tick (en el servidor)
        if (t >= 30 && t <= 410) {
            int tick = t;
            server.execute(() -> {
                CompanionEntity asha = asha(server.getPlayerList().getPlayer(id).serverLevel());
                if (asha != null) {
                    synchronized (LOG) {
                        LOG.append("t").append(tick).append(' ').append(asha.fighter.debugState()).append(" objetivo=")
                                .append(asha.getTarget() == null ? "-" : asha.getTarget().getName().getString()).append('\n');
                    }
                }
            });
        }
        if (t == 420) {
            try {
                synchronized (LOG) {
                    java.nio.file.Files.writeString(new File(mc.gameDirectory, "comfyscompanions-pelea.log").toPath(), LOG.toString());
                }
            } catch (java.io.IOException e) {
                ComfysCompanions.LOGGER.error("[DevFightTest] no se pudo guardar el registro", e);
            }
            mc.stop();
        }
    }

    // Los movimientos y golpes especiales uno a uno, con la cámara siguiéndola: esquive, dash, deslizamiento, salto, patada voladora,
    // estocada del salto, guardia, barrido giratorio y martillazo (cayendo sobre un husk quieto)
    private static void moves(Minecraft mc, MinecraftServer server, java.util.UUID id, int t) {
        String[][] steps = {
                { "40", "move", "DODGE_LEFT" }, { "55", "move", "DASH_FORWARD" }, { "70", "move", "SLIDE" }, { "80", "move", "SLIDE_END" },
                { "95", "move", "JUMP_RUN" }, { "115", "special", "DROPKICK" }, { "140", "special", "JUMP_STAB" },
                { "165", "guard", "" }, { "190", "special", "SPIN_SWEEP" }, { "215", "drop", "" } };
        if (t == 30) {
            server.execute(() -> {
                ServerLevel level = server.getPlayerList().getPlayer(id).serverLevel();
                CompanionEntity asha = asha(level);
                if (asha == null) {
                    asha = ModEntities.COMPANION.get().create(level);
                    level.addFreshEntity(asha);
                }
                asha.moveTo(-40.5, -60.0, -40.5, 180.0f, 0.0f);
                asha.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            });
        }
        for (String[] step : steps) {
            int at = Integer.parseInt(step[0]);
            if (t == at) {
                server.execute(() -> {
                    ServerLevel level = server.getPlayerList().getPlayer(id).serverLevel();
                    CompanionEntity asha = asha(level);
                    if (asha == null) {
                        return;
                    }
                    LivingEntity husk = husk(level);
                    switch (step[1]) {
                        case "move" -> {
                            if (step[2].startsWith("JUMP")) {
                                asha.setDeltaMovement(0.0, 0.42, -0.25);
                                asha.hurtMarked = true;
                            }
                            FightLinks.move(asha, step[2]);
                        }
                        case "special" -> {
                            if (step[2].equals("SPIN_SWEEP")) {
                                asha.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                            }
                            if (step[2].equals("DROPKICK")) {
                                asha.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                asha.teleportTo(-40.5, -60.0, -40.5);
                            }
                            if (step[2].equals("JUMP_STAB")) {
                                asha.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                                asha.teleportTo(-40.5, -60.0, -40.5);
                            }
                            log("t" + at + " especial " + step[2] + ": " + asha.fighter.devSpecial(step[2], husk));
                        }
                        case "guard" -> FightLinks.guard(asha, 20);
                        case "drop" -> {
                            // A mano, cayendo encima del husk desde 6 bloques: el martillazo sale solo
                            asha.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                            asha.teleportTo(husk != null ? husk.getX() : -40.5, -54.0, husk != null ? husk.getZ() + 0.3 : -44.0);
                        }
                        default -> {
                        }
                    }
                });
            }
            // Capturas a 3, 6 y 10 ticks de cada paso
            if (t == at + 3 || t == at + 6 || t == at + 10) {
                Screenshot.grab(mc.gameDirectory, "comfyscompanions-mov-" + step[2].toLowerCase() + (step[2].isEmpty() ? step[1] : "") + "-"
                        + (t - at) + ".png", mc.getMainRenderTarget(), message -> {
                        });
            }
        }
        if (t == 112) {
            // Un husk quieto (no se quema de día) a media distancia para los golpes especiales
            server.execute(() -> {
                ServerLevel level = server.getPlayerList().getPlayer(id).serverLevel();
                net.minecraft.world.entity.monster.Husk husk = EntityType.HUSK.create(level);
                husk.moveTo(-40.5, -60.0, -45.0, 0.0f, 0.0f);
                husk.setNoAi(true);
                husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300.0);
                husk.setHealth(300.0f);
                level.addFreshEntity(husk);
            });
        }
        // La cámara la sigue
        if (t > 30) {
            CompanionEntity asha = mc.level.getEntitiesOfClass(CompanionEntity.class, mc.player.getBoundingBox().inflate(40.0)).stream()
                    .findFirst().orElse(null);
            if (asha != null) {
                double dx = asha.getX() - mc.player.getX();
                double dz = asha.getZ() - mc.player.getZ();
                double dy = asha.getY() + 1.0 - mc.player.getEyeY();
                mc.player.setYRot((float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f);
                mc.player.setXRot((float) -(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0 / Math.PI));
            }
        }
        if (t >= 30 && t <= 250) {
            int tick = t;
            server.execute(() -> {
                CompanionEntity asha = asha(server.getPlayerList().getPlayer(id).serverLevel());
                if (asha != null) {
                    log("t" + tick + " " + asha.fighter.debugState() + String.format(" y=%.2f", asha.getY()));
                }
            });
        }
        if (t == 260) {
            try {
                synchronized (LOG) {
                    java.nio.file.Files.writeString(new File(mc.gameDirectory, "comfyscompanions-pelea.log").toPath(), LOG.toString());
                }
            } catch (java.io.IOException e) {
                ComfysCompanions.LOGGER.error("[DevFightTest] no se pudo guardar el registro", e);
            }
            mc.stop();
        }
    }

    private static LivingEntity husk(ServerLevel level) {
        List<net.minecraft.world.entity.monster.Husk> found = level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,
                new AABB(-60, -70, -60, -20, -40, -20));
        return found.isEmpty() ? null : found.get(0);
    }

    private static void log(String line) {
        synchronized (LOG) {
            LOG.append(line).append('\n');
        }
    }

    private static CompanionEntity asha(ServerLevel level) {
        List<CompanionEntity> found = level.getEntitiesOfClass(CompanionEntity.class, new AABB(-200, -80, -200, 200, 40, 200));
        return found.isEmpty() ? null : found.get(0);
    }

    private static void zombie(ServerLevel level, double x, double z) {
        Zombie zombie = EntityType.ZOMBIE.create(level);
        if (zombie == null) {
            return;
        }
        zombie.moveTo(x, -60.0, z, 0.0f, 0.0f);
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(150.0);
        zombie.setHealth(150.0f);
        zombie.setPersistenceRequired();
        level.addFreshEntity(zombie);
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.NORMAL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }
}
