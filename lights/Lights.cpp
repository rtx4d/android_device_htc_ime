/*
 * Copyright (C) 2018-2024 The LineageOS Project
 *
 * SPDX-License-Identifier: Apache-2.0
 */

#define LOG_TAG "LightService"

#include "Lights.h"

#include <android-base/logging.h>

namespace {

static constexpr int DEFAULT_MAX_BRIGHTNESS = 255;

static constexpr uint32_t kModeSteady = 1;
static constexpr uint32_t kModeBlink = 2;

static uint32_t rgbToBrightness(const HwLightState& state) {
    uint32_t color = state.color & 0x00ffffff;
    return ((77 * ((color >> 16) & 0xff)) + (150 * ((color >> 8) & 0xff)) +
            (29 * (color & 0xff))) >> 8;
}

static bool isLit(const HwLightState& state) {
    return (state.color & 0x00ffffff);
}

}  // anonymous namespace

namespace aidl {
namespace android {
namespace hardware {
namespace light {

Lights::Lights(std::pair<std::ofstream, uint32_t>&& lcd_backlight, std::ofstream&& mode_rgb)
    : mLcdBacklight(std::move(lcd_backlight)), mModeRgb(std::move(mode_rgb)) {
    auto attnFn(std::bind(&Lights::setAttentionLight, this, std::placeholders::_1));
    auto backlightFn(std::bind(&Lights::setLcdBacklight, this, std::placeholders::_1));
    auto batteryFn(std::bind(&Lights::setBatteryLight, this, std::placeholders::_1));
    auto notifFn(std::bind(&Lights::setNotificationLight, this, std::placeholders::_1));
    mLights.emplace(std::make_pair(LightType::ATTENTION, attnFn));
    mLights.emplace(std::make_pair(LightType::BACKLIGHT, backlightFn));
    mLights.emplace(std::make_pair(LightType::BATTERY, batteryFn));
    mLights.emplace(std::make_pair(LightType::NOTIFICATIONS, notifFn));
}

// Methods from ::aidl::android::hardware::light::BnLights follow.
ndk::ScopedAStatus Lights::setLightState(int32_t id, const HwLightState& state) {
    auto it = mLights.find(static_cast<LightType>(id));

    if (it == mLights.end()) {
        return ndk::ScopedAStatus::fromExceptionCode(EX_UNSUPPORTED_OPERATION);
    }

    it->second(state);

    return ndk::ScopedAStatus::ok();
}

#define AutoHwLight(light) {.id = (int32_t)light, .type = light, .ordinal = 0}

ndk::ScopedAStatus Lights::getLights(std::vector<HwLight> *_aidl_return) {
    for (auto const& light : mLights) {
        _aidl_return->push_back(AutoHwLight(light.first));
    }

    return ndk::ScopedAStatus::ok();
}

void Lights::setAttentionLight(const HwLightState& state) {
    std::lock_guard<std::mutex> lock(mLock);
    mAttentionState = state;
    setSpeakerBatteryLightLocked();
}

void Lights::setLcdBacklight(const HwLightState& state) {
    std::lock_guard<std::mutex> lock(mLock);

    uint32_t brightness = rgbToBrightness(state);

    // If max panel brightness is not the default (255),
    // apply linear scaling across the accepted range.
    if (mLcdBacklight.second != DEFAULT_MAX_BRIGHTNESS) {
        int old_brightness = brightness;
        brightness = brightness * mLcdBacklight.second / DEFAULT_MAX_BRIGHTNESS;
        LOG(VERBOSE) << "scaling brightness " << old_brightness << " => " << brightness;
    }

    mLcdBacklight.first << brightness << std::endl;
}

void Lights::setBatteryLight(const HwLightState& state) {
    std::lock_guard<std::mutex> lock(mLock);
    mBatteryState = state;
    setSpeakerBatteryLightLocked();
}

void Lights::setNotificationLight(const HwLightState& state) {
    std::lock_guard<std::mutex> lock(mLock);
    mNotificationState = state;
    setSpeakerBatteryLightLocked();
}

void Lights::setSpeakerBatteryLightLocked() {
    if (isLit(mNotificationState)) {
        setSpeakerLightLocked(mNotificationState);
    } else if (isLit(mAttentionState)) {
        setSpeakerLightLocked(mAttentionState);
    } else if (isLit(mBatteryState)) {
        setSpeakerLightLocked(mBatteryState);
    } else {
        // Lights off
        mModeRgb << "0" << std::endl;
    }
}

void Lights::setSpeakerLightLocked(const HwLightState& state) {
    uint32_t red = (state.color >> 16) & 0xff;
    uint32_t green = (state.color >> 8) & 0xff;
    uint32_t mode = kModeSteady;

    if (state.flashMode == FlashMode::TIMED && state.flashOnMs > 0 && state.flashOffMs > 0) {
        mode = kModeBlink;
    }

    if (!red && !green) {
        green = state.color & 0xff;
    }

    mModeRgb << std::hex << (mode << 24 | red << 16 | green << 8) << std::dec << std::endl;
}

}  // namespace light
}  // namespace hardware
}  // namespace android
}  // namespace aidl
