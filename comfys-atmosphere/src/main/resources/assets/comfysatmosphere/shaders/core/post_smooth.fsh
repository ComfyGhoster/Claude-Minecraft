#version 150

// Comfy's Atmosphere: ALISAR un efecto calculado a menor resolucion (oclusion, luz en el aire, rayos de sol). Esos efectos usan en cada
// pixel un desplazamiento distinto que se repite en cuadros de 4x4 (caOrder4): la media de un cuadro de 4x4 los contiene TODOS una vez, asi
// que el dibujo desaparece del todo. Con Smooth.y = 1 solo se mezclan los puntos de la misma superficie (los bordes no se manchan).
// Sin ternarios ni texturas como parametro (algunos mods reescriben los shaders y lo rompen)
uniform sampler2D Sampler0;   // el efecto, a menor resolucion
uniform sampler2D Sampler1;   // la profundidad de la escena, a resolucion completa
uniform vec4 Smooth;          // x: pixeles de la pantalla por cada pixel de aqui (2 o 4), y: 1 = respetar los bordes
uniform vec4 Proj;            // x: 1/P00, y: 1/P11, z: P22, w: P32

in vec2 texCoord;

out vec4 fragColor;

ivec2 fullSize;

// 1 / distancia: en una superficie plana cambia en linea recta por la pantalla (asi se sabe que puntos son de la misma superficie)
float inverseAt(ivec2 q) {
    float d = texelFetch(Sampler1, clamp(q * int(Smooth.x), ivec2(0), fullSize - 1), 0).r;
    return (d * 2.0 - 1.0 + Proj.z) / Proj.w;
}

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    ivec2 last = textureSize(Sampler0, 0) - 1;
    fullSize = textureSize(Sampler1, 0);
    vec4 sum = vec4(0.0);
    float weights = 0.0;
    float here = 0.0;
    vec2 slope = vec2(0.0);
    float margin = 1.0e6;
    if (Smooth.y > 0.5) {
        here = inverseAt(p);
        float r = inverseAt(p + ivec2(1, 0)) - here;
        float l = here - inverseAt(p - ivec2(1, 0));
        float u = inverseAt(p + ivec2(0, 1)) - here;
        float d = here - inverseAt(p - ivec2(0, 1));
        slope = vec2(mix(l, r, step(abs(r), abs(l))), mix(d, u, step(abs(u), abs(d))));
        margin = here * 0.05 + 0.0006;
    }
    for (int y = -1; y <= 2; y++) {
        for (int x = -1; x <= 2; x++) {
            ivec2 q = clamp(p + ivec2(x, y), ivec2(0), last);
            float w = 1.0;
            if (Smooth.y > 0.5) {
                float expected = here + slope.x * float(x) + slope.y * float(y);
                w = 1.0 - smoothstep(margin * 0.5, margin, abs(inverseAt(q) - expected)) + 0.0001;
            }
            sum += texelFetch(Sampler0, q, 0) * w;
            weights += w;
        }
    }
    fragColor = vec4((sum / weights).rgb, 1.0);
}
