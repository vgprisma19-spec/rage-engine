#pragma once
#include "scene/Scene.hpp"
#include <cstdint>
#include <string>
namespace rage {
class EditorLayer final {
public:
 bool initialize();
 void render(Scene& scene);
 [[nodiscard]] bool viewportHovered() const{return viewportHovered_;}
 [[nodiscard]] float viewportAspect() const{return viewportAspect_;}
 [[nodiscard]] const glm::vec4& viewportRect() const{return viewportRect_;}
 [[nodiscard]] std::uint64_t selectedEntity() const{return selectedEntity_;}
private:
 void renderToolbar(Scene&);void renderHierarchy(Scene&,float,float);
 void renderInspector(Scene&,float,float,float);void renderViewport(float,float,float,float);
 void renderContentBrowser(float,float,float,float);void saveScene(const Scene&);void loadScene(Scene&);
 std::uint64_t selectedEntity_{0};
 std::string statusMessage_{"Workspace ready"};
 std::string scenePath_{"Assets/Scenes/Main.ragescene"};
 int activeAssetTab_{0};
 float viewportAspect_{16.0F/9.0F};
 glm::vec4 viewportRect_{0.0F};
 bool viewportHovered_{false},initialized_{false};
};
} // namespace rage
