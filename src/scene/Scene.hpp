#pragma once
#include <glm/glm.hpp>
#include <cstdint>
#include <filesystem>
#include <string>
#include <vector>
namespace rage {
enum class EntityKind : std::uint8_t { Mesh=0, Empty=1, Camera=2, DirectionalLight=3 };
struct TransformComponent { glm::vec3 position{0.0F}; glm::vec3 rotation{0.0F}; glm::vec3 scale{1.0F}; };
struct Entity { std::uint64_t id{0}; std::string name; EntityKind kind{EntityKind::Mesh}; TransformComponent transform; bool visible{true}; };
struct RenderInstance { glm::mat4 model{1.0F}; };
class Scene final {
public:
 Entity& createEntity(std::string name, EntityKind kind=EntityKind::Mesh);
 bool destroyEntity(std::uint64_t id);
 [[nodiscard]] Entity* findEntity(std::uint64_t id);
 [[nodiscard]] const Entity* findEntity(std::uint64_t id) const;
 [[nodiscard]] const std::vector<Entity>& entities() const { return entities_; }
 [[nodiscard]] std::vector<RenderInstance> renderInstances() const;
 bool save(const std::filesystem::path& path, std::string* error=nullptr) const;
 bool load(const std::filesystem::path& path, std::string* error=nullptr);
private: std::vector<Entity> entities_; std::uint64_t nextId_{1};
};
} // namespace rage
