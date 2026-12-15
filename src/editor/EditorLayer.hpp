#pragma once
#include "scene/Scene.hpp"
#include <cstdint>
#include <string>
namespace rage {
class EditorLayer final {
public: bool initialize(); void render(Scene& scene);
private:
 void renderToolbar(Scene&); void renderHierarchy(Scene&,float,float);
 void renderInspector(Scene&,float,float,float); void renderViewport(float,float,float,float);
 void renderContentBrowser(float,float,float,float); void saveScene(const Scene&); void loadScene(Scene&);
 std::uint64_t selectedEntity_{0}; std::string statusMessage_{"Workspace ready"};
 std::string scenePath_{"Assets/Scenes/Main.ragescene"}; bool initialized_{false};
};
}
