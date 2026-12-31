package com.comfyghoster.comfystales;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

// La ropa de un jugador: las prendas que lleva puestas (hueco -> prenda). Se guarda en el jugador (ModAttachments.WARDROBE) y se conserva
// al morir. Es inmutable: cada cambio crea uno nuevo.
// - learned: antes, las prendas "aprendidas" del guardarropa. Ahora la ropa es un objeto normal del inventario; esta lista solo sirve para
//   saber qué prendas recibió ya el jugador (la capa del elfo se da una sola vez)
// - itemsGiven: false en los jugadores de antes del cambio: al entrar se les dan como objetos las prendas aprendidas que no llevaban
//   puestas (ServerWardrobe.migrate). Los jugadores nuevos empiezan con true
public record WardrobeData(List<String> learned, Map<String, String> equipped, boolean itemsGiven) {
    public static final WardrobeData EMPTY = new WardrobeData(List.of(), Map.of(), true);

    public static final Codec<WardrobeData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.listOf().fieldOf("learned").forGetter(WardrobeData::learned),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("equipped").forGetter(WardrobeData::equipped),
            Codec.BOOL.optionalFieldOf("items_given", false).forGetter(WardrobeData::itemsGiven))
            .apply(instance, WardrobeData::new));

    public boolean knows(String garment) {
        return learned.contains(garment);
    }

    public boolean wears(String garment) {
        return equipped.containsValue(garment);
    }

    public WardrobeData learn(String garment) {
        if (knows(garment)) {
            return this;
        }
        List<String> list = new ArrayList<>(learned);
        list.add(garment);
        return new WardrobeData(List.copyOf(list), equipped, itemsGiven);
    }

    // Se pone la prenda en su hueco (quitando la que hubiera) o, si ya la llevaba, se la quita
    public WardrobeData toggle(Garments.Garment garment) {
        Map<String, String> map = new LinkedHashMap<>(equipped);
        if (garment.id().equals(map.get(garment.slot().id))) {
            map.remove(garment.slot().id);
        } else {
            map.put(garment.slot().id, garment.id());
        }
        return new WardrobeData(learned, Map.copyOf(map), itemsGiven);
    }

    public WardrobeData wear(Garments.Garment garment) {
        Map<String, String> map = new LinkedHashMap<>(equipped);
        map.put(garment.slot().id, garment.id());
        return new WardrobeData(learned, Map.copyOf(map), itemsGiven);
    }

    // Se quita lo que lleve en ese hueco
    public WardrobeData takeOff(Garments.Slot slot) {
        Map<String, String> map = new LinkedHashMap<>(equipped);
        map.remove(slot.id);
        return new WardrobeData(learned, Map.copyOf(map), itemsGiven);
    }

    public WardrobeData markItemsGiven() {
        return new WardrobeData(learned, equipped, true);
    }

    // La prenda que lleva en ese hueco (null si nada)
    public String inSlot(Garments.Slot slot) {
        return equipped.get(slot.id);
    }

    // Las prendas puestas, en una lista (para mandarlas a los clientes)
    public List<String> equippedList() {
        return List.copyOf(equipped.values());
    }
}
