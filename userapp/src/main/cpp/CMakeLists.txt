cmake_minimum_required(VERSION 3.18.1)
project(lonernode)

# nodejs-mobile is downloaded by the GitHub workflow into userapp/libnode
set(LIBNODE ${CMAKE_SOURCE_DIR}/../../../libnode)

add_library(node SHARED IMPORTED)
set_target_properties(node PROPERTIES IMPORTED_LOCATION ${LIBNODE}/bin/${ANDROID_ABI}/libnode.so)
include_directories(${LIBNODE}/include/node)

add_library(lonernode SHARED native-lib.cpp)
target_link_libraries(lonernode node log)
