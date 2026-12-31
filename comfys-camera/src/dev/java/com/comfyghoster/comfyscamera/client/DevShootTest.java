package com.comfyghoster.comfyscamera.client;

import java.io.File;
import java.util.function.Consumer;

import com.comfyghoster.comfyscamera.ComfysCamera;
import com.comfyghoster.comfyscamera.Config;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

// PRUEBA AUTOMÁTICA (con el archivo run/comfyscamera-tiro.txt), en supervivencia: lo que se lanza sale hacia la mira (con y sin movimiento libre
// y montado), el alcance es el normal y no se golpea a través de un muro; el muñeco del inventario no se vuelve transparente; y F5 dentro de
// una casa con el modo adaptativo
public final class DevShootTest {
    private static int t = -1;
    private static String what = "";
    private static Vec3 want;
    private static Vec3 look;

    private DevShootTest() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, event -> {
            if (t >= 0 && want != null && event.getEntity() instanceof Projectile p && event.getLevel() instanceof ServerLevel) {
                Vec3 v = p.getDeltaMovement().normalize();
                log("{}: {} se desvia {} grados de la mira (la mirada del personaje, {})", what, p.getType().toShortString(), angle(v, want), angle(v, look));
            }
        });
    }

    private static String angle(Vec3 a, Vec3 b) {
        return String.format("%.2f", Math.toDegrees(Math.acos(Math.min(1.0, a.dot(b)))));
    }

    private static void log(String s, Object... args) {
        ComfysCamera.LOGGER.info("[DevShootTest] " + s, args);
    }

    private static void server(Consumer<ServerPlayer> action) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> action.accept(server.getPlayerList().getPlayers().get(0)));
    }

    private static void fill(ServerPlayer p, int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        for (BlockPos b : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) {
            p.serverLevel().setBlock(b, block.defaultBlockState(), 3);
        }
    }

    private static void give(Item item) {
        server(p -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, item == Items.BOW ? 1 : 16));
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.ARROW, 16));
        });
    }

    // Apunta los datos justo antes de lanzar: la mira está en la dirección de lo apuntado (aunque quede fuera del alcance)
    private static void mark(Minecraft mc, String name) {
        what = name;
        want = mc.hitResult.getLocation().subtract(mc.player.getEyePosition()).normalize();
        look = mc.player.getViewVector(1.0f);
    }

    private static void state(Minecraft mc, String name) {
        log("{}: tipo={} vista={} auto={}", name, mc.options.getCameraType(), ShoulderCamera.view(), AdaptiveCamera.auto);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (t < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyscamera-tiro.txt").exists()) {
                t = 0;
                mc.createWorldOpenFlows().createFreshLevel("comfyscamera-tiro" + System.currentTimeMillis() % 100000,
                        new LevelSettings("tiro", GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(12345L, false, false), registry -> registry.registryOrThrow(Registries.WORLD_PRESET)
                                .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                        new TitleScreen());
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        t++;
        mc.options.pauseOnLostFocus = false;
        KeyMapping use = mc.options.keyUse;
        // Tres tandas iguales de 60 ticks: 0 = movimiento libre, 1 = sin él, 2 = montado a caballo
        if (t >= 40 && t < 220) {
            int round = (t - 40) / 60;
            String name = new String[] { "movimiento libre", "sin movimiento libre", "montado" }[round];
            switch ((t - 40) % 60) {
                case 0 -> {
                    Config.FREE_MOVEMENT.set(round != 1);
                    give(Items.SNOWBALL);
                    if (round == 2) {
                        server(p -> {
                            var horse = EntityType.HORSE.create(p.serverLevel());
                            horse.moveTo(p.position());
                            horse.setNoAi(true);
                            horse.setTamed(true);
                            horse.equipSaddle(new ItemStack(Items.SADDLE), null);
                            p.serverLevel().addFreshEntity(horse);
                            p.startRiding(horse, true);
                        });
                    }
                }
                case 14 -> {
                    mc.player.setYRot(12.0f);
                    mc.player.setXRot(-4.0f);
                    ShoulderCamera.setView(12.0f, -4.0f);
                }
                case 18 -> {
                    mark(mc, name);
                    KeyMapping.click(use.getKey());
                }
                case 24 -> give(Items.BOW);
                case 28 -> use.setDown(true);
                case 51 -> {
                    log("{}: mirada antes de soltar {} {}", name, mc.player.getYRot(), mc.player.getXRot());
                    mark(mc, name);
                    use.setDown(false);
                }
                case 53 -> log("{}: mirada despues {} {}", name, mc.player.getYRot(), mc.player.getXRot());
                case 56 -> server(p -> log("servidor: mirada {} {}", p.getYRot(), p.getXRot()));
                default -> {
                }
            }
        }
        switch (t) {
            case 5 -> server(p -> {
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 0.0f);
            });
            case 15 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            // Alcance: un bloque a 6 (fuera) y otro a 4 (dentro)
            case 225 -> server(p -> {
                p.stopRiding();
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 0.0f);
                p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.horse.Horse.class, p.getBoundingBox().inflate(30)).forEach(h -> h.discard());
                fill(p, -3, -60, 7, 3, -56, 7, Blocks.GOLD_BLOCK);
            });
            case 235 -> ShoulderCamera.setView(0.0f, 0.0f);
            case 245 -> {
                reach(mc, "pared a 6,5 bloques");
                server(p -> fill(p, -3, -60, 4, 3, -56, 4, Blocks.IRON_BLOCK));
            }
            case 255 -> {
                reach(mc, "pared a 3,5 bloques");
                // Una vaca detrás de un poste que tapa al personaje, pero no a la cámara (el hombro asoma por un lado)
                server(p -> {
                    fill(p, -3, -60, 4, 3, -56, 7, Blocks.AIR);
                    fill(p, 0, -60, 2, 0, -57, 2, Blocks.STONE);
                    var cow = EntityType.COW.create(p.serverLevel());
                    cow.moveTo(0.5, -60.0, 4.2, 90.0f, 0.0f);
                    cow.setNoAi(true);
                    p.serverLevel().addFreshEntity(cow);
                });
            }
            case 262 -> Config.PROXIMITY_CAMERA.set(false);
            case 280 -> {
                // Barre la vista hasta encontrar la vaca con la cámara
                reach(mc, "tras el poste, recto");
                ShoulderCamera.setView(8.0f, 14.0f);
            }
            case 290 -> {
                reach(mc, "tras el poste, girado");
                shot(mc, "poste");
                ShoulderCamera.setView(14.0f, 14.0f);
            }
            case 300 -> {
                reach(mc, "tras el poste, más girado");
                shot(mc, "poste2");
                Config.PROXIMITY_CAMERA.set(true);
                Config.ADAPTIVE_CAMERA.set(false);
                server(p -> {
                    p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                    p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                    fill(p, -3, -60, 2, 3, -56, 2, Blocks.AIR);
                    // Pared pegada a la espalda
                    fill(p, -3, -60, -1, 3, -56, -1, Blocks.STONE);
                    fill(p, 1, -60, 0, 1, -56, 0, Blocks.STONE);
                    p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.31, 0.0f, 0.0f);
                });
                ShoulderCamera.setView(0.0f, 0.0f);
            }
            case 325 -> {
                log("contra la pared: visible {}", ShoulderCamera.alpha());
                shot(mc, "pared-armadura");
                mc.setScreen(new InventoryScreen(mc.player));
            }
            case 335 -> {
                shot(mc, "pared-inventario");
                mc.setScreen(null);
                // Una casita: techo bajo encima
                server(p -> {
                    fill(p, -3, -60, -1, 3, -56, 0, Blocks.AIR);
                    fill(p, -4, -57, -4, 4, -57, 4, Blocks.OAK_PLANKS);
                });
                Config.ADAPTIVE_CAMERA.set(true);
            }
            case 365 -> {
                state(mc, "en casa, solo (debe ser primera, auto)");
                KeyMapping.click(mc.options.keyTogglePerspective.getKey());
            }
            case 385 -> {
                state(mc, "en casa, tras F5 (debe ser tercera)");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                server(p -> fill(p, -4, -57, -4, 4, -57, 4, Blocks.AIR));
            }
            case 420 -> server(p -> fill(p, -4, -57, -4, 4, -57, 4, Blocks.OAK_PLANKS));
            case 440 -> {
                state(mc, "primera elegida, en casa (debe ser primera, sin auto)");
                KeyMapping.click(mc.options.keyTogglePerspective.getKey());
            }
            case 465 -> {
                state(mc, "F5 dentro de casa (debe quedarse en tercera)");
                server(p -> fill(p, -4, -57, -4, 4, -57, 4, Blocks.AIR));
            }
            case 490 -> server(p -> fill(p, -4, -57, -4, 4, -57, 4, Blocks.OAK_PLANKS));
            case 520 -> {
                state(mc, "otra vez en casa (primera, auto)");
                server(p -> {
                    ServerLevel nether = p.server.getLevel(net.minecraft.world.level.Level.NETHER);
                    p.teleportTo(nether, 0.5, 200.0, 0.5, 0.0f, 0.0f);
                    fill(p, -3, 199, -3, 3, 199, 3, Blocks.STONE);
                    p.teleportTo(nether, 0.5, 200.0, 0.5, 0.0f, 0.0f);
                });
            }
            case 600 -> {
                state(mc, "otra dimension, al aire libre (debe volver a tercera)");
                mc.stop();
            }
            default -> {
            }
        }
    }

    private static void reach(Minecraft mc, String name) {
        HitResult hit = mc.hitResult;
        log("{}: apunta a {} a {} bloques de los ojos (alcance {} bloques, {} criaturas)", name,
                hit instanceof net.minecraft.world.phys.EntityHitResult e ? e.getEntity().getType().toShortString()
                        : hit.getType() == HitResult.Type.MISS ? "nada" : mc.level.getBlockState(((net.minecraft.world.phys.BlockHitResult) hit).getBlockPos()).getBlock(),
                String.format("%.2f", hit.getLocation().distanceTo(mc.player.getEyePosition())), mc.player.blockInteractionRange(),
                mc.player.entityInteractionRange());
    }

    private static void shot(Minecraft mc, String name) {
        File file = new File(mc.gameDirectory, "screenshots/comfyscamera-tiro-" + name + ".png");
        file.delete();
        Screenshot.grab(mc.gameDirectory, file.getName(), mc.getMainRenderTarget(), message -> {
        });
    }
}
