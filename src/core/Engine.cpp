#include "core/Engine.hpp"
#include <iostream>
namespace rage {
Engine::~Engine() { shutdown(); }
bool Engine::initialize() {
  if (!window_.create("RAGE Engine | PC Edition", 1600, 900)) return false;
  if (!graphics_.initialize(window_.nativeHandle())) {
    std::cerr << "Vulkan initialization failed. Install a Vulkan 1.2 driver and SDK.\n";
    return false;
  }
  initialized_ = true;
  std::cout << "RAGE PC Edition initialized. Vulkan device: " << graphics_.deviceName() << '\n';
  return true;
}
void Engine::run() {
  if (!initialized_) return;
  while (!window_.shouldClose()) {
    window_.pollEvents();
    // Swapchain, frame graph, and editor viewport arrive in the next milestone.
  }
}
void Engine::shutdown() {
  graphics_.shutdown();
  window_.destroy();
  initialized_ = false;
}
}
