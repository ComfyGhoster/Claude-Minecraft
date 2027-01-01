package com.comfyghoster.comfyshud.client;

import java.lang.reflect.Method;
import java.util.Optional;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.food.FoodData;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// HUD de estado, con la madera viva del título de Comfy's Tales (ver Orbs y herramientas/GenerarHud.java):
// Son dos grupos, que coloca HudLayout (y se pueden mover con el editor del HUD):
// - EL RETRATO (abajo a la izquierda): tu personaje (el "muñeco de papel", de cintura para arriba) con sus barras a la derecha: MANÁ
//   (si hay un mod de magia compatible: Iron's Spells 'n Spellbooks), CALOR y FRÍO (con Comfy's Climate: ver HudClimate) y, montado, la vida
//   de la montura. Todo apoyado en la barra de la EXPERIENCIA
// - LA VIDA, EL HAMBRE Y LA ARMADURA (arriba a la derecha). Estilo ICONS (por defecto, opción statsStyle): filas de corazones, muslos y petos
//   (ver StatIcons). Estilo GLASS: la manzana del hambre, el corazón de cristal (HeartHud) o el orbe grande de la vida, y los petos
// Detalles:
// - El personaje: de pie y quieto (no nada, no salta, no anda), pero se ve cuando golpeas y gira la cabeza hacia donde miras
// - Vida: al recibir daño queda un "rastro" claro que se vacía poco a poco; cambia de color con veneno, wither o congelación; la
//   absorción (corazones dorados) flota encima en dorado; con regeneración suben burbujas; con poca vida late
// - Hambre: la saturación son burbujas doradas que suben; con el efecto de hambre se vuelve verde enfermizo; con mucha hambre, la
//   manzana tiembla de vez en cuando (como un estómago que ruge)
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class StatusHud {
    private static final ResourceLocation IRONS_MANA_LAYER = ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_overlay");
    private static final ResourceLocation XP_BAR = Orbs.tex("xp_bar_short");
    private static final ResourceLocation LEAF = Orbs.tex("leaf");
    private static final ResourceLocation BAR_MANA = Orbs.tex("bar_mana");
    private static final ResourceLocation BAR_HEAT = Orbs.tex("bar_heat");
    private static final ResourceLocation BAR_COLD = Orbs.tex("bar_cold");
    private static final ResourceLocation BAR_MOUNT = Orbs.tex("bar_mount");
    private static final ResourceLocation ICE = Orbs.tex("liquid_ice");
    private static final ResourceLocation FIRE = Orbs.tex("liquid_fire");
    private static final ResourceLocation LIFE_BACK = Orbs.tex("orb_life_back");
    private static final ResourceLocation LIFE_FRAME = Orbs.tex("orb_life_frame");
    private static final ResourceLocation APPLE_BACK = Orbs.tex("apple_back");
    private static final ResourceLocation APPLE_FRAME = Orbs.tex("apple_frame");
    private static final ResourceLocation RED = Orbs.tex("liquid_red");
    private static final ResourceLocation POISON = Orbs.tex("liquid_poison");
    private static final ResourceLocation WITHER = Orbs.tex("liquid_wither");
    private static final ResourceLocation FROST = Orbs.tex("liquid_frost");
    private static final ResourceLocation GOLD = Orbs.tex("liquid_gold");
    private static final ResourceLocation BLUE = Orbs.tex("liquid_blue");
    private static final ResourceLocation AMBER = Orbs.tex("liquid_amber");
    private static final int LIFE_SIZE = 46;
    private static final int APPLE_SIZE = 36;
    // El grupo del retrato: tan ancho como la barra de la experiencia (126 x 10, con el tubo de cristal desde x 4 y en las filas 4-6)
    private static final int GROUP_W = 126;
    private static final int XP_H = 10;
    private static final int TUBE_X = 4;
    private static final int TUBE_W = 118;
    private static final int GLASS_GAP = 3;
    // El centro del muñeco (a la izquierda del grupo) y las barras de su derecha: 58 x 15, con el tubo de 40 x 4 desde (14, 6)
    private static final int DOLL_X = 31;
    private static final int BAR_W = 58;
    private static final int BAR_H = 15;
    private static final int BAR_STEP = 15;
    private static final int BAR_TUBE_X = 14;
    private static final int BAR_TUBE_Y = 6;
    private static final int BAR_TUBE_W = 40;
    private static final int BAR_TUBE_H = 4;

    // El retrato, 1,5 veces más grande que el de antes (44): para ver bien la cara y las expresiones de Punchy Moves. K es cuánto se
    // amplía todo lo demás (escala del personaje, dónde ponen los pies, el recorte)
    // 2026-11-05: 132 -> 110 (K 3 -> 2,5), pedido "reducirle unos 2 puntos a la escala"; para más pequeño, 88 = K 2
    private static final int FRAME_SIZE = 110;
    private static final float K = FRAME_SIZE / 44.0f;
    // Dónde se corta el personaje (de cintura para arriba): ahí va la barra de la experiencia
    private static final int TRIM = Math.round(10 * K / 1.5f);
    private static final int CUT = Math.round(34 * K) - TRIM;
    private static final int GROUP_H = CUT + XP_H / 2 + 1;
    // El personaje del retrato mira FIJO hacia la derecha (hacia el centro de la pantalla; al revés que en el menú principal): grados de giro del
    // cuerpo. OJO: con +38 el usuario lo vio mirando a la IZQUIERDA, así que va con −38
    private static final float FACING_YAW = -38.0f;
    private static final int NUMBER_COLOR = (235 << 24) | 0xF4EEDC;

    // Lo que se ve de la vida (sube suave al curarte) y el rastro del daño (espera medio segundo y luego baja)
    private static float shownHealth = -1.0f;
    private static float trailHealth = -1.0f;
    private static long trailHoldUntil;
    private static long lastFrame = Util.getMillis();
    // Solo para las pruebas desde el proyecto (DevOrbTest): maná fijo {actual, máximo}
    public static float[] devMana;

    private StatusHud() {
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "status"), StatusHud::render);
    }

    public static boolean visible() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.gameMode != null && !mc.options.hideGui
                && (HudLayout.editing() || !mc.player.isSpectator() && !mc.getDebugOverlay().showDebugScreen());
    }

    // En creativo no hay vida, hambre, frío ni calor que enseñar: solo el muñeco (con su rama, el maná y la montura)
    private static boolean survival() {
        return HudLayout.editing() || Minecraft.getInstance().gameMode.canHurtPlayer();
    }

    // ¿La vida, el hambre y la armadura son las nuestras? (si no, se ven las de Minecraft)
    static boolean healthShown() {
        return Config.SHOW_HEALTH.get() && visible() && survival();
    }

    // La rama de la experiencia: con el muñeco (se apoya en ella) o con nuestra barra rápida. Sin ninguno de los dos, la experiencia vuelve
    // a su sitio de siempre, encima de la barra de Minecraft
    static boolean experienceShown() {
        return visible() && (Config.SHOW_PAPER_DOLL.get() || Config.CUSTOM_HOTBAR.get() && survival());
    }

    // Lo que sustituye este HUD: la barra de maná de Iron's Spells (si se pide), los corazones, la comida, la armadura y la experiencia
    @SubscribeEvent
    static void hideReplaced(RenderGuiLayerEvent.Pre event) {
        if (!visible()) {
            return;
        }
        ResourceLocation name = event.getName();
        if (Config.REPLACE_MANA_BAR.get() && name.equals(IRONS_MANA_LAYER)) {
            event.setCanceled(true);
        } else if (healthShown() && (name.equals(VanillaGuiLayers.PLAYER_HEALTH)
                || name.equals(VanillaGuiLayers.FOOD_LEVEL) || name.equals(VanillaGuiLayers.ARMOR_LEVEL))) {
            event.setCanceled(true);
        } else if (name.equals(VanillaGuiLayers.VEHICLE_HEALTH) && Config.MOUNT_HUD.get()) {
            // (la vida de la montura la enseña su propio orbe)
            event.setCanceled(true);
        } else if (experienceShown() && (name.equals(VanillaGuiLayers.EXPERIENCE_BAR) || name.equals(VanillaGuiLayers.EXPERIENCE_LEVEL)
                || name.equals(VanillaGuiLayers.JUMP_METER))) {
            // (la experiencia y la fuerza del salto del caballo van en la barra que sostiene el retrato)
            event.setCanceled(true);
        }
    }

    // Los iconos de los EFECTOS de Minecraft (arriba a la derecha) bajan para no pisar la vida, el hambre y la armadura. Prioridad mínima:
    // si alguien esconde esa capa, aquí ni llegamos (y no se descuadra el dibujo)
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    static void beforeEffects(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.EFFECTS)) {
            GuiGraphics g = event.getGuiGraphics();
            float shift = HudLayout.topOccupied(g, g.guiWidth() - 60, g.guiWidth());
            g.pose().pushPose();
            // (y dejan el mismo margen a la derecha que el resto del HUD)
            g.pose().translate(2.0f - HudMargin.left(), shift > 0.0f ? shift + 3.0f : HudMargin.top() - 1.0f, 0.0f);
            effectsShifted = true;
        }
    }

    private static boolean effectsShifted;

    // El CHAT de Minecraft (abajo a la izquierda) sube por encima del retrato. (Su última línea acaba 8 píxeles por debajo de posY)
    @SubscribeEvent
    static void raiseChat(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.Chat event) {
        HudLayout.Box box = HudLayout.shown(HudLayout.Element.PORTRAIT);
        if (box != null && box.x() < event.getWindow().getGuiScaledWidth() / 3.0f && box.y() > event.getWindow().getGuiScaledHeight() / 2.0f) {
            event.setPosY(Math.min(event.getPosY(), Math.round(box.y()) - 14));
        }
    }

    @SubscribeEvent
    static void afterEffects(RenderGuiLayerEvent.Post event) {
        if (event.getName().equals(VanillaGuiLayers.EFFECTS) && effectsShifted) {
            effectsShifted = false;
            event.getGuiGraphics().pose().popPose();
        }
    }

    private static void render(GuiGraphics g, DeltaTracker deltaTracker) {
        if (!visible()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        float time = (now % 100000L) / 1000.0f;
        RenderSystem.enableBlend();

        portrait(g, mc.font, player, partial, time);
        if (!healthShown()) {
            return;
        }

        // --- Vida: el valor que se ve y su rastro ---
        float max = Math.max(1.0f, player.getMaxHealth());
        float health = Mth.clamp(player.getHealth(), 0.0f, max);
        float absorption = player.getAbsorptionAmount();
        if (shownHealth < 0.0f) {
            shownHealth = health;
            trailHealth = health;
        }
        if (health < shownHealth) {
            // Daño: lo que se ve baja al instante y el rastro se queda donde estaba
            if (trailHealth < shownHealth) {
                trailHealth = shownHealth;
            }
            shownHealth = health;
            trailHoldUntil = now + 500;
        } else if (health > shownHealth) {
            shownHealth = Math.min(health, shownHealth + Math.max(0.5f, max * 0.6f) * dt);
        }
        if (now > trailHoldUntil && trailHealth > shownHealth) {
            trailHealth = Math.max(shownHealth, trailHealth - max * 0.5f * dt);
        }
        if (trailHealth < shownHealth) {
            trailHealth = shownHealth;
        }

        float total = Math.max(max, health + absorption);
        float level = shownHealth / total;
        float trail = trailHealth / total;
        ResourceLocation liquid = player.isFullyFrozen() || player.getTicksFrozen() > 0 ? FROST
                : player.hasEffect(MobEffects.WITHER) ? WITHER : player.hasEffect(MobEffects.POISON) ? POISON : RED;
        // Con poca vida, el líquido late (se oscurece y aclara)
        float low = health / max;
        int beat = 255;
        if (low < 0.3f) {
            beat = Math.round(255 * (0.72f + 0.28f * Mth.sin(time * (8.0f + (0.3f - low) * 30.0f))));
        }
        // Estilo de la vida y el hambre: filas de iconos (por defecto) o el de cristal de antes
        boolean icons = Config.STATS_STYLE.get() == Config.StatsStyle.ICONS;
        boolean heartHud = !icons && Config.HEART_HUD.get();
        if (!icons) {
            HeartHud.track(health, max, now);
        }
        // Al cambiar el corazón por los iconos, cada estilo tiene su tamaño (los dibujos de cristal ya son grandes de por sí)
        int glassH = Math.max(APPLE_SIZE, heartHud ? HeartHud.H : LIFE_SIZE);
        int height = icons ? StatIcons.height(max, absorption) : glassH + GLASS_GAP + StatIcons.ROW_H;
        HudLayout.Box box = HudLayout.locate(g, HudLayout.Element.STATS, StatIcons.WIDTH, height, icons ? 1.0f : 0.65f);
        // Pegado a la derecha, los números van a la izquierda de los iconos (así las filas quedan alineadas con el borde)
        boolean mirrored = HudLayout.place(HudLayout.Element.STATS).anchorX() == 2;
        int x = mirrored ? StatIcons.NUMBER_W : 0;
        HudLayout.begin(g, HudLayout.Element.STATS, box);
        if (icons) {
            if (absorption > 0.0f && Config.SHOW_BAR_NUMBERS.get()) {
                // (el "+4" de la absorción sobresale de la columna de los números)
                float extra = 20 * box.scale();
                HudLayout.extend(HudLayout.Element.STATS, box, mirrored ? extra : 0.0f, mirrored ? 0.0f : extra);
            }
            StatIcons.render(g, mc.font, player, x, 0, mirrored, health, max, absorption, now, time);
        } else {
            apple(g, mc.font, player, x, glassH - APPLE_SIZE, now, time);
            int lx = x + APPLE_SIZE + GLASS_GAP;
            if (heartHud) {
                HeartHud.render(g, mc.font, player, lx, glassH, health, max, level, trail, absorption / total, liquid, beat, now, time);
            } else {
                lifeOrb(g, mc.font, player, lx, 0, health, absorption, total, level, trail, liquid, beat, time);
            }
            StatIcons.armor(g, mc.font, player, x, glassH + GLASS_GAP, mirrored, now);
        }
        HudLayout.end(g);
    }

    // --- EL RETRATO: el personaje con sus barras al lado (maná, calor, frío), sobre la barra de la experiencia ---
    private static void portrait(GuiGraphics g, Font font, LocalPlayer player, float partial, float time) {
        boolean doll = Config.SHOW_PAPER_DOLL.get();
        boolean experience = experienceShown();
        Optional<float[]> mana = Mana.read(player);
        net.minecraft.world.entity.LivingEntity mount = Config.MOUNT_HUD.get()
                && player.getVehicle() instanceof net.minecraft.world.entity.LivingEntity living && living.isAlive() ? living : null;
        boolean climate = HudClimate.present() && survival();
        int bars = (climate ? 2 : 0) + (mana.isPresent() ? 1 : 0) + (mount != null ? 1 : 0);
        if (!doll && !experience && bars == 0) {
            return;
        }
        // Sin muñeco la pieza es más baja: solo las barras y la rama. "cut" es la línea donde se apoya todo
        int cut = doll ? CUT : bars * BAR_STEP + XP_H / 2 + 1;
        HudLayout.Box box = HudLayout.locate(g, HudLayout.Element.PORTRAIT, GROUP_W, cut + (experience ? XP_H / 2 + 1 : 0), 1.0f);
        HudLayout.begin(g, HudLayout.Element.PORTRAIT, box);
        PoseStack pose = g.pose();
        if (doll) {
            doll(g, player, partial);
        }

        // (por delante del personaje, que se dibuja más cerca de la cámara)
        pose.pushPose();
        pose.translate(0.0f, 0.0f, 400.0f);
        // Las barras se apilan desde abajo; las que no tocan (sin mod de magia, sin temperatura, sin montura) no ocupan sitio. A la derecha del
        // muñeco o, sin él, en el centro de la rama
        int x = doll ? GROUP_W - BAR_W : (GROUP_W - BAR_W) / 2;
        int y = cut - XP_H / 2 - BAR_H - 1;
        if (climate) {
            bar(g, font, BAR_COLD, ICE, x, y, HudClimate.cold(), time, null, true);
            y -= BAR_STEP;
            bar(g, font, BAR_HEAT, FIRE, x, y, HudClimate.heat(), time, null, true);
            y -= BAR_STEP;
        }
        if (mana.isPresent()) {
            float current = mana.get()[0];
            bar(g, font, BAR_MANA, BLUE, x, y, current / Math.max(1.0f, mana.get()[1]), time, String.valueOf(Math.round(current)), false);
            y -= BAR_STEP;
        }
        // La vida de la MONTURA (caballo, mula, camello...), encima de las demás, mientras vas montado
        if (mount != null) {
            bar(g, font, BAR_MOUNT, RED, x, y, mount.getHealth() / Math.max(1.0f, mount.getMaxHealth()), time, exact(mount.getHealth()), false);
        }
        if (experience) {
            experience(g, font, player, cut - XP_H / 2);
        }
        pose.popPose();
        HudLayout.end(g);
    }

    // El muñeco de papel
    private static void doll(GuiGraphics g, LocalPlayer player, float partial) {
        // El personaje, de cintura para arriba (se recorta por la cintura; por arriba y por los lados puede sobresalir: sombreros, alas...)
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot)
                - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot));
        float pitch = Mth.lerp(partial, player.xRotO, player.getXRot());
        g.flush();
        HudLayout.scissor(g, -40, -60, GROUP_W + 7, CUT);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(0.0f, 0.0f, 50.0f);
        // El retrato te mira de frente (como en un espejo): el giro de la cabeza se invierte para que, en pantalla, gire hacia el mismo
        // lado que mueves el ratón. Escala 21·K: con los pies en 50·K−TRIM la cintura queda en CUT (donde se recorta)
        Portrait.render(g, player, DOLL_X, 50.0f * K - TRIM, 21.0f * K, FACING_YAW, -headYaw, pitch, true);
        pose.popPose();
        g.disableScissor();
    }

    // Una barra al lado del muñeco: el medallón y el tubo (textura) con su líquido marmolado, que fluye y se llena de izquierda a derecha
    // hasta una punta brillante. pulse: casi llena, late (el frío y el calor avisan de que estás al límite)
    private static void bar(GuiGraphics g, Font font, ResourceLocation frame, ResourceLocation liquid, int x, int y, float level, float time,
            String text, boolean pulse) {
        level = Mth.clamp(level, 0.0f, 1.0f);
        Orbs.blit(g, frame, x, y, BAR_W, BAR_H);
        int filled = level <= 0.0f ? 0 : Math.max(1, Math.round(BAR_TUBE_W * level));
        if (filled > 0) {
            float shade = pulse && level > 0.75f ? 0.8f + 0.2f * Mth.sin(time * 6.0f) : 1.0f;
            int tx = x + BAR_TUBE_X;
            int ty = y + BAR_TUBE_Y;
            HudLayout.sample(liquid, 1);
            g.setColor(shade, shade, shade, 1.0f);
            int flow = Math.floorMod((int) (-time * 5.0f), 32);
            for (int done = 0; done < filled;) {
                int u = (flow + done) % 32;
                int run = Math.min(filled - done, 32 - u);
                g.blit(liquid, tx + done, ty, u, 9, run, BAR_TUBE_H, 32, 32);
                done += run;
            }
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
            // El cristal: luz arriba y sombra abajo; y la punta
            g.fill(tx, ty, tx + filled, ty + 1, 0x60FFFFFF);
            g.fill(tx, ty + BAR_TUBE_H - 1, tx + filled, ty + BAR_TUBE_H, 0x50000000);
            g.fill(tx + filled - 1, ty, tx + filled, ty + BAR_TUBE_H, 0xD0FFFFFF);
            g.flush();
        }
        if (text != null && Config.SHOW_BAR_NUMBERS.get()) {
            Orbs.number(g, font, text, x + BAR_TUBE_X + BAR_TUBE_W / 2.0f, y + BAR_H / 2.0f + 0.5f, 1.0f, NUMBER_COLOR);
        }
    }

    // La experiencia: una rama con un tubo de cristal que se llena de savia verde de izquierda a derecha, con un punto más brillante en la
    // punta; cada 22 píxeles llenos brota una hoja encima. El nivel va en el centro, en verde con contorno oscuro. Al cargar el salto de un
    // caballo, el tubo enseña la fuerza del salto en ámbar
    private static void experience(GuiGraphics g, Font font, LocalPlayer player, int top) {
        Orbs.blit(g, XP_BAR, 0, top, GROUP_W, XP_H);
        boolean jumping = player.jumpableVehicle() != null && player.getJumpRidingScale() > 0.0f;
        float level = jumping ? player.getJumpRidingScale() : player.experienceProgress;
        int tube = top + 4;
        int filled = Math.round(TUBE_W * Mth.clamp(level, 0.0f, 1.0f));
        if (filled > 0) {
            g.fill(TUBE_X, tube, TUBE_X + filled, tube + 1, jumping ? 0xFFFFE9A8 : 0xFFD2FFA8);
            g.fill(TUBE_X, tube + 1, TUBE_X + filled, tube + 2, jumping ? 0xFFF0A83C : 0xFF7CC44A);
            g.fill(TUBE_X, tube + 2, TUBE_X + filled, tube + 3, jumping ? 0xFFB06A1C : 0xFF4E8A2E);
            g.fill(TUBE_X + filled - 1, tube, TUBE_X + filled, tube + 3, 0xFFF4FFE6);
            g.flush();
            for (int p = 11; p < filled && !jumping; p += 22) {
                // (no en el centro: ahí va el número del nivel)
                if (Math.abs(p - TUBE_W / 2) > 10) {
                    Orbs.blit(g, LEAF, TUBE_X + p - 3, top - 4, 7, 6);
                }
            }
        }
        if (player.experienceLevel > 0) {
            Orbs.number(g, font, String.valueOf(player.experienceLevel), GROUP_W / 2.0f, top + 5.5f, 1.0f, 0xFFB8F08A);
        }
    }

    // (Estilo GLASS sin corazón) El orbe grande de la vida
    private static void lifeOrb(GuiGraphics g, Font font, LocalPlayer player, int x, int y, float health, float absorption, float total,
            float level, float trail, ResourceLocation liquid, int beat, float time) {
        Orbs.Mask mask = Orbs.mask(LIFE_BACK);
        Orbs.blit(g, LIFE_BACK, x, y, LIFE_SIZE, LIFE_SIZE);
        // El rastro del daño: el mismo líquido, más claro y transparente
        Orbs.liquid(g, mask, x, y, level, trail, liquid, time, 1, 0x90FFD8D8);
        Orbs.liquid(g, mask, x, y, 0.0f, level, liquid, time, 1, 0xFF000000 | (beat << 16) | (beat << 8) | beat);
        float top = level;
        if (absorption > 0.0f) {
            top = level + absorption / total;
            Orbs.liquid(g, mask, x, y, level, top, GOLD, time, 1, 0xFFFFFFFF);
        }
        Orbs.glint(g, mask, x, y, top, time, 1, 0x70FFFFFF);
        if (player.hasEffect(MobEffects.REGENERATION)) {
            Orbs.bubbles(g, mask, x, y, level, time, 6, 1, 0xC0FFFFFF);
        }
        g.flush();
        Orbs.blit(g, LIFE_FRAME, x, y, LIFE_SIZE, LIFE_SIZE);
        if (Config.SHOW_BAR_NUMBERS.get()) {
            // Solo el valor (15, no 15/20); la absorción se ve en el líquido dorado de encima
            String text = exact(health);
            Orbs.number(g, font, text, x + LIFE_SIZE / 2 + 0.5f, y + LIFE_SIZE / 2 + 1.5f, text.length() > 3 ? 0.65f : 0.8f, NUMBER_COLOR);
        }
    }

    // La manzana: se llena de zumo dorado según la comida; la saturación son burbujas doradas; con hambre de verdad (6 o menos)
    // tiembla de vez en cuando
    private static void apple(GuiGraphics g, Font font, LocalPlayer player, int x, int y, long now, float time) {
        FoodData food = player.getFoodData();
        if (food.getFoodLevel() <= 6 && (now / 100L) % 30L < 4L) {
            x += (now / 50L) % 2L == 0L ? 1 : -1;
        }
        Orbs.Mask mask = Orbs.mask(APPLE_BACK);
        float level = food.getFoodLevel() / 20.0f;
        Orbs.blit(g, APPLE_BACK, x, y, APPLE_SIZE, APPLE_SIZE);
        Orbs.liquid(g, mask, x, y, 0.0f, level, player.hasEffect(MobEffects.HUNGER) ? POISON : AMBER, time, 4, 0xFFFFFFFF);
        Orbs.glint(g, mask, x, y, level, time, 4, 0x70FFFFFF);
        int sparkles = (int) Math.ceil(Math.min(food.getSaturationLevel(), 20.0f) / 4.0f);
        Orbs.bubbles(g, mask, x, y, level, time, sparkles, 4, 0xD0FFE9A0);
        g.flush();
        Orbs.blit(g, APPLE_FRAME, x, y, APPLE_SIZE, APPLE_SIZE);
        if (Config.SHOW_BAR_NUMBERS.get()) {
            // Dentro, en el centro de la manzana (solo el valor: 13, no 13/20)
            Orbs.number(g, font, String.valueOf(food.getFoodLevel()), x + 18.0f, y + 22.5f, 0.75f, NUMBER_COLOR);
        }
    }

    // El valor exacto como número: sin decimales si es entero y con uno si no (la vida puede ser 17,5)
    private static String exact(float value) {
        return Math.abs(value - Math.round(value)) < 0.05f ? String.valueOf(Math.round(value))
                : String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    // Compatibilidad con mods de maná, sin depender de ellos al compilar (se buscan por su nombre si están instalados)
    private static final class Mana {
        private static boolean resolved;
        private static Method ironsMana;
        private static Holder<Attribute> ironsMaxMana;

        private Mana() {
        }

        // {actual, máximo}, o vacío si no hay ningún mod de maná
        static Optional<float[]> read(LocalPlayer player) {
            if (!FMLEnvironment.production && devMana != null) {
                return Optional.of(devMana);
            }
            if (!resolved) {
                resolved = true;
                if (ModList.get().isLoaded("irons_spellbooks")) {
                    try {
                        ironsMana = Class.forName("io.redspace.ironsspellbooks.player.ClientMagicData").getMethod("getPlayerMana");
                        ironsMaxMana = BuiltInRegistries.ATTRIBUTE
                                .getHolder(ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana")).orElse(null);
                    } catch (ReflectiveOperationException | LinkageError e) {
                        ComfysHud.LOGGER.warn("Iron's Spells is installed but its mana could not be read; no mana orb", e);
                    }
                }
            }
            if (ironsMana == null || ironsMaxMana == null || player.getAttribute(ironsMaxMana) == null) {
                return Optional.empty();
            }
            try {
                float current = ((Number) ironsMana.invoke(null)).floatValue();
                return Optional.of(new float[] { current, (float) player.getAttributeValue(ironsMaxMana) });
            } catch (ReflectiveOperationException | RuntimeException e) {
                ComfysHud.LOGGER.warn("Reading the mana of Iron's Spells failed; hiding the mana orb", e);
                ironsMana = null;
                return Optional.empty();
            }
        }
    }
}
