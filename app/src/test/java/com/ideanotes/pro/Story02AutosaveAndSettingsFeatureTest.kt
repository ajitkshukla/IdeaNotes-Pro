package com.ideanotes.pro

import android.content.SharedPreferences
import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.cloud.AesGcmApiKeyCipher
import com.ideanotes.pro.cloud.AppSettingsStore
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteRepository
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ui.NotesCoordinator
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Story02AutosaveAndSettingsFeatureTest {

    companion object {
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    }

    private fun generateAes256Key(): SecretKey {
        return KeyGenerator.getInstance("AES").apply {
            init(256)
        }.generateKey()
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = LinkedHashMap<String, Any?>()
        private val listeners = mutableSetOf<SharedPreferences.OnSharedPreferenceChangeListener>()

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)

        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String?, defValue: Int): Int =
            (data[key] as? Int) ?: defValue

        override fun getLong(key: String?, defValue: Long): Long =
            (data[key] as? Long) ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float =
            (data[key] as? Float) ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = EditorImpl()

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {
            if (listener != null) listeners.add(listener)
        }

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {
            if (listener != null) listeners.remove(listener)
        }

        private inner class EditorImpl : SharedPreferences.Editor {
            private val pending = LinkedHashMap<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor {
                if (key != null) {
                    if (value == null) {
                        removals.add(key)
                        pending.remove(key)
                    } else {
                        pending[key] = value
                        removals.remove(key)
                    }
                }
                return this
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor {
                if (key != null) {
                    if (values == null) {
                        removals.add(key)
                        pending.remove(key)
                    } else {
                        pending[key] = values.toSet()
                        removals.remove(key)
                    }
                }
                return this
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
                if (key != null) {
                    pending[key] = value
                    removals.remove(key)
                }
                return this
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor {
                if (key != null) {
                    pending[key] = value
                    removals.remove(key)
                }
                return this
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor {
                if (key != null) {
                    pending[key] = value
                    removals.remove(key)
                }
                return this
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
                if (key != null) {
                    pending[key] = value
                    removals.remove(key)
                }
                return this
            }

            override fun remove(key: String?): SharedPreferences.Editor {
                if (key != null) {
                    removals.add(key)
                    pending.remove(key)
                }
                return this
            }

            override fun clear(): SharedPreferences.Editor {
                clearAll = true
                pending.clear()
                removals.clear()
                return this
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                val changedKeys = mutableSetOf<String>()
                if (clearAll) {
                    changedKeys.addAll(data.keys)
                    data.clear()
                }
                for (key in removals) {
                    if (data.containsKey(key)) {
                        data.remove(key)
                        changedKeys.add(key)
                    }
                }
                for ((key, value) in pending) {
                    data[key] = value
                    changedKeys.add(key)
                }
                for (key in changedKeys) {
                    listeners.toList().forEach {
                        it.onSharedPreferenceChanged(this@InMemorySharedPreferences, key)
                    }
                }
            }
        }
    }

    private class CountingNoteRepository(
        private val delegate: InMemoryNoteRepository = InMemoryNoteRepository()
    ) : NoteRepository by delegate {
        val updateNoteCount = AtomicInteger(0)
        val updatedNotes = CopyOnWriteArrayList<NoteEntity>()

        override suspend fun updateNote(note: NoteEntity) {
            updateNoteCount.incrementAndGet()
            updatedNotes.add(note)
            delegate.updateNote(note)
        }
    }

    private class FakeHandwritingRecognitionService : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
        override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
    }

    private class FakeAiAssistantService : AiAssistantService {
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> = Result.success("")
    }

    private class RecordingDispatcher(
        private val delegate: CoroutineDispatcher
    ) : CoroutineDispatcher() {
        val dispatchCount = AtomicInteger(0)
        val executionThreadNames = CopyOnWriteArrayList<String>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount.incrementAndGet()
            delegate.dispatch(context) {
                executionThreadNames.add(Thread.currentThread().name)
                block.run()
            }
        }
    }

    private fun sampleStroke(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        isHighlighter: Boolean = false
    ): InkStroke = InkStroke(
        colorArgb = if (isHighlighter) 0x80FFEB3BL else 0xFF1A1C1EL,
        strokeWidth = if (isHighlighter) 18f else 4f,
        isHighlighter = isHighlighter,
        points = listOf(
            InkPoint(x = startX, y = startY, timestamp = 1000L, pressure = 0.6f),
            InkPoint(x = endX, y = endY, timestamp = 1020L, pressure = 0.7f)
        )
    )

    @Test
    fun setGeminiApiKey_encryptsAtRestWithEncV1PrefixAndDecryptsOnRead() {
        val prefs = InMemorySharedPreferences()
        val key = generateAes256Key()
        val cipher = AesGcmApiKeyCipher { key }
        val store = AppSettingsStore(
            prefs = prefs,
            buildConfigApiKeyFallback = "",
            apiKeyCipher = cipher
        )

        store.setGeminiApiKey("dummy-gemini-test-01")

        val rawStored = prefs.getString(KEY_GEMINI_API_KEY, null)
        assertNotNull("Encrypted preference should be stored", rawStored)
        assertTrue(
            "Stored preference must use enc:v1: prefix",
            rawStored!!.startsWith(AesGcmApiKeyCipher.PREFIX)
        )
        assertFalse(
            "Raw SharedPreferences value must not contain plaintext API key",
            rawStored.contains("dummy-gemini-test-01")
        )
        assertEquals("dummy-gemini-test-01", store.getGeminiApiKey())
        assertEquals("dummy-gemini-test-01", store.settings.value.geminiApiKey)
        assertTrue(store.settings.value.isCustomApiKey)

        // Writing the same plaintext again uses a fresh random IV, producing distinct ciphertext
        store.setGeminiApiKey("dummy-gemini-test-01")
        val secondRawStored = prefs.getString(KEY_GEMINI_API_KEY, null)
        assertNotNull(secondRawStored)
        assertTrue(secondRawStored!!.startsWith(AesGcmApiKeyCipher.PREFIX))
        assertNotEquals(rawStored, secondRawStored)
        assertEquals("dummy-gemini-test-01", store.getGeminiApiKey())
    }

    @Test
    fun legacyPlaintextApiKey_transparentlyMigratesToEncryptedOnRead() {
        val prefs = InMemorySharedPreferences()
        prefs.edit().putString(KEY_GEMINI_API_KEY, "dummy-gemini-test-02").apply()

        val key = generateAes256Key()
        val cipher = AesGcmApiKeyCipher { key }
        val store = AppSettingsStore(
            prefs = prefs,
            buildConfigApiKeyFallback = "",
            apiKeyCipher = cipher
        )

        assertEquals("dummy-gemini-test-02", store.getGeminiApiKey())
        assertEquals("dummy-gemini-test-02", store.settings.value.geminiApiKey)
        assertTrue(store.settings.value.isCustomApiKey)

        val migratedRaw = prefs.getString(KEY_GEMINI_API_KEY, null)
        assertNotNull(migratedRaw)
        assertTrue(
            "Legacy plaintext preference should be migrated to enc:v1: ciphertext",
            migratedRaw!!.startsWith(AesGcmApiKeyCipher.PREFIX)
        )
        assertFalse(
            "Migrated SharedPreferences value must no longer contain plaintext",
            migratedRaw.contains("dummy-gemini-test-02")
        )
        assertEquals("dummy-gemini-test-02", cipher.decrypt(migratedRaw))

        // Subsequent store instances read the migrated encrypted value seamlessly
        val reloadedStore = AppSettingsStore(
            prefs = prefs,
            buildConfigApiKeyFallback = "",
            apiKeyCipher = cipher
        )
        assertEquals("dummy-gemini-test-02", reloadedStore.getGeminiApiKey())
        assertEquals("dummy-gemini-test-02", reloadedStore.settings.value.geminiApiKey)
    }

    @Test
    fun clearingGeminiApiKey_removesEncryptedEntryAndFallsBackToBuildConfig() {
        val prefs = InMemorySharedPreferences()
        val key = generateAes256Key()
        val cipher = AesGcmApiKeyCipher { key }
        val fallbackKey = "dummy-gemini-test-03"
        val store = AppSettingsStore(
            prefs = prefs,
            buildConfigApiKeyFallback = fallbackKey,
            apiKeyCipher = cipher
        )

        store.setGeminiApiKey("dummy-gemini-test-04")
        assertTrue(prefs.contains(KEY_GEMINI_API_KEY))
        assertEquals("dummy-gemini-test-04", store.getGeminiApiKey())
        assertTrue(store.settings.value.isCustomApiKey)

        store.setGeminiApiKey("")

        assertFalse("Clearing API key must remove pref entry", prefs.contains(KEY_GEMINI_API_KEY))
        assertNull(prefs.getString(KEY_GEMINI_API_KEY, null))
        assertEquals(fallbackKey, store.getGeminiApiKey())
        assertEquals(fallbackKey, store.settings.value.geminiApiKey)
        assertFalse(store.settings.value.isCustomApiKey)

        // Whitespace-only input should also clear the key and fall back cleanly
        store.setGeminiApiKey("dummy-gemini-test-05")
        store.setGeminiApiKey("   ")
        assertFalse(prefs.contains(KEY_GEMINI_API_KEY))
        assertEquals(fallbackKey, store.getGeminiApiKey())
        assertEquals(fallbackKey, store.settings.value.geminiApiKey)
        assertFalse(store.settings.value.isCustomApiKey)
    }

    @Test
    fun corruptOrTamperedEncryptedApiKey_degradesSafelyToBuildConfigFallback() {
        val key = generateAes256Key()
        val cipher = AesGcmApiKeyCipher { key }
        val fallbackKey = "dummy-gemini-test-06"

        // Case 1: Malformed Base64 payload
        val invalidBase64Prefs = InMemorySharedPreferences()
        invalidBase64Prefs.edit()
            .putString(KEY_GEMINI_API_KEY, "${AesGcmApiKeyCipher.PREFIX}%%%not-valid-base64%%%")
            .apply()
        val invalidBase64Store = AppSettingsStore(
            prefs = invalidBase64Prefs,
            buildConfigApiKeyFallback = fallbackKey,
            apiKeyCipher = cipher
        )
        assertEquals(fallbackKey, invalidBase64Store.getGeminiApiKey())
        assertEquals(fallbackKey, invalidBase64Store.settings.value.geminiApiKey)
        assertFalse(invalidBase64Store.settings.value.isCustomApiKey)

        // Case 2: Truncated payload shorter than 12-byte GCM IV
        val truncatedPayload = AesGcmApiKeyCipher.PREFIX + Base64.getEncoder().encodeToString(ByteArray(8))
        val truncatedPrefs = InMemorySharedPreferences()
        truncatedPrefs.edit().putString(KEY_GEMINI_API_KEY, truncatedPayload).apply()
        val truncatedStore = AppSettingsStore(
            prefs = truncatedPrefs,
            buildConfigApiKeyFallback = fallbackKey,
            apiKeyCipher = cipher
        )
        assertEquals(fallbackKey, truncatedStore.getGeminiApiKey())
        assertEquals(fallbackKey, truncatedStore.settings.value.geminiApiKey)
        assertFalse(truncatedStore.settings.value.isCustomApiKey)

        // Case 3: Valid ciphertext with tampered byte (fails GCM authentication tag check)
        val validEncrypted = cipher.encrypt("dummy-gemini-test-01")
        val decodedBytes = Base64.getDecoder().decode(validEncrypted.removePrefix(AesGcmApiKeyCipher.PREFIX))
        decodedBytes[decodedBytes.lastIndex] = (decodedBytes[decodedBytes.lastIndex].toInt() xor 0xFF).toByte()
        val tamperedValue = AesGcmApiKeyCipher.PREFIX + Base64.getEncoder().encodeToString(decodedBytes)

        val tamperedPrefs = InMemorySharedPreferences()
        tamperedPrefs.edit().putString(KEY_GEMINI_API_KEY, tamperedValue).apply()
        val tamperedStore = AppSettingsStore(
            prefs = tamperedPrefs,
            buildConfigApiKeyFallback = fallbackKey,
            apiKeyCipher = cipher
        )
        assertEquals(fallbackKey, tamperedStore.getGeminiApiKey())
        assertEquals(fallbackKey, tamperedStore.settings.value.geminiApiKey)
        assertFalse(tamperedStore.settings.value.isCustomApiKey)

        // Case 4: Ciphertext encrypted under a different key
        val wrongKeyCipher = AesGcmApiKeyCipher { generateAes256Key() }
        val wrongKeyEncrypted = wrongKeyCipher.encrypt("dummy-gemini-test-07")
        val wrongKeyPrefs = InMemorySharedPreferences()
        wrongKeyPrefs.edit().putString(KEY_GEMINI_API_KEY, wrongKeyEncrypted).apply()
        val wrongKeyStore = AppSettingsStore(
            prefs = wrongKeyPrefs,
            buildConfigApiKeyFallback = fallbackKey,
            apiKeyCipher = cipher
        )
        assertEquals(fallbackKey, wrongKeyStore.getGeminiApiKey())
        assertEquals(fallbackKey, wrongKeyStore.settings.value.geminiApiKey)
        assertFalse(wrongKeyStore.settings.value.isCustomApiKey)
    }

    @Test
    fun inMemoryTitleAndBodyEdits_deferRepositoryWritesUntilSingleFlushAndSecondFlushIsNoOp() = runTest {
        val repository = CountingNoteRepository()
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = FakeHandwritingRecognitionService(),
            aiService = FakeAiAssistantService()
        )

        val created = coordinator.createNewNote(
            initialTitle = "Initial Title",
            initialBody = "Initial Body"
        )
        assertFalse(coordinator.hasPendingAutosave)
        assertEquals(0, repository.updateNoteCount.get())

        // Multiple rapid in-memory edits must update UI state immediately without touching NoteRepository
        coordinator.updateTitleInMemory("Draft Title 1")
        coordinator.updateTitleInMemory("Final Autosaved Title")
        coordinator.updateBodyInMemory("Draft Body 1")
        coordinator.updateBodyInMemory("Final Autosaved Body")

        assertEquals("Final Autosaved Title", coordinator.uiState.value.title)
        assertEquals("Final Autosaved Body", coordinator.uiState.value.body)
        assertTrue(coordinator.hasPendingAutosave)
        assertEquals(
            "In-memory updates must not trigger repository writes",
            0,
            repository.updateNoteCount.get()
        )
        val unpersistedSnapshot = repository.getNoteById(created.id)
        assertNotNull(unpersistedSnapshot)
        assertEquals("Initial Title", unpersistedSnapshot!!.title)
        assertEquals("Initial Body", unpersistedSnapshot.body)

        // First flush writes once to repository and clears hasPendingAutosave
        coordinator.flushPendingAutosave()

        assertEquals(1, repository.updateNoteCount.get())
        assertFalse(coordinator.hasPendingAutosave)
        val persistedSnapshot = repository.getNoteById(created.id)
        assertNotNull(persistedSnapshot)
        assertEquals("Final Autosaved Title", persistedSnapshot!!.title)
        assertEquals("Final Autosaved Body", persistedSnapshot.body)

        // Second flush without further edits must be a strict no-op
        coordinator.flushPendingAutosave()

        assertEquals(1, repository.updateNoteCount.get())
        assertFalse(coordinator.hasPendingAutosave)
    }

    @Test
    fun selectNoteAsync_decodesStrokesOffMainThreadAndClearsPendingAutosave() = runTest {
        val workerName = "story02-select-note-worker"
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, workerName)
        }
        try {
            val computeDispatcher = RecordingDispatcher(executor.asCoroutineDispatcher())
            val repository = CountingNoteRepository()
            val coordinator = NotesCoordinator(
                repository = repository,
                recognizer = FakeHandwritingRecognitionService(),
                aiService = FakeAiAssistantService(),
                computeDispatcher = computeDispatcher
            )

            coordinator.createNewNote(initialTitle = "Note A", initialBody = "Body A")
            coordinator.updateTitleInMemory("Unsaved Note A Title")
            assertTrue(coordinator.hasPendingAutosave)

            val expectedStrokes = listOf(
                sampleStroke(10f, 20f, 110f, 40f, isHighlighter = false),
                sampleStroke(15f, 60f, 200f, 60f, isHighlighter = true)
            )
            val noteB = NoteEntity(
                id = 42L,
                title = "Note B With Ink",
                body = "Ink note body",
                inkStrokesJson = StrokeJsonCodec.encode(expectedStrokes),
                folder = "Projects",
                paperTemplate = PaperTemplate.GRID.name
            )

            val callerThreadName = Thread.currentThread().name
            val dispatchesBefore = computeDispatcher.dispatchCount.get()

            coordinator.selectNoteAsync(noteB)

            assertFalse(
                "selectNoteAsync must clear hasPendingAutosave",
                coordinator.hasPendingAutosave
            )
            assertEquals(42L, coordinator.activeNoteId.value)
            assertEquals(42L, coordinator.uiState.value.activeNoteId)
            assertEquals("Note B With Ink", coordinator.uiState.value.title)
            assertEquals("Ink note body", coordinator.uiState.value.body)
            assertEquals(expectedStrokes, coordinator.uiState.value.strokes)
            assertTrue(
                "Stroke decoding must dispatch onto computeDispatcher",
                computeDispatcher.dispatchCount.get() > dispatchesBefore
            )
            assertTrue(
                "Stroke decoding must execute on background worker thread, not caller thread",
                computeDispatcher.executionThreadNames.contains(workerName)
            )
            assertNotEquals(callerThreadName, workerName)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun selectNoteByIdAsync_decodesStrokesOffMainThreadClearsPendingAutosaveAndHandlesMissingId() = runTest {
        val workerName = "story02-select-by-id-worker"
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, workerName)
        }
        try {
            val computeDispatcher = RecordingDispatcher(executor.asCoroutineDispatcher())
            val expectedStrokes = listOf(
                sampleStroke(5f, 10f, 95f, 35f, isHighlighter = false)
            )
            val seededNote = NoteEntity(
                id = 77L,
                title = "Stored Ink Note",
                body = "Loaded by ID",
                inkStrokesJson = StrokeJsonCodec.encode(expectedStrokes),
                folder = "Research",
                paperTemplate = PaperTemplate.DOTS.name
            )
            val repository = CountingNoteRepository(
                InMemoryNoteRepository(initialNotes = listOf(seededNote))
            )
            val coordinator = NotesCoordinator(
                repository = repository,
                recognizer = FakeHandwritingRecognitionService(),
                aiService = FakeAiAssistantService(),
                computeDispatcher = computeDispatcher
            )

            coordinator.createNewNote(initialTitle = "Active Scratchpad", initialBody = "Initial")
            coordinator.updateBodyInMemory("Unsaved body change")
            assertTrue(coordinator.hasPendingAutosave)

            val callerThreadName = Thread.currentThread().name
            val dispatchesBefore = computeDispatcher.dispatchCount.get()

            val selected = coordinator.selectNoteByIdAsync(77L)

            assertNotNull(selected)
            assertEquals(77L, selected!!.id)
            assertFalse(
                "selectNoteByIdAsync must clear hasPendingAutosave",
                coordinator.hasPendingAutosave
            )
            assertEquals(77L, coordinator.activeNoteId.value)
            assertEquals("Stored Ink Note", coordinator.uiState.value.title)
            assertEquals("Loaded by ID", coordinator.uiState.value.body)
            assertEquals(expectedStrokes, coordinator.uiState.value.strokes)
            assertTrue(
                "Stroke decoding must dispatch onto computeDispatcher",
                computeDispatcher.dispatchCount.get() > dispatchesBefore
            )
            assertTrue(
                "Stroke decoding must execute on background worker thread",
                computeDispatcher.executionThreadNames.contains(workerName)
            )
            assertNotEquals(callerThreadName, workerName)

            // Non-existent ID returns null without altering the currently active note
            val missing = coordinator.selectNoteByIdAsync(999_999L)
            assertNull(missing)
            assertEquals(77L, coordinator.activeNoteId.value)
        } finally {
            executor.shutdownNow()
        }
    }
}
