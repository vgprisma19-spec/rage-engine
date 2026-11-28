package com.example.engine3d

object RageShaders {

    const val QUAD_VERTEX = """#version 300 es
layout(location = 0) in vec2 aPosition;
layout(location = 1) in vec2 aTexCoord;
out vec2 vUv;
void main() {
    vUv = aTexCoord;
    gl_Position = vec4(aPosition, 0.0, 1.0);
}
"""

    // Shared GLSL snippet for Hillaire-inspired Rayleigh + Mie sky scattering
    private const val HILLAIRE_ATMOSPHERE_GLSL = """
vec3 evalHillaireSky(
    vec3 rayDir,
    vec3 sunDir,
    vec3 sunColor,
    vec3 skyTop,
    vec3 skyHorizon,
    float rayleighScale,
    float mieScale,
    float storm,
    float lightning
) {
    float mu = clamp(dot(rayDir, sunDir), -1.0, 1.0);
    float elevation = clamp(rayDir.y, -0.15, 1.0);
    float zenith = clamp(max(rayDir.y, 0.0), 0.0, 1.0);
    float horizonFactor = pow(1.0 - zenith, 3.2);

    // Rayleigh phase & optical thickness
    float rayleighPhase = 0.0596831 * (1.0 + mu * mu);
    vec3 betaR = vec3(0.32, 0.58, 1.0) * max(rayleighScale, 0.05);
    vec3 rayleighGrad = mix(skyTop, skyHorizon, pow(max(1.0 - zenith, 0.0001), 0.72));
    vec3 rayleighScatter = rayleighGrad * (0.85 + 0.35 * rayleighPhase) * mix(vec3(1.0), betaR + 0.45, 0.32);

    // Horizon air-mass warming (Hillaire ozone/sun elevation scatter)
    float sunElev = clamp(sunDir.y, -0.25, 1.0);
    float sunsetWarmth = exp(-abs(sunElev - 0.08) * 5.2) * pow(max(mu * 0.5 + 0.5, 0.0001), 1.6);
    vec3 scatterTint = mix(rayleighScatter, rayleighScatter * vec3(1.18, 0.92, 0.74) + skyHorizon * 0.25, sunsetWarmth * 0.55);

    // Mie forward scattering (Henyey-Greenstein g = 0.78)
    float gMie = 0.78;
    float g2 = gMie * gMie;
    float mieDenom = max(0.0015, 1.0 + g2 - 2.0 * gMie * mu);
    float miePhase = (1.0 - g2) / (12.5663706 * pow(mieDenom, 1.5));
    float mieHorizon = (0.35 + 0.65 * horizonFactor) * max(mieScale, 0.0);
    vec3 mieScatter = sunColor * miePhase * 0.22 * mieHorizon;

    // Crisp sun disc + corona
    float sunDisc = smoothstep(0.99935, 0.99975, mu) * 6.5 * (1.0 - storm * 0.85);
    float sunCorona = pow(max(mu, 0.0001), 140.0) * 0.42 * (0.5 + 0.5 * mieScale);
    vec3 groundBounce = mix(skyHorizon * 0.48, vec3(0.08, 0.09, 0.11), clamp(-elevation * 4.5, 0.0, 1.0));

    vec3 sky = rayDir.y >= -0.02
        ? (scatterTint + mieScatter + sunColor * (sunDisc + sunCorona))
        : mix(scatterTint + mieScatter, groundBounce, smoothstep(-0.02, -0.18, rayDir.y));

    // Storm darkening & intra-cloud lightning glow
    sky = mix(sky, sky * vec3(0.45, 0.49, 0.58), storm * 0.55);
    sky += vec3(0.62, 0.76, 1.0) * lightning * (0.28 + 0.22 * horizonFactor);
    return max(sky, vec3(0.0));
}
"""

    const val NUBIS_CLOUD_FRAGMENT = """#version 300 es
precision highp float;
precision highp sampler3D;
#define BLUE_NOISE_SIZE 64.0
#define PLANET_RADIUS 850.0

uniform mat4 uInvViewProj;
uniform vec3 uCameraPosition;
uniform vec3 uSunDirection;
uniform vec3 uSunColor;
uniform vec3 uSkyTop;
uniform vec3 uSkyHorizon;
uniform vec3 uCloudTint;
uniform float uTime;
uniform float uCloudSeed;
uniform float uCoverage;
uniform float uDensity;
uniform float uPrecipitation;
uniform float uWindX;
uniform float uWindZ;
uniform float uCloudBase;
uniform float uCloudTop;
uniform float uStorm;
uniform float uStormLightning;
uniform float uRayleighScale;
uniform float uMieScale;
uniform int uCloudType;
uniform int uSteps;
uniform int uLightSteps;
uniform int uGodRaysEnabled;
uniform int uFrameMod;
uniform float uNoiseReady;
uniform float uVoxelReady;
uniform sampler3D uShapeTexture;
uniform sampler3D uDetailTexture;
uniform sampler2D uBlueNoise;
uniform sampler2D uWeatherMap;
uniform sampler3D uVoxelGrid;

in vec2 vUv;
out vec4 fragColor;

float hash31(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise3(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i + vec3(0.0, 0.0, 0.0));
    float n100 = hash31(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash31(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash31(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash31(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash31(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash31(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash31(i + vec3(1.0, 1.0, 1.0));
    float x00 = mix(n000, n100, f.x);
    float x10 = mix(n010, n110, f.x);
    float x01 = mix(n001, n101, f.x);
    float x11 = mix(n011, n111, f.x);
    return mix(mix(x00, x10, f.y), mix(x01, x11, f.y), f.z);
}

vec4 sampleShape(vec3 q) {
    if (uNoiseReady > 0.5) return texture(uShapeTexture, fract(q));
    float n = noise3(q * 4.5);
    return vec4(n, noise3(q * 3.0), noise3(q * 6.0), noise3(q * 12.0));
}

vec3 sampleDetail(vec3 q) {
    if (uNoiseReady > 0.5) return texture(uDetailTexture, fract(q)).rgb;
    return vec3(noise3(q * 8.0), noise3(q * 15.0), noise3(q * 26.0));
}

// Fast 3D Curl Noise turbulence derived from hardware 3D detail volume
vec3 curlNoise(vec3 p) {
    vec3 a = sampleDetail(p) * 2.0 - 1.0;
    vec3 b = sampleDetail(p.yzx + vec3(0.37, 0.19, 0.53)) * 2.0 - 1.0;
    return cross(a, b);
}

float hgPhase(float cosTheta, float g) {
    float g2 = g * g;
    float denominator = max(0.001, 1.0 + g2 - 2.0 * g * cosTheta);
    return (1.0 - g2) / (12.5663706 * pow(denominator, 1.5));
}

float dualHG(float cosTheta, float eccentricityScale) {
    float gFwd = clamp(0.82 * eccentricityScale, 0.15, 0.90);
    float gBack = clamp(-0.36 * eccentricityScale, -0.55, -0.08);
    return mix(hgPhase(cosTheta, gFwd), hgPhase(cosTheta, gBack), 0.34);
}

// Intersect ray with sphere centered at (0, -PLANET_RADIUS, 0)
vec2 intersectSphere(vec3 ro, vec3 rd, float r) {
    vec3 center = vec3(0.0, -PLANET_RADIUS, 0.0);
    vec3 oc = ro - center;
    float b = dot(oc, rd);
    float c = dot(oc, oc) - r * r;
    float h = b * b - c;
    if (h < 0.0) return vec2(-1.0);
    float s = sqrt(h);
    return vec2(-b - s, -b + s);
}

float cloudHeightFraction(vec3 p) {
    vec3 center = vec3(0.0, -PLANET_RADIUS, 0.0);
    float alt = length(p - center) - PLANET_RADIUS;
    return clamp((alt - uCloudBase) / max(0.001, uCloudTop - uCloudBase), 0.0, 1.0);
}

vec2 weatherUvFromWorld(vec3 p, float h) {
    vec2 wind = vec2(uWindX, uWindZ);
    float altitudeParallax = (uCloudType == 2) ? 0.45 : (1.15 - h * 0.35);
    vec2 advect = wind * uTime * 0.0024 * altitudeParallax;
    return fract(p.xz * 0.0042 + advect + vec2(0.5));
}

vec4 sampleEvolvingWeather(vec3 p, float h) {
    vec2 uvA = weatherUvFromWorld(p, h);
    vec2 wind = vec2(uWindX, uWindZ);
    float parallaxB = (uCloudType == 2) ? 0.32 : (0.78 - h * 0.22);
    vec2 uvB = fract(p.xz * 0.0031 + wind * uTime * 0.0016 * parallaxB + vec2(uTime * 0.0009, -uTime * 0.0007) + vec2(0.27, 0.63));
    vec4 wA = texture(uWeatherMap, uvA);
    vec4 wB = texture(uWeatherMap, uvB);
    float lifeCycle = 0.5 + 0.5 * sin(uTime * 0.09 + p.x * 0.018 - p.z * 0.014);
    return mix(wA, wB, 0.18 + 0.32 * lifeCycle);
}

vec4 sampleVoxelGrid(vec3 p, float h) {
    if (uVoxelReady < 0.5) return vec4(0.55, 0.0, 0.78, 0.5);
    vec2 wuv = weatherUvFromWorld(p, h);
    return texture(uVoxelGrid, vec3(wuv.x, clamp(h, 0.02, 0.98), wuv.y));
}

// Nubis Evolved vertical density profile by cloud type (0=Cumulus, 1=Stratus, 2=Cirrus, 3=Cumulonimbus)
float verticalDensityProfile(float h, float weatherType, float topScale) {
    float stratus = smoothstep(0.02, 0.14, h) * (1.0 - smoothstep(0.36, 0.62, h));
    float cumulusTop = mix(0.62, 0.94, topScale);
    float cumulus = smoothstep(0.02, 0.14, h) * (1.0 - smoothstep(cumulusTop - 0.18, cumulusTop + 0.04, h));
    float cbTower = smoothstep(0.02, 0.12, h) * (1.0 - smoothstep(0.86, 0.99, h));
    float cbAnvil = smoothstep(0.70, 0.82, h) * (1.0 - smoothstep(0.93, 1.0, h)) * 1.15;
    float cumulonimbus = max(cbTower, cbAnvil);

    if (uCloudType == 2) {
        return smoothstep(0.38, 0.58, h) * (1.0 - smoothstep(0.90, 1.0, h));
    } else if (uCloudType == 1) {
        return stratus;
    } else if (uCloudType == 3) {
        return cumulonimbus;
    }
    float blend1 = mix(stratus, cumulus, smoothstep(0.0, 0.52, weatherType));
    return mix(blend1, cumulonimbus, smoothstep(0.52, 1.0, weatherType));
}

float cloudDensity(
    vec3 p,
    float h,
    bool highDetail,
    out float detailCrease,
    out float voxelLightEnergy,
    out float localPrecip
) {
    vec4 weather = sampleEvolvingWeather(p, h);
    float wCoverage = weather.r;
    float wType = weather.g;
    localPrecip = weather.b;
    float wTopScale = weather.a;

    vec4 voxel = sampleVoxelGrid(p, h);
    voxelLightEnergy = voxel.b;

    float vProf = verticalDensityProfile(h, wType, wTopScale);
    if (vProf < 0.005 || (wCoverage < 0.02 && uCoverage < 0.08)) {
        detailCrease = 1.0;
        return 0.0;
    }

    vec2 wind = vec2(uWindX, uWindZ);
    float altSpeed = (uCloudType == 2) ? 0.45 : (1.15 - h * 0.35);
    float seedX = fract(uCloudSeed * 0.1031);
    float seedZ = fract(uCloudSeed * 0.11369);
    vec3 q = p * vec3(0.018, 0.026, 0.018);
    q += vec3(seedX, 0.0, seedZ);
    q.xz += wind * uTime * 0.013 * altSpeed;
    q.x += h * wind.x * 0.14;
    q.z += h * wind.y * 0.12;

    vec4 baseNoise = sampleShape(q + vec3(0.5));
    float worleyFbm = dot(baseNoise.gba, vec3(0.625, 0.25, 0.125));
    float perlinWorley = mix(baseNoise.r, worleyFbm, 0.38);

    // Smooth coverage remap that preserves visible puffy volumes while keeping clear sky gaps
    float effCov = clamp(mix(wCoverage, uCoverage, 0.35), 0.0, 1.0);
    float baseShape = perlinWorley * mix(0.82, 1.18, voxel.r);
    float covThreshold = mix(0.68, 0.16, effCov);
    float cloudWithCov = smoothstep(covThreshold - 0.16, covThreshold + 0.22, baseShape) * vProf;

    if (uCloudType == 2) {
        vec3 cirrusCoord = vec3(q.x * 0.26 + q.z * 0.70 + 0.5, q.y * 0.20 + 0.35, q.z * 0.08 - q.x * 0.04 + 0.5);
        float streak = sampleShape(cirrusCoord).r;
        float wisps = 1.0 - smoothstep(0.07, 0.28, abs(streak - 0.5));
        cloudWithCov = smoothstep(0.16, 0.68, wisps * 0.78 + perlinWorley * 0.22) * vProf * mix(0.45, 1.0, effCov);
    }

    detailCrease = 0.85;
    if (highDetail && cloudWithCov > 0.008) {
        // 3D Curl Noise turbulence + boiling upward evolution over time
        vec3 boilOffset = vec3(wind.x * uTime * 0.005, uTime * 0.008, wind.y * uTime * 0.005);
        vec3 curl = curlNoise(q * 2.8 + boilOffset);
        vec3 detailCoord = q * 2.15 + curl * (0.085 + 0.045 * voxel.a) + boilOffset * 0.75;
        vec3 detailNoise = sampleDetail(detailCoord);
        float detailFbm = dot(detailNoise, vec3(0.625, 0.25, 0.125));
        detailCrease = detailFbm;

        // Nubis wispy at base, billowy cauliflower at top (erode outer boundaries softly)
        float detailMod = mix(detailFbm, 1.0 - detailFbm, clamp(h * 1.5, 0.0, 1.0));
        float edgeMask = 1.0 - smoothstep(0.18, 0.82, cloudWithCov);
        cloudWithCov = clamp(cloudWithCov - (detailMod * 0.26 * edgeMask), 0.0, 1.0);
    }

    float stormBoost = mix(1.0, 1.28, uStorm);
    return clamp(cloudWithCov * stormBoost, 0.0, 1.0);
}

// Compute spherical shell ray entry & exit even when inside or above clouds
bool computeCloudShellRange(vec3 ro, vec3 rd, out float startT, out float endT) {
    float innerR = PLANET_RADIUS + uCloudBase;
    float outerR = PLANET_RADIUS + uCloudTop;
    vec2 hitInner = intersectSphere(ro, rd, innerR);
    vec2 hitOuter = intersectSphere(ro, rd, outerR);

    float alt = length(ro - vec3(0.0, -PLANET_RADIUS, 0.0)) - PLANET_RADIUS;
    if (alt < uCloudBase) {
        // Below clouds looking up
        if (hitOuter.y <= 0.0 || hitInner.y <= 0.0) return false;
        startT = max(0.0, hitInner.y);
        endT = min(hitOuter.y, 520.0);
        // Prevent tracing below ground horizon
        if (rd.y < -0.025) return false;
    } else if (alt <= uCloudTop) {
        // Inside cloud layer (fly-through!)
        startT = 0.0;
        if (hitInner.x > 0.0) {
            endT = min(hitInner.x, 460.0);
        } else {
            endT = min(max(hitOuter.y, 0.0), 460.0);
        }
    } else {
        // Above clouds looking down
        if (hitOuter.x <= 0.0) return false;
        startT = hitOuter.x;
        endT = (hitInner.x > 0.0) ? min(hitInner.x, 520.0) : min(hitOuter.y, 520.0);
    }
    return endT > startT;
}

void main() {
    vec2 ndc = vUv * 2.0 - 1.0;
    vec4 midPt = uInvViewProj * vec4(ndc, 0.0, 1.0);
    vec3 rayDir = normalize(midPt.xyz / max(abs(midPt.w), 0.0001) - uCameraPosition);
    vec3 sunDir = normalize(uSunDirection);

    float startT = 0.0;
    float endT = 0.0;
    float transmittance = 1.0;
    vec3 cloudAccum = vec3(0.0);

    if (uCoverage > 0.01 && uDensity > 0.01 && computeCloudShellRange(uCameraPosition, rayDir, startT, endT)) {
        float totalDist = endT - startT;
        float baseStep = totalDist / float(max(uSteps, 8));

        // Animated golden-ratio Blue Noise temporal jitter
        vec2 blueUV = fract(gl_FragCoord.xy / BLUE_NOISE_SIZE + vec2(float(uFrameMod) * 0.61803398875, float(uFrameMod) * 0.381966));
        float jitter = texture(uBlueNoise, blueUV).r;

        float sunHeight = clamp(sunDir.y * 0.5 + 0.5, 0.0, 1.0);
        float twilight = exp(-abs(sunDir.y - 0.05) * 6.5);
        vec3 ambientTop = uSkyTop * 0.48 + uCloudTint * 0.52;
        vec3 shadowTint = mix(uSkyTop * 0.42 + uSkyHorizon * 0.24, vec3(0.24, 0.19, 0.34), twilight * 0.55);
        vec3 ambientBottom = mix(shadowTint, vec3(0.19, 0.21, 0.25), 0.35 + uStorm * 0.45);

        float cosTheta = clamp(dot(rayDir, sunDir), -1.0, 1.0);
        float t = startT + jitter * baseStep;

        for (int i = 0; i < 64; i++) {
            if (i >= uSteps || t > endT) break;
            vec3 samplePos = uCameraPosition + rayDir * t;
            float h = cloudHeightFraction(samplePos);

            // Adaptive step grows slightly with distance
            float adaptiveStep = baseStep * (1.0 + (t - startT) * 0.0028);

            // Conservative Nubis3 Voxel SDF empty-space skip
            vec4 voxelPeek = sampleVoxelGrid(samplePos, h);
            if (voxelPeek.r < 0.008 && voxelPeek.g > 0.24) {
                t += adaptiveStep * (1.3 + voxelPeek.g * 1.2);
                continue;
            }

            float detailCrease;
            float voxelLightEnergy;
            float localPrecip;
            float d = cloudDensity(samplePos, h, true, detailCrease, voxelLightEnergy, localPrecip);

            if (d > 0.005) {
                float extinctionCoeff = uDensity * mix(0.14, 0.24, localPrecip) * mix(1.0, 1.35, uStorm);
                float opticalDepth = d * adaptiveStep * extinctionCoeff;
                float sampleAlpha = 1.0 - exp(-opticalDepth);

                // Sun cone march for Beer-Lambert self-shadowing (bright white tops, dark slate bases)
                float sunTau = d * adaptiveStep * 0.012;
                if (uLightSteps > 0) {
                    float lightStep = max(1.4, (uCloudTop - uCloudBase) / float(uLightSteps) * 0.48);
                    for (int li = 0; li < 4; li++) {
                        if (li >= uLightSteps) break;
                        vec3 lPos = samplePos + sunDir * (lightStep * (float(li) + 0.5));
                        float lh = cloudHeightFraction(lPos);
                        float lCrease;
                        float lVox;
                        float lPrecip;
                        sunTau += cloudDensity(lPos, lh, false, lCrease, lVox, lPrecip) * lightStep * mix(0.055, 0.095, lPrecip);
                        lightStep *= 1.42;
                    }
                }

                // 1) Beer-Lambert + 3-octave Multi-Scattering (bright upper lobes, soft dark bases)
                float directBeer = exp(-sunTau * mix(1.25, 1.95, localPrecip));
                float totalLight = 0.0;
                float atten = 1.0;
                float contrib = 1.0;
                float ecc = 1.0;
                for (int oct = 0; oct < 3; oct++) {
                    float beerOct = exp(-sunTau * atten * mix(1.15, 1.75, localPrecip));
                    float phaseOct = dualHG(cosTheta, ecc);
                    totalLight += contrib * beerOct * phaseOct;
                    atten *= 0.40;
                    contrib *= 0.52;
                    ecc *= 0.55;
                }
                totalLight = mix(totalLight, totalLight * (0.48 + 0.78 * voxelLightEnergy), 0.35);

                // 2) Henyey-Greenstein Silver Lining on edges facing the sun
                float edgeThinness = 1.0 - smoothstep(0.15, 0.78, d);
                float silverLining = pow(max(cosTheta, 0.0001), 7.0) * (0.42 + 0.75 * edgeThinness) * directBeer;

                // 3) Powder ("sugar") cotton effect on turbulent outer edges
                float powder = 1.0 - exp(-d * 2.6 * (1.0 + sunTau * 0.45));
                float backCotton = powder * 0.24 * (0.35 + 0.65 * edgeThinness);

                // 4) Dynamic height & sky-atmosphere lighting (white tops, lead-slate bases)
                float topLight = smoothstep(0.12, 0.85, h);
                float baseShade = mix(0.38, 1.0, topLight);
                float ao = 1.0 - (1.0 - detailCrease) * 0.28;

                vec3 ambient = mix(ambientBottom, ambientTop, topLight) * ao * (0.55 + 0.45 * voxelLightEnergy);
                vec3 direct = uSunColor * (totalLight * 2.85 * mix(0.72, 1.42, powder) * baseShade + silverLining + backCotton);
                vec3 litCloud = uCloudTint * ambient * (0.75 + 0.45 * topLight) + direct;
                litCloud *= mix(0.42, 1.18, sunHeight);

                // Rain/storm slate-lead darkening + intra-cloud storm lightning
                vec3 stormLeadColor = vec3(0.20, 0.23, 0.31);
                litCloud = mix(litCloud, stormLeadColor * (0.45 + 0.65 * topLight), clamp(uStorm * 0.52 + localPrecip * 0.34, 0.0, 0.80));
                if (uStormLightning > 0.01) {
                    float coreGlow = smoothstep(0.15, 0.75, d) * (1.0 - topLight * 0.55);
                    litCloud += vec3(0.78, 0.88, 1.0) * uStormLightning * (0.65 + 1.45 * coreGlow);
                }

                cloudAccum += transmittance * sampleAlpha * litCloud;
                transmittance *= (1.0 - sampleAlpha);
                if (transmittance < 0.015) break;

                t += adaptiveStep;
            } else {
                t += adaptiveStep * 1.35;
            }
        }

        // Distance aerial fade along horizon
        float aerial = exp(-startT * 0.0010 * (0.7 + 0.3 * uMieScale));
        vec3 horizonFog = mix(uSkyHorizon, uCloudTint, 0.42);
        cloudAccum = mix(horizonFog * (1.0 - transmittance), cloudAccum, aerial);
    }

    // Volumetric Crepuscular God Rays (sun shafts attenuated by Weather Map along view cone)
    if (uGodRaysEnabled == 1 && uCoverage > 0.05) {
        float sunDot = dot(rayDir, sunDir);
        if (sunDot > 0.25) {
            float shaftMask = 0.0;
            float shaftSamples = 6.0;
            for (int g = 0; g < 6; g++) {
                float rayFrac = (float(g) + 0.5) / shaftSamples;
                vec3 rayPt = uCameraPosition + mix(rayDir, sunDir, rayFrac * 0.35) * (uCloudBase + 28.0);
                float wCov = texture(uWeatherMap, weatherUvFromWorld(rayPt, 0.5)).r;
                shaftMask += (1.0 - smoothstep(0.28, 0.72, wCov));
            }
            shaftMask /= shaftSamples;
            float rays = pow(max(sunDot, 0.0001), 7.5) * shaftMask * (0.28 + 0.45 * transmittance) * (1.0 - uStorm * 0.65);
            cloudAccum += uSunColor * rays * (0.45 + 0.55 * clamp(uMieScale, 0.0, 2.0));
        }
    }

    // Pack linear HDR cloud radiance (range 0..3.5) and opacity (1 - transmittance) into RGBA8
    vec3 packed = clamp(cloudAccum / 3.5, 0.0, 1.0);
    float opacity = clamp(1.0 - transmittance, 0.0, 1.0);
    fragColor = vec4(packed, opacity);
}
"""

    const val CLOUD_TEMPORAL_FRAGMENT = """#version 300 es
precision highp float;

uniform sampler2D uCurrCloudTex;
uniform sampler2D uPrevCloudTex;
uniform mat4 uInvViewProj;
uniform mat4 uPrevViewProj;
uniform vec3 uCameraPosition;
uniform vec2 uTexelSize;
uniform float uCloudBase;
uniform float uCloudTop;
uniform float uHistoryValid;
uniform int uTemporalEnabled;

in vec2 vUv;
out vec4 fragColor;

void main() {
    vec4 curr = texture(uCurrCloudTex, vUv);
    if (uTemporalEnabled == 0 || uHistoryValid < 0.5) {
        fragColor = curr;
        return;
    }

    // Reproject distant cloud shell position into previous frame UV
    vec2 ndc = vUv * 2.0 - 1.0;
    vec4 midPt = uInvViewProj * vec4(ndc, 0.0, 1.0);
    vec3 rayDir = normalize(midPt.xyz / max(abs(midPt.w), 0.0001) - uCameraPosition);
    float projDist = clamp((uCloudBase + uCloudTop) * 1.4, 45.0, 180.0);
    vec3 worldCloudPt = uCameraPosition + rayDir * projDist;

    vec4 prevClip = uPrevViewProj * vec4(worldCloudPt, 1.0);
    if (prevClip.w <= 0.0001) {
        fragColor = curr;
        return;
    }
    vec2 prevUv = (prevClip.xy / prevClip.w) * 0.5 + 0.5;
    if (prevUv.x < 0.002 || prevUv.x > 0.998 || prevUv.y < 0.002 || prevUv.y > 0.998) {
        fragColor = curr;
        return;
    }

    // 3x3 neighborhood AABB clamp to reject temporal ghosting
    vec4 minC = curr;
    vec4 maxC = curr;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec4 nb = texture(uCurrCloudTex, clamp(vUv + vec2(float(x), float(y)) * uTexelSize, vec2(0.001), vec2(0.999)));
            minC = min(minC, nb);
            maxC = max(maxC, nb);
        }
    }

    vec4 hist = clamp(texture(uPrevCloudTex, prevUv), minC, maxC);
    float motion = length(prevUv - vUv);
    float blend = clamp(0.84 - motion * 8.0, 0.25, 0.86);
    fragColor = mix(curr, hist, blend);
}
"""

    const val CLOUD_COMPOSITE_FRAGMENT = """#version 300 es
precision highp float;

uniform sampler2D uCloudHistoryTex;
uniform int uHasCloudTex;
uniform mat4 uInvViewProj;
uniform vec3 uCameraPosition;
uniform vec3 uSunDirection;
uniform vec3 uSunColor;
uniform vec3 uSkyTop;
uniform vec3 uSkyHorizon;
uniform float uRayleighScale;
uniform float uMieScale;
uniform float uStorm;
uniform float uStormLightning;
uniform float uExposure;

in vec2 vUv;
out vec4 fragColor;
""" + HILLAIRE_ATMOSPHERE_GLSL + """
vec3 acesFilmic(vec3 x) {
    float a = 2.51;
    float b = 0.03;
    float c = 2.43;
    float d = 0.59;
    float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

void main() {
    vec2 ndc = vUv * 2.0 - 1.0;
    vec4 midPt = uInvViewProj * vec4(ndc, 0.0, 1.0);
    vec3 rayDir = normalize(midPt.xyz / max(abs(midPt.w), 0.0001) - uCameraPosition);
    vec3 sunDir = normalize(uSunDirection);

    vec3 sky = evalHillaireSky(
        rayDir, sunDir, uSunColor, uSkyTop, uSkyHorizon,
        uRayleighScale, uMieScale, uStorm, uStormLightning
    );

    vec4 cloudPacked = (uHasCloudTex == 1) ? texture(uCloudHistoryTex, vUv) : vec4(0.0);
    vec3 cloudLinear = cloudPacked.rgb * 3.5;
    float transmittance = clamp(1.0 - cloudPacked.a, 0.0, 1.0);
    vec3 hdr = sky * transmittance + cloudLinear;

    vec3 mapped = acesFilmic(hdr * uExposure);
    vec3 srgb = pow(mapped, vec3(1.0 / 2.2));
    fragColor = vec4(srgb, 1.0);
}
"""

    const val SHADOW_VERTEX = """#version 300 es
layout(location = 0) in vec3 aPosition;
uniform mat4 uLightMVP;
void main() {
    gl_Position = uLightMVP * vec4(aPosition, 1.0);
}
"""

    const val SHADOW_FRAGMENT = """#version 300 es
precision mediump float;
void main() {
}
"""

    const val PBR_VERTEX = """#version 300 es
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aTexCoord;

uniform mat4 uModel;
uniform mat4 uViewProj;
uniform mat4 uLightSpaceMatrix;

out vec3 vWorldPos;
out vec3 vWorldNormal;
out vec2 vTexCoord;
out vec4 vLightSpacePos;

void main() {
    vec4 worldPos = uModel * vec4(aPosition, 1.0);
    vWorldPos = worldPos.xyz;
    vWorldNormal = normalize(mat3(transpose(inverse(uModel))) * aNormal);
    vTexCoord = aTexCoord;
    vLightSpacePos = uLightSpaceMatrix * worldPos;
    gl_Position = uViewProj * worldPos;
}
"""

    const val PBR_FRAGMENT = """#version 300 es
precision highp float;

#define MAX_LOCAL_LIGHTS 4

uniform vec3 uCameraPos;
uniform vec3 uBaseColor;
uniform float uRoughness;
uniform float uMetalness;
uniform vec3 uEmissive;
uniform float uEmissiveIntensity;

uniform int uHasBaseMap;
uniform int uHasNormalMap;
uniform int uHasRoughnessMap;
uniform int uHasMetalnessMap;
uniform int uHasAoMap;
uniform sampler2D uBaseMap;
uniform sampler2D uNormalMap;
uniform sampler2D uRoughnessMap;
uniform sampler2D uMetalnessMap;
uniform sampler2D uAoMap;

uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform float uSunIntensity;
uniform vec3 uHemiSky;
uniform vec3 uHemiGround;
uniform float uHemiIntensity;
uniform float uAmbientIntensity;
uniform float uEnvIntensity;
uniform float uExposure;

uniform int uShadowsEnabled;
uniform sampler2D uShadowMap;
uniform float uShadowMapSize;

uniform float uCloudTime;
uniform float uCloudCoverage;
uniform float uCloudDensity;
uniform float uCloudBase;
uniform vec2 uCloudWind;
uniform int uCloudShadowsEnabled;
uniform sampler2D uWeatherMap;

uniform vec3 uSkyTop;
uniform vec3 uSkyHorizon;
uniform float uRayleighScale;
uniform float uMieScale;
uniform float uStormLightning;

uniform vec3 uFogColor;
uniform float uFogNear;
uniform float uFogFar;

uniform int uLocalLightCount;
uniform vec3 uLocalLightPos[MAX_LOCAL_LIGHTS];
uniform vec3 uLocalLightColor[MAX_LOCAL_LIGHTS];
uniform float uLocalLightIntensity[MAX_LOCAL_LIGHTS];
uniform float uLocalLightDistance[MAX_LOCAL_LIGHTS];
uniform int uLocalLightType[MAX_LOCAL_LIGHTS]; // 0 = point, 1 = spot
uniform vec3 uLocalLightDir[MAX_LOCAL_LIGHTS];
uniform float uLocalLightCosAngle[MAX_LOCAL_LIGHTS];

in vec3 vWorldPos;
in vec3 vWorldNormal;
in vec2 vTexCoord;
in vec4 vLightSpacePos;

out vec4 fragColor;

float computeShadowFactor(vec4 lightSpacePos, vec3 normal, vec3 sunDir) {
    if (uShadowsEnabled == 0) return 1.0;
    vec3 projCoords = lightSpacePos.xyz / max(lightSpacePos.w, 0.0001);
    projCoords = projCoords * 0.5 + 0.5;
    if (projCoords.z > 1.0 || projCoords.x < 0.0 || projCoords.x > 1.0 || projCoords.y < 0.0 || projCoords.y > 1.0) {
        return 1.0;
    }
    float cosTheta = clamp(dot(normal, sunDir), 0.0, 1.0);
    float bias = max(0.0018 * (1.0 - cosTheta), 0.00045);
    float texelSize = 1.0 / max(uShadowMapSize, 256.0);
    float shadow = 0.0;
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            float closestDepth = texture(uShadowMap, projCoords.xy + vec2(float(x), float(y)) * texelSize).r;
            shadow += (projCoords.z - bias > closestDepth) ? 0.0 : 1.0;
        }
    }
    return shadow / 9.0;
}

// Project sun ray up to cloud shell base and sample exact Nubis 2D Weather Map for terrain cloud shadows
float computeCloudShadowFactor(vec3 worldPos, vec3 sunDir) {
    if (uCloudShadowsEnabled == 0 || uCloudCoverage < 0.02 || uCloudDensity < 0.02) return 1.0;
    float dy = max(sunDir.y, 0.14);
    float tHit = max(0.0, (uCloudBase - worldPos.y) / dy);
    vec2 cloudHitXZ = worldPos.xz + sunDir.xz * min(tHit, 260.0);
    vec2 weatherUV = fract(cloudHitXZ * 0.0042 + uCloudWind * uCloudTime * 0.0024 + vec2(0.5));
    vec4 weather = texture(uWeatherMap, weatherUV);
    float cov = weather.r * uCloudCoverage;
    float precip = weather.b;
    float shadowStrength = clamp(cov * uCloudDensity * (0.42 + 0.35 * precip), 0.0, 0.72);
    return 1.0 - shadowStrength;
}

vec3 computePbrLight(vec3 N, vec3 V, vec3 albedo, float roughness, float metalness, vec3 lightDir, vec3 lightRadiance) {
    vec3 H = normalize(V + lightDir);
    float NdotL = max(dot(N, lightDir), 0.0);
    if (NdotL <= 0.0) return vec3(0.0);
    float NdotV = max(dot(N, V), 0.001);
    float NdotH = max(dot(N, H), 0.0);
    float VdotH = max(dot(V, H), 0.0);

    vec3 F0 = mix(vec3(0.04), albedo, metalness);
    vec3 F = F0 + (1.0 - F0) * pow(max(1.0 - VdotH, 0.0001), 5.0);

    float a = max(roughness * roughness, 0.04);
    float a2 = a * a;
    float denom = NdotH * NdotH * (a2 - 1.0) + 1.0;
    float D = a2 / max(3.14159265 * denom * denom, 0.0001);

    float k = (a + 1.0);
    k = (k * k) / 8.0;
    float G1 = NdotV / (NdotV * (1.0 - k) + k);
    float G2 = NdotL / (NdotL * (1.0 - k) + k);
    float G = G1 * G2;

    vec3 specular = (D * G * F) / max(4.0 * NdotV * NdotL, 0.001);
    vec3 kD = (vec3(1.0) - F) * (1.0 - metalness);
    vec3 diffuse = kD * albedo / 3.14159265;
    return (diffuse + specular) * lightRadiance * NdotL;
}

vec3 acesFilmic(vec3 x) {
    float a = 2.51;
    float b = 0.03;
    float c = 2.43;
    float d = 0.59;
    float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

void main() {
    vec3 albedo = pow(uBaseColor, vec3(2.2));
    if (uHasBaseMap == 1) {
        vec4 tex = texture(uBaseMap, vTexCoord);
        albedo *= pow(tex.rgb, vec3(2.2));
    }

    float roughness = uRoughness;
    if (uHasRoughnessMap == 1) {
        roughness *= texture(uRoughnessMap, vTexCoord).g;
    }
    roughness = clamp(roughness, 0.05, 1.0);

    float metalness = uMetalness;
    if (uHasMetalnessMap == 1) {
        metalness *= texture(uMetalnessMap, vTexCoord).b;
    }
    metalness = clamp(metalness, 0.0, 1.0);

    float ao = 1.0;
    if (uHasAoMap == 1) {
        ao = texture(uAoMap, vTexCoord).r;
    }

    vec3 N = normalize(vWorldNormal);
    if (uHasNormalMap == 1) {
        vec3 nm = texture(uNormalMap, vTexCoord).xyz * 2.0 - 1.0;
        vec3 up = abs(N.y) < 0.999 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
        vec3 T = normalize(cross(up, N));
        vec3 B = cross(N, T);
        N = normalize(T * nm.x + B * nm.y + N * nm.z);
    }

    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 sunDir = normalize(uSunDir);
    float shadow = computeShadowFactor(vLightSpacePos, N, sunDir);
    float cloudShadow = computeCloudShadowFactor(vWorldPos, sunDir);

    vec3 Lo = computePbrLight(N, V, albedo, roughness, metalness, sunDir, uSunColor * uSunIntensity * 0.65) * shadow * cloudShadow;

    for (int i = 0; i < MAX_LOCAL_LIGHTS; i++) {
        if (i >= uLocalLightCount) break;
        vec3 toLight = uLocalLightPos[i] - vWorldPos;
        float dist = length(toLight);
        float maxDist = max(uLocalLightDistance[i], 0.1);
        if (dist < maxDist) {
            vec3 L = toLight / max(dist, 0.0001);
            float att = clamp(1.0 - pow(dist / maxDist, 2.0), 0.0, 1.0);
            att = (att * att) / max(1.0 + dist * dist * 0.25, 1.0);
            if (uLocalLightType[i] == 1) {
                float spotCos = dot(-L, normalize(uLocalLightDir[i]));
                float edge = smoothstep(uLocalLightCosAngle[i], uLocalLightCosAngle[i] + 0.12, spotCos);
                att *= edge;
            }
            Lo += computePbrLight(N, V, albedo, roughness, metalness, L, uLocalLightColor[i] * (uLocalLightIntensity[i] * 0.18) * att);
        }
    }

    // Hemisphere + procedural IBL approximation + storm lightning bounce
    float hemiMix = N.y * 0.5 + 0.5;
    vec3 hemiColor = mix(uHemiGround, uHemiSky, hemiMix) * uHemiIntensity * 0.35;
    if (uStormLightning > 0.01) {
        hemiColor += vec3(0.65, 0.78, 1.0) * uStormLightning * (0.25 + 0.75 * hemiMix);
    }
    vec3 R = reflect(-V, N);
    float reflMix = clamp(R.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 envRefl = mix(uHemiGround, uHemiSky, reflMix) * (1.0 - roughness * 0.75) * uEnvIntensity;
    vec3 F0 = mix(vec3(0.04), albedo, metalness);
    vec3 ambient = (hemiColor * albedo * (1.0 - metalness * 0.5) + envRefl * F0 * 0.45 + vec3(uAmbientIntensity) * albedo) * ao;

    vec3 color = ambient + Lo + uEmissive * uEmissiveIntensity;

    // Hillaire Rayleigh + Mie Aerial Perspective blended with scene distance fog
    vec3 viewRay = normalize(vWorldPos - uCameraPos);
    float camDist = length(uCameraPos - vWorldPos);
    float fogFactor = clamp((camDist - uFogNear) / max(uFogFar - uFogNear, 1.0), 0.0, 1.0);
    float mu = clamp(dot(viewRay, sunDir), -1.0, 1.0);
    float mieAureole = pow(max(mu, 0.0001), 6.0) * 0.28 * max(uMieScale, 0.0);
    vec3 aerialSky = mix(uSkyHorizon, uSkyTop, clamp(viewRay.y * 0.5 + 0.5, 0.0, 1.0)) * (0.65 + 0.35 * max(uRayleighScale, 0.1));
    vec3 fogLinear = mix(pow(uFogColor, vec3(2.2)), aerialSky + uSunColor * mieAureole, 0.48);
    color = mix(color, fogLinear, fogFactor);

    vec3 mapped = acesFilmic(color * uExposure);
    vec3 srgb = pow(mapped, vec3(1.0 / 2.2));
    fragColor = vec4(srgb, 1.0);
}
"""

    const val UNLIT_VERTEX = """#version 300 es
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aColor;
uniform mat4 uMVP;
uniform float uUseUniformColor;
uniform vec4 uColor;
out vec4 vColor;
void main() {
    vColor = uUseUniformColor > 0.5 ? uColor : vec4(aColor, 1.0);
    gl_Position = uMVP * vec4(aPosition, 1.0);
}
"""

    const val UNLIT_FRAGMENT = """#version 300 es
precision mediump float;
in vec4 vColor;
out vec4 fragColor;
void main() {
    fragColor = vColor;
}
"""
}
