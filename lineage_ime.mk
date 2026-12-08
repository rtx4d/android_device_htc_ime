#
# Copyright (C) 2024-2026 The LineageOS Project
#
# SPDX-License-Identifier: Apache-2.0
#

# Inherit from ime device
$(call inherit-product, device/htc/ime/device.mk)

# Inherit some common Lineage stuff.
$(call inherit-product, vendor/lineage/config/common_full_phone.mk)

# Device identifier. This must come after all inclusions.
PRODUCT_NAME := lineage_ime
PRODUCT_DEVICE := ime
PRODUCT_BRAND := HTC
PRODUCT_MODEL := U12+
PRODUCT_MANUFACTURER := HTC

PRODUCT_GMS_CLIENTID_BASE := android-htc
