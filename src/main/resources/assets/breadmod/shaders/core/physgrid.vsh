#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat3 GridRotation;
uniform vec2 GridLight;

out vec4 vertexColor;
out vec2 texCoord;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vec3 n = GridRotation * Normal;
    float shade = n.x*n.x*0.6 + n.y*n.y*(n.y > 0.0 ? 1.0 : 0.5) + n.z*n.z*0.8;
    vec4 light = texture(Sampler2, (GridLight + 0.5) / 16.0);
    vertexColor = vec4(Color.rgb * shade, Color.a) * light;
    texCoord = UV0;
}