# RAGE PC Edition 0.8 — Scene Components and Hierarchy

## Implemented in source
- Transform component with local position, rotation and scale.
- Optional Mesh Renderer, PBR-ready Material, Camera and Directional Light components.
- Drag-and-drop hierarchy with root entities, parent/child relationships and an Unparent command.
- Cycle prevention and self-parent validation.
- Reparenting preserves world transform by converting through the new parent's inverse world matrix.
- Deleting a parent promotes its direct children to the deleted entity's parent and preserves their world transforms.
- Recursive world matrices drive render instances, triangle picking, selection bounds, gizmo pivots and camera focus.
- Scene file format version 3 stores parent IDs and component properties, while version 1 and 2 files remain loadable.
- Inspector adds/removes the core components and edits their initial properties, including metallic, roughness, base color, AO, emissive and texture paths.
- Material values are stored in scene files but are not yet used by the Vulkan shading pipeline.
- Undo/redo includes hierarchy and component operations.
- Free-fly camera uses WASD; E/Q vertical; Shift sprint; Ctrl precision; right mouse look; middle mouse orbit; Shift+middle pan; wheel zoom; F focus.

## Asset status
- Wavefront OBJ import remains the implemented imported-mesh format.
- FBX, glTF, MTL material extraction and texture assignment remain future asset-pipeline work.

## Validation boundary
Windows CI verifies compilation/linking and artifact packaging. Reparenting with non-uniform parent scale, component editing and free-fly behavior should still be checked interactively in the Windows Vulkan editor.
