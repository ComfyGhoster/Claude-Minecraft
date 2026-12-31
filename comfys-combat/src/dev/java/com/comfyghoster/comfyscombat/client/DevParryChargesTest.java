package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.FistPayload;
import com.comfyghoster.comfyscombat.Fencing;
import com.comfyghoster.comfyscombat.ParryCharges;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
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
import net.neoforged.neoforge.network.PacketDistributor;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-cargas.txt. Las CARGAS DE PARRY y las chispas al bloquear:
//  1) tercera persona: un zombi con espada te golpea con la guardia levantada (de verdad: mensaje GUARD_START) -> chispas y "clang",
//     la carga se desgasta; varias guardias seguidas gastan las cargas hasta 0
//  2) con 0 cargas: la guardia se levanta (sin temblar); su golpe fuera de la ventana entra entero y el icono tiembla
//  3) la recarga (capturas mientras vuelven)
//  4) primera persona: bloqueo con chispas delante de la cámara, y tu golpe parado por su hoja (la esgrima)
// Capturas en run/screenshots/comfyscombat-cargas-*.png y el resultado en el registro ("[DevParryChargesTest]")
public final class DevParryChargesTest {
    private static final String WORLD = "comfyscombat-cargas";
    private static final boolean FISTS = new File(Minecraft.getInstance().gameDirectory, "comfyscombat-cargas-punos.txt").exists();
    private static int ticks = -1;
    private static UUID zombieId;

    private DevParryChargesTest() {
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
            if ((mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen"))
                    && new File(mc.gameDirectory, "comfyscombat-cargas.txt").exists()) {
                ticks = 0;
                openWorld(mc);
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
        switch (t) {
            case 5 -> onServer(server, id, p -> {
                server.setDifficulty(Difficulty.HARD, true);
                p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 120, 2, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 120, 3, false, false));
                p.serverLevel().setDayTime(6000L);
                p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 0.0f);
                // (run/comfyscombat-cargas-punos.txt: lo mismo, a puño)
                p.setItemSlot(EquipmentSlot.MAINHAND, FISTS ? ItemStack.EMPTY : new ItemStack(Items.DIAMOND_SWORD));
                Config.FENCING_PLAYER_BLOCK_CHANCE.set(1.0);
                Config.FENCING_MOB_BLOCK_CHANCE.set(1.0);
                Zombie zombie = EntityType.HUSK.create(p.serverLevel());
                if (zombie != null) {
                    zombie.moveTo(0.5, p.getY(), 2.0, 180.0f, 0.0f);
                    zombie.setYHeadRot(180.0f);
                    zombie.setYBodyRot(180.0f);
                    zombie.setNoAi(true);
                    zombie.setSilent(true);
                    zombie.setPersistenceRequired();
                    zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                    zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                    zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200.0);
                    zombie.setHealth(200.0f);
                    p.serverLevel().addFreshEntity(zombie);
                    zombie.setTarget(p);
                    zombieId = zombie.getUUID();
                }
            });
            case 20 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                player.setYRot(-35.0f);
                player.setXRot(15.0f);
            }
            case 40 -> {
                log(server, id, "llenas al empezar");
                shot(mc, "0-llenas");
            }
            default -> {
            }
        }
        // 1) Cada 24 ticks: levanta la guardia (de verdad, por la red), 14 ticks después (fuera de la ventana del parry) el zombi golpea
        //    y se baja la guardia. 5 rondas: la primera carga se gasta al levantar y el golpe la desgasta...
        if (t >= 50 && t < 50 + 24 * 6) {
            int r = (t - 50) % 24;
            int round = (t - 50) / 24 + 1;
            if (r == 0) {
                guard(player, true);
            } else if (r == 14) {
                onServer(server, id, p -> zombie(p, z -> {
                    p.setYRot(0.0f);
                    p.invulnerableTime = 0;
                    float before = p.getHealth();
                    boolean hurt = z.doHurtTarget(p);
                    ComfysCombat.LOGGER.info("[DevParryChargesTest] ronda {}: golpe hurt={} vida {} -> {} cargas={}", round, hurt, before,
                            p.getHealth(), String.format("%.2f", ParryCharges.value(p)));
                }));
            } else if (r == 15) {
                shot(mc, "1-bloqueo-" + round);
            } else if (r == 17) {
                shot(mc, "1-gasta-" + round);
            } else if (r == 19) {
                guard(player, false);
            }
        }
        switch (t) {
            // 2) Sin cargas: la guardia SÍ sube (vale para el parry); un golpe fuera de la ventana entra entero y el icono tiembla
            case 200 -> onServer(server, id, p -> ParryCharges.devSet(p, 0.0f));
            case 205 -> guard(player, true);
            case 206 -> shot(mc, "2-vacio-guardia-sin-temblor");
            case 219 -> onServer(server, id, p -> zombie(p, z -> {
                p.setYRot(0.0f);
                p.invulnerableTime = 0;
                float before = p.getHealth();
                boolean hurt = z.doHurtTarget(p);
                ComfysCombat.LOGGER.info("[DevParryChargesTest] 0 cargas, fuera de la ventana: hurt={} vida {} -> {} (debe entrar entero)",
                        hurt, before, p.getHealth());
            }));
            case 220 -> shot(mc, "2-vacio-tiembla");
            case 221 -> guard(player, false);
            case 222 -> shot(mc, "2-vacio");
            case 224 -> log(server, id, "a 0");
            // (para comparar con los círculos del dash y la esquiva de Movements, si está: se pulsan sus teclas)
            case 238 -> clickKey(mc, "dash");
            case 241 -> clickKey(mc, "dodge");
            case 246 -> shot(mc, "3-con-dash");
            case 432 -> {
                clickKey(mc, "dash");
                clickKey(mc, "dodge");
            }
            case 410 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, p.getY(), 0.5, 0.0f, 8.0f));
            // 3) Recarga (1 cada 2,5 s tras 0,8 s)
            case 250, 280, 300, 330, 360, 400 -> {
                log(server, id, "recargando");
                shot(mc, "3-recarga-" + (t - 224));
            }
            // 4) Primera persona: guardia y su golpe; luego tu golpe contra su hoja
            case 420 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                player.setYRot(0.0f);
                player.setXRot(8.0f);
            }
            case 430 -> guard(player, true);
            case 446 -> onServer(server, id, p -> zombie(p, z -> {
                p.setYRot(0.0f);
                p.invulnerableTime = 0;
                boolean hurt = z.doHurtTarget(p);
                ComfysCombat.LOGGER.info("[DevParryChargesTest] primera persona: bloqueo hurt={} cargas={}", hurt,
                        String.format("%.2f", ParryCharges.value(p)));
            }));
            case 447, 448, 450 -> shot(mc, "4-fp-bloqueo-" + (t - 446));
            case 455 -> guard(player, false);
            // (sin guardia: tu hoja para sola el golpe del zombi, la esgrima)
            case 470 -> onServer(server, id, p -> zombie(p, z -> {
                p.setYRot(0.0f);
                p.invulnerableTime = 0;
                boolean hurt = z.doHurtTarget(p);
                ComfysCombat.LOGGER.info("[DevParryChargesTest] primera persona: tu hoja para sola hurt={} cargas={}", hurt,
                        String.format("%.2f", ParryCharges.value(p)));
            }));
            case 471, 473 -> shot(mc, "4-fp-esgrima-" + (t - 470));
            // (tu golpe contra su hoja)
            case 490 -> onServer(server, id, p -> zombie(p, z -> {
                z.invulnerableTime = 0;
                boolean hurt = z.hurt(p.damageSources().playerAttack(p), 4.0f);
                ComfysCombat.LOGGER.info("[DevParryChargesTest] tu golpe a su hoja: entra={} guardia zombi={}%", hurt,
                        Math.round(Fencing.poiseFraction(z) * 100.0f));
            }));
            case 491, 493 -> shot(mc, "4-fp-su-hoja-" + (t - 490));
            // 5) El escudito rojizo del rival: más golpes a su hoja hasta romperle la guardia
            case 505, 517, 529, 541 -> onServer(server, id, p -> zombie(p, z -> {
                z.invulnerableTime = 0;
                boolean hurt = z.hurt(p.damageSources().playerAttack(p), 4.0f);
                ComfysCombat.LOGGER.info("[DevParryChargesTest] golpe al rival: entra={} guardia zombi={}%", hurt,
                        Math.round(Fencing.poiseFraction(z) * 100.0f));
            }));
            case 510, 522, 534, 543, 547 -> shot(mc, "5-rival-" + (t - 505));
            // 6) Parry perfecto: guardia y su golpe enseguida -> no gasta carga
            case 575 -> onServer(server, id, p -> ParryCharges.devSet(p, 3.0f));
            case 600 -> guard(player, true);
            case 602 -> onServer(server, id, p -> zombie(p, z -> {
                p.setYRot(0.0f);
                p.invulnerableTime = 0;
                float before = ParryCharges.value(p);
                boolean hurt = z.doHurtTarget(p);
                ComfysCombat.LOGGER.info("[DevParryChargesTest] parry perfecto: hurt={} cargas {} -> {}", hurt,
                        String.format("%.2f", before), String.format("%.2f", ParryCharges.value(p)));
            }));
            case 603, 608 -> shot(mc, "6-perfecto-" + (t - 602));
            case 615 -> guard(player, false);
            case 620 -> {
                log(server, id, "final");
                ComfysCombat.LOGGER.info("[DevParryChargesTest] RESUMEN: bloqueos sin carga={} desgastes={} agotadas={}",
                        ParryCharges.STATS[0], ParryCharges.STATS[1], ParryCharges.STATS[2]);
            }
            // 7) Una flecha del zombi contra la guardia recién levantada: vuelve hacia él
            case 640 -> guard(player, true);
            case 641 -> onServer(server, id, p -> zombie(p, z -> {
                p.setYRot(0.0f);
                net.minecraft.world.entity.projectile.Arrow arrow = new net.minecraft.world.entity.projectile.Arrow(p.serverLevel(), z, new ItemStack(Items.ARROW), null);
                arrow.setPos(p.getX(), p.getEyeY() - 0.3, p.getZ() + 1.2);
                arrow.setDeltaMovement(0.0, 0.0, -1.2);
                p.serverLevel().addFreshEntity(arrow);
            }));
            case 650 -> {
                guard(player, false);
                ComfysCombat.LOGGER.info("[DevParryChargesTest] flechas devueltas={} apartadas={} ({})", com.comfyghoster.comfyscombat.Parry.STATS[1],
                        com.comfyghoster.comfyscombat.Parry.STATS[4], com.comfyghoster.comfyscombat.Parry.lastDeflect);
            }
            case 660 -> {
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // Levanta o baja la guardia como lo haría tu cliente (animación y mensaje al servidor)
    private static void guard(LocalPlayer player, boolean up) {
        if (up) {
            FistAnimator.playGuard(player);
        } else {
            FistAnimator.stop(player);
        }
        PacketDistributor.sendToServer(new FistPayload((up ? FistAction.GUARD_START : FistAction.GUARD_STOP).ordinal(), 0, 0, -1));
    }

    // Empieza el cooldown del dash o la esquiva de Comfy's Movements (por reflexión: Combat no depende de Movements)
    private static void clickKey(Minecraft mc, String name) {
        try {
            Class<?> c = Class.forName("com.comfyghoster.comfysmovements.client.MovementController");
            long now = (long) c.getMethod("now").invoke(null);
            Object cooldown = c.getMethod(name + "Cooldown").invoke(null);
            cooldown.getClass().getMethod("start", long.class, int.class).invoke(cooldown, now, 60);
        } catch (ReflectiveOperationException e) {
            ComfysCombat.LOGGER.info("[DevParryChargesTest] sin Movements: {}", e.toString());
        }
    }

    private static void log(MinecraftServer server, UUID id, String what) {
        onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevParryChargesTest] {}: cargas={}", what,
                String.format("%.2f", ParryCharges.value(p))));
    }

    private static void zombie(ServerPlayer p, Consumer<Zombie> action) {
        if (p.serverLevel().getEntity(zombieId) instanceof Zombie zombie) {
            action.accept(zombie);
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
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.HARD, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(55L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-cargas-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevParryChargesTest] {}", message.getString()));
    }
}
