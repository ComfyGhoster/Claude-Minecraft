#version 150

// Comfy's Atmosphere: el mapa de SOMBRAS. Dibuja los bloques vistos desde el sol (solo guarda la distancia al sol de cada punto)
in vec3 Position;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 texCoord0;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord0 = UV0;
}
