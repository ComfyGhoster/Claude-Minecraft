package com.comfyghoster.comfysscarymonsters.client;

import java.lang.reflect.Method;
import java.util.function.Function;

import com.comfyghoster.comfysscarymonsters.ClientConfig;
import com.comfyghoster.comfysscarymonsters.ClientConfig.FreshAnimationsMode;
import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;

import net.neoforged.fml.ModList;

// Compatibilidad con Entity Model Features (EMF), el mod que usan los resource packs como Fresh Animations para animar a
// zombis, esqueletos, etc. EMF recoloca las piezas del modelo en cada fotograma y taparía nuestras posturas al gatear.
// Su API permite registrar "condiciones": mientras devuelvan true para un mob, EMF...
// - PAUSE: ...no le aplica sus animaciones (se sigue viendo el modelo del pack, con nuestras posturas).
// - VANILLA_MODEL: ...lo dibuja con el modelo normal de Minecraft (por si el modelo del pack se viera roto al gatear).
// La opción freshAnimationsMode (config del cliente) elige cuál; se lee en cada fotograma, así que se puede cambiar en el juego.
// Todo por reflexión: si EMF no está instalado, no pasa nada.
public final class EmfCompat {
    private EmfCompat() {
    }

    public static void register() {
        if (!ModList.get().isLoaded("entity_model_features")) {
            return;
        }
        try {
            Class<?> api = Class.forName("traben.entity_model_features.EMFAnimationApi");
            // EMF nos pasa el mob que va a dibujar (su tipo EMFEntity lo implementan las propias entidades)
            Function<Object, Boolean> pause = entity -> mode() == FreshAnimationsMode.PAUSE && animated(entity);
            Function<Object, Boolean> vanilla = entity -> mode() == FreshAnimationsMode.VANILLA_MODEL && animated(entity);
            Method registerPause = api.getMethod("registerPauseCondition", Function.class);
            Method registerVanilla = api.getMethod("registerVanillaModelCondition", Function.class);
            registerPause.invoke(null, pause);
            registerVanilla.invoke(null, vanilla);
            ComfysScaryMonsters.LOGGER.info("Entity Model Features found: its animations step aside while a zombie crawls");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysScaryMonsters.LOGGER.warn("Entity Model Features is installed but its API could not be used; "
                    + "resource pack animations may hide the crawling pose", e);
        }
    }

    // ¿Tiene ahora mismo alguna animación de este mod? (gatear, rugir, abalanzarse, agarrar, tambalearse)
    private static boolean animated(Object entity) {
        return CrawlClient.isPosed(entity) || MobAnimClient.isAnimating(entity);
    }

    private static FreshAnimationsMode mode() {
        return ClientConfig.FRESH_ANIMATIONS_MODE.get();
    }
}
