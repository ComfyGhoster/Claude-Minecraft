package com.comfyghoster.comfystales.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Garments;
import com.comfyghoster.comfystales.ServerWardrobe;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfystales-ropa.txt. En un mundo plano, de día, pone 7 zombis quietos en
// fila, cada uno con un conjunto de ropa distinto (los zombis enseñan la ropa de su equipo), y los fotografía de frente, de espaldas, de
// lado y de cerca. Después viste al jugador (bufanda, sudadera, vaqueros, zapatillas) y lo fotografía andando y corriendo, para ver la
// tela simulada de la bufanda. Capturas en run/screenshots/comfystales-ropa-*.png
// Con el archivo run/comfystales-ropa-skins.txt (en vez del otro) hace la prueba de la ROPA DE LOS PERSONAJES DE SIEMPRE (Garments.OUTFITS:
// Steve, Alex, Sunny...): una fila de zombis (adultos y bebés), cada uno vestido como un personaje, fotografiados de frente, de espaldas y de
// lado, cada uno de cerca (por delante y por detrás), y después el jugador con cada conjunto, de frente y de espaldas. En su propio mundo
// (comfystales-ropa-skins); capturas en run/screenshots/comfystales-ropa-skins-*.png
public final class DevOutfitTest {
    private static final String WORLD = "comfystales-ropa";
    private static final String WORLD_SKINS = "comfystales-ropa-skins";
    private static int ticks = -1;
    // ¿Es la prueba de la ropa de los personajes de siempre?
    private static boolean skins;
    private static final List<UUID> ZOMBIES = new ArrayList<>();
    // Los conjuntos: cabeza, pecho, piernas, pies
    private static final Garments.Garment[][] OUTFITS = {
            { Garments.COWBOY_HAT, Garments.FLANNEL_SHIRT, Garments.JEANS, Garments.TALL_BOOTS },
            { Garments.WIZARD_HAT, Garments.TUNIC, Garments.CLOTH_TROUSERS, Garments.LEATHER_BOOTS },
            { Garments.ADVENTURER_CAP, Garments.GAMBESON, Garments.CLOTH_TROUSERS, Garments.TALL_BOOTS },
            { Garments.BASEBALL_CAP, Garments.HOODIE, Garments.JEANS, Garments.SNEAKERS },
            { Garments.BARD_BERET, Garments.LEATHER_JACKET, Garments.OVERALLS, Garments.SNEAKERS },
            { Garments.STRAW_HAT, Garments.WOOL_SCARF, Garments.OVERALLS, Garments.LEATHER_BOOTS },
            { Garments.ARCHER_CAP, Garments.LINEN_SHIRT, Garments.CLOTH_TROUSERS, Garments.LEATHER_BOOTS } };
    private static final EquipmentSlot[] SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

    private DevOutfitTest() {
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
            boolean menu = mc.screen instanceof TitleScreen || mc.screen instanceof StoryTitleScreen;
            if (menu && new File(mc.gameDirectory, "comfystales-ropa.txt").exists()) {
                ticks = 0;
                openWorld(mc, WORLD);
            } else if (menu && new File(mc.gameDirectory, "comfystales-ropa-skins.txt").exists()) {
                ticks = 0;
                skins = true;
                openWorld(mc, WORLD_SKINS);
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (skins) {
            tickSkins(mc, player, server, id, t);
            return;
        }
        switch (t) {
            case 5 -> onServer(server, id, p -> {
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 6.5, 180.0f, 8.0f);
            });
            case 20 -> onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                for (int i = 0; i < OUTFITS.length; i++) {
                    Zombie zombie = EntityType.ZOMBIE.create(level);
                    if (zombie == null) {
                        continue;
                    }
                    zombie.moveTo(0.5 + (i - 3) * 1.3, p.getY(), 0.5, 0.0f, 0.0f);
                    zombie.setNoAi(true);
                    zombie.setSilent(true);
                    zombie.setBaby(false);
                    zombie.setPersistenceRequired();
                    for (int s = 0; s < SLOTS.length; s++) {
                        zombie.setItemSlot(SLOTS[s], new ItemStack(OUTFITS[i][s].item().get()));
                    }
                    level.addFreshEntity(zombie);
                    ZOMBIES.add(zombie.getUUID());
                    // Y un zombi BEBÉ con la misma ropa, delante y entre los adultos (la ropa tiene que encoger con él)
                    Zombie baby = EntityType.ZOMBIE.create(level);
                    if (baby != null) {
                        baby.moveTo(0.5 + (i - 3) * 1.3 + 0.65, p.getY(), 2.6, 0.0f, 0.0f);
                        baby.setNoAi(true);
                        baby.setSilent(true);
                        baby.setBaby(true);
                        baby.setPersistenceRequired();
                        for (int s = 0; s < SLOTS.length; s++) {
                            baby.setItemSlot(SLOTS[s], new ItemStack(OUTFITS[i][s].item().get()));
                        }
                        level.addFreshEntity(baby);
                        ZOMBIES.add(baby.getUUID());
                    }
                }
            });
            case 40 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = true;
                player.setYRot(180.0f);
                player.setXRot(8.0f);
            }
            case 45 -> shot(mc, "frente");
            case 47 -> turnZombies(server, 180.0f);
            case 52 -> shot(mc, "espalda");
            case 54 -> turnZombies(server, 90.0f);
            case 59 -> shot(mc, "lado");
            case 61 -> {
                turnZombies(server, 0.0f);
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5 + 0.0 * 1.3, p.getY(), 2.8, 180.0f, 10.0f));
            }
            case 66 -> shot(mc, "cerca-sudadera");
            case 67 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5 - 3 * 1.3, p.getY(), 2.8, 180.0f, 10.0f));
            case 72 -> shot(mc, "cerca-vaquero");
            case 73 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5 + 1.3, p.getY(), 2.8, 180.0f, 10.0f));
            case 78 -> shot(mc, "cerca-cuero");
            case 79 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5 - 2 * 1.3, p.getY(), 2.8, 180.0f, 6.0f));
            case 84 -> shot(mc, "cerca-mago");
            case 85 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5 - 1.3, p.getY(), 2.8, 180.0f, 6.0f));
            case 90 -> shot(mc, "cerca-aventurero");
            case 91 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5 + 0.65, p.getY(), 4.4, 180.0f, 22.0f));
            case 94 -> shot(mc, "cerca-bebe");
            // El jugador vestido: bufanda (tela simulada), sudadera, vaqueros y zapatillas
            case 95 -> onServer(server, id, p -> {
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 10.5, 0.0f, 10.0f);
                for (Garments.Garment g : new Garments.Garment[] { Garments.WOOL_SCARF, Garments.HOODIE, Garments.JEANS, Garments.SNEAKERS }) {
                    ServerWardrobe.wearFromHand(p, new ItemStack(g.item().get()));
                }
            });
            case 100 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                player.setYRot(0.0f);
                player.setXRot(10.0f);
            }
            case 108 -> shot(mc, "jugador-quieto");
            case 110 -> mc.options.keyUp.setDown(true);
            case 120 -> shot(mc, "jugador-andando");
            case 121 -> player.setSprinting(true);
            case 132 -> shot(mc, "jugador-corriendo");
            case 133 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 140 -> shot(mc, "jugador-corriendo-espalda");
            case 142 -> {
                mc.options.keyUp.setDown(false);
                player.setSprinting(false);
            }
            case 160 -> shot(mc, "jugador-parado-espalda");
            case 170 -> {
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // ---- La prueba de la ropa de los personajes de siempre (con run/comfystales-ropa-skins.txt)

    // Separación entre los zombis de la fila. Los adultos van en z = 0,5 alrededor de x = 0,5; los bebés, en otra fila igual más a la
    // derecha (BABY_SHIFT bloques), para que no tapen a los adultos en las fotos
    private static final double SPACING = 1.3;
    private static final double BABY_SHIFT = 16.0;
    // El campo de visión (zoom) de las fotos de cerca y de las del jugador (en tercera persona la cámara está a 4 bloques)
    private static final int CLOSE_FOV = 50;
    private static final int PLAYER_FOV = 50;
    private static int savedFov = -1;
    // Cuándo empieza cada parte (en ticks): las fotos de cerca por delante, por detrás, la de los bebés y la del jugador
    private static final int CLOSE_FRONT = 62;
    private static final int CLOSE_STEP = 12;
    private static final int CLOSE_BACK = CLOSE_FRONT + 9 * CLOSE_STEP + 2;
    private static final int BABIES = CLOSE_BACK + 9 * CLOSE_STEP + 2;
    private static final int PLAYER = BABIES + 10;
    private static final int PLAYER_STEP = 20;

    // x del zombi de la fila que lleva el conjunto número k (el del medio en x = 0,5)
    private static double rowX(int k) {
        return 0.5 + (k - (Garments.OUTFITS.size() - 1) / 2.0) * SPACING;
    }

    private static void tickSkins(Minecraft mc, LocalPlayer player, MinecraftServer server, UUID id, int t) {
        List<Garments.Outfit> outfits = Garments.OUTFITS;
        int count = outfits.size();
        // Es de día y estos zombis no llevan nada en la cabeza: se quemarían al sol (y el fuego taparía la ropa). Cada tick se les apaga
        if (t > 20) {
            server.execute(() -> {
                for (ServerLevel level : server.getAllLevels()) {
                    for (UUID uuid : ZOMBIES) {
                        if (level.getEntity(uuid) instanceof Zombie zombie) {
                            zombie.clearFire();
                        }
                    }
                }
            });
        }
        if (t == 5) {
            onServer(server, id, p -> {
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 7.5, 180.0f, 8.0f);
            });
        } else if (t == 20) {
            onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                // (los zombis de otra vez que se abrió este mundo, y lo que soltaron, fuera)
                net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(-40, -70, -40, 40, 330, 40);
                for (Zombie old : level.getEntitiesOfClass(Zombie.class, area)) {
                    old.discard();
                }
                for (net.minecraft.world.entity.item.ItemEntity item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        area)) {
                    item.discard();
                }
                for (int k = 0; k < count; k++) {
                    spawnDressed(level, outfits.get(k), rowX(k), p.getY(), 0.5, false);
                    spawnDressed(level, outfits.get(k), rowX(k) + BABY_SHIFT, p.getY(), 0.5, true);
                }
            });
        } else if (t == 40) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = true;
            player.setYRot(180.0f);
            player.setXRot(8.0f);
        } else if (t == 45) {
            shot(mc, "skins-frente");
        } else if (t == 47) {
            turnZombies(server, 180.0f);
        } else if (t == 52) {
            shot(mc, "skins-espalda");
        } else if (t == 54) {
            turnZombies(server, 90.0f);
        } else if (t == 59) {
            shot(mc, "skins-lado");
        } else if (t == 60) {
            turnZombies(server, 0.0f);
            savedFov = mc.options.fov().get();
            mc.options.fov().set(CLOSE_FOV);
        } else if (t >= CLOSE_FRONT && t < CLOSE_FRONT + count * CLOSE_STEP) {
            // De cerca, por delante: uno a uno
            closeUp(mc, server, id, t - CLOSE_FRONT, "");
        } else if (t == CLOSE_BACK - 1) {
            turnZombies(server, 180.0f);
        } else if (t >= CLOSE_BACK && t < CLOSE_BACK + count * CLOSE_STEP) {
            // De cerca, por detrás (los zombis se han dado la vuelta)
            closeUp(mc, server, id, t - CLOSE_BACK, "-espalda");
        } else if (t == BABIES) {
            // Los bebés, todos (con la ropa encogida con ellos)
            turnZombies(server, 0.0f);
            mc.options.fov().set(savedFov);
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), rowX(count / 2) + BABY_SHIFT, p.getY(), 6.0, 180.0f, 14.0f));
        } else if (t == BABIES + 6) {
            shot(mc, "skins-bebes");
        } else if (t == BABIES + 7) {
            mc.options.fov().set(PLAYER_FOV);
        } else if (t >= PLAYER && t < PLAYER + count * PLAYER_STEP) {
            // El jugador, con cada conjunto: de frente y de espaldas
            int k = (t - PLAYER) / PLAYER_STEP;
            int step = (t - PLAYER) % PLAYER_STEP;
            Garments.Outfit outfit = outfits.get(k);
            if (step == 0) {
                onServer(server, id, p -> {
                    p.teleportTo(p.serverLevel(), 0.5, p.getY(), 12.5, 0.0f, 10.0f);
                    dress(p, outfit);
                });
            } else if (step == 2) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                faceSouth(player);
            } else if (step == 9) {
                shot(mc, "skins-jugador-" + outfit.name());
            } else if (step == 10) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            } else if (step == 17) {
                shot(mc, "skins-jugador-" + outfit.name() + "-espalda");
            }
        } else if (t == PLAYER + count * PLAYER_STEP) {
            // Y andando con la túnica de Kai (el faldón va en las piernas: tiene que moverse con ellas)
            onServer(server, id, p -> dress(p, outfits.stream().filter(o -> o.name().equals("kai")).findFirst().orElse(outfits.get(0))));
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            faceSouth(player);
            mc.options.keyUp.setDown(true);
        } else if (t == PLAYER + count * PLAYER_STEP + 12) {
            shot(mc, "skins-jugador-kai-andando");
            mc.options.keyUp.setDown(false);
        } else if (t == PLAYER + count * PLAYER_STEP + 20) {
            mc.options.hideGui = false;
            mc.options.fov().set(savedFov);
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }

    // El jugador mirando al sur (hacia la cámara de delante), con el cuerpo y la cabeza rectos: si no, el cuerpo se queda girado como
    // estaba antes del teletransporte y la ropa se ve de lado
    private static void faceSouth(LocalPlayer player) {
        player.setYRot(0.0f);
        player.setXRot(10.0f);
        player.yRotO = 0.0f;
        player.yBodyRot = 0.0f;
        player.yBodyRotO = 0.0f;
        player.yHeadRot = 0.0f;
        player.yHeadRotO = 0.0f;
    }

    // Una foto de cerca del zombi número "index / CLOSE_STEP" (con sus vecinos a los lados)
    private static void closeUp(Minecraft mc, MinecraftServer server, UUID id, int elapsed, String suffix) {
        int k = elapsed / CLOSE_STEP;
        int step = elapsed % CLOSE_STEP;
        if (step == 0) {
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), rowX(k), p.getY(), 2.6, 180.0f, 16.0f));
        } else if (step == 6) {
            shot(mc, "skins-cerca-" + Garments.OUTFITS.get(k).name() + suffix);
        }
    }

    // Un zombi quieto (sin IA ni ruido) con un conjunto puesto en su equipo
    private static void spawnDressed(ServerLevel level, Garments.Outfit outfit, double x, double y, double z, boolean baby) {
        Zombie zombie = EntityType.ZOMBIE.create(level);
        if (zombie == null) {
            return;
        }
        zombie.moveTo(x, y, z, 0.0f, 0.0f);
        zombie.setNoAi(true);
        zombie.setSilent(true);
        // (invulnerable: si el sol llega a prenderle un instante, no se pone rojo de daño)
        zombie.setInvulnerable(true);
        zombie.setBaby(baby);
        zombie.setPersistenceRequired();
        for (Garments.Garment garment : outfit.pieces()) {
            zombie.setItemSlot(garment.zombieSlot(), new ItemStack(garment.item().get()));
        }
        level.addFreshEntity(zombie);
        // (al aparecer, ServerWardrobe le puede poner una prenda al azar en el hueco libre, la cabeza: fuera, solo el conjunto)
        if (outfit.pieces().stream().noneMatch(g -> g.slot() == Garments.Slot.HEAD)) {
            zombie.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        }
        ZOMBIES.add(zombie.getUUID());
    }

    // Le quita al jugador todo lo que lleva puesto y le pone el conjunto
    private static void dress(ServerPlayer p, Garments.Outfit outfit) {
        com.comfyghoster.comfystales.WardrobeData data = ServerWardrobe.dataOf(p);
        for (Garments.Slot slot : Garments.Slot.values()) {
            data = data.takeOff(slot);
        }
        p.setData(com.comfyghoster.comfystales.ModAttachments.WARDROBE, data);
        for (Garments.Garment garment : outfit.pieces()) {
            ServerWardrobe.wearFromHand(p, new ItemStack(garment.item().get()));
        }
    }

    private static void turnZombies(MinecraftServer server, float yaw) {
        server.execute(() -> {
            for (ServerLevel level : server.getAllLevels()) {
                for (UUID uuid : ZOMBIES) {
                    if (level.getEntity(uuid) instanceof Zombie zombie) {
                        zombie.setYRot(yaw);
                        zombie.setYBodyRot(yaw);
                        zombie.setYHeadRot(yaw);
                    }
                }
            }
        });
    }

    private static void onServer(MinecraftServer server, UUID id, java.util.function.Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    private static void openWorld(Minecraft mc, String world) {
        if (mc.getLevelSource().levelExists(world)) {
            mc.createWorldOpenFlows().openWorld(world, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(world, GameType.CREATIVE, false, Difficulty.EASY, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(world, settings, new WorldOptions(31L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfystales-ropa-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysTales.LOGGER.info("[DevOutfitTest] {}", message.getString()));
    }
}
