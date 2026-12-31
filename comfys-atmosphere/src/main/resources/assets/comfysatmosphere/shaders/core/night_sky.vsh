#version 150

// Comfy's Atmosphere: el fondo del cielo nocturno. Un cubo alrededor de la camara; cada punto lleva su direccion en el cielo
in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 direction;

void main() {
    direction = Position;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
