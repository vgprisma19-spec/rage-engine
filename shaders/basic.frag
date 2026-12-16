#version 450

layout(location = 0) in vec3 vertexColor;
layout(location = 1) in vec3 worldNormal;
layout(location = 2) in vec3 worldPosition;
layout(location = 3) in vec4 shadowPosition0;
layout(location = 4) in vec4 shadowPosition1;
layout(location = 5) in vec4 shadowPosition2;
layout(location = 0) out vec4 outColor;

layout(set = 0, binding = 0, std140) uniform DrawData {
  mat4 model;
  vec4 baseColor;
  vec4 materialParams; // metallic, roughness, ambient occlusion, shading model
  vec4 emissiveData;   // emissive RGB, strength
  vec4 lightDirectionIntensity;
  vec4 lightColor;
  vec4 cameraPosition;
  vec4 cameraForward;
  mat4 lightViewProjection[3];
  vec4 shadowCascadeSplits;
  vec4 surfaceParams; // clearcoat, coat roughness, wetness, dust
} drawData;

layout(set = 0, binding = 1) uniform sampler2DArray directionalShadowMap;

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

float sampleCascadeShadow(vec4 lightPosition, vec3 normal, vec3 lightDirection, float cascadeLayer) {
  if (lightPosition.w <= 0.0) return 0.0;
  vec3 projected = lightPosition.xyz / lightPosition.w;
  vec2 uv = projected.xy * 0.5 + 0.5;
  if (projected.z <= 0.0 || projected.z >= 1.0 ||
      uv.x <= 0.0 || uv.x >= 1.0 || uv.y <= 0.0 || uv.y >= 1.0) return 0.0;

  float bias = max(0.0007 * (1.0 - dot(normal, lightDirection)), 0.00008);
  vec2 texelSize = 1.0 / vec2(textureSize(directionalShadowMap, 0).xy);
  float shadow = 0.0;
  for (int x = -1; x <= 1; ++x) {
    for (int y = -1; y <= 1; ++y) {
      vec3 sampleUv = vec3(uv + vec2(x, y) * texelSize, cascadeLayer);
      float closestDepth = texture(directionalShadowMap, sampleUv).r;
      shadow += projected.z - bias > closestDepth ? 1.0 : 0.0;
    }
  }
  return shadow / 9.0;
}

float calculateDirectionalShadow(vec3 normal, vec3 lightDirection) {
  if (drawData.cameraForward.w < 0.5 || drawData.lightColor.a < 0.5) return 0.0;
  float viewDepth = max(dot(worldPosition - drawData.cameraPosition.xyz,
                            normalize(drawData.cameraForward.xyz)), 0.0);
  int cascade = -1;
  vec4 lightPosition = vec4(0.0);
  if (viewDepth <= drawData.shadowCascadeSplits.x) {
    cascade = 0;
    lightPosition = shadowPosition0;
  } else if (viewDepth <= drawData.shadowCascadeSplits.y) {
    cascade = 1;
    lightPosition = shadowPosition1;
  } else if (viewDepth <= drawData.shadowCascadeSplits.z) {
    cascade = 2;
    lightPosition = shadowPosition2;
  }
  if (cascade < 0) return 0.0;
  return sampleCascadeShadow(lightPosition, normal, lightDirection, float(cascade));
}

vec3 shadePbr(vec3 base, vec3 normal, vec3 viewDirection,
              vec3 lightDirection, vec3 radiance,
              float metallic, float roughness, float ao, float visibility,
              float clearcoat, float clearcoatRoughness) {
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

  // A separate dielectric GGX lobe models a thin clear varnish layer.
  float coatFresnel = 0.04 + 0.96 * pow(clamp(1.0 - max(dot(halfway, viewDirection), 0.0), 0.0, 1.0), 5.0);
  float coatDistribution = distributionGGX(normal, halfway, clearcoatRoughness);
  float coatGeometry = geometrySchlickGGX(nDotV, clearcoatRoughness) *
                       geometrySchlickGGX(nDotL, clearcoatRoughness);
  float coatSpecular = (coatDistribution * coatGeometry * coatFresnel) /
                       max(4.0 * nDotV * max(nDotL, 0.0001), 0.001);

  vec3 baseLayer = (diffuseWeight * base / PI + specular) *
                   (1.0 - clearcoat * coatFresnel);
  vec3 direct = (baseLayer + vec3(clearcoat * coatSpecular)) *
                radiance * nDotL * visibility;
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
  float clearcoat = clamp(drawData.surfaceParams.x, 0.0, 1.0);
  float clearcoatRoughness = clamp(drawData.surfaceParams.y, 0.04, 1.0);
  float wetness = clamp(drawData.surfaceParams.z, 0.0, 1.0);
  float dust = clamp(drawData.surfaceParams.w, 0.0, 1.0);
  float effectiveRoughness = mix(roughness, min(roughness, 0.12), wetness);
  effectiveRoughness = clamp(effectiveRoughness + dust * 0.22, 0.04, 1.0);
  vec3 weatheredBase = mix(base, vec3(0.22, 0.19, 0.14), dust * 0.28);
  float shadow = calculateDirectionalShadow(normal, lightDirection);
  float visibility = 1.0 - shadow;

  vec3 color;
  if (shadingModel == 1) {
    color = shadeToon(base, normal, lightDirection, lightColor) * mix(0.30, 1.0, visibility);
  } else if (shadingModel == 2) {
    color = base;
  } else {
    color = shadePbr(weatheredBase, normal, viewDirection, lightDirection, lightColor,
                     metallic, effectiveRoughness, ao, visibility,
                     clearcoat, clearcoatRoughness);
  }

  color += drawData.emissiveData.rgb * max(drawData.emissiveData.w, 0.0);
  outColor = vec4(color, drawData.baseColor.a);
}
