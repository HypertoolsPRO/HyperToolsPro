package io.github.hypertoolspro.compose.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

internal class GlassScrollTracker(
    val active: State<Boolean>,
    val connection: NestedScrollConnection,
)

/**
 * Tracks any descendant LazyList/Pager/scrollable fling at one point near the app root.
 *
 * A 140 ms debounce keeps the fast path active through flings; idle composition has no polling.
 */
@Composable
internal fun rememberGlassScrollTracker(): GlassScrollTracker {
    val active = remember { mutableStateOf(false) }
    val signal = remember { mutableLongStateOf(0L) }
    val connection = remember(signal) {
        object : NestedScrollConnection {
            fun mark(x: Float, y: Float) {
                if (x != 0f || y != 0f) signal.longValue = System.nanoTime()
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                mark(available.x, available.y)
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                mark(consumed.x, consumed.y)
                mark(available.x, available.y)
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                mark(available.x, available.y)
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                mark(consumed.x, consumed.y)
                mark(available.x, available.y)
                return Velocity.Zero
            }
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { signal.longValue }.collectLatest { value ->
            if (value == 0L) return@collectLatest
            active.value = true
            delay(140)
            active.value = false
        }
    }
    return remember(active, connection) { GlassScrollTracker(active, connection) }
}
