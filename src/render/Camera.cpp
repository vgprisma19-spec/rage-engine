#include "render/Camera.hpp"
#include <algorithm>
#include <cmath>
#include <glm/gtc/matrix_transform.hpp>
namespace rage {
void Camera::updateDirection() {
  const float yaw=glm::radians(yawDegrees_), pitch=glm::radians(pitchDegrees_);
  front_=glm::normalize(glm::vec3{std::cos(yaw)*std::cos(pitch),std::sin(pitch),std::sin(yaw)*std::cos(pitch)});
}
void Camera::update(GLFWwindow* window,float deltaSeconds,bool allowKeyboard,
                    bool allowViewportMouse,float scrollDelta,const glm::vec3& focusPoint) {
  if(!window) return;
  const float dt=std::clamp(deltaSeconds,0.0F,0.05F);
  float speed=movementSpeed_*dt;
  const bool middle=allowViewportMouse&&glfwGetMouseButton(window,GLFW_MOUSE_BUTTON_MIDDLE)==GLFW_PRESS;
  const bool rightButton=allowViewportMouse&&glfwGetMouseButton(window,GLFW_MOUSE_BUTTON_RIGHT)==GLFW_PRESS;
  const bool shift=glfwGetKey(window,GLFW_KEY_LEFT_SHIFT)==GLFW_PRESS||glfwGetKey(window,GLFW_KEY_RIGHT_SHIFT)==GLFW_PRESS;
  const bool focus=allowKeyboard&&glfwGetKey(window,GLFW_KEY_F)==GLFW_PRESS;
  if(focus&&!focusKeyWasDown_){target_=focusPoint;position_=target_-front_*orbitDistance_;}
  focusKeyWasDown_=focus;
  if(allowKeyboard&&!(middle&&shift)){
    if(glfwGetKey(window,GLFW_KEY_LEFT_CONTROL)==GLFW_PRESS||glfwGetKey(window,GLFW_KEY_RIGHT_CONTROL)==GLFW_PRESS) speed*=3.0F;
    const glm::vec3 right=glm::normalize(glm::cross(front_,up_));
    bool moved=false;
    if(glfwGetKey(window,GLFW_KEY_W)==GLFW_PRESS){position_+=front_*speed;moved=true;}
    if(glfwGetKey(window,GLFW_KEY_S)==GLFW_PRESS){position_-=front_*speed;moved=true;}
    if(glfwGetKey(window,GLFW_KEY_D)==GLFW_PRESS){position_+=right*speed;moved=true;}
    if(glfwGetKey(window,GLFW_KEY_A)==GLFW_PRESS){position_-=right*speed;moved=true;}
    if(glfwGetKey(window,GLFW_KEY_E)==GLFW_PRESS){position_+=up_*speed;moved=true;}
    if(glfwGetKey(window,GLFW_KEY_Q)==GLFW_PRESS){position_-=up_*speed;moved=true;}
    if(shift&&!middle){position_-=up_*(speed*0.5F);moved=true;}
    if(moved) target_=position_+front_*orbitDistance_;
  }
  DragMode requested=DragMode::None;
  if(rightButton) requested=DragMode::FreeLook;
  else if(middle) requested=shift?DragMode::Pan:DragMode::Orbit;
  if(requested!=dragMode_){
    dragMode_=requested;firstMouseSample_=true;
    if(dragMode_!=DragMode::None){mouseCaptured_=true;glfwSetInputMode(window,GLFW_CURSOR,GLFW_CURSOR_DISABLED);}
    else if(mouseCaptured_){mouseCaptured_=false;glfwSetInputMode(window,GLFW_CURSOR,GLFW_CURSOR_NORMAL);}
  }
  if(dragMode_!=DragMode::None){
    double x=0,y=0;glfwGetCursorPos(window,&x,&y);
    if(firstMouseSample_){lastMouseX_=x;lastMouseY_=y;firstMouseSample_=false;}
    const float dx=static_cast<float>(x-lastMouseX_),dy=static_cast<float>(y-lastMouseY_);
    lastMouseX_=x;lastMouseY_=y;
    if(dragMode_==DragMode::FreeLook||dragMode_==DragMode::Orbit){
      yawDegrees_+=dx*mouseSensitivity_;
      pitchDegrees_=std::clamp(pitchDegrees_-dy*mouseSensitivity_,-88.0F,88.0F);
      updateDirection();
      if(dragMode_==DragMode::Orbit) position_=target_-front_*orbitDistance_;
      else target_=position_+front_*orbitDistance_;
    }else{
      const glm::vec3 right=glm::normalize(glm::cross(front_,up_));
      const glm::vec3 cameraUp=glm::normalize(glm::cross(right,front_));
      const glm::vec3 pan=(-right*dx+cameraUp*dy)*(orbitDistance_*0.0022F);
      target_+=pan;position_+=pan;
    }
  }
  if(allowViewportMouse&&std::abs(scrollDelta)>0.0001F){
    orbitDistance_=std::clamp(orbitDistance_*std::exp(-scrollDelta*0.12F),0.5F,500.0F);
    if(dragMode_==DragMode::FreeLook) target_=position_+front_*orbitDistance_;
    else position_=target_-front_*orbitDistance_;
  }
}
glm::mat4 Camera::viewProjection(float aspectRatio)const{
  const float aspect=std::max(aspectRatio,0.01F);
  glm::mat4 projection=glm::perspective(glm::radians(60.0F),aspect,0.1F,1000.0F);
  projection[1][1]*=-1.0F;
  return projection*glm::lookAt(position_,position_+front_,up_);
}
} // namespace rage
