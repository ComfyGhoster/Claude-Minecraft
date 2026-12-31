#version 150

// Comfy's Atmosphere: la LUZ VOLUMETRICA (rayos de luz en el aire). Para cada pixel se recorre el rayo que va de la camara a lo que se
// ve, a pasos, y en cada paso se mira en el MAPA DE SOMBRAS si ese punto del aire recibe sol. La suma es cuanta luz hay en el aire en
// esa direccion: entre los arboles, los huecos con sol forman haces y los de sombra quedan oscuros. Se dibuja a resolucion reducida.
// Sin ternarios ni texturas como parametro (algunos mods reescriben los shaders y lo rompen)
uniform sampler2D Sampler0;         // la profundidad de la escena
uniform sampler2DShadow Sampler1;   // el mapa de sombras del terreno
uniform vec4 Proj;                  // x: 1/P00, y: 1/P11, z: P22, w: P32 (de la matriz de proyeccion)
uniform mat4 InvView;               // de "vista de la camara" a "mundo respecto a la camara" (solo el giro)
uniform mat4 ShadowMatrix;          // de "posicion respecto al centro de las sombras" al mapa
uniform vec3 ShadowOffset;          // la camara menos el centro de las sombras
uniform vec3 LightDir;              // hacia el sol (o la luna)
uniform float Pixels;               // pixeles de la pantalla por cada pixel de aqui
uniform vec4 Vol;                   // x: pasos, y: distancia maxima (bloques), z: margen de profundidad, w: radio del mapa de sombras

#moj_import <comfysatmosphere:atmosphere_common.glsl>

in vec2 texCoord;

out vec4 fragColor;

void main() {
    // (cada pixel de aqui lee siempre el mismo pixel de la pantalla, en su centro: ver las rayas de televisor en post_depth_ao)
    ivec2 full = ivec2(gl_FragCoord.xy) * int(Pixels);
    vec2 at = (vec2(full) + 0.5) / vec2(textureSize(Sampler0, 0));
    float raw = texelFetch(Sampler0, full, 0).r;
    float dist = caLinearDepth(raw, Proj);
    // El cielo cuenta como "muy lejos": el rayo llega hasta la distancia maxima
    dist = mix(dist, Vol.y, step(0.99999, raw));
    dist = min(dist, Vol.y);
    // La direccion del rayo, primero vista desde la camara y luego en el mundo
    vec3 viewDir = vec3((at * 2.0 - 1.0) * Proj.xy, -1.0);
    vec3 worldDir = normalize((InvView * vec4(viewDir, 0.0)).xyz);
    // (la distancia de la profundidad es a lo largo del eje de la camara: se pasa a distancia a lo largo del rayo)
    float len = dist * length(viewDir);
    len = min(len, Vol.y);

    int steps = int(Vol.x);
    float stepLen = len / Vol.x;
    float jitter = caOrder4(ivec2(gl_FragCoord.xy));
    float lit = 0.0;
    for (int i = 0; i < 32; i++) {
        if (i >= steps) {
            break;
        }
        float t = (float(i) + jitter) * stepLen;
        vec3 p = worldDir * t + ShadowOffset;
        vec3 uvz = (ShadowMatrix * vec4(p, 1.0)).xyz * 0.5 + 0.5;
        // Fuera del mapa de sombras no se sabe: se cuenta como medio iluminado y se desvanece hacia el borde
        float inside = step(0.0, uvz.x) * step(uvz.x, 1.0) * step(0.0, uvz.y) * step(uvz.y, 1.0) * step(uvz.z, 1.0);
        float s = texture(Sampler1, vec3(clamp(uvz.xy, 0.0, 1.0), uvz.z - Vol.z));
        float horizontal = length(p.xz - ShadowOffset.xz);
        float edge = smoothstep(Vol.w * 0.7, Vol.w, horizontal);
        lit += mix(mix(0.5, s, inside), 0.5, edge);
    }
    // Cuanto aire iluminado hay (la fraccion de pasos al sol, por lo largo del rayo)
    float amount = lit / Vol.x * (len / Vol.y);
    // La luz se dispersa sobre todo hacia delante: mirando hacia el sol, los haces brillan mucho mas
    float toSun = max(dot(worldDir, LightDir), 0.0);
    float phase = 0.25 + 0.75 * pow(toSun, 6.0) + 0.6 * pow(toSun, 40.0);
    fragColor = vec4(amount * phase, 0.0, 0.0, 1.0);
}
