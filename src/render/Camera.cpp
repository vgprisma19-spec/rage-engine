#include "render/Camera.hpp"

#include <algorithm>
#include <cmath>

#include <glm/gtc/matrix_transform.hpp>

namespace rage {

void Camera::updateDirection() {
  const float yaw = glm::radians(yawDegrees_);
  const float pitch = glm::radians(pitchDegrees_);
  const glm::vec3 direction{
    std::cos(yaw) * std::cos(pitch),
    std::sin(pitch),
    std::sin(yaw) * std::cos(pitch)
  };
  front_ = glm::normalize(direction);
}

void Camera::update(GLFWwindow* window, float deltaSeconds) {
  if (!window) return;
  const float dt = std::clamp(deltaSeconds, 0.0F, 0.05F);
  const float velocity = movementSpeed_ * dt;
  const glm::vec3 right = glm::normalize(glm::cross(front_, up_));

  if (glfwGetKey(window, GLFW_KEY_W) == GLFW_PRESS) position_ += front_ * velocity;
  if (glfwGetKey(window, GLFW_KEY_S) == GLFW_PRESS) position_ -= front_ * velocity;
  if (glfwGetKey(window, GLFW_KEY_D) == GLFW_PRESS) position_ += right * velocity;
  if (glfwGetKey(window, GLFW_KEY_A) == GLFW_PRESS) position_ -= right * velocity;
  if (glfwGetKey(window, GLFW_KEY_E) == GLFW_PRESS) position_ += up_ * velocity;
  if (glfwGetKey(window, GLFW_KEY_Q) == GLFW_PRESS) position_ -= up_ * velocity;
  if (glfwGetKey(window, GLFW_KEY_LEFT_SHIFT) == GLFW_PRESS) position_ -= up_ * (velocity * 0.5F);

  const bool wantsMouseLook = glfwGetMouseButton(window, GLFW_MOUSE_BUTTON_RIGHT) == GLFW_PRESS;
  if (wantsMouseLook && !mouseCaptured_) {
    mouseCaptured_ = true;
    firstMouseSample_ = true;
    glfwSetInputMode(window, GLFW_CURSOR, GLFW_CURSOR_DISABLED);
  } else if (!wantsMouseLook && mouseCaptured_) {
    mouseCaptured_ = false;
    glfwSetInputMode(window, GLFW_CURSOR, GLFW_CURSOR_NORMAL);
  }

  if (mouseCaptured_) {
    double mouseX = 0.0;
    double mouseY = 0.0;
    glfwGetCursorPos(window, &mouseX, &mouseY);
    if (firstMouseSample_) {
      lastMouseX_ = mouseX;
      lastMouseY_ = mouseY;
      firstMouseSample_ = false;
    }

    const float offsetX = static_cast<float>(mouseX - lastMouseX_);
    const float offsetY = static_cast<float>(mouseY - lastMouseY_);
    lastMouseX_ = mouseX;
    lastMouseY_ = mouseY;

    yawDegrees_ += offsetX * mouseSensitivity_;
    pitchDegrees_ = std::clamp(pitchDegrees_ - offsetY * mouseSensitivity_, -88.0F, 88.0F);
    updateDirection();
  }
}

glm::mat4 Camera::viewProjection(float aspectRatio) const {
  const float safeAspect = std::max(aspectRatio, 0.01F);
  glm::mat4 projection = glm::perspective(glm::radians(60.0F), safeAspect, 0.1F, 250.0F);
  projection[1][1] *= -1.0F;
  const glm::mat4 view = glm::lookAt(position_, position_ + front_, up_);
  return projection * view;
}

} // namespace rage
