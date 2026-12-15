#pragma once

#include <GLFW/glfw3.h>
#include <vulkan/vulkan.h>

#include "render/Camera.hpp"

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
  bool drawFrame(GLFWwindow* window, bool framebufferResized, float deltaSeconds);
  void waitIdle() const;
  void shutdown();

  [[nodiscard]] const std::string& deviceName() const { return deviceName_; }

private:
  static constexpr std::uint32_t kFramesInFlight = 2;

  bool createInstance();
  bool selectPhysicalDevice();
  bool createLogicalDevice();
  bool createGeometryBuffers();
  bool createBuffer(VkDeviceSize size, VkBufferUsageFlags usage,
                    VkMemoryPropertyFlags properties, VkBuffer& buffer,
                    VkDeviceMemory& memory);
  bool copyBuffer(VkBuffer source, VkBuffer destination, VkDeviceSize size);
  bool createSwapchain(GLFWwindow* window);
  bool createImageViews();
  bool createDepthResources();
  bool createRenderPass();
  bool createGraphicsPipeline();
  bool createFramebuffers();
  bool createCommandPool();
  bool createCommandBuffers();
  bool createSyncObjects();
  bool recordCommandBuffer(VkCommandBuffer commandBuffer, std::uint32_t imageIndex);
  bool recreateSwapchain(GLFWwindow* window);
  void cleanupSwapchain();
  void cleanupDepthResources();
  bool loadShader(const std::filesystem::path& path, std::vector<std::uint32_t>& code) const;
  std::uint32_t findMemoryType(std::uint32_t typeFilter,
                               VkMemoryPropertyFlags properties) const;
  VkFormat findDepthFormat() const;
  bool createImageView(VkImage image, VkFormat format, VkImageAspectFlags aspect,
                       VkImageView& view);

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
  std::vector<VkImage> depthImages_;
  std::vector<VkDeviceMemory> depthImageMemories_;
  std::vector<VkImageView> depthImageViews_;
  VkFormat depthFormat_{VK_FORMAT_UNDEFINED};
  VkRenderPass renderPass_{VK_NULL_HANDLE};
  VkPipelineLayout pipelineLayout_{VK_NULL_HANDLE};
  VkPipeline graphicsPipeline_{VK_NULL_HANDLE};
  std::vector<VkFramebuffer> swapchainFramebuffers_;

  VkBuffer vertexBuffer_{VK_NULL_HANDLE};
  VkDeviceMemory vertexBufferMemory_{VK_NULL_HANDLE};
  VkBuffer indexBuffer_{VK_NULL_HANDLE};
  VkDeviceMemory indexBufferMemory_{VK_NULL_HANDLE};
  std::uint32_t indexCount_{0};

  VkCommandPool commandPool_{VK_NULL_HANDLE};
  std::array<VkCommandBuffer, kFramesInFlight> commandBuffers_{};
  std::array<VkSemaphore, kFramesInFlight> imageAvailableSemaphores_{};
  std::array<VkSemaphore, kFramesInFlight> renderFinishedSemaphores_{};
  std::array<VkFence, kFramesInFlight> inFlightFences_{};
  std::uint32_t currentFrame_{0};
  bool initialized_{false};

  Camera camera_;
  float animationTime_{0.0F};
};

} // namespace rage
