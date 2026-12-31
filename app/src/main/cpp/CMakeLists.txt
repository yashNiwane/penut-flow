cmake_minimum_required(VERSION 3.22.1)
project(tinyasr_jni C)

set(TINYASR_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../../../../native/tinyasr")
set(TINYASR_LIB "${CMAKE_CURRENT_SOURCE_DIR}/prebuilt/${ANDROID_ABI}/libtinyasr.a")

if(NOT EXISTS "${TINYASR_LIB}")
    message(FATAL_ERROR "Missing prebuilt TinyASR archive at ${TINYASR_LIB}. Run scripts/build-native.sh first.")
endif()

add_library(tinyasr STATIC IMPORTED)
set_target_properties(tinyasr PROPERTIES
    IMPORTED_LOCATION "${TINYASR_LIB}"
)

add_library(tinyasr_jni SHARED tinyasr_jni.c)

target_include_directories(tinyasr_jni PRIVATE "${TINYASR_ROOT}/include")

# 16 KB ELF segment alignment for Android 15+ devices
target_link_options(tinyasr_jni PRIVATE "-Wl,-z,max-page-size=16384")

target_link_libraries(tinyasr_jni
    tinyasr
    log
    m
    dl
)
