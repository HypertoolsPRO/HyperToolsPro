package io.github.hypertoolspro

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import java.util.Locale

/** Compose 可观察的多语言读取器；系统 Hook 进程只使用无 Compose 依赖的 AppText。 */
internal object AppTextUi {
    private val revision = mutableStateOf(0)

    fun refresh(context: Context) {
        AppText.refresh(context)
        revision.value += 1
    }

    fun tr(source: String): String {
        revision.value
        return AppText.tr(source)
    }

    fun trFmt(source: String, vararg args: Any?): String =
        String.format(Locale.ROOT, tr(source), *args)
}
