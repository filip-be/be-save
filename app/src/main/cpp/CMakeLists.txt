cmake_minimum_required(VERSION 3.28)
project(besave LANGUAGES C CXX)

# When raising the version, also copy its LICENSE to app/src/main/assets/licenses/llama.cpp.txt.
include(FetchContent)
FetchContent_Declare(llama
    URL https://github.com/ggml-org/llama.cpp/archive/refs/tags/v1.2.0.tar.gz
    URL_HASH SHA256=37b7738ab4410424bc0534720c39b9cfd0157f2ee99f971b2428f512c386f895
    EXCLUDE_FROM_ALL)

# As docs/android.md of llama.cpp recommends, but linked into one library.
set(BUILD_SHARED_LIBS OFF)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(GGML_OPENMP OFF)
if(ANDROID)
    set(GGML_NATIVE OFF)
    set(GGML_LLAMAFILE OFF)
    # The processors of Pixel 8 and 9. This is llama.cpp's own variant "android_armv8.6_1".
    set(GGML_CPU_ARM_ARCH armv8.6-a+dotprod+fp16+i8mm)
else()
    # Only for LlamaModelTest, which runs on a PC and looks for the library there.
    set(CMAKE_LIBRARY_OUTPUT_DIRECTORY ${CMAKE_CURRENT_SOURCE_DIR}/../../test/jniLibs)
    find_package(JNI REQUIRED)
    include_directories(${JNI_INCLUDE_DIRS})
endif()
FetchContent_MakeAvailable(llama)

add_library(llamamodel SHARED llama_model.cpp)
target_compile_features(llamamodel PRIVATE cxx_std_17)
target_link_libraries(llamamodel PRIVATE llama)
target_link_options(llamamodel PRIVATE -Wl,--exclude-libs,ALL -Wl,--gc-sections)
