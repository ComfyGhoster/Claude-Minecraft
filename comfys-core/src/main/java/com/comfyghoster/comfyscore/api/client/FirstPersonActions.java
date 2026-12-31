package com.comfyghoster.comfyscore.api.client;

import java.util.List;
import java.util.function.BooleanSupplier;

import com.comfyghoster.comfyscore.client.FirstPersonArms;

import net.minecraft.resources.ResourceLocation;

// API PÚBLICA de Comfy's Core (nombres estables: no renombrar). El REGISTRO de las capas de Player Animator que importan en primera persona.
// Cada mod apunta aquí sus capas al arrancar (una sola vez) y las dos primeras personas las leen de esta lista:
//  - la básica de Core (client/FirstPersonArms): mientras alguna de estas capas está activa, se ven tus brazos animados en vez de las manos
//    de Minecraft (sin Comfy's First Person instalado)
//  - la completa de Comfy's First Person: según el TIPO de cada capa (Kind) la encuadra de una forma u otra
// Así un mod nuevo solo tiene que registrar sus capas aquí para que las dos primeras personas las conozcan. Solo en el cliente
public final class FirstPersonActions {
    // Qué es cada capa (decide cómo la encuadra Comfy's First Person). No cambiar los nombres: otros mods los usan
    public enum Kind {
        // Ataques, armas y guardias (puñetazos, espada, escudo, giro...): se encuadran delante de la cámara. Es el tipo de serie
        ATTACK,
        // Movimientos (dash, volteretas, paredes, valla, nado...): se encuadran igual que los ataques
        MOVE,
        // Gateo a cuatro patas: tiene su propio encuadre (las manos pisando el suelo delante)
        CRAWL,
        // Una postura del cuerpo con una mano en la tripa (la cojera del hambre): su propio encuadre
        LIMP,
        // Manos que van a un sitio del mundo (tocar paredes y botones, comer, escaleras de mano): casi sin tocar, para que lleguen allí
        REACH,
        // Una postura de TODO el cuerpo que no apunta a nada (el equilibrio en un borde): sus brazos salen de los hombros de verdad
        BALANCE
    }

    private FirstPersonActions() {
    }

    // Esta capa (p. ej. "comfyscombat:fists") cuenta como acción de ataque: mientras esté activa, se ven los brazos
    public static void addLayer(ResourceLocation layer) {
        addLayer(layer, Kind.ATTACK);
    }

    // Una capa "suave" de ataque (casi siempre encendida o de poca acción): con Punchy instalado y la opción firstPersonYieldToPunchy,
    // la primera persona básica de Core no la toma (la anima Punchy)
    public static void addSoftLayer(ResourceLocation layer) {
        addSoftLayer(layer, Kind.ATTACK);
    }

    // Lo mismo, diciendo de qué tipo es la capa
    public static void addLayer(ResourceLocation layer, Kind kind) {
        FirstPersonArms.addActionLayer(layer, kind, false, true);
    }

    public static void addSoftLayer(ResourceLocation layer, Kind kind) {
        FirstPersonArms.addActionLayer(layer, kind, true, true);
    }

    // Una capa que solo debe conocer la primera persona COMPLETA (Comfy's First Person) y no la básica de Core: posturas que se ven casi
    // siempre (p. ej. la ballesta cargada) y que en la básica quitarían las manos de Minecraft todo el rato
    public static void addFramedOnlyLayer(ResourceLocation layer, Kind kind) {
        FirstPersonArms.addActionLayer(layer, kind, false, false);
    }

    // Las capas registradas de un tipo (en el orden en que se registraron). Lista de solo lectura que se va llenando al arrancar los mods
    public static List<ResourceLocation> layers(Kind kind) {
        return FirstPersonArms.layersOf(kind);
    }

    // Para OTRA primera persona hecha con Player Animator (Comfy's First Person): mientras esta condición sea cierta, en la pasada de
    // primera persona se aplican TODAS las capas activas, no solo las que piden primera persona (lo hace el AnimationStackMixin de Core)
    public static void allLayersWhile(BooleanSupplier condition) {
        FirstPersonArms.addAllLayersCondition(condition);
    }

    // ¿Se están viendo ahora los brazos de Core en primera persona?
    public static boolean isActive() {
        return FirstPersonArms.isActive();
    }
}
