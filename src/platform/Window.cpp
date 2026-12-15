#include "platform/Window.hpp"
#include <iostream>
namespace rage {
Window::~Window() { destroy(); }
bool Window::create(const std::string& title, int width, int height) {
  if (handle_) return true;
  if (glfwInit() != GLFW_TRUE) { std::cerr << "GLFW initialization failed.\n"; return false; }
  glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API);
  glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
  handle_ = glfwCreateWindow(width, height, title.c_str(), nullptr, nullptr);
  if (!handle_) { std::cerr << "Could not create RAGE desktop window.\n"; glfwTerminate(); return false; }
  return true;
}
void Window::pollEvents() const { glfwPollEvents(); }
bool Window::shouldClose() const { return !handle_ || glfwWindowShouldClose(handle_) == GLFW_TRUE; }
void Window::destroy() {
  if (handle_) { glfwDestroyWindow(handle_); handle_ = nullptr; glfwTerminate(); }
}
}
