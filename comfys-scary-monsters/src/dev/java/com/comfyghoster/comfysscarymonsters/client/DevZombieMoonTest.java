package com.comfyghoster.comfysscarymonsters.client;

import java.io.File;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.moon.MoonRules;
import com.comfyghoster.comfysscarymonsters.moon.ZombieMoon;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysscarymonsters-lunazombie.txt. Prueba la LUNA ZOMBIE en un mundo
// normal (semilla fija), en supervivencia con resistencia:
// 0) las reglas: qué noches de las primeras 2000 son de luna zombie y de sangre (nunca juntas, nunca dos zombies seguidas)
// 1) forzada (/scarymonsters zombiemoon on): el aviso del anochecer, la luna verde arriba y el cielo
// 2) una horda pequeña llegando (con visión nocturna, para que se vea) y los zombis más fuertes
// 3) los monstruos que salen solos durante un rato (la sustitución)
// 4) auto: una noche de luna de sangre (Atmosphere) y una normal: Melodies no debe poner el tema zombie
// Resultados en el log ([DevZombieMoonTest]) y capturas en run/screenshots/comfysscarymonsters-lunazombie-*.png
public final class DevZombieMoonTest {
    private static final String WORLD = "comfysscarymonsters-lunazombie";
    private static final long SEED = 4242L;
    private static int ticks = -1;
    private static long bloodNight = -1;
    private static long normalNight = -1;
    private static double ground;
    private static net.minecraft.client.CloudStatus clouds;

    private DevZombieMoonTest() {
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
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysscarymonsters-lunazombie.txt").exists()) {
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
            case 5 -> onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 900, 4, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 900, 4, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.SATURATION, 20 * 900, 4, false, false));
                p.serverLevel().setWeatherParameters(24000 * 5, 0, false, false);
                p.serverLevel().setDayTime(6000L);
                rules(p.serverLevel().getSeed());
            });
            case 10 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
            }
            // 1) Forzada: anochecer con el aviso
            case 20 -> command(server, id, "scarymonsters zombiemoon on");
            case 30 -> onServer(server, id, p -> {
                p.serverLevel().setDayTime(12500L);
                p.connection.teleport(p.getX(), p.getY(), p.getZ(), 270.0f, -12.0f);
            });
            case 60 -> onServer(server, id, p -> p.serverLevel().setDayTime(12850L));
            case 62 -> clientState(mc, "1a anochecer");
            case 100 -> shot(mc, "1-aviso");
            case 130 -> shot(mc, "1-aviso-b");
            case 200 -> onServer(server, id, p -> {
                // Volando por encima del terreno, para que ningún monte tape la luna
                ground = p.getY();
                p.getAbilities().mayfly = true;
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.serverLevel().setDayTime(18000L);
                p.connection.teleport(p.getX(), p.getY() + 30.0, p.getZ(), 0.0f, -80.0f);
            });
            case 270 -> {
                // Sin nubes delante (la opción de vídeo también apaga las de Atmosphere), para ver la luna despejada
                clouds = mc.options.cloudStatus().get();
                mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
            }
            case 280, 290, 298 -> {
                // (la luna está arriba del todo a medianoche: se mira hacia arriba desde el cliente)
                mc.player.setYRot(0.0f);
                mc.player.setXRot(-88.0f);
            }
            case 300 -> {
                clientState(mc, "1b medianoche");
                shot(mc, "1-luna");
            }
            // La luna más baja (hora 15000: a 45 grados, hacia el este), por si el color cambiara cerca del horizonte
            case 302 -> onServer(server, id, p -> p.serverLevel().setDayTime(15000L));
            case 330, 340, 348 -> {
                mc.player.setYRot(-90.0f);
                mc.player.setXRot(-45.0f);
            }
            case 350 -> shot(mc, "1-luna-baja");
            case 360 -> {
                mc.player.setYRot(90.0f);
                mc.player.setXRot(-12.0f);
            }
            case 380 -> {
                shot(mc, "1-cielo");
                if (clouds != null) {
                    mc.options.cloudStatus().set(clouds);
                }
            }
            // 2) Una horda pequeña llegando
            case 390 -> {
                onServer(server, id, p -> {
                    p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 20 * 600, 0, false, false));
                    p.getAbilities().flying = false;
                    p.getAbilities().mayfly = false;
                    p.onUpdateAbilities();
                    p.connection.teleport(p.getX(), ground, p.getZ(), 90.0f, 5.0f);
                });
                command(server, id, "kill @e[type=!player]");
            }
            // (dos segundos y medio tras limpiar: los muertos ya no cuentan en el recuento de Minecraft)
            case 440, 450, 460 -> onServer(server, id, p -> ComfysScaryMonsters.LOGGER.info("[DevZombieMoonTest] 2 horda directa: {} zombis",
                    ZombieMoon.spawnHorde(p.serverLevel(), p)));
            case 560, 700 -> faceNearestZombie(server, id);
            case 570 -> {
                shot(mc, "2-horda");
                zombies(server, id, "2a horda a los 8 s");
            }
            case 710 -> {
                shot(mc, "2-horda-cerca");
                zombies(server, id, "2b horda a los 15 s");
            }
            // 3) Lo que sale solo durante 40 s (con la sustitución por zombis)
            case 720 -> command(server, id, "kill @e[type=!player]");
            case 1520 -> monsters(server, id, "3 tras 40 s de luna zombie");
            // 4) Automático: luna de sangre (sin zombie) y una noche normal
            case 1530 -> {
                command(server, id, "kill @e[type=!player]");
                command(server, id, "scarymonsters zombiemoon auto");
                onServer(server, id, p -> {
                    p.removeEffect(MobEffects.NIGHT_VISION);
                    p.serverLevel().setDayTime(bloodNight * 24000L + 18000L);
                    p.connection.teleport(p.getX(), p.getY(), p.getZ(), 0.0f, -80.0f);
                });
            }
            case 1640 -> {
                clientState(mc, "4a noche de sangre " + bloodNight);
                shot(mc, "4-sangre");
            }
            case 1650 -> onServer(server, id, p -> p.serverLevel().setDayTime(normalNight * 24000L + 18000L));
            case 1800 -> {
                clientState(mc, "4b noche normal " + normalNight);
                shot(mc, "4-normal");
                command(server, id, "scarymonsters zombiemoon");
            }
            case 1900 -> {
                ComfysScaryMonsters.LOGGER.info("[DevZombieMoonTest] fin");
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // 0) Las reglas: en las primeras 2000 noches de este mundo
    private static void rules(long seed) {
        long salt = MoonRules.worldSalt(seed);
        double chance = com.comfyghoster.comfysscarymonsters.Config.ZOMBIE_MOON_CHANCE.get();
        int zombie = 0;
        int blood = 0;
        int both = 0;
        int twice = 0;
        StringBuilder first = new StringBuilder();
        boolean last = false;
        for (long n = 0; n < 2000; n++) {
            boolean z = MoonRules.zombieMoon(salt, n, chance);
            boolean b = MoonRules.bloodMoon(n);
            zombie += z ? 1 : 0;
            blood += b ? 1 : 0;
            both += z && b ? 1 : 0;
            twice += z && last ? 1 : 0;
            last = z;
            if (z && first.length() < 120) {
                first.append(n).append(' ');
            }
            if (b && !z && bloodNight < 0 && n > 2) {
                bloodNight = n;
            }
            if (!b && !z && normalNight < 0 && n > 2 && bloodNight > 0 && n > bloodNight + 1) {
                normalNight = n;
            }
        }
        ComfysScaryMonsters.LOGGER.info("[DevZombieMoonTest] 0 reglas (2000 noches, chance {}): zombie={} (1 de cada {}), sangre={}, "
                + "juntas={}, zombie dos seguidas={}. Primeras zombie: {}", chance, zombie, String.format("%.1f", 2000.0 / Math.max(1, zombie)),
                blood, both, twice, first);
        // Y con otra semilla, otras noches
        long otherSalt = MoonRules.worldSalt(seed + 1);
        StringBuilder other = new StringBuilder();
        for (long n = 0; n < 200 && other.length() < 80; n++) {
            if (MoonRules.zombieMoon(otherSalt, n, chance)) {
                other.append(n).append(' ');
            }
        }
        ComfysScaryMonsters.LOGGER.info("[DevZombieMoonTest] 0 con la semilla+1, primeras zombie: {}. Noche de sangre de prueba: {}, normal: {}",
                other, bloodNight, normalNight);
    }

    // Lo que ve el cliente: la API (lo que mandó el servidor) y, si está, Atmosphere (evento lunar que dibuja)
    private static void clientState(Minecraft mc, String what) {
        Level level = mc.level;
        String atmosphere = "-";
        try {
            Class<?> lunar = Class.forName("com.comfyghoster.comfysatmosphere.sky.LunarEvents");
            atmosphere = String.valueOf(lunar.getMethod("current", Level.class).invoke(null, level));
        } catch (ReflectiveOperationException | LinkageError e) {
            atmosphere = "sin Atmosphere";
        }
        ComfysScaryMonsters.LOGGER.info("[DevZombieMoonTest] {}: cliente tonight={} activa={} noche={} hora={} | Atmosphere={}", what,
                com.comfyghoster.comfysscarymonsters.api.LunarEventsApi.tonight(level), ZombieMoon.active(level),
                MoonRules.nightIndex(level.getDayTime()), level.getDayTime() % 24000L, atmosphere);
    }

    private static void zombies(MinecraftServer server, UUID id, String what) {
        onServer(server, id, p -> {
            List<Mob> list = p.serverLevel().getEntitiesOfClass(Mob.class, new AABB(p.position(), p.position()).inflate(64.0),
                    m -> m.isAlive() && ZombieMoon.isMoonZombie(m));
            double nearest = Double.MAX_VALUE;
            String sample = "";
            for (Mob m : list) {
                nearest = Math.min(nearest, m.distanceTo(p));
                if (sample.isEmpty()) {
                    sample = String.format("%s vida=%.1f/%.1f velocidad=%.3f (base %.3f) armadura=%.1f", BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()),
                            m.getHealth(), m.getMaxHealth(), m.getAttributeValue(Attributes.MOVEMENT_SPEED),
                            m.getAttributeBaseValue(Attributes.MOVEMENT_SPEED), m.getAttributeValue(Attributes.ARMOR));
                }
            }
            ComfysScaryMonsters.LOGGER.info("[DevZombieMoonTest] {}: {} zombis a 64 bloques, el más cerca a {} bloques. Ejemplo: {}", what,
                    list.size(), String.format("%.1f", nearest), sample);
        });
    }

    private static void monsters(MinecraftServer server, UUID id, String what) {
        onServer(server, id, p -> {
            java.util.TreeMap<String, Integer> count = new java.util.TreeMap<>();
            for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, new AABB(p.position(), p.position()).inflate(128.0),
                    m -> m.isAlive() && m instanceof Enemy)) {
                count.merge(BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).getPath(), 1, Integer::sum);
            }
            ComfysScaryMonsters.LOGGER.info("[DevZombieMoonTest] {}: monstruos a 128 bloques {}", what, count);
        });
    }

    private static void faceNearestZombie(MinecraftServer server, UUID id) {
        onServer(server, id, p -> {
            Mob best = null;
            for (Mob m : p.serverLevel().getEntitiesOfClass(Mob.class, new AABB(p.position(), p.position()).inflate(64.0),
                    m -> m.isAlive() && ZombieMoon.isMoonZombie(m))) {
                if (best == null || m.distanceToSqr(p) < best.distanceToSqr(p)) {
                    best = m;
                }
            }
            if (best != null) {
                Vec3 d = best.position().subtract(p.position());
                float yaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0);
                p.connection.teleport(p.getX(), p.getY(), p.getZ(), yaw, 5.0f);
            }
        });
    }

    private static void command(MinecraftServer server, UUID id, String command) {
        onServer(server, id, p -> server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4), command));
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(SEED, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysscarymonsters-lunazombie-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysScaryMonsters.LOGGER.info("[DevZombieMoonTest] {}", message.getString()));
    }
}
