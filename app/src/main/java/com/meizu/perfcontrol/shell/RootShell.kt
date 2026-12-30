package com.meizu.perfcontrol.shell

import com.meizu.perfcontrol.model.ShellResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID

interface ShellExecutor {
    var dryRun: Boolean
    suspend fun isRootAvailable(): Boolean
    suspend fun exec(command: String): ShellResult
    suspend fun execBatch(commands: List<String>): List<ShellResult>
}

class PersistentRootShell : ShellExecutor {

    override var dryRun: Boolean = false

    private val mutex = Mutex()
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null

    private fun ensureShellOpen(): Boolean {
        val existing = process
        if (existing != null && existing.isAlive && writer != null && reader != null) {
            return true
        }
        closeShell()
        return try {
            val pb = ProcessBuilder("su")
            pb.redirectErrorStream(true)
            val proc = pb.start()
            process = proc
            writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
            reader = BufferedReader(InputStreamReader(proc.inputStream))
            true
        } catch (_: Throwable) {
            closeShell()
            false
        }
    }

    private fun closeShell() {
        runCatching { writer?.close() }
        runCatching { reader?.close() }
        runCatching { process?.destroy() }
        writer = null
        reader = null
        process = null
    }

    override suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        if (dryRun) return@withContext false
        val res = execInternal("id -u")
        res.isSuccess && res.stdout.trim() == "0"
    }

    override suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        if (dryRun) {
            return@withContext ShellResult(
                command = command,
                exitCode = 0,
                stdout = "[DRY-RUN] $command",
                stderr = "",
                isDryRun = true
            )
        }
        execInternal(command)
    }

    override suspend fun execBatch(commands: List<String>): List<ShellResult> {
        return commands.map { exec(it) }
    }

    private suspend fun execInternal(command: String): ShellResult = mutex.withLock {
        if (!ensureShellOpen()) {
            return@withLock ShellResult(
                command = command,
                exitCode = -1,
                stdout = "",
                stderr = "su プロセスを起動できません (root権限が許可されているか確認してください)"
            )
        }

        val token = UUID.randomUUID().toString().replace("-", "").take(12)
        val marker = "__PC_DONE_${token}:"

        return@withLock try {
            val w = writer!!
            val r = reader!!
            w.write(command)
            w.newLine()
            w.write("echo \"${marker}$?\"")
            w.newLine()
            w.flush()

            val outBuilder = StringBuilder()
            var exitCode = -1
            while (true) {
                val line = r.readLine() ?: break
                val idx = line.indexOf(marker)
                if (idx >= 0) {
                    if (idx > 0) {
                        outBuilder.append(line.substring(0, idx)).append('\n')
                    }
                    exitCode = line.substring(idx + marker.length).trim().toIntOrNull() ?: 0
                    break
                } else {
                    outBuilder.append(line).append('\n')
                }
            }

            if (exitCode == -1 && process?.isAlive != true) {
                closeShell()
            }

            ShellResult(
                command = command,
                exitCode = exitCode,
                stdout = outBuilder.toString().trimEnd(),
                stderr = ""
            )
        } catch (t: Throwable) {
            closeShell()
            ShellResult(
                command = command,
                exitCode = -1,
                stdout = "",
                stderr = t.message ?: "Shell execution error"
            )
        }
    }
}
