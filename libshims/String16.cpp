/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

#include <utils/String16.h>

using android::status_t;
using android::String16;

extern "C" status_t _ZN7android8String166removeEjj(String16* self, size_t len, size_t begin) {
    const size_t N = self->size();
    if (begin >= N) {
        *self = String16();
        return android::OK;
    }
    if (len > N - begin) len = N - begin;
    if (begin == 0 && len == N) return android::OK;
    return self->setTo(String16(*self), len, begin);
}
