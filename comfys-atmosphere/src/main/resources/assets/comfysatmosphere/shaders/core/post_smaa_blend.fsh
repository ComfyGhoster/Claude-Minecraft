#version 150

// Comfy's Atmosphere: SUAVIZADO DE BORDES, modo SMAA, pasada 3 de 3: la MEZCLA. Cada pixel toma de sus vecinos lo que dicen los pesos
// (pasada 2): del de arriba y del de la izquierda, sus propios pesos; del de abajo y del de la derecha, los que guardaron ellos. Como en
// SMAA, solo se mezcla en una direccion (la de mas peso), para no emborronar dos veces. Donde no hay borde, el enfoque suave y
// adaptativo (AaParams.z) para que las texturas sigan nitidas.
// Reglas: sin el operador ternario (Veil lo rompe) y sin samplers como parametros de funciones.

uniform sampler2D Sampler0; // la imagen del mundo
uniform sampler2D Sampler1; // los pesos
uniform sampler2D Sampler2; // los bordes (solo para las pruebas)

// z: fuerza del enfoque (0-1), w: 1 = pintar en rojo donde se suaviza (pruebas)
uniform vec4 AaParams;

uniform vec4 FogRange;          // la niebla: x inicio, y fin, z y w: 1/P00 y 1/P11 (ver caFogClear)
uniform sampler2D Sampler3; // la profundidad (para saber cuanta niebla hay)

#moj_import <comfysatmosphere:atmosphere_common.glsl>
#moj_import <comfysatmosphere:atmosphere_edges.glsl>

in vec2 texCoord;

out vec4 fragColor;

ivec2 imageSize;

vec3 colorAt(ivec2 q) {
    return texelFetch(Sampler0, clamp(q, ivec2(0), imageSize - 1), 0).rgb;
}

vec4 weightsAt(ivec2 q) {
    return texelFetch(Sampler1, clamp(q, ivec2(0), imageSize - 1), 0);
}

void main() {
    imageSize = textureSize(Sampler0, 0);
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec4 own = weightsAt(p);
    float fromUp = own.x;
    float fromLeft = own.z;
    float fromDown = weightsAt(p + ivec2(0, -1)).y;
    float fromRight = weightsAt(p + ivec2(1, 0)).w;
    vec3 c = colorAt(p);
    float horizontalWeight = max(fromLeft, fromRight);
    float verticalWeight = max(fromUp, fromDown);
    float strongest = max(horizontalWeight, verticalWeight);
    vec3 result = c;
    if (AaParams.z > 0.001) {
    // El enfoque tampoco actua en la niebla: realza justo lo de poco contraste y volvia a sacar el grano del fondo (2026-12-29)
        float away = 1.0 / caInverseDistance(texelFetch(Sampler3, p, 0).r, AaParams.xy);
        result = caSharpen(c, colorAt(p + ivec2(0, 1)), colorAt(p + ivec2(0, -1)), colorAt(p + ivec2(1, 0)),
                colorAt(p + ivec2(-1, 0)), AaParams.z * caFogClear(texCoord, away, FogRange));
    }
    if (strongest > 0.002) {
        vec3 smoothed = c;
        if (horizontalWeight > verticalWeight) {
            smoothed = c * (1.0 - fromLeft - fromRight) + colorAt(p + ivec2(-1, 0)) * fromLeft + colorAt(p + ivec2(1, 0)) * fromRight;
        } else {
            smoothed = c * (1.0 - fromUp - fromDown) + colorAt(p + ivec2(0, 1)) * fromUp + colorAt(p + ivec2(0, -1)) * fromDown;
        }
        // (de lo enfocado a lo suavizado, segun cuanto borde hay)
        result = mix(result, smoothed, clamp(strongest * 8.0, 0.0, 1.0));
    }
    if (AaParams.w > 0.5) {
        vec2 e = texelFetch(Sampler2, p, 0).rg;
        result = mix(result * 0.35, vec3(1.0, 0.0, 0.0), clamp(strongest * 4.0, 0.0, 1.0));
        result = mix(result, vec3(0.0, 1.0, 0.0), 0.25 * max(e.x, e.y));
    }
    fragColor = vec4(result, 1.0);
}
