# Android entry for Gradle externalNativeBuild: builds libmajlisk_bowling.so
# (engine + core + Jolt + Filament android-native) for each ABI.
# Dependencies are fetched by bowling/tools/fetch_deps.sh into bowling/third_party.
cmake_minimum_required(VERSION 3.22)
project(majlisk_bowling_android CXX C)
get_filename_component(BOWLING_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/.." ABSOLUTE)
set(FILAMENT_DIR "${BOWLING_ROOT}/third_party/filament-android/filament" CACHE PATH "" FORCE)
set(JOLT_DIR "${BOWLING_ROOT}/third_party/JoltPhysics" CACHE PATH "" FORCE)
set(BOWLING_JNI ON CACHE BOOL "" FORCE)
if(NOT EXISTS "${FILAMENT_DIR}/include/filament/Engine.h" OR NOT EXISTS "${JOLT_DIR}/Build/CMakeLists.txt")
  message(FATAL_ERROR "Bowling deps missing: run bowling/tools/fetch_deps.sh")
endif()
add_subdirectory(${BOWLING_ROOT}/engine engine)
