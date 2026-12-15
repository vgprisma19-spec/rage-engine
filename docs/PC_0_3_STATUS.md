# RAGE PC Edition 0.3 — First 3D Scene

## Implemented

- GLM math library for Vulkan-compatible perspective and view transforms.
- Free-look editor camera.
- WASD movement, Q/E vertical movement, right mouse button to look.
- Delta-time-based input movement to keep camera speed independent of frame rate.
- Indexed cube mesh with per-vertex color.
- Host-visible vertex and index buffers for the initial geometry path.
- Depth image, device-local depth memory, depth image views, and depth testing.
- One depth attachment per swapchain image to avoid sharing a depth target between in-flight swapchain images.
- Swapchain recreation also recreates depth attachments and framebuffers.
- Runtime shader loading from the `shaders` folder next to the executable.

## Controls

- W / A / S / D: move forward, left, backward, right.
- Q / E: move down / up.
- Hold right mouse button and move the mouse: look around.
- Left Shift: descend more slowly.

## Current limitations

- This is a 3D renderer bring-up scene with one cube, not yet the complete RAGE Editor.
- Geometry buffers are currently host-visible for simplicity; the next optimization pass should introduce device-local buffers and staging uploads.
- Lighting, normals, physically based materials, scene hierarchy, asset import, and editor panels are not implemented yet.
- Runtime display still requires a Windows PC with a Vulkan-capable driver; CI verifies build and packaging, not visual GPU behavior.
