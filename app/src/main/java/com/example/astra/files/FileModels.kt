package com.example.astra.files

data class FileNode(
  val id: String,
  val name: String,
  val pathOrUri: String,
  val parentPathOrUri: String?,
  val isDirectory: Boolean,
  val isSafUri: Boolean = false,
  val depth: Int = 0,
  val sizeBytes: Long = 0L,
  val isExpanded: Boolean = false,
)

data class SearchMatch(
  val fileNode: FileNode,
  val lineNumber: Int,
  val linePreview: String,
  val columnStart: Int,
  val columnEnd: Int,
)

data class WorkspaceRoot(
  val displayName: String,
  val pathOrUri: String,
  val isSafUri: Boolean,
)
