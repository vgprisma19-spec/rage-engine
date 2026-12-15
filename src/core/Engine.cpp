#include "core/Engine.hpp"

#include <iostream>

namespace rage {

Engine::~Engine() {
  shutdown();
}

bool Engine::initialize() {
  if (!window_.create("RAGE Engine | PC Edition", 1600, 900)) {
    return false;
  }

  if (!graphics_.initialize(window_.nativeHandle())) {
    std::cerr << "Vulkan renderer initialization failed. "
                 "Check the Vulkan SDK and GPU driver.\n";
    return false;
  }

  initialized_ = true;
  std::cout << "RAGE PC Edition 0.2 initialized. Vulkan device: "
            << graphics_.deviceName() << '\n';
  return true;
}

void Engine::run() {
  if (!initialized_) return;

  while (!window_.shouldClose()) {
    window_.pollEvents();
    if (!graphics_.drawFrame(window_.nativeHandle(),
                             window_.consumeFramebufferResized())) {
      std::cerr << "The Vulkan frame loop reported a fatal error.\n";
      break;
    }
  }

  graphics_.waitIdle();
}

void Engine::shutdown() {
  graphics_.shutdown();
  window_.destroy();
  initialized_ = false;
}

} // namespace rage
