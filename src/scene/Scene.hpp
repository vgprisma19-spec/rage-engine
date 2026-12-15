#pragma once

#include <glm/glm.hpp>
#include <cstdint>
#include <filesystem>
#include <memory>
#include <string>
#include <vector>

namespace rage {

enum class EntityKind : std::uint8_t {
  Mesh = 0,
  Empty = 1,
  Camera = 2,
  DirectionalLight = 3
};

struct TransformComponent {
  glm::vec3 position{0.0F};
  glm::vec3 rotation{0.0F};
  glm::vec3 scale{1.0F};
};

struct MeshVertex {
  glm::vec3 position{0.0F};
  glm::vec3 color{1.0F};
  glm::vec3 normal{0.0F, 1.0F, 0.0F};
};

struct MeshGeometry {
  std::vector<MeshVertex> vertices;
  std::vector<std::uint32_t> indices;
  glm::vec3 boundsMin{0.0F};
  glm::vec3 boundsMax{0.0F};
};

struct Entity {
  std::uint64_t id{0};
  std::string name;
  EntityKind kind{EntityKind::Mesh};
  TransformComponent transform;
  bool visible{true};
  std::string assetPath;
  std::shared_ptr<MeshGeometry> mesh;
};

struct RenderInstance {
  glm::mat4 model{1.0F};
  std::uint64_t entityId{0};
  std::shared_ptr<const MeshGeometry> mesh;
};

struct SceneSnapshot {
  std::vector<Entity> entities;
  std::uint64_t nextId{1};
};

class Scene final {
public:
  Entity& createEntity(std::string name, EntityKind kind = EntityKind::Mesh);
  bool destroyEntity(std::uint64_t id);
  Entity* findEntity(std::uint64_t id);
  const Entity* findEntity(std::uint64_t id) const;
  [[nodiscard]] const std::vector<Entity>& entities() const { return entities_; }
  [[nodiscard]] std::vector<RenderInstance> renderInstances() const;

  [[nodiscard]] SceneSnapshot snapshot() const;
  void restore(const SceneSnapshot& snapshot);

  bool importObj(const std::filesystem::path& path, std::string* error = nullptr);
  bool save(const std::filesystem::path& path, std::string* error = nullptr) const;
  bool load(const std::filesystem::path& path, std::string* error = nullptr);

private:
  std::vector<Entity> entities_;
  std::uint64_t nextId_{1};
};

} // namespace rage
