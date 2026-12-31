# Mi guía de GitHub

## Las cuatro palabras

- **Repositorio**: la carpeta del proyecto con todo su historial.
- **Commit**: una foto guardada de los cambios, con un mensaje. Vive en tu PC.
- **Push**: subir tus commits a GitHub.
- **Pull**: bajar a tu PC lo que haya nuevo en GitHub.

## Lección 1: la rutina de cada día (en VS Code)

1. Trabaja en un mod y **comprueba que funciona en el juego**.
2. Abre **Control de código fuente** (Ctrl+Shift+G). Verás los archivos cambiados:
   **M** = modificado, **U** = nuevo, **D** = borrado.
3. Haz clic en un archivo para ver qué cambió: rojo es lo de antes, verde lo nuevo.
4. Pulsa el **+** de los archivos que van juntos (eso es "preparar").
5. Escribe el mensaje y pulsa **Commit**.
6. Pulsa **Sincronizar cambios** (hace pull y push).

Lo mismo en la terminal:

```powershell
git status                          # qué ha cambiado
git add comfys-combat               # preparar un mod
git commit -m "fix(combat): el golpe aéreo ya suena"
git push                            # subirlo a GitHub
```

## Lección 2: buenos mensajes

`tipo(mod): qué cambia`

- `feat(melodies): tema nuevo para el desierto` → algo nuevo
- `fix(hud): el mapa ya no tapa la vida` → un arreglo
- `chore: ...` → mantenimiento

Un commit por mod y por tema. Así, si algo se rompe, encuentras rápido cuándo pasó.

## Lección 3: mirar atrás

- `git log --oneline -10`: los últimos 10 commits.
- En GitHub, abre un archivo y pulsa **History** para ver sus versiones.

## Lección 4: marcar una versión publicada

Cuando subas un mod a CurseForge, márcalo con una **etiqueta** (*tag*):

```powershell
git tag combat-0.1.0
git push origin combat-0.1.0
```

Así siempre podrás volver al código exacto que descargó la gente.

## Reglas

- El repositorio es **público**: nunca subas claves ni tokens.
- No hagas commit de algo que no compila.
- Evita `git reset --hard` y `git push --force`: pueden borrar trabajo. Si dudas, pregunta antes.
