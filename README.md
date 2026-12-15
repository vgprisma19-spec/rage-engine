# RAGE Engine — PC Edition 0.6

RAGE is being rebuilt as a native Windows game engine and desktop editor. The PC runtime, editor, scene model and rendering systems are designed around C++20 and Vulkan rather than copying the Android runtime.

## Editor workspace

- Native Windows 10/11 x64 application using C++20, CMake, GLFW and Vulkan 1.2+.
- Dear ImGui interface with a dark purple theme.
- Workspace tabs for Objects, Scripts, Scene, Lights, UI, Effects, Audio and Config.
- Inspector controls for object name, movement, rotation, scale and visibility.
- Content Browser tabs for Textures, Models, Scripts and Presets.
- The ADD action opens the selected asset folder in Windows Explorer.
- Versioned .ragescene JSON save/load.
- Scene camera supports free-fly, orbit, pan, zoom and focus.

## Viewport controls

- **W / A / S / D:** move the scene camera while the viewport is hovered.
- **Q / E:** move down / up.
- **Right mouse + mouse movement:** look around.
- **W / A / S / D:** move while navigating the scene.
- **Middle mouse drag:** orbit around the current focus point.
- **Shift + middle mouse drag:** pan the camera.
- **Mouse wheel:** zoom toward or away from the focus point.
- **F:** focus the selected scene object.
- **Left Ctrl:** move faster.
- **Left Shift:** descend slowly when not panning.

Camera input is active only while the pointer is over the viewport. Text fields and other editor controls retain their own keyboard focus.

## Build requirements

Windows 10/11 x64, Visual Studio 2022 with Desktop C++, CMake 3.24+, Vulkan SDK 1.2+ and a Vulkan-capable GPU driver. Internet access on first configure fetches GLFW, GLM, Dear ImGui and nlohmann/json.

    cmake --preset windows-x64-release
    cmake --build --preset build-release
    .\out\build\windows-x64-release\Release\RAGEEditor.exe

Keep the generated shaders folder beside RAGEEditor.exe.

## Current limitations

This is an editor and rendering foundation, not a finished engine. Mesh rendering still uses the starter cube geometry for mesh entities. The Content Browser indexes files and opens asset folders; native importers are not implemented yet. The Scripts, UI, Effects, Audio and Config tabs are organizational placeholders. Transform gizmos, drag-and-drop, undo/redo, model import, material authoring, PBR, image-based lighting, shadow maps, physics, audio runtime, animation, sky/atmosphere and volumetric clouds are not complete.

The mobile Phase 4.2 package is a reference for the atmosphere/cloud subsystem only. It contains Android/OpenGL ES source references and noise-volume data; desktop rendering must be reimplemented with Vulkan resources and validated on PC hardware.

## Sky and weather acceptance criteria

- A clear daytime sky must be blue by default, not gray or fog-like.
- Gray skies must be driven by cloud coverage and weather state, not a broken global fog setting.
- Night exposure must become genuinely dark, not retain daytime brightness.
- Fog density, cloud density, sun elevation and exposure must be independent controls.
- The baseline renderer must work without hardware ray tracing; optional high-end GPU features can be added as quality tiers.
