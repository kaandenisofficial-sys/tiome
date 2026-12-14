package tiome.denismedia.com.data

/** A stale listener must not restore spent quotas or erase cached progress. */
fun mergeNativeAccountProfile(current: NativeProfile, incoming: NativeProfile): NativeProfile {
    if (incoming.id != current.id || incoming.updatedAt <= current.updatedAt) return current
    if (!incoming.isUsableAccount()) return current
    val progress = (current.chatProgress.keys + incoming.chatProgress.keys).associateWith { maxOf(current.chatProgress[it] ?: 0, incoming.chatProgress[it] ?: 0) }
    return incoming.copy(chatProgress = progress, distanceKm = incoming.distanceKm ?: current.distanceKm)
}
