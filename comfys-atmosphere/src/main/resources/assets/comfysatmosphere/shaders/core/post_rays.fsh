#version 150

// RAYOS DE SOL: desde cada pixel se camina hacia el sol en la pantalla sumando el cielo que se ve por el camino. Donde algo tapa el
// cielo (arboles, montanas, nubes) no suma: asi salen los rayos que se cuelan entre las hojas
uniform sampler2D Sampler1;   // la profundidad (el cielo esta "en el infinito": 1)
uniform vec2 SunPos;          // donde esta el sol en la pantalla (puede estar fuera)
uniform vec4 Rays;            // x: cuanto se apagan por el camino, y: largo del camino (1 = hasta el sol), z: muestras, w: ancho / alto

#moj_import <comfysatmosphere:atmosphere_common.glsl>

in vec2 texCoord;

out vec4 fragColor;

void main() {
    int samples = int(Rays.z);
    vec2 stepUv = (SunPos - texCoord) * Rays.y / float(samples);
    // Un pequeno desplazamiento distinto en cada pixel, para que no se vean escalones (luego se alisa: post_smooth)
    float jitter = caOrder4(ivec2(gl_FragCoord.xy));
    vec2 uv = texCoord + stepUv * jitter;
    float weight = 1.0;
    float sum = 0.0;
    for (int i = 0; i < samples; i++) {
        uv += stepUv;
        if (uv.x > 0.0 && uv.x < 1.0 && uv.y > 0.0 && uv.y < 1.0 && texture(Sampler1, uv).r >= 0.99999) {
            // La luz sale solo del sol y su halo (no de todo el cielo): donde algo la tapa, quedan los rayos
            vec2 fromSun = (uv - SunPos) * vec2(Rays.w, 1.0);
            float glow = max(0.0, 1.0 - length(fromSun) / 0.42);
            sum += glow * glow * weight;
        }
        weight *= Rays.x;
    }
    fragColor = vec4(vec3(sum / float(samples) * 2.5), 1.0);
}
