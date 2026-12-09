package com.example.astra.terminal

enum class TerminalStreamType {
  COMMAND,
  STDOUT,
  STDERR,
  INFO,
}

data class TerminalLine(
  val id: Long,
  val text: String,
  val streamType: TerminalStreamType,
)

data class TerminalSessionState(
  val id: String,
  val title: String,
  val workingDirectory: String,
  val lines: List<TerminalLine> = emptyList(),
  val commandHistory: List<String> = emptyList(),
  val isRunning: Boolean = false,
  val isTerminated: Boolean = false,
  val lastExitCode: Int? = null,
)

data class ExecutionState(
  val isRunning: Boolean = false,
  val targetFileName: String? = null,
  val outputLines: List<String> = emptyList(),
  val errorLines: List<String> = emptyList(),
  val exitCode: Int? = null,
)
