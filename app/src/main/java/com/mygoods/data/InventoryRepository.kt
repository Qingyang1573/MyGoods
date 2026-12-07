package com.mygoods.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import com.mygoods.core.*
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One atomic document is sufficient for a personal inventory; UI never owns persisted objects.
 * Photos are immutable, content lives in private storage, writes are serialized.
 */
class InventoryRepository(private val directory: File) {
    private val lock = Mutex()
    private val file = AtomicFile(File(directory, "inventory.json"))
    private val rollback = AtomicFile(File(directory, "before-restore.json"))
    val photoDirectory = File(directory, "photos").apply { mkdirs() }
    private val mutable = MutableStateFlow<Inventory?>(null)
    val data = mutable.asStateFlow()
    val canRollback = MutableStateFlow(rollback.baseFile.exists())

    suspend fun load() =
        withContext(Dispatchers.IO) {
            lock.withLock {
                directory.mkdirs()
                // Remove the obsolete snapshot without ever applying it to current records.
                AtomicFile(File(directory, "undo.json")).delete()
                mutable.value =
                    if (file.baseFile.exists() || File(directory, "inventory.json.bak").exists())
                        InventoryFormat.decode(
                            file.openRead().bufferedReader().use { it.readText() }
                        )
                    else Inventory()
            }
        }

    suspend fun change(transform: (Inventory) -> Inventory) =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val before = checkNotNull(mutable.value) { "数据尚未加载" }
                val after = transform(before).also(Rules::validate)
                if (before != after) {
                    write(file, InventoryFormat.encode(after))
                    mutable.value = after
                }
            }
        }

    suspend fun preferences(update: (Preferences) -> Preferences) =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val current = mutable.value ?: return@withLock
                val after =
                    current.copy(preferences = update(current.preferences)).also(Rules::validate)
                write(file, InventoryFormat.encode(after))
                mutable.value = after
            }
        }

    suspend fun importPhoto(input: InputStream): String =
        withContext(Dispatchers.IO) {
            val bytes = input.use { it.readBounded(25 * 1024 * 1024) }
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            require(options.outWidth > 0 && options.outHeight > 0) { "无法读取此图片" }
            var sample = 1
            while (maxOf(options.outWidth, options.outHeight) / sample > 1600) sample *= 2
            val decoded =
                BitmapFactory.decodeByteArray(
                    bytes,
                    0,
                    bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                ) ?: error("无法读取此图片")
            val orientation =
                runCatching {
                        androidx.exifinterface.media
                            .ExifInterface(java.io.ByteArrayInputStream(bytes))
                            .getAttributeInt(
                                androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                                1,
                            )
                    }
                    .getOrDefault(1)
            val matrix =
                android.graphics.Matrix().apply {
                    when (orientation) {
                        2 -> setScale(-1f, 1f)
                        3 -> setRotate(180f)
                        4 -> setScale(1f, -1f)
                        5 -> {
                            setRotate(90f)
                            postScale(-1f, 1f)
                        }
                        6 -> setRotate(90f)
                        7 -> {
                            setRotate(-90f)
                            postScale(-1f, 1f)
                        }
                        8 -> setRotate(-90f)
                    }
                }
            val bitmap =
                if (matrix.isIdentity) decoded
                else
                    Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                        .also { decoded.recycle() }
            val name = "${newId()}.jpg"
            try {
                File(photoDirectory, name).outputStream().use {
                    require(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it)) { "图片保存失败" }
                }
            } finally {
                bitmap.recycle()
            }
            name
        }

    suspend fun backup(output: OutputStream) =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val snapshot = checkNotNull(mutable.value)
                ZipOutputStream(output).use { zip ->
                    zip.putNextEntry(ZipEntry("inventory.json"))
                    zip.write(InventoryFormat.encode(snapshot).toByteArray())
                    zip.closeEntry()
                    snapshot.products
                        .mapNotNull { it.photo }
                        .distinct()
                        .forEach { name ->
                            val photo = File(photoDirectory, name)
                            require(photo.isFile) { "照片文件缺失，备份未完成" }
                            zip.putNextEntry(ZipEntry("photos/$name"))
                            photo.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                }
            }
        }

    suspend fun inspectBackup(input: InputStream): BackupPreview =
        withContext(Dispatchers.IO) {
            val entries = linkedMapOf<String, ByteArray>()
            var total = 0L
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    require(
                        entry.name == "inventory.json" ||
                            entry.name.matches(Regex("photos/[a-zA-Z0-9-]+\\.jpg"))
                    ) {
                        "备份含不支持的文件"
                    }
                    require(!entries.containsKey(entry.name) && entries.size < 10001) {
                        "备份文件重复或数量过多"
                    }
                    val bytes =
                        zip.readBounded(
                            if (entry.name == "inventory.json") 30 * 1024 * 1024
                            else 25 * 1024 * 1024
                        )
                    total += bytes.size
                    require(total <= 200L * 1024 * 1024) { "备份超过 200 MB" }
                    entries[entry.name] = bytes
                }
            }
            val snapshot =
                InventoryFormat.decode(
                    entries.remove("inventory.json")?.toString(Charsets.UTF_8) ?: error("缺少物品数据")
                )
            val photos =
                snapshot.products
                    .mapNotNull { it.photo }
                    .distinct()
                    .associateWith { name ->
                        val bytes = entries["photos/$name"] ?: error("备份照片缺失")
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                        require(options.outWidth > 0 && options.outHeight > 0) { "备份照片损坏" }
                        bytes
                    }
            BackupPreview(snapshot, photos)
        }

    suspend fun restore(preview: BackupPreview) =
        withContext(Dispatchers.IO) {
            lock.withLock {
                Rules.validate(preview.inventory)
                // Copy under fresh names: a failed restore cannot overwrite photos used by existing
                // data.
                val names =
                    preview.photos.mapValues { (name, bytes) ->
                        require(name.matches(Regex("[a-zA-Z0-9-]+\\.jpg")))
                        val next = "${newId()}.jpg"
                        File(photoDirectory, next).outputStream().use { it.write(bytes) }
                        next
                    }
                val after =
                    preview.inventory
                        .copy(
                            products =
                                preview.inventory.products.map { p ->
                                    p.copy(photo = p.photo?.let { names[it] ?: error("照片缺失") })
                                }
                        )
                        .also(Rules::validate)
                mutable.value?.let {
                    write(rollback, InventoryFormat.encode(it))
                    canRollback.value = true
                }
                write(file, InventoryFormat.encode(after))
                mutable.value = after
            }
        }

    suspend fun rollbackRestore() =
        withContext(Dispatchers.IO) {
            lock.withLock {
                require(canRollback.value) { "没有恢复前副本" }
                val previous =
                    InventoryFormat.decode(
                        rollback.openRead().bufferedReader().use { it.readText() }
                    )
                write(file, InventoryFormat.encode(previous))
                mutable.value = previous
            }
        }

    suspend fun exportCsv(output: OutputStream) =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val snapshot = checkNotNull(mutable.value)
                output.bufferedWriter(Charsets.UTF_8).use { writer ->
                    writer.write("\uFEFF")
                    writer.appendLine(
                        listOf(
                                "物品编号",
                                "名称",
                                "类别",
                                "品牌",
                                "性质",
                                "单位",
                                "批次",
                                "原始入库数量",
                                "单件成本(元)",
                                "批次总价(元)",
                                "持有日",
                                "生产日期",
                                "启用日",
                                "退出日",
                                "状态",
                                "退出原因",
                                "获得方式",
                                "来源",
                                "标签",
                                "单件备注",
                                "批次备注",
                                "单件重量或体积",
                            )
                            .joinToString(",", transform = ::csvCell)
                    )
                    snapshot.pieces.forEach { u ->
                        val p = snapshot.productOf(u)
                        val b = snapshot.batch(u.batchId)
                        writer.appendLine(
                            listOf(
                                    u.id,
                                    p.name,
                                    p.category,
                                    p.brand,
                                    p.kind.label,
                                    p.unit,
                                    b.id,
                                    b.quantity.toString(),
                                    u.costCents
                                        ?.let {
                                            java.math.BigDecimal.valueOf(it, 2).toPlainString()
                                        }
                                        .orEmpty(),
                                    b.totalCents
                                        ?.let {
                                            java.math.BigDecimal.valueOf(it, 2).toPlainString()
                                        }
                                        .orEmpty(),
                                    b.acquired.orEmpty(),
                                    b.produced.orEmpty(),
                                    u.activated.orEmpty(),
                                    u.exited.orEmpty(),
                                    u.status.label,
                                    u.reason?.label.orEmpty(),
                                    b.method,
                                    b.source,
                                    u.tags.joinToString(" / "),
                                    u.note,
                                    b.note,
                                    p.measurement?.display.orEmpty(),
                                )
                                .joinToString(",", transform = ::csvCell)
                        )
                    }
                }
            }
        }

    private fun write(target: AtomicFile, text: String) {
        val stream = target.startWrite()
        try {
            stream.write(text.toByteArray())
            target.finishWrite(stream)
        } catch (e: Exception) {
            target.failWrite(stream)
            throw e
        }
    }
}

data class BackupPreview(val inventory: Inventory, val photos: Map<String, ByteArray>)

internal fun InputStream.readBounded(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = read(buffer)
        if (count == -1) break
        require(out.size() + count <= limit) { "文件过大" }
        out.write(buffer, 0, count)
    }
    return out.toByteArray()
}

internal fun csvCell(value: String): String {
    // Prevent spreadsheet formula execution in user-entered text.
    val safe =
        if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r')) "'$value"
        else value
    return "\"${safe.replace("\"", "\"\"")}\""
}
