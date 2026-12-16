# RAGE PC Edition 0.9 — Modular Rendering Foundation

## Implemented in source
- Data-driven Render Graph with resource read/write declarations, explicit pass dependencies and topological scheduling.
- Graph validation rejects read-before-produce resources, unknown dependencies and dependency cycles.
- Current frame graph schedules opaque geometry and editor overlay.
- Per-entity, per-frame Vulkan uniform buffers and descriptor sets carry material/light data without exceeding Vulkan's guaranteed push-constant size.
- Material shading selection: PBR, Toon and Unlit.
- PBR baseline: direct directional-light Cook-Torrance/GGX BRDF approximation, metallic, roughness, AO and emissive contribution.
- Toon baseline: three discrete diffuse lighting bands.
- Unlit baseline bypasses direct lighting.
- Scene directional-light properties are supplied to the renderer.
- Scene version 4 stores the material shading model; earlier formats remain loadable.
- Inspector exposes shading selection per material.

## Explicit limitations
- PBR is not yet full high-end PBR: no IBL, global illumination, shadow maps, HDR pipeline, subsurface scattering or anisotropic shading.
- Toon does not yet have outline passes, hand-painted texture authoring or stepped animation.
- Texture paths are metadata; GPU texture loading and sampling are not connected.
- The Render Graph is a logical scheduler over one existing Vulkan render pass. It does not yet own transient images, barriers, compute passes or a post-process stack.
- Transparency, particles, weather, world streaming, vehicle physics, crowd/traffic AI and gameplay systems remain future work.

## Validation
- Windows x64 compile/link is run through GitHub Actions.
- CTest contains scene/component tests and dedicated render graph dependency/execution tests.
- CI does not prove visual correctness. Inspect the PBR and Toon materials on real Vulkan hardware and run Vulkan validation layers before calling this renderer visually complete.
