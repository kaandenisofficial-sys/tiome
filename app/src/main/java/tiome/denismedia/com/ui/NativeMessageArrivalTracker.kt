package tiome.denismedia.com.ui

internal data class NativeMessageArrivalKey(val id: String, val timestamp: Long)

/** Only animate messages appended after the already-rendered conversation tail. */
internal class NativeMessageArrivalTracker {
    private var initialized = false
    private var previousTailId: String? = null
    private var previousNewestTimestamp = Long.MIN_VALUE

    fun consume(messages: List<NativeMessageArrivalKey>, loading: Boolean): Set<String> {
        if (!initialized) {
            if (loading && messages.isEmpty()) return emptySet()
            initialized = true
            rememberTail(messages)
            return emptySet()
        }
        if (messages.isEmpty()) return emptySet()

        val oldTailIndex = messages.indexOfLast { it.id == previousTailId }
        val arrivals = when {
            oldTailIndex >= 0 -> messages.drop(oldTailIndex + 1).mapTo(linkedSetOf()) { it.id }
            previousTailId == null -> messages.mapTo(linkedSetOf()) { it.id }
            else -> messages.filterTo(mutableListOf()) { it.timestamp > previousNewestTimestamp }
                .mapTo(linkedSetOf()) { it.id }
        }
        rememberTail(messages)
        return arrivals
    }

    private fun rememberTail(messages: List<NativeMessageArrivalKey>) {
        if (messages.isEmpty()) return
        previousTailId = messages.last().id
        previousNewestTimestamp = maxOf(previousNewestTimestamp, messages.maxOf { it.timestamp })
    }
}
