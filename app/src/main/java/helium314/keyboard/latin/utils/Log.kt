// SPDX-License-Identifier: GPL-3.0-only
// Changed on 2026-12-29 for this app, see NOTICE.md.
package helium314.keyboard.latin.utils

/**
 * A keyboard sees every password, so nothing that may contain typed text is ever logged. All logging of the app goes through here:
 * messages are dropped, for problems only the type of the exception and the place in our code are kept, never its message.
 * The parameters stay, so that the many callers do not need to change.
 */
@Suppress("UNUSED_PARAMETER")
object Log {
    @JvmStatic fun wtf(tag: String?, message: String) = Unit
    @JvmStatic fun e(tag: String?, message: String, e: Throwable?) = problem(tag, e)
    @JvmStatic fun e(tag: String?, message: String) = Unit
    @JvmStatic fun w(tag: String?, message: String, e: Throwable?) = problem(tag, e)
    @JvmStatic fun w(tag: String?, message: String) = Unit
    @JvmStatic fun i(tag: String?, message: String, e: Throwable?) = Unit
    @JvmStatic fun i(tag: String?, message: String) = Unit
    @JvmStatic fun d(tag: String?, message: String, e: Throwable?) = Unit
    @JvmStatic fun d(tag: String?, message: String) = Unit
    @JvmStatic fun v(tag: String?, message: String) = Unit

    private fun problem(tag: String?, e: Throwable?) {
        if (e == null) return
        val place = e.stackTrace.firstOrNull { it.className.startsWith("helium314.") || it.className.startsWith("com.android.inputmethod.") }
        android.util.Log.w(tag, "${e.javaClass.name} at ${place?.className}:${place?.lineNumber}")
    }
}
