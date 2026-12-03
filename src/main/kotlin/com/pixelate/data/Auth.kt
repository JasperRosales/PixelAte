package com.pixelate.data

import org.mindrot.jbcrypt.BCrypt
import java.util.UUID

/**
 * Staff sign-in. Passwords are bcrypt hashes; 5 wrong tries lock an account for 5 minutes;
 * a session lasts 16 hours, so a stall PC can stay signed in for a whole day.
 */
object Auth {
    data class Who(val staffId: Int, val role: String, val stallId: Int?, val name: String)

    private const val SESSION_MS = 16 * 60 * 60 * 1000L
    private const val LOCK_MS = 5 * 60 * 1000L

    fun hash(password: String): String = BCrypt.hashpw(password, BCrypt.gensalt(10))

    private fun matches(password: String, hash: String) = runCatching { BCrypt.checkpw(password, hash) }.getOrDefault(false)

    fun login(username: String, password: String): Session {
        val now = Clock.now()
        val db = HubDb.db
        val (id, hash, lockedUntil) = db.single("select * from staff where username = ?", username.trim()) {
            Triple(it.int("id"), it.string("password_hash"), it.longOrNull("locked_until"))
        } ?: fail("Wrong username or password.")
        if (lockedUntil != null && lockedUntil > now) {
            fail("Too many wrong tries. Try again in ${(lockedUntil - now) / 60_000 + 1} min.")
        }
        if (!matches(password, hash)) {
            countWrongTry(id)
            fail("Wrong username or password.")
        }
        return HubDb.write {
            db.update("delete from staff_sessions where expires_at < ?", now)
            db.update("update staff set failed_logins = 0, locked_until = null where id = ?", id)
            val token = UUID.randomUUID().toString()
            db.update("insert into staff_sessions (token, staff_id, created_at, expires_at) values (?, ?, ?, ?)", token, id, now, now + SESSION_MS)
            session(db, token)
        }
    }

    /** Adds a wrong try; the fifth locks the account for 5 minutes. Returns the count. */
    private fun countWrongTry(staffId: Int): Int = HubDb.write { db ->
        db.update(
            """update staff set failed_logins = failed_logins + 1,
                 locked_until = case when failed_logins + 1 >= 5 then ? end where id = ?""",
            Clock.now() + LOCK_MS, staffId,
        )
        db.int("select failed_logins as n from staff where id = ?", staffId)
    }

    private fun session(db: Database, token: String): Session {
        val who = require(token)
        val stall = who.stallId?.let { id ->
            db.single("select id, name, color, kind, tagline from stalls where id = ?", id) {
                StaffStall(it.int("id"), it.string("name"), it.string("color"), it.string("kind"), it.string("tagline"))
            }
        }
        return Session(token, who.role, who.name, stall)
    }

    fun logout(token: String) = HubDb.write { it.update("delete from staff_sessions where token = ?", token) }

    /** The signed-in staff member behind [token]; ends the session screen if it expired or lacks [role]. */
    fun require(token: String?, role: String? = null): Who {
        val who = token?.let {
            HubDb.db.single(
                """select s.id, s.role, s.stall_id, s.display_name from staff_sessions ss join staff s on s.id = ss.staff_id
                   where ss.token = ? and ss.expires_at > ?""", it, Clock.now(),
            ) { r -> Who(r.int("id"), r.string("role"), r.intOrNull("stall_id"), r.string("display_name")) }
        } ?: fail("Your session has ended. Sign in again.", sessionEnded = true)
        if (role != null && who.role != role) fail("This account can't do that.", sessionEnded = true)
        return who
    }

    /**
     * Unlocks a locked station with the password of the account signed in there.
     * Wrong tries count towards the same lockout as sign-in; the fifth ends the session.
     */
    fun unlock(token: String, password: String) {
        val who = require(token)
        val hash = HubDb.db.single("select password_hash from staff where id = ?", who.staffId) { it.string("password_hash") }!!
        if (matches(password, hash)) {
            HubDb.write { it.update("update staff set failed_logins = 0, locked_until = null where id = ?", who.staffId) }
            return
        }
        if (countWrongTry(who.staffId) >= 5) {
            HubDb.write { it.update("delete from staff_sessions where staff_id = ?", who.staffId) }
            fail("Too many wrong tries. Sign in again in 5 minutes.", sessionEnded = true)
        }
        fail("That password doesn't match this account.")
    }

    fun resetPassword(staffId: Int, password: String) = HubDb.write { db ->
        if (password.length < 8) fail("Use at least 8 characters for the new password.")
        val n = db.update("update staff set password_hash = ?, failed_logins = 0, locked_until = null where id = ?", hash(password), staffId)
        if (n == 0) fail("That account no longer exists.")
        db.update("delete from staff_sessions where staff_id = ?", staffId)
    }
}
