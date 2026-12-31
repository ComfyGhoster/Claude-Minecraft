package com.comfyghoster.comfysscarymonsters.client;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.MobAnim;
import com.comfyghoster.comfysscarymonsters.MobAnimPayload;
import com.mojang.authlib.GameProfile;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: ¿se mueven los zombis y esqueletos como el jugador? Solo con el archivo run/comfysscarymonsters-jugador.txt, que
// dice las escenas (una por línea): pasear, perseguir, correr, golpes, armas, ataque, gatear, posturas, horda. Una fila de mobs avanza de lado
// ante una cámara fija a su costado; el primero de la fila es un JUGADOR de referencia (Alex, solo en este ordenador) que hace lo mismo que el
// segundo, el zombi: se comparan de un vistazo. Capturas en run/screenshots/jugador-<escena>-NN.png y lo medido en el registro con "[P]"
public final class DevPlayerAnimTest {
    private static final String WORLD = "comfysscarymonsters-jugador";
    private static final double GAP = 1.7;
    private static int ticks = -1;
    private static int sceneTicks;
    private static final List<String> SCENES = new ArrayList<>();
    private static int scene;
    private static final List<UUID> MOBS = new ArrayList<>();
    private static ArmorStand camera;
    // (el nombre da la skin: Alex9 = Alex; el jugador de la prueba es Steve21, y dos iguales tendrían el mismo UUID)
    private static final String REFERENCE = "Alex9";
    private static RemotePlayer reference;
    private static float lastHealth = -1.0F;
    private static final int[] SWUNG = { -100 };
    private static final long[] FRAMES = new long[2];
    private static final int TURN = 90;
    private static final double[] TOTAL = new double[2];

    private DevPlayerAnimTest() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Post.class, event -> FRAMES[0]++);
    }

    private static void log(String text, Object... args) {
        ComfysScaryMonsters.LOGGER.info("[P] " + text, args);
    }

    private static void server(Consumer<ServerPlayer> work) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                work.accept(p);
            }
        });
    }

    private static List<Mob> mobs(ServerLevel level) {
        List<Mob> out = new ArrayList<>();
        for (UUID id : MOBS) {
            if (level.getEntity(id) instanceof Mob mob) {
                out.add(mob);
            }
        }
        return out;
    }

    // (otros mods cambian la pantalla de título: vale cualquiera que lleve un rato)
    private static int waited;

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            File marker = new File(mc.gameDirectory, "comfysscarymonsters-jugador.txt");
            if (mc.screen != null && mc.level == null && mc.getOverlay() == null && marker.exists() && ++waited > 60) {
                ticks = 0;
                try {
                    for (String line : Files.readAllLines(marker.toPath())) {
                        if (!line.isBlank()) {
                            SCENES.add(line.trim());
                        }
                    }
                } catch (java.io.IOException e) {
                    throw new IllegalStateException(e);
                }
                mc.getWindow().setWindowed(1600, 620);
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        mc.options.hideGui = true;
        mc.options.bobView().set(false);
        if (mc.screen != null && t < 60) {
            mc.setScreen(null);
        }
        if (t == 5) {
            server(p -> {
                p.setGameMode(GameType.CREATIVE);
                p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200000, 0, false, false));
                p.serverLevel().setDayTime(6000L);
            });
        }
        if (t < 40) {
            return;
        }
        if (scene >= SCENES.size()) {
            log("FIN");
            ticks = Integer.MIN_VALUE / 2;
            mc.stop();
            return;
        }
        try {
            run(mc, SCENES.get(scene), sceneTicks++);
        } catch (RuntimeException e) {
            ComfysScaryMonsters.LOGGER.error("[P] fallo en la escena {}", SCENES.get(scene), e);
            next(mc);
        }
    }

    private static void next(Minecraft mc) {
        if (reference != null) {
            mc.level.removeEntity(reference.getId(), Entity.RemovalReason.DISCARDED);
            reference = null;
        }
        server(p -> mobs(p.serverLevel()).forEach(Entity::discard));
        server(p -> MOBS.clear());
        scene++;
        sceneTicks = 0;
    }

    private static void run(Minecraft mc, String name, int t) {
        // "veloz36" = todos a velocidad 0,36 sin perseguir a nadie; "estilo36" = igual, cambiando el estilo al correr a mitad
        if (name.startsWith("veloz") || name.startsWith("estilo")) {
            row(mc, name, t, 100);
            return;
        }
        switch (name) {
            case "pasear", "perseguir", "correr" -> row(mc, name, t, 110);
            case "golpes" -> row(mc, name, t, 130);
            case "armas" -> row(mc, name, t, 130);
            case "ataque" -> attack(mc, t);
            case "gatear", "posturas", "muerte", "arco", "duelo" -> still(mc, name, t);
            case "horda" -> horde(mc, t);
            case "uno", "espada", "forcejeo", "espadaesq", "pelea", "peleaespada", "esqueleto" -> fight(mc, name, t);
            case "doblez" -> bend(mc, t);
            default -> next(mc);
        }
    }

    // ---- La fila

    private static Mob add(ServerPlayer p, EntityType<? extends Mob> type, int place, boolean baby, Item held, boolean armor) {
        ServerLevel level = p.serverLevel();
        Mob mob = type.create(level);
        mob.moveTo(0.5 - place * GAP, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 0, 40), 40.5, -90.0F, 0.0F);
        mob.setYBodyRot(-90.0F);
        mob.setYHeadRot(-90.0F);
        mob.setBaby(baby);
        mob.setPersistenceRequired();
        mob.goalSelector.removeAllGoals(goal -> true);
        mob.targetSelector.removeAllGoals(goal -> true);
        mob.setItemSlot(EquipmentSlot.MAINHAND, held == null ? ItemStack.EMPTY : new ItemStack(held));
        mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(armor ? Items.IRON_HELMET : Items.LEATHER_HELMET));
        if (armor) {
            mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            mob.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            mob.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        }
        level.addFreshEntity(mob);
        MOBS.add(mob.getUUID());
        return mob;
    }

    private static void row(Minecraft mc, String name, int t, int end) {
        boolean strikes = name.equals("golpes") || name.equals("armas");
        if (t == 0) {
            server(p -> {
                if (name.equals("armas")) {
                    add(p, EntityType.ZOMBIE, 1, false, Items.IRON_SWORD, false);
                    add(p, EntityType.HUSK, 2, false, Items.IRON_AXE, true);
                    add(p, EntityType.ZOMBIE_VILLAGER, 3, false, Items.IRON_SHOVEL, false);
                    add(p, EntityType.DROWNED, 4, false, Items.TRIDENT, false);
                    add(p, EntityType.ZOMBIE, 5, true, Items.IRON_SWORD, false);
                    add(p, EntityType.SKELETON, 6, false, Items.IRON_SWORD, false);
                    add(p, EntityType.STRAY, 7, false, Items.IRON_PICKAXE, true);
                    add(p, EntityType.WITHER_SKELETON, 8, false, Items.STONE_SWORD, false);
                } else {
                    add(p, EntityType.ZOMBIE, 1, false, null, false);
                    add(p, EntityType.HUSK, 2, false, null, true);
                    add(p, EntityType.ZOMBIE_VILLAGER, 3, false, null, false);
                    add(p, EntityType.DROWNED, 4, false, null, false);
                    add(p, EntityType.ZOMBIE, 5, true, null, false);
                    add(p, EntityType.SKELETON, 6, false, null, false);
                    add(p, EntityType.STRAY, 7, false, Items.BOW, true);
                    add(p, EntityType.ZOMBIFIED_PIGLIN, 8, false, Items.GOLDEN_SWORD, false);
                }
            });
        }
        boolean free = name.startsWith("veloz") || name.startsWith("estilo");
        double speed = free ? Integer.parseInt(name.replaceAll("\\D", "")) / 23.0 : name.equals("correr") ? 1.9 : 1.0;
        if (name.startsWith("estilo") && (t == 1 || t == 62 || t == 99)) {
            style(t == 62 ? "REALISTIC" : "CARTOON");
        }
        if (t % 5 == 1) {
            boolean chase = !name.equals("pasear") && !free;
            server(p -> {
                for (Mob mob : mobs(p.serverLevel())) {
                    mob.setAggressive(chase && !(mob.getMainHandItem().is(Items.BOW)));
                    if (!strikes) {
                        double base = mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
                        // (todos a la misma velocidad: 0,23 es la de un zombi)
                        mob.getNavigation().moveTo(mob.getX() + 12.0, mob.getY(), 40.5, speed * 0.23 / base);
                    }
                }
            });
        }
        if (strikes && t >= 30 && t % 24 == 6) {
            server(p -> mobs(p.serverLevel()).forEach(mob -> mob.swing(InteractionHand.MAIN_HAND)));
        }
        Mob first = clientMob(mc, 0);
        follow(mc, first, name);
        if (first != null) {
            double x = first.getX() - 3.5 * GAP + GAP * 0.5;
            camera(mc, x, first.getY() + 0.2, 40.5 - 8.2, 0.0F, 6.0F);
        }
        int from = strikes ? 54 : 50;
        if (t >= from && t < from + 26 && (strikes || t % 2 == 0)) {
            shot(mc, name, t - from);
        }
        if (t == from + 4) {
            for (int i = 0; i < MOBS.size(); i++) {
                Mob mob = clientMob(mc, i);
                MobDoubles.Entry entry = mob == null ? null : MobDoubles.entry(mob);
                if (mob != null && entry != null) {
                    log("{} {} velocidad={} corre={} rapido={}", name, mob.getType().toShortString(), Math.hypot(mob.getX() - mob.xo, mob.getZ() - mob.zo),
                            entry.twin.isRunning(), entry.fast);
                }
                log("{} {}: doble={} peso={} pasos={} golpe={}", name, mob == null ? "-" : mob.getType().toShortString(), entry != null,
                        entry == null ? 0 : entry.weight, entry != null && entry.hasSteps, entry != null && entry.strikes.isActive());
            }
        }
        if (t >= end) {
            next(mc);
        }
    }

    // El estilo al correr del jugador (Comfy's Animations), como si lo cambiara en los ajustes
    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void style(String value) {
        try {
            var option = (net.neoforged.neoforge.common.ModConfigSpec.ConfigValue) Class.forName("com.comfyghoster.comfysanimations.Config").getField("RUN_STYLE").get(null);
            option.set(Enum.valueOf((Class) option.get().getClass(), value));
            log("estilo {}", value);
        } catch (ReflectiveOperationException | LinkageError e) {
            log("sin estilo: {}", e.toString());
        }
    }

    private static Mob clientMob(Minecraft mc, int index) {
        if (index >= MOBS.size()) {
            return null;
        }
        UUID id = MOBS.get(index);
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity.getUUID().equals(id) && entity instanceof Mob mob) {
                return mob;
            }
        }
        return null;
    }

    // El jugador de referencia: un jugador de verdad en este ordenador, un paso por delante del primer mob, que se mueve igual
    private static void follow(Minecraft mc, Mob mob, String name) {
        if (mob == null) {
            return;
        }
        if (reference == null) {
            reference = new RemotePlayer(mc.level, new GameProfile(net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(REFERENCE), REFERENCE)) {
                // (se coloca en su propio tick, como un jugador de verdad: así sus animaciones ven que se mueve)
                @Override
                public void tick() {
                    super.tick();
                    Mob mob = clientMob(Minecraft.getInstance(), 0);
                    if (mob != null) {
                        copy(this, mob);
                    }
                }

                @Override
                public boolean shouldShowName() {
                    return false;
                }
            };
            reference.setId(-77);
            reference.moveTo(mob.getX() + GAP, mob.getY(), mob.getZ(), -90.0F, 0.0F);
            mc.level.addEntity(reference);
        }
        if (mob.swinging && mob.swingTime <= 0 && ticks - SWUNG[0] > 6) {
            SWUNG[0] = ticks;
            strike(reference, mob);
        }
    }

    private static void copy(RemotePlayer reference, Mob mob) {
        reference.setItemSlot(EquipmentSlot.MAINHAND, mob.getMainHandItem());
        reference.setPos(mob.getX() + GAP, mob.getY(), mob.getZ());
        reference.xo = mob.xo + GAP;
        reference.yo = mob.yo;
        reference.zo = mob.zo;
        reference.xOld = reference.xo;
        reference.yOld = reference.yo;
        reference.zOld = reference.zo;
        reference.setOnGround(mob.onGround());
        reference.setYRot(mob.getYRot());
        reference.yBodyRot = mob.yBodyRot;
        reference.yBodyRotO = mob.yBodyRotO;
        reference.yHeadRot = mob.yHeadRot;
        reference.yHeadRotO = mob.yHeadRotO;
    }

    // El jugador de referencia da un golpe de verdad de Comfy's Combat (el de su combo)
    private static int strikes;

    private static void strike(AbstractClientPlayer player, Mob mob) {
        try {
            Class<?> type = Class.forName("com.comfyghoster.comfyscombat.Strike");
            boolean sword = !mob.getMainHandItem().isEmpty();
            String[] names = sword ? new String[] { "SLASH_R", "SLASH_L", "OVERHEAD" } : new String[] { "CROSS", "HOOK", "JAB", "RIGHT_HOOK" };
            // (el mismo que le toca al zombi: empieza por su número)
            String name = names[Math.floorMod(mob.getId() + strikes++, names.length)];
            @SuppressWarnings({ "unchecked", "rawtypes" })
            Object strike = Enum.valueOf((Class) type, name);
            Method play = Class.forName("com.comfyghoster.comfyscombat.client.FistAnimator").getMethod("playStrike", AbstractClientPlayer.class, type);
            log("golpe {} -> referencia {}", name, play.invoke(null, player, strike));
        } catch (ReflectiveOperationException | LinkageError e) {
            player.swing(InteractionHand.MAIN_HAND);
        }
    }

    // ---- El ataque de verdad: un zombi y un esqueleto contra ti, y cuándo cae el daño respecto a la animación

    private static void attack(Minecraft mc, int t) {
        if (t == 0) {
            server(p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.removeAllEffects();
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200000, 4, false, false));
                p.teleportTo(p.serverLevel(), 0.5, p.serverLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 0, 40), 40.5,
                        90.0F, 0.0F);
                Zombie zombie = EntityType.ZOMBIE.create(p.serverLevel());
                zombie.moveTo(-4.5, p.getY(), 40.5, -90.0F, 0.0F);
                zombie.setBaby(false);
                zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                p.serverLevel().addFreshEntity(zombie);
                zombie.setTarget(p);
                MOBS.add(zombie.getUUID());
            });
        }
        Mob mob = clientMob(mc, 0);
        if (mob != null) {
            camera(mc, mc.player.getX() - 0.8, mc.player.getY() + 0.1, 40.5 - 4.2, 0.0F, 4.0F);
            MobDoubles.Entry entry = MobDoubles.entry(mob);
            if (mob.swinging && mob.swingTime <= 0) {
                log("t={} el zombi mueve el brazo (golpe puesto={})", t, entry != null && entry.strikes.isActive());
                SWUNG[0] = t;
            }
            float health = mc.player.getHealth();
            if (mc.player.hurtTime == mc.player.hurtDuration && mc.player.hurtTime > 0) {
                log("t={} DAÑO, {} ticks despues del aviso; golpe puesto={} vida={}", t, t - SWUNG[0], entry != null && entry.strikes.isActive(), health);
            }
            lastHealth = health;
            if (t - SWUNG[0] >= 0 && t - SWUNG[0] < 10 && t > 30) {
                shot(mc, "ataque", t);
            }
        }
        if (t == 420) {
            server(p -> {
                p.setGameMode(GameType.CREATIVE);
                p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200000, 0, false, false));
            });
            next(mc);
        }
    }

    // ---- Quietos: gatear, posturas propias, muerte y arco

    private static void still(Minecraft mc, String name, int t) {
        if (t == 0) {
            server(p -> {
                add(p, EntityType.ZOMBIE, 1, false, null, false);
                add(p, EntityType.HUSK, 2, false, null, true);
                add(p, EntityType.ZOMBIE_VILLAGER, 3, false, null, false);
                add(p, EntityType.DROWNED, 4, false, null, false);
                add(p, EntityType.SKELETON, 5, false, Items.BOW, false);
                add(p, EntityType.STRAY, 6, false, Items.BOW, true);
            });
        }
        if (t == 25) {
            server(p -> {
                List<Mob> list = mobs(p.serverLevel());
                for (int i = 0; i < list.size(); i++) {
                    Mob mob = list.get(i);
                    switch (name) {
                        case "gatear" -> {
                            if (mob instanceof Zombie) {
                                mob.setPose(net.minecraft.world.entity.Pose.SWIMMING);
                            }
                        }
                        case "muerte" -> mob.hurt(p.damageSources().playerAttack(p), 28.0F);
                        case "arco" -> {
                            mob.setAggressive(true);
                            mob.startUsingItem(InteractionHand.MAIN_HAND);
                        }
                        default -> {
                        }
                    }
                }
            });
        }
        if (name.equals("gatear") && t > 25) {
            server(p -> mobs(p.serverLevel()).forEach(mob -> {
                if (mob instanceof Zombie) {
                    mob.setPose(net.minecraft.world.entity.Pose.SWIMMING);
                    mob.moveTo(mob.getX() + 0.06, mob.getY(), mob.getZ(), -90.0F, 0.0F);
                }
            }));
        }
        if (name.equals("posturas") && t == 26) {
            int[] anims = { MobAnim.ROAR, MobAnim.LUNGE, MobAnim.STAGGER, MobAnim.DOOR_BASH, MobAnim.SWAP_WEAPON, MobAnim.KNOCK };
            for (int i = 0; i < anims.length; i++) {
                Mob mob = clientMob(mc, i);
                if (mob != null) {
                    MobAnimClient.onAnim(new MobAnimPayload(mob.getId(), anims[i], 60));
                }
            }
        }
        if (name.equals("duelo") && t == 26) {
            // (lo que manda el servidor de Combat en un duelo: golpe, guardia, esquives, aturdido; y un movimiento de Movements)
            String[] kinds = { "HOOK", "GUARD", "DODGE_LEFT", "DODGE_BACK", "STAGGER", "MOVE" };
            for (int i = 0; i < kinds.length; i++) {
                Mob mob = clientMob(mc, i);
                if (mob != null) {
                    duel(mob, kinds[i]);
                }
            }
        }
        if (name.equals("duelo") && t == 30) {
            for (int i = 0; i < 6; i++) {
                Mob mob = clientMob(mc, i);
                MobDoubles.Entry entry = mob == null ? null : MobDoubles.entry(mob);
                log("duelo {}: duelo={} movimiento={} peso={}", i, entry != null && entry.duel.isActive(), entry != null && entry.moves.isActive(),
                        entry == null ? 0 : entry.weight);
            }
        }
        Mob first = clientMob(mc, 0);
        if (first != null && name.equals("gatear") && t >= 48) {
            // (y desde delante y arriba: los codos se doblan hacia fuera)
            camera(mc, first.getX() + 3.2, first.getY() + 0.9, 40.5 - 0.9, 75.0F, 25.0F);
        } else if (first != null) {
            camera(mc, first.getX() - 2.5 * GAP, first.getY() + 0.1, 40.5 - 6.8, 0.0F, name.equals("gatear") || name.equals("muerte") ? 14.0F : 6.0F);
        }
        if (t >= 26 && t < 70 && t % 2 == 0) {
            shot(mc, name, t - 26);
        }
        if (t == 80) {
            next(mc);
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void duel(Mob mob, String kind) {
        try {
            if (kind.equals("MOVE")) {
                Class<?> move = Class.forName("com.comfyghoster.comfysmovements.Move");
                Class.forName("com.comfyghoster.comfysmovements.client.MobMoveAnimator").getMethod("play", Mob.class, move).invoke(null, mob,
                        Enum.valueOf((Class) move, "DODGE_RIGHT"));
                return;
            }
            Class<?> payload = Class.forName("com.comfyghoster.comfyscombat.DuelFxPayload");
            int value;
            try {
                java.lang.reflect.Field field = payload.getDeclaredField(kind);
                field.setAccessible(true);
                value = field.getInt(null);
            } catch (NoSuchFieldException e) {
                value = Enum.valueOf((Class) Class.forName("com.comfyghoster.comfyscombat.Strike"), kind).ordinal();
            }
            java.lang.reflect.Field pose = payload.getDeclaredField("POSE");
            pose.setAccessible(true);
            Object fx = payload.getDeclaredConstructors()[0].newInstance(pose.getInt(null), mob.getId(), value, 30, 0, 0.0F, 0.0F, 0.0F);
            for (Method method : Class.forName("com.comfyghoster.comfyscombat.client.DuelClient").getDeclaredMethods()) {
                if (method.getParameterCount() == 1 && method.getParameterTypes()[0] == payload) {
                    method.setAccessible(true);
                    method.invoke(null, fx);
                    return;
                }
            }
        } catch (ReflectiveOperationException e) {
            log("duelo: {}", e.toString());
        }
    }

    // ---- La horda: cuánto cuesta (fotogramas por segundo con 40 zombis persiguiendo, con la opción y sin ella)

    // ---- Peleas de verdad con Comfy's Combat (por reflexión): los duelos (1 vs 1, Espada vs Espada, Confrontamiento) empezados como los empieza
    // ese mod, y zombis y esqueletos cuerpo a cuerpo con su propia inteligencia

    private static final int[] SEEN = new int[4];
    private static String startedDuel = "";

    private static Object combat(String type, String method, Class<?>[] params, Object... args) {
        try {
            Method m = Class.forName("com.comfyghoster.comfyscombat." + type).getMethod(method, params);
            return m.invoke(null, args);
        } catch (ReflectiveOperationException | LinkageError e) {
            return "sin Combat: " + e;
        }
    }

    private static void fight(Minecraft mc, String name, int t) {
        boolean sword = !name.equals("uno") && !name.equals("pelea");
        boolean skeleton = name.equals("espadaesq") || name.equals("esqueleto");
        boolean duel = !name.startsWith("pelea") && !name.equals("esqueleto");
        if (t == 0) {
            java.util.Arrays.fill(SEEN, 0);
            startedDuel = "";
            server(p -> {
                try {
                    Object percent = Class.forName("com.comfyghoster.comfyscombat.Config").getField("MOB_DUEL_PERCENT").get(null);
                    for (Method set : percent.getClass().getMethods()) {
                        if (set.getName().equals("set") && set.getParameterCount() == 1 && !set.isBridge()) {
                            set.setAccessible(true);
                            set.invoke(percent, 100);
                        }
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    log("sin la opción de Combat: {}", e.toString());
                }
                p.setGameMode(GameType.SURVIVAL);
                p.removeAllEffects();
                p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
                p.setHealth(1000.0F);
                p.setItemInHand(InteractionHand.MAIN_HAND, sword ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY);
                double y = p.serverLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 0, 40);
                p.teleportTo(p.serverLevel(), 0.5, y, 40.5, 90.0F, 0.0F);
                Mob mob = (skeleton ? EntityType.SKELETON : EntityType.ZOMBIE).create(p.serverLevel());
                mob.moveTo(duel ? -1.2 : -4.0, y, 40.5, -90.0F, 0.0F);
                mob.setBaby(false);
                mob.setPersistenceRequired();
                mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500.0);
                mob.setHealth(500.0F);
                mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                mob.setItemSlot(EquipmentSlot.MAINHAND, sword ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY);
                p.serverLevel().addFreshEntity(mob);
                if (mob instanceof net.minecraft.world.entity.monster.AbstractSkeleton archer) {
                    archer.reassessWeaponGoal();
                }
                mob.setTarget(p);
                MOBS.add(mob.getUUID());
            });
        }
        Mob mob = clientMob(mc, 0);
        if (mob != null) {
            camera(mc, (mc.player.getX() + mob.getX()) / 2.0, mc.player.getY() - 0.1, 40.5 - 4.6, 0.0F, 3.0F);
            // (el jugador mira a su rival, como en una pelea)
            mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, mob.getEyePosition());
        }
        if (t == 20 && duel) {
            server(p -> {
                Mob rival = mobs(p.serverLevel()).get(0);
                if (name.equals("uno")) {
                    startedDuel = "" + combat("duel.Duel", "devStartTangle", new Class<?>[] { Zombie.class, ServerPlayer.class }, rival, p);
                } else {
                    startedDuel = "" + combat("BladeLock", "devStart", new Class<?>[] { net.minecraft.world.entity.LivingEntity.class,
                            net.minecraft.world.entity.LivingEntity.class, boolean.class }, p, rival, name.equals("forcejeo"));
                }
            });
        }
        if (t > 20 && t % 6 == 0) {
            server(p -> {
                p.setHealth(p.getMaxHealth());
                if (name.equals("uno")) {
                    combat("duel.Duel", "onMash", new Class<?>[] { ServerPlayer.class }, p);
                } else if (duel) {
                    combat("BladeLock", "onPress", new Class<?>[] { ServerPlayer.class, int.class }, p, t / 6 % 2);
                } else if (t % 30 == 0 && !name.equals("pelea")) {
                    mobs(p.serverLevel()).forEach(rival -> rival.hurt(p.damageSources().playerAttack(p), 2.0F));
                }
            });
        }
        MobDoubles.Entry entry = mob == null ? null : MobDoubles.entry(mob);
        if (t > 20 && entry != null) {
            SEEN[0]++;
            SEEN[1] += entry.duel.isActive() ? 1 : 0;
            SEEN[2] += entry.strikes.isActive() ? 1 : 0;
            SEEN[3] += entry.moves.isActive() ? 1 : 0;
            if (mob.swinging && mob.swingTime <= 0) {
                log("{} t={} mueve el brazo: duelo={} golpe={} movimiento={} peso={}", name, t, entry.duel.isActive(), entry.strikes.isActive(),
                        entry.moves.isActive(), entry.weight);
            }
        }
        if (mc.player.hurtTime == mc.player.hurtDuration && mc.player.hurtTime > 0) {
            log("{} t={} DAÑO al jugador: duelo={} golpe={}", name, t, entry != null && entry.duel.isActive(), entry != null && entry.strikes.isActive());
        }
        if (t >= 22 && t % 3 == 0) {
            shot(mc, name, t);
        }
        if (mob != null && !duel && t % 20 == 0) {
            // (el recién nacido pierde el objetivo que se le puso: se le recuerda)
            server(p -> mobs(p.serverLevel()).stream().filter(m -> m.getTarget() == null).forEach(m -> m.setTarget(p)));
           log("{} t={} a {} bloques, mob en x={} jugador en x={}", name, t, String.format("%.1f", mob.distanceTo(mc.player)), String.format("%.1f", mob.getX()),
                    String.format("%.1f", mc.player.getX()));
        }
        if (t == (duel ? 130 : 240)) {
            log("{} fin: empezado={} ticks={} con duelo={} con golpe={} con movimiento={}", name, startedDuel, SEEN[0], SEEN[1], SEEN[2], SEEN[3]);
            server(p -> {
                p.setGameMode(GameType.CREATIVE);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200000, 0, false, false));
            });
            next(mc);
        }
    }

    // ---- El doblez ligero (LightLimb) contra el de bendy-lib: el mismo mob, quieto y de cerca, con los mismos codos y rodillas

    private static void bend(Minecraft mc, int t) {
        if (t == 0) {
            server(p -> {
                Mob mob = add(p, EntityType.ZOMBIE, 0, false, Items.IRON_SWORD, false);
                mob.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                mob.setPose(net.minecraft.world.entity.Pose.SWIMMING);
            });
        }
        server(p -> mobs(p.serverLevel()).forEach(mob -> mob.setPose(net.minecraft.world.entity.Pose.SWIMMING)));
        Mob mob = clientMob(mc, 0);
        if (mob != null) {
            boolean side = t < 50;
            camera(mc, mob.getX() + (side ? 0.0 : 2.0), mob.getY() - (side ? 1.0 : 0.6), 40.5 - (side ? 2.4 : 1.0), side ? 0.0F : 62.0F, side ? 12.0F : 22.0F);
            // (un tick entre las dos capturas de cada pareja)
            if (t == 40 || t == 60) {
                shot(mc, "doblez-ligero", t);
            } else if (t == 41 || t == 61) {
                heavyBends(true);
            } else if (t == 42 || t == 62) {
                shot(mc, "doblez-bendylib", t);
            } else if (t == 45) {
                heavyBends(false);
            }
        }
        if (t == 70) {
            heavyBends(false);
            next(mc);
        }
    }

    // Devuelve a los modelos de los mobs el doblez de bendy-lib (true) o deja que el mod vuelva a poner el ligero (false)
    @SuppressWarnings("unchecked")
    private static void heavyBends(boolean on) {
        try {
            java.lang.reflect.Field field = Bends.class.getDeclaredField("LIGHT");
            field.setAccessible(true);
            java.util.Set<net.minecraft.client.model.HumanoidModel<?>> light = (java.util.Set<net.minecraft.client.model.HumanoidModel<?>>) field.get(null);
            if (!on) {
                light.clear();
                return;
            }
            for (net.minecraft.client.model.HumanoidModel<?> model : light) {
                for (net.minecraft.client.model.geom.ModelPart part : List.of(model.rightArm, model.leftArm, model.rightLeg, model.leftLeg, model.body)) {
                    ((io.github.kosmx.bendylib.MutableCuboid) (Object) io.github.kosmx.bendylib.ModelPartAccessor.getCuboids(part).get(0)).unregisterMutator("bend");
                    dev.kosmx.playerAnim.impl.animation.IBendHelper.INSTANCE.initBend(part,
                            part == model.body ? net.minecraft.core.Direction.DOWN : net.minecraft.core.Direction.UP);
                }
            }
            log("doblez de bendy-lib en {} modelos", light.size());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void horde(Minecraft mc, int t) {
        if (t == 0) {
            log("horda-inicio");
            mc.options.framerateLimit().set(260);
            mc.options.enableVsync().set(false);
            server(p -> {
                for (int i = 0; i < 40; i++) {
                    Mob mob = add(p, i % 4 == 0 ? EntityType.SKELETON : EntityType.ZOMBIE, 0, false, null, true);
                    mob.moveTo(-8.0 + i % 10 * 1.6, mob.getY(), 40.0 + i / 10 * 1.6, 0.0F, 0.0F);
                }
            });
        }
        if (t % 5 == 1) {
            server(p -> mobs(p.serverLevel()).forEach(mob -> {
                mob.setAggressive(true);
                mob.getNavigation().moveTo(mob.getX(), mob.getY(), mob.getZ() + (t / 40 % 2 == 0 ? 6.0 : -6.0), 1.0);
            }));
        }
        camera(mc, 0.0, mc.player.getY() + 3.0, 26.0, 0.0F, 14.0F);
        // Encendidas y apagadas por turnos cortos en la misma partida: lo que haga el resto del ordenador afecta a las dos por igual
        int turn = t / TURN;
        int phase = t % TURN;
        boolean on = turn % 2 == 0;
        if (phase == 0) {
            com.comfyghoster.comfysscarymonsters.ClientConfig.PLAYER_ANIMATIONS.set(on);
        }
        if (phase == 30) {
            FRAMES[0] = 0;
            FRAMES[1] = System.nanoTime();
        }
        if (phase == TURN - 2) {
            double ms = (System.nanoTime() - FRAMES[1]) / 1.0e6 / Math.max(1, FRAMES[0]);
            log("horda animaciones={} fps={} ms={}", on, Math.round(1000.0 / ms), String.format("%.2f", ms));
            // (el primer par no cuenta: Java todavía está compilando)
            if (turn >= 2) {
                TOTAL[on ? 0 : 1] += ms;
            }
            if (turn < 4) {
                shot(mc, "horda", t);
            }
        }
        if (t == TURN * 12) {
            log("horda MEDIA encendidas={} ms apagadas={} ms: {} % menos de fps", String.format("%.2f", TOTAL[0] / 5), String.format("%.2f", TOTAL[1] / 5),
                    Math.round(100.0 - 100.0 * TOTAL[1] / TOTAL[0]));
            com.comfyghoster.comfysscarymonsters.ClientConfig.PLAYER_ANIMATIONS.set(true);
            next(mc);
        }
    }

    // ---- Cámara, mundo y capturas

    private static void camera(Minecraft mc, double x, double y, double z, float yaw, float pitch) {
        if (camera == null || camera.level() != mc.level) {
            camera = new ArmorStand(mc.level, x, y, z);
            camera.setInvisible(true);
        }
        camera.xo = camera.xOld = camera.getX();
        camera.yo = camera.yOld = camera.getY();
        camera.zo = camera.zOld = camera.getZ();
        camera.setPos(x, y, z);
        camera.setYRot(yaw);
        camera.yRotO = yaw;
        camera.setYHeadRot(yaw);
        camera.yHeadRotO = yaw;
        camera.setXRot(pitch);
        camera.xRotO = pitch;
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        mc.options.fov().set(50);
        if (mc.getCameraEntity() != camera) {
            mc.setCameraEntity(camera);
        }
    }

    private static void openWorld(Minecraft mc) {
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(99L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name, int number) {
        Screenshot.grab(mc.gameDirectory, String.format("jugador-%s-%03d.png", name, number), mc.getMainRenderTarget(), message -> {
        });
    }
}
