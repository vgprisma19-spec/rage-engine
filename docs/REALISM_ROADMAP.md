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
- Advanced center/plane gizmo constraints and improved rotation interaction; basic plane handles are now functional.
- FBX/glTF import and material extraction; the current real imported-mesh path is OBJ.
- Undo/redo for future reparenting and component operations; Inspector and entity create/delete history are now functional.
- Grid visibility, grid spacing and snapping controls.
- Viewport orientation widget and camera projection options.
- Hierarchy parenting and drag/drop.
- Undo/redo command history.

## Milestone 0.8 — Scene and component architecture

### Implemented in the PC branch
- Explicit optional Mesh Renderer, Material, Camera and Directional Light components alongside Transform.
- Parent/child relationships through stable entity IDs, with drag-and-drop hierarchy editing.
- Recursive local-to-world transform evaluation for rendering, picking, outlines and camera focus.
- Reparenting preserves the entity's world transform and rejects self-parenting/cycles.
- Deleting a parent reparents its children to the removed entity's parent while preserving their world transforms.
- Scene format version 3 serializes parents and component properties, while loading scene versions 1 and 2 for migration.
- Inspector can add/remove core components and edit their initial properties.
- Scene-snapshot undo/redo covers hierarchy edits and component operations.

### Remaining in 0.8
- Parent/child operations for multi-selection and advanced reparent UX.
- Point/spot light components, environment and material components.
- Script component registration and runtime execution.
- Autosave and recovery for interrupted editing sessions.

## Milestone 1.0 — Asset pipeline

- Import pipeline for FBX, OBJ and glTF 2.0.
- Texture import for common SDR image formats and HDR environment images.
- Material extraction and creation, including glTF metallic-roughness properties.
- Asset identity, dependency tracking, cache, reimport and actionable error messages.
- Asynchronous import and GPU upload so large assets do not block the editor.
- Validate import/export round-trips with sample assets and corrupted-file tests.

## Milestone 1.1 — High-realism rendering

### Implemented in RAGE PC 0.10
- Per-swapchain-image floating-point HDR scene targets with a supported R16F/R32F format choice.
- Dedicated scene and presentation render passes, with a fullscreen ACES fitted tone-mapping pass.
- One camera-centered directional shadow map (2048×2048), a depth-only shadow pipeline and manual 3×3 PCF filtering in PBR/Toon.
- Editor UI is rendered after the scene tone-mapping pass.

### Remaining
- Metallic-roughness PBR material model.
- Tangent space, normal maps, roughness/metallic/ambient-occlusion and emissive maps.
- Automatic/manual exposure controls, temporal exposure adaptation and broader color management; the initial HDR target and ACES fitted tone mapper are implemented.
- Image-based lighting using environment maps and prefiltered specular data.
- Directional, point and spot lights.
- Cascaded directional shadow maps, stabilized shadow frusta, configurable map resolution and filtered point/spot-light shadows; current implementation has one camera-centered 2048×2048 directional map with 3×3 PCF.
- Reflection pipeline: start with robust screen-space/planar options and add hardware ray tracing only as an optional feature tier.
- Temporal anti-aliasing and selected post-processing with quality settings.

## Milestone 1.2 — Atmosphere, clouds and weather

- Physically coherent clear-sky scattering and blue daytime sky.
- Solar elevation, sunset, sunrise and moon/night cycle.
- Exposure adaptation and night luminance targets that prevent a day-bright night sky.
- Independent controls for fog density, cloud coverage, humidity, precipitation and exposure.
- Weather fields with gradual transitions rather than abrupt color swaps.
- Port the available Phase 4.2 cloud-density, noise-volume and ray-marching reference to Vulkan resource management.
- Temporal accumulation, shadowing and multiple-scattering approximations for volumetric clouds.
- Low/medium/high/ultra quality tiers, memory budgets and performance telemetry.

## Milestone 1.3 — Runtime and production tools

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

## Open-world runtime direction

The open-world requirements belong to systems that consume the scene and asset architecture but must not be coupled to the renderer:
- **World streaming:** cell/sector manifests, spatial indexes, async disk-to-CPU loading, GPU residency budgets, prioritization by camera/player distance and predictable unload fences.
- **Traffic and crowds:** lightweight simulation agents, LOD tiers, deterministic scheduling, navigation/road graphs and event-driven behavior; only nearby agents receive full animation/physics.
- **Vehicle physics:** a dedicated physics layer for suspension, tire forces, traction, collision shapes and vehicle-specific constraints, independently testable from rendering.
- **Combat and wanted response:** gameplay modules for perception, cover queries, factions, ballistic simulation and police response state machines.
- **Missions/economy/persistence:** data-driven quest graphs, inventories, world-state save data and transactional save versioning.
These are roadmap systems, not implemented in the current 0.10 renderer milestone.
