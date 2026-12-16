#version 450

layout(location = 0) in vec3 vertexColor;
layout(location = 1) in vec3 worldNormal;
layout(location = 2) in vec3 worldPosition;
layout(location = 0) out vec4 outColor;

layout(set = 0, binding = 0, std140) uniform DrawData {
  mat4 model;
  vec4 baseColor;
  vec4 materialParams; // metallic, roughness, ambient occlusion, shading model
  vec4 emissiveData;   // emissive RGB, strength
  vec4 lightDirectionIntensity;
  vec4 lightColor;
  vec4 cameraPosition;
} drawData;

const float PI = 3.14159265359;

float distributionGGX(vec3 normal, vec3 halfway, float roughness) {
  float alpha = roughness * roughness;
  float alphaSquared = alpha * alpha;
  float nDotH = max(dot(normal, halfway), 0.0);
  float denominator = nDotH * nDotH * (alphaSquared - 1.0) + 1.0;
  return alphaSquared / max(PI * denominator * denominator, 0.0001);
}

float geometrySchlickGGX(float nDotV, float roughness) {
  float r = roughness + 1.0;
  float k = (r * r) / 8.0;
  return nDotV / max(nDotV * (1.0 - k) + k, 0.0001);
}

vec3 fresnelSchlick(float cosine, vec3 f0) {
  return f0 + (1.0 - f0) * pow(clamp(1.0 - cosine, 0.0, 1.0), 5.0);
}

vec3 shadePbr(vec3 base, vec3 normal, vec3 viewDirection,
              vec3 lightDirection, vec3 radiance,
              float metallic, float roughness, float ao) {
  vec3 halfway = normalize(viewDirection + lightDirection);
  float nDotL = max(dot(normal, lightDirection), 0.0);
  float nDotV = max(dot(normal, viewDirection), 0.0001);

  vec3 f0 = mix(vec3(0.04), base, metallic);
  vec3 fresnel = fresnelSchlick(max(dot(halfway, viewDirection), 0.0), f0);
  float distribution = distributionGGX(normal, halfway, roughness);
  float geometry = geometrySchlickGGX(nDotV, roughness) *
                   geometrySchlickGGX(nDotL, roughness);
  vec3 specular = (distribution * geometry * fresnel) /
                  max(4.0 * nDotV * max(nDotL, 0.0001), 0.001);

  vec3 diffuseWeight = (vec3(1.0) - fresnel) * (1.0 - metallic);
  vec3 direct = (diffuseWeight * base / PI + specular) * radiance * nDotL;
  vec3 ambient = base * (0.035 * ao);
  return ambient + direct;
}

vec3 shadeToon(vec3 base, vec3 normal, vec3 lightDirection, vec3 lightColor) {
  float nDotL = max(dot(normal, lightDirection), 0.0);
  float band = nDotL < 0.28 ? 0.34 :
               nDotL < 0.66 ? 0.68 : 1.0;
  return base * lightColor * band + base * 0.08;
}

void main() {
  vec3 base = max(drawData.baseColor.rgb * vertexColor, vec3(0.0));
  vec3 normal = normalize(worldNormal);
  vec3 lightDirection = normalize(-drawData.lightDirectionIntensity.xyz);
  vec3 lightColor = drawData.lightColor.rgb *
                    max(drawData.lightDirectionIntensity.w, 0.0);
  vec3 viewDirection = normalize(drawData.cameraPosition.xyz - worldPosition);
  float metallic = clamp(drawData.materialParams.x, 0.0, 1.0);
  float roughness = clamp(drawData.materialParams.y, 0.04, 1.0);
  float ao = clamp(drawData.materialParams.z, 0.0, 1.0);
  int shadingModel = int(drawData.materialParams.w + 0.5);

  vec3 color;
  if (shadingModel == 1) {
    color = shadeToon(base, normal, lightDirection, lightColor);
  } else if (shadingModel == 2) {
    color = base;
  } else {
    color = shadePbr(base, normal, viewDirection, lightDirection, lightColor,
                     metallic, roughness, ao);
  }

  color += drawData.emissiveData.rgb * max(drawData.emissiveData.w, 0.0);
  outColor = vec4(color, drawData.baseColor.a);
}
