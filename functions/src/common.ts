/**
 * Shared helpers for callables: auth checks, option presets, input parsing.
 */
import { getFirestore, Firestore } from "firebase-admin/firestore";
import { defineBoolean, defineString } from "firebase-functions/params";
import { DATABASE } from "./constants";
import { CallableOptions, CallableRequest, HttpsError, onCall } from "firebase-functions/v2/https";

export const ENFORCE_APP_CHECK = defineBoolean("ENFORCE_APP_CHECK", {
  default: true,
  description: "Reject callable requests without a valid App Check token.",
});

export const PLAY_PACKAGE_NAME = defineString("PLAY_PACKAGE_NAME", {
  default: "com.gopinath.onefinger",
  description: "Android application id used for Google Play Developer API calls.",
});

export const LINK_HOST = defineString("LINK_HOST", {
  default: "onefinger.baniantreee.com",
  description: "Host of the public challenge / invite landing page (Firebase Hosting, admin/link.html).",
});

export function db(): Firestore {
  return getFirestore(DATABASE);
}

export const callableOptions: CallableOptions = {
  enforceAppCheck: ENFORCE_APP_CHECK,
  cors: true,
};

/** Admin callables run from the web dashboard, which has no App Check provider. */
export const adminCallableOptions: CallableOptions = {
  enforceAppCheck: false,
  cors: true,
};

export function requireAuth(req: CallableRequest<unknown>): string {
  const uid = req.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in first.");
  return uid;
}

export function requireAdmin(req: CallableRequest<unknown>): string {
  const uid = requireAuth(req);
  if (req.auth?.token?.admin !== true) throw new HttpsError("permission-denied", "Admin only.");
  return uid;
}

type Handler<Req, Res> = (data: Req, uid: string, req: CallableRequest<Req>) => Promise<Res>;

/** A user callable: requires auth, App Check per the env flag. */
export function userCallable<Req, Res>(handler: Handler<Req, Res>) {
  return onCall<Req, Promise<Res>>(callableOptions, async (req) => handler(asObject(req.data) as Req, requireAuth(req), req));
}

/** An admin callable: requires the `admin` custom claim. */
export function adminCallable<Req, Res>(handler: Handler<Req, Res>) {
  return onCall<Req, Promise<Res>>(adminCallableOptions, async (req) => handler(asObject(req.data) as Req, requireAdmin(req), req));
}

function asObject(v: unknown): Record<string, unknown> {
  return v && typeof v === "object" && !Array.isArray(v) ? (v as Record<string, unknown>) : {};
}

export function str(v: unknown, field: string, opts: { min?: number; max?: number; pattern?: RegExp } = {}): string {
  const { min = 1, max = 200, pattern } = opts;
  if (typeof v !== "string" || v.length < min || v.length > max || (pattern && !pattern.test(v))) {
    throw new HttpsError("invalid-argument", `Invalid ${field}.`);
  }
  return v;
}

export function optStr(v: unknown, field: string, opts: { min?: number; max?: number; pattern?: RegExp } = {}): string | undefined {
  if (v === undefined || v === null || v === "") return undefined;
  return str(v, field, opts);
}

export function int(v: unknown, field: string, opts: { min?: number; max?: number } = {}): number {
  const { min = Number.MIN_SAFE_INTEGER, max = Number.MAX_SAFE_INTEGER } = opts;
  if (typeof v !== "number" || !Number.isInteger(v) || v < min || v > max) {
    throw new HttpsError("invalid-argument", `Invalid ${field}.`);
  }
  return v;
}

export function bool(v: unknown, field: string): boolean {
  if (typeof v !== "boolean") throw new HttpsError("invalid-argument", `Invalid ${field}.`);
  return v;
}

export const ID_PATTERN = /^[A-Za-z0-9_-]{1,128}$/;
export const DAY_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

export function chunk<T>(items: T[], size: number): T[][] {
  const out: T[][] = [];
  for (let i = 0; i < items.length; i += size) out.push(items.slice(i, i + size));
  return out;
}
