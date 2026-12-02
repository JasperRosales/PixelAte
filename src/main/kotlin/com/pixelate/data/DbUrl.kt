package com.pixelate.data

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * A Postgres connection string as Neon gives it
 * (postgresql://user:password@host/db?sslmode=require), turned into what JDBC wants.
 */
data class DbUrl(val host: String, val port: Int, val database: String, val user: String, val password: String) {

    /** prepareThreshold=0 keeps statements unnamed, which Neon's connection pooler needs. */
    fun jdbc(extra: String = ""): String =
        "jdbc:postgresql://$host:$port/$database?sslmode=require&prepareThreshold=0&ApplicationName=PixelAte$extra"

    fun asUri(): String =
        "postgresql://${enc(user)}:${enc(password)}@$host/$database?sslmode=require"

    fun withLogin(user: String, password: String) = copy(user = user, password = password)

    /** Neon's pooled endpoint is the same host with "-pooler" after the endpoint id. */
    fun pooled(): DbUrl =
        if (!host.contains(".neon.tech") || host.substringBefore('.').endsWith("-pooler")) this
        else copy(host = host.substringBefore('.') + "-pooler." + host.substringAfter('.'))

    companion object {
        fun parse(raw: String): DbUrl {
            val text = raw.trim().removeSurrounding("\"").removeSurrounding("'").removePrefix("jdbc:")
                .replaceFirst(Regex("^postgres://"), "postgresql://")
            require(text.startsWith("postgresql://")) { "Paste a connection string that starts with postgresql://" }
            val uri = try { URI(text) } catch (e: Exception) {
                throw IllegalArgumentException("That connection string isn't valid.")
            }
            val host = uri.host ?: throw IllegalArgumentException("The connection string has no host.")
            val params = uri.rawQuery.orEmpty().split('&').filter { '=' in it }
                .associate { dec(it.substringBefore('=')) to dec(it.substringAfter('=')) }
            val info = uri.rawUserInfo.orEmpty()
            val user = dec(info.substringBefore(':')).ifEmpty { params["user"].orEmpty() }
            val password = (if (':' in info) dec(info.substringAfter(':')) else "").ifEmpty { params["password"].orEmpty() }
            require(user.isNotEmpty()) { "The connection string has no user name." }
            return DbUrl(
                host = host,
                port = if (uri.port > 0) uri.port else 5432,
                database = uri.path.orEmpty().removePrefix("/").ifEmpty { "neondb" },
                user = user,
                password = password,
            )
        }

        private fun dec(s: String) = URLDecoder.decode(s, Charsets.UTF_8)
        private fun enc(s: String) = URLEncoder.encode(s, Charsets.UTF_8)
    }
}
