package app.bilimorphe.patch.feature

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import app.bilimorphe.PatchEngine
import app.bilimorphe.SettingsActivity
import app.bilimorphe.patch.Patch
import app.bilimorphe.patch.ProcessScope
import app.bilimorphe.util.Logger
import java.lang.reflect.Proxy

object SettingsEntryFeature : Patch(
    name = "Settings entry",
    description = "Adds an appearance settings entry to the host preference screen.",
    scope = ProcessScope.MAIN_ONLY,
) {
    private const val HOST_FRAGMENT =
        "com.bilibili.app.preferences.BiliPreferencesActivity\$BiliPreferencesFragment"
    private const val ENTRY_KEY = "bilimorphe_settings_entry"

    override fun applyTo(engine: PatchEngine) {
        val fragmentClass = engine.findClass(HOST_FRAGMENT) ?: return
        val preferenceClass = engine.findClass("androidx.preference.Preference") ?: return
        val onCreatePreferences = fragmentClass.getDeclaredMethod(
            "onCreatePreferences", Bundle::class.java, String::class.java,
        )
        engine.module.hook(onCreatePreferences).intercept { chain ->
            val result = chain.proceed()
            val fragment = chain.thisObject
            if (fragment != null && chain.getArg(1) == null) {
                runCatching { injectEntry(fragment, preferenceClass) }
                    .onFailure { Logger.e("[settings_entry] inject failed", it) }
            }
            result
        }
        Logger.i("[settings_entry] armed on $HOST_FRAGMENT")
    }

    private fun injectEntry(fragment: Any, preferenceClass: Class<*>) {
        val fragmentClass = fragment.javaClass
        val activity = fragmentClass.getMethod("getActivity").invoke(fragment) as? Activity ?: return
        val screen = fragmentClass.getMethod("getPreferenceScreen").invoke(fragment) ?: return
        val screenClass = screen.javaClass
        if (screenClass.getMethod("findPreference", CharSequence::class.java).invoke(screen, ENTRY_KEY) != null) {
            return
        }

        val context = fragmentClass.getMethod("getContext").invoke(fragment) as? Context ?: activity
        val row = preferenceClass.getConstructor(Context::class.java).newInstance(context)
        preferenceClass.getMethod("setKey", String::class.java).invoke(row, ENTRY_KEY)
        preferenceClass.getMethod("setTitle", CharSequence::class.java).invoke(row, "bilimorphe 外观设置")
        preferenceClass.getMethod("setSummary", CharSequence::class.java)
            .invoke(row, "显示大小、首页推荐封面和关注按钮")
        preferenceClass.getMethod("setPersistent", Boolean::class.javaPrimitiveType).invoke(row, false)
        preferenceClass.getMethod("setOrder", Int::class.javaPrimitiveType).invoke(row, -1)

        // The host obfuscates the listener type, but keeps the setter and callback names.
        val setClick = preferenceClass.methods.single {
            it.name == "setOnPreferenceClickListener" && it.parameterCount == 1
        }
        val listener = setClick.parameterTypes.single()
        setClick.invoke(row, Proxy.newProxyInstance(listener.classLoader, arrayOf(listener)) { proxy, method, args ->
            when (method.name) {
                "onPreferenceClick" -> {
                    runCatching {
                        activity.startActivity(Intent(Intent.ACTION_MAIN).apply {
                            addCategory("de.robv.android.xposed.category.MODULE_SETTINGS")
                            setClassName("app.bilimorphe", "app.bilimorphe.SettingsActivity")
                            putExtra(SettingsActivity.EXTRA_SHOW_APPEARANCE, true)
                        })
                    }
                        .onFailure {
                            Logger.e("[settings_entry] launch failed", it)
                            Toast.makeText(activity, "未能打开 bilimorphe 设置", Toast.LENGTH_SHORT).show()
                        }
                    true
                }
                "equals" -> proxy === args?.get(0)
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> ENTRY_KEY
                else -> null
            }
        })

        if (screenClass.getMethod("addPreference", preferenceClass).invoke(screen, row) == true) {
            Logger.i("[settings_entry] entry injected into ${fragmentClass.name}")
        }
    }
}
