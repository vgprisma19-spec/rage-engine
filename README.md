# RAGE Engine — PC Edition

New direction: native Windows 10/11 x64 desktop engine, prioritizing high visual fidelity with practical performance.

This branch starts the PC architecture as a clean C++20/Vulkan foundation. The previous Android/Kotlin project remains in the main branch as a historical reference while the desktop port is developed here. Android code is not part of the PC build.

## Current milestone — PC 0.1 Foundation

- C++20 and CMake project structure.
- GLFW desktop window using a no-API surface.
- Vulkan 1.2 instance, Windows presentation surface, GPU selection, and logical-device initialization.
- Swapchain rendering, frame graph, editor UI, and scene viewport are not complete yet.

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

1. PC 0.1 Foundation: desktop window, Vulkan instance, surface, GPU selection.
2. PC 0.2 Renderer: swapchain, frame synchronization, command buffers, resize handling, validation layers.
3. PC 0.3 Editor: dockable workspace, hierarchy, inspector, asset browser, viewport.
4. PC 0.4 Scene and PBR: transforms, mesh/material pipeline, glTF import, physically based shading.
5. PC 0.5 Atmosphere port: port the existing Perlin-Worley volumes, Nubis-inspired cloud density, weather and thermodynamic fields from the Android reference to desktop GLSL/Vulkan.
6. PC 0.6 High-end lighting: cascaded shadows, image-based lighting, volumetric lighting, temporal reconstruction, optional hardware ray tracing.

## Performance principles

- Scalable Low / Medium / High / Ultra quality tiers with frame-time budgets.
- Optional hardware features with fallbacks; no mandatory ray tracing.
- Async asset loading and explicit GPU resource lifetime.
- Dynamic resolution and temporal accumulation where beneficial.
- Baseline rendering must work on mainstream Vulkan GPUs.

This is an architectural bootstrap, not a finished engine. The next implementation step is the Vulkan swapchain and a rendered viewport.
