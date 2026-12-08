/**
 * Google Play subscription verification (androidpublisher v3, subscriptionsv2.get) and
 * server-side acknowledgement. The function's service account must be granted access
 * in Play Console (see docs/BACKEND.md).
 */
import { createHash } from "node:crypto";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions/v2";
import { HttpsError } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import type { androidpublisher_v3 } from "@googleapis/androidpublisher";
import { db, PLAY_PACKAGE_NAME, str, userCallable } from "./common";

export const PREMIUM_PRODUCT_ID = "ofc_premium";

export type PremiumStatus = "none" | "active" | "grace" | "expired";

export interface SubscriptionSummary {
  premiumStatus: PremiumStatus;
  expiryMs: number | null;
  needsAcknowledge: boolean;
  priceMicros: number | null;
  currency: string | null;
  basePlanId: string | null;
  test: boolean;
}

/** Pure: maps a SubscriptionPurchaseV2 to our premium status. */
export function summarizeSubscription(
  sub: androidpublisher_v3.Schema$SubscriptionPurchaseV2,
  productId: string,
  nowMs: number,
): SubscriptionSummary {
  const items = (sub.lineItems ?? []).filter((li) => !li.productId || li.productId === productId);
  const expiries = items.map((li) => (li.expiryTime ? Date.parse(li.expiryTime) : NaN)).filter((n) => Number.isFinite(n));
  const expiryMs = expiries.length ? Math.max(...expiries) : null;
  const state = sub.subscriptionState ?? "SUBSCRIPTION_STATE_UNSPECIFIED";
  let premiumStatus: PremiumStatus;
  switch (state) {
    case "SUBSCRIPTION_STATE_ACTIVE":
      premiumStatus = "active";
      break;
    case "SUBSCRIPTION_STATE_IN_GRACE_PERIOD":
      premiumStatus = "grace";
      break;
    case "SUBSCRIPTION_STATE_CANCELED":
      // Cancelled subscriptions stay valid until the paid period ends.
      premiumStatus = expiryMs !== null && expiryMs > nowMs ? "active" : "expired";
      break;
    case "SUBSCRIPTION_STATE_PENDING":
    case "SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED":
      premiumStatus = "none";
      break;
    default: // ON_HOLD, PAUSED, EXPIRED, UNSPECIFIED
      premiumStatus = "expired";
  }
  const price = items[0]?.autoRenewingPlan?.recurringPrice;
  const priceMicros = price ? Number(price.units ?? 0) * 1_000_000 + Math.round(Number(price.nanos ?? 0) / 1000) : null;
  return {
    premiumStatus,
    expiryMs,
    needsAcknowledge: sub.acknowledgementState === "ACKNOWLEDGEMENT_STATE_PENDING" && (premiumStatus === "active" || premiumStatus === "grace"),
    priceMicros,
    currency: price?.currencyCode ?? null,
    basePlanId: items[0]?.offerDetails?.basePlanId ?? null,
    test: !!sub.testPurchase,
  };
}

/** Value the app must pass to BillingFlowParams.setObfuscatedAccountId(). */
export function obfuscatedAccountId(uid: string): string {
  return createHash("sha256").update(uid).digest("hex");
}

/** Firestore doc id for a token (tokens are URL-safe; hash anything unusual). */
export function purchaseDocId(token: string): string {
  return /^[A-Za-z0-9._-]{1,700}$/.test(token) ? token : createHash("sha256").update(token).digest("hex");
}

async function publisher(): Promise<androidpublisher_v3.Androidpublisher> {
  const { androidpublisher, auth } = await import("@googleapis/androidpublisher");
  const client = new auth.GoogleAuth({ scopes: ["https://www.googleapis.com/auth/androidpublisher"] });
  return androidpublisher({ version: "v3", auth: client });
}

interface VerifyResult {
  premiumStatus: PremiumStatus;
  premiumUntil: number | null;
}

async function verifyAndStore(uid: string, productId: string, purchaseToken: string): Promise<VerifyResult> {
  const packageName = PLAY_PACKAGE_NAME.value();
  const purchaseRef = db().collection("purchases").doc(purchaseDocId(purchaseToken));
  const existing = await purchaseRef.get();
  if (existing.exists && existing.get("uid") !== uid) {
    throw new HttpsError("permission-denied", "Purchase belongs to another account.", { reason: "token_owned_by_other" });
  }

  const api = await publisher();
  let sub: androidpublisher_v3.Schema$SubscriptionPurchaseV2;
  try {
    const res = await api.purchases.subscriptionsv2.get({ packageName, token: purchaseToken });
    sub = res.data;
  } catch (err) {
    const status = (err as { code?: number }).code;
    logger.warn("subscriptionsv2.get failed", { uid, status });
    if (status === 400 || status === 404 || status === 410) {
      throw new HttpsError("invalid-argument", "Purchase token is not valid.", { reason: "invalid_token" });
    }
    throw new HttpsError("unavailable", "Google Play could not be reached, retry later.", { reason: "play_unavailable" });
  }

  const accountId = sub.externalAccountIdentifiers?.obfuscatedExternalAccountId;
  if (accountId && accountId !== obfuscatedAccountId(uid)) {
    throw new HttpsError("permission-denied", "Purchase belongs to another account.", { reason: "account_mismatch" });
  }

  const nowMs = Date.now();
  const summary = summarizeSubscription(sub, productId, nowMs);
  if (summary.needsAcknowledge) {
    await api.purchases.subscriptions.acknowledge({
      packageName,
      subscriptionId: productId,
      token: purchaseToken,
      requestBody: { developerPayload: uid },
    });
  }

  const batch = db().batch();
  batch.set(
    purchaseRef,
    {
      uid,
      productId,
      purchaseToken,
      state: sub.subscriptionState ?? null,
      premiumStatus: summary.premiumStatus,
      expiryTime: summary.expiryMs ? Timestamp.fromMillis(summary.expiryMs) : null,
      basePlanId: summary.basePlanId,
      priceMicros: summary.priceMicros,
      currency: summary.currency,
      test: summary.test,
      linkedPurchaseToken: sub.linkedPurchaseToken ?? null,
      acknowledged: true,
      verifiedAt: FieldValue.serverTimestamp(),
      ...(existing.exists ? {} : { firstVerifiedAt: FieldValue.serverTimestamp() }),
    },
    { merge: true },
  );
  if (sub.linkedPurchaseToken) {
    batch.set(db().collection("purchases").doc(purchaseDocId(sub.linkedPurchaseToken)), { supersededBy: purchaseToken }, { merge: true });
  }
  batch.set(
    db().collection("users").doc(uid),
    {
      premiumStatus: summary.premiumStatus,
      premiumUntil: summary.expiryMs ? Timestamp.fromMillis(summary.expiryMs) : null,
      premiumPurchaseToken: purchaseToken,
    },
    { merge: true },
  );
  await batch.commit();
  return { premiumStatus: summary.premiumStatus, premiumUntil: summary.expiryMs };
}

export const verifyPurchase = userCallable<{ productId: string; purchaseToken: string }, VerifyResult>(async (data, uid) => {
  const productId = str(data.productId, "productId", { max: 100 });
  if (productId !== PREMIUM_PRODUCT_ID) throw new HttpsError("invalid-argument", "Unknown product.", { reason: "unknown_product" });
  const purchaseToken = str(data.purchaseToken, "purchaseToken", { min: 10, max: 4096 });
  return verifyAndStore(uid, productId, purchaseToken);
});

/** Daily: re-checks premium users whose paid period ended (renewals, cancellations). */
export const refreshPremium = onSchedule({ schedule: "30 1 * * *", timeZone: "UTC" }, async () => {
  const now = Timestamp.now();
  const due = await db()
    .collection("users")
    .where("premiumStatus", "in", ["active", "grace"])
    .where("premiumUntil", "<", now)
    .limit(500)
    .get();
  for (const user of due.docs) {
    const token = user.get("premiumPurchaseToken");
    try {
      if (typeof token !== "string") throw new Error("no token");
      await verifyAndStore(user.id, PREMIUM_PRODUCT_ID, token);
    } catch (err) {
      if (err instanceof HttpsError && err.code === "unavailable") continue; // retry tomorrow
      logger.info("premium expired", { uid: user.id, err: String(err) });
      await user.ref.update({ premiumStatus: "expired" });
    }
  }
});
