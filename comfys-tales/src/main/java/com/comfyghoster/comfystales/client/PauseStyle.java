package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfystales.Races;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

// El menú de PAUSA con la estética del modpack (la del menú principal): botones planos oscuros con una barra de color de tu raza
// que se ilumina al pasar el ratón, el título "Cuentos de Comfy" con su línea dorada y un velo suave en los bordes.
//
// COMPATIBILIDAD: NO se sustituye la pantalla de pausa (Essential, AFK Cinema y otros mods meten sus widgets en ella y los
// perderían). Los widgets quedan exactamente donde los puso Minecraft (y esos mods); aquí solo se redibuja ENCIMA el aspecto de los
// botones normales. Solo se tocan los que son exactamente un Button de Minecraft: los que tienen icono o dibujo propio (los de Essential,
// los cuadraditos de otros mods...) se dejan como están, porque taparlos les quitaría el dibujo. El texto de cada botón se vuelve a
// escribir con su propio mensaje (los iconos que otros mods ponen DENTRO del texto se conservan). Esto va por código porque los
// paquetes de recursos de la instancia (GUI SimpleStylized, GUIRetextures...) pisan los sprites de botón que trae el mod.
public final class PauseStyle {
    private static final int GOLD = 0xE9C873;
    private static final int TEXT = 0xE9E6DA;
    private static final int TEXT_DIM = 0xB5B4A6;
    private static final int TEXT_OFF = 0x6E6F66;

    private PauseStyle() {
    }

    // El título "Menú del juego" de Minecraft se oculta (lo sustituye el nuestro, que va en el mismo sitio). Solo ESE widget de texto
    @SubscribeEvent
    public static void onRenderPre(ScreenEvent.Render.Pre event) {
        Screen screen = event.getScreen();
        if (!(screen instanceof PauseScreen) || !TalesClientConfig.storyMenu()) {
            return;
        }
        String title = screen.getTitle().getString();
        for (var child : screen.children()) {
            if (child instanceof StringWidget text && text.getMessage().getString().equals(title)) {
                text.visible = false;
            }
        }
    }

    @SubscribeEvent
    public static void onRenderPost(ScreenEvent.Render.Post event) {
        Screen screen = event.getScreen();
        // Solo la pausa de Minecraft (también si otro mod la amplía)
        if (!(screen instanceof PauseScreen) || !TalesClientConfig.storyMenu()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int rgb = accent();

        List<Button> buttons = new ArrayList<>();
        for (var child : screen.children()) {
            if (child instanceof Button button && button.getClass() == Button.class && button.visible) {
                buttons.add(button);
            }
        }

        // MUY IMPORTANTE: vaciar el dibujo pendiente. Minecraft agrupa los textos en un lote que se pinta DESPUÉS de los rellenos, así
        // que sin esto el texto original de cada botón se dibujaría por encima de mi panel (y se vería doble donde el mío no coincide)
        g.flush();
        // Y subir todo lo mío un poco en profundidad: el texto de Minecraft se dibuja con un adelanto minúsculo respecto a los
        // rellenos, así que a la misma profundidad seguiría asomando por encima de mi panel
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 5.0f);
        // El velo suave de los bordes (sin tapar el centro, donde están los botones y lo de otros mods)
        vignette(g, screen.width, screen.height, rgb);
        float time = (System.currentTimeMillis() % 1000000L) / 1000.0f;
        for (Button button : buttons) {
            drawButton(g, font, button, rgb, time);
        }
        drawTitle(g, font, buttons, screen.width, rgb);
        g.pose().popPose();
    }

    // El color de la raza que tuviste la última vez (el mismo del menú principal)
    private static int accent() {
        return Races.byId(TalesClientConfig.lastRace()) == Races.ELF ? 0x6BD97A : 0xE2B65A;
    }

    // Un velo oscuro que se desvanece hacia el centro, solo a izquierda y derecha y un poco abajo
    private static void vignette(GuiGraphics g, int w, int h, int rgb) {
        int side = Math.round(w * 0.22f);
        for (int x = 0; x < side; x++) {
            float f = 1.0f - x / (float) side;
            int a = Math.round(0x70 * f * f);
            g.fill(x, 0, x + 1, h, a << 24);
            g.fill(w - 1 - x, 0, w - x, h, a << 24);
        }
        // Y un resplandor tenue del color de la raza desde abajo
        g.fillGradient(0, Math.round(h * 0.7f), w, h, 0x00000000 | rgb, 0x22000000 | rgb);
    }

    // El botón plano: fondo oscuro, barra de color a la izquierda, línea fina abajo al pasar el ratón y el texto del botón
    private static void drawButton(GuiGraphics g, Font font, Button button, int rgb, float time) {
        int x = button.getX();
        int y = button.getY();
        int w = button.getWidth();
        int h = button.getHeight();
        boolean active = button.active;
        boolean hot = active && button.isHoveredOrFocused();

        // Fondo (opaco: tapa el botón de piedra de debajo)
        int base = hot ? 0xFF22301F : 0xFF111711;
        g.fill(x, y, x + w, y + h, base);
        // Borde fino
        int border = hot ? 0x55FFFFFF : 0x28FFFFFF;
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
        // Barra de color a la izquierda (más ancha y brillante al pasar el ratón)
        int bar = hot ? 4 : 2;
        int barColor = active ? (hot ? 0xFF000000 | rgb : 0xAA000000 | (rgb & 0xFFFFFF)) : 0x44FFFFFF;
        g.fill(x + 1, y + 1, x + 1 + bar, y + h - 1, barColor);
        if (hot) {
            // Línea que se apaga hacia la derecha, bajo el botón, y un brillo que respira
            for (int i = 0; i < w - 6; i++) {
                float f = 1.0f - i / (float) (w - 6);
                g.fill(x + 3 + i, y + h - 2, x + 4 + i, y + h - 1, (Math.max(8, Math.round(f * 0xC0)) << 24) | rgb);
            }
            int glow = Math.round(0x18 + 0x0A * Mth.sin(time * 4.0f));
            g.fill(x + 1 + bar, y + 1, x + w - 1, y + h - 2, (glow << 24) | rgb);
        }

        // El texto, centrado; si no cabe, se encoge (los iconos metidos en el texto por otros mods se conservan)
        Component label = button.getMessage();
        int color = !active ? TEXT_OFF : hot ? 0xFFFFFF : TEXT;
        int textW = font.width(label);
        float scale = textW > w - 14 ? Math.max(0.6f, (w - 14) / (float) textW) : 1.0f;
        g.pose().pushPose();
        g.pose().translate(x + w / 2.0f, y + (h - 8 * scale) / 2.0f, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, label, -textW / 2, 0, color, true);
        g.pose().popPose();
    }

    // El título, sobre el primer botón: "Cuentos de Comfy" en dorado, "Pausa" y una línea que se apaga a los lados
    private static void drawTitle(GuiGraphics g, Font font, List<Button> buttons, int screenWidth, int rgb) {
        if (buttons.isEmpty()) {
            return;
        }
        int top = Integer.MAX_VALUE;
        int left = Integer.MAX_VALUE;
        int right = Integer.MIN_VALUE;
        for (Button button : buttons) {
            top = Math.min(top, button.getY());
            left = Math.min(left, button.getX());
            right = Math.max(right, button.getX() + button.getWidth());
        }
        int center = (left + right) / 2;
        Component brand = Component.translatable("menu.comfystales.title_top").append(" ").append(Component.translatable("menu.comfystales.title_main"));
        Component pause = Component.translatable("menu.comfystales.pause");
        int y = top - 30;
        g.drawString(font, brand.copy().withStyle(s -> s.withBold(true)), center - font.width(brand) / 2 - 1, y, 0xFF000000 | GOLD, true);
        g.drawString(font, pause, center - font.width(pause) / 2, y + 11, 0xFF000000 | TEXT_DIM, true);
        // La línea fina con un punto del color de la raza en el centro, que se apaga hacia los lados
        int half = (right - left) / 2;
        for (int i = 0; i < half; i++) {
            float f = 1.0f - i / (float) half;
            int a = Math.max(4, Math.round(f * 0x90));
            g.fill(center + i, y + 22, center + i + 1, y + 23, (a << 24) | 0xFFFFFF);
            g.fill(center - i - 1, y + 22, center - i, y + 23, (a << 24) | 0xFFFFFF);
        }
        g.fill(center - 3, y + 21, center + 3, y + 24, 0xFF000000 | rgb);
    }
}
