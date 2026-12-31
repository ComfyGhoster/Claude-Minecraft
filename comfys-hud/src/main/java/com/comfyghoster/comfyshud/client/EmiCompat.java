package com.comfyghoster.comfyshud.client;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.widget.Bounds;

// Plugin para EMI (la lista de recetas que sale a los lados de los inventarios). EMI lo encuentra solo por la anotación
// @EmiEntrypoint; si EMI no está instalado, esta clase no se carga nunca.
// Por ahora no queremos EMI en el inventario de fantasía: le marcamos toda la pantalla como "zona prohibida" y no le queda sitio donde dibujarse
@EmiEntrypoint
public class EmiCompat implements EmiPlugin {
    @Override
    public void register(EmiRegistry registry) {
        registry.addExclusionArea(PackScreen.class, (screen, consumer) -> consumer.accept(new Bounds(0, 0, screen.width, screen.height)));
        // El inventario creativo de la mochila: EMI sí (es útil en creativo), pero sin tapar las pestañas ni el muñeco
        registry.addExclusionArea(PackCreativeScreen.class, (screen, consumer) -> {
            for (int[] r : screen.devExclusions()) {
                consumer.accept(new Bounds(r[0], r[1], r[2], r[3]));
            }
        });
        // Lo mismo con la ventana de accesorios (solo si Curios está instalado: si no, esa clase no debe ni nombrarse)
        if (CuriosBridge.loaded()) {
            registry.addExclusionArea(PackCuriosScreen.class, (screen, consumer) -> consumer.accept(new Bounds(0, 0, screen.width, screen.height)));
        }
    }
}
