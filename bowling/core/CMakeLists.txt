cmake_minimum_required(VERSION 3.16)
project(majlisak_bowling CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
if(NOT CMAKE_BUILD_TYPE)
  set(CMAKE_BUILD_TYPE Release)
endif()

# Adapters are OFF by default: the core + tests build anywhere with no
# external dependencies. Turn these on inside your engine build, where
# Filament/Jolt headers and libraries are available.
option(MAJLISAK_WITH_FILAMENT "Build Filament renderer adapter" OFF)
option(MAJLISAK_WITH_JOLT "Build Jolt physics adapter" OFF)
option(MAJLISAK_BUILD_TESTS "Build core tests" ON)
# Cross-platform determinism: the SAME throw must give the SAME result on
# iPhone and Android. Build Jolt with CROSS_PLATFORM_DETERMINISTIC and
# precise floating point on every platform (see docs/SPEC.md).
option(MAJLISAK_JOLT_DETERMINISTIC "Jolt cross-platform deterministic build" ON)

add_library(majlisak_bowling_core STATIC
  src/Types.cpp
  src/Scoring.cpp
  src/Input.cpp
  src/MotionInput.cpp
  src/SpatialAudio.cpp
  src/Accessibility.cpp
  src/AccessibleThrow.cpp
  src/CameraPath.cpp
  src/CameraDirector.cpp
  src/Replay.cpp
  src/Theme.cpp
  src/Physics.cpp
  src/Game.cpp
  src/Bridge.cpp
  src/Localization.cpp
  src/Bot.cpp
  src/Connection.cpp
  src/NetProtocol.cpp
  src/DisplayProfile.cpp
  src/FixedLayout.cpp
  src/Economy.cpp
)
target_include_directories(majlisak_bowling_core PUBLIC include)
target_compile_options(majlisak_bowling_core PRIVATE -Wall -Wextra)
# Precise FP everywhere: no fast-math, no FMA contraction drift between
# ARM (iPhone/Samsung) and other compilers. Required for determinism.
if(CMAKE_CXX_COMPILER_ID MATCHES "Clang|GNU")
  target_compile_options(majlisak_bowling_core PRIVATE
    -ffp-contract=off -fno-fast-math)
endif()

if(MAJLISAK_WITH_FILAMENT)
  add_library(majlisak_filament_adapter STATIC adapters/filament/FilamentRenderer.cpp)
  target_include_directories(majlisak_filament_adapter PUBLIC adapters/filament)
  target_compile_definitions(majlisak_filament_adapter PUBLIC MAJLISAK_WITH_FILAMENT)
  target_link_libraries(majlisak_filament_adapter PUBLIC majlisak_bowling_core)
  # INTEGRATE: link your Filament + gltfio + utils targets here, e.g.
  # target_link_libraries(majlisak_filament_adapter PUBLIC filament gltfio utils)
  message(WARNING "MAJLISAK_WITH_FILAMENT: link Filament/gltfio targets in CMakeLists.txt")
endif()

if(MAJLISAK_WITH_JOLT)
  add_library(majlisak_jolt_adapter STATIC adapters/jolt/JoltPhysics.cpp)
  target_include_directories(majlisak_jolt_adapter PUBLIC adapters/jolt)
  target_compile_definitions(majlisak_jolt_adapter PUBLIC MAJLISAK_WITH_JOLT)
  target_link_libraries(majlisak_jolt_adapter PUBLIC majlisak_bowling_core)
  if(MAJLISAK_JOLT_DETERMINISTIC)
    # INTEGRATE: also set CROSS_PLATFORM_DETERMINISTIC=ON in your Jolt
    # build and use the SAME Jolt version + defines on iOS and Android.
    target_compile_definitions(majlisak_jolt_adapter PUBLIC
      JPH_CROSS_PLATFORM_DETERMINISTIC)
    if(CMAKE_CXX_COMPILER_ID MATCHES "Clang|GNU")
      target_compile_options(majlisak_jolt_adapter PRIVATE
        -ffp-contract=off -fno-fast-math)
    endif()
  endif()
  # INTEGRATE: link your Jolt target here, e.g.
  # target_link_libraries(majlisak_jolt_adapter PUBLIC Jolt)
  message(WARNING "MAJLISAK_WITH_JOLT: link the Jolt target in CMakeLists.txt")
endif()

if(MAJLISAK_BUILD_TESTS)
  enable_testing()
  add_executable(majlisak_tests tests/test_main.cpp)
  target_link_libraries(majlisak_tests PRIVATE majlisak_bowling_core)
  add_test(NAME majlisak_tests COMMAND majlisak_tests)
endif()
