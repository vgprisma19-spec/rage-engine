#include "render/Camera.hpp"
#include <algorithm>
#include <cmath>
#include <glm/gtc/matrix_transform.hpp>
namespace rage {
void Camera::updateDirection(){
 const float yaw=glm::radians(yawDegrees_),pitch=glm::radians(pitchDegrees_);
 front_=glm::normalize(glm::vec3{std::cos(yaw)*std::cos(pitch),std::sin(pitch),std::sin(yaw)*std::cos(pitch)});
}
void Camera::update(GLFWwindow* window,float deltaSeconds,bool allowKeyboard,bool allowMouseLook){
 if(!window)return;const float dt=std::clamp(deltaSeconds,0.0F,0.05F),v=movementSpeed_*dt;
 const glm::vec3 right=glm::normalize(glm::cross(front_,up_));
 if(allowKeyboard){
  if(glfwGetKey(window,GLFW_KEY_W)==GLFW_PRESS)position_+=front_*v;
  if(glfwGetKey(window,GLFW_KEY_S)==GLFW_PRESS)position_-=front_*v;
  if(glfwGetKey(window,GLFW_KEY_D)==GLFW_PRESS)position_+=right*v;
  if(glfwGetKey(window,GLFW_KEY_A)==GLFW_PRESS)position_-=right*v;
  if(glfwGetKey(window,GLFW_KEY_E)==GLFW_PRESS)position_+=up_*v;
  if(glfwGetKey(window,GLFW_KEY_Q)==GLFW_PRESS)position_-=up_*v;
  if(glfwGetKey(window,GLFW_KEY_LEFT_SHIFT)==GLFW_PRESS)position_-=up_*(v*.5F);
 }
 const bool look=allowMouseLook&&glfwGetMouseButton(window,GLFW_MOUSE_BUTTON_RIGHT)==GLFW_PRESS;
 if(look&&!mouseCaptured_){mouseCaptured_=true;firstMouseSample_=true;glfwSetInputMode(window,GLFW_CURSOR,GLFW_CURSOR_DISABLED);}
 else if(!look&&mouseCaptured_){mouseCaptured_=false;glfwSetInputMode(window,GLFW_CURSOR,GLFW_CURSOR_NORMAL);}
 if(mouseCaptured_){
  double x=0,y=0;glfwGetCursorPos(window,&x,&y);
  if(firstMouseSample_){lastMouseX_=x;lastMouseY_=y;firstMouseSample_=false;}
  const float dx=static_cast<float>(x-lastMouseX_),dy=static_cast<float>(y-lastMouseY_);
  lastMouseX_=x;lastMouseY_=y;yawDegrees_+=dx*mouseSensitivity_;
  pitchDegrees_=std::clamp(pitchDegrees_-dy*mouseSensitivity_,-88.0F,88.0F);updateDirection();
 }
}
glm::mat4 Camera::viewProjection(float aspect)const{
 const float safe=std::max(aspect,0.01F);glm::mat4 p=glm::perspective(glm::radians(60.0F),safe,0.1F,250.0F);
 p[1][1]*=-1.0F;return p*glm::lookAt(position_,position_+front_,up_);
}
}
