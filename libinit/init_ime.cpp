/*
 * SPDX-FileCopyrightText: The CyanogenMod Project
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: BSD-3-Clause
 */

#include <string>

#include <android-base/file.h>
#include <android-base/logging.h>
#include <android-base/properties.h>

#define _REALLY_INCLUDE_SYS__SYSTEM_PROPERTIES_H_
#include <sys/_system_properties.h>

using android::base::GetProperty;
using android::base::ReadFileToString;

constexpr const char* RO_PROP_SOURCES[] = {
    nullptr, "odm.", "product.", "system.", "system_ext.", "vendor.", "vendor_dlkm.",
};

struct Variant {
    const char* mid;
    const char* suffix;
    bool dual_sim;
};

constexpr Variant kVariants[] = {
    {"2Q5510000", "dugl", true},
    {"2Q5520000", "uhl", false},
    {"2Q5530000", "dtwl", true},
};

struct Sku {
    const char* cid;
    const char* sku;
    const char* antibanding;
};

constexpr Sku kSkus[] = {
    // EMEA
    {"HTC__001", "00401", "50"}, {"HTC__002", "00401", "50"}, {"HTC__034", "00401", "50"},
    {"HTC__J15", "00401", "50"}, {"HTC__M27", "00401", "50"},
    // Russia
    {"HTC__A07", "00411", "50"},
    // US unlocked
    {"BS_US001", "00617", "60"},
    // Taiwan, Asia
    {"HTC__621", "00709", "60"}, {"HTC__626", "00709", "60"},
    // Hong Kong
    {"HTC__622", "00708", "50"},
    // India, Singapore, SEA
    {"HTC__060", "00400", "50"}, {"HTC__059", "00400", "50"}, {"HTC__039", "00400", "50"},
    // China
    {"HTCCN701", "01405", "50"},
};

void OverrideProperty(const std::string& name, const std::string& value) {
    prop_info* pi = (prop_info*)__system_property_find(name.c_str());
    if (pi != nullptr) {
        __system_property_update(pi, value.c_str(), value.size());
    } else {
        __system_property_add(name.c_str(), name.size(), value.c_str(), value.size());
    }
}

void OverrideProductProperty(const char* prop, const std::string& value) {
    for (const auto& source : RO_PROP_SOURCES) {
        std::string name = "ro.product.";
        if (source != nullptr) name += source;
        name += prop;
        OverrideProperty(name, value);
    }
}

void OverrideBuildProperty(const char* prop, const std::string& value) {
    for (const auto& source : RO_PROP_SOURCES) {
        std::string name = "ro.";
        if (source != nullptr) name += source;
        name += "build.";
        name += prop;
        OverrideProperty(name, value);
    }
}

// The Exodus 1 bootloader passes androidboot.hardware=htc_exo, but
// ro.boot.hardware keeps the value from the boot image.
bool IsExodus() {
    std::string cmdline;
    ReadFileToString("/proc/cmdline", &cmdline);
    return cmdline.find("androidboot.hardware=htc_exo") != std::string::npos;
}

void vendor_load_properties() {
    const std::string mid = GetProperty("ro.boot.mid", "");
    const std::string cid = GetProperty("ro.boot.cid", "");

    const Variant* variant = nullptr;
    for (const auto& v : kVariants) {
        if (mid == v.mid) {
            variant = &v;
            break;
        }
    }
    if (variant == nullptr) {
        LOG(WARNING) << "Unknown HTC MID '" << mid << "', keeping default properties";
        return;
    }

    std::string sku;
    std::string antibanding;
    for (const auto& s : kSkus) {
        if (cid == s.cid) {
            sku = s.sku;
            antibanding = s.antibanding;
            break;
        }
    }
    if (sku.empty() && mid == "2Q5530000") {
        sku = "01405";
        antibanding = "50";
    }

    const bool exodus = IsExodus();
    const std::string ime_name = std::string("ime") + variant->suffix;
    const std::string ime_device = "htc_" + ime_name;
    const std::string ime_full = sku.empty() ? ime_name : ime_name + "_" + sku;

    const std::string name = std::string(exodus ? "exo" : "ime") + variant->suffix;
    const std::string device = "htc_" + name;
    OverrideProductProperty("device", device);
    OverrideProductProperty("name", sku.empty() ? name : name + "_" + sku);
    if (exodus) {
        OverrideProductProperty("model", "EXODUS 1");
    }

    OverrideBuildProperty("fingerprint",
                          "htc/" + ime_full + "/" + ime_device +
                                  ":9/PQ2A.190205.003/1099005.3:user/release-keys");
    OverrideProperty("ro.build.description",
                     ime_full + "-user 9 PQ2A.190205.003 1099005.3 release-keys");

    OverrideProperty("ro.mid", mid);
    OverrideProperty("ro.cid", cid);
    OverrideProperty("persist.radio.multisim.config", variant->dual_sim ? "dsds" : "ssss");
    OverrideProperty("ro.telephony.default_network", variant->dual_sim ? "22,22" : "22");
    if (!antibanding.empty()) {
        OverrideProperty("persist.camera.antibanding", antibanding);
    }

    LOG(INFO) << (exodus ? "HTC Exodus 1" : "HTC U12+") << " variant: " << device << " sku "
              << (sku.empty() ? "unknown" : sku) << " (mid " << mid << ", cid " << cid << ")";
}
