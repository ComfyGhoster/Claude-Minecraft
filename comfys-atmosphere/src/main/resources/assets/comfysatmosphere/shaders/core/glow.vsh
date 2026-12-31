#version 150

// Comfy's Atmosphere: el brillo de las fuentes de luz. La malla de los bloques que brillan, colocada respecto a la camara
in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Offset;

out vec2 texCoord;
out vec4 vertexColor;

void main() {
    texCoord = UV0;
    vertexColor = Color;
    gl_Position = ProjMat * ModelViewMat * vec4(Position + Offset, 1.0);
}
