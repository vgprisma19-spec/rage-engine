# RAGE PC Edition 0.7 — Viewport Foundation

## Implemented in source

- Editor publishes the viewport rectangle in framebuffer pixels, accounting for ImGui framebuffer scaling.
- Vulkan viewport and scissor are set to that rectangle, so 3D scene geometry is rendered only in the central scene view.
- The scene projection uses the viewport aspect ratio.
- The ground grid is generated as 3D triangle geometry and uploaded through the existing staging/device-local buffer path.
- Grid major lines are emphasized at regular intervals.
- X, Y and Z world axes use red, green and blue respectively.
- Existing free-look, orbit, pan, wheel zoom and focus navigation remain integrated.
- Click-to-select ray picking against transformed visible cube primitives.
- Selected cube outline and interactive Move, Rotate and Scale axis gizmos.
- Ctrl+Z / Ctrl+Y undo and redo for gizmo transform edits.

## Remaining Editor Foundation work

- Plane/center gizmo handles, precise rotation constraints and world/local space toggle.
- General mesh picking and selection highlighting for imported assets.
- Undo/redo for Inspector edits and entity create/delete/reparent operations.
- Transform snapping and grid settings UI.
- View orientation cube and orthographic camera modes.
- Full parent/child hierarchy and drag/drop.
- Undo/redo.
- Asset importers, materials, PBR, shadows, reflections, atmosphere and volumetric clouds.

## Validation

The source must pass the Windows x64 GitHub Actions build. The resulting editor still requires visual testing on a physical Windows PC with a Vulkan-capable GPU. CI success only verifies configuration, shader compilation, C++ compilation/linking and artifact packaging; it does not verify viewport appearance or frame performance.
