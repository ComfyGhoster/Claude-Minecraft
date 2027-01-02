#version 150

// LAS CARAS DE LOS LADOS del oleaje en estilo pixel (water/SwellSides.java): cada cuadro de agua sube entero, y aqui se cierra el escalon con el de al lado.
// Es una malla fija; las alturas se calculan aqui con la misma cuenta que mueve el agua
#moj_import <comfysatmosphere:water_swell.glsl>

in vec3 Position; // xz: el cuadro, y: 0 = abajo, 1 = arriba
in vec2 UV0;      // x: a lo largo de la cara, y: 0 = con el vecino de +x, 1 = con el de +z

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 Grid; // xy: donde empieza la rejilla respecto a la camara, z: la luz del dia
uniform vec4 ca_Waves;
uniform vec4 ca_WavesTurn;
uniform sampler2D ca_SwellTint;

out vec3 tint;
out vec2 at;
out float dist;

void main() {
    vec2 next = mix(vec2(1.0, 0.0), vec2(0.0, 1.0), UV0.y);
    vec2 middle = Position.xz + 0.5 + Grid.xy;
    float a = ca_swellBlock(middle, ca_Waves.zw, ca_WavesTurn.xyz);
    float b = ca_swellBlock(middle + next, ca_Waves.zw, ca_WavesTurn.xyz);
    float top = max(a, b);
    float h = mix(min(a, b), top, Position.y);
    vec2 xz = Position.xz + Grid.xy + mix(vec2(1.0, UV0.x), vec2(UV0.x, 1.0), UV0.y);
    vec3 pos = vec3(xz.x, ca_SwellInfo.y + 0.888 + h, xz.y);
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    if (top - min(a, b) < 0.01) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    }
    vec3 water = textureLod(ca_SwellTint, (xz + ca_SwellInfo.zw) * ca_WaterMapAt.z, 0.0).rgb * 0.85 + 0.12;
    tint = min(water * (1.15 + 0.45 * clamp(top, 0.0, 1.0)), vec3(1.0)) * Grid.z * mix(0.62, 0.8, UV0.y);
    at = vec2(UV0.x, h);
    dist = length(pos);
}
