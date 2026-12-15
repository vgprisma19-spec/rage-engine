#version 450

layout(location = 0) in vec3 albedo;
layout(location = 1) in vec3 worldNormal;
layout(location = 0) out vec4 outColor;

void main() {
  vec3 normal = normalize(worldNormal);
  vec3 lightDirection = normalize(vec3(-0.45, 0.82, 0.35));

  float diffuse = max(dot(normal, lightDirection), 0.0);
  float ambient = 0.22;
  float direct = 0.88 * diffuse;
  vec3 litColor = albedo * (ambient + direct);

  outColor = vec4(litColor, 1.0);
}
