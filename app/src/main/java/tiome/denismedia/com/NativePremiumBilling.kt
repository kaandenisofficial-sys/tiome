package tiome.denismedia.com

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

data class NativePremiumPurchase(
    val purchased: Boolean,
    val pending: Boolean,
    val productId: String,
    val basePlanId: String,
    val token: String,
    val orderId: String,
)

/** Direct Play Billing replacement for the former Capacitor billing bridge. */
class NativePremiumBilling(context: Context) : PurchasesUpdatedListener {
    private val appContext = context.applicationContext
    private var client: BillingClient? = null
    private var pendingProductId = ""
    private var pendingBasePlanId = ""
    private var pendingCallback: ((Result<NativePremiumPurchase>) -> Unit)? = null

    fun purchase(activity: Activity, productId: String = "tiome_premium", basePlanId: String, accountId: String, displayedPlan: NativePremiumPlan? = null, callback: (Result<NativePremiumPurchase>) -> Unit) {
        if (basePlanId.isBlank()) {
            callback(Result.failure(IllegalArgumentException("Google Play plan is unavailable.")))
            return
        }
        if (pendingCallback != null) {
            callback(Result.failure(IllegalStateException("Another Google Play purchase is already running.")))
            return
        }
        pendingProductId = productId
        pendingBasePlanId = basePlanId
        pendingCallback = callback
        ensureReady { queryAndLaunch(activity, productId, basePlanId, accountId, displayedPlan) }
    }

    fun loadPlans(callback: (Result<List<NativePremiumPlan>>) -> Unit) {
        ensureReady(onFailure = { callback(Result.failure(IllegalStateException("Fiyatlar şu anda yüklenemedi. Tekrar dene."))) }) {
            val product = QueryProductDetailsParams.Product.newBuilder().setProductId("tiome_premium").setProductType(BillingClient.ProductType.SUBS).build()
            activeClient().queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()) { result, details ->
                val offers = details.productDetailsList.firstOrNull { it.productId == "tiome_premium" }?.subscriptionOfferDetails.orEmpty()
                val plans = offers.filter { it.offerId == null }.mapNotNull(::plan).filter { it.available }.distinctBy { it.id }
                if (result.responseCode == BillingClient.BillingResponseCode.OK && plans.isNotEmpty()) callback(Result.success(plans))
                else callback(Result.failure(IllegalStateException("Fiyatlar şu anda yüklenemedi. Tekrar dene.")))
            }
        }
    }

    private fun plan(offer: ProductDetails.SubscriptionOfferDetails): NativePremiumPlan? {
        val phase = offer.pricingPhases.pricingPhaseList.singleOrNull() ?: return null
        if (phase.recurrenceMode != ProductDetails.RecurrenceMode.INFINITE_RECURRING) return null
        return NativePremiumPlan(offer.basePlanId, phase.formattedPrice, phase.priceAmountMicros, phase.priceCurrencyCode, phase.billingPeriod)
    }

    fun restore(productId: String = "tiome_premium", callback: (Result<NativePremiumPurchase?>) -> Unit) {
        ensureReady(onFailure = { message -> callback(Result.failure(IllegalStateException(message))) }) {
            activeClient().queryPurchasesAsync(
                QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build(),
            ) { result, purchases ->
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    callback(Result.failure(IllegalStateException(error("Google Play subscriptions could not load", result))))
                    return@queryPurchasesAsync
                }
                val purchase = purchases.firstOrNull { it.products.contains(productId) }
                if (purchase == null) callback(Result.success(null))
                else acknowledgeAndReturn(purchase, productId, "") { result ->
                    callback(result.map { it as NativePremiumPurchase? })
                }
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        val callback = pendingCallback ?: return
        if (result.responseCode == BillingClient.BillingResponseCode.USER_CANCELED) {
            clearPending()
            callback(Result.failure(IllegalStateException("Purchase cancelled.")))
            return
        }
        if (result.responseCode != BillingClient.BillingResponseCode.OK || purchases == null) {
            clearPending()
            callback(Result.failure(IllegalStateException(error("Google Play purchase failed", result))))
            return
        }
        val productId = pendingProductId
        val basePlanId = pendingBasePlanId
        val purchase = purchases.firstOrNull { it.products.contains(productId) }
        if (purchase == null) {
            clearPending()
            callback(Result.failure(IllegalStateException("Google Play returned a different product.")))
            return
        }
        acknowledgeAndReturn(purchase, productId, basePlanId) { purchaseResult ->
            clearPending()
            callback(purchaseResult)
        }
    }

    fun close() {
        client?.endConnection()
        client = null
        clearPending()
    }

    private fun ensureReady(onFailure: (String) -> Unit = ::failPending, whenReady: () -> Unit) {
        val active = client ?: BillingClient.newBuilder(appContext)
            .setListener(this)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()
            .also { client = it }
        if (active.isReady) {
            whenReady()
            return
        }
        active.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) whenReady()
                else onFailure(error("Google Play Billing connection failed", result))
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    private fun queryAndLaunch(activity: Activity, productId: String, basePlanId: String, accountId: String, displayedPlan: NativePremiumPlan?) {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(productId)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        activeClient().queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build(),
        ) { result, detailsResult ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                failPending(error("Google Play product could not load", result))
                return@queryProductDetailsAsync
            }
            val details = detailsResult.productDetailsList.firstOrNull { it.productId == productId }
            val offer = details?.subscriptionOfferDetails?.firstOrNull { it.basePlanId == basePlanId && it.offerId == null }
            if (details == null || offer == null) {
                failPending("Google Play plan is unavailable.")
                return@queryProductDetailsAsync
            }
            val currentPlan = plan(offer)
            if (displayedPlan == null || currentPlan == null || !nativePremiumPlanMatches(displayedPlan, currentPlan)) {
                failPending("Fiyat değişti. Planları yeniden yükle.")
                return@queryProductDetailsAsync
            }
            val item = BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details)
                .setOfferToken(offer.offerToken)
                .build()
            val params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(listOf(item))
                .apply { if (accountId.isNotBlank()) setObfuscatedAccountId(accountId) }
                .build()
            val launch = activeClient().launchBillingFlow(activity, params)
            if (launch.responseCode != BillingClient.BillingResponseCode.OK) failPending(error("Google Play purchase screen could not open", launch))
        }
    }

    private fun acknowledgeAndReturn(purchase: Purchase, productId: String, basePlanId: String, callback: (Result<NativePremiumPurchase>) -> Unit) {
        val value = NativePremiumPurchase(
            purchased = purchase.purchaseState == Purchase.PurchaseState.PURCHASED,
            pending = purchase.purchaseState == Purchase.PurchaseState.PENDING,
            productId = productId,
            basePlanId = basePlanId,
            token = purchase.purchaseToken,
            orderId = purchase.orderId.orEmpty(),
        )
        if (purchase.purchaseState == Purchase.PurchaseState.PENDING || purchase.purchaseState != Purchase.PurchaseState.PURCHASED || purchase.isAcknowledged) {
            callback(Result.success(value))
            return
        }
        activeClient().acknowledgePurchase(
            AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build(),
        ) { result ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) callback(Result.success(value))
            else callback(Result.failure(IllegalStateException(error("Google Play purchase could not acknowledge", result))))
        }
    }

    private fun activeClient(): BillingClient = checkNotNull(client)

    private fun failPending(message: String) {
        val callback = pendingCallback
        clearPending()
        callback?.invoke(Result.failure(IllegalStateException(message)))
    }

    private fun clearPending() {
        pendingProductId = ""
        pendingBasePlanId = ""
        pendingCallback = null
    }

    private fun error(prefix: String, result: BillingResult): String = "$prefix (${result.responseCode}): ${result.debugMessage}"
}
