#pragma once
#include "editor/EditorLayer.hpp"
#include "platform/Window.hpp"
#include "render/VulkanContext.hpp"
#include "scene/Scene.hpp"
namespace rage {
class Engine final {
public:
 Engine()=default; ~Engine();
 Engine(const Engine&)=delete; Engine& operator=(const Engine&)=delete;
 bool initialize(); void run(); void shutdown();
private:
 Window window_; VulkanContext graphics_; EditorLayer editor_; Scene scene_;
 bool initialized_{false};
};
} // namespace rage
