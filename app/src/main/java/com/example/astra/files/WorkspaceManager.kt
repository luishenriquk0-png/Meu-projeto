package com.example.astra.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WorkspaceManager(private val context: Context) {

  private companion object {
    const val MAX_TREE_NODES = 2_500
    const val MAX_TREE_DEPTH = 24
    const val MAX_SEARCH_FILES = 600
  }

  val defaultWorkspaceDir: File by lazy {
    File(context.filesDir, "projects/workspace").apply {
      if (!exists()) {
        mkdirs()
      }
    }
  }

  suspend fun listTree(
    root: WorkspaceRoot,
    expandedIds: Set<String>,
  ): List<FileNode> =
    withContext(Dispatchers.IO) {
      if (root.isSafUri) {
        val treeUri = Uri.parse(root.pathOrUri)
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        buildSafTree(treeUri, rootDocId, depth = 0, expandedIds = expandedIds)
      } else {
        val dir = File(root.pathOrUri)
        if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
        buildLocalTree(dir, depth = 0, expandedIds = expandedIds)
      }
    }

  private fun buildLocalTree(
    dir: File,
    depth: Int,
    expandedIds: Set<String>,
  ): List<FileNode> {
    val children =
      dir
        .listFiles()
        ?.asSequence()
        ?.filter { !it.name.startsWith(".astra") }
        ?.take(MAX_TREE_NODES)
        ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
        ?.toList()
        .orEmpty()

    val result = mutableListOf<FileNode>()
    for (child in children) {
      val id = child.absolutePath
      val expanded = child.isDirectory && (id in expandedIds)
      result.add(
        FileNode(
          id = id,
          name = child.name,
          pathOrUri = child.absolutePath,
          parentPathOrUri = dir.absolutePath,
          isDirectory = child.isDirectory,
          isSafUri = false,
          depth = depth,
          sizeBytes = if (child.isFile) child.length() else 0L,
          isExpanded = expanded,
        )
      )
      if (expanded && depth < MAX_TREE_DEPTH && result.size < MAX_TREE_NODES) {
        result.addAll(buildLocalTree(child, depth + 1, expandedIds).take(MAX_TREE_NODES - result.size))
      }
    }
    return result
  }

  private fun buildSafTree(
    treeUri: Uri,
    parentDocId: String,
    depth: Int,
    expandedIds: Set<String>,
  ): List<FileNode> {
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
      )
    val rawNodes = mutableListOf<FileNode>()
    runCatching {
      context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        while (cursor.moveToNext() && rawNodes.size < MAX_TREE_NODES) {
          val docId = cursor.getString(idCol) ?: continue
          val name = cursor.getString(nameCol) ?: docId
          val mime = cursor.getString(mimeCol) ?: ""
          val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
          val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId).toString()
          val expanded = isDir && (docUri in expandedIds)
          rawNodes.add(
            FileNode(
              id = docUri,
              name = name,
              pathOrUri = docUri,
              parentPathOrUri =
                DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId).toString(),
              isDirectory = isDir,
              isSafUri = true,
              depth = depth,
              sizeBytes = size,
              isExpanded = expanded,
            )
          )
        }
      }
    }

    val sorted =
      rawNodes.sortedWith(compareBy<FileNode> { !it.isDirectory }.thenBy { it.name.lowercase() })
        .take(MAX_TREE_NODES)
    val result = mutableListOf<FileNode>()
    for (node in sorted) {
      result.add(node)
      if (node.isExpanded && depth < MAX_TREE_DEPTH && result.size < MAX_TREE_NODES) {
        val childDocId = DocumentsContract.getDocumentId(Uri.parse(node.pathOrUri))
        result.addAll(buildSafTree(treeUri, childDocId, depth + 1, expandedIds).take(MAX_TREE_NODES - result.size))
      }
    }
    return result
  }

  suspend fun readFileContent(pathOrUri: String, isSafUri: Boolean): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (isSafUri) {
          val uri = Uri.parse(pathOrUri)
          context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.bufferedReader(Charsets.UTF_8).readText()
          } ?: error("Nao foi possivel abrir o fluxo de leitura para $pathOrUri")
        } else {
          File(pathOrUri).readText(Charsets.UTF_8)
        }
      }
    }

  suspend fun writeFileContent(pathOrUri: String, isSafUri: Boolean, content: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (isSafUri) {
          val uri = Uri.parse(pathOrUri)
          context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
            stream.write(content.toByteArray(Charsets.UTF_8))
            stream.flush()
          } ?: error("Nao foi possivel gravar em $pathOrUri")
        } else {
          val file = File(pathOrUri)
          file.parentFile?.mkdirs()
          file.writeText(content, Charsets.UTF_8)
        }
        Unit
      }
    }

  suspend fun createFile(
    root: WorkspaceRoot,
    parentDir: FileNode?,
    fileName: String,
  ): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanName = fileName.trim()
        require(cleanName.isNotEmpty() && !cleanName.contains('/') && !cleanName.contains('\\')) {
          "Nome de arquivo invalido"
        }
        if (root.isSafUri) {
          val treeUri = Uri.parse(root.pathOrUri)
          val parentUri =
            if (parentDir != null && parentDir.isDirectory) Uri.parse(parentDir.pathOrUri)
            else DocumentsContract.buildDocumentUriUsingTree(
              treeUri,
              DocumentsContract.getTreeDocumentId(treeUri),
            )
          val createdUri =
            DocumentsContract.createDocument(
              context.contentResolver,
              parentUri,
              guessMimeType(cleanName),
              cleanName,
            ) ?: error("Falha ao criar arquivo via SAF")
          FileNode(
            id = createdUri.toString(),
            name = cleanName,
            pathOrUri = createdUri.toString(),
            parentPathOrUri = parentUri.toString(),
            isDirectory = false,
            isSafUri = true,
            depth = (parentDir?.depth ?: -1) + 1,
          )
        } else {
          val targetDir =
            when {
              parentDir != null && parentDir.isDirectory -> File(parentDir.pathOrUri)
              parentDir != null && !parentDir.isDirectory ->
                File(parentDir.pathOrUri).parentFile ?: File(root.pathOrUri)
              else -> File(root.pathOrUri)
            }
          val file = File(targetDir, cleanName)
          require(!file.exists()) { "Ja existe um item com esse nome" }
          file.parentFile?.mkdirs()
          file.createNewFile()
          FileNode(
            id = file.absolutePath,
            name = file.name,
            pathOrUri = file.absolutePath,
            parentPathOrUri = targetDir.absolutePath,
            isDirectory = false,
            isSafUri = false,
            depth = (parentDir?.depth ?: -1) + 1,
          )
        }
      }
    }

  suspend fun createFolder(
    root: WorkspaceRoot,
    parentDir: FileNode?,
    folderName: String,
  ): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanName = folderName.trim()
        require(cleanName.isNotEmpty() && !cleanName.contains('/') && !cleanName.contains('\\')) {
          "Nome de pasta invalido"
        }
        if (root.isSafUri) {
          val treeUri = Uri.parse(root.pathOrUri)
          val parentUri =
            if (parentDir != null && parentDir.isDirectory) Uri.parse(parentDir.pathOrUri)
            else DocumentsContract.buildDocumentUriUsingTree(
              treeUri,
              DocumentsContract.getTreeDocumentId(treeUri),
            )
          val createdUri =
            DocumentsContract.createDocument(
              context.contentResolver,
              parentUri,
              DocumentsContract.Document.MIME_TYPE_DIR,
              cleanName,
            ) ?: error("Falha ao criar pasta via SAF")
          FileNode(
            id = createdUri.toString(),
            name = cleanName,
            pathOrUri = createdUri.toString(),
            parentPathOrUri = parentUri.toString(),
            isDirectory = true,
            isSafUri = true,
            depth = (parentDir?.depth ?: -1) + 1,
          )
        } else {
          val targetDir =
            when {
              parentDir != null && parentDir.isDirectory -> File(parentDir.pathOrUri)
              parentDir != null && !parentDir.isDirectory ->
                File(parentDir.pathOrUri).parentFile ?: File(root.pathOrUri)
              else -> File(root.pathOrUri)
            }
          val folder = File(targetDir, cleanName)
          require(!folder.exists()) { "Ja existe uma pasta ou arquivo com esse nome" }
          check(folder.mkdirs()) { "Nao foi possivel criar a pasta" }
          FileNode(
            id = folder.absolutePath,
            name = folder.name,
            pathOrUri = folder.absolutePath,
            parentPathOrUri = targetDir.absolutePath,
            isDirectory = true,
            isSafUri = false,
            depth = (parentDir?.depth ?: -1) + 1,
          )
        }
      }
    }

  suspend fun renameNode(node: FileNode, newName: String): Result<FileNode> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanName = newName.trim()
        require(cleanName.isNotEmpty() && !cleanName.contains('/') && !cleanName.contains('\\')) {
          "Nome invalido"
        }
        if (node.isSafUri) {
          val renamedUri =
            DocumentsContract.renameDocument(
              context.contentResolver,
              Uri.parse(node.pathOrUri),
              cleanName,
            ) ?: error("Falha ao renomear documento")
          node.copy(
            id = renamedUri.toString(),
            name = cleanName,
            pathOrUri = renamedUri.toString(),
          )
        } else {
          val current = File(node.pathOrUri)
          val target = File(current.parentFile, cleanName)
          require(!target.exists()) { "Ja existe um item com esse nome" }
          check(current.renameTo(target)) { "Nao foi possivel renomear" }
          node.copy(
            id = target.absolutePath,
            name = target.name,
            pathOrUri = target.absolutePath,
          )
        }
      }
    }

  suspend fun deleteNode(node: FileNode): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (node.isSafUri) {
          check(
            DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(node.pathOrUri))
          ) {
            "Nao foi possivel excluir"
          }
        } else {
          val file = File(node.pathOrUri)
          val ok = if (file.isDirectory) file.deleteRecursively() else file.delete()
          check(ok) { "Nao foi possivel excluir ${file.name}" }
        }
        Unit
      }
    }

  suspend fun searchInWorkspace(
    root: WorkspaceRoot,
    query: String,
    caseSensitive: Boolean = false,
  ): List<SearchMatch> =
    withContext(Dispatchers.IO) {
      if (query.isEmpty()) return@withContext emptyList()
      val matches = mutableListOf<SearchMatch>()
      val allNodes = collectAllFiles(root)
      for (node in allNodes) {
        if (node.sizeBytes > 1_500_000L) continue
        if (isLikelyBinary(node.name)) continue
        val content = readFileContent(node.pathOrUri, node.isSafUri).getOrNull() ?: continue
        val lines = content.split('\n')
        for ((idx, line) in lines.withIndex()) {
          val matchCol = line.indexOf(query, ignoreCase = !caseSensitive)
          if (matchCol >= 0) {
            matches.add(
              SearchMatch(
                fileNode = node,
                lineNumber = idx + 1,
                linePreview = line.trim().take(140),
                columnStart = matchCol,
                columnEnd = matchCol + query.length,
              )
            )
            if (matches.size >= 300) return@withContext matches
          }
        }
      }
      matches
    }

  private suspend fun collectAllFiles(root: WorkspaceRoot): List<FileNode> {
    val result = mutableListOf<FileNode>()
    if (root.isSafUri) {
      val treeUri = Uri.parse(root.pathOrUri)
      val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
      collectSafFiles(treeUri, rootDocId, result)
    } else {
      val rootFile = File(root.pathOrUri)
      rootFile
        .walkTopDown()
        .onEnter { !it.name.startsWith(".astra") }
        .filter { it.isFile }
        .take(MAX_SEARCH_FILES)
        .forEach { file ->
          result.add(
            FileNode(
              id = file.absolutePath,
              name = file.name,
              pathOrUri = file.absolutePath,
              parentPathOrUri = file.parentFile?.absolutePath,
              isDirectory = false,
              isSafUri = false,
              sizeBytes = file.length(),
            )
          )
        }
    }
    return result
  }

  private fun collectSafFiles(treeUri: Uri, parentDocId: String, out: MutableList<FileNode>) {
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
      )
    runCatching {
      context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        while (cursor.moveToNext()) {
          val docId = cursor.getString(idCol) ?: continue
          val name = cursor.getString(nameCol) ?: docId
          val mime = cursor.getString(mimeCol) ?: ""
          val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId).toString()
          if (out.size >= MAX_SEARCH_FILES) break
          if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
            collectSafFiles(treeUri, docId, out)
          } else {
            out.add(
              FileNode(
                id = docUri,
                name = name,
                pathOrUri = docUri,
                parentPathOrUri = null,
                isDirectory = false,
                isSafUri = true,
                sizeBytes = size,
              )
            )
          }
        }
      }
    }
  }

  fun resolveUriDisplayName(uri: Uri): String {
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return cursor.getString(idx) ?: "arquivo"
          }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "arquivo"
  }

  fun persistUriPermission(uri: Uri, writeAccess: Boolean) {
    val flags =
      Intent.FLAG_GRANT_READ_URI_PERMISSION or
        if (writeAccess) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0
    runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
  }

  fun getLocalWorkspaceRoot(): WorkspaceRoot =
    WorkspaceRoot(
      displayName = defaultWorkspaceDir.name,
      pathOrUri = defaultWorkspaceDir.absolutePath,
      isSafUri = false,
    )

  fun navigateParentLocal(currentRoot: WorkspaceRoot): WorkspaceRoot? {
    if (currentRoot.isSafUri) return null
    val current = File(currentRoot.pathOrUri)
    val parent = current.parentFile ?: return null
    val projectsBase = File(context.filesDir, "projects")
    // Keep navigation within accessible app storage or readable directories
    if (!parent.canRead() && !parent.absolutePath.startsWith(projectsBase.absolutePath)) {
      return null
    }
    return WorkspaceRoot(
      displayName = parent.name.ifBlank { parent.absolutePath },
      pathOrUri = parent.absolutePath,
      isSafUri = false,
    )
  }

  private fun guessMimeType(fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when (ext) {
      "json" -> "application/json"
      "html", "htm" -> "text/html"
      "xml", "svg" -> "text/xml"
      "css" -> "text/css"
      "js", "mjs" -> "text/javascript"
      "md" -> "text/markdown"
      else -> "text/plain"
    }
  }

  private fun isLikelyBinary(fileName: String): Boolean {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return ext in
      setOf(
        "png",
        "jpg",
        "jpeg",
        "webp",
        "gif",
        "bmp",
        "ico",
        "pdf",
        "zip",
        "jar",
        "apk",
        "aab",
        "so",
        "dex",
        "class",
        "o",
        "ttf",
        "otf",
        "woff",
        "woff2",
        "mp3",
        "mp4",
      )
  }
}
