#version 150

// Comfy's Atmosphere: un PLANETA pixelado (cuadraditos, como las estrellas). Tipos: 0 gigante gaseoso con bandas, 1 rocoso con
// crateres, 2 helado con casquetes. Con su lado iluminado segun hacia donde queda el sol, un borde de atmosfera que brilla y, si los
// tiene, anillos inclinados (la mitad de atras queda tapada por el planeta). Sin operadores ternarios (Veil los rompe)
uniform vec4 Planet;     // x: tipo, y: 1 = anillos, z: pixeles por radio, w: opacidad (de dia, menos)
uniform vec3 ColorA;
uniform vec3 ColorB;
uniform vec3 Atmo;
uniform vec4 Light;      // xyz: hacia el sol en el espacio del cuadrado (z = hacia la camara), w: semilla

in vec2 uv;
in float height;
in vec3 wpos;
uniform vec4 Ring;       // anillos 3D: xyz centro del planeta, w: 0 = mitad de detras, 1 = mitad de delante

out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

void main() {
    vec2 q = floor(uv * Planet.z + 0.5) / Planet.z;
    float r = length(q);
    float seed = Light.w;
    vec3 L = normalize(Light.xyz);
    vec3 color = vec3(0.0);
    float alpha = 0.0;

    if (r < 1.0) {
        vec3 n = vec3(q, sqrt(1.0 - r * r));
        float lit = clamp(dot(n, L), 0.0, 1.0);
        // 0: gaseoso, bandas que ondulan
        float bands = sin(q.y * 11.0 + 1.3 * sin(q.x * 2.7 + seed * 3.0) + seed * 7.0) * 0.5 + 0.5;
        bands = mix(bands, noise(q * 5.0 + seed), 0.3);
        vec3 gas = mix(ColorA, ColorB, bands);
        // 1: rocoso, manchas y crateres
        float rock = noise(q * 4.0 + seed * 11.0) * 0.6 + noise(q * 9.0 - seed) * 0.4;
        vec2 cell = floor(q * 3.5 + seed * 2.0);
        vec2 local = fract(q * 3.5 + seed * 2.0) - 0.5;
        float hasCrater = step(0.55, hash(cell));
        float cr = length(local) / (0.2 + 0.2 * hash(cell + 7.0));
        float crater = hasCrater * (step(cr, 1.0) * 0.35 - step(abs(cr - 1.0), 0.18) * 0.25);
        vec3 rocky = mix(ColorA, ColorB, rock) * (1.0 - crater);
        // 2: helado, casquetes blancos en los polos
        vec3 ice = mix(ColorA, ColorB, noise(q * 3.0 + seed * 5.0));
        ice = mix(ice, vec3(0.95, 0.98, 1.0), step(0.72, abs(n.y)));
        float w0 = 1.0 - step(0.5, Planet.x);
        float w1 = step(0.5, Planet.x) * (1.0 - step(1.5, Planet.x));
        float w2 = step(1.5, Planet.x);
        vec3 surf = gas * w0 + rocky * w1 + ice * w2;
        // Luz: el lado del sol, el terminador suave y un poco de luz de fondo (para que de noche se adivine entero)
        float shade = 0.12 + 1.05 * smoothstep(-0.05, 0.35, dot(n, L)) * (0.55 + 0.45 * lit);
        // Borde de atmosfera por dentro (mas claro en el lado del sol)
        float fres = pow(1.0 - n.z, 3.0);
        color = surf * shade + Atmo * fres * (0.25 + 0.75 * lit);
        alpha = 1.0;
    } else {
        // Halo de atmosfera por fuera del disco
        vec2 dir = q / max(r, 0.001);
        float side = clamp(dot(vec3(dir, 0.0), L) * 0.5 + 0.55, 0.0, 1.0);
        float halo = exp(-(r - 1.0) * 16.0) * side;
        color = Atmo * 1.2;
        alpha = halo * 0.85;
    }

    if (Planet.y > 0.5) {
        // Anillos inclinados: elipse alrededor del planeta. Por detras (arriba del centro) los tapa el planeta
        vec2 rq = vec2(q.x * 0.95 + q.y * 0.3, (q.y - q.x * 0.3) / 0.26);
        float rr = length(rq);
        float ring = step(1.3, rr) * step(rr, 2.1) * (0.55 + 0.45 * sin(rr * 34.0 + seed));
        ring *= 1.0 - step(1.62, rr) * step(rr, 1.7);
        float behind = step(r, 1.0) * step(0.0, rq.y);
        ring *= 1.0 - behind;
        vec3 ringColor = mix(ColorA, vec3(0.9, 0.85, 0.75), 0.5) * (0.35 + 0.65 * clamp(L.z * 0.5 + 0.6, 0.0, 1.0));
        float ra = ring * 0.85;
        color = mix(color, ringColor, ra);
        alpha = max(alpha, ra);
    }

    // Tipo 3: COMETA (cabeza brillante y cola larga hacia +x en el cuadrado, que se va apagando)
    if (Planet.x > 2.5 && Planet.x < 3.5) {
        float head = exp(-dot(q, q) * 30.0);
        float tail = step(0.0, q.x) * exp(-abs(q.y) * (14.0 + q.x * 2.0)) * exp(-q.x * 0.35);
        color = mix(Atmo, vec3(1.0), head);
        alpha = clamp(head * 1.4 + tail * 0.9, 0.0, 1.0);
    }

    // Tipo 4: HALO redondo y suave (la luna de sangre)
    if (Planet.x > 3.5 && Planet.x < 4.5) {
        float hr = length(uv);
        color = Atmo;
        alpha = exp(-hr * hr * 3.0) * (1.0 - smoothstep(0.75, 1.0, hr));
    }
    // Tipo 6: ANILLO plano inclinado alrededor de un planeta-cubo (de pixeles). Se dibuja en dos veces: la mitad de detras antes del
    // cubo y la de delante despues, asi el cubo tapa lo de detras y lo de delante lo tapa a el
    if (Planet.x > 5.5) {
        vec2 rq = floor(uv * Planet.z + 0.5) / Planet.z;
        float rr = length(rq);
        float band = step(1.45, rr) * step(rr, 2.2) * (0.6 + 0.4 * sin(rr * 30.0 + Light.w));
        band *= 1.0 - step(1.75, rr) * step(rr, 1.83);
        float nearer = step(0.0, dot(wpos - Ring.xyz, -Ring.xyz));
        float keep = mix(1.0 - nearer, nearer, Ring.w);
        float hz6 = smoothstep(-0.05, 0.12, height);
        vec3 rc = mix(ColorA, vec3(0.9, 0.86, 0.78), 0.4) * (0.45 + 0.55 * clamp(Light.z, 0.0, 1.0));
        fragColor = vec4(rc, band * keep * Planet.w * hz6);
        return;
    }
    // Tipo 5: TINTE que multiplica lo que hay debajo (la luna roja); por fuera del centro no cambia nada
    if (Planet.x > 4.5) {
        float tr = length(uv);
        float hz = smoothstep(-0.05, 0.12, height);
        fragColor = vec4(mix(vec3(1.0), Atmo, Planet.w * (1.0 - smoothstep(0.35, 0.8, tr)) * hz), 1.0);
        return;
    }

    float horizon = smoothstep(-0.05, 0.12, height);
    fragColor = vec4(color, alpha * Planet.w * horizon);
}
