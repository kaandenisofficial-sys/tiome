package tiome.denismedia.com

data class NativePremiumPlan(val id: String, val formattedPrice: String, val priceMicros: Long, val currency: String, val billingPeriod: String) {
    val available: Boolean get() = formattedPrice.isNotBlank() && priceMicros > 0L && currency.isNotBlank() &&
        (id == "weekly" && billingPeriod == "P1W" || id == "monthly" && billingPeriod == "P1M")
    val renewalLabel: String get() = if (id == "weekly") "Haftalık olarak otomatik yenilenir." else "Aylık olarak otomatik yenilenir."
}

internal fun nativePremiumPlanMatches(shown: NativePremiumPlan, current: NativePremiumPlan): Boolean =
    shown.available && current.available && shown.id == current.id && shown.priceMicros == current.priceMicros &&
        shown.currency == current.currency && shown.billingPeriod == current.billingPeriod
