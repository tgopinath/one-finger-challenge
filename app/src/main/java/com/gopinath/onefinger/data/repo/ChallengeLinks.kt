package com.gopinath.onefinger.data.repo

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Friend challenge links carry the game, seed, target and challenger name in the query string,
 * so a challenge still works when the server lookup fails (or in a local-mode build).
 *   https://<host>/c/<id>?g=tap_rush&s=123&t=420&n=Gopi
 *   onefinger://challenge/<id>?g=…
 */
object ChallengeLinks {
    data class Parsed(val id: String, val game: String, val seed: Long, val target: Int, val name: String)

    fun build(host: String, id: String, game: String, seed: Long, target: Int, name: String): String =
        "https://$host/c/$id?g=$game&s=$seed&t=$target&n=${URLEncoder.encode(name, "UTF-8")}"

    fun inviteLink(host: String, referralCode: String): String = "https://$host/i/$referralCode"

    fun parse(link: String): Parsed? = runCatching {
        val uri = URI(link.trim())
        val id: String = when (uri.scheme) {
            "https", "http" -> uri.path.removePrefix("/c/").takeIf { uri.path.startsWith("/c/") }
            "onefinger" -> uri.path.removePrefix("/").takeIf { uri.host == "challenge" }
            else -> null
        }?.takeIf { it.isNotBlank() && !it.contains('/') } ?: return null
        val q = (uri.rawQuery ?: "").split('&').filter { '=' in it }.associate {
            val (k, v) = it.split('=', limit = 2)
            k to URLDecoder.decode(v, "UTF-8")
        }
        Parsed(
            id = id,
            game = q["g"] ?: return null,
            seed = q["s"]?.toLongOrNull() ?: return null,
            target = q["t"]?.toIntOrNull() ?: 0,
            name = q["n"]?.take(24) ?: "A friend",
        )
    }.getOrNull()

    fun parseInvite(link: String): String? = runCatching {
        val uri = URI(link.trim())
        when (uri.scheme) {
            "https", "http" -> uri.path.removePrefix("/i/").takeIf { uri.path.startsWith("/i/") }
            "onefinger" -> uri.path.removePrefix("/").takeIf { uri.host == "invite" }
            else -> null
        }?.takeIf { it.matches(Regex("[A-Za-z0-9]{4,12}")) }
    }.getOrNull()
}
