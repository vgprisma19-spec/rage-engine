#include "editor/EditorLayer.hpp"
#include <imgui.h>
#include <glm/gtc/type_ptr.hpp>
#include <algorithm>
#include <array>
#include <cstring>
#include <cstdlib>
#include <filesystem>
#include <vector>
namespace rage {
namespace {
constexpr ImGuiWindowFlags Panel=ImGuiWindowFlags_NoCollapse|ImGuiWindowFlags_NoMove|
 ImGuiWindowFlags_NoResize|ImGuiWindowFlags_NoSavedSettings;
const char* kindLabel(EntityKind k) {
 switch(k){case EntityKind::Mesh:return "Mesh";case EntityKind::Empty:return "Empty";
 case EntityKind::Camera:return "Camera";case EntityKind::DirectionalLight:return "Directional Light";}
 return "Unknown";
}
void setTheme(){
 ImGui::StyleColorsDark(); auto& s=ImGui::GetStyle();
 s.WindowRounding=5; s.ChildRounding=4; s.FrameRounding=4; s.PopupRounding=4;
 s.ScrollbarRounding=5; s.GrabRounding=4; s.WindowPadding={11,9}; s.FramePadding={8,5}; s.ItemSpacing={8,7};
 auto* c=s.Colors; c[ImGuiCol_WindowBg]={.055F,.065F,.085F,.97F};
 c[ImGuiCol_ChildBg]={.045F,.052F,.070F,1}; c[ImGuiCol_TitleBg]={.075F,.085F,.115F,1};
 c[ImGuiCol_TitleBgActive]={.105F,.125F,.170F,1}; c[ImGuiCol_Header]={.22F,.17F,.40F,.85F};
 c[ImGuiCol_HeaderHovered]={.34F,.23F,.60F,.95F}; c[ImGuiCol_HeaderActive]={.38F,.27F,.66F,1};
 c[ImGuiCol_Button]={.18F,.15F,.30F,1}; c[ImGuiCol_ButtonHovered]={.30F,.22F,.50F,1};
 c[ImGuiCol_ButtonActive]={.37F,.27F,.60F,1}; c[ImGuiCol_FrameBg]={.10F,.115F,.15F,1};
 c[ImGuiCol_FrameBgHovered]={.16F,.17F,.24F,1}; c[ImGuiCol_CheckMark]={.70F,.58F,1,1};
}
}
bool EditorLayer::initialize(){
 if(initialized_)return true;
 try { for(const auto* p:{"Assets/Scenes","Assets/Meshes","Assets/Materials","Assets/Textures","Assets/Shaders","Assets/Audio","Assets/Atmosphere","Assets/Models","Assets/Scripts","Assets/Presets"}) std::filesystem::create_directories(p); }
 catch(const std::filesystem::filesystem_error&){statusMessage_="Could not create Assets folders";return false;}
 setTheme(); initialized_=true; return true;
}
void EditorLayer::render(Scene& scene){
 if(!initialized_)return; const ImVec2 d=ImGui::GetIO().DisplaySize;
 if(d.x<640||d.y<420){viewportRect_=glm::vec4(0.0F);viewportHovered_=false;viewportAspect_=d.x/std::max(d.y,1.0F);ImGui::SetNextWindowPos({0,0});ImGui::SetNextWindowSize(d);
  ImGui::Begin("RAGE Editor",nullptr,ImGuiWindowFlags_NoDecoration);
  ImGui::TextUnformatted("RAGE Engine Editor");ImGui::TextUnformatted("Increase window size to show panels.");
  ImGui::End();ImGui::Render();return;}
 const float top=44, bottom=std::clamp(d.y*.25F,170.0F,245.0F);
 const float left=std::clamp(d.x*.18F,220.0F,285.0F),right=std::clamp(d.x*.22F,285.0F,350.0F);
 const float vw=std::max(120.0F,d.x-left-right),vh=std::max(120.0F,d.y-top-bottom); viewportAspect_=vw/vh;
  viewportHovered_=false;
 if(selectedEntity_==0&&!scene.entities().empty())selectedEntity_=scene.entities().front().id;
 renderToolbar(scene);renderHierarchy(scene,left,vh);renderInspector(scene,right,vh,d.x-right);
 renderViewport(left,top,vw,vh);renderContentBrowser(left,d.y-bottom,vw,bottom);ImGui::Render();
}
void EditorLayer::renderToolbar(Scene& scene){
 const ImVec2 d=ImGui::GetIO().DisplaySize;ImGui::SetNextWindowPos({0,0});ImGui::SetNextWindowSize({d.x,42});
 ImGui::Begin("RAGE Main Toolbar",nullptr,ImGuiWindowFlags_NoDecoration|ImGuiWindowFlags_NoMove|
 ImGuiWindowFlags_NoSavedSettings|ImGuiWindowFlags_NoScrollbar);
 ImGui::TextColored({.70F,.58F,1,1},"RAGE");ImGui::SameLine();ImGui::TextDisabled("ENGINE");
 ImGui::SameLine(116);ImGui::TextDisabled("SCENE");ImGui::SameLine();
 if(ImGui::Button("Save Scene"))saveScene(scene);ImGui::SameLine();
 if(ImGui::Button("Load Scene"))loadScene(scene);ImGui::SameLine();ImGui::TextDisabled("| %s",scenePath_.c_str());
 ImGui::SameLine(d.x-210);ImGui::TextDisabled("VULKAN | PC WORKSPACE");ImGui::End();
}
void EditorLayer::renderHierarchy(Scene& scene,float w,float h){
 ImGui::SetNextWindowPos({0,44});ImGui::SetNextWindowSize({w,h});ImGui::Begin("Workspace",nullptr,Panel);
 ImGui::TextDisabled("PROJECT / MAIN SCENE");ImGui::Separator();
 if(ImGui::BeginTabBar("RAGE Workspace Tabs")){
  if(ImGui::BeginTabItem("OBJECTS")){
   if(ImGui::Button("+ Cube",{w*.46F,28})){auto& e=scene.createEntity("Cube",EntityKind::Mesh);selectedEntity_=e.id;statusMessage_="Cube created";}
   ImGui::SameLine();if(ImGui::Button("+ Empty",{w*.46F,28})){auto& e=scene.createEntity("Empty",EntityKind::Empty);selectedEntity_=e.id;statusMessage_="Empty created";}
   ImGui::Separator();ImGui::TextDisabled("SCENE HIERARCHY");
   if(ImGui::BeginChild("HierarchyItems",{0,-36},true)){
    for(const auto& e:scene.entities()){const std::string label=(e.visible?"[ ] ":"[x] ")+e.name+"##"+std::to_string(e.id);
     if(ImGui::Selectable(label.c_str(),selectedEntity_==e.id))selectedEntity_=e.id;
     if(ImGui::IsItemHovered())ImGui::SetTooltip("%s | ID %llu",kindLabel(e.kind),static_cast<unsigned long long>(e.id));}
   }ImGui::EndChild();
   if(ImGui::Button("Delete Selected",{-1,27})){if(scene.destroyEntity(selectedEntity_)){selectedEntity_=scene.entities().empty()?0:scene.entities().front().id;statusMessage_="Object deleted";}}
   ImGui::EndTabItem();
  }
  if(ImGui::BeginTabItem("SCRIPTS")){ImGui::TextDisabled("SCRIPT WORKSPACE");ImGui::TextWrapped("Desktop script editor and runtime are planned; no script is attached yet.");ImGui::EndTabItem();}
  if(ImGui::BeginTabItem("SCENE")){ImGui::TextDisabled("SCENE FILE");if(ImGui::Button("Save Main Scene",{-1,28}))saveScene(scene);if(ImGui::Button("Load Main Scene",{-1,28}))loadScene(scene);ImGui::EndTabItem();}
  if(ImGui::BeginTabItem("LIGHTS")){ImGui::TextDisabled("LIGHT COMPONENTS");if(ImGui::Button("+ Directional Light",{-1,28})){auto& e=scene.createEntity("Directional Light",EntityKind::DirectionalLight);selectedEntity_=e.id;}for(const auto& e:scene.entities())if(e.kind==EntityKind::DirectionalLight&&ImGui::Selectable(e.name.c_str(),selectedEntity_==e.id))selectedEntity_=e.id;ImGui::EndTabItem();}
  if(ImGui::BeginTabItem("UI")){ImGui::TextWrapped("Editor layout and theme settings will be added here.");ImGui::EndTabItem();}
  if(ImGui::BeginTabItem("EFFECTS")){ImGui::TextWrapped("Post-processing and scene effects are not implemented yet.");ImGui::EndTabItem();}
  if(ImGui::BeginTabItem("AUDIO")){ImGui::TextWrapped("Audio sources and mixing tools are planned for PC.");ImGui::EndTabItem();}
  if(ImGui::BeginTabItem("CONFIG")){ImGui::TextWrapped("Project and graphics settings will be added here.");ImGui::EndTabItem();}
  ImGui::EndTabBar();
 }
 ImGui::End();
}
void EditorLayer::renderInspector(Scene& scene,float w,float h,float x){
 ImGui::SetNextWindowPos({x,44});ImGui::SetNextWindowSize({w,h});ImGui::Begin("Inspector",nullptr,Panel);
 Entity* e=scene.findEntity(selectedEntity_);if(!e){ImGui::TextDisabled("Select an object in the hierarchy.");ImGui::End();return;}
 std::array<char,128> name{};
 const auto nameLength=(std::min)(e->name.size(),name.size()-1);
 std::memcpy(name.data(),e->name.data(),nameLength);
 if(ImGui::InputText("Name",name.data(),name.size()))e->name=name.data();
 ImGui::TextDisabled("ID %llu",static_cast<unsigned long long>(e->id));ImGui::TextDisabled("TYPE %s",kindLabel(e->kind));
 ImGui::Separator();ImGui::TextUnformatted("Transform");
 ImGui::DragFloat3("Position",glm::value_ptr(e->transform.position),.05F);
 ImGui::DragFloat3("Rotation",glm::value_ptr(e->transform.rotation),.5F);
 ImGui::DragFloat3("Scale",glm::value_ptr(e->transform.scale),.025F,.001F,1000);
 ImGui::Checkbox("Visible",&e->visible);
 if(e->kind==EntityKind::Mesh){ImGui::Separator();ImGui::TextUnformatted("Mesh Renderer");
  ImGui::TextDisabled("Primitive: Cube (initial mesh backend)");ImGui::TextDisabled("Material system is being rebuilt");}
 else if(e->kind==EntityKind::Camera){ImGui::Separator();ImGui::TextUnformatted("Camera Component");}
 else if(e->kind==EntityKind::DirectionalLight){ImGui::Separator();ImGui::TextUnformatted("Directional Light Component");}
 ImGui::End();
}
void EditorLayer::renderViewport(float x,float y,float w,float h){
 ImGui::SetNextWindowPos({x,y});ImGui::SetNextWindowSize({w,h});ImGui::PushStyleColor(ImGuiCol_WindowBg,{0,0,0,0});
 ImGui::Begin("Scene Viewport",nullptr,ImGuiWindowFlags_NoDecoration|ImGuiWindowFlags_NoMove|
  ImGuiWindowFlags_NoResize|ImGuiWindowFlags_NoSavedSettings|ImGuiWindowFlags_NoBackground);
 viewportHovered_=ImGui::IsWindowHovered();
 const ImVec2 p=ImGui::GetWindowPos(),size=ImGui::GetWindowSize();
 const ImVec2 framebufferScale=ImGui::GetIO().DisplayFramebufferScale;
 viewportRect_={p.x*framebufferScale.x,p.y*framebufferScale.y,
                 size.x*framebufferScale.x,size.y*framebufferScale.y};
 viewportAspect_=viewportRect_.z/std::max(viewportRect_.w,1.0F);
 auto* draw=ImGui::GetWindowDrawList();
 draw->AddText({p.x+12,p.y+10},IM_COL32(210,200,235,220),"SCENE VIEW | PERSPECTIVE");
 draw->AddText({p.x+12,p.y+size.y-25},IM_COL32(195,185,220,215),
  "RMB+WASD FLY | MMB ORBIT | SHIFT+MMB PAN | WHEEL ZOOM | F FOCUS");
 ImGui::End();ImGui::PopStyleColor();
}
void EditorLayer::renderContentBrowser(float x,float y,float w,float h){
 static const char* tabs[]{"TEXTURES","MODELS","SCRIPTS","PRESETS"};
 static const char* folders[]{"Textures","Models","Scripts","Presets"};
 ImGui::SetNextWindowPos({x,y});ImGui::SetNextWindowSize({w,h});ImGui::Begin("Content Browser",nullptr,Panel);
 if(ImGui::BeginTabBar("Asset Categories")){
  for(int i=0;i<4;++i)if(ImGui::BeginTabItem(tabs[i])){activeAssetTab_=i;ImGui::EndTabItem();}
  ImGui::EndTabBar();
 }
 const auto folder=std::filesystem::path("Assets")/folders[activeAssetTab_];
 if(ImGui::Button("ADD",{82,27})){
  try{std::filesystem::create_directories(folder);const std::string command="explorer \""+std::filesystem::absolute(folder).string()+"\"";std::system(command.c_str());statusMessage_="Opened "+folder.generic_string();}
  catch(const std::filesystem::filesystem_error&){statusMessage_="Could not open asset folder";}
 }
 ImGui::SameLine();ImGui::TextDisabled("PROJECT / Assets / %s",folders[activeAssetTab_]);ImGui::Separator();
 if(ImGui::BeginChild("AssetEntries",{0,0},true)){
  try{
   std::vector<std::filesystem::directory_entry> entries;std::filesystem::create_directories(folder);
   for(const auto& e:std::filesystem::recursive_directory_iterator(folder,std::filesystem::directory_options::skip_permission_denied))if(e.is_regular_file()||e.is_directory())entries.push_back(e);
   std::sort(entries.begin(),entries.end(),[](const auto& a,const auto& b){return a.path().generic_string()<b.path().generic_string();});
   if(entries.empty())ImGui::TextDisabled("No assets yet. Use ADD to open this folder and place files inside.");
   for(const auto& e:entries){const auto rel=std::filesystem::relative(e.path(),folder).generic_string();const bool dir=e.is_directory();ImGui::TextColored(dir?ImVec4(.72F,.64F,1,1):ImVec4(.78F,.80F,.87F,1),"%s %s",dir?"[DIR]":"[FILE]",rel.c_str());}
  }catch(const std::filesystem::filesystem_error&){ImGui::TextDisabled("Could not read this asset folder.");}
 }
 ImGui::EndChild();ImGui::End();
}
void EditorLayer::saveScene(const Scene& s){std::string error;if(s.save(scenePath_,&error))statusMessage_="Saved "+scenePath_;else statusMessage_="Save failed: "+error;}
void EditorLayer::loadScene(Scene& s){std::string error;if(s.load(scenePath_,&error)){
 selectedEntity_=s.entities().empty()?0:s.entities().front().id;statusMessage_="Loaded "+scenePath_;}
 else statusMessage_="Load failed: "+error;}
} // namespace rage
