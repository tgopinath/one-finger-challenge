package com.baniantree.signin

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * [GoogleSignIn.auto] for Compose apps: the Google ID token, or null when there is nobody to sign in, the person
 * closed the sheet, they signed out earlier, or it failed (the normal sign-in buttons are still there).
 */
suspend fun autoGoogleIdToken(context: Context, webClientId: String, nonce: String? = null, returningOnly: Boolean = false): String? {
    var c: Context? = context
    while (c is ContextWrapper && c !is Activity) c = c.baseContext
    val activity = c as? Activity ?: return null
    if (webClientId.isBlank()) return null
    return suspendCancellableCoroutine { cont ->
        GoogleSignIn.auto(activity, webClientId, nonce, returningOnly) { token, error ->
            if (error != null) Log.i("GoogleSignIn", "Automatic sign-in skipped: ${error.message}")
            if (cont.isActive) cont.resume(token)
        }
    }
}
