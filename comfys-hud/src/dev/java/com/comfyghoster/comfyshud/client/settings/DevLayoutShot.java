package com.comfyghoster.comfyshud.client.settings;

import java.io.File;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;
import com.comfyghoster.comfyshud.client.HudClimate;
import com.comfyghoster.comfyshud.client.HudLayout;
import com.comfyghoster.comfyshud.client.HudLayout.Element;
import com.comfyghoster.comfyshud.client.StatusHud;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyshud-distribucion.txt. Capturas de la distribución del HUD
// (run/screenshots/comfyshud-dist-*.png): en primera y tercera persona, con varias escalas de interfaz, con jefe y efectos, y el editor
// moviendo una pieza de verdad con el ratón. El mapa sale si en run/mods está Comfy's Atlas. No guarda los cambios que hace
public final class DevLayoutShot {
    private static final String WORLD = "comfyshud-hud";
    private static int ticks = -1;

    private DevLayoutShot() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && mc.level == null && mc.getOverlay() == null
                    && new File(mc.gameDirectory, "comfyshud-distribucion.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || mc.level == null || server == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t < 100 && mc.screen != null) {
            mc.setScreen(null);
        }
        switch (t) {
            case 5 -> {
                // (con un archivo de antes en run/config, aquí se ve cómo se convierte: vacío = todo igual que de fábrica)
                ComfysHud.LOGGER.info("[DevLayoutShot] cambios leidos del archivo: {}", HudLayout.snapshot());
                HudLayout.resetAll();
                HudClimate.devCold = 0.35f;
                HudClimate.devHeat = 0.6f;
                StatusHud.devMana = new float[] { 62.0f, 100.0f };
                mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                scale(mc, 3);
                String[] commands = { "gamerule naturalRegeneration false", "clear @p", "effect clear @p", "xp set @p 0 levels", "xp add @p 27 levels",
                        "xp add @p 70 points", "item replace entity @p armor.chest with iron_chestplate",
                        "item replace entity @p armor.head with diamond_helmet", "item replace entity @p armor.legs with chainmail_leggings",
                        "give @p diamond_sword", "give @p bread 12", "give @p comfysatlas:atlas", "item replace entity @p weapon.offhand with shield" };
                run(server, mc, commands);
            }
            case 20 -> server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
                p.setGameMode(GameType.SURVIVAL);
                p.setHealth(13.0f);
                p.getFoodData().setFoodLevel(15);
            });
            case 100 -> shot(mc, "1-primera-persona");
            case 102 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 180 -> {
                mc.player.getInventory().selected = 1;
                mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.literal("Mensaje de prueba sobre la hotbar"), false);
            }
            case 184 -> shot(mc, "2-tercera-persona");
            case 186 -> run(server, mc, "bossbar add comfys:prueba \"Jefe de prueba\"", "bossbar set comfys:prueba players @a",
                    "bossbar set comfys:prueba value 60", "effect give @p speed 600", "effect give @p absorption 600 1", "effect give @p poison 5",
                    "attribute @p generic.max_health base set 40");
            case 200 -> shot(mc, "3-jefe-y-efectos");
            case 202 -> scale(mc, 2);
            case 210 -> shot(mc, "4-escala-2");
            case 212 -> scale(mc, 4);
            case 220 -> shot(mc, "5-escala-4");
            case 222 -> {
                scale(mc, 3);
                Config.STATS_STYLE.set(Config.StatsStyle.GLASS);
            }
            case 230 -> shot(mc, "6-estilo-cristal");
            case 232 -> {
                Config.STATS_STYLE.set(Config.StatsStyle.ICONS);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.setScreen(new HudEditorScreen(null));
            }
            case 240 -> shot(mc, "7-editor");
            case 242 -> {
                // Arrastrar la hotbar abajo al centro y el mapa arriba a la izquierda, y agrandar la vida: como con el ratón
                drag(mc, Element.HOTBAR, mc.screen.width / 2.0 - 101, mc.screen.height);
                drag(mc, Element.MAP, 0, 0);
                HudLayout.Box stats = HudLayout.shown(Element.STATS);
                mc.screen.mouseScrolled(stats.x() + 5, stats.y() + 5, 0, 1);
                check("rueda = 101", HudLayout.percent(Element.STATS) == 101);
                type(mc, "58", 257);
                check("escrito 58", HudLayout.percent(Element.STATS) == 58);
                type(mc, "5", 257);
                check("5 se ajusta a 10", HudLayout.percent(Element.STATS) == 10);
                type(mc, "999", 257);
                check("999 se ajusta a 400", HudLayout.percent(Element.STATS) == 400);
                type(mc, "137", 256);
                check("Escape deshace lo escrito", HudLayout.percent(Element.STATS) == 400);
                type(mc, "58", 257);
                pick(mc, Element.PORTRAIT);
                type(mc, "137", 257);
                pick(mc, Element.HOTBAR);
                type(mc, "87", 257);
                check("cada pieza con su tamaño", HudLayout.percent(Element.STATS) == 58 && HudLayout.percent(Element.PORTRAIT) == 137
                        && HudLayout.percent(Element.HOTBAR) == 87);
            }
            case 246 -> pick(mc, Element.PORTRAIT);
            case 250 -> {
                shot(mc, "8-editor-movido");
                ComfysHud.LOGGER.info("[DevLayoutShot] hotbar {} mapa {} vida {}", HudLayout.place(Element.HOTBAR), HudLayout.place(Element.MAP),
                        HudLayout.place(Element.STATS));
            }
            case 252 -> {
                HudLayout.resetAll();
                mc.setScreen(new SettingsScreen(null, ComfysHud.MODID));
            }
            case 275 -> shot(mc, "9-ajustes");
            case 276 -> {
                // Montado en un caballo, con el escudo como icono de la armadura y la vida al 37 %
                mc.setScreen(null);
                Config.ARMOR_ICON.set(Config.ArmorIcon.SHIELD);
                run(server, mc, "effect clear @p", "effect give @p instant_health 1 5", "bossbar remove comfys:prueba",
                        "summon horse ~ ~ ~ {Tame:1b,Tags:[\"hud\"],Health:11f}", "ride @p mount @e[tag=hud,limit=1]");
            }
            case 300 -> shot(mc, "10-montado");
            case 302 -> {
                Config.ARMOR_ICON.set(Config.ArmorIcon.CHESTPLATE);
                HudLayout.setPercent(Element.STATS, 37);
                HudLayout.setPercent(Element.HOTBAR, 58);
                HudLayout.setPercent(Element.PORTRAIT, 58);
            }
            case 310 -> shot(mc, "11-tamanos-raros");
            case 312 -> {
                HudLayout.resetAll();
                run(server, mc, "kill @e[tag=hud]");
            }
            // Las tres piezas que se apagan por separado: sin muñeco, sin vida, sin barra, y sin ninguna (con el mapa en tercera persona)
            case 316 -> {
                run(server, mc, "effect give @p absorption 600 1", "attribute @p generic.max_health base set 20", "effect clear @p speed");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                pieces(true, true, false);
            }
            case 340 -> shot(mc, "12-sin-muneco");
            case 342 -> pieces(true, false, true);
            case 352 -> {
                mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.literal("Mensaje de prueba"), false);
            }
            case 356 -> shot(mc, "13-sin-vida");
            case 358 -> pieces(false, true, true);
            case 372 -> shot(mc, "14-sin-barra");
            case 374 -> pieces(false, false, false);
            case 388 -> shot(mc, "15-sin-nada");
            case 390 -> pieces(true, true, true);
            case 394 -> mc.stop();
            default -> {
            }
        }
    }

    private static void pieces(boolean hotbar, boolean health, boolean doll) {
        Config.CUSTOM_HOTBAR.set(hotbar);
        Config.SHOW_HEALTH.set(health);
        Config.SHOW_PAPER_DOLL.set(doll);
    }

    private static void check(String name, boolean ok) {
        ComfysHud.LOGGER.info("[DevLayoutShot] {} {}", ok ? "BIEN" : "FALLO", name);
    }

    private static void pick(Minecraft mc, Element element) {
        HudLayout.Box box = HudLayout.shown(element);
        mc.screen.mouseClicked(box.x() + 3, box.y() + 3, 0);
        mc.screen.mouseReleased(box.x() + 3, box.y() + 3, 0);
    }

    // Escribe un número y pulsa una tecla (257 = Intro, 256 = Escape)
    private static void type(Minecraft mc, String text, int key) {
        for (char c : text.toCharArray()) {
            mc.screen.charTyped(c, 0);
        }
        mc.screen.keyPressed(key, 0, 0);
    }

    private static void drag(Minecraft mc, Element element, double toX, double toY) {
        HudLayout.Box box = HudLayout.shown(element);
        mc.screen.mouseClicked(box.x() + 3, box.y() + 3, 0);
        mc.screen.mouseDragged(toX + 3, toY + 3, 0, 0, 0);
        mc.screen.mouseReleased(toX + 3, toY + 3, 0);
    }

    private static void scale(Minecraft mc, int scale) {
        mc.options.guiScale().set(scale);
        mc.resizeDisplay();
    }

    private static void run(MinecraftServer server, Minecraft mc, String... commands) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(mc.player.getUUID());
            for (String command : commands) {
                server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
            }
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261225L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyshud-dist-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysHud.LOGGER.info("[DevLayoutShot] {}", message.getString()));
    }
}
