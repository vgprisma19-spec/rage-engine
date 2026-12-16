#version 450

layout(location = 0) in vec3 inPosition;
layout(location = 1) in vec3 inColor;
layout(location = 2) in vec3 inNormal;

layout(location = 0) out vec3 vertexColor;
layout(location = 1) out vec3 worldNormal;
layout(location = 2) out vec3 worldPosition;
layout(location = 3) out vec4 shadowPosition0;
layout(location = 4) out vec4 shadowPosition1;
layout(location = 5) out vec4 shadowPosition2;

layout(set = 0, binding = 0, std140) uniform DrawData {
  mat4 model;
  vec4 baseColor;
  vec4 materialParams;
  vec4 emissiveData;
  vec4 lightDirectionIntensity;
  vec4 lightColor;
  vec4 cameraPosition;
  vec4 cameraForward;
  mat4 lightViewProjection[3];
  vec4 shadowCascadeSplits;
  vec4 surfaceParams; // clearcoat, coat roughness, wetness, dust
} drawData;

layout(push_constant) uniform TransformBlock {
  mat4 modelViewProjection;
} transformData;

void main() {
  vec4 world = drawData.model * vec4(inPosition, 1.0);
  gl_Position = transformData.modelViewProjection * vec4(inPosition, 1.0);
  vertexColor = inColor;
  worldNormal = normalize(transpose(inverse(mat3(drawData.model))) * inNormal);
  worldPosition = world.xyz;
  shadowPosition0 = drawData.lightViewProjection[0] * world;
  shadowPosition1 = drawData.lightViewProjection[1] * world;
  shadowPosition2 = drawData.lightViewProjection[2] * world;
}
