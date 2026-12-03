# opus

if(EXISTS "${OPUS_DIR}/CMakeLists.txt")
  set(OPUS_DRED ON)
  add_subdirectory(
    "${OPUS_DIR}"
    "${CMAKE_BINARY_DIR}/third_party/opus"
    EXCLUDE_FROM_ALL
  )
  target_compile_definitions(opus PRIVATE USE_WEIGHTS_FILE)
else()
  message(WARNING "./gradlew patchOpus was not run yet")
endif()
