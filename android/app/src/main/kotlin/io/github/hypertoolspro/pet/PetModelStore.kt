package io.github.hypertoolspro.pet

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import io.github.hypertoolspro.XposedPrefsSyncApp
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID
import java.util.zip.ZipFile

internal data class PetModel(val id: String, val name: String, val description: String, val sourceId: String)

internal enum class PetImportError { Invalid, Duplicate, Limit, InvalidId, NotFound, Network }
internal class PetImportException(val reason: PetImportError) : Exception()

private val catalogIdPattern = Regex("[a-z0-9]+(?:-[a-z0-9]+)*--[a-z0-9]+(?:-[a-z0-9]+)*")

internal const val BUILT_IN_SALARY_CAT_SOURCE = "salary-cat--zuochunjie"
private const val BUILT_IN_PET_ASSET_DIRECTORY = "pets/$BUILT_IN_SALARY_CAT_SOURCE"
private const val BUILT_IN_PET_SEED_MARKER = ".builtin-salary-cat-v1"

internal fun petCatalogId(input: String): String? = input.trim().lowercase()
    .takeIf { it.length <= 160 && catalogIdPattern.matches(it) }

internal fun isPetModelId(id: String): Boolean = id.length == 36 &&
    runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)

internal fun petRemoteFile(id: String): String {
    require(isPetModelId(id))
    return "island_pet_$id.bin"
}

internal class PetModelStore(context: Context) {
    private val app = context.applicationContext
    private val directory = File(app.filesDir, "island-pets")

    private fun file(id: String) = File(directory, petRemoteFile(id))

    /**
     * Copies the bundled SalaryCat Codex Pet into the regular model directory once.
     *
     * The marker deliberately survives manual deletion: removing the built-in pet should keep it
     * removed until the app data is cleared, rather than silently re-importing it on every launch.
     */
    fun seedBuiltInModels() = synchronized(lock) {
        val marker = File(directory, BUILT_IN_PET_SEED_MARKER)
        if (marker.isFile) return@synchronized
        try {
            val existing = models()
            if (existing.any { it.sourceId == BUILT_IN_SALARY_CAT_SOURCE }) {
                markBuiltInSeeded(marker)
                return@synchronized
            }
            if (existing.size >= MAX_MODELS) return@synchronized
            val base = "$BUILT_IN_PET_ASSET_DIRECTORY/"
            val text = app.assets.open(base + "pet.json")
                .use { it.readBounded(MAX_MANIFEST_BYTES) }
                .toString(Charsets.UTF_8)
            val manifest = PetManifest.parse(text)
            require(manifest.sourceId == BUILT_IN_SALARY_CAT_SOURCE)
            val bytes = app.assets.open(base + "spritesheet.webp")
                .use { it.readBounded(MAX_PET_IMAGE_BYTES) }
            saveModel(text, bytes)
            markBuiltInSeeded(marker)
        } catch (_: Exception) {
            // The next app start retries; the launch flow must never fail because an asset is missing.
        }
    }

    private fun markBuiltInSeeded(marker: File) {
        try {
            marker.parentFile?.let { if (!it.isDirectory) it.mkdirs() }
            marker.writeText("1")
        } catch (_: Exception) {
            // Retry on the next launch when the marker could not be persisted.
        }
    }

    fun models(): List<PetModel> = directory.listFiles().orEmpty().mapNotNull { file ->
        val id = file.name.removePrefix("island_pet_").removeSuffix(".bin")
        if (!isPetModelId(id) || file.name != petRemoteFile(id)) return@mapNotNull null
        model(id)
    }.sortedBy { it.name.lowercase() }

    fun adoptedModels(): List<PetModel> = models().filter { CatDenStore(app, it.id).isAdopted() }

    fun selectAdopted(id: String, prefs: FlutterPrefsRepository) = synchronized(lock) {
        check(file(id).isFile && CatDenStore(app, id).isAdopted())
        // Adopted models have already been applied and their remote files are retained.
        prefs.putString(CatDenSettings.MODEL_ID, id)
        PetWidgetProvider.requestUpdate(app)
        PetSceneRuntime.requestRecompute(app)
    }

    fun abandon(id: String, prefs: FlutterPrefsRepository) = synchronized(lock) {
        require(isPetModelId(id))
        if (prefs.getString(CatDenSettings.MODEL_ID) == id) {
            val next = adoptedModels().firstOrNull { it.id != id }
            if (next == null) prefs.remove(CatDenSettings.MODEL_ID) else selectAdopted(next.id, prefs)
        }
        CatDenStore(app, id).abandon()
        PetWidgetProvider.requestUpdate(app)
        PetSceneRuntime.requestRecompute(app)
    }

    fun model(id: String): PetModel? = runCatching {
        val manifest = DataInputStream(file(id).inputStream().buffered()).use { it.readPetManifest() }
        PetModel(id, manifest.name, manifest.description, manifest.sourceId)
    }.getOrNull()

    fun atlas(id: String): PetAtlas? = runCatching { PetAtlas.load(file(id).inputStream(), sample = 2) }.getOrNull()

    fun revision(id: String): Long = runCatching { file(id).lastModified() }.getOrDefault(0L)

    fun thumbnail(id: String) = runCatching { file(id).inputStream().use(PetAtlas::thumbnail) }.getOrNull()

    /**
     * Still image for the widget, rendered from the same atlas crop and scale
     * as the animated frames so switching 小宠活动 on/off does not resize the pet.
     */
    fun widgetThumbnail(id: String): Bitmap? = runCatching {
        atlas(id)?.previewBitmap(
            motion = PetMotion.Idle,
            elapsed = 0L,
            size = WIDGET_THUMBNAIL_SIZE,
            fill = true,
        )
    }.getOrNull()

    fun import(uri: Uri) = synchronized(lock) {
        checkCapacity()
        val archive = File.createTempFile("pet-import-", ".zip", app.cacheDir)
        try {
            requireNotNull(app.contentResolver.openInputStream(uri)).use { input ->
                archive.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_PET_IMAGE_BYTES + 1024 * 1024)
                        output.write(buffer, 0, count)
                    }
                }
            }
            ZipFile(archive).use { zip ->
                require(zip.size() <= 512)
                val entries = zip.entries().asSequence().filterNot { it.isDirectory || it.name.startsWith("__MACOSX/") }.toList()
                val metadata = entries.single { it.name.substringAfterLast('/') == "pet.json" }
                val text = zip.getInputStream(metadata).use { it.readBounded(MAX_MANIFEST_BYTES) }.toString(Charsets.UTF_8)
                val manifest = PetManifest.parse(text)
                checkCapacity(manifest.sourceId)
                val path = spritePath(manifest)
                val folder = metadata.name.substringBeforeLast('/', "").let { if (it.isEmpty()) it else "$it/" }
                val matching = entries.filter { it.name == folder + path }
                val image = if (matching.isNotEmpty()) matching.single() else entries.single {
                    it.name == "${folder}spritesheet.webp" || it.name == "${folder}spritesheet.png"
                }
                val bytes = zip.getInputStream(image).use { it.readBounded(MAX_PET_IMAGE_BYTES) }
                saveModel(text, bytes)
            }
        } catch (error: PetImportException) {
            throw error
        } catch (_: Exception) {
            throw PetImportException(PetImportError.Invalid)
        } finally {
            archive.delete()
        }
    }

    fun importFolder(tree: Uri) = synchronized(lock) {
        checkCapacity()
        try {
            val metadata = requireNotNull(findTreeDocument(tree, "pet.json"))
            val resolver = app.contentResolver
            val text = requireNotNull(resolver.openInputStream(metadata))
                .use { it.readBounded(MAX_MANIFEST_BYTES) }.toString(Charsets.UTF_8)
            val manifest = PetManifest.parse(text)
            checkCapacity(manifest.sourceId)
            val image = requireNotNull(findTreeDocument(tree, spritePath(manifest)))
            val bytes = requireNotNull(resolver.openInputStream(image)).use { it.readBounded(MAX_PET_IMAGE_BYTES) }
            saveModel(text, bytes)
        } catch (error: PetImportException) {
            throw error
        } catch (_: Exception) {
            throw PetImportException(PetImportError.Invalid)
        }
    }

    private fun findTreeDocument(tree: Uri, path: String): Uri? {
        val idColumn = DocumentsContract.Document.COLUMN_DOCUMENT_ID
        val nameColumn = DocumentsContract.Document.COLUMN_DISPLAY_NAME
        val projection = arrayOf(idColumn, nameColumn)
        var parent = DocumentsContract.getTreeDocumentId(tree)
        for (segment in path.split('/')) {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
            parent = app.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(idColumn)
                val nameIndex = cursor.getColumnIndexOrThrow(nameColumn)
                var match: String? = null
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIndex) != segment) continue
                    require(match == null)
                    match = cursor.getString(idIndex)
                }
                match
            } ?: return null
        }
        return DocumentsContract.buildDocumentUriUsingTree(tree, parent)
    }

    fun importFromCatalog(input: String) {
        val id = petCatalogId(input) ?: throw PetImportException(PetImportError.InvalidId)
        synchronized(lock) { checkCapacity(id) }
        val text = download(id, "pet.json", MAX_MANIFEST_BYTES).toString(Charsets.UTF_8)
        val path = try {
            val manifest = PetManifest.parse(text)
            require(manifest.sourceId == id)
            spritePath(manifest).also { require(it == "spritesheet.webp" || it == "spritesheet.png") }
        } catch (_: Exception) {
            throw PetImportException(PetImportError.Invalid)
        }
        val bytes = download(id, path, MAX_PET_IMAGE_BYTES)
        synchronized(lock) {
            checkCapacity(id)
            saveModel(text, bytes)
        }
    }

    private fun download(id: String, name: String, limit: Int): ByteArray {
        val connection = (URI("$CATALOG_BASE/$id/$name").toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = false
        }
        try {
            when (connection.responseCode) {
                HttpURLConnection.HTTP_NOT_FOUND -> throw PetImportException(PetImportError.NotFound)
                HttpURLConnection.HTTP_OK -> Unit
                else -> throw PetImportException(PetImportError.Network)
            }
            if (connection.contentLengthLong > limit) throw PetImportException(PetImportError.Invalid)
            return connection.inputStream.use { it.readBounded(limit) }
        } catch (error: java.io.IOException) {
            throw PetImportException(PetImportError.Network)
        } catch (_: IllegalArgumentException) {
            throw PetImportException(PetImportError.Invalid)
        } finally {
            connection.disconnect()
        }
    }

    private fun checkCapacity(sourceId: String? = null) {
        val existing = models()
        if (existing.any { it.sourceId == sourceId }) throw PetImportException(PetImportError.Duplicate)
        if (existing.size >= MAX_MODELS) throw PetImportException(PetImportError.Limit)
    }

    private fun spritePath(manifest: PetManifest): String {
        val path = (manifest.json.opt("spritesheetPath") as? String)?.trim()?.removePrefix("./").orEmpty()
        require(path.isNotEmpty() && '\\' !in path && path.split('/').none { it.isEmpty() || it == ".." || it == "." })
        return path
    }

    private fun saveModel(text: String, bytes: ByteArray) {
        check(directory.isDirectory || directory.mkdirs())
        val target = file(UUID.randomUUID().toString())
        val temporary = File.createTempFile("import-", ".tmp", directory)
        try {
            DataOutputStream(temporary.outputStream().buffered()).use {
                it.writeInt(PET_FILE_MAGIC)
                it.writeUTF(text)
                it.writeInt(bytes.size)
                it.write(bytes)
            }
            try {
                temporary.inputStream().use { PetAtlas.load(it, sample = 2) }
            } catch (_: IllegalArgumentException) {
                throw PetImportException(PetImportError.Invalid)
            }
            check(temporary.renameTo(target))
        } finally {
            temporary.delete()
        }
    }

    /**
     * Publish a model file for the SystemUI pet overlay. Scene switching can use
     * any installed model, not only the globally applied one, so each selected
     * model must have its file available through RemotePreferences.
     */
    fun ensurePublished(id: String): Boolean = synchronized(lock) {
        if (!isPetModelId(id)) return@synchronized false
        val source = file(id)
        if (!source.isFile) return@synchronized false
        val state = app.getSharedPreferences(CatDenSettings.SCENE_STATE_PREFS, Context.MODE_PRIVATE)
        val key = "published:$id"
        val revision = source.lastModified()
        if (state.getLong(key, -1L) == revision) return@synchronized true
        if (!XposedPrefsSyncApp.isReady()) return@synchronized false
        return@synchronized try {
            (app as XposedPrefsSyncApp).publishPetModel(petRemoteFile(id), source.inputStream())
            state.edit().putLong(key, revision).apply()
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun apply(id: String, prefs: FlutterPrefsRepository) = synchronized(lock) {
        // Publish the complete file before advertising the ID to the Hook.
        if (prefs.getString(CatDenSettings.MODEL_ID) == id) return@synchronized
        check(ensurePublished(id)) { "Could not publish pet model" }
        prefs.putString(CatDenSettings.MODEL_ID, id)
        PetWidgetProvider.requestUpdate(app)
        PetSceneRuntime.requestRecompute(app)
    }

    fun delete(id: String, prefs: FlutterPrefsRepository) = synchronized(lock) {
        val target = file(id)
        check(!target.exists() || target.delete())
        if (prefs.getString(CatDenSettings.MODEL_ID) == id) prefs.remove(CatDenSettings.MODEL_ID)
        CatDenStore(app, id).abandon()
        app.deleteSharedPreferences(CatDenStore.preferencesName(id))
        (app as XposedPrefsSyncApp).removePetModel(petRemoteFile(id))
        PetWidgetProvider.requestUpdate(app)
        PetSceneRuntime.requestRecompute(app)
    }

    private fun InputStream.readBounded(limit: Int): ByteArray = readNBytes(limit + 1).also { require(it.size <= limit) }

    private companion object {
        const val MAX_MANIFEST_BYTES = 16 * 1024
        const val MAX_MODELS = 64
        const val WIDGET_THUMBNAIL_SIZE = 144
        const val CATALOG_BASE = "https://raw.githubusercontent.com/legeling/awesome-codex-pet/main/pets"
        val lock = Any()
    }
}
