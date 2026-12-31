package com.comfyghoster.comfystales.client.ui;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.Component;

// La "piel" de Comfy's Tales para los botones y deslizadores de Minecraft. Las pantallas de Tales usan los MISMOS botones que
// Minecraft (así cada opción hace exactamente lo de siempre: guarda, aplica, enseña su ayuda...), pero se dibujan con nuestro
// estilo: lo hacen los mixins AbstractButtonMixin y AbstractSliderButtonMixin, que preguntan aquí antes de dibujar.
// Se pintan con la piel:
// - en una pantalla marcada con Skinned (las de Tales): los botones normales, los de alternar valores y los deslizadores
// - en cualquier pantalla: los widgets marcados uno a uno con mark()
// Los botones con icono o dibujo propio (los de otros mods) nunca se tocan.
public final class TalesSkin {
    // Las pantallas que llevan la piel
    public interface Skinned {
    }

    // El nombre de la opción de cada botón (lo que va a la izquierda, en la fila): dentro del botón solo se escribe el valor
    private static final Map<AbstractWidget, String> CAPTIONS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Set<AbstractWidget> MARKED = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));

    private TalesSkin() {
    }

    public static void caption(AbstractWidget widget, String caption) {
        CAPTIONS.put(widget, caption);
    }

    public static void mark(AbstractWidget widget) {
        MARKED.add(widget);
    }

    private static boolean onSkinnedScreen() {
        return Minecraft.getInstance().screen instanceof Skinned;
    }

    // Lo llama el mixin de AbstractButton antes de dibujar. true = ya lo he dibujado yo (Minecraft no dibuja el suyo)
    public static boolean drawButton(AbstractButton button, GuiGraphics g, int mouseX, int mouseY) {
        if (!skinned(button)) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        int rgb = TalesUi.accent();
        boolean hot = button.active && button.isHoveredOrFocused();
        if (button instanceof CycleButton<?> cycle && cycle.getValue() instanceof Boolean on) {
            String caption = CAPTIONS.get(button);
            TalesUi.toggle(g, mc.font, button.getX(), button.getY(), button.getWidth(), button.getHeight(), on, hot, button.active, rgb,
                    caption != null ? Component.translatable(on ? "menu.comfystales.on" : "menu.comfystales.off") : button.getMessage());
            return true;
        }
        if (hasArrows(button)) {
            // Un botón de varios valores: flechitas ◀ ▶ a los lados. La que tiene el ratón encima se ilumina (con su "tic")
            int zone = button.active && button.isHovered() ? zoneAt(button, mouseX) : 0;
            Integer last = ZONES.put(button, zone);
            if (zone != 0 && (last == null || last != zone)) {
                TalesUi.hover();
            }
            TalesUi.cycle(g, mc.font, button.getX(), button.getY(), button.getWidth(), button.getHeight(), valueText(button), hot,
                    button.active, rgb, zone);
            return true;
        }
        TalesUi.button(g, mc.font, button.getX(), button.getY(), button.getWidth(), button.getHeight(), valueText(button), hot,
                button.active, rgb);
        return true;
    }

    // ---- Las flechas ◀ ▶ de los botones de varios valores (Nubes, Gráficos, Partículas...: los que no son de sí/no)

    // Ancho de la zona de cada flecha, en los bordes del botón
    public static final int ARROW_ZONE = 18;
    // En qué zona estaba el ratón la última vez (para que el "tic" suene solo al entrar en una flecha)
    private static final Map<AbstractWidget, Integer> ZONES = Collections.synchronizedMap(new WeakHashMap<>());

    // ¿Lo dibuja la piel? (en una pantalla de Tales: los botones normales y los de valores; en cualquiera: los marcados)
    private static boolean skinned(AbstractButton button) {
        return MARKED.contains(button)
                || (onSkinnedScreen() && (button.getClass() == Button.class || button instanceof CycleButton<?>));
    }

    // ¿Es un botón de varios valores con flechas? (los de sí/no van con interruptor y no las llevan)
    public static boolean hasArrows(AbstractButton button) {
        return button instanceof CycleButton<?> cycle && !(cycle.getValue() instanceof Boolean) && skinned(button);
    }

    // -1 = sobre la flecha de la izquierda, 1 = sobre la de la derecha, 0 = en el centro
    private static int zoneAt(AbstractButton button, double mouseX) {
        if (mouseX < button.getX() + ARROW_ZONE) {
            return -1;
        }
        return mouseX >= button.getX() + button.getWidth() - ARROW_ZONE ? 1 : 0;
    }

    // Lo llama el mixin al hacer clic: en la flecha izquierda, el valor anterior. (La derecha y el centro siguen como siempre: el
    // siguiente; con Mayús, el anterior.) true = ya está hecho
    public static boolean clickArrow(AbstractButton button, double mouseX) {
        if (!button.active || !hasArrows(button) || zoneAt(button, mouseX) != -1) {
            return false;
        }
        ((com.comfyghoster.comfystales.mixin.CycleButtonAccessor) button).comfystales$cycle(-1);
        return true;
    }

    // Lo llama el mixin al pulsar una tecla con el botón elegido (teclado o mando): izquierda = anterior, derecha = siguiente
    public static boolean arrowKey(AbstractButton button, int keyCode) {
        if (!button.active || !button.isFocused() || (keyCode != 262 && keyCode != 263) || !hasArrows(button)) {
            return false;
        }
        ((com.comfyghoster.comfystales.mixin.CycleButtonAccessor) button).comfystales$cycle(keyCode == 263 ? -1 : 1);
        button.playDownSound(Minecraft.getInstance().getSoundManager());
        return true;
    }

    // Lo llama el mixin de AbstractSliderButton
    public static boolean drawSlider(AbstractSliderButton slider, double value, GuiGraphics g) {
        if (!MARKED.contains(slider) && !onSkinnedScreen()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean hot = slider.active && slider.isHoveredOrFocused();
        TalesUi.slider(g, mc.font, slider.getX(), slider.getY(), slider.getWidth(), slider.getHeight(), value, valueText(slider), hot,
                slider.active, TalesUi.accent());
        return true;
    }

    // El texto del botón sin el nombre de la opción delante ("Distancia de renderizado: 12 chunks" -> "12 chunks") cuando el
    // nombre ya va escrito en la fila
    private static Component valueText(AbstractWidget widget) {
        Component message = widget.getMessage();
        String caption = CAPTIONS.get(widget);
        if (caption == null || caption.isEmpty()) {
            return message;
        }
        String text = message.getString();
        if (!text.startsWith(caption)) {
            return message;
        }
        String rest = text.substring(caption.length());
        int i = 0;
        while (i < rest.length() && (rest.charAt(i) == ':' || Character.isWhitespace(rest.charAt(i)))) {
            i++;
        }
        rest = rest.substring(i);
        return rest.isEmpty() ? message : Component.literal(rest);
    }
}
