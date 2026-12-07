package com.mygoods

import android.graphics.Bitmap
import com.mygoods.core.*
import com.mygoods.data.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class RepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private fun sample(photo: String? = null): Inventory {
        val product =
            Product(
                name = "=燕麦皂",
                category = "手工皂",
                photo = photo,
                measurement = Measurement("85", MeasurementUnit.GRAM),
            )
        val batch =
            Batch(
                productId = product.id,
                quantity = 3,
                totalCents = 10000,
                acquired = "2026-08-01",
                produced = "2026-08",
            )
        return Rules.acquire(
            Inventory(),
            product,
            batch,
            Piece(batchId = batch.id, costCents = null, tags = setOf("干皮", "燕麦")),
        )
    }

    @Test
    fun saveReloadRetiresLegacyUndoAndRejectsInvalidTransaction() = runBlocking {
        val directory = folder.newFolder()
        val repo = InventoryRepository(directory)
        repo.load()
        val sample = sample()
        repo.change { sample }
        java.io.File(directory, "undo.json").writeText(InventoryFormat.encode(Inventory()))
        val reopened = InventoryRepository(directory)
        reopened.load()
        assertEquals(sample, reopened.data.value)
        try {
            reopened.change { Rules.editBatch(it, it.batches.first().copy(quantity = 0)) }
            fail("invalid input accepted")
        } catch (_: IllegalArgumentException) {}
        assertEquals(sample, reopened.data.value)
        assertFalse(java.io.File(directory, "undo.json").exists())
        assertEquals(sample, reopened.data.value)
        val again = InventoryRepository(directory)
        again.load()
        assertEquals(sample, again.data.value)
    }

    @Test
    fun backupIncludesPhotosAndRestoreRetainsRollback() = runBlocking {
        val repo = InventoryRepository(folder.newFolder())
        repo.load()
        val image = ByteArrayOutputStream()
        Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
            .compress(Bitmap.CompressFormat.PNG, 100, image)
        val photo = repo.importPhoto(ByteArrayInputStream(image.toByteArray()))
        repo.change {
            val inventory = sample(photo)
            Rules.editProduct(inventory, inventory.products.single().withIcon("soap_round"))
        }
        val bytes = ByteArrayOutputStream()
        repo.backup(bytes)
        val preview = repo.inspectBackup(ByteArrayInputStream(bytes.toByteArray()))
        assertEquals(1, preview.photos.size)
        assertEquals(3, preview.inventory.pieces.size)
        repo.change { Inventory() }
        repo.restore(preview)
        val restored = repo.data.value!!
        assertEquals("85 g", restored.products.single().measurement?.display)
        assertEquals(3, restored.pieces.size)
        assertTrue(java.io.File(repo.photoDirectory, restored.products.single().photo!!).isFile)
        assertNotEquals(photo, restored.products.single().photo)
        assertNull(restored.products.single().displayedPhoto)
        assertEquals("soap_round", restored.products.single().icon)
        repo.rollbackRestore()
        assertEquals(0, repo.data.value!!.pieces.size)
    }

    @Test
    fun malformedBackupNeverChangesCurrentState() = runBlocking {
        val repo = InventoryRepository(folder.newFolder())
        repo.load()
        val data = sample()
        repo.change { data }
        fun zip(name: String, contents: ByteArray): ByteArray {
            val bytes = ByteArrayOutputStream()
            ZipOutputStream(bytes).use {
                it.putNextEntry(ZipEntry(name))
                it.write(contents)
                it.closeEntry()
            }
            return bytes.toByteArray()
        }
        for (bytes in
            listOf(
                "garbage".toByteArray(),
                zip("../inventory.json", byteArrayOf()),
                zip("inventory.json", "{} invalid".toByteArray()),
                zip("inventory.json", InventoryFormat.encode(sample("missing.jpg")).toByteArray()),
            )) {
            try {
                repo.inspectBackup(ByteArrayInputStream(bytes))
                fail("bad backup accepted")
            } catch (_: Exception) {}
            assertEquals(data, repo.data.value)
        }
    }

    @Test
    fun csvPreservesUnknownCostsAndEscapesFormulaText() = runBlocking {
        val repo = InventoryRepository(folder.newFolder())
        repo.load()
        repo.change { sample() }
        val bytes = ByteArrayOutputStream()
        repo.exportCsv(bytes)
        val csv = bytes.toString("UTF-8")
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"'=燕麦皂\""))
        assertEquals(5, csv.split("\n").size)
        assertTrue(csv.contains("2026-08\""))
        assertTrue(csv.contains("33.34"))
        assertTrue(csv.lineSequence().first().endsWith("\"单件重量或体积\""))
        assertTrue(csv.lines().drop(1).filter(String::isNotEmpty).all { it.endsWith("\"85 g\"") })
    }

    @Test
    fun photoImportRespectsCameraOrientation() = runBlocking {
        val source = folder.newFile("camera.jpg")
        source.outputStream().use {
            Bitmap.createBitmap(12, 8, Bitmap.Config.ARGB_8888)
                .compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        androidx.exifinterface.media.ExifInterface(source.path).apply {
            setAttribute(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, "6")
            saveAttributes()
        }
        val repo = InventoryRepository(folder.newFolder())
        val name = repo.importPhoto(source.inputStream())
        val bitmap =
            android.graphics.BitmapFactory.decodeFile(java.io.File(repo.photoDirectory, name).path)
        assertEquals(8, bitmap.width)
        assertEquals(12, bitmap.height)
        bitmap.recycle()
    }
}
