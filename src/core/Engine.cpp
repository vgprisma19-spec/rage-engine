#include "core/Engine.hpp"

#include <chrono>
#include <iostream>

namespace rage {

Engine::~Engine() {
  shutdown();
}

bool Engine::initialize() {
  if (!window_.create("RAGE Engine | PC Edition 0.4", 1600, 900)) {
    return false;
  }

  if (!graphics_.initialize(window_.nativeHandle())) {
    std::cerr << "Vulkan renderer initialization failed. Check the Vulkan SDK and GPU driver.\n";
    return false;
  }

  initialized_ = true;
  std::cout << "RAGE PC Edition 0.4 initialized. Vulkan device: "
            << graphics_.deviceName() << '\n';
  std::cout << "Camera: WASD move, Q/E down/up, hold right mouse to look.\n";
  return true;
}

void Engine::run() {
  if (!initialized_) return;

  using Clock = std::chrono::steady_clock;
  auto previousFrame = Clock::now();

  while (!window_.shouldClose()) {
    window_.pollEvents();

    const auto now = Clock::now();
    const float deltaSeconds = std::chrono::duration<float>(now - previousFrame).count();
    previousFrame = now;

    if (!graphics_.drawFrame(window_.nativeHandle(),
                             window_.consumeFramebufferResized(),
                             deltaSeconds)) {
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
