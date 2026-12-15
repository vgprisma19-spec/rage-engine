# RAGE Engine — PC Edition 0.3

Native Windows 10/11 x64 engine foundation, written in C++20 with Vulkan. The current priority is high visual fidelity with sensible performance scaling.

The desktop project lives on the `pc-edition` branch. The earlier Android project remains isolated on `main` as a historical reference; it is not part of this Windows build.

## Current milestone — PC 0.3: First 3D Scene

- C++20, CMake, GLFW 3.4, GLM 1.0.1, Vulkan 1.2+.
- Native resizable Windows window and Vulkan surface/device selection.
- Swapchain, image views, render pass, graphics pipeline, framebuffers, command buffers, semaphores and fences.
- Swapchain resize/minimize recovery, including depth attachment recreation.
- Per-swapchain-image depth images and Vulkan depth testing.
- Indexed 3D cube mesh with per-vertex color.
- Perspective camera with delta-time-based movement and right-mouse look.
- GLSL shader compilation to SPIR-V; runtime shader files are packaged beside `RAGEEditor.exe`.

## Controls

- **W / A / S / D:** move the camera.
- **Q / E:** move down / up.
- **Hold right mouse button:** look around.
- **Left Shift:** descend more slowly.

## Requirements

- Windows 10/11 x64.
- Visual Studio 2022 with the Desktop development with C++ workload.
- CMake 3.24+.
- Vulkan SDK 1.2+ and a Vulkan-capable graphics driver.
- Internet access on the first configure to fetch GLFW and GLM.

## Build

Run from a Visual Studio 2022 Developer PowerShell:

    cmake --preset windows-x64-release
    cmake --build --preset build-release
    .\out\build\windows-x64-release\Release\RAGEEditor.exe

Keep the generated `shaders` folder beside `RAGEEditor.exe` when moving or packaging the executable.

## Architecture direction

    RAGE/
      src/core       Engine lifecycle
      src/platform   Window and input
      src/render     Vulkan device, swapchain, depth, camera and draw pipeline
      src/scene      Entity/component scene model (planned)
      src/assets     Asset import and cache (planned)
      src/editor     Editor UI and viewport (planned)
      src/atmosphere Weather and volumetric cloud renderer (planned)
      shaders        Vulkan GLSL source
      assets         Engine content
      docs           Architecture and milestone notes

## Graphics roadmap

1. **PC 0.1 — Foundation:** native desktop window, Vulkan instance, surface and GPU selection.
2. **PC 0.2 — Presentation:** swapchain, synchronization, command buffers, resize handling and first shader draw.
3. **PC 0.3 — First 3D Scene (current):** indexed mesh, depth buffer, perspective camera and interactive free-look controls.
4. **PC 0.4 — Renderer hardening:** validation layers, device-local geometry buffers, staging uploads, GPU timing and improved diagnostics.
5. **PC 0.5 — Scene and PBR:** reusable mesh/material system, normals, physically based shading, lights and glTF import.
6. **PC 0.6 — Editor:** dockable workspace, hierarchy, inspector, asset browser and scene viewport.
7. **PC 0.7 — Atmosphere port:** move the existing Perlin–Worley volumes, Nubis-inspired cloud density and weather fields to desktop GLSL/Vulkan.
8. **PC 0.8 — Advanced lighting:** cascaded shadows, image-based lighting, volumetric lighting, temporal reconstruction and optional hardware ray tracing.

## Performance principles

- Scalable Low / Medium / High / Ultra quality tiers.
- Hardware ray tracing remains optional; the baseline renderer must work without it.
- Move frequently used geometry to device-local memory through staging buffers.
- Async asset loading and explicit GPU resource lifetime.
- Dynamic resolution and temporal accumulation when beneficial.

## Current limitations

This is a renderer prototype, not yet a complete editor or production-ready engine. The current scene contains one rotating cube with vertex colors. It does not yet have lighting, normals, PBR materials, a scene hierarchy, asset import, physics, or volumetric clouds.

CI proves the Windows x64 project compiles and packages. Actual presentation and input still need runtime validation on a Windows PC with a Vulkan-capable GPU.
