package com.pixelate

import com.pixelate.data.*
import java.io.File
import java.nio.file.Files

/**
 * `PixelAte.exe --self-test <result file>`: proves an installed copy can create its SQLite
 * database (the native driver loads), seed it, run every hub rule and reopen it. CI runs this
 * against the freshly installed MSI before publishing a release. Returns the exit code.
 */
object SelfTest {
    fun run(resultPath: String?): Int {
        val lines = mutableListOf<String>()
        val ok = try {
            val dir = Files.createTempDirectory("pixelate-selftest").toFile()
            val file = File(dir, "pixelate.db")
            HubDb.open(Database.file(file))
            val results = HubCheck.run()
            results.forEach { lines += (if (it.ok) "ok   " else "FAIL ") + it.name + (if (it.detail.isNotBlank()) "  (${it.detail})" else "") }
            val samples = Office.loadSamples(Auth.login("hubadmin", Seed.accounts.first { it.role == "admin" }.password).token)
            lines += "ok   sample history loaded ($samples orders)"
            HubDb.db.close()
            HubDb.open(Database.file(file))
            val reopened = Catalog.stalls().size
            lines += (if (reopened == 4) "ok   " else "FAIL ") + "database reopens with its stalls ($reopened)"
            results.all { it.ok } && reopened == 4
        } catch (e: Throwable) {
            lines += "FAIL ${e::class.simpleName}: ${e.message}"
            false
        }
        lines += if (ok) "SELF-TEST PASSED" else "SELF-TEST FAILED"
        val text = lines.joinToString("\n", postfix = "\n")
        print(text)
        resultPath?.let { runCatching { File(it).writeText(text) } }
        return if (ok) 0 else 1
    }
}
