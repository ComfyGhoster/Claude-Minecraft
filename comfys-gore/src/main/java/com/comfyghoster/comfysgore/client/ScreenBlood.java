package com.comfyghoster.comfysgore.client;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfysgore.ComfysGore;
import com.comfyghoster.comfysgore.Config;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// Sangre en la pantalla: al recibir daño aparecen salpicaduras en los BORDES (nunca en el centro, para no tapar la vista),
// que escurren despacio hacia abajo y se desvanecen. Cuanto más daño, más y más grandes; con poca vida, más intensas.
// Es una capa del HUD (como el corazón de la vida), justo debajo de la mira y la barra
public final class ScreenBlood {
    private static final ResourceLocation[] TEX = new ResourceLocation[4];
    static {
        for (int i = 0; i < 4; i++) {
            TEX[i] = ResourceLocation.fromNamespaceAndPath(ComfysGore.MODID, "textures/fx/pantalla_" + i + ".png");
        }
    }

    private static final class Splat {
        // Posición del centro en fracciones de la pantalla (0..1) y tamaño en fracción del alto
        float x;
        float y;
        float size;
        float rotation;
        int variant;
        float r;
        float g;
        float b;
        float alpha;
        int age;
        int life;
        float slide;
        float slideSpeed;
        float prevSlide;
    }

    private static final List<Splat> SPLATS = new ArrayList<>();
    private static final int MAX = 14;
    private static float lastHealth = Float.NaN;

    private ScreenBlood() {
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ResourceLocation.fromNamespaceAndPath(ComfysGore.MODID, "screen_blood"),
                ScreenBlood::render);
    }

    public static int count() {
        return SPLATS.size();
    }

    // Mira si el jugador ha perdido vida; mueve y borra las salpicaduras
    static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        float health = player.getHealth();
        if (!Float.isNaN(lastHealth) && health < lastHealth - 0.05f && player.isAlive() && !player.isCreative() && !player.isSpectator()) {
            float damage = lastHealth - health;
            float low = 1.0f - Mth.clamp(health / Math.max(1.0f, player.getMaxHealth()), 0.0f, 1.0f);
            int count = 1 + (int) (damage / 2.5f) + (low > 0.6f ? 1 : 0);
            splash(BloodKind.of(player), Mth.clamp(0.35f + damage * 0.06f + low * 0.35f, 0.3f, 1.0f), count);
        }
        lastHealth = player.isAlive() ? health : Float.NaN;
        for (int i = SPLATS.size() - 1; i >= 0; i--) {
            Splat s = SPLATS.get(i);
            s.age++;
            s.prevSlide = s.slide;
            // Escurre: al principio quieta, luego cada vez algo más deprisa (como una gota que se descuelga)
            if (s.age > 12) {
                s.slideSpeed = Math.min(s.slideSpeed + 0.00004f, 0.0016f);
                s.slide += s.slideSpeed;
            }
            if (s.age > s.life) {
                SPLATS.remove(i);
            }
        }
    }

    // Añade 'count' salpicaduras con fuerza 0..1 (tamaño y opacidad)
    public static void splash(BloodKind kind, float strength, int count) {
        if (!Config.SCREEN_BLOOD.get() || Config.INTENSITY.get() <= 0.0 || !kind.bleeds()) {
            return;
        }
        RandomSource rnd = RandomSource.create();
        float k = (float) Math.min(1.5, Config.INTENSITY.get());
        for (int i = 0; i < count; i++) {
            if (SPLATS.size() >= MAX) {
                SPLATS.remove(0);
            }
            Splat s = new Splat();
            // Un borde al azar: izquierda, derecha o esquinas de arriba. Nunca en el centro ni encima de la barra de abajo
            int edge = rnd.nextInt(4);
            switch (edge) {
                case 0 -> {
                    s.x = rnd.nextFloat() * 0.14f;
                    s.y = 0.1f + rnd.nextFloat() * 0.7f;
                }
                case 1 -> {
                    s.x = 0.86f + rnd.nextFloat() * 0.14f;
                    s.y = 0.1f + rnd.nextFloat() * 0.7f;
                }
                case 2 -> {
                    s.x = rnd.nextFloat() * 0.3f;
                    s.y = rnd.nextFloat() * 0.12f;
                }
                default -> {
                    s.x = 0.7f + rnd.nextFloat() * 0.3f;
                    s.y = rnd.nextFloat() * 0.12f;
                }
            }
            s.size = (0.2f + rnd.nextFloat() * 0.16f) * (0.75f + strength * 0.5f);
            s.rotation = (rnd.nextFloat() - 0.5f) * 0.5f;
            s.variant = rnd.nextInt(4);
            s.r = kind.r();
            s.g = kind.g();
            s.b = kind.b();
            s.alpha = Mth.clamp(strength * k, 0.2f, 0.95f);
            s.life = 60 + rnd.nextInt(50) + (int) (strength * 40);
            SPLATS.add(s);
        }
    }

    private static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (SPLATS.isEmpty() || mc.options.hideGui || !Config.SCREEN_BLOOD.get()) {
            return;
        }
        float partial = delta.getGameTimeDeltaPartialTick(false);
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        for (Splat s : SPLATS) {
            float age = s.age + partial;
            float fade = 1.0f - Mth.clamp((age - s.life * 0.55f) / (s.life * 0.45f), 0.0f, 1.0f);
            // Aparece de golpe pero con un pequeño "plof" de tamaño
            float pop = Math.min(1.0f, 0.75f + age / 3.0f * 0.25f);
            float alpha = s.alpha * fade;
            if (alpha <= 0.01f) {
                continue;
            }
            float slide = Mth.lerp(partial, s.prevSlide, s.slide);
            int size = Math.max(8, (int) (s.size * height * pop));
            float cx = s.x * width;
            float cy = (s.y + slide) * height;
            graphics.pose().pushPose();
            graphics.pose().translate(cx, cy, 0);
            graphics.pose().mulPose(com.mojang.math.Axis.ZP.rotation(s.rotation));
            // Un poco más oscura que en el mundo: la sangre en primer plano se ve espesa
            graphics.setColor(s.r * 0.85f, s.g * 0.85f, s.b * 0.85f, alpha);
            graphics.blit(TEX[s.variant], -size / 2, -size / 2, size, size, 0, 0, 128, 128, 128, 128);
            graphics.pose().popPose();
        }
        graphics.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }
}
