package com.ideanotes.pro

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.ideanotes.pro.ui.FolderFile
import com.ideanotes.pro.ui.scanTextFolder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class FolderProviderTest {
    @Test fun queriesOnlySelectedTreeAndOpensOnlySupportedFile() {
        val app = RuntimeEnvironment.getApplication()
        val authority = "com.ideanotes.test.tree"
        val tree = DocumentsContract.buildTreeDocumentUri(authority, "root")
        fun doc(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)
        fun children(id: String) = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
        val queries = mutableListOf<Uri>()
        val provider = object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri): String? = null
            override fun insert(uri: Uri, values: ContentValues?): Uri = error("Unexpected insert")
            override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = error("Unexpected delete")
            override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) =
                error("Unexpected update")

            override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                               args: Array<out String>?, sortOrder: String?): MatrixCursor {
                queries.add(uri)
                val cursor = MatrixCursor(arrayOf(Document.COLUMN_DOCUMENT_ID,
                    Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE))
                when (uri) {
                    doc("root") -> cursor.addRow(arrayOf("root", "Box", Document.MIME_TYPE_DIR))
                    children("root") -> {
                        cursor.addRow(arrayOf("sub", "Day one", Document.MIME_TYPE_DIR))
                        cursor.addRow(arrayOf("skip", "image.png", "image/png"))
                    }
                    children("sub") -> cursor.addRow(arrayOf("item", "Plan.md", "text/markdown"))
                    else -> error("Outside selected tree")
                }
                return cursor
            }
        }
        provider.attachInfo(app, ProviderInfo().apply { this.authority = authority })
        ShadowContentResolver.registerProviderInternal(authority, provider)
        shadowOf(app.contentResolver).registerInputStream(doc("item"), "hello".byteInputStream())
        val scan = runBlocking { scanTextFolder(app.contentResolver, tree) }
        assertEquals(listOf(doc("root"), children("root"), children("sub")), queries)
        assertEquals(listOf(FolderFile("Box/Day one", "Plan", "hello")), scan.files)
        assertEquals(1, scan.skipped)
    }
}
