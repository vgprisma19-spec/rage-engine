#include "scene/Scene.hpp"

#include <nlohmann/json.hpp>

#include <algorithm>
#include <array>
#include <fstream>
#include <limits>
#include <sstream>
#include <stdexcept>
#include <system_error>
#include <utility>

#include <glm/gtc/matrix_transform.hpp>

namespace rage {
namespace {

using Json = nlohmann::json;

Json toJson(const glm::vec3& value) {
  return Json::array({value.x, value.y, value.z});
}

glm::vec3 fromJson(const Json& value, const glm::vec3& fallback) {
  if (!value.is_array() || value.size() != 3) return fallback;
  return {value[0].get<float>(), value[1].get<float>(), value[2].get<float>()};
}

EntityKind parseKind(const Json& value) {
  const int raw = value.get<int>();
  if (raw < 0 || raw > 3) throw std::runtime_error("Unknown entity kind.");
  return static_cast<EntityKind>(raw);
}

int resolveObjIndex(const std::string& token, std::size_t count, const char* label) {
  if (token.empty()) return -1;
  const int raw = std::stoi(token);
  if (raw == 0) throw std::runtime_error(std::string("OBJ ") + label + " index cannot be zero.");
  const long long resolved = raw > 0
    ? static_cast<long long>(raw) - 1LL
    : static_cast<long long>(count) + static_cast<long long>(raw);
  if (resolved < 0 || resolved >= static_cast<long long>(count)) {
    throw std::runtime_error(std::string("OBJ ") + label + " index is out of range.");
  }
  return static_cast<int>(resolved);
}

struct ObjFaceVertex {
  int position{-1};
  int normal{-1};
};

ObjFaceVertex parseObjFaceVertex(const std::string& token,
                                 std::size_t positionCount,
                                 std::size_t normalCount) {
  const std::size_t firstSlash = token.find('/');
  const std::size_t secondSlash = firstSlash == std::string::npos
    ? std::string::npos : token.find('/', firstSlash + 1);

  const std::string positionToken = token.substr(0, firstSlash);
  std::string normalToken;
  if (secondSlash != std::string::npos) {
    normalToken = token.substr(secondSlash + 1);
  }

  ObjFaceVertex result;
  result.position = resolveObjIndex(positionToken, positionCount, "position");
  if (!normalToken.empty()) {
    result.normal = resolveObjIndex(normalToken, normalCount, "normal");
  }
  return result;
}

std::shared_ptr<MeshGeometry> loadObjGeometry(const std::filesystem::path& path) {
  std::ifstream file(path);
  if (!file.is_open()) {
    throw std::runtime_error("Could not open OBJ model: " + path.string());
  }

  std::vector<glm::vec3> positions;
  std::vector<glm::vec3> normals;
  auto geometry = std::make_shared<MeshGeometry>();
  std::string line;
  std::size_t lineNumber = 0;

  while (std::getline(file, line)) {
    ++lineNumber;
    std::istringstream stream(line);
    std::string directive;
    stream >> directive;
    if (directive.empty() || directive[0] == '#') continue;

    if (directive == "v") {
      glm::vec3 position{0.0F};
      if (!(stream >> position.x >> position.y >> position.z)) {
        throw std::runtime_error("Malformed OBJ vertex at line " + std::to_string(lineNumber) + ".");
      }
      positions.push_back(position);
      continue;
    }

    if (directive == "vn") {
      glm::vec3 normal{0.0F, 1.0F, 0.0F};
      if (!(stream >> normal.x >> normal.y >> normal.z)) {
        throw std::runtime_error("Malformed OBJ normal at line " + std::to_string(lineNumber) + ".");
      }
      const float magnitude = glm::length(normal);
      normals.push_back(magnitude > 0.000001F ? normal / magnitude : glm::vec3(0, 1, 0));
      continue;
    }

    if (directive != "f") continue;

    std::vector<ObjFaceVertex> face;
    std::string token;
    while (stream >> token) {
      if (!token.empty() && token[0] == '#') break;
      face.push_back(parseObjFaceVertex(token, positions.size(), normals.size()));
    }
    if (face.size() < 3) {
      throw std::runtime_error("OBJ face has fewer than three vertices at line " +
                               std::to_string(lineNumber) + ".");
    }

    // Fan triangulation supports convex polygon faces without requiring an external importer.
    for (std::size_t corner = 1; corner + 1 < face.size(); ++corner) {
      const std::array<ObjFaceVertex, 3> triangle{
        face[0], face[corner], face[corner + 1]
      };
      const glm::vec3& a = positions[static_cast<std::size_t>(triangle[0].position)];
      const glm::vec3& b = positions[static_cast<std::size_t>(triangle[1].position)];
      const glm::vec3& c = positions[static_cast<std::size_t>(triangle[2].position)];
      glm::vec3 faceNormal = glm::cross(b - a, c - a);
      const float normalLength = glm::length(faceNormal);
      faceNormal = normalLength > 0.000001F
        ? faceNormal / normalLength : glm::vec3(0.0F, 1.0F, 0.0F);

      if (geometry->vertices.size() > 4'000'000U) {
        throw std::runtime_error("OBJ model exceeds the current 4-million-vertex import limit.");
      }
      const std::uint32_t base = static_cast<std::uint32_t>(geometry->vertices.size());
      for (const auto& vertex : triangle) {
        const glm::vec3 normal = vertex.normal >= 0
          ? normals[static_cast<std::size_t>(vertex.normal)] : faceNormal;
        geometry->vertices.push_back({
          positions[static_cast<std::size_t>(vertex.position)],
          glm::vec3(0.78F, 0.80F, 0.86F),
          normal
        });
      }
      geometry->indices.push_back(base);
      geometry->indices.push_back(base + 1U);
      geometry->indices.push_back(base + 2U);
    }
  }

  if (!file.eof() && file.fail()) {
    throw std::runtime_error("I/O error while reading OBJ model: " + path.string());
  }
  if (geometry->vertices.empty() || geometry->indices.empty()) {
    throw std::runtime_error("OBJ model contains no triangulated faces: " + path.string());
  }

  const float maximum = std::numeric_limits<float>::max();
  geometry->boundsMin = glm::vec3(maximum);
  geometry->boundsMax = glm::vec3(-maximum);
  for (const auto& vertex : geometry->vertices) {
    geometry->boundsMin = glm::min(geometry->boundsMin, vertex.position);
    geometry->boundsMax = glm::max(geometry->boundsMax, vertex.position);
  }
  return geometry;
}

std::string portableAssetPath(const std::filesystem::path& path) {
  std::error_code error;
  const auto relative = std::filesystem::relative(path, std::filesystem::current_path(), error);
  return error ? path.lexically_normal().generic_string() : relative.generic_string();
}

} // namespace

Entity& Scene::createEntity(std::string name, EntityKind kind) {
  Entity entity;
  entity.id = nextId_++;
  entity.name = name.empty() ? "Entity" : std::move(name);
  entity.kind = kind;
  entities_.push_back(std::move(entity));
  return entities_.back();
}

bool Scene::destroyEntity(std::uint64_t id) {
  const auto it = std::find_if(entities_.begin(), entities_.end(),
                               [id](const Entity& entity) { return entity.id == id; });
  if (it == entities_.end()) return false;
  entities_.erase(it);
  return true;
}

Entity* Scene::findEntity(std::uint64_t id) {
  const auto it = std::find_if(entities_.begin(), entities_.end(),
                               [id](const Entity& entity) { return entity.id == id; });
  return it == entities_.end() ? nullptr : &*it;
}

const Entity* Scene::findEntity(std::uint64_t id) const {
  const auto it = std::find_if(entities_.begin(), entities_.end(),
                               [id](const Entity& entity) { return entity.id == id; });
  return it == entities_.end() ? nullptr : &*it;
}

std::vector<RenderInstance> Scene::renderInstances() const {
  std::vector<RenderInstance> result;
  result.reserve(entities_.size());
  for (const auto& entity : entities_) {
    if (!entity.visible || entity.kind != EntityKind::Mesh) continue;

    glm::mat4 model{1.0F};
    model = glm::translate(model, entity.transform.position);
    model = glm::rotate(model, glm::radians(entity.transform.rotation.x), {1, 0, 0});
    model = glm::rotate(model, glm::radians(entity.transform.rotation.y), {0, 1, 0});
    model = glm::rotate(model, glm::radians(entity.transform.rotation.z), {0, 0, 1});
    model = glm::scale(model, entity.transform.scale);
    result.push_back({model, entity.id, entity.mesh});
  }
  return result;
}

SceneSnapshot Scene::snapshot() const {
  return {entities_, nextId_};
}

void Scene::restore(const SceneSnapshot& snapshotValue) {
  entities_ = snapshotValue.entities;
  nextId_ = snapshotValue.nextId;
  if (nextId_ == 0) nextId_ = 1;
}

bool Scene::importObj(const std::filesystem::path& path, std::string* error) {
  try {
    auto geometry = loadObjGeometry(path);
    Entity& entity = createEntity(path.stem().string(), EntityKind::Mesh);
    entity.assetPath = portableAssetPath(path);
    entity.mesh = std::move(geometry);
    return true;
  } catch (const std::exception& exception) {
    if (error) *error = exception.what();
    return false;
  }
}

bool Scene::save(const std::filesystem::path& path, std::string* error) const {
  try {
    Json root;
    root["format"] = "RAGE Scene";
    root["version"] = 2;
    root["entities"] = Json::array();
    for (const auto& entity : entities_) {
      root["entities"].push_back({
        {"id", entity.id},
        {"name", entity.name},
        {"kind", static_cast<int>(entity.kind)},
        {"visible", entity.visible},
        {"assetPath", entity.assetPath},
        {"transform", {
          {"position", toJson(entity.transform.position)},
          {"rotation", toJson(entity.transform.rotation)},
          {"scale", toJson(entity.transform.scale)}
        }}
      });
    }

    if (path.has_parent_path()) std::filesystem::create_directories(path.parent_path());
    const auto temporaryPath = path.string() + ".tmp";
    {
      std::ofstream output(temporaryPath, std::ios::binary | std::ios::trunc);
      if (!output) throw std::runtime_error("Could not open scene for writing.");
      output << root.dump(2);
      if (!output.good()) throw std::runtime_error("Scene write failed.");
    }

    std::error_code errorCode;
    std::filesystem::remove(path, errorCode);
    errorCode.clear();
    std::filesystem::rename(temporaryPath, path, errorCode);
    if (errorCode) throw std::runtime_error("Could not finalize scene: " + errorCode.message());
    return true;
  } catch (const std::exception& exception) {
    if (error) *error = exception.what();
    return false;
  }
}

bool Scene::load(const std::filesystem::path& path, std::string* error) {
  try {
    std::ifstream input(path, std::ios::binary);
    if (!input) throw std::runtime_error("Scene file not found.");

    Json root;
    input >> root;
    const int version = root.value("version", 0);
    if (!root.is_object() || root.value("format", std::string{}) != "RAGE Scene" ||
        (version != 1 && version != 2) || !root.contains("entities") ||
        !root["entities"].is_array()) {
      throw std::runtime_error("Unsupported or invalid RAGE scene.");
    }

    std::vector<Entity> loadedEntities;
    loadedEntities.reserve(root["entities"].size());
    std::uint64_t maximumId = 0;

    for (const auto& item : root["entities"]) {
      Entity entity;
      entity.id = item.at("id").get<std::uint64_t>();
      if (entity.id == 0) throw std::runtime_error("Entity ID cannot be zero.");

      entity.name = item.value("name", std::string("Entity"));
      entity.kind = parseKind(item.at("kind"));
      entity.visible = item.value("visible", true);
      entity.assetPath = item.value("assetPath", std::string{});

      const auto& transform = item.at("transform");
      entity.transform.position = fromJson(transform.value("position", Json{}), glm::vec3(0.0F));
      entity.transform.rotation = fromJson(transform.value("rotation", Json{}), glm::vec3(0.0F));
      entity.transform.scale = fromJson(transform.value("scale", Json{}), glm::vec3(1.0F));

      if (!entity.assetPath.empty()) {
        const std::filesystem::path assetPath(entity.assetPath);
        if (assetPath.extension() != ".obj" && assetPath.extension() != ".OBJ") {
          throw std::runtime_error("This build can reload OBJ assets only: " + entity.assetPath);
        }
        entity.mesh = loadObjGeometry(assetPath);
      }

      maximumId = std::max(maximumId, entity.id);
      loadedEntities.push_back(std::move(entity));
    }

    std::sort(loadedEntities.begin(), loadedEntities.end(),
              [](const Entity& a, const Entity& b) { return a.id < b.id; });
    entities_ = std::move(loadedEntities);
    nextId_ = maximumId + 1;
    if (nextId_ == 0) nextId_ = 1;
    return true;
  } catch (const std::exception& exception) {
    if (error) *error = exception.what();
    return false;
  }
}

} // namespace rage
