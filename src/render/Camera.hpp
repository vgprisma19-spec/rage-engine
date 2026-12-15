#pragma once
#include <GLFW/glfw3.h>
#include <glm/glm.hpp>
namespace rage {
class Camera final {
public:
 Camera()=default;
 void update(GLFWwindow* window,float deltaSeconds,bool allowKeyboard=true,bool allowMouseLook=true);
 [[nodiscard]] glm::mat4 viewProjection(float aspectRatio) const;
 [[nodiscard]] const glm::vec3& position() const{return position_;}
private:
 void updateDirection();
 glm::vec3 position_{4.0F,2.8F,5.0F},front_{-0.55F,-0.25F,-0.79F},up_{0,1,0};
 float yawDegrees_{-124.0F},pitchDegrees_{-15.0F},movementSpeed_{4.5F},mouseSensitivity_{0.12F};
 double lastMouseX_{0},lastMouseY_{0};bool mouseCaptured_{false},firstMouseSample_{true};
};
}
