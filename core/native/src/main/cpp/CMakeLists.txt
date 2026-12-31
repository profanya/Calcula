cmake_minimum_required(VERSION 3.22.1)
project("calc" CXX)

add_library(calc SHARED native-lib.cpp)

find_library(log-lib log)
target_link_libraries(calc ${log-lib} EGL GLESv2)