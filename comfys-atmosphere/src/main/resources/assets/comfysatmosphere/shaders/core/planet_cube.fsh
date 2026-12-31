#version 150

// Comfy's Atmosphere: la superficie de un planeta-CUBO, pixelada como un bloque de Minecraft. La textura sale de la direccion del punto
// desde el centro (asi los dibujos siguen de una cara a otra): 0 gigante gaseoso con bandas, 1 rocoso con crateres, 2 helado con
// casquetes, 3 con continentes y oceanos. Cada cara tiene su luz segun mire al sol (cara iluminada / cara en sombra), con un poco de
// luz de fondo y un borde de atmosfera en las aristas. Sin operadores ternarios (Veil los rompe)
uniform vec4 Planet;     // x: tipo, y: semilla, z: pixeles por cara (la mitad), w: opacidad
uniform vec3 ColorA;
uniform vec3 ColorB;
uniform vec3 Atmo;
uniform vec4 Light;      // xyz: hacia el sol (en el cielo que gira), w: luz de fondo

in vec3 local;
in vec3 normal;
in float height;

out vec4 fragColor;

float vhash3(vec3 p) {
    return fract(sin(dot(p, vec3(127.1, 311.7, 74.7))) * 43758.5453);
}

float vnoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(vhash3(i), vhash3(i + vec3(1.0, 0.0, 0.0)), f.x);
    float b = mix(vhash3(i + vec3(0.0, 1.0, 0.0)), vhash3(i + vec3(1.0, 1.0, 0.0)), f.x);
    float c = mix(vhash3(i + vec3(0.0, 0.0, 1.0)), vhash3(i + vec3(1.0, 0.0, 1.0)), f.x);
    float d = mix(vhash3(i + vec3(0.0, 1.0, 1.0)), vhash3(i + vec3(1.0, 1.0, 1.0)), f.x);
    return mix(mix(a, b, f.y), mix(c, d, f.y), f.z);
}

void main() {
    float seed = Planet.y;
    // Pixelado: la posicion en la cara, en cuadraditos
    vec3 q = (floor(local * Planet.z) + 0.5) / Planet.z;
    vec3 s = normalize(q);
    vec3 o = vec3(seed * 3.1, seed * 1.7, seed * 2.3);
    // 0: gaseoso, bandas
    float bands = 0.5 + 0.5 * sin(s.y * 13.0 + 1.6 * vnoise3(s * 2.5 + o) + seed * 5.0);
    vec3 gas = mix(ColorA, ColorB, bands);
    gas = mix(gas, ColorA * 1.25, step(0.93, vnoise3(s * 6.0 + o)) * 0.6);
    // 1: rocoso, manchas y crateres
    float rock = vnoise3(s * 3.0 + o) * 0.6 + vnoise3(s * 7.0 - o) * 0.4;
    vec3 cell = floor(s * 3.2 + o);
    vec3 inCell = fract(s * 3.2 + o) - 0.5;
    float cr = length(inCell) / (0.18 + 0.2 * vhash3(cell + 7.0));
    float crater = step(0.5, vhash3(cell)) * (step(cr, 1.0) * 0.3 - step(abs(cr - 1.0), 0.2) * 0.22);
    vec3 rocky = mix(ColorA, ColorB, rock) * (1.0 - crater);
    // 2: helado, casquetes
    vec3 ice = mix(ColorA, ColorB, vnoise3(s * 2.5 + o));
    ice = mix(ice, vec3(0.94, 0.97, 1.0), step(0.7, abs(s.y)));
    // 3: continentes (ColorA tierra, ColorB oceano), hielo en los polos
    float land = vnoise3(s * 2.2 + o) * 0.65 + vnoise3(s * 5.0 + o) * 0.35;
    vec3 world = mix(ColorB, ColorA * (0.8 + 0.4 * vnoise3(s * 9.0 + o)), step(0.52, land));
    world = mix(world, vec3(0.95, 0.97, 1.0), step(0.82, abs(s.y)));

    float w0 = 1.0 - step(0.5, Planet.x);
    float w1 = step(0.5, Planet.x) * (1.0 - step(1.5, Planet.x));
    float w2 = step(1.5, Planet.x) * (1.0 - step(2.5, Planet.x));
    // 4: la LUNA: gris claro, mares oscuros grandes y crateres
    float maria = step(0.56, vnoise3(s * 1.7 + o)) * (0.7 + 0.3 * vnoise3(s * 6.0 + o));
    vec3 moon = mix(ColorA * (0.9 + 0.1 * vnoise3(s * 8.0 - o)), ColorB, maria) * (1.0 - crater * 1.2);
    float w3 = step(2.5, Planet.x) * (1.0 - step(3.5, Planet.x));
    float w4 = step(3.5, Planet.x);
    vec3 surf = gas * w0 + rocky * w1 + ice * w2 + world * w3 + moon * w4;

    // Luz por cara: plana en cada cara (se ve el cubo), con su lado al sol y su lado en sombra
    vec3 n = normalize(normal);
    float lit = max(dot(n, normalize(Light.xyz)), 0.0);
    float shade = Light.w + (1.0 - Light.w) * lit;
    // Borde de atmosfera: las aristas del cubo brillan un poco
    vec3 a = abs(local);
    float edge = max(max(min(a.x, a.y), min(a.y, a.z)), min(a.x, a.z));
    float rim = smoothstep(0.82, 1.0, edge) * (0.35 + 0.65 * lit);
    vec3 color = surf * shade + Atmo * rim * 0.5;
    float horizon = smoothstep(-0.05, 0.12, height);
    fragColor = vec4(color, Planet.w * horizon);
}
