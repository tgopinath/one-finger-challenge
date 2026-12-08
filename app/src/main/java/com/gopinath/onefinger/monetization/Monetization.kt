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
import com.gopinath.onefinger.data.model.AdCounters
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Interstitial frequency rules (pure, unit tested):
 * only after a finished run, at most every [EVERY_RUNS] runs and [MIN_GAP_MS], never for the
 * next [QUICK_RETRY_GRACE] runs after a quick retry, never for premium, never in daily or
 * tournament flows.
 */
object AdPolicy {
    const val EVERY_RUNS = 3
    const val MIN_GAP_MS = 4 * 60_000L
    const val QUICK_RETRY_MS = 10_000L
    const val QUICK_RETRY_GRACE = 2

    fun onRunFinished(c: AdCounters): AdCounters = c.copy(runsSinceInterstitial = c.runsSinceInterstitial + 1)

    /** Called when the player taps Retry; [msOnGameOver] = time spent on the game-over screen. */
    fun onRetry(c: AdCounters, msOnGameOver: Long): AdCounters =
        if (msOnGameOver < QUICK_RETRY_MS) c.copy(quickRetries = QUICK_RETRY_GRACE) else c

    fun shouldShowInterstitial(c: AdCounters, nowMs: Long, premium: Boolean, competitiveFlow: Boolean): Boolean {
        if (premium || competitiveFlow) return false
        if (c.quickRetries > 0) return false
        if (c.runsSinceInterstitial < EVERY_RUNS) return false
        return nowMs - c.lastInterstitialAt >= MIN_GAP_MS
    }

    fun onInterstitialShown(c: AdCounters, nowMs: Long) = c.copy(runsSinceInterstitial = 0, lastInterstitialAt = nowMs)

    /** Each finished run uses up one run of quick-retry grace. */
    fun consumeGrace(c: AdCounters) = if (c.quickRetries > 0) c.copy(quickRetries = c.quickRetries - 1) else c
}

/** AdMob with Google UMP consent. Ads load only after consent allows it. */
class AdsManager(private val context: Context) {
    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private val initialised = AtomicBoolean(false)
    private val _rewardedReady = MutableStateFlow(false)
    val rewardedReady: StateFlow<Boolean> = _rewardedReady

    fun gatherConsent(activity: Activity) {
        val info = UserMessagingPlatform.getConsentInformation(activity)
        info.requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { _ -> if (info.canRequestAds()) init() }
        }, { _ -> if (info.canRequestAds()) init() })
        if (info.canRequestAds()) init()
    }

    fun privacyOptionsRequired(activity: Activity): Boolean =
        UserMessagingPlatform.getConsentInformation(activity).privacyOptionsRequirementStatus ==
            com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions(activity: Activity) = UserMessagingPlatform.showPrivacyOptionsForm(activity) { }

    private fun init() {
        if (!initialised.compareAndSet(false, true)) return
        MobileAds.initialize(context) { loadInterstitial(); loadRewarded() }
    }

    private fun loadInterstitial() {
        val id = BuildConfig.ADMOB_INTERSTITIAL_ID.ifBlank { return }
        InterstitialAd.load(context, id, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad }
            override fun onAdFailedToLoad(error: LoadAdError) { interstitial = null }
        })
    }

    private fun loadRewarded() {
        val id = BuildConfig.ADMOB_REWARDED_ID.ifBlank { return }
        RewardedAd.load(context, id, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) { rewarded = ad; _rewardedReady.value = true }
            override fun onAdFailedToLoad(error: LoadAdError) { rewarded = null; _rewardedReady.value = false }
        })
    }

    /** Shows an interstitial if one is loaded; returns whether it was shown. */
    fun showInterstitial(activity: Activity, onDone: () -> Unit): Boolean {
        val ad = interstitial ?: return false.also { onDone() }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { interstitial = null; loadInterstitial(); onDone() }
            override fun onAdFailedToShowFullScreenContent(e: AdError) { interstitial = null; loadInterstitial(); onDone() }
        }
        ad.show(activity)
        return true
    }

    /** Shows a rewarded ad; resumes with a nonce when the reward was earned, else null. */
    suspend fun showRewarded(activity: Activity): String? = suspendCancellableCoroutine { cont ->
        val ad = rewarded
        if (ad == null) { cont.resume(null); return@suspendCancellableCoroutine }
        var earned: String? = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewarded = null; _rewardedReady.value = false; loadRewarded()
                if (cont.isActive) cont.resume(earned)
            }
            override fun onAdFailedToShowFullScreenContent(e: AdError) {
                rewarded = null; _rewardedReady.value = false; loadRewarded()
                if (cont.isActive) cont.resume(null)
            }
        }
        ad.show(activity) { earned = UUID.randomUUID().toString() }
    }
}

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
