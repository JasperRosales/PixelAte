package com.pixelate.ui.admin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pixelate.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** The hub admin's office: reports across every stall, and stall management. */
class AdminStore(val session: Session, private val scope: CoroutineScope, private val onSignedOut: () -> Unit) {
    val api = AdminApi(session.token)

    var tab by mutableStateOf("overview")
    var range by mutableStateOf(7)              // days, counting today
    var report by mutableStateOf<Report?>(null)
    var previous by mutableStateOf<Report?>(null)
    var stalls by mutableStateOf<List<AdminStall>>(emptyList())
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)

    private val today get() = LocalDate.now(ZoneId.of("Asia/Manila"))
    val from get() = today.minusDays(range - 1L)
    val to get() = today

    private fun fail(e: HubException) { if (e.sessionEnded) onSignedOut() else error = e.message }

    suspend fun refreshReport() {
        try {
            val f = from
            report = api.report(f, to)
            // Same length window just before, for the "vs previous" figures.
            previous = api.report(f.minusDays(range.toLong()), f.minusDays(1))
        } catch (e: HubException) { fail(e) }
    }

    suspend fun refreshStalls() {
        try { stalls = api.stalls() } catch (e: HubException) { fail(e) }
    }

    fun pickRange(days: Int) {
        range = days
        report = null
        scope.launch { refreshReport() }
    }

    fun setOpen(stall: AdminStall, open: Boolean) = scope.launch {
        try { api.setStallOpen(stall.id, open); refreshStalls() } catch (e: HubException) { fail(e) }
    }

    fun resetPassword(account: StaffAccount, password: String, after: () -> Unit) = scope.launch {
        try {
            api.resetPassword(account.id, password)
            notice = "New password saved for ${account.username}. Their old sign-ins have ended."
            after()
        } catch (e: HubException) { fail(e) }
    }

    /** Daily sales per stall as CSV, saved to Downloads (or the home folder). */
    fun export() {
        val r = report ?: return
        val home = File(System.getProperty("user.home"))
        val dir = File(home, "Downloads").takeIf { it.isDirectory } ?: home
        val file = File(dir, "pixelate-sales-$from-to-$to.csv")
        try {
            file.bufferedWriter().use { w ->
                w.write("date,stall,orders_or_bookings,gross_php\n")
                r.daily.forEach { d ->
                    w.write("${d.day},\"${d.stall.replace("\"", "\"\"")}\",${d.count},${"%.2f".format(d.gross / 100.0)}\n")
                }
            }
            notice = "Saved ${file.name} to ${dir.path}"
        } catch (e: Exception) {
            error = "Couldn't save the report: ${e.message}"
        }
    }

    fun signOut() { scope.launch { HubApi.logout(session.token); onSignedOut() } }
}
