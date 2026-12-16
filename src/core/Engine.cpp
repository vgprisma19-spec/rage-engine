#include "core/Engine.hpp"
#include <iostream>
#include <algorithm>
#include <unordered_set>
#include <glm/gtx/norm.hpp>

#include <GLFW/glfw3.h>
namespace rage {
Engine::~Engine(){shutdown();}
bool Engine::initialize(){
 if(!window_.create("RAGE Engine | PC Editor",1600,900))return false;
 std::string crashError;
 if(!crashReporter_.install("CrashDumps",&crashError)){
  std::cerr<<"Crash dump reporter unavailable: "<<crashError<<'\\n';
 }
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
 clock_.reset();
 while(!window_.shouldClose()){
  window_.pollEvents();
  const float dt=clock_.tick();
  input_.poll(window_.nativeHandle());
  if(input_.keyPressed(GLFW_KEY_ESCAPE)){
   glfwSetWindowShouldClose(window_.nativeHandle(),GLFW_TRUE);
  }
  {
   ScopedProfileSample simulationSample(profiler_,"Engine Simulation");
   std::unordered_set<std::uint64_t> activePhysicsEntities;
   for(const auto& entity : scene_.entities()){
    if(!entity.rigidBody) continue;
    activePhysicsEntities.insert(entity.id);
    auto handleIt=physicsBodies_.find(entity.id);
    if(handleIt==physicsBodies_.end()){
     RigidBody3D body;
     body.position=scene_.worldPosition(entity.id);
     body.velocity=entity.rigidBody->velocity;
     body.mass=entity.rigidBody->mass;
     body.radius=entity.rigidBody->radius;
     body.restitution=entity.rigidBody->restitution;
     body.dynamic=entity.rigidBody->dynamic;
     const auto handle=physics_.createSphere(body);
     handleIt=physicsBodies_.emplace(entity.id,handle).first;
    }else if(auto* body=physics_.body(handleIt->second)){
     const glm::vec3 scenePosition=scene_.worldPosition(entity.id);
     if(glm::length2(scenePosition-body->position)>0.0004F){
      body->position=scenePosition;
     }
     body->mass=std::max(entity.rigidBody->mass,0.001F);
     body->radius=std::max(entity.rigidBody->radius,0.001F);
     body->restitution=std::clamp(entity.rigidBody->restitution,0.0F,1.0F);
     body->dynamic=entity.rigidBody->dynamic;
     body->velocity=entity.rigidBody->velocity;
    }
   }
   for(auto it=physicsBodies_.begin();it!=physicsBodies_.end();){
    if(!activePhysicsEntities.contains(it->first)){
     physics_.destroyBody(it->second);
     it=physicsBodies_.erase(it);
    }else ++it;
   }
   physics_.step(dt);
   for(const auto& [entityId,handle] : physicsBodies_){
    const auto* body=physics_.body(handle);
    Entity* entity=scene_.findEntity(entityId);
    if(!body || !entity || !entity->rigidBody) continue;
    if(entity->parentId==0){
     entity->transform.position=body->position;
    }else{
     const glm::mat4 parentInverse=glm::inverse(scene_.worldMatrix(entity->parentId));
     entity->transform.position=glm::vec3(parentInverse*glm::vec4(body->position,1.0F));
    }
    entity->rigidBody->velocity=body->velocity;
   }
   scripts_.update(dt);
  }
  graphics_.beginEditorFrame();
  editor_.render(scene_,graphics_.camera());
  const Entity* selected=scene_.findEntity(editor_.selectedEntity());
  const glm::vec3 focusPoint=selected?scene_.worldPosition(selected->id):glm::vec3(0.0F);
  const auto instances=scene_.renderInstances();
  if(!graphics_.drawFrame(window_.nativeHandle(),window_.consumeFramebufferResized(),dt,
                          editor_.viewportHovered(),editor_.viewportAspect(),editor_.viewportRect(),
                          focusPoint,instances,editor_.exposureEv())){
   std::cerr<<"The Vulkan frame loop reported a fatal error.\\n";break;}
 }
 graphics_.waitIdle();
}
void Engine::shutdown(){
  graphics_.shutdown();
  crashReporter_.uninstall();
  audio_.stop();
  for(const auto& [entityId,handle] : physicsBodies_){ (void)entityId; physics_.destroyBody(handle); }
  physicsBodies_.clear();
  jobs_.waitIdle();
  jobs_.shutdown();
  resources_.clear();
  window_.destroy();
  initialized_=false;
}
} // namespace rage
