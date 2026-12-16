# RAGE Engine — PC Edition 0.10 (HDR, Shadows and ACES)

RAGE is an independent native Windows game-engine project inspired by the ambition of large open-world rendering technology. Its PC runtime and editor are being designed around C++20 and Vulkan. The goal is a scalable high-realism renderer, not a mobile renderer stretched to a desktop window.

## Current editor foundation

- Native Windows 10/11 x64 application using C++20, CMake, GLFW and Vulkan 1.2+.
- Dear ImGui editor with a dark purple theme.
- Workspace tabs for Objects, Scripts, Scene, Lights, UI, Effects, Audio and Config.
- Entity component model: Transform, optional Mesh Renderer, PBR-ready Material, Camera and Directional Light components.
- Drag-and-drop parent/child hierarchy with cycle prevention and world-transform preservation on reparent.
- Recursive world transforms for rendering, selection outlines, picking and camera focus.
- Inspector controls for entity identity, local transform, visibility and component properties, including base color, metallic, roughness, AO, emissive and texture references.
- Content Browser categories for Textures, Models, Scripts and Presets.
- Versioned .ragescene scene save/load (format v4).
- Data-driven Render Graph that validates resource dependencies and schedules frame passes.
- Per-entity, per-frame Vulkan uniform descriptors for material and lighting data.
- Per-material shading selection: direct-lit PBR, three-band Toon and Unlit.
- Scene directional-light data is passed to the draw pipeline.
- Per-swapchain-image floating-point HDR color targets (`R16G16B16A16_SFLOAT`, with an `R32G32B32A32_SFLOAT` fallback).
- Separate HDR scene and presentation render passes; the HDR scene is sampled by a fullscreen ACES fitted tone-mapping pass.
- Directional shadow depth pass with a 2048×2048 map, light-space transforms and manual 3×3 PCF filtering for PBR and Toon shading.
- Editor UI is composited after tone mapping so ImGui colors are not tone-mapped with the 3D scene.
- Free-fly, orbit, pan, focus and wheel-zoom camera navigation.
- Scene rendering is clipped to the editor viewport's actual framebuffer rectangle.
- Procedural 3D ground grid and colored world axes (X red, Y green, Z blue).
- Click-to-select picking against transformed instances of the current unit-cube mesh, including object rotation and scale.
- Selected-object bounds outline and interactive Move / Rotate / Scale axis and XY/XZ/YZ plane handles.
- World and Local transform spaces; snapping controls for translation, rotation and scale.
- Ctrl+Z / Ctrl+Y scene history for gizmo transforms, Inspector edits, entity creation/deletion and OBJ imports.
- Native Windows OBJ import, GPU mesh buffers, triangle-accurate viewport picking and scene reload.

## Viewport controls

- **W / A / S / D:** free-fly forward, left, backward and right while the pointer is over the Scene Viewport.
- **E / Q:** fly vertically up / down.
- **Hold right mouse button + move mouse:** look around in free-fly mode; release right mouse to return the cursor.
- **Middle mouse drag:** orbit around the current focus point.
- **Shift + middle mouse drag:** pan the camera and focus point together.
- **Mouse wheel:** zoom toward or away from the focus point; while right mouse is held, it dollies the free camera.
- **F:** focus the selected entity, using its world position (including its parents).
- **Left Shift:** accelerate free-fly movement (3×) when the middle mouse button is not held.
- **Left Ctrl:** precision movement (0.25×) when the middle mouse button is not held.
- Keyboard flight is enabled while the Scene Viewport is hovered; click the viewport before using WASD.

## Selection, transform tools and model import

- Click a visible mesh in the viewport to select it; click empty space to clear selection.
- **MOVE / ROTATE / SCALE** choose the active transform tool.
- Drag red X, green Y or blue Z axis handles, or the XY/XZ/YZ plane handles.
- **WORLD / LOCAL** switches gizmo orientation between global axes and the selected object's rotation basis.
- Enable **SNAP** to quantize translation, rotation or scale using the visible step value.
- The Inspector remains synchronized with the selected entity's transform.
- **Ctrl+Z / Ctrl+Y:** undo / redo gizmo edits, Inspector edits, entity create/delete and OBJ import operations.
- **Material → Shading Model:** choose PBR, TOON or UNLIT for each mesh.
- In Content Browser → MODELS, choose **IMPORT OBJ** to copy a Wavefront OBJ into `Assets/Models` and create a scene entity.
- Imported OBJ meshes are rendered with dedicated Vulkan vertex/index buffers and selected by ray/triangle intersection.

This milestone imports Wavefront OBJ geometry (positions, normals and polygon faces triangulated on import). FBX, glTF, MTL material extraction and texture assignment are not supported yet. The imported OBJ asset path is stored in the scene file and reloaded when the scene is opened.

## Build requirements

Windows 10/11 x64, Visual Studio 2022 with Desktop C++, CMake 3.24+, Vulkan SDK 1.2+ and a Vulkan-capable GPU driver. Internet access on first configure fetches GLFW, GLM, Dear ImGui and nlohmann/json.

    cmake --preset windows-x64-release
    cmake --build --preset build-release
    .\out\build\windows-x64-release\Release\RAGEEditor.exe

Keep the generated shaders folder beside RAGEEditor.exe.

## Development roadmap

1. **Scene/components foundation:** Transform, Mesh Renderer, Camera and Directional Light components; parent/child transforms and versioned scene serialization.
2. **Asset pipeline:** extend OBJ with FBX, glTF 2.0, texture and material import, caching and safe error reporting.
3. **Render Graph and shading:** HDR scene targets, directional shadow pass and ACES tone mapping are now in 0.10; next add outlines, transparency, compute effects and per-camera render settings.
4. **Lighting and post-processing:** image-based lighting, global illumination, reflections, bloom, depth of field, exposure controls and color grading.
5. **Atmosphere and weather:** physically-based blue daytime sky, physically dark night exposure, fog controls, dynamic weather and the RAGE volumetric-cloud system.
6. **Open-world runtime:** world-cell streaming, asynchronous asset residency, physics/vehicle simulation, AI crowds/traffic, missions, inventory and persistence.

## Honest implementation status

The current forward Vulkan path now consumes per-entity material and directional-light data. PBR uses a direct-light Cook-Torrance/GGX BRDF approximation with a small ambient term; it does not yet include image-based lighting or global illumination. Toon uses three hard diffuse bands, and Unlit bypasses direct lighting. The 0.10 frame graph schedules a directional shadow pass, opaque geometry into floating-point HDR color/depth targets, ACES fullscreen tone mapping, then the editor overlay in the presentation pass. The graph still does not own a general transient-resource allocator or automatic Vulkan barrier compiler.

Material texture paths are stored but texture loading/sampling is not implemented. The current shadow implementation is one camera-centered directional map (2048×2048) with 3×3 PCF; cascaded shadows and point/spot-light shadows remain future work. There is no automatic exposure, IBL, GI, reflections, bloom, depth of field, outlines, transparency, sky, weather or volumetric clouds yet. The OBJ importer is implemented; FBX, glTF and MTL extraction are not. The component and parent/child scene foundation remains independent of visual style. Scripts, UI, Effects, Audio and Config tabs are organizational placeholders.

The mobile Phase 4.2 graphics archive is a reference for porting the atmosphere/cloud subsystem. It is not the complete old mobile editor and its Android/OpenGL ES runtime is not reused as the PC renderer.

## Rendering principles

- Clear daytime sky must be blue; gray overcast must be driven by actual cloud/weather state rather than an accidental global fog effect.
- Night exposure must become genuinely dark.
- Fog, cloud coverage, sun elevation and exposure must be independent controls.
- The default renderer must not require hardware ray tracing. Advanced GPU features can be optional quality tiers.
- Each milestone must pass a Windows build; visual quality must also be checked in a real Vulkan runtime on PC hardware.
