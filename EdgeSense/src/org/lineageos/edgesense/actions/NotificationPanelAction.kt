/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License
 */

package org.lineageos.edgesense.actions

import android.app.StatusBarManager
import android.content.Context
import android.os.PowerManager

class NotificationPanelAction(context: Context) : Action(context) {
    private val pm = context.getSystemService(PowerManager::class.java)
    private val sbm = context.getSystemService(StatusBarManager::class.java)

    override fun canRun() = pm.isInteractive()
    override fun canRunWhenScreenOff() = false

    override fun run() {
        sbm.expandNotificationsPanel()
    }
}
