package app.bilimorphe.patch

import android.app.Application
import app.bilimorphe.PatchEngine
import app.bilimorphe.util.Logger

/**
 * Verification patch: logs module and host version information when the host
 * application starts. It does not alter any behaviour and is used to confirm the
 * runtime pipeline is working.
 *
 * 已迁移到 libxposed 新 API（`hook(...).intercept { }`），作为其余补丁的迁移模板。
 */
object StartupProbePatch : Patch(
    name = "Startup probe",
    description = "Logs host package and version at process start.",
) {
    override fun applyTo(engine: PatchEngine) {
        val hostClass = engine.classLoader.loadClass(engine.hostClassName)
        val onCreate = hostClass.getMethod("onCreate")

        engine.module.hook(onCreate).intercept { chain ->
            val result = chain.proceed()
            val app = chain.thisObject as? Application
            if (app != null) {
                val info = runCatching {
                    app.packageManager.getPackageInfo(app.packageName, 0)
                }.getOrNull()

                Logger.i(
                    "active in ${app.packageName} " +
                        "version=${info?.versionName} code=${info?.longVersionCode}"
                )
            }
            result
        }

        Logger.i("startup probe installed")
    }
}
