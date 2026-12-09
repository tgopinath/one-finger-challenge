package com.gopinath.onefinger.monetization

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.gopinath.onefinger.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Premium entitlement as returned by the server (the only source of truth). */
object Entitlement {
    fun isPremium(status: String, untilMs: Long, nowMs: Long): Boolean =
        (status == "active" || status == "grace") && (untilMs == 0L || untilMs > nowMs)

    /** A purchase is sent for server verification only when Play reports it as PURCHASED. */
    fun shouldVerify(purchaseState: Int, acknowledged: Boolean): Boolean =
        purchaseState == Purchase.PurchaseState.PURCHASED && !acknowledged
}

/** Google Play Billing for the premium subscription. Verification happens on the server. */
class BillingManager(context: Context, private val onPurchase: suspend (productId: String, token: String) -> Unit) {
    private val _product = MutableStateFlow<ProductDetails?>(null)
    val product: StateFlow<ProductDetails?> = _product
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status
    private var pendingHandler: ((List<Purchase>) -> Unit)? = null

    private val client = BillingClient.newBuilder(context)
        .setListener { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) pendingHandler?.invoke(purchases)
            else if (result.responseCode == BillingClient.BillingResponseCode.USER_CANCELED) _status.value = null
            else _status.value = "Purchase failed (${result.responseCode})"
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(r: BillingResult) { if (cont.isActive) cont.resume(r.responseCode == BillingClient.BillingResponseCode.OK) }
                override fun onBillingServiceDisconnected() { if (cont.isActive) cont.resume(false) }
            })
        }
    }

    suspend fun loadProduct() {
        if (!connect()) { _status.value = "Google Play billing is unavailable on this device"; return }
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(QueryProductDetailsParams.Product.newBuilder().setProductId(BuildConfig.PREMIUM_PRODUCT_ID).setProductType(BillingClient.ProductType.SUBS).build()),
        ).build()
        val res = client.queryProductDetails(params)
        _product.value = res.productDetailsList?.firstOrNull()
        if (_product.value == null) _status.value = "Premium isn't available yet"
    }

    fun launch(activity: Activity, offerToken: String, uid: String, handle: (List<Purchase>) -> Unit) {
        val details = _product.value ?: return
        pendingHandler = handle
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).setOfferToken(offerToken).build()),
        ).setObfuscatedAccountId(sha256(uid)).build()
        client.launchBillingFlow(activity, params)
    }

    /** Sends every unacknowledged purchase to the server; the server acknowledges it. */
    suspend fun process(purchases: List<Purchase>) {
        for (p in purchases) {
            if (!Entitlement.shouldVerify(p.purchaseState, p.isAcknowledged)) continue
            runCatching { onPurchase(p.products.first(), p.purchaseToken) }
                .onSuccess { _status.value = "Premium unlocked — thank you!" }
                .onFailure { _status.value = "We couldn't verify the purchase yet. It will retry next launch." }
        }
    }

    private fun sha256(s: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    suspend fun restore() {
        if (!connect()) return
        val res = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build())
        process(res.purchasesList)
    }
}
