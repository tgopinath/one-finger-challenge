import { test } from "node:test";
import assert from "node:assert/strict";
import { purchaseDocId, summarizeSubscription } from "../src/billing";

const NOW = Date.parse("2026-12-08T10:00:00Z");
const future = "2027-01-08T10:00:00Z";
const past = "2026-12-01T10:00:00Z";
const line = (expiryTime: string) => ({
  productId: "ofc_premium",
  expiryTime,
  offerDetails: { basePlanId: "monthly" },
  autoRenewingPlan: { recurringPrice: { units: "99", nanos: 500_000_000, currencyCode: "INR" } },
});

test("active subscription needing acknowledgement", () => {
  const s = summarizeSubscription(
    { subscriptionState: "SUBSCRIPTION_STATE_ACTIVE", acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING", lineItems: [line(future)] },
    "ofc_premium",
    NOW,
  );
  assert.equal(s.premiumStatus, "active");
  assert.equal(s.needsAcknowledge, true);
  assert.equal(s.expiryMs, Date.parse(future));
  assert.equal(s.priceMicros, 99_500_000);
  assert.equal(s.basePlanId, "monthly");
});

test("state mapping", () => {
  const map = (state: string, exp = future) => summarizeSubscription({ subscriptionState: state, lineItems: [line(exp)] }, "ofc_premium", NOW).premiumStatus;
  assert.equal(map("SUBSCRIPTION_STATE_IN_GRACE_PERIOD"), "grace");
  assert.equal(map("SUBSCRIPTION_STATE_CANCELED"), "active");
  assert.equal(map("SUBSCRIPTION_STATE_CANCELED", past), "expired");
  assert.equal(map("SUBSCRIPTION_STATE_ON_HOLD"), "expired");
  assert.equal(map("SUBSCRIPTION_STATE_EXPIRED"), "expired");
  assert.equal(map("SUBSCRIPTION_STATE_PENDING"), "none");
});

test("purchase doc ids", () => {
  assert.equal(purchaseDocId("abc.DEF-123_x"), "abc.DEF-123_x");
  assert.match(purchaseDocId("a/b"), /^[0-9a-f]{64}$/);
});
