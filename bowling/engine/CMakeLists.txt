# «مجلسك» bowling runtime library (Filament v1.81.2 + Jolt v5.7.0 + core).
# Used by Android (Gradle externalNativeBuild -> JNI), iOS (static lib built
# by tools/build_ios.sh) and the Linux desktop test harness.
#
#   FILAMENT_DIR  unpacked Filament release ("filament/" with include/ + lib/)
#   JOLT_DIR      Jolt Physics v5.7.0 source tree
cmake_minimum_required(VERSION 3.22)
project(bowling_engine CXX C)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
if(NOT CMAKE_BUILD_TYPE)
  set(CMAKE_BUILD_TYPE Release)
endif()

set(FILAMENT_DIR "" CACHE PATH "Filament release root")
set(JOLT_DIR "" CACHE PATH "Jolt source root")
option(BOWLING_DESKTOP "Linux desktop harness (headless capture)" OFF)
option(BOWLING_JNI "Build the Android JNI shared library" OFF)

# ---- core (Karim's package) ----
set(MAJLISAK_BUILD_TESTS ${BOWLING_DESKTOP} CACHE BOOL "" FORCE)
add_subdirectory(${CMAKE_CURRENT_SOURCE_DIR}/../core core)

# ---- Jolt: deterministic, identical definitions on every platform ----
set(CROSS_PLATFORM_DETERMINISTIC ON CACHE BOOL "" FORCE)
set(DOUBLE_PRECISION OFF CACHE BOOL "" FORCE)
set(INTERPROCEDURAL_OPTIMIZATION OFF CACHE BOOL "" FORCE)
set(ENABLE_ALL_WARNINGS OFF CACHE BOOL "" FORCE)
set(OVERRIDE_CXX_FLAGS OFF CACHE BOOL "" FORCE)
set(DEBUG_RENDERER_IN_DEBUG_AND_RELEASE OFF CACHE BOOL "" FORCE)
set(PROFILER_IN_DEBUG_AND_RELEASE OFF CACHE BOOL "" FORCE)
set(OBJECT_LAYER_BITS 16 CACHE STRING "" FORCE)
set(USE_STATIC_MSVC_RUNTIME_LIBRARY OFF CACHE BOOL "" FORCE)
set(CPP_RTTI_ENABLED ON CACHE BOOL "" FORCE)
set(CPP_EXCEPTIONS_ENABLED ON CACHE BOOL "" FORCE)
set(ENABLE_INSTALL OFF CACHE BOOL "" FORCE)
add_subdirectory(${JOLT_DIR}/Build jolt EXCLUDE_FROM_ALL)

# ---- Filament (prebuilt static libraries) ----
if(ANDROID)
  set(FIL_LIB "${FILAMENT_DIR}/lib/${ANDROID_ABI}")
elseif(APPLE)
  set(FIL_LIB "${FILAMENT_DIR}/lib")   # resolved per slice by build_ios.sh
else()
  set(FIL_LIB "${FILAMENT_DIR}/lib/x86_64")
endif()
set(FIL_NAMES gltfio_core uberarchive filament backend filabridge filaflat ktxreader basis_transcoder
    image dracodec meshoptimizer mikktspace geometry ibl-lite uberzlib stb utils zstd abseil perfetto smol-v shaders)
if(ANDROID)
  list(APPEND FIL_NAMES bluevk)
elseif(NOT APPLE)
  list(APPEND FIL_NAMES bluegl bluevk webgpu_dawn)
endif()
set(FIL_LIBS "")
if(NOT APPLE)
  foreach(n ${FIL_NAMES})
    if(EXISTS "${FIL_LIB}/lib${n}.a")
      list(APPEND FIL_LIBS "${FIL_LIB}/lib${n}.a")
    endif()
  endforeach()
endif()

add_library(bowling_engine STATIC src/BowlingEngine.cpp src/JoltPhysics.cpp)
target_include_directories(bowling_engine PUBLIC include PRIVATE src ${FILAMENT_DIR}/include)
target_link_libraries(bowling_engine PUBLIC majlisak_bowling_core Jolt)
if(CMAKE_CXX_COMPILER_ID MATCHES "Clang|GNU")
  target_compile_options(bowling_engine PRIVATE -ffp-contract=off -fno-fast-math)
endif()
if(BOWLING_DESKTOP)
  target_compile_definitions(bowling_engine PRIVATE BOWLING_DESKTOP)
endif()

if(BOWLING_JNI)
  add_library(majlisk_bowling SHARED ${CMAKE_CURRENT_SOURCE_DIR}/../android/jni.cpp)
  target_link_libraries(majlisk_bowling PRIVATE bowling_engine
    -Wl,--start-group ${FIL_LIBS} -Wl,--end-group
    android log EGL GLESv3 jnigraphics)
  target_link_options(majlisk_bowling PRIVATE -Wl,--gc-sections -Wl,-z,max-page-size=16384)
endif()

if(BOWLING_DESKTOP)
  add_executable(bowling_desktop desktop/main.cpp)
  target_link_libraries(bowling_desktop PRIVATE bowling_engine
    -Wl,--start-group ${FIL_LIBS} -Wl,--end-group X11 pthread dl)
  add_executable(bowling_audit desktop/audit.cpp)
  target_link_libraries(bowling_audit PRIVATE bowling_engine
    -Wl,--start-group ${FIL_LIBS} -Wl,--end-group X11 pthread dl)
  add_executable(bowling_net_test desktop/net_test.cpp)
  target_link_libraries(bowling_net_test PRIVATE bowling_engine
    -Wl,--start-group ${FIL_LIBS} -Wl,--end-group X11 pthread dl)
  add_executable(bowling_film desktop/film.cpp)
  target_link_libraries(bowling_film PRIVATE bowling_engine
    -Wl,--start-group ${FIL_LIBS} -Wl,--end-group X11 pthread dl)
  add_executable(bowling_sign_shot desktop/sign_shot.cpp)
  target_link_libraries(bowling_sign_shot PRIVATE bowling_engine
    -Wl,--start-group ${FIL_LIBS} -Wl,--end-group X11 pthread dl)
  add_executable(bowling_load_time desktop/load_time.cpp)
  target_link_libraries(bowling_load_time PRIVATE bowling_engine
    -Wl,--start-group ${FIL_LIBS} -Wl,--end-group X11 pthread dl)
  add_executable(bowling_bots_test desktop/bots_test.cpp)
  target_link_libraries(bowling_bots_test PRIVATE bowling_engine
    -Wl,--start-group ${FIL_LIBS} -Wl,--end-group X11 pthread dl)
  add_executable(bowling_steer_test desktop/steer_test.cpp)
  target_link_libraries(bowling_steer_test PRIVATE bowling_engine
    -Wl,--start-group ${FIL_LIBS} -Wl,--end-group X11 pthread dl)
endif()
