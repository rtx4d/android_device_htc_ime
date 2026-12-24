#!/usr/bin/env -S PYTHONPATH=../../../tools/extract-utils python3
#
# SPDX-FileCopyrightText: 2024 The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#

import extract_utils.tools

extract_utils.tools.DEFAULT_PATCHELF_VERSION = '0_9'

from extract_utils.fixups_blob import (
    blob_fixup,
    blob_fixups_user_type,
)
from extract_utils.fixups_lib import (
    lib_fixups,
    lib_fixups_user_type,
)
from extract_utils.main import (
    ExtractUtils,
    ExtractUtilsModule,
)

namespace_imports = [
    'device/htc/ime',
    'hardware/qcom-caf/common/libqti-perfd-client',
    'hardware/qcom-caf/sdm845',
    'hardware/qcom-caf/wlan',
    'vendor/qcom/opensource/commonsys-intf/display',
    'vendor/qcom/opensource/commonsys/display',
    'vendor/qcom/opensource/dataservices',
    'vendor/qcom/opensource/display',
]


def lib_fixup_vendor_suffix(lib: str, partition: str, *args, **kwargs):
    return f'{lib}_{partition}' if partition == 'vendor' else None


lib_fixups: lib_fixups_user_type = {
    **lib_fixups,
    (
        'com.qualcomm.qti.dpm.api@1.0',
        'libcamera_client',
        'com.qualcomm.qti.imscmservice@1.0',
        'com.qualcomm.qti.imscmservice@2.0',
        'com.qualcomm.qti.imscmservice@2.1',
        'com.qualcomm.qti.imscmservice@2.2',
        'com.qualcomm.qti.uceservice@2.0',
        'com.qualcomm.qti.uceservice@2.1',
        'libmmosal',
        'vendor.qti.hardware.data.cne.internal.api@1.0',
        'vendor.qti.hardware.data.cne.internal.constants@1.0',
        'vendor.qti.hardware.data.cne.internal.server@1.0',
        'vendor.qti.hardware.data.connection@1.0',
        'vendor.qti.hardware.data.connection@1.1',
        'vendor.qti.hardware.data.dynamicdds@1.0',
        'vendor.qti.hardware.data.iwlan@1.0',
        'vendor.qti.hardware.data.qmi@1.0',
        'vendor.qti.hardware.fm@1.0',
        'vendor.qti.hardware.radio.ims@1.0',
        'vendor.qti.hardware.radio.ims@1.1',
        'vendor.qti.hardware.radio.ims@1.2',
        'vendor.qti.hardware.radio.ims@1.3',
        'vendor.qti.hardware.radio.ims@1.4',
        'vendor.qti.hardware.wifidisplaysession@1.0',
        'vendor.qti.ims.callinfo@1.0',
        'vendor.qti.ims.rcsconfig@1.0',
        'vendor.qti.imsrtpservice@2.0.so',
        'vendor.qti.imsrtpservice@2.1.so',
    ): lib_fixup_vendor_suffix,
}

blob_fixups: blob_fixups_user_type = {
    'system_ext/lib64/lib-imsvideocodec.so': blob_fixup()
        .add_needed('libgui_shim.so'),
    ('vendor/lib64/libwvhidl.so', 'vendor/lib64/mediadrm/libwvdrmengine.so'): blob_fixup()
        .add_needed('libcrypto_shim.so'),
    ('vendor/lib/libarcsoft_beautyshot.so', 'vendor/lib/libarcsoft_dualcam_refocus.so', 'vendor/lib/libarcsoft_dualcam_refocus_front.so', 'vendor/lib/libarcsoft_dualcam_refocus_rear_t.so', 'vendor/lib/libmorpho_video_refiner2.so'): blob_fixup()
        .patchelf_version('0_17_2')
        .replace_needed('libstdc++.so', 'libstdc++_vendor.so'),
    'vendor/lib/libcamera_client.so': blob_fixup()
        .add_needed('libgui_shim_vendor.so')
        .add_needed('libcamera_client_shim.so'),
    'vendor/etc/qdcm_calib_data_WQHD_JDI_TD4353_5.99_command_mode_panel.xml': blob_fixup()
        .regex_replace('NumModes="2"', 'NumModes="4"')
        .regex_replace('    </Disp_Modes>', '''        <Mode ModeID="2" DisplayID="0" IsDefaultMode="0" IsAppMode="0" Name="hal_srgb" NumOfFeatures="0" WhitePoint="0" EValue="255" BValue="100" RValue="100" DynamicRange="sdr" ColorGamut="srgb" PictureQuality="standard">
        </Mode>
        <Mode ModeID="3" DisplayID="0" IsDefaultMode="0" IsAppMode="0" Name="hal_dci_p3" NumOfFeatures="0" WhitePoint="0" EValue="255" BValue="100" RValue="100" DynamicRange="sdr" ColorGamut="dcip3" PictureQuality="standard">
        </Mode>
    </Disp_Modes>'''),
    'vendor/lib64/vendor.qti.hardware.fingerprint@1.0.so': blob_fixup()
        .replace_needed('libhidlbase.so', 'libhidlbase-v32.so'),
    'vendor/lib64/libgoodixfingerprintd_binder.so': blob_fixup()
        .add_needed('libbinder_shim.so'),
    ('vendor/lib64/libsnsdiaglog.so', 'vendor/lib/libssc.so', 'vendor/lib64/libssc.so', 'vendor/bin/sensors.qti'): blob_fixup()
        .replace_needed('libprotobuf-cpp-full.so', 'libprotobuf-cpp-full-v29.so'),
    'vendor/lib/hw/camera.qcom.so': blob_fixup()
        .replace_needed('libprotobuf-cpp-full.so', 'libprotobuf-cpp-full-v29.so')
        .add_needed('libcamx_shim.so')
        .sig_replace('F0 B5 8B B0 22 4F 05 46 23 4A 24 4B 0C 46 80 21',
                     '70 47 00 BF 22 4F 05 46 23 4A 24 4B 0C 46 80 21')
        # IPENode::UpdateClock: budget the IPE clock for 60 fps, the HAL gets
        # no session parameters, and raise the frame overhead factor from
        # 1.2 to 1.8 for preview and video at 60 fps
        .sig_replace('56 F8 00 A0 BA F1 00 0F D0 46 08 BF 4F F0 1E 08 A0 68 02 EE',
                     '56 F8 00 A0 4F F0 3C 08 C2 46 00 BF 00 BF 00 BF A0 68 02 EE')
        .sig_replace('34 F2 8C F8 86 7E 2B 00 9A 99 99 3F 5C 8F 42 3F',
                     '34 F2 8C F8 86 7E 2B 00 66 66 E6 3F 5C 8F 42 3F'),
    # Take the 60 fps sensor mode for 16:9 sessions, and for 4:3 ones up to
    # 2016 wide, instead of only when htc.camera.Fast_video_mode is set
    'vendor/lib/hw/com.qti.chi.override.so': blob_fixup()
        .sig_replace('C0 EF 50 00 4C 20 B4 A9 0A 46 42 F9 C0 0A 42 F9 8F 0A 01 F1 40 02 42 F9 CF 0A 01 F1 30 02 42 F9 CF 0A 01 F1 20 02 42 F9 CF 0A 01 F1 10 02 42 F9 CF 0A 9C AA 02 F1 40 03 43 F9 CF 0A 02 F1 30 03 43 F9 CF 0A 02 F1 20 03 43 F9',
                     '7C 98 D0 ED 06 0B BD EE E0 0B 10 EE 10 3A 3C 2B 00 F3 C1 80 01 68 42 68 01 EB C1 03 A3 EB 02 13 93 42 02 DC D3 42 80 F2 94 80 B1 F5 FC 6F 00 F3 B2 80 01 EB 41 03 A3 EB 82 03 93 42 00 F3 AB 80 D3 42 C0 F2 A8 80 00 F0 84 B8'),
    # No frame length margin over the exposure, a 1/60 s exposure would
    # stretch the frame and drop the rate under 60 fps
    'vendor/lib/camera/com.qti.sensormodule.sony_imx351.bin': blob_fixup()
        .sig_replace('00 00 00 00 00 00 30 40 33 33 33 33 33 B3 2F 40 14 00 00 00 E8 FF 00 00',
                     '00 00 00 00 00 00 30 40 33 33 33 33 33 B3 2F 40 00 00 00 00 FC FF 00 00'),
    'vendor/lib/camera/com.qti.sensormodule.sony_imx363.bin': blob_fixup()
        .sig_replace('00 00 00 00 00 00 20 40 00 00 00 00 00 00 20 40 14 00 00 00 E8 FF 00 00',
                     '00 00 00 00 00 00 20 40 00 00 00 00 00 00 20 40 00 00 00 00 FC FF 00 00'),
    'vendor/lib/hw/audio.primary.sdm845.so': blob_fixup()
        .add_needed('libprocessgroup.so')
        .replace_needed('libtinycompress_vendor.so', 'libtinycompress.so'),
}  # fmt: skip

module = ExtractUtilsModule(
    'ime',
    'htc',
    blob_fixups=blob_fixups,
    lib_fixups=lib_fixups,
    namespace_imports=namespace_imports,
)

if __name__ == '__main__':
    utils = ExtractUtils.device(module)
    utils.run()
