# Guía para generar las voces con ElevenLabs (sin idioma)

Todos los sonidos son **vocalizaciones neutras**: gruñidos, respiraciones y quejidos, sin palabras.
Así no dependen de ningún idioma y la voz suena igual en cualquier traducción del juego.

## 1. Voz base (se hace UNA sola vez)

Si tu plan incluye **Voice Design**, crea la voz con esta descripción y guárdala. Después genera
TODOS los sonidos con esa misma voz para que suenen como la misma persona:

> Adult male, early 30s, medium-low pitch, slightly rough and breathy, athletic adventurer.
> Neutral accent, natural and realistic, no theatrical acting.

Para la voz femenina (más adelante), repite el proceso cambiando solo el inicio:

> Adult female, early 30s, medium pitch, slightly breathy, athletic adventurer.
> Neutral accent, natural and realistic, no theatrical acting.

## 2. Plantilla de prompt (para el generador de efectos de sonido)

Copia esta plantilla y sustituye lo que está entre corchetes:

```
[DESCRIPCIÓN DEL SONIDO]. Adult male, medium-low pitch, rough and breathy, athletic adventurer.
Non-verbal vocalization only, no words, no language. Dry recording, no reverb, no echo,
no background noise, no music. Single isolated sound, [DURACIÓN] seconds.
```

Ajustes recomendados en la herramienta:
- **Duration:** la indicada en la tabla (no la dejes en automático).
- **Prompt influence:** alto, para que obedezca el prompt.
- Genera **varias veces** cada sonido y quédate con las mejores variantes.

## 3. Sonidos a generar

Cantidad = variantes que necesitamos (las dejaremos en orden aleatorio sin repetir).

| Acción | Variantes | Duración | Descripción para la plantilla |
|---|---|---|---|
| Ataque | 5 | 0.4 a 0.8 s | Short sharp effort grunt, like swinging a weapon, sudden exhale "hah", varying intensity |
| Salto | 6 | 0.3 a 0.6 s | Light quick effort grunt, like jumping up, short breathy "hup" without words |
| Salto alto | 4 | 0.5 a 0.9 s | Stronger effort grunt, like a big leap, longer exhale |
| Jadeo corriendo | 5 | 0.8 a 1.5 s | Tired breathing while running, one panting breath in and out, heavy and rhythmic |
| Recuperación al parar | 3 | 1.5 a 2.5 s | Long tired exhale after running, catching breath, relieved sigh, slowing down |
| Daño | 6 | 0.4 a 0.9 s | Short pain grunt, like being hit, sudden "ugh" without words, varying intensity |
| Daño fuerte | 3 | 0.6 a 1.2 s | Strong pained cry, like a serious wound, short groan |
| Caída | 4 | 0.4 a 0.8 s | Impact grunt, like landing hard after a fall, air pushed out of the lungs |
| Muerte | 3 | 1.5 a 3 s | Dying vocalization, final pained groan fading into last breath |
| Ahogo (sin aire) | 3 | 0.6 a 1.2 s | Choking gasp, struggling for air, strained breath underwater feeling |
| Bocanada al salir | 3 | 0.8 a 1.5 s | Big desperate gasp for air after coming up from water |
| Comer / beber | 3 | 0.4 a 0.9 s | Satisfied soft sound, quiet "mmm" of enjoyment while eating |
| Bostezo | 2 | 1.5 a 2.5 s | Natural long yawn, relaxed |
| Frío | 3 | 1 a 2 s | Shivering vocalization, teeth-chattering breathing, cold |

Empieza por las primeras cuatro filas de la parte de arriba si quieres probar sin gastar mucho:
**Ataque, Salto, Daño y Muerte**.

## 4. Si usas el generador de voz (Text to Speech) en vez del de efectos

Escribe solo sonidos, nunca palabras reales. Ejemplos de texto (cambia las letras para variar):

- Esfuerzo: `Hah!` / `Hnh!` / `Hyaa!`
- Dolor: `Ugh!` / `Agh!` / `Hngh...`
- Jadeo: `Haa... haa... haa...`
- Suspiro: `Haaahh...`

Si tu modelo admite etiquetas de emoción entre corchetes (por ejemplo `[gasps]` o `[sighs]`),
pruébalas; no todas funcionan con todos los modelos, así que haz una prueba corta antes.

## 5. Antes de guardar los archivos

- Escucha cada uno con auriculares: descarta los que tengan palabras, música o ruido de fondo.
- Los que se corten de golpe al final no sirven: repite el intento.
- Que todos tengan **la misma voz** (si alguno suena a otra persona, descártalo).
- Guárdalos en **una carpeta por acción**, con el mismo estilo que las que ya hiciste:

```
Voz IA\
  Ataque\
  Salto\
  Salto alto\
  Jadeo\
  Recuperacion\
  Dano\
  Dano fuerte\
  Caida\
  Muerte\
  Ahogo\
  Bocanada\
  Comer\
  Bostezo\
  Frio\
```

Dentro puede haber cualquier nombre y formato (`.mp3`, `.wav`, `.ogg`). Yo me encargo de
convertirlos, recortar silencios, igualar el volumen y conectarlos al mod.

## 6. Licencia

Revisa en las condiciones de tu plan de ElevenLabs si permite **uso comercial** y si exige
**dar crédito**. Si piensas publicar el mod en Modrinth, hazlo antes de generar todo.
