#version 150

// Comfy's Atmosphere: pone las nubes REALISTAS (dibujadas a media resolucion) encima del mundo. Escribe la profundidad de donde el rayo
// entra en la capa de las nubes: asi el terreno las tapa con su borde nitido (la media resolucion no se nota en las montanas). Con la
// camara dentro de la capa, la profundidad es la de la camara (el rayo de la media resolucion ya se paro en lo que hay delante)
uniform sampler2D Sampler0;   // las nubes a media resolucion (color ya multiplicado por la opacidad)
uniform vec4 Proj;
uniform mat4 InvView;
uniform vec4 Heights;
uniform vec2 HalfSize;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    // (un desenfoque suave de 5 muestras: borra el granulado de los rayos, que en cada pixel empiezan un poco desplazados)
    vec2 o = HalfSize * 0.9;
    vec4 c = texture(Sampler0, texCoord) * 0.28
            + (texture(Sampler0, texCoord + vec2(o.x, o.y)) + texture(Sampler0, texCoord + vec2(-o.x, o.y))
            + texture(Sampler0, texCoord + vec2(o.x, -o.y)) + texture(Sampler0, texCoord + vec2(-o.x, -o.y))) * 0.18;
    if (c.a <= 0.003) {
        discard;
    }
    vec3 viewDir = vec3((texCoord * 2.0 - 1.0) * Proj.xy, -1.0);
    float lenV = length(viewDir);
    vec3 dir = normalize((InvView * vec4(viewDir, 0.0)).xyz);
    float lo = -10.0 - Heights.x;
    float hi = 215.0 - Heights.x;
    float t0 = 0.0;
    if (abs(dir.y) > 0.0001) {
        t0 = max(min(lo / dir.y, hi / dir.y), 0.0);
    }
    float depth = 0.0;
    if (t0 > 0.5) {
        float z = -t0 / lenV;
        float ndc = (Proj.z * z + Proj.w) / (-z);
        depth = clamp(ndc * 0.5 + 0.5, 0.0, 1.0);
    }
    gl_FragDepth = depth;
    fragColor = c;
}
