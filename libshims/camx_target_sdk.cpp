/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

#include <dlfcn.h>

__attribute__((constructor)) static void camx_set_target_sdk() {
    auto set_target_sdk = reinterpret_cast<void (*)(int)>(
            dlsym(RTLD_DEFAULT, "__loader_android_set_application_target_sdk_version"));
    if (set_target_sdk) set_target_sdk(27);
}
