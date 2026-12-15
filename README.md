# RAGE Engine — PC Edition 0.5
RAGE is being rebuilt as a native Windows game engine and desktop editor. This is not an Android-to-Windows source conversion: the runtime, editor, scene model and rendering systems are being redesigned for C++20 and Vulkan.

## Editor foundation
- Native Windows 10/11 x64 application using C++20, CMake, GLFW and Vulkan 1.2+.
- Dear ImGui editor interface rendered inside the Vulkan frame.
- Scene Hierarchy with selectable mesh, empty, camera and directional-light entities.
- Inspector with editable names, transforms and visibility.
- Multiple scene entities rendered from scene transforms, replacing the hard-coded rotating cube.
- Versioned .ragescene JSON save/load.
- Initial project Assets tree and Content Browser.
- Camera controls are suspended while the editor UI captures input.

## Controls
- W/A/S/D: move the scene camera; Q/E: down/up; hold right mouse: look around; Left Shift: descend slowly.
- Use + Cube and + Empty in the Hierarchy to create objects.
- Select an object to edit its name, position, rotation, scale and visibility in the Inspector.
- Save Scene / Load Scene stores Assets/Scenes/Main.ragescene.

## Build requirements
Windows 10/11 x64, Visual Studio 2022 with Desktop C++, CMake 3.24+, Vulkan SDK 1.2+ and a Vulkan-capable GPU driver. Internet access on first configure fetches GLFW, GLM, Dear ImGui and nlohmann/json.

    cmake --preset windows-x64-release
    cmake --build --preset build-release
    .\out\build\windows-x64-release\Release\RAGEEditor.exe

Keep the generated shaders folder beside RAGEEditor.exe.

## Not complete yet
This is the first editor/scene foundation, not the finished engine. Mesh rendering currently uses the existing cube geometry for mesh entities. Camera and light kinds are represented in scene data and Inspector, but their full runtime components are still being implemented. Content Browser indexes Assets; model/material import, drag-and-drop, transform gizmos, undo/redo, PBR, shadows, physics, scripting, audio, animation and desktop atmosphere are not complete.

The mobile Phase 4.2 atmosphere package is a source reference. See docs/REBUILD_PLAN_PC.md. CI validates compilation and packaging, not visual rendering on a physical PC/GPU.
