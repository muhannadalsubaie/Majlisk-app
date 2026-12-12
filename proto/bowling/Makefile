# Prototype build (Linux). FIL and JOLT point to the downloaded SDKs.
FIL ?= /tmp/claude-0/-home-user/aa9c3bf8-0dbe-5b98-93dc-1bab84a8361e/scratchpad/dl/filament
JOLT ?= /tmp/claude-0/-home-user/aa9c3bf8-0dbe-5b98-93dc-1bab84a8361e/scratchpad/dl/jolt
JOLTLIB ?= /tmp/claude-0/-home-user/aa9c3bf8-0dbe-5b98-93dc-1bab84a8361e/scratchpad/dl/jolt-build
CXX = clang++
CXXFLAGS = -std=c++20 -O2 -stdlib=libc++ -I$(FIL)/include -I$(JOLT) -Isrc -DJPH_CROSS_PLATFORM_DETERMINISTIC -DJPH_DEBUG_RENDERER -DJPH_OBJECT_LAYER_BITS=16 -DJPH_PROFILE_ENABLED -DJPH_USE_AVX -DJPH_USE_AVX2 -DJPH_USE_CPU_COMPUTE -DJPH_USE_F16C -DJPH_USE_LZCNT -DJPH_USE_SSE4_1 -DJPH_USE_SSE4_2 -DJPH_USE_TZCNT -mavx2 -mbmi -mpopcnt -mlzcnt -mf16c -ffp-contract=off
LIBS = -L$(FIL)/lib/x86_64 -L$(JOLTLIB) -lJolt -lktxreader -limage -lgeometry -lfilament -lbackend -lbluegl -lbluevk -lfilabridge -lfilaflat -lutils -lsmol-v -libl -labseil -lmikktspace -lzstd -lperfetto -lshaders -lwebgpu_dawn -lbasis_transcoder -lX11 -lpthread -lc++ -lc++abi -ldl

build/bowl: src/main.cpp src/mesh.h src/venue.h src/motion.h src/swipe.h src/haptics.h src/turn.h core/scoring.h core/game.h
	mkdir -p build
	$(CXX) $(CXXFLAGS) src/main.cpp -o $@ $(LIBS)

mats:
	mkdir -p build/mat
	for m in materials/*.mat; do $(FIL)/bin/matc -a vulkan -p desktop -o build/mat/$$(basename $$m .mat).filamat $$m; done
