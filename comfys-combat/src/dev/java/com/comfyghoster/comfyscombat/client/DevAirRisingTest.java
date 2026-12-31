package com.comfyghoster.comfyscombat.client;

import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo
// comfyscombat-arriba.txt en la carpeta del juego. En el jar del modpack no hace nada. Prueba el barrido al cielo en el aire
// (AirRisingController): salta mirando arriba con una espada y ataca con el clic de verdad (la tecla de atacar), con un husk subido a
// un pilar y un phantom quietos encima. Fotografía tick a tick (screenshots/comfyscombat-arriba-*.png) de frente y de perfil, y apunta
// en el registro ("[DevAirRisingTest]") la vida de los dos, la altura del jugador y su vida al caer (no debe recibir daño de caída)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class DevAirRisingTest {
    private static final String WORLD = "comfyscombat-arriba";
    private static int ticks = -1;
    private static boolean sideView;
    private static volatile int huskId = -1;
    private static volatile int phantomId = -1;

    private DevAirRisingTest() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (FMLEnvironment.production) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if ((mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")) && new File(mc.gameDirectory, "comfyscombat-arriba.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        int t = ++ticks;
        // Más lento para poder mirarlo: 10 ticks por segundo en vez de 20
        if (t == 2) {
            server.execute(() -> server.tickRateManager().setTickRate(10.0f));
        }
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        java.util.UUID id = player.getUUID();
        if (sideView) {
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        switch (t) {
            case 5 -> {
                onServer(server, id, p -> {
                    p.setGameMode(GameType.SURVIVAL);
                    p.serverLevel().setDayTime(6000L);
                    p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, -55.0f);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                });
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.options.hideGui = true;
            }
            // Un husk subido a un pilar de 2 bloques justo delante y un phantom flotando encima (quietos, con mucha vida)
            case 10 -> onServer(server, id, p -> {
                int ground = p.getBlockY();
                for (int up = 0; up < 2; up++) {
                    p.serverLevel().setBlockAndUpdate(new BlockPos(0, ground + up, 2), Blocks.STONE.defaultBlockState());
                }
                huskId = spawn(p, EntityType.HUSK, 0.5, ground + 2, 2.5);
                phantomId = spawn(p, EntityType.PHANTOM, 0.5, ground + 3.6, 1.4);
            });
            // Primer salto: de FRENTE (se ven los brazos y las piernas abiertas)
            case 20 -> {
                player.setYRot(0.0f);
                player.setXRot(-55.0f);
                log(server, "antes", player);
                player.jumpFromGround();
            }
            case 23 -> KeyMapping.click(mc.options.keyAttack.getKey());
            case 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 36 ->
                ComfysCombat.LOGGER.info("[DevAirRisingTest] tick {} y={} enSuelo={}", t - 23, String.format("%.2f", player.getY()), player.onGround());
            // Un segundo clic en el mismo salto: no debe salir otro barrido
            case 35 -> KeyMapping.click(mc.options.keyAttack.getKey());
            case 50 -> {
                log(server, "tras el primer barrido (los dos tienen que haber perdido vida; uno solo por salto)", player);
                // Para las fotos, los mobs lejos (no tapan al jugador)
                server.execute(() -> {
                    var level = server.overworld();
                    if (level.getEntity(huskId) != null) {
                        level.getEntity(huskId).teleportTo(30.5, level.getEntity(huskId).getY(), 30.5);
                    }
                    if (level.getEntity(phantomId) != null) {
                        level.getEntity(phantomId).teleportTo(-30.5, level.getEntity(phantomId).getY(), 30.5);
                    }
                });
            }
            // Salto para fotos de FRENTE: el clic mirando arriba y, ya lanzado el golpe, la cámara a la altura del jugador
            case 58 -> {
                player.setYRot(0.0f);
                player.setXRot(-55.0f);
            }
            case 60 -> player.jumpFromGround();
            case 63 -> KeyMapping.click(mc.options.keyAttack.getKey());
            case 64, 65, 66, 67, 68, 69, 70, 71, 72, 73, 74, 76 -> {
                player.setXRot(12.0f);
                shot(mc, "arriba-frente-" + (t - 63));
            }
            // Salto para fotos de PERFIL (se ve el arco del barrido de abajo arriba)
            case 85 -> {
                sideView = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                player.setYRot(0.0f);
                player.setXRot(-55.0f);
            }
            case 90 -> player.jumpFromGround();
            case 93 -> KeyMapping.click(mc.options.keyAttack.getKey());
            case 94, 95, 96, 97, 98, 99, 100, 101, 102, 103, 104, 106 -> {
                player.setXRot(8.0f);
                shot(mc, "arriba-perfil-" + (t - 93));
            }
            case 112 -> log(server, "tras los saltos de fotos", player);
            // Sin mirar arriba (al frente) en el aire: sale el tajo en diagonal de siempre, no el barrido
            case 115 -> {
                sideView = false;
                player.setXRot(5.0f);
                player.jumpFromGround();
            }
            case 118 -> KeyMapping.click(mc.options.keyAttack.getKey());
            case 120 -> shot(mc, "arriba-normal-2");
            case 135 -> log(server, "al final", player);
            case 140 -> {
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static int spawn(ServerPlayer p, EntityType<? extends Mob> type, double x, double y, double z) {
        Mob mob = type.create(p.serverLevel());
        if (mob == null) {
            return -1;
        }
        mob.moveTo(x, y, z, 180.0f, 0.0f);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
        mob.setHealth(1000.0f);
        mob.setPersistenceRequired();
        // (el phantom arde al sol: así su vida solo baja por los golpes)
        mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, -1, 0, false, false));
        p.serverLevel().addFreshEntity(mob);
        return mob.getId();
    }

    private static void log(MinecraftServer server, String when, LocalPlayer player) {
        double y = player.getY();
        server.execute(() -> {
            var level = server.overworld();
            ServerPlayer sp = server.getPlayerList().getPlayer(player.getUUID());
            ComfysCombat.LOGGER.info("[DevAirRisingTest] {}: husk vida={} | phantom vida={} | jugador vida={} y={}", when,
                    level.getEntity(huskId) instanceof LivingEntity husk ? husk.getHealth() : -1.0f,
                    level.getEntity(phantomId) instanceof LivingEntity phantom ? phantom.getHealth() : -1.0f,
                    sp != null ? sp.getHealth() : -1.0f, String.format("%.2f", y));
        });
    }

    private static void onServer(MinecraftServer server, java.util.UUID id, java.util.function.Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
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
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.EASY, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevAirRisingTest] {}", message.getString()));
    }
}
