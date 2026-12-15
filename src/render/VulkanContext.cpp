#include "render/VulkanContext.hpp"
#include <algorithm>
#include <array>
#include <filesystem>
#include <fstream>
#include <iostream>
#include <limits>
#include <vector>

#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>

namespace rage {
namespace {

constexpr const char* kSwapchainExtension = VK_KHR_SWAPCHAIN_EXTENSION_NAME;

std::filesystem::path executableDirectory() {
  std::wstring path(32768, L'\0');
  const DWORD length = GetModuleFileNameW(nullptr, path.data(), static_cast<DWORD>(path.size()));
  if (length == 0 || length >= static_cast<DWORD>(path.size())) {
    std::cerr << "Could not determine the executable directory; using the working directory.\n";
    return std::filesystem::current_path();
  }
  path.resize(length);
  return std::filesystem::path(path).parent_path();
}

struct SwapchainSupport {
  VkSurfaceCapabilitiesKHR capabilities{};
  std::vector<VkSurfaceFormatKHR> formats;
  std::vector<VkPresentModeKHR> presentModes;
};

bool checkVk(VkResult result, const char* operation) {
  if (result == VK_SUCCESS) return true;
  std::cerr << operation << " failed with VkResult " << result << '\n';
  return false;
}

bool supportsSwapchain(VkPhysicalDevice device) {
  std::uint32_t count = 0;
  if (vkEnumerateDeviceExtensionProperties(device, nullptr, &count, nullptr) != VK_SUCCESS) return false;
  std::vector<VkExtensionProperties> extensions(count);
  if (vkEnumerateDeviceExtensionProperties(device, nullptr, &count, extensions.data()) != VK_SUCCESS) return false;

  for (const auto& extension : extensions) {
    if (std::string(extension.extensionName) == kSwapchainExtension) return true;
  }
  return false;
}

SwapchainSupport querySwapchainSupport(VkPhysicalDevice device, VkSurfaceKHR surface) {
  SwapchainSupport support;
  vkGetPhysicalDeviceSurfaceCapabilitiesKHR(device, surface, &support.capabilities);

  std::uint32_t count = 0;
  vkGetPhysicalDeviceSurfaceFormatsKHR(device, surface, &count, nullptr);
  support.formats.resize(count);
  if (count > 0) vkGetPhysicalDeviceSurfaceFormatsKHR(device, surface, &count, support.formats.data());

  count = 0;
  vkGetPhysicalDeviceSurfacePresentModesKHR(device, surface, &count, nullptr);
  support.presentModes.resize(count);
  if (count > 0) vkGetPhysicalDeviceSurfacePresentModesKHR(device, surface, &count, support.presentModes.data());
  return support;
}

VkSurfaceFormatKHR chooseSurfaceFormat(const std::vector<VkSurfaceFormatKHR>& formats) {
  if (formats.size() == 1 && formats.front().format == VK_FORMAT_UNDEFINED) {
    return {VK_FORMAT_B8G8R8A8_SRGB, VK_COLOR_SPACE_SRGB_NONLINEAR_KHR};
  }
  for (const auto& format : formats) {
    if (format.format == VK_FORMAT_B8G8R8A8_SRGB &&
        format.colorSpace == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) return format;
  }
  return formats.front();
}

VkCompositeAlphaFlagBitsKHR chooseCompositeAlpha(VkCompositeAlphaFlagsKHR supported) {
  constexpr std::array candidates{
    VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR,
    VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR,
    VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR,
    VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR
  };
  for (const auto candidate : candidates) {
    if ((supported & candidate) != 0) return candidate;
  }
  return VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
}

VkPresentModeKHR choosePresentMode(const std::vector<VkPresentModeKHR>& modes) {
  for (const auto mode : modes) {
    if (mode == VK_PRESENT_MODE_MAILBOX_KHR) return mode;
  }
  return VK_PRESENT_MODE_FIFO_KHR;
}

VkExtent2D chooseExtent(const VkSurfaceCapabilitiesKHR& capabilities, GLFWwindow* window) {
  if (capabilities.currentExtent.width != std::numeric_limits<std::uint32_t>::max()) {
    return capabilities.currentExtent;
  }

  int width = 0;
  int height = 0;
  glfwGetFramebufferSize(window, &width, &height);
  VkExtent2D extent{
    static_cast<std::uint32_t>(std::max(width, 0)),
    static_cast<std::uint32_t>(std::max(height, 0))
  };
  extent.width = std::clamp(extent.width, capabilities.minImageExtent.width, capabilities.maxImageExtent.width);
  extent.height = std::clamp(extent.height, capabilities.minImageExtent.height, capabilities.maxImageExtent.height);
  return extent;
}

VkShaderModule createShaderModule(VkDevice device, const std::vector<std::uint32_t>& code) {
  VkShaderModuleCreateInfo info{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO};
  info.codeSize = code.size() * sizeof(std::uint32_t);
  info.pCode = code.data();
  VkShaderModule module = VK_NULL_HANDLE;
  if (vkCreateShaderModule(device, &info, nullptr, &module) != VK_SUCCESS) return VK_NULL_HANDLE;
  return module;
}

} // namespace

VulkanContext::~VulkanContext() {
  shutdown();
}

bool VulkanContext::initialize(GLFWwindow* window) {
  if (!window || !createInstance()) return false;

  if (!checkVk(glfwCreateWindowSurface(instance_, window, nullptr, &surface_),
               "glfwCreateWindowSurface")) return false;
  if (!selectPhysicalDevice() || !createLogicalDevice()) return false;
  if (!createSwapchain(window) || !createImageViews() || !createRenderPass() ||
      !createGraphicsPipeline() || !createFramebuffers() || !createCommandPool() ||
      !createCommandBuffers() || !createSyncObjects()) {
    return false;
  }

  initialized_ = true;
  return true;
}

bool VulkanContext::createInstance() {
  std::uint32_t extensionCount = 0;
  const char** extensions = glfwGetRequiredInstanceExtensions(&extensionCount);
  if (!extensions || extensionCount == 0) {
    std::cerr << "GLFW did not provide the required Vulkan instance extensions.\n";
    return false;
  }

  VkApplicationInfo app{VK_STRUCTURE_TYPE_APPLICATION_INFO};
  app.pApplicationName = "RAGE Engine";
  app.applicationVersion = VK_MAKE_API_VERSION(0, 0, 2, 0);
  app.pEngineName = "RAGE";
  app.engineVersion = VK_MAKE_API_VERSION(0, 0, 2, 0);
  app.apiVersion = VK_API_VERSION_1_2;

  VkInstanceCreateInfo info{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
  info.pApplicationInfo = &app;
  info.enabledExtensionCount = extensionCount;
  info.ppEnabledExtensionNames = extensions;

  return checkVk(vkCreateInstance(&info, nullptr, &instance_), "vkCreateInstance");
}

bool VulkanContext::selectPhysicalDevice() {
  std::uint32_t count = 0;
  if (!checkVk(vkEnumeratePhysicalDevices(instance_, &count, nullptr), "vkEnumeratePhysicalDevices")) return false;
  if (count == 0) {
    std::cerr << "No Vulkan-capable GPU was found.\n";
    return false;
  }

  std::vector<VkPhysicalDevice> devices(count);
  if (!checkVk(vkEnumeratePhysicalDevices(instance_, &count, devices.data()), "vkEnumeratePhysicalDevices")) return false;

  for (const auto candidate : devices) {
    if (!supportsSwapchain(candidate)) continue;

    const auto support = querySwapchainSupport(candidate, surface_);
    if (support.formats.empty() || support.presentModes.empty()) continue;

    std::uint32_t familyCount = 0;
    vkGetPhysicalDeviceQueueFamilyProperties(candidate, &familyCount, nullptr);
    std::vector<VkQueueFamilyProperties> families(familyCount);
    vkGetPhysicalDeviceQueueFamilyProperties(candidate, &familyCount, families.data());

    bool hasGraphics = false;
    bool hasPresent = false;
    std::uint32_t graphicsIndex = 0;
    std::uint32_t presentIndex = 0;

    for (std::uint32_t i = 0; i < familyCount; ++i) {
      if ((families[i].queueFlags & VK_QUEUE_GRAPHICS_BIT) != 0) {
        hasGraphics = true;
        graphicsIndex = i;
      }
      VkBool32 canPresent = VK_FALSE;
      if (vkGetPhysicalDeviceSurfaceSupportKHR(candidate, i, surface_, &canPresent) == VK_SUCCESS &&
          canPresent == VK_TRUE) {
        hasPresent = true;
        presentIndex = i;
      }
    }

    if (hasGraphics && hasPresent) {
      physicalDevice_ = candidate;
      graphicsFamily_ = graphicsIndex;
      presentFamily_ = presentIndex;
      VkPhysicalDeviceProperties properties{};
      vkGetPhysicalDeviceProperties(candidate, &properties);
      deviceName_ = properties.deviceName;
      return true;
    }
  }

  std::cerr << "No GPU supports Vulkan graphics and presentation queues.\n";
  return false;
}

bool VulkanContext::createLogicalDevice() {
  const std::array familyIndices{graphicsFamily_, presentFamily_};
  const float priority = 1.0F;
  std::vector<VkDeviceQueueCreateInfo> queues;

  for (const auto family : familyIndices) {
    const bool alreadyAdded = std::any_of(queues.begin(), queues.end(),
      [family](const VkDeviceQueueCreateInfo& queue) { return queue.queueFamilyIndex == family; });
    if (alreadyAdded) continue;

    VkDeviceQueueCreateInfo queue{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};
    queue.queueFamilyIndex = family;
    queue.queueCount = 1;
    queue.pQueuePriorities = &priority;
    queues.push_back(queue);
  }

  VkPhysicalDeviceFeatures features{};
  VkDeviceCreateInfo info{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};
  info.queueCreateInfoCount = static_cast<std::uint32_t>(queues.size());
  info.pQueueCreateInfos = queues.data();
  info.pEnabledFeatures = &features;
  info.enabledExtensionCount = 1;
  info.ppEnabledExtensionNames = &kSwapchainExtension;

  if (!checkVk(vkCreateDevice(physicalDevice_, &info, nullptr, &device_), "vkCreateDevice")) return false;
  vkGetDeviceQueue(device_, graphicsFamily_, 0, &graphicsQueue_);
  vkGetDeviceQueue(device_, presentFamily_, 0, &presentQueue_);
  return true;
}

bool VulkanContext::createSwapchain(GLFWwindow* window) {
  const auto support = querySwapchainSupport(physicalDevice_, surface_);
  if (support.formats.empty() || support.presentModes.empty()) {
    std::cerr << "The selected GPU has no usable surface formats or present modes.\n";
    return false;
  }

  const auto surfaceFormat = chooseSurfaceFormat(support.formats);
  const auto presentMode = choosePresentMode(support.presentModes);
  const auto extent = chooseExtent(support.capabilities, window);

  std::uint32_t imageCount = support.capabilities.minImageCount + 1;
  if (support.capabilities.maxImageCount > 0 && imageCount > support.capabilities.maxImageCount) {
    imageCount = support.capabilities.maxImageCount;
  }

  VkSwapchainCreateInfoKHR info{VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR};
  info.surface = surface_;
  info.minImageCount = imageCount;
  info.imageFormat = surfaceFormat.format;
  info.imageColorSpace = surfaceFormat.colorSpace;
  info.imageExtent = extent;
  info.imageArrayLayers = 1;
  if ((support.capabilities.supportedUsageFlags & VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT) == 0) {
    std::cerr << "The selected surface does not support color-attachment swapchain images.\\n";
    return false;
  }
  info.imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;

  const std::array queueFamilies{graphicsFamily_, presentFamily_};
  if (graphicsFamily_ != presentFamily_) {
    info.imageSharingMode = VK_SHARING_MODE_CONCURRENT;
    info.queueFamilyIndexCount = static_cast<std::uint32_t>(queueFamilies.size());
    info.pQueueFamilyIndices = queueFamilies.data();
  } else {
    info.imageSharingMode = VK_SHARING_MODE_EXCLUSIVE;
  }

  info.preTransform = support.capabilities.currentTransform;
  info.compositeAlpha = chooseCompositeAlpha(support.capabilities.supportedCompositeAlpha);
  info.presentMode = presentMode;
  info.clipped = VK_TRUE;

  if (!checkVk(vkCreateSwapchainKHR(device_, &info, nullptr, &swapchain_), "vkCreateSwapchainKHR")) return false;

  if (!checkVk(vkGetSwapchainImagesKHR(device_, swapchain_, &imageCount, nullptr),
               "vkGetSwapchainImagesKHR")) return false;
  swapchainImages_.resize(imageCount);
  if (!checkVk(vkGetSwapchainImagesKHR(device_, swapchain_, &imageCount, swapchainImages_.data()),
               "vkGetSwapchainImagesKHR")) return false;

  swapchainImageFormat_ = surfaceFormat.format;
  swapchainExtent_ = extent;
  return true;
}

bool VulkanContext::createImageViews() {
  swapchainImageViews_.resize(swapchainImages_.size());
  for (std::size_t i = 0; i < swapchainImages_.size(); ++i) {
    VkImageViewCreateInfo info{VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};
    info.image = swapchainImages_[i];
    info.viewType = VK_IMAGE_VIEW_TYPE_2D;
    info.format = swapchainImageFormat_;
    info.components = {
      VK_COMPONENT_SWIZZLE_IDENTITY, VK_COMPONENT_SWIZZLE_IDENTITY,
      VK_COMPONENT_SWIZZLE_IDENTITY, VK_COMPONENT_SWIZZLE_IDENTITY
    };
    info.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
    info.subresourceRange.baseMipLevel = 0;
    info.subresourceRange.levelCount = 1;
    info.subresourceRange.baseArrayLayer = 0;
    info.subresourceRange.layerCount = 1;
    if (!checkVk(vkCreateImageView(device_, &info, nullptr, &swapchainImageViews_[i]),
                 "vkCreateImageView")) return false;
  }
  return true;
}

bool VulkanContext::createRenderPass() {
  VkAttachmentDescription colorAttachment{};
  colorAttachment.format = swapchainImageFormat_;
  colorAttachment.samples = VK_SAMPLE_COUNT_1_BIT;
  colorAttachment.loadOp = VK_ATTACHMENT_LOAD_OP_CLEAR;
  colorAttachment.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
  colorAttachment.stencilLoadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
  colorAttachment.stencilStoreOp = VK_ATTACHMENT_STORE_OP_DONT_CARE;
  colorAttachment.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
  colorAttachment.finalLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;

  VkAttachmentReference colorReference{};
  colorReference.attachment = 0;
  colorReference.layout = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;

  VkSubpassDescription subpass{};
  subpass.pipelineBindPoint = VK_PIPELINE_BIND_POINT_GRAPHICS;
  subpass.colorAttachmentCount = 1;
  subpass.pColorAttachments = &colorReference;

  VkSubpassDependency dependency{};
  dependency.srcSubpass = VK_SUBPASS_EXTERNAL;
  dependency.dstSubpass = 0;
  dependency.srcStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
  dependency.dstStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
  dependency.dstAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;

  VkRenderPassCreateInfo info{VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO};
  info.attachmentCount = 1;
  info.pAttachments = &colorAttachment;
  info.subpassCount = 1;
  info.pSubpasses = &subpass;
  info.dependencyCount = 1;
  info.pDependencies = &dependency;
  return checkVk(vkCreateRenderPass(device_, &info, nullptr, &renderPass_), "vkCreateRenderPass");
}

bool VulkanContext::loadShader(const std::filesystem::path& path, std::vector<std::uint32_t>& code) const {
  std::ifstream file(path, std::ios::ate | std::ios::binary);
  if (!file.is_open()) {
    std::cerr << "Could not open shader bytecode: " << path.string() << '\n';
    return false;
  }

  const auto position = file.tellg();
  if (position <= 0) {
    std::cerr << "Shader bytecode is empty: " << path.string() << '\n';
    return false;
  }
  const auto byteCount = static_cast<std::streamsize>(position);
  if ((byteCount % static_cast<std::streamsize>(sizeof(std::uint32_t))) != 0) {
    std::cerr << "Shader bytecode has an invalid size: " << path.string() << '\n';
    return false;
  }

  code.resize(static_cast<std::size_t>(byteCount) / sizeof(std::uint32_t));
  file.seekg(0);
  file.read(reinterpret_cast<char*>(code.data()), byteCount);
  if (!file) {
    std::cerr << "Failed while reading shader bytecode: " << path.string() << '\n';
    return false;
  }
  return true;
}

bool VulkanContext::createGraphicsPipeline() {
  std::vector<std::uint32_t> vertexCode;
  std::vector<std::uint32_t> fragmentCode;
  const auto shaderDirectory = executableDirectory() / L"shaders";
  if (!loadShader(shaderDirectory / L"basic.vert.spv", vertexCode) ||
      !loadShader(shaderDirectory / L"basic.frag.spv", fragmentCode)) return false;

  const VkShaderModule vertexModule = createShaderModule(device_, vertexCode);
  if (vertexModule == VK_NULL_HANDLE) {
    std::cerr << "Failed to create vertex shader module.\n";
    return false;
  }
  const VkShaderModule fragmentModule = createShaderModule(device_, fragmentCode);
  if (fragmentModule == VK_NULL_HANDLE) {
    vkDestroyShaderModule(device_, vertexModule, nullptr);
    std::cerr << "Failed to create fragment shader module.\n";
    return false;
  }

  VkPipelineShaderStageCreateInfo vertexStage{VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO};
  vertexStage.stage = VK_SHADER_STAGE_VERTEX_BIT;
  vertexStage.module = vertexModule;
  vertexStage.pName = "main";

  VkPipelineShaderStageCreateInfo fragmentStage{VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO};
  fragmentStage.stage = VK_SHADER_STAGE_FRAGMENT_BIT;
  fragmentStage.module = fragmentModule;
  fragmentStage.pName = "main";
  const std::array stages{vertexStage, fragmentStage};

  VkPipelineVertexInputStateCreateInfo vertexInput{VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO};
  VkPipelineInputAssemblyStateCreateInfo inputAssembly{VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO};
  inputAssembly.topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;

  VkPipelineViewportStateCreateInfo viewportState{VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO};
  viewportState.viewportCount = 1;
  viewportState.scissorCount = 1;

  VkPipelineRasterizationStateCreateInfo rasterizer{VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO};
  rasterizer.depthClampEnable = VK_FALSE;
  rasterizer.rasterizerDiscardEnable = VK_FALSE;
  rasterizer.polygonMode = VK_POLYGON_MODE_FILL;
  rasterizer.cullMode = VK_CULL_MODE_NONE;
  rasterizer.frontFace = VK_FRONT_FACE_COUNTER_CLOCKWISE;
  rasterizer.depthBiasEnable = VK_FALSE;
  rasterizer.lineWidth = 1.0F;

  VkPipelineMultisampleStateCreateInfo multisampling{VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO};
  multisampling.rasterizationSamples = VK_SAMPLE_COUNT_1_BIT;

  VkPipelineColorBlendAttachmentState colorBlendAttachment{};
  colorBlendAttachment.colorWriteMask = VK_COLOR_COMPONENT_R_BIT | VK_COLOR_COMPONENT_G_BIT |
                                       VK_COLOR_COMPONENT_B_BIT | VK_COLOR_COMPONENT_A_BIT;
  colorBlendAttachment.blendEnable = VK_FALSE;

  VkPipelineColorBlendStateCreateInfo colorBlending{VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO};
  colorBlending.logicOpEnable = VK_FALSE;
  colorBlending.attachmentCount = 1;
  colorBlending.pAttachments = &colorBlendAttachment;

  const std::array dynamicStates{VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR};
  VkPipelineDynamicStateCreateInfo dynamicState{VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO};
  dynamicState.dynamicStateCount = static_cast<std::uint32_t>(dynamicStates.size());
  dynamicState.pDynamicStates = dynamicStates.data();

  VkPipelineLayoutCreateInfo layoutInfo{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
  bool success = checkVk(vkCreatePipelineLayout(device_, &layoutInfo, nullptr, &pipelineLayout_),
                         "vkCreatePipelineLayout");

  if (success) {
    VkGraphicsPipelineCreateInfo pipelineInfo{VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO};
    pipelineInfo.stageCount = static_cast<std::uint32_t>(stages.size());
    pipelineInfo.pStages = stages.data();
    pipelineInfo.pVertexInputState = &vertexInput;
    pipelineInfo.pInputAssemblyState = &inputAssembly;
    pipelineInfo.pViewportState = &viewportState;
    pipelineInfo.pRasterizationState = &rasterizer;
    pipelineInfo.pMultisampleState = &multisampling;
    pipelineInfo.pColorBlendState = &colorBlending;
    pipelineInfo.pDynamicState = &dynamicState;
    pipelineInfo.layout = pipelineLayout_;
    pipelineInfo.renderPass = renderPass_;
    pipelineInfo.subpass = 0;
    success = checkVk(vkCreateGraphicsPipelines(device_, VK_NULL_HANDLE, 1, &pipelineInfo,
                                                 nullptr, &graphicsPipeline_),
                      "vkCreateGraphicsPipelines");
  }

  vkDestroyShaderModule(device_, fragmentModule, nullptr);
  vkDestroyShaderModule(device_, vertexModule, nullptr);
  return success;
}

bool VulkanContext::createFramebuffers() {
  swapchainFramebuffers_.resize(swapchainImageViews_.size());
  for (std::size_t i = 0; i < swapchainImageViews_.size(); ++i) {
    VkImageView attachments[] = {swapchainImageViews_[i]};
    VkFramebufferCreateInfo info{VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO};
    info.renderPass = renderPass_;
    info.attachmentCount = 1;
    info.pAttachments = attachments;
    info.width = swapchainExtent_.width;
    info.height = swapchainExtent_.height;
    info.layers = 1;
    if (!checkVk(vkCreateFramebuffer(device_, &info, nullptr, &swapchainFramebuffers_[i]),
                 "vkCreateFramebuffer")) return false;
  }
  return true;
}

bool VulkanContext::createCommandPool() {
  VkCommandPoolCreateInfo info{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};
  info.flags = VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
  info.queueFamilyIndex = graphicsFamily_;
  return checkVk(vkCreateCommandPool(device_, &info, nullptr, &commandPool_), "vkCreateCommandPool");
}

bool VulkanContext::createCommandBuffers() {
  VkCommandBufferAllocateInfo info{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
  info.commandPool = commandPool_;
  info.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY;
  info.commandBufferCount = kFramesInFlight;
  return checkVk(vkAllocateCommandBuffers(device_, &info, commandBuffers_.data()),
                 "vkAllocateCommandBuffers");
}

bool VulkanContext::createSyncObjects() {
  VkSemaphoreCreateInfo semaphoreInfo{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
  VkFenceCreateInfo fenceInfo{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
  fenceInfo.flags = VK_FENCE_CREATE_SIGNALED_BIT;

  for (std::uint32_t i = 0; i < kFramesInFlight; ++i) {
    if (!checkVk(vkCreateSemaphore(device_, &semaphoreInfo, nullptr, &imageAvailableSemaphores_[i]),
                 "vkCreateSemaphore(imageAvailable)")) return false;
    if (!checkVk(vkCreateSemaphore(device_, &semaphoreInfo, nullptr, &renderFinishedSemaphores_[i]),
                 "vkCreateSemaphore(renderFinished)")) return false;
    if (!checkVk(vkCreateFence(device_, &fenceInfo, nullptr, &inFlightFences_[i]),
                 "vkCreateFence")) return false;
  }
  return true;
}

bool VulkanContext::recordCommandBuffer(VkCommandBuffer commandBuffer, std::uint32_t imageIndex) {
  VkCommandBufferBeginInfo beginInfo{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
  if (!checkVk(vkBeginCommandBuffer(commandBuffer, &beginInfo), "vkBeginCommandBuffer")) return false;

  VkClearValue clearColor{};
  clearColor.color = {{0.025F, 0.035F, 0.060F, 1.0F}};

  VkRenderPassBeginInfo renderInfo{VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO};
  renderInfo.renderPass = renderPass_;
  renderInfo.framebuffer = swapchainFramebuffers_[imageIndex];
  renderInfo.renderArea.offset = {0, 0};
  renderInfo.renderArea.extent = swapchainExtent_;
  renderInfo.clearValueCount = 1;
  renderInfo.pClearValues = &clearColor;

  vkCmdBeginRenderPass(commandBuffer, &renderInfo, VK_SUBPASS_CONTENTS_INLINE);
  vkCmdBindPipeline(commandBuffer, VK_PIPELINE_BIND_POINT_GRAPHICS, graphicsPipeline_);

  VkViewport viewport{};
  viewport.x = 0.0F;
  viewport.y = 0.0F;
  viewport.width = static_cast<float>(swapchainExtent_.width);
  viewport.height = static_cast<float>(swapchainExtent_.height);
  viewport.minDepth = 0.0F;
  viewport.maxDepth = 1.0F;
  vkCmdSetViewport(commandBuffer, 0, 1, &viewport);

  VkRect2D scissor{};
  scissor.offset = {0, 0};
  scissor.extent = swapchainExtent_;
  vkCmdSetScissor(commandBuffer, 0, 1, &scissor);

  vkCmdDraw(commandBuffer, 3, 1, 0, 0);
  vkCmdEndRenderPass(commandBuffer);
  return checkVk(vkEndCommandBuffer(commandBuffer), "vkEndCommandBuffer");
}

bool VulkanContext::drawFrame(GLFWwindow* window, bool framebufferResized) {
  if (!initialized_) return false;

  if (!checkVk(vkWaitForFences(device_, 1, &inFlightFences_[currentFrame_], VK_TRUE,
                               std::numeric_limits<std::uint64_t>::max()), "vkWaitForFences")) return false;

  std::uint32_t imageIndex = 0;
  const VkResult acquireResult = vkAcquireNextImageKHR(
    device_, swapchain_, std::numeric_limits<std::uint64_t>::max(),
    imageAvailableSemaphores_[currentFrame_], VK_NULL_HANDLE, &imageIndex);

  if (acquireResult == VK_ERROR_OUT_OF_DATE_KHR) return recreateSwapchain(window);
  if (acquireResult != VK_SUCCESS && acquireResult != VK_SUBOPTIMAL_KHR) {
    return checkVk(acquireResult, "vkAcquireNextImageKHR");
  }

  if (!checkVk(vkResetFences(device_, 1, &inFlightFences_[currentFrame_]), "vkResetFences")) return false;
  if (!checkVk(vkResetCommandBuffer(commandBuffers_[currentFrame_], 0), "vkResetCommandBuffer")) return false;
  if (!recordCommandBuffer(commandBuffers_[currentFrame_], imageIndex)) return false;

  const VkPipelineStageFlags waitStages[] = {VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT};
  VkSubmitInfo submitInfo{VK_STRUCTURE_TYPE_SUBMIT_INFO};
  submitInfo.waitSemaphoreCount = 1;
  submitInfo.pWaitSemaphores = &imageAvailableSemaphores_[currentFrame_];
  submitInfo.pWaitDstStageMask = waitStages;
  submitInfo.commandBufferCount = 1;
  submitInfo.pCommandBuffers = &commandBuffers_[currentFrame_];
  submitInfo.signalSemaphoreCount = 1;
  submitInfo.pSignalSemaphores = &renderFinishedSemaphores_[currentFrame_];

  if (!checkVk(vkQueueSubmit(graphicsQueue_, 1, &submitInfo, inFlightFences_[currentFrame_]),
               "vkQueueSubmit")) return false;

  VkPresentInfoKHR presentInfo{VK_STRUCTURE_TYPE_PRESENT_INFO_KHR};
  presentInfo.waitSemaphoreCount = 1;
  presentInfo.pWaitSemaphores = &renderFinishedSemaphores_[currentFrame_];
  presentInfo.swapchainCount = 1;
  presentInfo.pSwapchains = &swapchain_;
  presentInfo.pImageIndices = &imageIndex;

  const VkResult presentResult = vkQueuePresentKHR(presentQueue_, &presentInfo);
  if (presentResult != VK_SUCCESS && presentResult != VK_SUBOPTIMAL_KHR &&
      presentResult != VK_ERROR_OUT_OF_DATE_KHR) return checkVk(presentResult, "vkQueuePresentKHR");

  if (framebufferResized || acquireResult == VK_SUBOPTIMAL_KHR ||
      presentResult == VK_SUBOPTIMAL_KHR || presentResult == VK_ERROR_OUT_OF_DATE_KHR) {
    if (!recreateSwapchain(window)) return false;
  }

  currentFrame_ = (currentFrame_ + 1) % kFramesInFlight;
  return true;
}

bool VulkanContext::recreateSwapchain(GLFWwindow* window) {
  int width = 0;
  int height = 0;
  glfwGetFramebufferSize(window, &width, &height);
  while ((width == 0 || height == 0) && glfwWindowShouldClose(window) == GLFW_FALSE) {
    glfwWaitEvents();
    glfwGetFramebufferSize(window, &width, &height);
  }
  if (glfwWindowShouldClose(window) == GLFW_TRUE) return true;

  if (!checkVk(vkDeviceWaitIdle(device_), "vkDeviceWaitIdle(swapchain resize)")) return false;
  cleanupSwapchain();

  return createSwapchain(window) && createImageViews() && createRenderPass() &&
         createGraphicsPipeline() && createFramebuffers();
}

void VulkanContext::cleanupSwapchain() {
  for (const auto framebuffer : swapchainFramebuffers_) {
    if (framebuffer != VK_NULL_HANDLE) vkDestroyFramebuffer(device_, framebuffer, nullptr);
  }
  swapchainFramebuffers_.clear();

  if (graphicsPipeline_ != VK_NULL_HANDLE) {
    vkDestroyPipeline(device_, graphicsPipeline_, nullptr);
    graphicsPipeline_ = VK_NULL_HANDLE;
  }
  if (pipelineLayout_ != VK_NULL_HANDLE) {
    vkDestroyPipelineLayout(device_, pipelineLayout_, nullptr);
    pipelineLayout_ = VK_NULL_HANDLE;
  }
  if (renderPass_ != VK_NULL_HANDLE) {
    vkDestroyRenderPass(device_, renderPass_, nullptr);
    renderPass_ = VK_NULL_HANDLE;
  }
  for (const auto view : swapchainImageViews_) {
    if (view != VK_NULL_HANDLE) vkDestroyImageView(device_, view, nullptr);
  }
  swapchainImageViews_.clear();
  swapchainImages_.clear();

  if (swapchain_ != VK_NULL_HANDLE) {
    vkDestroySwapchainKHR(device_, swapchain_, nullptr);
    swapchain_ = VK_NULL_HANDLE;
  }
}

void VulkanContext::waitIdle() const {
  if (device_ != VK_NULL_HANDLE) vkDeviceWaitIdle(device_);
}

void VulkanContext::shutdown() {
  if (device_ != VK_NULL_HANDLE) {
    vkDeviceWaitIdle(device_);
    cleanupSwapchain();

    for (std::uint32_t i = 0; i < kFramesInFlight; ++i) {
      if (imageAvailableSemaphores_[i] != VK_NULL_HANDLE)
        vkDestroySemaphore(device_, imageAvailableSemaphores_[i], nullptr);
      if (renderFinishedSemaphores_[i] != VK_NULL_HANDLE)
        vkDestroySemaphore(device_, renderFinishedSemaphores_[i], nullptr);
      if (inFlightFences_[i] != VK_NULL_HANDLE)
        vkDestroyFence(device_, inFlightFences_[i], nullptr);
      imageAvailableSemaphores_[i] = VK_NULL_HANDLE;
      renderFinishedSemaphores_[i] = VK_NULL_HANDLE;
      inFlightFences_[i] = VK_NULL_HANDLE;
    }

    if (commandPool_ != VK_NULL_HANDLE) {
      vkDestroyCommandPool(device_, commandPool_, nullptr);
      commandPool_ = VK_NULL_HANDLE;
    }

    vkDestroyDevice(device_, nullptr);
    device_ = VK_NULL_HANDLE;
  }

  if (surface_ != VK_NULL_HANDLE && instance_ != VK_NULL_HANDLE) {
    vkDestroySurfaceKHR(instance_, surface_, nullptr);
    surface_ = VK_NULL_HANDLE;
  }
  if (instance_ != VK_NULL_HANDLE) {
    vkDestroyInstance(instance_, nullptr);
    instance_ = VK_NULL_HANDLE;
  }

  physicalDevice_ = VK_NULL_HANDLE;
  graphicsQueue_ = VK_NULL_HANDLE;
  presentQueue_ = VK_NULL_HANDLE;
  initialized_ = false;
  currentFrame_ = 0;
  deviceName_ = "Not selected";
}

} // namespace rage
