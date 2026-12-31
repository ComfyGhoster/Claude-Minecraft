#version 150

// Comfy's Atmosphere: el fondo del cielo nocturno (la Via Lactea y las nebulosas), leido de la imagen calculada al entrar al mundo. La
// imagen es como un mapamundi del cielo: el "polo" esta en el eje X (el eje sobre el que gira el cielo). Se suma a la luz del cielo.
// Sin operadores ternarios (Veil, de Sable, los rompe)
uniform sampler2D Sampler0;
uniform vec3 Up;        // hacia donde queda "arriba" en las coordenadas del cielo (cambia con la hora)
uniform vec4 Sky;       // x: cuanto se ve (0 de dia), y: brillo (opciones), z: luna (menos con luna llena), w: tiempo en segundos
uniform vec3 StarTint;  // tinte (rojizo en luna de sangre)

in vec3 direction;

out vec4 fragColor;

const float PI = 3.14159265;

float nhash(vec3 p) {
    return fract(sin(dot(p, vec3(127.1, 311.7, 74.7))) * 43758.5453);
}

float nnoise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(nhash(i), nhash(i + vec3(1.0, 0.0, 0.0)), f.x);
    float b = mix(nhash(i + vec3(0.0, 1.0, 0.0)), nhash(i + vec3(1.0, 1.0, 0.0)), f.x);
    float c = mix(nhash(i + vec3(0.0, 0.0, 1.0)), nhash(i + vec3(1.0, 0.0, 1.0)), f.x);
    float e = mix(nhash(i + vec3(0.0, 1.0, 1.0)), nhash(i + vec3(1.0, 1.0, 1.0)), f.x);
    return mix(mix(a, b, f.y), mix(c, e, f.y), f.z);
}

void main() {
    // (pixelado fino, como las estrellas)
    vec3 d = normalize(floor(normalize(direction) * 260.0 + 0.5) / 260.0);
    // NEBULOSAS QUE SE MUEVEN COMO OLAS: la imagen se lee con un desplazamiento que fluye con el tiempo (ruido deformado: el ruido
    // mueve al propio ruido), asi los filamentos ondulan y se arremolinan despacio; y una onda de brillo las recorre (respiran)
    float t = Sky.w;
    vec3 q = d * 3.0;
    vec3 warp = vec3(nnoise(q + vec3(t * 0.03, 0.0, 0.0)), nnoise(q + vec3(5.2, t * 0.025, 1.3)), nnoise(q + vec3(2.1, 7.7, t * 0.035)));
    vec3 flow = vec3(nnoise(q * 2.0 + warp * 2.5 + t * 0.02), nnoise(q * 2.0 + warp * 2.5 - t * 0.017 + 4.0), 0.0) - 0.5;
    vec3 dw = normalize(d + vec3(flow.x, flow.y, flow.x - flow.y) * 0.035);
    vec2 uv = vec2(atan(dw.z, dw.y) / (2.0 * PI) + 0.5, acos(clamp(dw.x, -1.0, 1.0)) / PI);
    vec3 tex = textureLod(Sampler0, uv, 0.0).rgb;
    float breathe = 0.82 + 0.18 * sin(dot(d, vec3(4.0, 6.0, 3.0)) * 2.0 - t * 0.35 + warp.x * 4.0);
    tex *= breathe;
    // (la imagen guarda la raiz del brillo, para que los tonos oscuros tengan mas precision)
    vec3 c = tex * tex * 2.0;
    // Por debajo del horizonte nada; cerca de el, mas tenue y algo calido (la luz atraviesa mas aire)
    float h = dot(d, Up);
    c *= smoothstep(-0.04, 0.22, h);
    c *= mix(vec3(1.0, 0.78, 0.6), vec3(1.0), smoothstep(0.0, 0.4, h));
    c *= Sky.x * Sky.y * Sky.z * StarTint;
    // Un poco de ruido, para que los degradados tan oscuros no hagan escalones
    float n = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
    c += (n - 0.5) / 255.0 * step(0.002, c.r + c.g + c.b);
    fragColor = vec4(max(c, vec3(0.0)), 1.0);
}
