#version 150

// Comfy's Atmosphere: las AURORAS, como las de verdad: CORTINAS de luz verticales, muy altas y finas, colgadas a lo largo de una linea
// que serpentea por el cielo (hacia el norte). Para cada pixel se miran unas pocas alturas de la cortina (de su base a su cima): en cada
// una se calcula donde cae ese rayo de vista y cuanto le toca de cortina. Asi se ven en perspectiva (mas estrechas a lo lejos, cerca
// del horizonte) y con pliegues.
//  - la BASE es lo mas brillante (verde casi blanco, bien definida) y hacia arriba se desvanece: verde -> cian/violeta -> rosa
//  - ESTRIAS verticales (rayos) que parpadean y se desplazan a lo largo
//  - LATIDOS de brillo que recorren la cortina de lado a lado
// Tipos: 0 cortina tranquila, 1 arco difuso, 2 tormenta (varias cortinas, pliegues rapidos). Pixeles finos, como las estrellas.
// Se suma a la luz (aditivo): nunca tapa. Sin operadores ternarios (Veil los rompe)
uniform vec4 Aurora;     // x: fuerza (0 = nada), y: tipo, z: tiempo en segundos, w: semilla de la noche
uniform vec3 ColorLow;   // el color de la base (verde)
uniform vec3 ColorHigh;  // el de lo alto (violeta, rosa...)

in vec3 direction;

out vec4 fragColor;

float hash1(float n) {
    return fract(sin(n) * 43758.5453);
}

float vnoise1(float x) {
    float i = floor(x);
    float f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(hash1(i), hash1(i + 1.0), f);
}

// Una cortina: su linea (z segun x) serpentea; devuelve la luz que aporta este rayo de vista (rgb)
vec3 curtain(vec3 d, float t, float seed, float zBase, float speed, float width, float rayAmount, float diffuse) {
    vec3 sum = vec3(0.0);
    float baseAlt = 900.0;
    float topAlt = 3600.0;
    for (int k = 0; k < 10; k++) {
        float s = (float(k) + 0.5) / 10.0;
        float alt = mix(baseAlt, topAlt, s);
        float dist = alt / d.y;
        vec2 p = d.xz * dist;
        // La linea de la cortina: serpentea (pliegues) y se mueve despacio
        // Curvas en S grandes, pliegues que se doblan sobre si mismos (el seno dentro del seno) y una ondulacion fina que viaja
        float sx = p.x * 0.00035 + seed * 6.0;
        float wave = 2600.0 * sin(sx + t * 0.04 * speed + 1.2 * sin(sx * 2.3 - t * 0.07 * speed))
                + 700.0 * sin(p.x * 0.0017 - t * 0.12 * speed + seed * 3.0) + 60.0 * sin(p.x * 0.02 + t * 1.4 * speed);
        // La altura de la cortina cambia a lo largo de la cinta
        float localTop = 0.45 + 0.55 * vnoise1(p.x * 0.0004 + seed * 20.0 + t * 0.02);
        float v = s / localTop;
        // (arco: la linea se curva)
        wave += diffuse * p.x * p.x * 0.00006;
        float off = (p.y - (zBase + wave)) / width;
        float band = exp(-off * off);
        // Estrias verticales: dependen de la posicion a lo largo (p.x), no de la altura, asi son rayos verticales
        float along = p.x * 0.02 + seed * 50.0;
        float rays = vnoise1(along + t * 0.6 * speed) * 0.6 + vnoise1(along * 2.7 - t * 1.1 * speed) * 0.4;
        rays = mix(1.0, pow(rays, 2.2) * 2.2, rayAmount);
        // Latido de brillo que recorre la cortina
        float pulse = 0.65 + 0.35 * sin(p.x * 0.0025 - t * 0.9 * speed + seed * 9.0);
        // Perfil vertical: base brillante y definida, se apaga hacia arriba
        float profile = exp(-v * 3.2) + 0.25 * exp(-v * 0.9) * diffuse;
        profile *= smoothstep(0.0, 0.06, v) * (1.0 - smoothstep(0.85, 1.0, v));
        vec3 col = mix(ColorLow * 1.25 + vec3(0.25, 0.3, 0.25) * exp(-v * 18.0), ColorHigh, smoothstep(0.08, 0.8, v));
        // A lo lejos se va apagando
        float far = exp(-dist / 26000.0);
        sum += col * band * rays * pulse * profile * far;
    }
    return sum / 10.0;
}

void main() {
    // Pixeles finos (en angulo): cuadraditos pequenos como los de las estrellas
    vec3 d = normalize(floor(normalize(direction) * 260.0 + 0.5) / 260.0);
    if (Aurora.x <= 0.001 || d.y <= 0.012) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    float t = Aurora.z;
    float seed = Aurora.w;
    // (gira la escena segun la noche: cada noche la cortina cae en otro sitio del norte)
    float ang = (seed - 0.5) * 1.2;
    d = vec3(cos(ang) * d.x - sin(ang) * d.z, d.y, sin(ang) * d.x + cos(ang) * d.z);
    float w0 = 1.0 - step(0.5, Aurora.y);
    float w1 = step(0.5, Aurora.y) * (1.0 - step(1.5, Aurora.y));
    float w2 = step(1.5, Aurora.y);
    vec3 c = vec3(0.0);
    // 0: cortina tranquila (norte, z negativo)
    c += w0 * curtain(d, t, seed, -1800.0, 1.0, 230.0, 0.85, 0.0);
    c += w0 * 0.5 * curtain(d, t, seed + 0.37, -6500.0, 0.8, 320.0, 0.6, 0.0);
    // 1: arco difuso, ancho y suave
    c += w1 * curtain(d, t, seed, -2600.0, 0.6, 700.0, 0.25, 1.0);
    // 2: tormenta: varias cortinas, rapidas
    c += w2 * curtain(d, t, seed, -2400.0, 2.4, 200.0, 1.0, 0.0);
    c += w2 * 0.8 * curtain(d, t, seed + 0.21, -3600.0, 2.0, 240.0, 1.0, 0.0);
    c += w2 * 0.6 * curtain(d, t, seed + 0.63, -900.0, 2.8, 180.0, 1.0, 0.0);
    c *= Aurora.x * 1.6;
    fragColor = vec4(c, 1.0);
}
