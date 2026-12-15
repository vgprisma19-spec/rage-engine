#pragma once

#include <GLFW/glfw3.h>
#include <glm/glm.hpp>

namespace rage {

class Camera final {
public:
  Camera() = default;

  void update(GLFWwindow* window, float deltaSeconds);
  [[nodiscard]] glm::mat4 viewProjection(float aspectRatio) const;

  [[nodiscard]] const glm::vec3& position() const { return position_; }

private:
  void updateDirection();

  glm::vec3 position_{4.0F, 2.8F, 5.0F};
  glm::vec3 front_{-0.55F, -0.25F, -0.79F};
  glm::vec3 up_{0.0F, 1.0F, 0.0F};
  float yawDegrees_{-124.0F};
  float pitchDegrees_{-15.0F};
  float movementSpeed_{4.5F};
  float mouseSensitivity_{0.12F};
  double lastMouseX_{0.0};
  double lastMouseY_{0.0};
  bool mouseCaptured_{false};
  bool firstMouseSample_{true};
};

} // namespace rage
