cmake_minimum_required(VERSION 3.24)
project(RAGEEngine VERSION 0.3.0 LANGUAGES CXX)

option(RAGE_BUILD_EDITOR "Build the RAGE desktop editor" ON)
option(RAGE_WARNINGS_AS_ERRORS "Treat compiler warnings as errors" OFF)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

if(NOT WIN32)
  message(FATAL_ERROR "RAGE PC Edition currently targets Windows 10/11 x64.")
endif()

find_package(Vulkan 1.2 REQUIRED)

find_program(GLSLC_EXECUTABLE
  NAMES glslc
  HINTS "$ENV{VULKAN_SDK}/Bin" "$ENV{VULKAN_SDK}/bin"
  REQUIRED
)

include(FetchContent)
set(GLFW_BUILD_DOCS OFF CACHE BOOL "" FORCE)
set(GLFW_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(GLFW_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
FetchContent_Declare(
  glfw
  GIT_REPOSITORY https://github.com/glfw/glfw.git
  GIT_TAG 3.4
  GIT_SHALLOW TRUE
)
FetchContent_Declare(
  glm
  GIT_REPOSITORY https://github.com/g-truc/glm.git
  GIT_TAG 1.0.1
  GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(glfw glm)

set(RAGE_SHADER_OUTPUT_DIR "${CMAKE_CURRENT_BINARY_DIR}/shaders")
file(MAKE_DIRECTORY "${RAGE_SHADER_OUTPUT_DIR}")
set(RAGE_VERTEX_SPV "${RAGE_SHADER_OUTPUT_DIR}/basic.vert.spv")
set(RAGE_FRAGMENT_SPV "${RAGE_SHADER_OUTPUT_DIR}/basic.frag.spv")

add_custom_command(
  OUTPUT "${RAGE_VERTEX_SPV}"
  COMMAND "${GLSLC_EXECUTABLE}" -fshader-stage=vert
          "${CMAKE_CURRENT_SOURCE_DIR}/shaders/basic.vert"
          -o "${RAGE_VERTEX_SPV}"
  DEPENDS "${CMAKE_CURRENT_SOURCE_DIR}/shaders/basic.vert"
  VERBATIM
)
add_custom_command(
  OUTPUT "${RAGE_FRAGMENT_SPV}"
  COMMAND "${GLSLC_EXECUTABLE}" -fshader-stage=frag
          "${CMAKE_CURRENT_SOURCE_DIR}/shaders/basic.frag"
          -o "${RAGE_FRAGMENT_SPV}"
  DEPENDS "${CMAKE_CURRENT_SOURCE_DIR}/shaders/basic.frag"
  VERBATIM
)
add_custom_target(rage_shaders ALL DEPENDS "${RAGE_VERTEX_SPV}" "${RAGE_FRAGMENT_SPV}")

add_library(rage_core
  src/core/Engine.cpp
  src/platform/Window.cpp
  src/render/Camera.cpp
  src/render/VulkanContext.cpp
)
add_dependencies(rage_core rage_shaders)
target_include_directories(rage_core PUBLIC src)
target_link_libraries(rage_core PUBLIC Vulkan::Vulkan glfw glm::glm)
target_compile_definitions(rage_core PUBLIC GLFW_INCLUDE_VULKAN GLM_FORCE_RADIANS GLM_FORCE_DEPTH_ZERO_TO_ONE)

if(MSVC)
  target_compile_options(rage_core PRIVATE /W4 /permissive-)
  if(RAGE_WARNINGS_AS_ERRORS)
    target_compile_options(rage_core PRIVATE /WX)
  endif()
else()
  target_compile_options(rage_core PRIVATE -Wall -Wextra -Wpedantic)
  if(RAGE_WARNINGS_AS_ERRORS)
    target_compile_options(rage_core PRIVATE -Werror)
  endif()
endif()

if(RAGE_BUILD_EDITOR)
  add_executable(RAGEEditor src/main.cpp)
  target_link_libraries(RAGEEditor PRIVATE rage_core)
  set_target_properties(RAGEEditor PROPERTIES
    VS_DEBUGGER_WORKING_DIRECTORY "$<TARGET_FILE_DIR:RAGEEditor>"
  )
  add_custom_command(TARGET RAGEEditor POST_BUILD
    COMMAND "${CMAKE_COMMAND}" -E make_directory "$<TARGET_FILE_DIR:RAGEEditor>/shaders"
    COMMAND "${CMAKE_COMMAND}" -E copy_if_different
            "${RAGE_VERTEX_SPV}" "$<TARGET_FILE_DIR:RAGEEditor>/shaders/basic.vert.spv"
    COMMAND "${CMAKE_COMMAND}" -E copy_if_different
            "${RAGE_FRAGMENT_SPV}" "$<TARGET_FILE_DIR:RAGEEditor>/shaders/basic.frag.spv"
    VERBATIM
  )
endif()
