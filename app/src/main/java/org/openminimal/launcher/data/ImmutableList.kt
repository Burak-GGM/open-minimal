package org.openminimal.launcher.data

import androidx.compose.runtime.Immutable

/**
 * A copied, read-only snapshot for UI parameters. Elements must themselves be immutable.
 * Unlike Kotlin's List interface this never retains a caller-owned mutable collection.
 */
@Immutable
class ImmutableList<out T> private constructor(private val values: List<T>) : AbstractList<T>() {
    override val size: Int get() = values.size
    override fun get(index: Int): T = values[index]

    operator fun plus(other: Collection<@UnsafeVariance T>): ImmutableList<T> = (values + other).toImmutableList()

    companion object {
        fun <T> copyOf(values: Collection<T>): ImmutableList<T> =
            if (values is ImmutableList<T>) values else ImmutableList(values.toList())
    }
}

fun <T> Collection<T>.toImmutableList(): ImmutableList<T> = ImmutableList.copyOf(this)
