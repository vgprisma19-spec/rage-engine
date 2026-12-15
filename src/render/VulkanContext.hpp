#pragma once
#define GLFW_INCLUDE_NONE
#include <GLFW/glfw3.h>
#include <vulkan/vulkan.h>
#include <string>
namespace rage {
class VulkanContext final {
public:
  VulkanContext() = default;
  ~VulkanContext();
  VulkanContext(const VulkanContext&) = delete;
  VulkanContext& operator=(const VulkanContext&) = delete;
  bool initialize(GLFWwindow* window);
  void shutdown();
  [[nodiscard]] const std::string& deviceName() const { return deviceName_; }
private:
  bool createInstance();
  bool selectPhysicalDevice();
  bool createLogicalDevice();
  VkInstance instance_{VK_NULL_HANDLE};
  VkSurfaceKHR surface_{VK_NULL_HANDLE};
  VkPhysicalDevice physicalDevice_{VK_NULL_HANDLE};
  VkDevice device_{VK_NULL_HANDLE};
  VkQueue graphicsQueue_{VK_NULL_HANDLE};
  VkQueue presentQueue_{VK_NULL_HANDLE};
  std::uint32_t graphicsFamily_{0}, presentFamily_{0};
  std::string deviceName_{"Not selected"};
};
}
