# RAGE PC Edition 0.10 — HDR, Shadows and ACES

## Implemented in source
- Data-driven Render Graph with resource read/write declarations, explicit pass dependencies and topological scheduling.
- Graph validation rejects read-before-produce resources, unknown dependencies and dependency cycles.
- Current frame graph schedules directional shadows, HDR opaque geometry, ACES tone mapping and editor overlay as explicit ordered passes.
- Floating-point HDR targets are allocated per swapchain image, with a fullscreen ACES fitted transform before presentation.
- One camera-centered directional shadow map is rendered at 2048×2048 and sampled with manual 3×3 PCF.
- Per-entity, per-frame Vulkan uniform buffers and descriptor sets carry material/light data without exceeding Vulkan's guaranteed push-constant size.
- Material shading selection: PBR, Toon and Unlit.
- PBR baseline: direct directional-light Cook-Torrance/GGX BRDF approximation, metallic, roughness, AO and emissive contribution.
- Toon baseline: three discrete diffuse lighting bands.
- Unlit baseline bypasses direct lighting.
- Scene directional-light properties are supplied to the renderer.
- Scene version 4 stores the material shading model; earlier formats remain loadable.
- Inspector exposes shading selection per material.

## Explicit limitations
- PBR is not yet full high-end PBR: no IBL, global illumination, cascaded shadows, local-light shadows, subsurface scattering or anisotropic shading. The current single directional shadow map is a first baseline, not a production cascaded solution.
- Toon does not yet have outline passes, hand-painted texture authoring or stepped animation.
- Texture paths are metadata; GPU texture loading and sampling are not connected.
- The Render Graph now coordinates separate Vulkan shadow, HDR-scene and presentation render passes, but it does not yet own a general transient-image allocator, automatic barrier compiler, compute passes or a configurable post-process stack.
- ACES uses a fixed exposure of 1.0; automatic exposure and HDR display output are not implemented.
- Transparency, particles, weather, world streaming, vehicle physics, crowd/traffic AI and gameplay systems remain future work.

## Validation
- Windows x64 compile/link and shader compilation are run through GitHub Actions.
- CTest contains scene/component tests and dedicated render graph dependency/execution tests.
- CI does not prove visual correctness. Inspect the PBR and Toon materials on real Vulkan hardware and run Vulkan validation layers before calling this renderer visually complete.
