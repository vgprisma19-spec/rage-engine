#pragma once

#include <GLFW/glfw3.h>
#include <vulkan/vulkan.h>

#include <array>
#include <cstdint>
#include <filesystem>
#include <string>
#include <vector>

namespace rage {

class VulkanContext final {
public:
  VulkanContext() = default;
  ~VulkanContext();

  VulkanContext(const VulkanContext&) = delete;
  VulkanContext& operator=(const VulkanContext&) = delete;

  bool initialize(GLFWwindow* window);
  bool drawFrame(GLFWwindow* window, bool framebufferResized);
  void waitIdle() const;
  void shutdown();

  [[nodiscard]] const std::string& deviceName() const { return deviceName_; }

private:
  static constexpr std::uint32_t kFramesInFlight = 2;

  bool createInstance();
  bool selectPhysicalDevice();
  bool createLogicalDevice();
  bool createSwapchain(GLFWwindow* window);
  bool createImageViews();
  bool createRenderPass();
  bool createGraphicsPipeline();
  bool createFramebuffers();
  bool createCommandPool();
  bool createCommandBuffers();
  bool createSyncObjects();
  bool recordCommandBuffer(VkCommandBuffer commandBuffer, std::uint32_t imageIndex);
  bool recreateSwapchain(GLFWwindow* window);
  void cleanupSwapchain();
  bool loadShader(const std::filesystem::path& path, std::vector<std::uint32_t>& code) const;

  VkInstance instance_{VK_NULL_HANDLE};
  VkSurfaceKHR surface_{VK_NULL_HANDLE};
  VkPhysicalDevice physicalDevice_{VK_NULL_HANDLE};
  VkDevice device_{VK_NULL_HANDLE};
  VkQueue graphicsQueue_{VK_NULL_HANDLE};
  VkQueue presentQueue_{VK_NULL_HANDLE};
  std::uint32_t graphicsFamily_{0};
  std::uint32_t presentFamily_{0};
  std::string deviceName_{"Not selected"};

  VkSwapchainKHR swapchain_{VK_NULL_HANDLE};
  VkFormat swapchainImageFormat_{VK_FORMAT_UNDEFINED};
  VkExtent2D swapchainExtent_{};
  std::vector<VkImage> swapchainImages_;
  std::vector<VkImageView> swapchainImageViews_;
  VkRenderPass renderPass_{VK_NULL_HANDLE};
  VkPipelineLayout pipelineLayout_{VK_NULL_HANDLE};
  VkPipeline graphicsPipeline_{VK_NULL_HANDLE};
  std::vector<VkFramebuffer> swapchainFramebuffers_;

  VkCommandPool commandPool_{VK_NULL_HANDLE};
  std::array<VkCommandBuffer, kFramesInFlight> commandBuffers_{};
  std::array<VkSemaphore, kFramesInFlight> imageAvailableSemaphores_{};
  std::array<VkSemaphore, kFramesInFlight> renderFinishedSemaphores_{};
  std::array<VkFence, kFramesInFlight> inFlightFences_{};
  std::uint32_t currentFrame_{0};
  bool initialized_{false};
};

} // namespace rage
