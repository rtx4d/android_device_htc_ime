/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

#define LOG_TAG "vendor.lineage.touch-service.ime"

#include "TouchscreenGesture.h"

#include <android-base/file.h>
#include <android-base/logging.h>
#include <android-base/stringprintf.h>

#include <cstdlib>
#include <map>
#include <mutex>

namespace aidl {
namespace vendor {
namespace lineage {
namespace touch {

namespace {

constexpr const char* kGestureControlPath =
        "/sys/devices/virtual/htc_sensorhub/sensor_hub/gesture_control";

struct GestureInfo {
    int32_t keycode;
    const char* name;
    uint32_t bit;
};

const std::map<int32_t, GestureInfo> kGestureInfoMap = {
        {0, {0x282, "One finger up swipe", 2}},
        {1, {0x280, "One finger left swipe", 4}},
        {2, {0x281, "One finger right swipe", 5}},
        {3, {0x284, "Two swipes down", 6}},
};

std::mutex gMaskLock;

}  // anonymous namespace

ndk::ScopedAStatus TouchscreenGesture::getSupportedGestures(std::vector<Gesture>* _aidl_return) {
    std::vector<Gesture> gestures;

    for (const auto& [id, info] : kGestureInfoMap) {
        gestures.push_back({id, info.name, info.keycode});
    }

    *_aidl_return = gestures;
    return ndk::ScopedAStatus::ok();
}

ndk::ScopedAStatus TouchscreenGesture::setGestureEnabled(const Gesture& gesture, bool enabled) {
    const auto it = kGestureInfoMap.find(gesture.id);
    if (it == kGestureInfoMap.end()) {
        return ndk::ScopedAStatus::fromExceptionCode(EX_UNSUPPORTED_OPERATION);
    }

    std::lock_guard<std::mutex> lock(gMaskLock);

    std::string buf;
    if (!android::base::ReadFileToString(kGestureControlPath, &buf)) {
        PLOG(ERROR) << "Failed to read " << kGestureControlPath;
        return ndk::ScopedAStatus::fromExceptionCode(EX_ILLEGAL_STATE);
    }

    uint32_t mask = std::strtoul(buf.c_str(), nullptr, 16);
    if (enabled) {
        mask |= 1u << it->second.bit;
    } else {
        mask &= ~(1u << it->second.bit);
    }

    if (!android::base::WriteStringToFile(android::base::StringPrintf("%x", mask),
                                          kGestureControlPath)) {
        PLOG(ERROR) << "Failed to write " << kGestureControlPath;
        return ndk::ScopedAStatus::fromExceptionCode(EX_ILLEGAL_STATE);
    }

    return ndk::ScopedAStatus::ok();
}

}  // namespace touch
}  // namespace lineage
}  // namespace vendor
}  // namespace aidl
