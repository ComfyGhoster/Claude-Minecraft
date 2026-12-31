package com.comfyghoster.comfyscombat.client;

import java.util.Collections;
import java.util.Map;
import java.util.Set;

import com.google.common.collect.MapMaker;

// Mapas y conjuntos cuya clave es una entidad, comparada por el OBJETO y sin impedir que se borre de la memoria.
// Un WeakHashMap normal no sirve: Entity.equals() solo mira el número de entidad, y al reaparecer o cambiar de dimensión tu jugador es un
// objeto nuevo con el MISMO número. Heredaba los estados del anterior (se creía ya cubierto, con la pose puesta...) y salía sin su pose.
// (no admiten claves ni valores null)
final class ByIdentity {
    private ByIdentity() {
    }

    static <K, V> Map<K, V> map() {
        return new MapMaker().weakKeys().makeMap();
    }

    static <K> Set<K> set() {
        return Collections.newSetFromMap(ByIdentity.<K, Boolean>map());
    }
}
