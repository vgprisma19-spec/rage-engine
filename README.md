# RAGE Engine — PC Edition 0.4

Native Windows 10/11 x64 engine foundation in C++20 and Vulkan. The current focus is high visual fidelity with practical performance scaling.

The desktop engine is maintained on the `pc-edition` branch. The older Android project remains isolated on `main` and is not part of this Windows build.

## Current milestone — PC 0.4: GPU Geometry and Directional Lighting

- C++20, CMake, GLFW 3.4, GLM 1.0.1 and Vulkan 1.2+.
- Native resizable Windows window and Vulkan surface/device selection.
- Swapchain, image views, render pass, graphics pipeline, framebuffers, command buffers, semaphores and fences.
- Per-swapchain-image depth attachments and depth testing.
- Indexed cube mesh with face normals and per-face albedo colors.
- Vertex and index data are uploaded using host-visible staging buffers into device-local GPU buffers.
- Vertex shader transforms positions and normals into world space.
- Fragment shader applies ambient plus directional diffuse lighting.
- Perspective free-look camera with WASD, Q/E and right-mouse controls.
- SPIR-V shader compilation and packaging beside `RAGEEditor.exe`.

## Controls

- **W / A / S / D:** move camera.
- **Q / E:** down / up.
- **Hold right mouse button:** look around.
- **Left Shift:** descend slowly.

## Requirements

- Windows 10/11 x64.
- Visual Studio 2022 with Desktop development with C++.
- CMake 3.24+.
- Vulkan SDK 1.2+ and a Vulkan-capable graphics driver.
- Internet access on first configure to fetch GLFW and GLM.

## Build

From a Visual Studio 2022 Developer PowerShell:

    cmake --preset windows-x64-release
    cmake --build --preset build-release
    .\out\build\windows-x64-release\Release\RAGEEditor.exe

Keep the generated `shaders` folder beside `RAGEEditor.exe`.

## Graphics roadmap

1. **0.1 Foundation:** window, Vulkan instance, surface and GPU selection.
2. **0.2 Presentation:** swapchain, synchronization, command buffers and first shader draw.
3. **0.3 First 3D scene:** indexed mesh, depth buffer and free camera.
4. **0.4 GPU geometry and lighting (current):** staging uploads, device-local vertex/index buffers, face normals and directional diffuse lighting.
5. **0.5 Shadow and PBR pipeline:** shadow maps, material parameters, roughness/metalness, specular IBL and physically based BRDF.
6. **0.6 Scene system:** reusable mesh/material components, camera entities and glTF import.
7. **0.7 Editor:** hierarchy, inspector, asset browser and scene viewport.
8. **0.8 Atmosphere:** port Perlin–Worley cloud volumes, weather fields and Nubis-inspired cloud density to desktop Vulkan.
9. **0.9 Advanced lighting:** cascaded shadows, volumetric lighting, temporal reconstruction and optional hardware ray tracing.

## Performance principles

- Frequently drawn geometry resides in device-local GPU memory.
- Quality tiers (Low / Medium / High / Ultra) will scale effects by GPU capability.
- Hardware ray tracing is optional; baseline rendering must work without it.
- Async asset loading and explicit GPU resource lifetime are planned as the asset system arrives.

## Current limitations

This remains a renderer prototype with one rotating cube, not a finished editor. The lighting is ambient plus Lambert-style directional diffuse; it is not yet a full PBR or shadow-mapping implementation. Normals are currently face normals. There is no material texture system, imported mesh pipeline, scene hierarchy, physics or volumetric atmosphere yet.

CI validates Windows x64 compilation, shader compilation and packaging. It does not validate the final image on a physical GPU; runtime presentation still requires a Windows PC with a Vulkan-capable driver.
