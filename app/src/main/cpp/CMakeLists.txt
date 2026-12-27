cmake_minimum_required(VERSION 3.22.1)
project("securopass_native" LANGUAGES C)

add_library(securopass_native SHARED securopass_native.c)

# Guarantee 16 KB ELF LOAD alignment for Android 15+/16 (API 35/36) devices
target_link_options(securopass_native PRIVATE "-Wl,-z,max-page-size=16384")
