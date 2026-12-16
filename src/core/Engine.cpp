#include "core/Engine.hpp"
#include <chrono>
#include <iostream>
namespace rage {
Engine::~Engine(){shutdown();}
bool Engine::initialize(){
 if(!window_.create("RAGE Engine | PC Editor",1600,900))return false;
 if(!graphics_.initialize(window_.nativeHandle())){
  std::cerr<<"Vulkan renderer initialization failed. Check the Vulkan SDK and GPU driver.\n";return false;}
 if(!editor_.initialize()){std::cerr<<"RAGE editor workspace initialization failed.\n";return false;}
 scene_.createEntity("Cube",EntityKind::Mesh);
 scene_.createEntity("Directional Light",EntityKind::DirectionalLight);
 initialized_=true;
 std::cout<<"RAGE Engine PC workspace initialized. Vulkan device: "<<graphics_.deviceName()<<'\n';
 std::cout<<"Editor: Hierarchy, Inspector, Content Browser and RAGE Scene serialization.\n";
 return true;
}
void Engine::run(){
 if(!initialized_)return;
 using Clock=std::chrono::steady_clock;auto previous=Clock::now();
 while(!window_.shouldClose()){
  window_.pollEvents();const auto now=Clock::now();
  const float dt=std::chrono::duration<float>(now-previous).count();previous=now;
  graphics_.beginEditorFrame();editor_.render(scene_,graphics_.camera());
  const Entity* selected=scene_.findEntity(editor_.selectedEntity());
  const glm::vec3 focusPoint=selected?scene_.worldPosition(selected->id):glm::vec3(0.0F);
  const auto instances=scene_.renderInstances();
  if(!graphics_.drawFrame(window_.nativeHandle(),window_.consumeFramebufferResized(),dt,
                          editor_.viewportHovered(),editor_.viewportAspect(),editor_.viewportRect(),focusPoint,instances,editor_.exposureEv())){
   std::cerr<<"The Vulkan frame loop reported a fatal error.\n";break;}
 }
 graphics_.waitIdle();
}
void Engine::shutdown(){graphics_.shutdown();window_.destroy();initialized_=false;}
} // namespace rage
