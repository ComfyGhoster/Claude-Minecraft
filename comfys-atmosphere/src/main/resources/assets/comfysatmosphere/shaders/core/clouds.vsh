#version 150

// Comfy's Atmosphere: las nubes de voxeles. Cada trozo de nubes viene con sus posiciones locales (x y z dentro del trozo, y la altura de
// verdad); ChunkOffset lo coloca respecto a la camara (y lo mueve con el viento)
in vec3 Position;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 ChunkOffset;

out vec3 relPos;
out vec4 vertexColor;
out vec3 normal;

void main() {
    vec3 p = Position + ChunkOffset;
    relPos = p;
    vertexColor = Color;
    normal = Normal;
    gl_Position = ProjMat * ModelViewMat * vec4(p, 1.0);
}
