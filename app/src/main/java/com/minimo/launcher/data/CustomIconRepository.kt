package com.minimo.launcher.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
//noinspection ExifInterface
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** Saves the icon chosen for an app or for folders, and keeps the files of the images used. */
@Singleton
class CustomIconRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appInfoDao: AppInfoDao,
    private val folderDao: FolderDao,
    private val preferenceHelper: PreferenceHelper
) {
    // Saving a file and pointing a target at it are two steps. Under one lock, the clean-up of
    // unused files cannot run between them and delete the new one.
    private val mutex = Mutex()

    private val directory get() = File(context.filesDir, "icons")

    suspend fun setPackIcon(target: IconTarget, packageName: String, drawable: String) =
        save(target) { CustomIcon.FromPack(packageName, drawable).value }

    /** Copies the image, so the icon does not depend on the original. Throws if unreadable. */
    suspend fun setImage(target: IconTarget, uri: Uri) = save(target) { importImage(uri).value }

    suspend fun remove(target: IconTarget) = save(target) { "" }

    private suspend fun save(target: IconTarget, customIcon: () -> String) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                when (target) {
                    is IconTarget.App -> with(target.app) {
                        appInfoDao.setCustomIcon(
                            itemType, targetId, packageName, userHandle, customIcon()
                        )
                    }

                    is IconTarget.Folder -> folderDao.setCustomIcon(target.id, customIcon())
                    IconTarget.AllFolders -> preferenceHelper.set(Prefs.folderIcon, customIcon())
                }
                deleteUnused()
            }
        }

    /** Deletes the images of apps and folders that are gone; removing those only drops a row. */
    suspend fun deleteUnusedImages() = withContext(Dispatchers.IO) {
        mutex.withLock { deleteUnused() }
    }

    private suspend fun deleteUnused() {
        val files = directory.listFiles().orEmpty()
        if (files.isEmpty()) return
        val icons = appInfoDao.getCustomIcons() + folderDao.getCustomIcons() +
                preferenceHelper.observe(Prefs.folderIcon).first()
        val used = icons
            .mapNotNullTo(HashSet()) { (CustomIcon.parse(it) as? CustomIcon.Image)?.fileName }
        files.filterNot { it.name in used }.forEach { it.delete() }
    }

    /** Called on Dispatchers.IO. Returns null when the image is missing or damaged. */
    fun loadImage(image: CustomIcon.Image, sizePx: Int): CustomIconImage? {
        if (!fileNamePattern.matches(image.fileName)) return null
        val path = File(directory, image.fileName).path
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, options)
        // Halving first keeps a small icon smooth, as drawing alone would skip pixels.
        options.inSampleSize = sampleSize(maxOf(options.outWidth, options.outHeight), sizePx)
        options.inJustDecodeBounds = false
        val bitmap = BitmapFactory.decodeFile(path, options) ?: return null
        return CustomIconImage(
            bitmap = bitmap.fitInto(sizePx, sizePx),
            isSolid = image.fileName.endsWith(SOLID_SUFFIX)
        )
    }

    private fun importImage(uri: Uri): CustomIcon.Image {
        val decoded = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) decode(uri) else decodeLegacy(uri)
        } catch (error: OutOfMemoryError) {
            // An image too large to open must not take the launcher down.
            throw IOException("Image is too large", error)
        }
        val isSolid = !decoded.hasTransparentParts()
        val icon = if (isSolid) decoded.cropToSquare() else decoded.shrinkToIcon()

        val bytes = ByteArrayOutputStream().use {
            if (!icon.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                throw IOException("Cannot encode image")
            }
            it.toByteArray()
        }
        // Named after its contents, so everything given the same image shares one file.
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        val file = File(directory, hash + if (isSolid) SOLID_SUFFIX else SHAPED_SUFFIX)
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Cannot create icon directory")
        }
        // Renamed once complete, so a process killed midway leaves no broken icon behind.
        val temporary = File(directory, "$hash.tmp")
        try {
            temporary.writeBytes(bytes)
            if (!temporary.renameTo(file)) throw IOException("Cannot save image")
        } finally {
            temporary.delete()
        }
        return CustomIcon.Image(file.name)
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decode(uri: Uri): Bitmap = ImageDecoder.decodeBitmap(
        // Applies the rotation saved in a photo.
        ImageDecoder.createSource(context.contentResolver, uri)
    ) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
        val (width, height) = info.size.width to info.size.height
        val scale = decodeScale(width, height)
        if (scale < 1f) {
            decoder.setTargetSize(
                (width * scale).roundToInt().coerceAtLeast(1),
                (height * scale).roundToInt().coerceAtLeast(1)
            )
        }
    }

    /**
     * Android 8 cannot turn a photo by itself. It can read the rotation, though, which is all that
     * is needed here, so this does not bring in the androidx library for it.
     */
    @SuppressLint("ExifInterface")
    private fun decodeLegacy(uri: Uri): Bitmap {
        fun <T> read(block: (InputStream) -> T): T {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Cannot read image")
            return stream.use(block)
        }

        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        read { BitmapFactory.decodeStream(it, null, options) }
        val width = options.outWidth
        val height = options.outHeight
        if (width <= 0 || height <= 0) throw IOException("Not an image")
        val longestSide = maxOf(width, height)
        options.inSampleSize =
            sampleSize(longestSide, (longestSide * decodeScale(width, height)).roundToInt())
        options.inJustDecodeBounds = false
        val bitmap = read { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Cannot decode image")

        val orientation = try {
            read { ExifInterface(it) }.getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: IOException) {
            // Only some formats can say how they are rotated.
            ExifInterface.ORIENTATION_NORMAL
        }
        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    postRotate(90f)
                    postScale(-1f, 1f)
                }

                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    postRotate(-90f)
                    postScale(-1f, 1f)
                }

                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
            }
        }
        if (matrix.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /**
     * Keeps the shorter side large enough for a square crop, as whether to crop is only known
     * after decoding. Very long images are still held to a size that fits in memory.
     */
    private fun decodeScale(width: Int, height: Int): Float = minOf(
        1f,
        ICON_SIZE_PX / minOf(width, height).toFloat(),
        MAX_DECODED_SIDE_PX / maxOf(width, height).toFloat()
    )

    /** The largest power of two that [side] can be divided by without going below [target]. */
    private fun sampleSize(side: Int, target: Int): Int {
        var sampleSize = 1
        while (target > 0 && side / (sampleSize * 2) >= target) sampleSize *= 2
        return sampleSize
    }

    private companion object {
        /** Larger than any icon Minimo draws, on any screen density. */
        const val ICON_SIZE_PX = 512
        const val MAX_DECODED_SIDE_PX = 4096

        // Saved in the name, so that showing an icon does not examine its pixels again.
        const val SOLID_SUFFIX = "_solid.png"
        const val SHAPED_SUFFIX = "_shaped.png"
        val fileNamePattern = Regex("[a-f0-9]{64}(_solid|_shaped)\\.png")

        // Compression and smoothing can leave a solid image with pixels just short of opaque.
        const val TRANSPARENT_BELOW_ALPHA = 200

        fun Bitmap.hasTransparentParts(): Boolean {
            if (!hasAlpha()) return false
            val row = IntArray(width)
            for (y in 0 until height) {
                getPixels(row, 0, width, 0, y, width, 1)
                if (row.any { it ushr 24 < TRANSPARENT_BELOW_ALPHA }) return true
            }
            return false
        }

        fun Bitmap.cropToSquare(): Bitmap {
            val side = minOf(width, height)
            val square =
                Bitmap.createBitmap(this, (width - side) / 2, (height - side) / 2, side, side)
            return square.shrinkToIcon()
        }

        fun Bitmap.shrinkToIcon(): Bitmap {
            val scale = minOf(1f, ICON_SIZE_PX / maxOf(width, height).toFloat())
            return fitInto(
                (width * scale).roundToInt().coerceAtLeast(1),
                (height * scale).roundToInt().coerceAtLeast(1)
            )
        }

        /** Draws the whole image as large as fits, centred, over a transparent background. */
        fun Bitmap.fitInto(targetWidth: Int, targetHeight: Int): Bitmap {
            val scale = minOf(targetWidth / width.toFloat(), targetHeight / height.toFloat())
            val left = (targetWidth - width * scale) / 2
            val top = (targetHeight - height * scale) / 2
            val result = createBitmap(targetWidth, targetHeight)
            Canvas(result).drawBitmap(
                this,
                null,
                RectF(left, top, left + width * scale, top + height * scale),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            return result
        }
    }
}

/** [isSolid] images fill their square, and get the same round mask as the apps' own icons. */
class CustomIconImage(val bitmap: Bitmap, val isSolid: Boolean)
