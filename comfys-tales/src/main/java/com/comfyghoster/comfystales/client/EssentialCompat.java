package com.comfyghoster.comfystales.client;

import java.lang.reflect.Method;

import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

// Compatibilidad con el mod ESSENTIAL en el menú de pausa (sin depender de él: todo por el nombre de sus clases).
//
// Cómo mete Essential sus cosas en la pausa: al final de PauseScreen.init() añade a la pantalla unos botones "representantes"
// (proxies; clase gg.essential.gui.proxies.EssentialProxyElement, hija de Button): uno por cada botón suyo (Host, Social,
// Wardrobe, Pictures, Settings), uno por la figura del personaje y uno por cada aviso ("NEW", "BETA"...). Pero lo que se VE no
// son esos botones: Essential lo dibuja aparte, en su propia capa por encima de la pantalla, colocado según su diseño. Los
// representantes solo sirven para que los mods de menús puedan moverlos o esconderlos: cada vez que se dibuja uno, Essential mira
// si alguien lo ha escondido (visible = false), movido o cambiado, y si es así deja de dibujar el suyo y sigue al representante.
//
// Por eso Tales NO los quita de la pantalla (si se quitan, nadie avisa a Essential y sigue dibujando encima del menú): los deja,
// pero escondidos y lejos, fuera de la pantalla. Así Essential aparta sus botones y la figura del personaje él solo. Sus
// funciones pasan a "Más opciones" con un nombre que se entiende, y al pulsarlas se llama a la acción del botón de Essential.
public final class EssentialCompat {
    private static final String PROXY = "gg.essential.gui.proxies.EssentialProxyElement";
    private static final String MENU_BUTTON = "gg.essential.gui.proxies.MenuButtonProxy";
    // Lejos de todo: ningún ratón llega aquí
    private static final int AWAY = -20000;

    private EssentialCompat() {
    }

    // ¿Es uno de los representantes de Essential?
    static boolean isProxy(Object widget) {
        for (Class<?> type = widget.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName().equals(PROXY)) {
                return true;
            }
        }
        return false;
    }

    // ¿Es un botón con una función (Host, Social...)? La figura del personaje y los avisos ("NEW") no lo son
    static boolean isAction(AbstractWidget widget) {
        return widget.getClass().getName().equals(MENU_BUTTON);
    }

    // Lo esconde y lo aparta. Essential lo ve al dibujarlo (se sigue "dibujando" aunque no se vea) y quita lo suyo
    static void hide(AbstractWidget widget) {
        widget.visible = false;
        widget.active = false;
        widget.setPosition(AWAY, AWAY);
    }

    // El nombre interno del botón: invite_host, social, wardrobe, wardrobe_2, pictures, settings...
    static String id(AbstractWidget widget) {
        try {
            Method method = widget.getClass().getMethod("getEssentialId");
            Object id = method.invoke(widget);
            if (id instanceof String text) {
                return text;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Si no se puede leer, se saca del texto del representante, que es "<essential_ID>"
        }
        String text = widget.getMessage().getString();
        if (text.startsWith("<essential_") && text.endsWith(">")) {
            return text.substring("<essential_".length(), text.length() - 1);
        }
        return text;
    }

    // El nombre que se ve en "Más opciones". wardrobe_2 es el mismo vestuario (el botoncito de la camiseta bajo el personaje)
    static String labelId(AbstractWidget widget) {
        String id = id(widget);
        return id.equals("wardrobe_2") ? "wardrobe" : id;
    }

    static Component nameOf(AbstractWidget widget) {
        String id = labelId(widget);
        return switch (id) {
            case "invite_host", "social", "wardrobe", "pictures", "settings" -> Component.translatable("menu.comfystales.essential." + id);
            default -> Component.translatable("menu.comfystales.mod_button", "Essential");
        };
    }

    // Pulsa el botón de Essential: busca su botón de verdad (el que Essential dibujaba) y ejecuta su acción
    static boolean press(AbstractWidget widget) {
        try {
            Object component = widget.getClass().getMethod("getEssentialComponent").invoke(widget);
            if (component != null) {
                for (Method method : widget.getClass().getMethods()) {
                    if (method.getName().equals("click") && method.getParameterCount() == 1
                            && method.getParameterTypes()[0].isInstance(component)) {
                        method.invoke(widget, component);
                        return true;
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysTales.LOGGER.warn("Could not press an Essential pause button from 'More options'", e);
        }
        return false;
    }
}
