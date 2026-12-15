#include "scene/Scene.hpp"
#include <nlohmann/json.hpp>
#include <algorithm>
#include <fstream>
#include <stdexcept>
#include <system_error>
#include <glm/gtc/matrix_transform.hpp>
namespace rage {
namespace {
using Json=nlohmann::json;
Json toJson(const glm::vec3& v) { return Json::array({v.x,v.y,v.z}); }
glm::vec3 fromJson(const Json& v, const glm::vec3& fallback) {
 if(!v.is_array() || v.size()!=3) return fallback;
 return {v[0].get<float>(),v[1].get<float>(),v[2].get<float>()};
}
EntityKind parseKind(const Json& v) {
 const int raw=v.get<int>();
 if(raw<0 || raw>3) throw std::runtime_error("Unknown entity kind.");
 return static_cast<EntityKind>(raw);
}
}
Entity& Scene::createEntity(std::string name, EntityKind kind) {
 Entity e; e.id=nextId_++; e.name=name.empty()?"Entity":std::move(name); e.kind=kind;
 entities_.push_back(std::move(e)); return entities_.back();
}
bool Scene::destroyEntity(std::uint64_t id) {
 auto it=std::find_if(entities_.begin(),entities_.end(),[id](const Entity& e){return e.id==id;});
 if(it==entities_.end()) return false; entities_.erase(it); return true;
}
Entity* Scene::findEntity(std::uint64_t id) {
 auto it=std::find_if(entities_.begin(),entities_.end(),[id](const Entity& e){return e.id==id;});
 return it==entities_.end()?nullptr:&*it;
}
const Entity* Scene::findEntity(std::uint64_t id) const {
 auto it=std::find_if(entities_.begin(),entities_.end(),[id](const Entity& e){return e.id==id;});
 return it==entities_.end()?nullptr:&*it;
}
std::vector<RenderInstance> Scene::renderInstances() const {
 std::vector<RenderInstance> out; out.reserve(entities_.size());
 for(const auto& e:entities_) {
  if(!e.visible || e.kind!=EntityKind::Mesh) continue;
  glm::mat4 m{1.0F}; m=glm::translate(m,e.transform.position);
  m=glm::rotate(m,glm::radians(e.transform.rotation.x),{1,0,0});
  m=glm::rotate(m,glm::radians(e.transform.rotation.y),{0,1,0});
  m=glm::rotate(m,glm::radians(e.transform.rotation.z),{0,0,1});
  m=glm::scale(m,e.transform.scale); out.push_back({m});
 }
 return out;
}
bool Scene::save(const std::filesystem::path& path,std::string* error) const {
 try {
  Json root; root["format"]="RAGE Scene"; root["version"]=1; root["entities"]=Json::array();
  for(const auto& e:entities_) root["entities"].push_back({
   {"id",e.id},{"name",e.name},{"kind",static_cast<int>(e.kind)},{"visible",e.visible},
   {"transform",{{"position",toJson(e.transform.position)},
                 {"rotation",toJson(e.transform.rotation)},
                 {"scale",toJson(e.transform.scale)}}}});
  if(path.has_parent_path()) std::filesystem::create_directories(path.parent_path());
  const auto temp=path.string()+".tmp";
  { std::ofstream f(temp,std::ios::binary|std::ios::trunc);
    if(!f) throw std::runtime_error("Could not open scene for writing.");
    f<<root.dump(2); if(!f.good()) throw std::runtime_error("Scene write failed."); }
  std::error_code ec; std::filesystem::remove(path,ec); ec.clear();
  std::filesystem::rename(temp,path,ec);
  if(ec) throw std::runtime_error("Could not finalize scene: "+ec.message());
  return true;
 } catch(const std::exception& e) { if(error)*error=e.what(); return false; }
}
bool Scene::load(const std::filesystem::path& path,std::string* error) {
 try {
  std::ifstream f(path,std::ios::binary); if(!f) throw std::runtime_error("Scene file not found.");
  Json root; f>>root;
  if(!root.is_object() || root.value("format",std::string{})!="RAGE Scene" ||
     root.value("version",0)!=1 || !root.contains("entities") || !root["entities"].is_array())
    throw std::runtime_error("Unsupported or invalid RAGE scene.");
  std::vector<Entity> loaded; loaded.reserve(root["entities"].size()); std::uint64_t maxId=0;
  for(const auto& item:root["entities"]) {
   Entity e; e.id=item.at("id").get<std::uint64_t>();
   if(e.id==0) throw std::runtime_error("Entity ID cannot be zero.");
   e.name=item.value("name",std::string("Entity")); e.kind=parseKind(item.at("kind"));
   e.visible=item.value("visible",true); const auto& t=item.at("transform");
   e.transform.position=fromJson(t.value("position",Json{}),glm::vec3(0.0F));
   e.transform.rotation=fromJson(t.value("rotation",Json{}),glm::vec3(0.0F));
   e.transform.scale=fromJson(t.value("scale",Json{}),glm::vec3(1.0F));
   maxId=std::max(maxId,e.id); loaded.push_back(std::move(e));
  }
  std::sort(loaded.begin(),loaded.end(),[](const Entity& a,const Entity& b){return a.id<b.id;});
  entities_=std::move(loaded); nextId_=maxId+1; if(nextId_==0) nextId_=1; return true;
 } catch(const std::exception& e) { if(error)*error=e.what(); return false; }
}
} // namespace rage
