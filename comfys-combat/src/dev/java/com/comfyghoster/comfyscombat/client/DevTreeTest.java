package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.duel.Duel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-arbol.txt. Comprueba que los zombis NO te pegan si estás
// subido a un árbol (aquí, un pilar de troncos de 3 bloques) y ellos abajo: 6 zombis alrededor durante 20 s (algunos duelistas y otros
// normales). Luego, como control, te baja al suelo con ellos unos segundos (ahí sí deben pegarte). El registro ("[DevTreeTest]") cuenta
// los golpes de cada parte
public final class DevTreeTest {
    private static final String WORLD = "comfyscombat-arbol";
    private static int ticks = -1;
    private static int hitsUp;
    private static int hitsDown;
    private static boolean onGround;

    private DevTreeTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        // (en el servidor: cada golpe de zombi que le llega al jugador, antes de la armadura y los efectos)
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, event -> {
            if (ticks > 0 && event.getEntity() instanceof ServerPlayer && event.getSource().getEntity() instanceof Zombie zombie) {
                if (onGround) {
                    hitsDown++;
                } else {
                    hitsUp++;
                    ComfysCombat.LOGGER.info("[DevTreeTest] ¡golpe desde abajo! zombi {} (duelista={}) a {} bloques de altura", zombie.getId(),
                            Duel.isDuelist(zombie), String.format("%.2f", event.getEntity().getY() - zombie.getY()));
                }
            }
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if ((mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")) && mc.level == null && new File(mc.gameDirectory, "comfyscombat-arbol.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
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
        UUID id = mc.player.getUUID();
        switch (t) {
            case 20 -> onServer(server, id, p -> {
                ServerLevel level = p.serverLevel();
                p.setGameMode(GameType.SURVIVAL);
                level.setDayTime(18000L);  // (de noche: de día los zombis se queman)
                server.setDifficulty(Difficulty.NORMAL, true);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2000, 4, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 2000, 4, false, false));
                // El "árbol": un pilar de troncos de 3 bloques, con el jugador encima
                BlockPos base = p.blockPosition();
                for (int y = 0; y < 3; y++) {
                    level.setBlockAndUpdate(base.above(y), Blocks.OAK_LOG.defaultBlockState());
                }
                p.teleportTo(level, base.getX() + 0.5, base.getY() + 3, base.getZ() + 0.5, 0.0f, 60.0f);
                int duelists = 0;
                int[][] around = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 }, { 1, 1 }, { -1, -1 } };
                for (int[] o : around) {
                    Zombie zombie = EntityType.ZOMBIE.create(level);
                    if (zombie != null) {
                        zombie.moveTo(base.getX() + o[0] + 0.5, base.getY(), base.getZ() + o[1] + 0.5, 0.0f, 0.0f);
                        zombie.setTarget(p);
                        level.addFreshEntity(zombie);
                        duelists += Duel.isDuelist(zombie) ? 1 : 0;
                    }
                }
                ComfysCombat.LOGGER.info("[DevTreeTest] en el pilar, con 6 zombis abajo ({} duelistas)", duelists);
            });
            // Control: en el suelo con ellos (ahí sí deben pegarle)
            case 420 -> onServer(server, id, p -> {
                onGround = true;
                p.teleportTo(p.serverLevel(), p.getX() + 2.0, p.getY() - 3.0, p.getZ(), 0.0f, 0.0f);
            });
            case 600 -> {
                ComfysCombat.LOGGER.info("[DevTreeTest] RESULTADO: golpes en el pilar = {} (deben ser 0); golpes en el suelo = {} (deben ser > 0)",
                        hitsUp, hitsDown);
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    private static void openWorld(Minecraft mc) {
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.NORMAL, false, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(4242L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }
}
