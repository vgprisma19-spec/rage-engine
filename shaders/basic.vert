#version 450

layout(location = 0) out vec3 vertexColor;

vec2 positions[3] = vec2[](
  vec2( 0.00, -0.62),
  vec2( 0.62,  0.52),
  vec2(-0.62,  0.52)
);

vec3 colors[3] = vec3[](
  vec3(0.16, 0.82, 0.98),
  vec3(0.42, 0.38, 0.98),
  vec3(0.28, 0.68, 0.88)
);

void main() {
  gl_Position = vec4(positions[gl_VertexIndex], 0.0, 1.0);
  vertexColor = colors[gl_VertexIndex];
}
