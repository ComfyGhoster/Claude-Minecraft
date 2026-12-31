package com.comfyghoster.comfysclimate;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

// EL CLIMA: cuánto frío o calor hace donde está cada jugador y cómo le afecta. Las temperaturas van en "grados Comfy": 0 es estar a gusto
// (un prado de día), negativo frío y positivo calor. Pensado para ser JUSTO (lo que no gustó de Cold Sweat): con la ropa adecuada se puede
// estar en el desierto o en lo alto de una montaña nevada; el agua refresca cuando hace calor; las antorchas calientan algo y las
// hogueras y el fuego, bastante.
//
// 1) El AMBIENTE (lo que hace en el sitio):
//    - bioma: su temperatura de Minecraft (prado 0,8 -> 0; desierto 2,0 -> +36; nieve 0,0 -> -24; picos helados -0,7 -> -45)
//    - altura (por encima de 100 enfría), cuevas (templadas), Nether (+25), End (-5)
//    - noche (enfría; en los desiertos mucho más), sol directo de día (calienta), lluvia o nieve encima (enfría)
//    - bajo techo: se acerca a una temperatura cómoda
//    - fuentes cercanas: antorchas, faroles, hogueras, fuego, lava, magma y hornos encendidos calientan; el hielo y la nieve enfrían
//    - el agua: dentro, su temperatura (fresca, fría en mares helados) manda; al salir, estar mojado enfría un rato
// 2) La PROTECCIÓN: la ropa de Comfy's Tales (y la armadura de cuero) abriga; los sombreros dan sombra y la ropa ligera refresca (y la
//    de abrigo da calor en sitios calurosos); cada raza aguanta distinto; la resistencia al fuego casi anula el calor
// 3) El CUERPO: entre -12 y +12 de ambiente no pasa nada; más allá, lo que sobre (menos la protección) es el "estrés", y la temperatura
//    del cuerpo va hacia él poco a poco (empeora despacio y se recupera más deprisa). Efectos: se ven en pantalla (escarcha, vaho, tiritar,
//    sudor) y, solo cerca del límite, más hambre y lentitud (frío) o debilidad (calor); daño únicamente al límite (cada 4 segundos)
public final class Climate {
    // Entre -COMFORT y +COMFORT de ambiente se está a gusto
    static final float COMFORT = 12.0f;
    private static final float BIOME_SCALE = 30.0f;
    private static final float NETHER = 25.0f;
    private static final float END = -5.0f;
    private static final float NIGHT = -10.0f;
    private static final float DESERT_NIGHT = -22.0f;
    private static final float SUN = 7.0f;
    private static final float RAIN = -7.0f;
    private static final float SNOW = -9.0f;
    private static final float SHELTER_TEMP = 6.0f;
    private static final float WET = -10.0f;
    private static final float HEAT_CAP = 45.0f;
    private static final float COLD_CAP = 15.0f;
    private static final int SCAN_XZ = 6;
    private static final int SCAN_Y = 3;
    // Cada punto de abrigo (o de frescor) de la ropa son estos grados
    private static final float PER_POINT = 4.0f;

    // Lo que no se guarda (vuelve a empezar al entrar al mundo): lo mojado, los efectos de la comida y los contadores
    static final class State {
        float wet;
        long warmUntil;
        long coolUntil;
        int damageTimer;
        float lastSentBody = Float.NaN;
        float lastSentAmbient = Float.NaN;
        float lastSentWarmth = -1.0f;
        int sinceSent;
        Reading last;
    }

    // Una parte del ambiente, para /clima ("bioma -45", "noche -10"...)
    public record Part(String key, float value) {
    }

    // Lo calculado para un jugador en un momento
    public static final class Reading {
        public final List<Part> parts = new ArrayList<>();
        public float ambient;
        public float warmth;
        public float cooling;
        public float shade;
        public float raceCold;
        public float raceHeat;
        public String race = "";
        public String strongestSource = "";
        public float stress;
        public float target;
        public boolean inWater;
    }

    private static final Map<ServerPlayer, State> STATES = new WeakHashMap<>();
    // Solo para las pruebas desde el proyecto (DevClimateTest): la temperatura del cuerpo se queda quieta
    public static boolean devHold;

    private Climate() {
    }

    static State state(ServerPlayer player) {
        return STATES.computeIfAbsent(player, p -> new State());
    }

    public static float body(ServerPlayer player) {
        return player.getData(ComfysClimate.BODY.get());
    }

    public static void setBody(ServerPlayer player, float value) {
        player.setData(ComfysClimate.BODY.get(), Mth.clamp(value, -100.0f, 100.0f));
    }

    // ================================================================ el ambiente

    public static Reading read(ServerPlayer player) {
        State state = state(player);
        ServerLevel level = player.serverLevel();
        Reading r = new Reading();
        BlockPos feet = player.blockPosition();
        BlockPos eye = BlockPos.containing(player.getEyePosition());
        Holder<Biome> biomeHolder = level.getBiome(feet);
        Biome biome = biomeHolder.value();
        float biomeTemp = (biome.getBaseTemperature() - 0.8f) * BIOME_SCALE;
        add(r, "biome", biomeTemp);
        ResourceKey<Level> dimension = level.dimension();
        boolean overworld = dimension == Level.OVERWORLD;
        if (dimension == Level.NETHER) {
            add(r, "nether", NETHER);
        } else if (dimension == Level.END) {
            add(r, "end", END);
        }
        boolean sky = level.canSeeSky(eye);
        if (overworld && feet.getY() > 100) {
            add(r, "altitude", -Math.min(25.0f, (feet.getY() - 100) * 0.2f));
        }
        if (overworld) {
            // La noche (0 de día, 1 de noche cerrada) y el sol
            float sunHeight = Mth.cos(level.getSunAngle(1.0f));
            float night = Mth.clamp((0.2f - sunHeight) / 0.6f, 0.0f, 1.0f);
            float nightCold = (biomeTemp > 20.0f ? DESERT_NIGHT : NIGHT) * night * (sky ? 1.0f : 0.3f);
            add(r, "night", nightCold);
            Biome.Precipitation precipitation = biome.getPrecipitationAt(feet);
            boolean raining = level.isRaining() && sky && precipitation != Biome.Precipitation.NONE;
            if (sky && !raining && night < 0.5f) {
                r.shade = shadeOf(player);
                add(r, "sun", SUN * (1.0f - night * 2.0f) * (1.0f - r.shade) * (biomeTemp < -10.0f ? 0.5f : 1.0f));
            }
            if (raining) {
                add(r, precipitation == Biome.Precipitation.SNOW ? "snow" : "rain",
                        (precipitation == Biome.Precipitation.SNOW ? SNOW : RAIN) + (level.isThundering() ? -3.0f : 0.0f));
            }
        }
        float ambient = sum(r);
        // Bajo techo (o en una cueva): se acerca a una temperatura cómoda
        if (!sky) {
            boolean cave = overworld && feet.getY() < 50;
            float pull = cave ? 0.75f : 0.45f;
            float target = cave ? 4.0f + Math.min(3.0f, Math.max(0.0f, -feet.getY() * 0.04f)) : SHELTER_TEMP;
            add(r, cave ? "cave" : "shelter", (target - ambient) * pull);
            ambient = sum(r);
        }
        // Las fuentes de calor y de frío de alrededor
        sources(level, player, r);
        ambient = sum(r);
        // El agua: dentro, su temperatura manda (fresca; fría en los mares helados)
        r.inWater = inWater(player);
        if (r.inWater) {
            float water = biomeTemp * 0.5f - 6.0f;
            add(r, "water", (water - ambient) * 0.85f);
            ambient = sum(r);
        } else if (player.isInPowderSnow) {
            add(r, "powder_snow", -20.0f);
        }
        if (player.isInLava()) {
            add(r, "lava", 60.0f);
        } else if (player.isOnFire()) {
            add(r, "burning", 20.0f);
        }
        if (state.wet > 0.02f && !r.inWater) {
            add(r, "wet", WET * state.wet);
        }
        long now = level.getGameTime();
        if (now < state.warmUntil) {
            add(r, "belly", 10.0f);
        }
        if (now < state.coolUntil) {
            add(r, "fresh", -8.0f);
        }
        r.ambient = sum(r);

        // La protección
        protection(player, r);
        float strength = Config.STRENGTH.get().floatValue();
        if (r.ambient < -COMFORT) {
            r.stress = -Math.max(0.0f, -r.ambient - COMFORT - r.warmth - r.raceCold) * strength;
        } else if (r.ambient > COMFORT) {
            // La ropa de abrigo da calor donde ya hace calor (la ligera no)
            float heavy = Math.max(0.0f, r.warmth / PER_POINT - 2.0f) * 2.5f;
            float heat = Math.max(0.0f, r.ambient - COMFORT - r.cooling - r.raceHeat + heavy) * strength;
            if (player.hasEffect(MobEffects.FIRE_RESISTANCE)) {
                heat *= 0.15f;
            }
            r.stress = heat;
        }
        r.target = Mth.clamp(r.stress * 1.6f, -100.0f, 100.0f);
        state.last = r;
        return r;
    }

    private static void add(Reading r, String key, float value) {
        if (Math.abs(value) >= 0.05f) {
            r.parts.add(new Part(key, value));
        }
    }

    private static float sum(Reading r) {
        float total = 0.0f;
        for (Part part : r.parts) {
            total += part.value();
        }
        return total;
    }

    // Calor (y frío) de los bloques de alrededor: cada uno da su valor, menos cuanto más lejos (hasta su alcance). Del mismo tipo no se
    // suman sin más: cuenta entero el más fuerte y los demás a medias, con un tope
    private static void sources(ServerLevel level, ServerPlayer player, Reading r) {
        Vec3 body = player.position().add(0.0, 1.0, 0.0);
        BlockPos center = player.blockPosition();
        float heatBest = 0.0f;
        float heatRest = 0.0f;
        float coldBest = 0.0f;
        float coldRest = 0.0f;
        String best = "";
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = -SCAN_Y; dy <= SCAN_Y; dy++) {
            for (int dx = -SCAN_XZ; dx <= SCAN_XZ; dx++) {
                for (int dz = -SCAN_XZ; dz <= SCAN_XZ; dz++) {
                    pos.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    BlockState block = level.getBlockState(pos);
                    if (block.isAir()) {
                        continue;
                    }
                    float[] source = sourceOf(block);
                    if (source == null) {
                        continue;
                    }
                    double d = body.distanceTo(Vec3.atCenterOf(pos));
                    float value = source[0] * (float) Mth.clamp(1.0 - d / source[1], 0.0, 1.0);
                    if (value > 0.0f) {
                        if (value > heatBest) {
                            heatRest += heatBest;
                            heatBest = value;
                            best = keyOf(block.getBlock());
                        } else {
                            heatRest += value;
                        }
                    } else if (value < 0.0f) {
                        if (-value > coldBest) {
                            coldRest += coldBest;
                            coldBest = -value;
                        } else {
                            coldRest -= value;
                        }
                    }
                }
            }
        }
        float heat = Math.min(HEAT_CAP, heatBest + heatRest * 0.4f);
        float cold = Math.min(COLD_CAP, coldBest + coldRest * 0.4f);
        if (heat > 0.05f) {
            r.parts.add(new Part("sources", heat));
            r.strongestSource = best;
        }
        if (cold > 0.05f) {
            r.parts.add(new Part("cold_blocks", -cold));
        }
    }

    // {grados, alcance en bloques} de un bloque (null: ni calienta ni enfría)
    private static float[] sourceOf(BlockState state) {
        Block block = state.getBlock();
        if (block == Blocks.CAMPFIRE) {
            return CampfireBlock.isLitCampfire(state) ? new float[] { 26.0f, 7.0f } : null;
        }
        if (block == Blocks.SOUL_CAMPFIRE) {
            return CampfireBlock.isLitCampfire(state) ? new float[] { 16.0f, 7.0f } : null;
        }
        if (block == Blocks.FIRE) {
            return new float[] { 16.0f, 5.0f };
        }
        if (block == Blocks.SOUL_FIRE) {
            return new float[] { 12.0f, 5.0f };
        }
        if (block == Blocks.LAVA || block == Blocks.LAVA_CAULDRON) {
            return new float[] { 26.0f, 6.0f };
        }
        if (block == Blocks.MAGMA_BLOCK) {
            return new float[] { 6.0f, 3.0f };
        }
        if (block == Blocks.TORCH || block == Blocks.WALL_TORCH || block == Blocks.LANTERN) {
            return new float[] { 4.0f, 5.0f };
        }
        if (block == Blocks.SOUL_TORCH || block == Blocks.SOUL_WALL_TORCH || block == Blocks.SOUL_LANTERN || block == Blocks.JACK_O_LANTERN) {
            return new float[] { 2.0f, 3.5f };
        }
        if ((block == Blocks.FURNACE || block == Blocks.SMOKER || block == Blocks.BLAST_FURNACE) && state.getValue(AbstractFurnaceBlock.LIT)) {
            return new float[] { 8.0f, 4.0f };
        }
        if (block == Blocks.BLUE_ICE) {
            return new float[] { -4.0f, 3.0f };
        }
        if (block == Blocks.PACKED_ICE) {
            return new float[] { -3.0f, 3.0f };
        }
        if (block == Blocks.ICE) {
            return new float[] { -2.0f, 3.0f };
        }
        if (block == Blocks.SNOW_BLOCK || block == Blocks.POWDER_SNOW) {
            return new float[] { -1.5f, 2.5f };
        }
        return null;
    }

    private static String keyOf(Block block) {
        return block.getDescriptionId();
    }

    // ================================================================ la protección (ropa, armadura y raza)

    // Lo que abriga, refresca y da sombra la ropa de Comfy's Tales lo dice Tales (cada prenda tiene sus puntos: ver allí Garments, que
    // también lo enseña en la descripción de cada prenda). Cada raza: {aguanta frío, aguanta calor} (grados)
    private static final Map<String, float[]> RACES = Map.of(
            "human", new float[] { 0.0f, 0.0f },
            "elf", new float[] { 6.0f, 2.0f });

    private static void protection(ServerPlayer player, Reading r) {
        float warmPoints = 0.0f;
        float coolPoints = 0.0f;
        // La armadura de cuero abriga (1 punto cada pieza); el caparazón de tortuga refresca algo
        for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET }) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.getItem() instanceof ArmorItem armor && armor.getMaterial().equals(ArmorMaterials.LEATHER)) {
                warmPoints += 1.0f;
            } else if (stack.is(Items.TURTLE_HELMET)) {
                coolPoints += 1.0f;
            }
        }
        // La ropa de Comfy's Tales (si está)
        if (Tales.available()) {
            warmPoints += Tales.warmth(player);
            coolPoints += Tales.cooling(player);
            r.race = Tales.race(player);
            float[] race = RACES.get(r.race);
            if (race != null) {
                r.raceCold = race[0];
                r.raceHeat = race[1];
            }
        }
        r.warmth = warmPoints * PER_POINT;
        r.cooling = coolPoints * PER_POINT;
    }

    // La sombra de lo que lleva en la cabeza (de 0 a 1): quita el calor del sol directo
    private static float shadeOf(ServerPlayer player) {
        float shade = 0.0f;
        if (Tales.available()) {
            shade = Tales.shade(player);
        }
        if (player.getItemBySlot(EquipmentSlot.HEAD).is(Items.TURTLE_HELMET)) {
            shade = Math.max(shade, 0.5f);
        }
        return shade;
    }

    // ================================================================ Comfy's Tales (por reflexión: no depende de él)

    static final class Tales {
        private static boolean resolved;
        private static Method warmth;
        private static Method cooling;
        private static Method shade;
        private static Method race;

        private Tales() {
        }

        static boolean available() {
            if (!resolved) {
                resolved = true;
                if (ModList.get().isLoaded("comfystales")) {
                    try {
                        Class<?> api = Class.forName("com.comfyghoster.comfystales.TalesApi");
                        warmth = api.getMethod("warmth", ServerPlayer.class);
                        cooling = api.getMethod("cooling", ServerPlayer.class);
                        shade = api.getMethod("shade", ServerPlayer.class);
                        race = api.getMethod("race", ServerPlayer.class);
                        ComfysClimate.LOGGER.info("Comfy's Tales found: its clothes and races count for the temperature");
                    } catch (ReflectiveOperationException | LinkageError e) {
                        ComfysClimate.LOGGER.warn("Comfy's Tales is installed but its clothes cannot be read (update it?)", e);
                        warmth = null;
                    }
                }
            }
            return warmth != null;
        }

        static float warmth(ServerPlayer player) {
            try {
                return ((Number) warmth.invoke(null, player)).floatValue();
            } catch (ReflectiveOperationException | RuntimeException e) {
                return 0.0f;
            }
        }

        static float cooling(ServerPlayer player) {
            try {
                return ((Number) cooling.invoke(null, player)).floatValue();
            } catch (ReflectiveOperationException | RuntimeException e) {
                return 0.0f;
            }
        }

        static float shade(ServerPlayer player) {
            try {
                return ((Number) shade.invoke(null, player)).floatValue();
            } catch (ReflectiveOperationException | RuntimeException e) {
                return 0.0f;
            }
        }

        static String race(ServerPlayer player) {
            try {
                Object value = race.invoke(null, player);
                return value instanceof String s ? s : "";
            } catch (ReflectiveOperationException | RuntimeException e) {
                return "";
            }
        }
    }

    // ================================================================ el cuerpo (cada segundo)

    static void tick(ServerPlayer player) {
        State state = state(player);
        if (!Config.ENABLED.get() || player.isCreative() || player.isSpectator()) {
            // En creativo y espectador no se pasa frío ni calor (y se recupera enseguida)
            float body = body(player);
            if (body != 0.0f) {
                setBody(player, approach(body, 0.0f, 10.0f));
            }
            state.wet = 0.0f;
            sync(player, state, 0.0f, 0.0f);
            return;
        }
        Reading r = read(player);
        // Lo mojado: en el agua del todo; con lluvia encima se va mojando; si no, se seca (antes con calor o junto al fuego)
        ServerLevel level = player.serverLevel();
        if (inWater(player)) {
            state.wet = 1.0f;
        } else if (level.isRainingAt(BlockPos.containing(player.getEyePosition()))) {
            state.wet = Math.min(0.7f, state.wet + 0.05f);
        } else if (state.wet > 0.0f) {
            float dry = (r.ambient > 15.0f || hasSource(r, 10.0f)) ? 2.0f : 1.0f;
            state.wet = Math.max(0.0f, state.wet - dry / 45.0f);
        }
        // La temperatura del cuerpo va hacia el objetivo: empeora despacio y se recupera más deprisa
        float body = body(player);
        if (devHold && !net.neoforged.fml.loading.FMLEnvironment.production) {
            sync(player, state, r.ambient, r.warmth / PER_POINT);
            return;
        }
        float target = r.target;
        boolean worse = Math.abs(target) > Math.abs(body) && Math.signum(target) == Math.signum(body) || body == 0.0f;
        float rate = worse ? 1.0f + Math.abs(target - body) * 0.025f : 2.5f + Math.abs(body - target) * 0.03f;
        if (body > 0.0f && r.inWater) {
            rate += 3.0f;
        }
        if (body < 0.0f && hasSource(r, 12.0f)) {
            rate += 2.0f;
        }
        body = approach(body, target, rate);
        setBody(player, body);
        effects(player, state, body);
        sync(player, state, r.ambient, r.warmth / PER_POINT);
    }

    // ¿Está metido en el agua? (mirando el agua donde tiene los pies y el pecho: no depende de que el jugador se haya movido)
    public static boolean inWater(ServerPlayer player) {
        if (player.isInWater()) {
            return true;
        }
        Level level = player.level();
        return level.getFluidState(player.blockPosition()).is(net.minecraft.tags.FluidTags.WATER)
                || level.getFluidState(BlockPos.containing(player.getX(), player.getY() + 0.9, player.getZ())).is(net.minecraft.tags.FluidTags.WATER);
    }

    private static boolean hasSource(Reading r, float atLeast) {
        for (Part part : r.parts) {
            if (part.key().equals("sources") && part.value() >= atLeast) {
                return true;
            }
        }
        return false;
    }

    private static float approach(float value, float target, float step) {
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }

    // Los efectos en el juego (suaves) y el daño (solo al límite)
    private static void effects(ServerPlayer player, State state, float body) {
        float cold = -body;
        float heat = body;
        if (Config.GAMEPLAY_EFFECTS.get()) {
            if (cold >= 50.0f) {
                player.causeFoodExhaustion(0.04f);
            }
            if (heat >= 50.0f) {
                player.causeFoodExhaustion(0.06f);
            }
            if (cold >= 72.0f) {
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0, true, false, true));
            }
            if (heat >= 72.0f) {
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.WEAKNESS, 50, 0, true, false, true));
            }
        }
        if (Config.DAMAGE.get() && Math.abs(body) >= 97.0f) {
            if (++state.damageTimer >= 4) {
                state.damageTimer = 0;
                player.hurt(ClimateDamage.source(player.serverLevel(), body < 0.0f), 1.0f);
            }
        } else {
            state.damageTimer = 0;
        }
    }

    // Se le manda al jugador su temperatura cuando cambia (o cada 5 segundos)
    private static void sync(ServerPlayer player, State state, float ambient, float warmth) {
        float body = body(player);
        state.sinceSent++;
        if (Float.isNaN(state.lastSentBody) || Math.abs(body - state.lastSentBody) >= 0.5f || Math.abs(ambient - state.lastSentAmbient) >= 1.0f
                || warmth != state.lastSentWarmth || state.sinceSent >= 5) {
            state.lastSentWarmth = warmth;
            state.lastSentBody = body;
            state.lastSentAmbient = ambient;
            state.sinceSent = 0;
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, new ClimateNetwork.ClimatePayload(body, ambient, state.wet, warmth));
        }
    }

    public static void resync(ServerPlayer player) {
        State state = state(player);
        state.lastSentBody = Float.NaN;
    }
}
