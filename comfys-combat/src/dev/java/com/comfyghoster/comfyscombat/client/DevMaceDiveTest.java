package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Knockdown;
import com.comfyghoster.comfyscombat.MaceSlam;
import com.comfyghoster.comfyscombat.Swords;
import com.comfyghoster.comfyscombat.ThrownMace;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-picado.txt. EL MAZO en Comfy's Combat:
//  1) la postura pesada a dos manos (3ª y 1ª persona)
//  2) un combo contra un zombi (capturas del golpe), y el lanzador + el remate BUMERÁN (mirando arriba)
//  3) el AZOTE cargado: los bloques saltan (solo dibujo: se comparan los bloques antes y después) y los zombis vuelan y caen derribados
//  4) el LANZAMIENTO LIBRE: la postura alzada, el lanzamiento, el rebote, la baliza de luz de noche (de lejos y de cerca) y la recogida:
//     en el inventario debe quedar EXACTAMENTE un mazo, con sus encantamientos y su nombre
//  5) el mazo lanzado al vacío y a la lava: vuelve solo al inventario
//  6) el golpe aplastante de Minecraft sigue funcionando cayendo con el mazo
// Capturas en run/screenshots/comfyscombat-picado-*.png y resultados en el registro ("[DevMaceDiveTest]")
public final class DevMaceDiveTest {
    private static final String WORLD = "comfyscombat-picado";
    private static int ticks = -1;
    private static int groundY;
    private static final List<UUID> MOBS = new ArrayList<>();
    private static final Map<BlockPos, BlockState> BEFORE = new HashMap<>();
    private static ItemStack original = ItemStack.EMPTY;
    private static float healthBefore;

    private DevMaceDiveTest() {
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
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfyscombat-picado.txt").exists()) {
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
        if (t == 5) {
            onServer(server, id, p -> {
                server.setDifficulty(Difficulty.EASY, true);
                p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 900, 4, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.SATURATION, 20 * 900, 1, false, false));
                p.serverLevel().setDayTime(6000L);
                groundY = (int) Math.floor(p.getY());
                p.getInventory().clearContent();
                p.getInventory().selected = 0;
                p.getInventory().setItem(0, testMace(p));
                p.teleportTo(p.serverLevel(), 0.5, groundY, 0.5, 0.0f, 0.0f);
            });
            return;
        }
        if (t < 40) {
            return;
        }
        if (ground == null) {
            try {
                String text = java.nio.file.Files.readString(new File(mc.gameDirectory, "comfyscombat-picado.txt").toPath());
                ground = text.contains("suelo");
                high = text.contains("altura");
            } catch (java.io.IOException e) {
                ground = false;
            }
        }
        if (high) {
            highScript(mc, server, player, id, t - 40);
        } else if (ground) {
            groundScript(mc, server, player, id, t - 40);
        } else {
            script(mc, server, player, id, t - 40);
        }
    }

    // El mazo de prueba: Densidad III, Irrompibilidad II y un nombre (para comprobar que vuelve igual)
    private static ItemStack testMace(ServerPlayer p) {
        ItemStack mace = new ItemStack(Items.MACE);
        var enchantments = p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        mace.enchant(enchantments.getOrThrow(Enchantments.DENSITY), 3);
        mace.enchant(enchantments.getOrThrow(Enchantments.UNBREAKING), 2);
        mace.set(DataComponents.CUSTOM_NAME, Component.literal("Mazo de prueba"));
        return mace;
    }

    // Con la palabra "suelo" en el marcador: el picado SIN enemigo debajo. Salto normal de perfil, igual en 1ª persona, caída de 6 bloques,
    // salto con un zombi pegado delante, dejar de mirar abajo a mitad, y mirando al frente (no debe salir)
    private static Boolean ground;
    private static final String[] GROUND = { "salto", "salto-1p", "alto", "zombi", "arriba", "frente" };
    private static int landedAt;
    private static boolean dived;

    private static void groundScript(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, int s) {
        int round = s / 60;
        int t = s % 60;
        if (round >= GROUND.length) {
            ComfysCombat.LOGGER.info("[DevMaceDiveTest] fin");
            mc.stop();
            return;
        }
        String name = GROUND[round];
        if (t == 0) {
            landedAt = -1;
            dived = false;
            onServer(server, id, p -> {
                clearMobs(p.serverLevel());
                p.removeAllEffects();
                p.setHealth(p.getMaxHealth());
                p.getInventory().setItem(0, new ItemStack(Items.MACE));
                p.teleportTo(p.serverLevel(), 0.5, groundY, 0.5, 0.0f, 80.0f);
                if (name.equals("zombi")) {
                    spawnZombie(p.serverLevel(), 0.5, groundY, 1.7, 400.0f);
                }
            });
        }
        mc.options.setCameraType(name.equals("salto-1p") ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
        look(player, 0.0f, name.equals("frente") || name.equals("arriba") && t > 28 ? 5.0f : name.equals("salto") || name.equals("alto") ? 35.0f : 60.0f);
        if (name.equals("salto") || name.equals("alto")) {
            side(player);
        }
        if (t == 24) {
            if (name.equals("alto") || name.equals("arriba")) {
                onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, groundY + 6.0, 0.5, 0.0f, 60.0f));
            } else {
                player.jumpFromGround();
            }
        }
        if (t == 27) {
            KeyMapping.click(mc.options.keyAttack.getKey());
        }
        dived |= MaceDive.isActive();
        if (t > 27 && landedAt < 0 && player.onGround()) {
            landedAt = t;
        }
        if (t >= 26 && t < 58) {
            shot(mc, "suelo-" + name + "-" + t);
        }
        if (t == 59) {
            ComfysCombat.LOGGER.info("[DevMaceDiveTest] SUELO {}: picado={} toca suelo en t={} vida={} zombi={}", name, dived, landedAt,
                    player.getHealth(), zombieHealth(server));
        }
    }

    // Con la palabra "altura": el mazo AMORTIGUA la caída. Desde 8 bloques (no le da tiempo: duele), 14, 25 (3ª persona, 1ª, con un zombi debajo y
    // en creativo) y 60. Al final, las piernas: corriendo con el mazo alzado y andando con la guardia de puños (de perfil)
    private static boolean high;
    private static final String[] HIGH = { "8", "25-lado", "60-lado", "25-1p", "25-zombi", "25-creativo", "mazo-correr-1p", "mazo-correr", "mazo-normal",
            "guardia-andar", "guardia-normal" };
    private static final StringBuilder legLog = new StringBuilder();
    // La cámara a un lado del jugador (solo en las pruebas de las piernas)
    private static boolean sideCamera;
    private static boolean sideReady;
    private static boolean otherSide;

    private static void sideCamera() {
        if (sideReady) {
            return;
        }
        sideReady = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles.class, event -> {
            LocalPlayer p = Minecraft.getInstance().player;
            if (!sideCamera || p == null) {
                return;
            }
            try {
                var set = net.minecraft.client.Camera.class.getDeclaredMethod("setPosition", net.minecraft.world.phys.Vec3.class);
                set.setAccessible(true);
                set.invoke(event.getCamera(), p.getPosition((float) event.getPartialTick()).add(0.0, otherSide ? 0.5 : 1.1, otherSide ? 3.6 : -3.6));
                event.setYaw(otherSide ? 180.0f : 0.0f);
                event.setPitch(3.0f);
            } catch (ReflectiveOperationException e) {
                ComfysCombat.LOGGER.error("camara", e);
            }
        });
    }
    private static float worst;

    private static void highScript(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, int s) {
        int round = s / 100;
        int t = s % 100;
        if (round >= HIGH.length) {
            ComfysCombat.LOGGER.info("[DevMaceDiveTest] fin");
            mc.stop();
            return;
        }
        String name = HIGH[round];
        boolean legs = name.startsWith("mazo") || name.startsWith("guardia");
        if (t == 0) {
            landedAt = -1;
            dived = false;
            worst = 20.0f;
            onServer(server, id, p -> {
                clearMobs(p.serverLevel());
                p.removeAllEffects();
                p.setGameMode(name.equals("25-creativo") ? GameType.CREATIVE : GameType.SURVIVAL);
                p.setHealth(p.getMaxHealth());
                p.getFoodData().setFoodLevel(18);
                p.getInventory().setItem(0, name.startsWith("guardia") ? ItemStack.EMPTY : new ItemStack(Items.MACE));
                p.teleportTo(p.serverLevel(), 0.5, groundY, 0.5, 0.0f, 60.0f);
                if (name.equals("25-zombi")) {
                    spawnZombie(p.serverLevel(), 0.5, groundY, 0.5, 400.0f);
                }
            });
        }
        mc.options.setCameraType(name.endsWith("1p") ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
        sideCamera();
        sideCamera = legs || name.endsWith("-lado");
        otherSide = !legs;
        look(player, legs ? -90.0f : 0.0f, legs ? 8.0f : name.endsWith("1p") ? 80.0f : 35.0f);
        if (legs) {
            boolean plain = name.contains("normal");
            mc.options.keyUse.setDown(!plain && t >= 14 && t < 90);
            mc.options.keyUp.setDown(t >= 24 && t < 80);
            if (name.startsWith("mazo") && t >= 26 && t < 80) {
                player.setSprinting(true);
            }
            if (t >= 34 && t < 70) {
                var model = ((net.minecraft.client.renderer.entity.player.PlayerRenderer) mc.getEntityRenderDispatcher().<net.minecraft.client.player.AbstractClientPlayer>getRenderer(player)).getModel();
                legLog.append(String.format("%.0f/%.0f ", Math.toDegrees(model.rightLeg.xRot), Math.toDegrees(model.leftLeg.xRot)));
            }
            if (t == 70) {
                ComfysCombat.LOGGER.info("[DevMaceDiveTest] ANGULOS {}: {}", name, legLog);
                legLog.setLength(0);
            }
            if (t >= 20 && t < 64 && t % 2 == 0) {
                shot(mc, "altura-" + name + "-" + t);
            }
            if (t == 60) {
                ComfysCombat.LOGGER.info("[DevMaceDiveTest] PIERNAS {}: alzado={} cubierto={} velocidad={}", name, MaceThrowClient.isRaised(),
                        FistAnimator.isGuarding(player), String.format("%.3f", player.getX() - player.xo));
            }
            return;
        }
        if (!name.endsWith("1p")) {
            side(player);
        }
        if (t == 10) {
            double height = Integer.parseInt(name.split("-")[0]);
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), 0.5, groundY + height, 0.5, 0.0f, 60.0f));
        }
        if (t == 13) {
            KeyMapping.click(mc.options.keyAttack.getKey());
        }
        dived |= MaceDive.isActive();
        if (t > 13 && landedAt < 0 && player.onGround()) {
            landedAt = t;
        }
        if (t == 10) {
            worst = 20.0f;
        }
        worst = Math.min(worst, player.getHealth());
        if (t >= 13 && t < 92) {
            shot(mc, "altura-" + name + "-" + t);
        }
        if (t == 98) {
            ComfysCombat.LOGGER.info("[DevMaceDiveTest] ALTURA {}: picado={} toca suelo en t={} vida minima={} desgaste={} zombi={} ocupado={}", name,
                    dived, landedAt, worst, player.getMainHandItem().getDamageValue(), zombieHealth(server), MaceDive.isBusy());
        }
    }

    private static double top;
    private static int standId = -1;

    // Cae desde 6 bloques sobre un zombi mirando abajo, un clic; luego dos clics más en el aire para encadenar. Después en 1ª persona, sin
    // nadie debajo, con Ráfaga de viento, y mirando al frente
    private static void script(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, int s) {
        int round = s / 110;
        int t = s % 110;
        if (round >= 4) {
            ComfysCombat.LOGGER.info("[DevMaceDiveTest] fin");
            mc.stop();
            return;
        }
        if (t == 0) {
            top = 0;
            mc.options.setCameraType(round == 1 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            onServer(server, id, p -> {
                clearMobs(p.serverLevel());
                p.setHealth(p.getMaxHealth());
                p.removeAllEffects();
                ItemStack mace = new ItemStack(Items.MACE);
                if (round == 3) {
                    mace.enchant(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.WIND_BURST), 1);
                }
                p.getInventory().setItem(0, mace);
                if (round != 2) {
                    spawnZombie(p.serverLevel(), 0.5, groundY, 0.5, 400.0f);
                }
                p.teleportTo(p.serverLevel(), 0.5, groundY + 6.0, 0.5, 0.0f, 80.0f);
            });
        }
        look(player, 0.0f, round == 4 ? 10.0f : round == 0 ? 32.0f : 80.0f);
        if (t == 1) {
            onServer(server, id, p -> {
                var stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                stand.moveTo(6.0, groundY + 1.0, 0.5, 90.0f, 0.0f);
                stand.setInvisible(true);
                stand.setNoGravity(true);
                p.serverLevel().addFreshEntity(stand);
                standId = stand.getId();
            });
        }
        var stand = mc.level.getEntity(standId);
        boolean outside = false;
        mc.setCameraEntity(outside ? stand : player);
        if (round == 0) {
            side(player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (outside) {
            stand.setPos(4.5, player.getY() - 0.9, player.getZ());
            stand.setYRot(90.0f);
            stand.yRotO = 90.0f;
            stand.setYHeadRot(90.0f);
            ((LivingEntity) stand).yHeadRotO = 90.0f;
            stand.xo = stand.getX();
            stand.yo = stand.getY();
            stand.zo = stand.getZ();
            mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(player.getX(), player.getY(),
                    player.getZ(), 0.0f, 80.0f, player.onGround()));
        }
        if (t == 6 || (t >= 20 && t <= 108 && t % 2 == 0)) {
            KeyMapping.click(mc.options.keyAttack.getKey());
        }
        if (t >= 2) {
            top = t > 16 ? Math.max(top, player.getY() - groundY) : 0;
        }
        if (true) {
            ComfysCombat.LOGGER.info("[DevMaceDiveTest] r{} t{} y={} vy={} caida={} activo={} vida={} zombi={}", round, t,
                    String.format("%.2f", player.getY() - groundY), String.format("%.2f", player.getDeltaMovement().y), player.fallDistance,
                    MaceDive.isActive() + "/parpadea=" + FistController.isAirBlinking(player), player.getHealth(), zombieHealth(server));
        }
        if (round <= 1 && t >= 8 && t < 36) {
            shot(mc, "r" + round + "-" + (100 + t));
        }
        if (t == 109) {
            ComfysCombat.LOGGER.info("[DevMaceDiveTest] RESUMEN r{} altura tras el golpe={} vida={} zombi={}", round, String.format("%.2f", top),
                    player.getHealth(), zombieHealth(server));
        }
    }

    private static String zombieHealth(MinecraftServer server) {
        for (UUID uuid : MOBS) {
            if (server.overworld().getEntity(uuid) instanceof LivingEntity living) {
                return String.format("%.1f", living.getHealth());
            }
        }
        return "-";
    }

    private static void look(LocalPlayer player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yRotO = yaw;
        player.xRotO = pitch;
    }

    // (de perfil: el cuerpo girado 90° respecto a la cámara)
    private static void side(LocalPlayer player) {
        player.yBodyRot = -90.0f;
        player.yBodyRotO = -90.0f;
        player.yHeadRot = -90.0f;
        player.yHeadRotO = -90.0f;
    }

    private static void face(LocalPlayer player, ThrownMace mace) {
        double dx = mace.getX() - player.getX();
        double dz = mace.getZ() - player.getZ();
        double dy = mace.getY() + 1.5 - player.getEyeY();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        look(player, yaw, pitch);
    }

    private static ThrownMace clientMace(Minecraft mc) {
        for (var e : mc.level.entitiesForRendering()) {
            if (e instanceof ThrownMace mace) {
                return mace;
            }
        }
        return null;
    }

    private static List<ThrownMace> thrown(ServerLevel level) {
        return level.getEntitiesOfClass(ThrownMace.class, new AABB(-200, level.getMinBuildHeight() - 64, -200, 200, 400, 200));
    }

    private static int countMaces(ServerPlayer p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (Swords.isMace(p.getInventory().getItem(i))) {
                n += p.getInventory().getItem(i).getCount();
            }
        }
        return n;
    }

    private static ItemStack findMace(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (Swords.isMace(p.getInventory().getItem(i))) {
                return p.getInventory().getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    private static LivingEntity spawnZombie(ServerLevel level, double x, double y, double z, float health) {
        Zombie zombie = EntityType.HUSK.create(level);
        zombie.moveTo(x, y, z, 180.0f, 0.0f);
        zombie.setYHeadRot(180.0f);
        zombie.setYBodyRot(180.0f);
        zombie.setSilent(true);
        zombie.setPersistenceRequired();
        // (sin setNoAi: un mob sin IA no tiene física, no saltaría ni caería; lentitud enorme para que no se mueva)
        zombie.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 120, 10, false, false));
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        zombie.setHealth(health);
        level.addFreshEntity(zombie);
        MOBS.add(zombie.getUUID());
        return zombie;
    }

    private static List<LivingEntity> mobs(ServerLevel level) {
        List<LivingEntity> list = new ArrayList<>();
        for (UUID uuid : MOBS) {
            if (level.getEntity(uuid) instanceof LivingEntity living && living.isAlive()) {
                list.add(living);
            }
        }
        return list;
    }

    private static void logMobs(ServerLevel level, String what) {
        for (LivingEntity mob : mobs(level)) {
            ComfysCombat.LOGGER.info("[DevMaceDiveTest] {}: zombi en {} vida={} derribado={} en el suelo={}", what, mob.blockPosition(), mob.getHealth(),
                    Knockdown.isDown(mob), mob.onGround());
        }
    }

    private static void clearMobs(ServerLevel level) {
        for (LivingEntity mob : mobs(level)) {
            mob.discard();
        }
        MOBS.clear();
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
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.EASY, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(56L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-picado-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevMaceDiveTest] {}", message.getString()));
    }
}
