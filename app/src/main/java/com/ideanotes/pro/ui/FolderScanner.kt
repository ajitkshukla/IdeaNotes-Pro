package com.ideanotes.pro.ui

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible

internal data class FolderScan(val files: List<FolderFile>, val skipped: Int)

internal data class FolderEntry(val id: String, val name: String, val directory: Boolean)

/** The callback keeps cursor lifetime inside the provider, including on limit or cancellation. */
internal interface FolderReader {
    fun children(parent: String, visit: (FolderEntry) -> Unit)
    fun open(id: String): InputStream
}

private const val MAX_SCAN_BYTES = 4 * 1024 * 1024
private const val MAX_FILES = 100
private const val MAX_ENTRIES = 2000
private const val MAX_FOLDERS = 128
private const val MAX_DEPTH = 16

private class ScanOverflow : IOException()

// Count bytes actually read, including invalid files. Never trust a provider's size metadata.
private class ScanBudget {
    var remaining = MAX_SCAN_BYTES

    fun stream(input: InputStream, checkActive: () -> Unit) = object : FilterInputStream(input) {
        override fun read(buffer: ByteArray, off: Int, len: Int): Int {
            checkActive()
            val n = super.read(buffer, off, minOf(len, remaining + 1))
            if (n > remaining) throw ScanOverflow()
            if (n > 0) remaining -= n
            return n
        }

        override fun read(): Int {
            checkActive()
            val value = super.read()
            if (value >= 0 && remaining-- == 0) throw ScanOverflow()
            return value
        }
    }
}

private val unsafeName = Regex("""[/\\\p{Cc}\p{Cf}\p{Zl}\p{Zp}]""")

private fun safeName(raw: String): String? = raw.trim().takeIf {
    it.length in 1..255 && it != "." && it != ".." && !unsafeName.containsMatchIn(it)
}

/** Abort rather than return a misleading partial preview if traversal or aggregate limits fail. */
internal fun readFolder(
    root: FolderEntry,
    reader: FolderReader,
    checkActive: () -> Unit = {}
): FolderScan {
    val rootPath = safeName(root.name)
    if (!root.directory || rootPath == null || root.id.isBlank() || root.id.length > 4096) {
        throw TextImportError("Choose a readable folder with a valid name.")
    }
    data class Directory(val id: String, val path: String, val depth: Int)
    data class File(val id: String, val folder: String, val name: String)
    val todo = ArrayDeque<Directory>()
    todo.add(Directory(root.id, rootPath, 0))
    val seen = hashSetOf(root.id)
    val candidates = mutableListOf<File>()
    var skipped = 0
    var entries = 0
    var directories = 1
    while (todo.isNotEmpty()) {
        checkActive()
        val dir = todo.removeFirst()
        reader.children(dir.id) { child ->
            checkActive()
            if (++entries > MAX_ENTRIES) throw TextImportError("Choose a smaller folder with at most 2,000 entries.")
            val name = safeName(child.name)
            if (name == null || child.id.isBlank() || child.id.length > 4096 || !seen.add(child.id)) {
                skipped++
            } else if (child.directory) {
                val path = "${dir.path}/$name"
                if (++directories > MAX_FOLDERS || dir.depth >= MAX_DEPTH || path.length > 1024) {
                    throw TextImportError("Too many folders or nested levels. Choose a smaller subfolder.")
                }
                todo.add(Directory(child.id, path, dir.depth + 1))
            } else if (name.substringAfterLast('.', "").lowercase() in setOf("md", "markdown", "txt") &&
                safeName(name.substringBeforeLast('.')) != null
            ) {
                if (candidates.size >= MAX_FILES) throw TextImportError("Choose a folder with at most 100 text files.")
                candidates.add(File(child.id, dir.path, name))
            } else {
                skipped++
            }
        }
    }

    val files = mutableListOf<FolderFile>()
    val budget = ScanBudget()
    for (file in candidates.sortedWith(compareBy({ it.folder }, { it.name }, { it.id }))) {
        checkActive()
        try {
            val doc = TextDocument.read(file.name) { budget.stream(reader.open(file.id), checkActive) }
            files.add(FolderFile(file.folder, doc.title, doc.body))
        } catch (_: ScanOverflow) {
            throw TextImportError("Choose a smaller folder. The total read limit is 4 MiB.")
        } catch (_: TextImportError) {
            skipped++
        }
    }
    checkActive()
    return FolderScan(files.toList(), skipped)
}

internal suspend fun scanTextFolder(resolver: ContentResolver, tree: Uri): FolderScan {
    val context = currentCoroutineContext()
    return runInterruptible(Dispatchers.IO) {
        if (tree.scheme != ContentResolver.SCHEME_CONTENT || !DocumentsContract.isTreeUri(tree)) {
            throw TextImportError("Choose a folder using the system picker.")
        }
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        fun document(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)
        fun query(uri: Uri, visit: (FolderEntry) -> Unit) {
            context.ensureActive()
            val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
            val cursor = resolver.query(uri, columns, null, null, null) ?: throw IOException("Folder unavailable")
            cursor.use {
                if (it.extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                    it.extras.getString(DocumentsContract.EXTRA_ERROR) != null
                ) throw TextImportError("Folder listing unavailable or still loading. Try again later.")
                val id = it.getColumnIndexOrThrow(columns[0])
                val name = it.getColumnIndexOrThrow(columns[1])
                val mime = it.getColumnIndexOrThrow(columns[2])
                while (it.moveToNext()) {
                    visit(FolderEntry(it.getString(id).orEmpty(), it.getString(name).orEmpty(),
                        it.getString(mime) == Document.MIME_TYPE_DIR))
                }
            }
        }
        var root: FolderEntry? = null
        query(document(rootId)) {
            if (root != null || it.id != rootId) throw IOException("Unexpected folder metadata")
            root = it
        }
        val reader = object : FolderReader {
            override fun children(parent: String, visit: (FolderEntry) -> Unit) {
                query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent), visit)
            }

            override fun open(id: String) = resolver.openInputStream(document(id)) ?: throw IOException("File unavailable")
        }
        readFolder(root ?: throw IOException("Missing folder metadata"), reader) { context.ensureActive() }
    }
}
