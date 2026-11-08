package com.comfyghoster.comfystales;

import java.util.List;

import net.minecraft.world.item.Item;

// Una raza: su nombre interno (id), los corazones con los que empieza, el objeto que hace de icono, cuántos rasgos
// (líneas de "Atributos") tiene y sus habilidades. Los textos van en los archivos de idioma:
//   race.comfystales.<id>, race.comfystales.<id>.lore, race.comfystales.<id>.trait.<n>
//   ability.comfystales.<id>.<habilidad> y ability.comfystales.<id>.<habilidad>.desc
public record Race(String id, int hearts, Item icon, int traits, List<Ability> abilities) {

    public enum Kind {
        PASSIVE, ACTIVE, WEAKNESS
    }

    // preview = cómo se enseña en la pantalla al pasar el ratón por encima (null = no se enseña)
    public record Ability(String id, Kind kind, Item icon, String preview) {
    }

    // Las habilidades activas (las que se usan con Ctrl+F), en orden
    public List<Ability> actives() {
        return abilities.stream().filter(ability -> ability.kind() == Kind.ACTIVE).toList();
    }

    public String nameKey() {
        return "race." + ComfysTales.MODID + "." + id;
    }

    public String abilityKey(Ability ability) {
        return "ability." + ComfysTales.MODID + "." + id + "." + ability.id();
    }
}
