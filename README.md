# RAGE Engine — PC Edition 0.7 (Viewport Foundation)

RAGE is an independent native Windows game-engine project inspired by the ambition of large open-world rendering technology. Its PC runtime and editor are being designed around C++20 and Vulkan. The goal is a scalable high-realism renderer, not a mobile renderer stretched to a desktop window.

## Current editor foundation

- Native Windows 10/11 x64 application using C++20, CMake, GLFW and Vulkan 1.2+.
- Dear ImGui editor with a dark purple theme.
- Workspace tabs for Objects, Scripts, Scene, Lights, UI, Effects, Audio and Config.
- Inspector controls for object name, position, rotation, scale and visibility.
- Content Browser categories for Textures, Models, Scripts and Presets.
- Versioned .ragescene scene save/load.
- Free-fly, orbit, pan, focus and wheel-zoom camera navigation.
- Scene rendering is clipped to the editor viewport's actual framebuffer rectangle.
- Procedural 3D ground grid and colored world axes (X red, Y green, Z blue).
- Click-to-select picking against transformed instances of the current unit-cube mesh, including object rotation and scale.
- Selected-object outline and interactive Move / Rotate / Scale axis gizmos.
- Ctrl+Z / Ctrl+Y undo and redo for transform-gizmo operations.

## Viewport controls

- **W / A / S / D:** move the scene camera while the viewport is hovered.
- **Q / E:** move vertically down / up.
- **Right mouse + mouse movement:** look around.
- **Middle mouse drag:** orbit around the current focus point.
- **Shift + middle mouse drag:** pan the camera.
- **Mouse wheel:** zoom toward or away from the focus point.
- **F:** focus the selected scene object.
- **Left Ctrl:** move faster.
- **Left Shift:** descend slowly when not panning.

## Selection and transform tools

- Click a visible mesh in the viewport to select it; click empty space to clear selection.
- **MOVE / ROTATE / SCALE** buttons choose the active transform tool.
- Drag the red X, green Y or blue Z handle to modify the selected entity.
- The Inspector remains synchronized with the selected entity's transform.
- **Ctrl+Z / Ctrl+Y:** undo / redo the last gizmo transform.

The current ray picker tests the editor's existing unit-cube primitive in each entity's transformed local space. General imported-mesh picking and component-specific gizmos will be added with the asset pipeline and component system. Undo/redo currently records gizmo transforms; Inspector field edits and entity create/delete operations are not yet in the command history.

## Build requirements

Windows 10/11 x64, Visual Studio 2022 with Desktop C++, CMake 3.24+, Vulkan SDK 1.2+ and a Vulkan-capable GPU driver. Internet access on first configure fetches GLFW, GLM, Dear ImGui and nlohmann/json.

    cmake --preset windows-x64-release
    cmake --build --preset build-release
    .\out\build\windows-x64-release\Release\RAGEEditor.exe

Keep the generated shaders folder beside RAGEEditor.exe.

## Development roadmap

1. **Editor tools:** translate/rotate/scale gizmos, object picking, snapping, orientation widget, hierarchy parenting and undo/redo.
2. **Scene and component architecture:** versioned components, parent/child transforms, commands and robust scene serialization.
3. **Asset pipeline:** real import and processing for FBX, OBJ, glTF 2.0, textures and materials, with caching and safe error reporting.
4. **High-realism renderer:** metallic-roughness PBR, normal maps, HDR, image-based lighting, shadow maps, reflections and temporal post-processing.
5. **Atmosphere and weather:** physically-based blue daytime sky, physically dark night exposure, fog controls, dynamic weather and a Vulkan implementation of the RAGE volumetric-cloud system.
6. **Engine runtime:** physics, animation, audio, scripting runtime, profiling and project packaging.

## Honest implementation status

The grid and axes are real generated 3D geometry and the scene draw is clipped to the viewport. Transform gizmos, object picking, undo/redo, hierarchy parenting, real asset importers, PBR, shadow maps, reflections, sky, weather and volumetric clouds are not yet implemented. The Scripts, UI, Effects, Audio and Config tabs are currently organizational placeholders.

The mobile Phase 4.2 graphics archive is a reference for porting the atmosphere/cloud subsystem. It is not the complete old mobile editor and its Android/OpenGL ES runtime is not reused as the PC renderer.

## Rendering principles

- Clear daytime sky must be blue; gray overcast must be driven by actual cloud/weather state rather than an accidental global fog effect.
- Night exposure must become genuinely dark.
- Fog, cloud coverage, sun elevation and exposure must be independent controls.
- The default renderer must not require hardware ray tracing. Advanced GPU features can be optional quality tiers.
- Each milestone must pass a Windows build; visual quality must also be checked in a real Vulkan runtime on PC hardware.
