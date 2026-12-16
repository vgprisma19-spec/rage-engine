#include "ai/NavGraph.hpp"
#include "assets/AssetCooker.hpp"
#include "scene/ECSRegistry.hpp"
#include "ui/UiSystem.hpp"
#include "animation/Animation.hpp"
#include "core/InputReplay.hpp"
#include "core/JobSystem.hpp"
#include "core/Time.hpp"
#include "debug/Profiler.hpp"
#include "localization/Localization.hpp"
#include "physics/PhysicsWorld.hpp"
#include "resources/ResourceManager.hpp"
#include "scripting/ScriptSystem.hpp"

#include <cstdlib>
#include <cmath>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <memory>

namespace {

#define CHECK(condition) do { \
  if (!(condition)) { \
    std::cerr << "CHECK failed: " #condition << " at " << __FILE__ << ':' << __LINE__ << '\\n'; \
    std::abort(); \
  } \
} while (false)

class CountingScript final : public rage::NativeScript {
public:
  explicit CountingScript(int& count) : count_(count) {}
  void onUpdate(float deltaSeconds) override {
    CHECK(deltaSeconds >= 0.0F);
    ++count_;
  }
private:
  int& count_;
};

struct TestPosition {
  int x{0};
};

void testEcsAndUi() {
  rage::ECSRegistry registry;
  const auto entity = registry.create();
  registry.emplace<TestPosition>(entity, TestPosition{42});
  registry.emplace<int>(entity, 9);
  assert(registry.has<TestPosition>(entity));
  assert(registry.get<TestPosition>(entity)->x == 42);
  assert(registry.view<TestPosition, int>().size() == 1);
  assert(registry.destroy(entity));
  assert(registry.view<TestPosition>().empty());

  rage::UiCanvas canvas;
  auto& panel = canvas.create(rage::UiElementType::Panel, "HUD");
  panel.position = {10.0F, 20.0F};
  auto& button = canvas.create(rage::UiElementType::Button, "Start");
  button.position = {5.0F, 5.0F};
  button.size = {80.0F, 30.0F};
  const auto panelId = panel.id;
  const auto buttonId = button.id;
  assert(canvas.setParent(buttonId, panelId));
  assert(canvas.hitTest({20.0F, 30.0F}) == buttonId);
  assert(!canvas.setParent(panelId, buttonId));
  assert(canvas.remove(panelId));
  assert(canvas.elements().empty());
}

void testAssetCooker() {
  const auto root = std::filesystem::temp_directory_path() / "rage_asset_cooker_test";
  const auto source = root / "source.bin";
  const auto output = root / "cooked";
  std::filesystem::create_directories(root);
  {
    std::ofstream file(source, std::ios::binary);
    file << "asset-data";
  }
  rage::AssetCooker cooker;
  rage::CookedAsset result;
  std::string error;
  assert(cooker.cookFile(source, output, "models/test.bin", result, &error));
  assert(std::filesystem::exists(result.destination));
  assert(result.sizeBytes == 10);
  assert(!cooker.cookFile(source, output, "../escape.bin", result, &error));
  std::filesystem::remove_all(root);
}

void testFrameClock() {
  rage::FrameClock clock;
  const float delta = clock.tick();
  assert(delta >= 0.0F && delta <= 0.25F);
  assert(clock.frameCount() == 1);
  assert(clock.elapsedSeconds() >= 0.0);
}

void testJobSystem() {
  rage::JobSystem jobs(2);
  auto first = jobs.submit([](int a, int b) { return a + b; }, 19, 23);
  auto second = jobs.submit([]() { return 7 * 6; });
  assert(first.get() == 42);
  assert(second.get() == 42);
  jobs.waitIdle();
}

void testResourceManager() {
  const auto path = std::filesystem::temp_directory_path() / "rage_resource_test.bin";
  {
    std::ofstream file(path, std::ios::binary);
    const char bytes[]{'R', 'A', 'G', 'E'};
    file.write(bytes, sizeof(bytes));
  }
  rage::ResourceManager resources;
  std::string error;
  const auto loaded = resources.loadBinary(path, &error);
  assert(loaded && error.empty());
  assert(loaded->size() == 4);
  const auto cached = resources.loadBinary(path, &error);
  assert(cached == loaded);
  assert(resources.statistics().resourceCount == 1);
  assert(resources.release(path));
  assert(resources.statistics().resourceCount == 0);
  std::filesystem::remove(path);
}

void testPhysics() {
  rage::PhysicsWorld physics;
  rage::RigidBody3D body;
  body.position = {0.0F, 3.0F, 0.0F};
  body.radius = 0.5F;
  const auto handle = physics.createSphere(body);
  assert(handle);
  physics.step(0.5F);
  const auto* simulated = physics.body(handle);
  assert(simulated && simulated->position.y >= 0.49F);

  const auto hit = physics.raycast({0.0F, 5.0F, 0.0F}, {0.0F, -1.0F, 0.0F}, 10.0F);
  assert(hit && hit->body.id == handle.id);
  assert(physics.destroyBody(handle));
  assert(physics.bodyCount() == 0);
}

void testAnimation() {
  rage::AnimationClip clip;
  rage::TransformKeyframe start;
  start.timeSeconds = 0.0F;
  start.transform.position = {0.0F, 0.0F, 0.0F};
  rage::TransformKeyframe finish;
  finish.timeSeconds = 1.0F;
  finish.transform.position = {10.0F, 0.0F, 0.0F};
  clip.addKeyframe(start);
  clip.addKeyframe(finish);

  rage::AnimationPlayer player;
  player.clip = &clip;
  player.looping = false;
  rage::TransformComponent transform;
  rage::AnimationSystem animation;
  animation.update(player, transform, 0.5F);
  assert(std::abs(transform.position.x - 5.0F) < 0.001F);
  animation.update(player, transform, 1.0F);
  assert(!player.playing);
  assert(std::abs(transform.position.x - 10.0F) < 0.001F);
}

void testNavigation() {
  rage::NavGraph graph;
  const auto a = graph.addNode({0.0F, 0.0F, 0.0F});
  const auto b = graph.addNode({1.0F, 0.0F, 0.0F});
  const auto c = graph.addNode({2.0F, 0.0F, 0.0F});
  const auto disconnected = graph.addNode({10.0F, 0.0F, 0.0F});
  assert(graph.connect(a, b));
  assert(graph.connect(b, c));
  const auto path = graph.findPath(a, c);
  assert(path.size() == 3 && path.front() == a && path.back() == c);
  assert(graph.findPath(a, disconnected).empty());
}

void testScripts() {
  rage::ScriptSystem scripts;
  int updates = 0;
  assert(scripts.attach(10, "Test Behaviour", std::make_unique<CountingScript>(updates)));
  scripts.update(1.0F / 60.0F);
  assert(updates == 1);
  assert(scripts.status(10) && scripts.status(10)->enabled);
  assert(scripts.detach(10));
  assert(scripts.scriptCount() == 0);
}

void testLocalization() {
  rage::Localization localization;
  localization.addTranslation("en", "editor.save", "Save");
  localization.addTranslation("pt-BR", "editor.save", "Salvar");
  localization.addTranslation("en", "editor.open", "Open");
  localization.setLocale("pt-BR");
  assert(localization.translate("editor.save") == "Salvar");
  assert(localization.translate("editor.open") == "Open");
  assert(localization.translate("missing.key") == "missing.key");
}

void testReplayAndProfiler() {
  rage::InputReplay replay;
  rage::ReplayFrame frame;
  frame.frameIndex = 12;
  frame.deltaSeconds = 1.0F / 60.0F;
  frame.keys[GLFW_KEY_W] = 1;
  replay.beginRecording();
  replay.record(frame);
  replay.stopRecording();
  replay.beginPlayback();
  const auto* played = replay.next();
  assert(played && played->frameIndex == 12 && played->keys[GLFW_KEY_W] == 1);
  assert(replay.next() == nullptr);

  rage::Profiler profiler;
  {
    rage::ScopedProfileSample sample(profiler, "test.scope");
  }
  const auto samples = profiler.snapshot();
  assert(samples.size() == 1 && samples.front().calls == 1);
}

} // namespace

int main() {
  testEcsAndUi();
  testAssetCooker();
  testFrameClock();
  testJobSystem();
  testResourceManager();
  testPhysics();
  testAnimation();
  testNavigation();
  testScripts();
  testLocalization();
  testReplayAndProfiler();
  std::cout << "RAGE engine foundation tests passed.\\n";
  return 0;
}
