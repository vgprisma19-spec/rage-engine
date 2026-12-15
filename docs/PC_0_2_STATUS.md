# PC 0.2 — Renderer milestone

## Implemented in this branch

- Vulkan 1.2 instance, surface, GPU/queue selection and logical device.
- Swapchain format/present-mode selection and recreation when the framebuffer changes size.
- Swapchain image views, render pass, graphics pipeline and framebuffers.
- GLSL shader compilation to SPIR-V as part of the CMake build.
- Two frames in flight with image-available/render-finished semaphores and fences.
- First triangle draw using `gl_VertexIndex`; no vertex buffer is needed for this bootstrap test.

## Automated build

The Windows workflow downloads the current x64 Vulkan SDK installer using LunarG's published version metadata, installs the SDK silently, configures the Visual Studio x64 preset, builds Release, and uploads the executable plus SPIR-V shader files.

A successful CI build proves compilation and linking only. Runtime presentation still needs a Windows PC with a Vulkan-capable driver for visual validation.

## Known scope limits

- The current draw is a renderer bring-up test, not a 3D scene renderer.
- No depth buffer, textures, material system, camera, mesh import, editor panels, or cloud port yet.
- Validation layers and GPU timing are planned for the next hardening pass.
