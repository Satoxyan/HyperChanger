// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.os4.systemuihook

import io.github.libxposed.api.XposedModule
import java.util.concurrent.Executors

object HookModuleSafety {
    // One install queue per process keeps the existing module/package installation order off the
    // main thread, so startup and plugin loading cannot be blocked by hook registration.
    private val installExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "hc-hook-install").apply { isDaemon = true }
    }

    @JvmStatic
    fun deferInstall(task: Runnable) {
        installExecutor.execute {
            runCatching(task::run).onFailure { error ->
                ModuleLogger.emit(android.util.Log.ERROR, "HyperChanger", "Deferred hook installation failed", error)
            }
        }
    }

    @JvmStatic
    fun enter(module: XposedModule, packageName: String): Boolean {
        val prefs = module.getRemotePreferences(REMOTE_PREFERENCE_GROUP)
        HookModuleLogger.attach(module, prefs)
        return ModuleSafetyRuntime.initialize(prefs, packageName)
    }
}
