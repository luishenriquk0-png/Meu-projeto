package com.example.astra.terminal

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TerminalEngine(
  private val scope: CoroutineScope,
  private val defaultWorkingDirProvider: () -> File,
) {
  private val lineCounter = AtomicLong(1L)
  private val sessionCounter = AtomicLong(1L)

  private val _sessions = MutableStateFlow<List<TerminalSessionState>>(emptyList())
  val sessions: StateFlow<List<TerminalSessionState>> = _sessions.asStateFlow()

  private val _activeSessionId = MutableStateFlow<String?>(null)
  val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

  private val _executionState = MutableStateFlow(ExecutionState())
  val executionState: StateFlow<ExecutionState> = _executionState.asStateFlow()

  private data class LiveShell(
    val process: Process,
    val writer: BufferedWriter,
    val stdoutJob: Job,
    val stderrJob: Job,
  )

  private val liveShells = ConcurrentHashMap<String, LiveShell>()
  private var activeRunProcess: Process? = null
  private var activeRunJob: Job? = null

  fun ensureInitialSession() {
    if (_sessions.value.isEmpty()) {
      createSession(defaultWorkingDirProvider())
    }
  }

  fun createSession(workingDir: File = defaultWorkingDirProvider()): String {
    val num = sessionCounter.getAndIncrement()
    val id = "sh_$num"
    val title = "sh-$num"
    val dir = if (workingDir.exists() && workingDir.isDirectory) workingDir else defaultWorkingDirProvider()
    val session =
      TerminalSessionState(
        id = id,
        title = title,
        workingDirectory = dir.absolutePath,
        lines =
          listOf(
            TerminalLine(
              id = lineCounter.getAndIncrement(),
              text = "Astra Terminal ($title) — /system/bin/sh | cwd: ${dir.absolutePath}",
              streamType = TerminalStreamType.INFO,
            )
          ),
      )
    _sessions.update { it + session }
    _activeSessionId.value = id
    spawnShellProcess(id, dir)
    return id
  }

  fun selectSession(sessionId: String) {
    if (_sessions.value.any { it.id == sessionId }) {
      _activeSessionId.value = sessionId
    }
  }

  private fun spawnShellProcess(sessionId: String, dir: File) {
    liveShells.remove(sessionId)?.let { old ->
      old.stdoutJob.cancel()
      old.stderrJob.cancel()
      runCatching { old.process.destroyForcibly() }
    }

    val safeDir = if (dir.exists() && dir.isDirectory) dir else defaultWorkingDirProvider()
    val pb = ProcessBuilder("/system/bin/sh")
    pb.directory(safeDir)
    pb.environment()["HOME"] = defaultWorkingDirProvider().absolutePath
    pb.environment()["TERM"] = "dumb"
    pb.environment()["PS1"] = ""

    val processResult = runCatching { pb.start() }
    val process =
      processResult.getOrElse { err ->
        appendLine(
          sessionId,
          "Falha ao iniciar /system/bin/sh: ${err.message ?: "erro desconhecido"}",
          TerminalStreamType.STDERR,
        )
        updateSession(sessionId) { it.copy(isTerminated = true, isRunning = false) }
        return
      }

    val writer = BufferedWriter(OutputStreamWriter(process.outputStream, Charsets.UTF_8))

    val stdoutJob =
      scope.launch(Dispatchers.IO) {
        runCatching {
          BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8)).use { reader ->
            while (true) {
              val line = reader.readLine() ?: break
              if (line.startsWith(META_PREFIX)) {
                val payload = line.removePrefix(META_PREFIX)
                val sepIdx = payload.lastIndexOf(':')
                if (sepIdx > 0) {
                  val newPwd = payload.substring(0, sepIdx)
                  val exitCode = payload.substring(sepIdx + 1).toIntOrNull()
                  updateSession(sessionId) {
                    it.copy(
                      workingDirectory = newPwd.ifBlank { it.workingDirectory },
                      isRunning = false,
                      lastExitCode = exitCode,
                    )
                  }
                } else {
                  updateSession(sessionId) { it.copy(isRunning = false) }
                }
              } else {
                appendLine(sessionId, line, TerminalStreamType.STDOUT)
              }
            }
          }
        }
        val code = runCatching { process.waitFor() }.getOrNull()
        updateSession(sessionId) {
          it.copy(isRunning = false, isTerminated = true, lastExitCode = code ?: it.lastExitCode)
        }
        appendLine(
          sessionId,
          "[sessao encerrada${code?.let { " (codigo $it)" } ?: ""}]",
          TerminalStreamType.INFO,
        )
      }

    val stderrJob =
      scope.launch(Dispatchers.IO) {
        runCatching {
          BufferedReader(InputStreamReader(process.errorStream, Charsets.UTF_8)).use { reader ->
            while (true) {
              val line = reader.readLine() ?: break
              appendLine(sessionId, line, TerminalStreamType.STDERR)
            }
          }
        }
      }

    liveShells[sessionId] = LiveShell(process, writer, stdoutJob, stderrJob)
    updateSession(sessionId) { it.copy(isTerminated = false, isRunning = false) }
  }

  fun executeCommand(sessionId: String, rawCommand: String) {
    val cmd = rawCommand.trim()
    if (cmd.isEmpty()) return

    val session = _sessions.value.firstOrNull { it.id == sessionId } ?: return
    if (cmd == "clear") {
      clearSession(sessionId)
      updateSession(sessionId) {
        it.copy(commandHistory = (it.commandHistory + cmd).takeLast(100))
      }
      return
    }

    if (session.isTerminated || !liveShells.containsKey(sessionId)) {
      spawnShellProcess(sessionId, File(session.workingDirectory))
    }

    val live = liveShells[sessionId] ?: return
    appendLine(sessionId, "${shortDir(session.workingDirectory)} $ $cmd", TerminalStreamType.COMMAND)
    updateSession(sessionId) {
      it.copy(
        isRunning = true,
        commandHistory =
          if (it.commandHistory.lastOrNull() == cmd) it.commandHistory
          else (it.commandHistory + cmd).takeLast(100),
      )
    }

    scope.launch(Dispatchers.IO) {
      val writeResult = runCatching {
        live.writer.write(cmd)
        live.writer.newLine()
        live.writer.write("printf '\\n${META_PREFIX}%s:%d\\n' \"\$PWD\" \"\$?\"")
        live.writer.newLine()
        live.writer.flush()
      }
      if (writeResult.isFailure) {
        appendLine(
          sessionId,
          "Erro ao enviar comando para o shell: ${writeResult.exceptionOrNull()?.message}",
          TerminalStreamType.STDERR,
        )
        updateSession(sessionId) { it.copy(isRunning = false, isTerminated = true) }
      }
    }
  }

  fun changeWorkingDirectory(sessionId: String, dir: File) {
    if (!dir.exists() || !dir.isDirectory) return
    val live = liveShells[sessionId] ?: return
    scope.launch(Dispatchers.IO) {
      runCatching {
        val escaped = dir.absolutePath.replace("'", "'\\''")
        live.writer.write("cd '$escaped'")
        live.writer.newLine()
        live.writer.write("printf '\\n${META_PREFIX}%s:%d\\n' \"\$PWD\" \"\$?\"")
        live.writer.newLine()
        live.writer.flush()
      }
    }
  }

  fun interruptSession(sessionId: String) {
    val session = _sessions.value.firstOrNull { it.id == sessionId } ?: return
    val old = liveShells.remove(sessionId)
    old?.stdoutJob?.cancel()
    old?.stderrJob?.cancel()
    runCatching { old?.process?.destroyForcibly() }
    appendLine(sessionId, "^C [execucao interrompida — reiniciando shell]", TerminalStreamType.INFO)
    spawnShellProcess(sessionId, File(session.workingDirectory))
  }

  fun clearSession(sessionId: String) {
    updateSession(sessionId) { it.copy(lines = emptyList()) }
  }

  fun closeSession(sessionId: String) {
    liveShells.remove(sessionId)?.let { live ->
      live.stdoutJob.cancel()
      live.stderrJob.cancel()
      runCatching { live.process.destroyForcibly() }
    }
    _sessions.update { list -> list.filterNot { it.id == sessionId } }
    if (_activeSessionId.value == sessionId) {
      _activeSessionId.value = _sessions.value.lastOrNull()?.id
    }
  }

  fun runFile(
    fileName: String,
    filePath: String?,
    isSafUri: Boolean,
    content: String,
  ) {
    stopExecution()
    val ext = fileName.substringAfterLast('.', "").lowercase()

    if (ext == "sh" || ext == "bash") {
      runShellScript(fileName, filePath, isSafUri, content)
      return
    }

    // Check if an actual compatible runtime exists on the Android system (never simulate execution)
    val candidateBins =
      when (ext) {
        "py" -> listOf("python3", "python")
        "js", "mjs" -> listOf("node", "deno", "bun")
        "rb" -> listOf("ruby")
        "php" -> listOf("php")
        "lua" -> listOf("lua")
        "pl" -> listOf("perl")
        else -> emptyList()
      }

    val resolvedBinary = candidateBins.firstNotNullOfOrNull { findSystemBinary(it) }
    if (resolvedBinary != null) {
      runWithBinary(resolvedBinary, fileName, filePath, isSafUri, content)
      return
    }

    val reason =
      if (candidateBins.isEmpty()) {
        "Nao ha mecanismo de execucao nativo no sistema Android para arquivos '.$ext' ($fileName). " +
          "Para execucao direta sem simulacao, utilize scripts Shell (.sh) via /system/bin/sh."
      } else {
        "Nenhum interpretador compativel (${candidateBins.joinToString(", ")}) foi encontrado no ambiente Android para executar '$fileName'. " +
          "O Astra Editor nao simula resultados de execucao."
      }

    _executionState.value =
      ExecutionState(
        isRunning = false,
        targetFileName = fileName,
        outputLines = emptyList(),
        errorLines = listOf(reason),
        exitCode = 127,
      )
  }

  private fun runShellScript(
    fileName: String,
    filePath: String?,
    isSafUri: Boolean,
    content: String,
  ) {
    val workDir =
      if (!isSafUri && filePath != null) File(filePath).parentFile ?: defaultWorkingDirProvider()
      else defaultWorkingDirProvider()

    val tempOrTargetFile =
      if (!isSafUri && filePath != null && File(filePath).exists()) {
        File(filePath)
      } else {
        File(defaultWorkingDirProvider(), ".astra_run_tmp.sh").apply {
          writeText(content, Charsets.UTF_8)
        }
      }

    _executionState.value =
      ExecutionState(
        isRunning = true,
        targetFileName = fileName,
        outputLines = listOf("[/system/bin/sh ${tempOrTargetFile.name}]"),
        errorLines = emptyList(),
        exitCode = null,
      )

    activeRunJob =
      scope.launch(Dispatchers.IO) {
        val pb = ProcessBuilder("/system/bin/sh", tempOrTargetFile.absolutePath)
        pb.directory(workDir)
        pb.environment()["HOME"] = defaultWorkingDirProvider().absolutePath
        val proc =
          runCatching { pb.start() }.getOrElse { err ->
            _executionState.update {
              it.copy(
                isRunning = false,
                errorLines = it.errorLines + "Erro ao iniciar processo: ${err.message}",
                exitCode = 1,
              )
            }
            return@launch
          }
        activeRunProcess = proc

        val errJob =
          launch(Dispatchers.IO) {
            BufferedReader(InputStreamReader(proc.errorStream, Charsets.UTF_8)).use { r ->
              while (true) {
                val line = r.readLine() ?: break
                _executionState.update { it.copy(errorLines = it.errorLines + line) }
              }
            }
          }

        BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { r ->
          while (true) {
            val line = r.readLine() ?: break
            _executionState.update { it.copy(outputLines = it.outputLines + line) }
          }
        }

        val exitCode = runCatching { proc.waitFor() }.getOrDefault(-1)
        errJob.join()
        activeRunProcess = null
        _executionState.update {
          it.copy(
            isRunning = false,
            exitCode = exitCode,
            outputLines = it.outputLines + "[processo finalizado com codigo $exitCode]",
          )
        }
      }
  }

  private fun runWithBinary(
    binaryPath: String,
    fileName: String,
    filePath: String?,
    isSafUri: Boolean,
    content: String,
  ) {
    val workDir =
      if (!isSafUri && filePath != null) File(filePath).parentFile ?: defaultWorkingDirProvider()
      else defaultWorkingDirProvider()

    val targetFile =
      if (!isSafUri && filePath != null && File(filePath).exists()) {
        File(filePath)
      } else {
        File(defaultWorkingDirProvider(), ".astra_run_$fileName").apply {
          writeText(content, Charsets.UTF_8)
        }
      }

    _executionState.value =
      ExecutionState(
        isRunning = true,
        targetFileName = fileName,
        outputLines = listOf("[$binaryPath ${targetFile.name}]"),
        errorLines = emptyList(),
        exitCode = null,
      )

    activeRunJob =
      scope.launch(Dispatchers.IO) {
        val proc = ProcessBuilder(binaryPath, targetFile.absolutePath).directory(workDir).start()
        activeRunProcess = proc
        val errJob =
          launch(Dispatchers.IO) {
            BufferedReader(InputStreamReader(proc.errorStream, Charsets.UTF_8)).use { r ->
              while (true) {
                val line = r.readLine() ?: break
                _executionState.update { it.copy(errorLines = it.errorLines + line) }
              }
            }
          }
        BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { r ->
          while (true) {
            val line = r.readLine() ?: break
            _executionState.update { it.copy(outputLines = it.outputLines + line) }
          }
        }
        val exitCode = runCatching { proc.waitFor() }.getOrDefault(-1)
        errJob.join()
        activeRunProcess = null
        _executionState.update {
          it.copy(
            isRunning = false,
            exitCode = exitCode,
            outputLines = it.outputLines + "[processo finalizado com codigo $exitCode]",
          )
        }
      }
  }

  fun stopExecution() {
    val proc = activeRunProcess
    if (proc != null) {
      runCatching { proc.destroyForcibly() }
      activeRunProcess = null
      _executionState.update {
        it.copy(
          isRunning = false,
          errorLines = it.errorLines + "[execucao interrompida pelo usuario]",
        )
      }
    }
    activeRunJob?.cancel()
    activeRunJob = null
  }

  fun clearExecutionOutput() {
    _executionState.value = ExecutionState()
  }

  fun dispose() {
    stopExecution()
    liveShells.values.forEach { live ->
      live.stdoutJob.cancel()
      live.stderrJob.cancel()
      runCatching { live.process.destroyForcibly() }
    }
    liveShells.clear()
  }

  private fun findSystemBinary(name: String): String? {
    val pathDirs =
      (System.getenv("PATH")?.split(':') ?: emptyList()) +
        listOf("/system/bin", "/system/xbin", "/vendor/bin")
    for (dir in pathDirs.distinct()) {
      if (dir.isBlank()) continue
      val candidate = File(dir, name)
      if (candidate.exists() && candidate.canExecute()) {
        return candidate.absolutePath
      }
    }
    return null
  }

  private fun appendLine(sessionId: String, text: String, streamType: TerminalStreamType) {
    val line = TerminalLine(lineCounter.getAndIncrement(), text, streamType)
    updateSession(sessionId) { session ->
      val updated = (session.lines + line).takeLast(MAX_TERMINAL_LINES)
      session.copy(lines = updated)
    }
  }

  private fun updateSession(
    sessionId: String,
    transform: (TerminalSessionState) -> TerminalSessionState,
  ) {
    _sessions.update { list ->
      list.map { if (it.id == sessionId) transform(it) else it }
    }
  }

  private fun shortDir(path: String): String {
    val name = path.substringAfterLast('/')
    return if (name.isBlank()) "/" else name
  }

  companion object {
    private const val META_PREFIX = "__ASTRA_META__:"
    private const val MAX_TERMINAL_LINES = 600
  }
}
