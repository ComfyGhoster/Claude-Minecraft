# Comfy's Core

## Para el formulario de CurseForge

| Campo | Qué poner |
|---|---|
| Name | Comfy's Core |
| Summary | Shared library that lets the Comfy's mods bend elbows and knees and share first-person arms. |
| Avatar | `publicacion/iconos/comfys-core.png` |
| Main category | API and Library |
| Additional categories | (ninguna) |
| License | All Rights Reserved |
| Archivo | `comfys-core/build/libs/comfyscore-1.0.2.jar` |
| Release type | Beta |
| Game version | 1.21.1, NeoForge, Java 21 |
| Environment | Client and Server |

**Relations (dependencias)**

| Mod | Tipo |
|---|---|
| playerAnimator | Required Dependency |

## Descripción (copiar desde aquí)

**Comfy's Core** is the shared library used by Comfy's Combat, Comfy's Movements, Comfy's Animations and Comfy's Scary Monsters. It adds no content by itself: install it only because another mod asks for it.

### What it does
- Bent elbows and knees for player animations, with a cheaper path for far away players and an option to turn the bends off.
- First-person arms during the moves and attacks of the other Comfy's mods.
- Compatibility with Entity Model Features / Fresh Animations.
- With Sodium installed, it turns off Sodium's fast path for entity models, because that path hides the bends.

### Requirements
- NeoForge 21.1 or newer for 1.21.1.
- playerAnimator (on the client).

### Credits
Includes **bendy-lib** by KosmX (MIT License). The license text is inside the file.

---

## Español

**Comfy's Core** es la librería que comparten Comfy's Combat, Comfy's Movements, Comfy's Animations y Comfy's Scary Monsters. Por sí sola no añade nada: instálala solo si otro mod la pide.

- Codos y rodillas que se doblan en las animaciones, con opción para apagarlo.
- Brazos en primera persona durante los movimientos y ataques.
- Compatible con Entity Model Features / Fresh Animations.
- Necesita playerAnimator en el cliente. Incluye **bendy-lib**, de KosmX (licencia MIT).
