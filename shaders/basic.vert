#version 450

layout(location = 0) in vec3 inPosition;
layout(location = 1) in vec3 inColor;
layout(location = 2) in vec3 inNormal;

layout(location = 0) out vec3 albedo;
layout(location = 1) out vec3 worldNormal;

layout(push_constant) uniform TransformBlock {
  mat4 modelViewProjection;
  mat4 model;
} transformData;

void main() {
  vec4 worldPosition = transformData.model * vec4(inPosition, 1.0);
  gl_Position = transformData.modelViewProjection * vec4(inPosition, 1.0);
  albedo = inColor;
  worldNormal = normalize(mat3(transformData.model) * inNormal);
}
