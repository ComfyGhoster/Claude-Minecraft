// Comfy's Atmosphere: lo comun del suavizado de bordes (FXAA y SMAA): cuanto brilla un color, que bordes son GEOMETRICOS segun la
// profundidad (asi el pixel art de las texturas no se emborrona) y el enfoque suave. Se mete con
// #moj_import <comfysatmosphere:atmosphere_edges.glsl>.
// Reglas: ASCII puro, sin el operador ternario (Veil lo rompe), sin samplers como parametros y sin llamar "noise2" a nada.

// Lo claro que se ve un color (pesos de la luz percibida)
float caLuma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

// 1 / distancia de un valor del bufer de profundidad (0 a 1), con planes = (cerca, lejos). En una superficie plana cambia de forma
// LINEAL por la pantalla: por eso sirve para reconocer planos
float caInverseDistance(float bufferDepth, vec2 planes) {
    float z = bufferDepth * 2.0 - 1.0;
    return ((planes.y + planes.x) - z * (planes.y - planes.x)) / (2.0 * planes.x * planes.y);
}

// Lo "geometrico" que es el borde entre los pixeles a y b (en una linea: a2, a, b, b2, en 1 / distancia). Si los dos lados son el mismo
// plano, a2 y a predicen b (y b2 y b predicen a): 0. Una silueta o una arista rompen esa prediccion: cerca de 1
float caGeometricEdge(float a2, float a, float b, float b2) {
    float jumpSize = abs(a - b);
    float fromA = abs(b - (2.0 * a - a2));
    float fromB = abs(a - (2.0 * b - b2));
    float slope = max(abs(a - a2), abs(b - b2));
    float scale = jumpSize + 0.5 * (abs(a - a2) + abs(b - b2)) + 0.003 * max(a, b);
    float g = min(fromA, fromB) / scale;
    // Un SALTO de profundidad (silueta) solo cuenta si lo de detras esta bastante mas lejos (mas de ~10-20 %). Los huecos de las hojas
    // dejan ver otras hojas a un bloque: de lejos son el dibujo de la textura, no una silueta, y no se suavizan
    if (jumpSize > 3.0 * slope + 0.003 * max(a, b)) {
        g *= smoothstep(0.1, 0.2, jumpSize / max(a, b));
    }
    return g;
}

// Enfoque suave adaptativo: realza la diferencia con los vecinos (n, s, e, w), menos donde ya hay mucho contraste, y sin pasarse del
// mas claro ni del mas oscuro de alrededor (sin halos)
vec3 caSharpen(vec3 c, vec3 n, vec3 s, vec3 e, vec3 w, float amount) {
    vec3 lo = min(c, min(min(n, s), min(e, w)));
    vec3 hi = max(c, max(max(n, s), max(e, w)));
    float contrast = caLuma(hi) - caLuma(lo);
    float adapt = 1.0 - smoothstep(0.04, 0.45, contrast);
    vec3 detail = c - 0.25 * (n + s + e + w);
    return clamp(c + detail * (amount * 1.6 * adapt), lo, hi);
}
