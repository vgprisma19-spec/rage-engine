#include "scene/Scene.hpp"

#include <cmath>
#include <filesystem>
#include <iostream>
#include <stdexcept>
#include <string>

namespace {

void require(bool condition, const std::string& message) {
  if (!condition) throw std::runtime_error(message);
}

bool near(float a, float b, float tolerance = 0.001F) {
  return std::abs(a - b) <= tolerance;
}

void requireNear(const glm::vec3& actual, const glm::vec3& expected,
                 const std::string& message) {
  require(near(actual.x, expected.x) && near(actual.y, expected.y) &&
          near(actual.z, expected.z), message);
}

void requireNear(const glm::vec4& actual, const glm::vec4& expected,
                 const std::string& message) {
  require(near(actual.x, expected.x) && near(actual.y, expected.y) &&
          near(actual.z, expected.z) && near(actual.w, expected.w), message);
}

} // namespace

int main() {
  try {
    rage::Scene scene;

    auto& parent = scene.createEntity("Parent", rage::EntityKind::Empty);
    const std::uint64_t parentId = parent.id;
    parent.transform.position = {10.0F, 2.0F, -4.0F};
    parent.transform.rotation = {0.0F, 35.0F, 0.0F};
    parent.transform.scale = {2.0F, 2.0F, 2.0F};

    auto& child = scene.createEntity("Child Mesh", rage::EntityKind::Mesh);
    require(child.meshRenderer.has_value(), "Mesh entities must receive a Mesh Renderer component.");
    require(child.material.has_value(), "Mesh entities must receive a Material component.");

    child.transform.position = {1.0F, 0.5F, -2.0F};
    const std::uint64_t childId = child.id;
    const glm::vec3 worldBeforeParenting = scene.worldPosition(childId);

    require(scene.setParent(childId, parentId, true), "Parent assignment should succeed.");
    require(scene.findEntity(childId)->parentId == parentId,
            "Child should store the parent entity ID.");
    requireNear(scene.worldPosition(childId), worldBeforeParenting,
                "Reparenting must preserve world position.");

    scene.findEntity(parentId)->transform.position += glm::vec3(3.0F, 0.0F, 0.0F);
    const glm::vec3 worldAfterParentMove = scene.worldPosition(childId);
    require(!near(worldAfterParentMove.x, worldBeforeParenting.x),
            "Moving the parent must move the child in world space.");

    require(!scene.setParent(parentId, childId, true),
            "Parenting an entity to its descendant must be rejected.");
    require(!scene.setParent(childId, childId, true),
            "Parenting an entity to itself must be rejected.");

    require(scene.setParent(childId, 0, true), "Unparenting should succeed.");
    requireNear(scene.worldPosition(childId), worldAfterParentMove,
                "Unparenting must preserve world position.");

    // Re-attach and verify that deleting the parent safely promotes its child.
    require(scene.setParent(childId, parentId, true), "Second parent assignment should succeed.");
    const glm::vec3 worldBeforeDelete = scene.worldPosition(childId);
    require(scene.destroyEntity(parentId), "Deleting the parent should succeed.");
    const rage::Entity* promotedChild = scene.findEntity(childId);
    require(promotedChild && promotedChild->parentId == 0,
            "Child should become a root after deleting its only parent.");
    requireNear(scene.worldPosition(childId), worldBeforeDelete,
                "Deleting a parent must preserve the child's world transform.");

    // Verify version-6 scene serialization keeps hierarchy, layered materials and rigid-body data.
    auto& secondParent = scene.createEntity("Serialization Parent", rage::EntityKind::Empty);
    const std::uint64_t secondParentId = secondParent.id;
    secondParent.transform.position = {-5.0F, 1.0F, 8.0F};
    auto& materialChild = scene.createEntity("Material Child", rage::EntityKind::Mesh);
    materialChild.material->shadingModel = rage::ShadingModel::Toon;
    materialChild.material->metallic = 0.63F;
    materialChild.material->roughness = 0.27F;
    materialChild.material->baseColor = {0.4F, 0.5F, 0.6F, 1.0F};
    materialChild.material->clearcoat = 0.72F;
    materialChild.material->clearcoatRoughness = 0.18F;
    materialChild.material->wetness = 0.45F;
    materialChild.material->dustAmount = 0.23F;
    const std::uint64_t materialChildId = materialChild.id;
    materialChild.rigidBody.emplace();
    materialChild.rigidBody->mass = 2.5F;
    materialChild.rigidBody->radius = 0.75F;
    materialChild.rigidBody->restitution = 0.4F;
    materialChild.rigidBody->velocity = {1.0F, 2.0F, 3.0F};
    materialChild.rigidBody->dynamic = false;
    require(scene.setParent(materialChildId, secondParentId, true),
            "Serialization test parent assignment should succeed.");

    const auto filePath = std::filesystem::temp_directory_path() /
                          "rage_scene_component_hierarchy_test.ragescene";
    std::string error;
    require(scene.save(filePath, &error), "Scene save failed: " + error);

    rage::Scene loaded;
    error.clear();
    require(loaded.load(filePath, &error), "Scene load failed: " + error);
    const rage::Entity* loadedChild = loaded.findEntity(materialChildId);
    require(loadedChild != nullptr, "Loaded child entity is missing.");
    require(loadedChild->parentId == secondParentId,
            "Parent ID must survive scene serialization.");
    require(loadedChild->meshRenderer.has_value(),
            "Mesh Renderer component must survive scene serialization.");
    require(loadedChild->material.has_value(),
            "Material component must survive scene serialization.");
    require(loadedChild->material->shadingModel == rage::ShadingModel::Toon,
            "Material shading model must survive scene serialization.");
    require(near(loadedChild->material->metallic, 0.63F) &&
            near(loadedChild->material->roughness, 0.27F),
            "PBR material values must survive scene serialization.");
    requireNear(loadedChild->material->baseColor,
                glm::vec4(0.4F, 0.5F, 0.6F, 1.0F),
                "Material base color must survive scene serialization.");
    require(near(loadedChild->material->clearcoat, 0.72F) &&
            near(loadedChild->material->clearcoatRoughness, 0.18F) &&
            near(loadedChild->material->wetness, 0.45F) &&
            near(loadedChild->material->dustAmount, 0.23F),
            "Layered material and weather-response values must survive scene serialization.");
    require(loadedChild->rigidBody.has_value(),
            "Rigid Body component must survive scene serialization.");
    require(near(loadedChild->rigidBody->mass, 2.5F) &&
            near(loadedChild->rigidBody->radius, 0.75F) &&
            near(loadedChild->rigidBody->restitution, 0.4F),
            "Rigid Body parameters must survive scene serialization.");
    requireNear(loadedChild->rigidBody->velocity, glm::vec3(1.0F, 2.0F, 3.0F),
                "Rigid Body velocity must survive scene serialization.");
    require(!loadedChild->rigidBody->dynamic,
            "Rigid Body dynamic flag must survive scene serialization.");

    std::filesystem::remove(filePath);
    std::cout << "RAGE scene hierarchy/component tests passed.\n";
    return 0;
  } catch (const std::exception& exception) {
    std::cerr << "RAGE scene tests failed: " << exception.what() << '\n';
    return 1;
  }
}
