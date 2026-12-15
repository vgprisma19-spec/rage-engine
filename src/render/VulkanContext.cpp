#include "render/VulkanContext.hpp"
#include <array>
#include <iostream>
#include <vector>
namespace rage {
namespace {
constexpr const char* kSwapchainExtension = VK_KHR_SWAPCHAIN_EXTENSION_NAME;
bool supportsSwapchain(VkPhysicalDevice device) {
  std::uint32_t count = 0;
  vkEnumerateDeviceExtensionProperties(device, nullptr, &count, nullptr);
  std::vector<VkExtensionProperties> extensions(count);
  vkEnumerateDeviceExtensionProperties(device, nullptr, &count, extensions.data());
  for (const auto& extension : extensions)
    if (std::string(extension.extensionName) == kSwapchainExtension) return true;
  return false;
}
}
VulkanContext::~VulkanContext() { shutdown(); }
bool VulkanContext::initialize(GLFWwindow* window) {
  if (!window || !createInstance()) return false;
  if (glfwCreateWindowSurface(instance_, window, nullptr, &surface_) != VK_SUCCESS) {
    std::cerr << "Failed to create Vulkan window surface.\n"; return false;
  }
  return selectPhysicalDevice() && createLogicalDevice();
}
bool VulkanContext::createInstance() {
  std::uint32_t count = 0;
  const char** extensions = glfwGetRequiredInstanceExtensions(&count);
  if (!extensions || count == 0) return false;
  VkApplicationInfo app{VK_STRUCTURE_TYPE_APPLICATION_INFO};
  app.pApplicationName = "RAGE Engine";
  app.applicationVersion = VK_MAKE_API_VERSION(0, 0, 1, 0);
  app.pEngineName = "RAGE";
  app.engineVersion = VK_MAKE_API_VERSION(0, 0, 1, 0);
  app.apiVersion = VK_API_VERSION_1_2;
  VkInstanceCreateInfo info{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
  info.pApplicationInfo = &app;
  info.enabledExtensionCount = count;
  info.ppEnabledExtensionNames = extensions;
  const VkResult result = vkCreateInstance(&info, nullptr, &instance_);
  if (result != VK_SUCCESS) { std::cerr << "vkCreateInstance failed: " << result << '\n'; return false; }
  return true;
}
bool VulkanContext::selectPhysicalDevice() {
  std::uint32_t count = 0;
  vkEnumeratePhysicalDevices(instance_, &count, nullptr);
  if (count == 0) { std::cerr << "No Vulkan GPU found.\n"; return false; }
  std::vector<VkPhysicalDevice> devices(count);
  vkEnumeratePhysicalDevices(instance_, &count, devices.data());
  for (const auto candidate : devices) {
    if (!supportsSwapchain(candidate)) continue;
    std::uint32_t familyCount = 0;
    vkGetPhysicalDeviceQueueFamilyProperties(candidate, &familyCount, nullptr);
    std::vector<VkQueueFamilyProperties> families(familyCount);
    vkGetPhysicalDeviceQueueFamilyProperties(candidate, &familyCount, families.data());
    bool graphics = false, present = false;
    std::uint32_t graphicsIndex = 0, presentIndex = 0;
    for (std::uint32_t i = 0; i < familyCount; ++i) {
      if ((families[i].queueFlags & VK_QUEUE_GRAPHICS_BIT) != 0) { graphics = true; graphicsIndex = i; }
      VkBool32 canPresent = VK_FALSE;
      vkGetPhysicalDeviceSurfaceSupportKHR(candidate, i, surface_, &canPresent);
      if (canPresent == VK_TRUE) { present = true; presentIndex = i; }
    }
    if (graphics && present) {
      physicalDevice_ = candidate; graphicsFamily_ = graphicsIndex; presentFamily_ = presentIndex;
      VkPhysicalDeviceProperties properties{}; vkGetPhysicalDeviceProperties(candidate, &properties);
      deviceName_ = properties.deviceName; return true;
    }
  }
  std::cerr << "No GPU supports graphics and presentation queues.\n"; return false;
}
bool VulkanContext::createLogicalDevice() {
  const std::array families{graphicsFamily_, presentFamily_};
  const float priority = 1.0F;
  std::vector<VkDeviceQueueCreateInfo> queues;
  for (const auto family : families) {
    bool exists = false;
    for (const auto& q : queues) if (q.queueFamilyIndex == family) exists = true;
    if (exists) continue;
    VkDeviceQueueCreateInfo q{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};
    q.queueFamilyIndex = family; q.queueCount = 1; q.pQueuePriorities = &priority; queues.push_back(q);
  }
  VkPhysicalDeviceFeatures features{};
  VkDeviceCreateInfo info{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};
  info.queueCreateInfoCount = static_cast<std::uint32_t>(queues.size());
  info.pQueueCreateInfos = queues.data(); info.pEnabledFeatures = &features;
  info.enabledExtensionCount = 1; info.ppEnabledExtensionNames = &kSwapchainExtension;
  const VkResult result = vkCreateDevice(physicalDevice_, &info, nullptr, &device_);
  if (result != VK_SUCCESS) { std::cerr << "vkCreateDevice failed: " << result << '\n'; return false; }
  vkGetDeviceQueue(device_, graphicsFamily_, 0, &graphicsQueue_);
  vkGetDeviceQueue(device_, presentFamily_, 0, &presentQueue_);
  return true;
}
void VulkanContext::shutdown() {
  if (device_ != VK_NULL_HANDLE) { vkDeviceWaitIdle(device_); vkDestroyDevice(device_, nullptr); device_ = VK_NULL_HANDLE; }
  if (surface_ != VK_NULL_HANDLE && instance_ != VK_NULL_HANDLE) { vkDestroySurfaceKHR(instance_, surface_, nullptr); surface_ = VK_NULL_HANDLE; }
  if (instance_ != VK_NULL_HANDLE) { vkDestroyInstance(instance_, nullptr); instance_ = VK_NULL_HANDLE; }
  physicalDevice_ = VK_NULL_HANDLE; graphicsQueue_ = VK_NULL_HANDLE; presentQueue_ = VK_NULL_HANDLE;
  deviceName_ = "Not selected";
}
}
