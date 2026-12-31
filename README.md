# Comfy's

Serie de mods para **Minecraft 1.21.1** con **NeoForge 21.1.x**. Cada carpeta `comfys-<nombre>/` es un mod independiente.

## Primeros mods en publicarse

| Mod | Qué hace |
| --- | --- |
| Core | Base común que usan los demás |
| Combat | Combate con espada, puños y mazo |
| Movements | Dash, esquivar, trepar, deslizarse |
| Animations | Animaciones del cuerpo entero |
| Atmosphere | Luz, sombras, agua y ambiente |
| Melodies | Música según el lugar y el momento |
| HUD | Interfaz e inventario de fantasía |
| Scary Monsters | Monstruos más peligrosos y sigilo |
| Mod Menu | Lista de mods y tienda dentro del juego |
| Voice | Voz del personaje |
| First Person | Cuerpo visible en primera persona |
| Camera | Cámaras en tercera persona |
| Cinematics | Cinemáticas cortas en momentos clave |
| Tales | Menú propio, razas y creador de personaje |
| Thoughts | Pensamientos en voz alta del personaje |
| Monitor | Medidor de rendimiento |

El resto de carpetas son mods en desarrollo.

## Compilar

Hace falta Java 21. Desde la carpeta de un mod:

```powershell
.\gradlew.bat build      # crea el mod en build\libs\
.\gradlew.bat runClient  # abre un Minecraft de pruebas
```

Varios mods usan Comfy's Core. Para compilarlos, publica antes Core en tu PC: en `comfys-core`,
`.\gradlew.bat build publishToMavenLocal`.

## Licencia

All Rights Reserved. El código se puede leer, pero no copiar ni redistribuir sin permiso (ver [LICENSE](LICENSE)).
