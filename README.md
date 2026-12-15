# RAGE Engine — PC Edition 0.2

New direction: native Windows 10/11 x64 desktop engine, prioritizing high visual fidelity with practical performance.

This branch starts the PC architecture as a clean C++20/Vulkan foundation. The previous Android/Kotlin project remains in the main branch as a historical reference while the desktop port is developed here. Android code is not part of the PC build.

## Current milestone — PC 0.2 Vulkan Renderer

- C++20 and CMake project structure.
- GLFW desktop window using a no-API surface.
- Vulkan 1.2 instance, Windows presentation surface, GPU selection, and logical-device initialization.
- Swapchain, image views, render pass, graphics pipeline, framebuffers, command buffers, and frame synchronization.
- Window resize/minimize recovery.
- First shader-driven triangle draw, proving the graphics queue and presentation path.
- Build packaging copies SPIR-V shaders into a `shaders/` folder next to `RAGEEditor.exe`; runtime loading is independent of the build machine's absolute paths.
- Dockable editor UI, mesh rendering, depth buffer, frame graph, and 3D scene viewport are still upcoming.

## Requirements

- Windows 10/11 x64.
- Visual Studio 2022 with Desktop development with C++.
- CMake 3.24+.
- Vulkan SDK 1.2+ and a Vulkan-capable graphics driver.
- Internet access on first configure to fetch GLFW 3.4.

## Build

Run from a Visual Studio 2022 Developer PowerShell:

    cmake --preset windows-x64-release
    cmake --build --preset build-release
    .\out\build\windows-x64-release\Release\RAGEEditor.exe

Keep the generated `shaders` folder beside `RAGEEditor.exe` when moving or packaging the executable.

## Architecture direction

    RAGE/
      src/core       Engine lifecycle
      src/platform   Windows window and input
      src/render     Vulkan device, swapchain, frame graph
      src/scene      Entity/component scene model (planned)
      src/assets     Asset import and cache (planned)
      src/editor     Editor UI and viewport (planned)
      src/atmosphere Weather and volumetric cloud renderer (planned)
      assets         Engine content
      docs           Architecture and technical notes

## Graphics roadmap

1. PC 0.1 Foundation: desktop window, Vulkan instance, surface, and GPU selection.
2. **PC 0.2 Renderer (current):** swapchain, synchronization, command buffers, resize handling, and first shader draw.
3. PC 0.3 Renderer hardening: validation layers, depth buffer, frame graph, GPU timing, and robust device/swapchain recovery.
4. PC 0.4 Editor: dockable workspace, hierarchy, inspector, asset browser, viewport.
5. PC 0.5 Scene and PBR: transforms, mesh/material pipeline, glTF import, physically based shading.
6. PC 0.6 Atmosphere port: port the existing Perlin-Worley volumes, Nubis-inspired cloud density, weather and thermodynamic fields from the Android reference to desktop GLSL/Vulkan.
7. PC 0.7 High-end lighting: cascaded shadows, image-based lighting, volumetric lighting, temporal reconstruction, optional hardware ray tracing.

## Performance principles

- Scalable Low / Medium / High / Ultra quality tiers with frame-time budgets.
- Optional hardware features with fallbacks; no mandatory ray tracing.
- Async asset loading and explicit GPU resource lifetime.
- Dynamic resolution and temporal accumulation where beneficial.
- Baseline rendering must work on mainstream Vulkan GPUs.

This is an architectural bootstrap, not a finished engine. The next implementation step is PC 0.3: renderer hardening, a depth buffer, and the first camera-controlled 3D scene.
