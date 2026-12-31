package com.comfyghoster.comfyshud.client;

import java.io.File;

import com.comfyghoster.comfyshud.ComfysHud;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo
// run/comfyshud-preview.txt. En el jar del modpack no hace nada. Abre un mundo plano de pruebas en supervivencia, saca capturas del
// HUD (el retrato con las barras) en reposo, mirando a los lados y dando un golpe, y cierra el juego. Sirve también para comprobar
// que los Mixins se cargan (si fallan, el juego ni arranca)
public final class DevHudShot {
    private static final String WORLD = "comfyshud-test";
    private static int ticks = -1;

    private DevHudShot() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        // Prueba de los botones que otros mods le ponen al inventario: se simulan dos
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ScreenEvent.Init.Post.class, event -> {
            if (event.getScreen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen inv && ticks >= 0) {
                event.addListener(net.minecraft.client.gui.components.Button.builder(net.minecraft.network.chat.Component.literal("Sort"), b -> { })
                        .bounds(inv.getGuiLeft() + 130, inv.height / 2 - 60, 40, 20).build());
                event.addListener(net.minecraft.client.gui.components.Button.builder(net.minecraft.network.chat.Component.literal("Quick stack"), b -> { })
                        .bounds(inv.getGuiLeft() + 130, inv.height / 2 - 36, 70, 20).build());
            }
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            // (con Comfy's Tales el menú principal es el suyo, StoryTitleScreen)
            boolean menu = mc.screen instanceof TitleScreen
                    || (mc.screen != null && mc.screen.getClass().getSimpleName().equals("StoryTitleScreen"));
            if (menu && mc.level == null && new File(mc.gameDirectory, "comfyshud-preview.txt").exists()) {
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
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && t < 112 && mc.screen != null && !new File(mc.gameDirectory, "comfyshud-armadura.txt").exists()) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        java.util.UUID id = mc.player.getUUID();
        // Con run/comfyshud-ropa.txt (y Comfy's Tales en run/mods): prueba de la barra de ropa. Se dan unas prendas, se ponen dos con
        // mayúsculas + clic, se hace una captura, se quita el sombrero (al inventario) y otra captura
        boolean ropa = new File(mc.gameDirectory, "comfyshud-ropa.txt").exists();
        if (ropa && t == 6 && server != null) {
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null) {
                    for (String name : new String[] { "straw_hat", "linen_shirt", "leather_boots" }) {
                        net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("comfystales", name));
                        player.getInventory().add(new net.minecraft.world.item.ItemStack(item));
                    }
                }
            });
        }
        if (ropa && t >= 116) {
            if (t == 116 && mc.screen instanceof PackScreen pack) {
                pack.devWear("straw_hat");
                pack.devWear("linen_shirt");
            } else if (t == 124) {
                shot(mc, "ropa-puesta");
            } else if (t == 126) {
                TalesBridge.click(0, true);
            } else if (t == 134) {
                shot(mc, "ropa-quitada");
            } else if (t > 138) {
                mc.stop();
            }
            return;
        }
        if (t == 5 && server != null) {
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null) {
                    player.setGameMode(GameType.SURVIVAL);
                    player.serverLevel().setDayTime(6000L);
                    player.teleportTo(player.serverLevel(), -40.5, -60.0, -40.5, 180.0f, 0.0f);
                }
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        // Con run/comfyshud-armadura.txt: la armadura puesta en el retrato (casco encantado, peto con adorno, pantalones teñidos y
        // botas) en el HUD, en el mundo (tercera persona) y en el inventario. Si en run/mods están GeckoLib + Fantasy Armor, el casco y
        // el peto son de Fantasy Armor (con Comfy's Tales también en run/mods se reproducía el fallo del pecho desnudo en el HUD)
        if (new File(mc.gameDirectory, "comfyshud-armadura.txt").exists()) {
            if (t == 8 && server != null) {
                server.execute(() -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(id);
                    if (player != null) {
                        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                                "item replace entity " + player.getScoreboardName() + " armor.head with " + (net.neoforged.fml.ModList.get().isLoaded("fantasy_armor") ? "fantasy_armor:dark_lord_helmet" : "minecraft:diamond_helmet[enchantments={levels:{\"minecraft:protection\":1}}]"));
                        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                                "item replace entity " + player.getScoreboardName() + " armor.chest with " + (net.neoforged.fml.ModList.get().isLoaded("fantasy_armor") ? "fantasy_armor:dragonslayer_chestplate" : "minecraft:iron_chestplate[trim={pattern:\"minecraft:coast\",material:\"minecraft:gold\"}]"));
                        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                                "item replace entity " + player.getScoreboardName() + " armor.legs with minecraft:leather_leggings[dyed_color={rgb:11546150}]");
                        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                                "item replace entity " + player.getScoreboardName() + " armor.feet with minecraft:golden_boots");
                    }
                });
            } else if (t == 50) {
                shot(mc, "armadura-hud");
            } else if (t == 52) {
                mc.player.swing(InteractionHand.MAIN_HAND);
            } else if (t == 54) {
                shot(mc, "armadura-golpe");
            } else if (t == 55) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            } else if (t == 58) {
                shot(mc, "armadura-mundo");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            } else if (t == 60) {
                mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
            } else if (t == 70) {
                shot(mc, "armadura-inventario");
            } else if (t > 74) {
                mc.stop();
            }
            if (t >= 3 && t < 60 && mc.screen != null) {
                mc.setScreen(null);
            }
            return;
        }
        // Con run/comfyshud-iconos.txt: las filas de corazones y muslos (StatIcons) llenas, a medias, con poca vida, con absorción,
        // con veneno y hambre, con 40 de vida máxima y al curarse
        if (new File(mc.gameDirectory, "comfyshud-iconos.txt").exists()) {
            java.util.function.Consumer<java.util.function.Consumer<ServerPlayer>> run = action -> {
                if (server != null) {
                    server.execute(() -> {
                        ServerPlayer player = server.getPlayerList().getPlayer(id);
                        if (player != null) {
                            action.accept(player);
                        }
                    });
                }
            };
            java.util.function.BiConsumer<ServerPlayer, String> cmd = (player, command) -> server.getCommands()
                    .performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
            switch (t) {
                case 8 -> run.accept(p -> {
                    server.setDifficulty(Difficulty.NORMAL, true);
                    cmd.accept(p, "gamerule naturalRegeneration false");
                    p.removeAllEffects();
                    cmd.accept(p, "attribute " + p.getScoreboardName() + " minecraft:generic.max_health base set 20");
                    p.setHealth(20.0f);
                    p.getFoodData().setFoodLevel(20);
                });
                case 40 -> shot(mc, "iconos-lleno");
                case 42 -> run.accept(p -> {
                    p.setHealth(15.0f);
                    p.getFoodData().setFoodLevel(13);
                    p.getFoodData().setSaturation(0.0f);
                });
                case 45 -> shot(mc, "iconos-dano");
                case 60 -> shot(mc, "iconos-medio");
                case 62 -> run.accept(p -> p.setHealth(3.0f));
                case 70 -> shot(mc, "iconos-poca");
                case 76 -> run.accept(p -> {
                    p.setHealth(20.0f);
                    // (la absorción necesita el efecto: sin él, su máximo es 0)
                    p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.ABSORPTION, 600, 1));
                });
                case 90 -> shot(mc, "iconos-absorcion");
                case 92 -> run.accept(p -> {
                    p.removeAllEffects();
                    p.setHealth(11.0f);
                    p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 400, 0));
                    p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.HUNGER, 400, 0));
                });
                case 110 -> shot(mc, "iconos-veneno");
                case 112 -> run.accept(p -> {
                    p.removeAllEffects();
                    cmd.accept(p, "attribute " + p.getScoreboardName() + " minecraft:generic.max_health base set 40");
                    p.setHealth(27.0f);
                    p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.ABSORPTION, 600, 2));
                    p.getFoodData().setFoodLevel(20);
                });
                case 128 -> shot(mc, "iconos-filas");
                case 130 -> run.accept(p -> p.setHealth(40.0f));
                case 133 -> shot(mc, "iconos-cura");
                default -> {
                    if (t > 140) {
                        mc.stop();
                    }
                }
            }
            return;
        }
        // Con run/comfyshud-vineta.txt: la viñeta roja con poca vida (al 30 % y al 10 %)
        if (new File(mc.gameDirectory, "comfyshud-vineta.txt").exists()) {
            if ((t == 36 || t == 58) && server != null) {
                float hp = t == 36 ? 7.0f : 2.0f;
                server.execute(() -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(id);
                    if (player != null) {
                        player.setHealth(hp);
                    }
                });
            } else if (t == 40) {
                shot(mc, "vineta-35");
            } else if (t == 62) {
                shot(mc, "vineta-10");
            } else if (t == 66) {
                shot(mc, "vineta-10b");
            } else if (t > 70) {
                mc.stop();
            }
            return;
        }
        // El HUD en reposo, luego mirando a un lado y luego al otro (la cabeza debe girar, el cuerpo no), y dando un golpe
        if (t == 50) {
            shot(mc, "reposo");
        } else if (t == 60) {
            mc.player.setYRot(mc.player.getYRot() + 60.0f);
        } else if (t == 75) {
            shot(mc, "mira-izquierda");
        } else if (t == 80) {
            mc.player.setYRot(mc.player.getYRot() - 120.0f);
        } else if (t == 95) {
            shot(mc, "mira-derecha");
        } else if (t == 100) {
            mc.player.setYRot(mc.player.getYRot() + 60.0f);
            mc.player.swing(InteractionHand.MAIN_HAND);
            // (un hacha de hierro, que es lenta, y la recarga del golpe empieza: la mira enseña sus barras)
            mc.player.setItemInHand(InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_AXE));
            mc.player.resetAttackStrengthTicker();
        } else if (t == 102) {
            shot(mc, "golpe");
        } else if (t == 108) {
            shot(mc, "recarga");
        } else if (t == 106 && server != null) {
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null) {
                    player.setAirSupply(120);
                }
            });
        } else if (t == 110) {
            shot(mc, "aire");
        } else if (t == 112) {
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        } else if (t == 120) {
            shot(mc, "inventario");
        } else if (t == 122 && mc.screen instanceof PackScreen pack) {
            pack.devOpenExtras();
        } else if (t == 126) {
            shot(mc, "inventario-mas");
        } else if (t > 130) {
            mc.stop();
        }
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyshud-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysHud.LOGGER.info("[DevHudShot] {}", message.getString()));
    }
}
