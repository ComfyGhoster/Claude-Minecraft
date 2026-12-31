package com.comfyghoster.comfysmovements;

// Lo que BoatRowMixin le añade a las barcas de Minecraft (una "interfaz": una lista de métodos que una clase promete tener).
// Sirve para preguntarle a una barca algo que Minecraft guarda en privado
public interface RowingBoat {
    // ¿Está flotando en el agua? (no en tierra, en hielo, en el aire ni hundida)
    boolean comfysmovements$rowingInWater();
}
