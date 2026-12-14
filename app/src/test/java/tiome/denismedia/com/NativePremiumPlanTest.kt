package tiome.denismedia.com
import org.junit.Assert.*
import org.junit.Test

class NativePremiumPlanTest {
    private val plan = NativePremiumPlan("monthly", "$4.99", 4_990_000L, "USD", "P1M")
    @Test fun realRecurringPriceRequired() { assertTrue(plan.available); assertFalse(plan.copy(formattedPrice = "").available); assertFalse(plan.copy(priceMicros = 0).available) }
    @Test fun incorrectPlanCannotBeSilentlySubstituted() { assertFalse(plan.copy(id = "weekly").available); assertFalse(plan.copy(id = "yearly").available) }
    @Test fun weeklyMustBeAWeek() { assertTrue(plan.copy(id = "weekly", billingPeriod = "P1W").available) }
    @Test fun priceOrCurrencyChangesRequireReload() { assertTrue(nativePremiumPlanMatches(plan, plan)); assertFalse(nativePremiumPlanMatches(plan, plan.copy(priceMicros = 5_000_000))); assertFalse(nativePremiumPlanMatches(plan, plan.copy(currency = "TRY"))) }
    @Test fun validPurchaseCannotSwitchPlanOrPeriod() { assertFalse(nativePremiumPlanMatches(plan, plan.copy(id = "weekly", billingPeriod = "P1W"))) }
}
