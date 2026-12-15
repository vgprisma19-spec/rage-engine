# RAGE Engine — Realism Roadmap

This roadmap orders the requested systems by technical dependency. It is a development plan, not a claim that future systems already exist.

## Milestone 0.7 — Editor and viewport foundation

### Implemented in the current branch
- Viewport rectangle is measured in framebuffer pixels using ImGui's framebuffer scale.
- 3D scene viewport and scissor are constrained to the central editor viewport rather than the entire application window.
- Procedural ground grid is generated as 3D mesh geometry and rendered with the scene pipeline.
- Major grid intervals are visually emphasized.
- World axes are drawn in editor colors: X red, Y green and Z blue.
- Existing fly, orbit, pan, zoom and focus camera controls are retained.

### Remaining in 0.7
- Plane handles and more advanced gizmo constraints; current axis handles are functional.
- General mesh picking after imported models are introduced; current picking tests transformed unit-cube primitives.
- Undo/redo support for Inspector fields and entity create/delete operations; gizmo transform edits already have history.
- Grid visibility, grid spacing and snapping controls.
- Viewport orientation widget and camera projection options.
- Hierarchy parenting and drag/drop.
- Undo/redo command history.

## Milestone 0.8 — Scene and component architecture

- Move from the current small Entity structure to explicit components and systems.
- Parent/child transforms with correct local/world transform evaluation.
- Components for mesh renderer, camera, directional/point/spot lights, materials and environment.
- Versioned scene serialization with migration paths and validation.
- Undoable editor commands for create/delete/rename/reparent/transform/component changes.
- Autosave and recovery for interrupted editing sessions.

## Milestone 0.9 — Asset pipeline

- Import pipeline for FBX, OBJ and glTF 2.0.
- Texture import for common SDR image formats and HDR environment images.
- Material extraction and creation, including glTF metallic-roughness properties.
- Asset identity, dependency tracking, cache, reimport and actionable error messages.
- Asynchronous import and GPU upload so large assets do not block the editor.
- Validate import/export round-trips with sample assets and corrupted-file tests.

## Milestone 1.0 — High-realism rendering

- Metallic-roughness PBR material model.
- Tangent space, normal maps, roughness/metallic/ambient-occlusion and emissive maps.
- HDR rendering, exposure control, tone mapping and color management.
- Image-based lighting using environment maps and prefiltered specular data.
- Directional, point and spot lights.
- Cascaded directional shadow maps and filtered local-light shadows.
- Reflection pipeline: start with robust screen-space/planar options and add hardware ray tracing only as an optional feature tier.
- Temporal anti-aliasing and selected post-processing with quality settings.

## Milestone 1.1 — Atmosphere, clouds and weather

- Physically coherent clear-sky scattering and blue daytime sky.
- Solar elevation, sunset, sunrise and moon/night cycle.
- Exposure adaptation and night luminance targets that prevent a day-bright night sky.
- Independent controls for fog density, cloud coverage, humidity, precipitation and exposure.
- Weather fields with gradual transitions rather than abrupt color swaps.
- Port the available Phase 4.2 cloud-density, noise-volume and ray-marching reference to Vulkan resource management.
- Temporal accumulation, shadowing and multiple-scattering approximations for volumetric clouds.
- Low/medium/high/ultra quality tiers, memory budgets and performance telemetry.

## Milestone 1.2 — Runtime and production tools

- Physics integration and collision debugging.
- Skeletal animation and animation state tooling.
- Audio sources, spatial audio and mixers.
- Script editor and runtime with safe reload and debugging.
- Profiler, GPU timings, memory reports and project build/package pipeline.

## Quality and validation gates

Every milestone must pass:
1. Windows x64 compile and link in CI.
2. Automated unit/integration tests for its data and resource lifetime.
3. Vulkan validation-layer checks on a supported development machine.
4. Visual test scenes at multiple resolutions and viewport aspect ratios.
5. Performance and memory measurements on more than one GPU tier.

The baseline should remain usable without hardware ray tracing. Advanced effects can scale up on high-end GPUs, but should degrade gracefully on more modest hardware.

## Current limitation

CI compilation does not prove correct visual output. Grid visibility, camera behavior, imported materials, lighting, cloud appearance and performance must be inspected in the running editor on physical PC hardware before being marked visually complete.
