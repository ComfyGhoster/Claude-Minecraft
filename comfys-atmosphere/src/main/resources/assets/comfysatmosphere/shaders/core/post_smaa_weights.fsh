#version 150

// Comfy's Atmosphere: SUAVIZADO DE BORDES, modo SMAA, pasada 2 de 3: los PESOS. Codigo propio a partir de la idea publica de
// SMAA/MLAA (Jimenez et al., Reshetov), simplificado y SIN las texturas precalculadas de SMAA: el area se calcula aqui mismo.
// Para un pixel con borde arriba (una linea horizontal entre el y el de arriba) se mide cuanto sigue esa linea a la izquierda y a
// la derecha, y si en cada extremo el contorno gira hacia arriba o hacia abajo (formas de L, Z o U). Con eso se reconstruye la
// silueta de verdad como una recta que pasa por el centro de cada escalon, y el area que esa recta corta de cada pixel es lo que le
// toca del color del otro lado. Lo mismo para el borde de la izquierda (linea vertical).
// Salida: x = cuanto toma este pixel del de arriba, y = cuanto toma el de arriba de este, z = cuanto toma este del de la izquierda,
// w = cuanto toma el de la izquierda de este.
// Reglas: sin el operador ternario (Veil lo rompe) y sin samplers como parametros de funciones.

uniform sampler2D Sampler0; // los bordes (r: izquierda, g: arriba)

in vec2 texCoord;

out vec4 fragColor;

// Hasta cuantos pixeles se busca el final de un borde a cada lado
const int SEARCH = 20;

ivec2 imageSize;

vec2 edgesAt(ivec2 q) {
    return texelFetch(Sampler0, clamp(q, ivec2(0), imageSize - 1), 0).rg;
}

// La altura de la silueta reconstruida en x (a lo largo del borde). El borde va de s0 a s1; en sus extremos la silueta esta a la
// altura hL y hR (+-0,5 si gira, 0 si no) y en el centro del borde a 0: cada mitad es una recta
float heightAt(float x, float s0, float s1, float hL, float hR) {
    float mid = 0.5 * (s0 + s1);
    if (x < mid) {
        return hL * (mid - x) / max(mid - s0, 0.001);
    }
    return hR * (x - mid) / max(s1 - mid, 0.001);
}

// El area (de 0 a 1) del pixel [0, 1] que queda por encima (x) y por debajo (y) de la linea del borde, entre ella y la silueta
vec2 areaOf(float s0, float s1, float hL, float hR) {
    vec2 area = vec2(0.0);
    for (int i = 0; i < 4; i++) {
        float h = heightAt(0.125 + 0.25 * float(i), s0, s1, hL, hR);
        area += vec2(max(h, 0.0), max(-h, 0.0));
    }
    return area * 0.25;
}

void main() {
    imageSize = textureSize(Sampler0, 0);
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec2 e = edgesAt(p);
    vec4 weights = vec4(0.0);
    // Borde arriba: linea horizontal entre la fila de p y la de arriba
    if (e.y > 0.5) {
        int left = 0;
        for (int i = 1; i <= SEARCH; i++) {
            if (edgesAt(p + ivec2(-i, 0)).g < 0.5) {
                break;
            }
            left = i;
        }
        int right = 0;
        for (int i = 1; i <= SEARCH; i++) {
            if (edgesAt(p + ivec2(i, 0)).g < 0.5) {
                break;
            }
            right = i;
        }
        // Los giros en los extremos: un borde vertical en la fila de arriba (+0,5: el color de abajo sube) o en la de abajo (-0,5)
        float hL = 0.0;
        float hR = 0.0;
        if (left < SEARCH) {
            ivec2 end = p + ivec2(-left, 0);
            hL = 0.5 * (edgesAt(end + ivec2(0, 1)).r - edgesAt(end).r);
        }
        if (right < SEARCH) {
            ivec2 end = p + ivec2(right + 1, 0);
            hR = 0.5 * (edgesAt(end + ivec2(0, 1)).r - edgesAt(end).r);
        }
        vec2 area = areaOf(-float(left), float(right) + 1.0, hL, hR);
        // Por encima de la linea: el de arriba toma de este; por debajo: este toma del de arriba
        weights.x = area.y;
        weights.y = area.x;
    }
    // Borde a la izquierda: linea vertical entre la columna de p y la de la izquierda
    if (e.x > 0.5) {
        int down = 0;
        for (int i = 1; i <= SEARCH; i++) {
            if (edgesAt(p + ivec2(0, -i)).r < 0.5) {
                break;
            }
            down = i;
        }
        int up = 0;
        for (int i = 1; i <= SEARCH; i++) {
            if (edgesAt(p + ivec2(0, i)).r < 0.5) {
                break;
            }
            up = i;
        }
        // Los giros: un borde horizontal en la columna de la izquierda (+0,5: el color de este lado entra en ella) o en esta (-0,5)
        float hB = 0.0;
        float hT = 0.0;
        if (down < SEARCH) {
            ivec2 end = p + ivec2(0, -down - 1);
            hB = 0.5 * (edgesAt(end + ivec2(-1, 0)).g - edgesAt(end).g);
        }
        if (up < SEARCH) {
            ivec2 end = p + ivec2(0, up);
            hT = 0.5 * (edgesAt(end + ivec2(-1, 0)).g - edgesAt(end).g);
        }
        vec2 area = areaOf(-float(down), float(up) + 1.0, hB, hT);
        weights.z = area.y;
        weights.w = area.x;
    }
    fragColor = weights;
}
