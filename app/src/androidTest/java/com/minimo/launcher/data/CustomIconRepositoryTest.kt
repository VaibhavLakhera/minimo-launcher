package com.minimo.launcher.data

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.minimo.launcher.data.entities.AppInfoEntity
import com.minimo.launcher.data.entities.AppItemType
import com.minimo.launcher.data.entities.FolderEntity
import com.minimo.launcher.ui.entities.AppPreferenceTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CustomIconRepositoryTest {
    private lateinit var directory: File
    private lateinit var database: AppDatabase
    private lateinit var preferenceHelper: PreferenceHelper
    private lateinit var repository: CustomIconRepository
    private val preferencesScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val first =
        IconTarget.App(AppPreferenceTarget(AppItemType.APP, "com.first", "main", 0))
    private val second =
        IconTarget.App(AppPreferenceTarget(AppItemType.APP, "com.second", "main", 0))
    private val folder = IconTarget.Folder("folder-id")

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Keeps the icons of the installed app out of reach.
        directory =
            File(context.cacheDir, "custom-icon-test").apply { deleteRecursively(); mkdirs() }
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        preferenceHelper = PreferenceHelper(
            PreferenceDataStoreFactory.create(scope = preferencesScope) {
                File(directory, "test.preferences_pb")
            }
        )
        repository = CustomIconRepository(
            object : ContextWrapper(context) {
                override fun getFilesDir() = directory
            },
            database.appInfoDao(),
            database.folderDao(),
            preferenceHelper
        )
        database.appInfoDao().addApps(listOf(first.app, second.app).map(::entity))
        database.folderDao().insert(FolderEntity(folder.id, "Work", "work"))
    }

    @After
    fun tearDown() {
        database.close()
        preferencesScope.cancel()
        directory.deleteRecursively()
    }

    @Test
    fun solidImageIsCroppedToItsCentre() = runBlocking {
        // Red, then a green square, then blue. Only the square is left after cropping.
        val image = bitmap(900, 300) { canvas, paint ->
            canvas.drawColor(Color.RED)
            canvas.drawRect(300f, 0f, 600f, 300f, paint.apply { color = Color.GREEN })
            canvas.drawRect(600f, 0f, 900f, 300f, paint.apply { color = Color.BLUE })
        }
        repository.setImage(first, save(image, Bitmap.CompressFormat.PNG))

        val icon = load(first)
        assertTrue(icon.isSolid)
        assertEquals(SIZE, icon.bitmap.width)
        assertEquals(SIZE, icon.bitmap.height)
        assertColor(Color.GREEN, icon.bitmap.getPixel(4, SIZE / 2))
        assertColor(Color.GREEN, icon.bitmap.getPixel(SIZE - 4, SIZE / 2))
    }

    @Test
    fun imageWithTransparentPartsKeepsItsShape() = runBlocking {
        val image = bitmap(1200, 600) { canvas, paint ->
            canvas.drawOval(0f, 0f, 1200f, 600f, paint.apply { color = Color.GREEN })
        }
        repository.setImage(first, save(image, Bitmap.CompressFormat.PNG))

        val icon = load(first)
        assertFalse(icon.isSolid)
        // Half as high as it is wide, so it is centred with empty space above and below.
        assertEquals(0, Color.alpha(icon.bitmap.getPixel(SIZE / 2, SIZE / 8)))
        assertEquals(0, Color.alpha(icon.bitmap.getPixel(2, SIZE / 4 + 2)))
        assertColor(Color.GREEN, icon.bitmap.getPixel(SIZE / 2, SIZE / 2))
        assertColor(Color.GREEN, icon.bitmap.getPixel(4, SIZE / 2))
    }

    @Test
    fun photoIsTurnedTheWayItWasTaken() = runBlocking {
        val image = bitmap(400, 400) { canvas, paint ->
            canvas.drawColor(Color.BLUE)
            canvas.drawRect(0f, 0f, 200f, 400f, paint.apply { color = Color.RED })
        }
        val uri = save(image, Bitmap.CompressFormat.JPEG)
        val file = File(uri.path!!)
        val jpeg = file.readBytes()
        // The orientation goes right after the two bytes every JPEG starts with. The empty bytes
        // at the end are for Android 8, which reads no orientation from files below 5000 bytes.
        file.writeBytes(
            jpeg.copyOf(2) + rotatedBy90Exif + jpeg.copyOfRange(2, jpeg.size) + ByteArray(5000)
        )
        repository.setImage(first, uri)

        // A quarter turn clockwise moves the left half to the top.
        val icon = load(first)
        assertColor(Color.RED, icon.bitmap.getPixel(SIZE / 2, SIZE / 4))
        assertColor(Color.BLUE, icon.bitmap.getPixel(SIZE / 2, SIZE * 3 / 4))
    }

    @Test
    fun imageStaysUntilNoAppUsesIt() = runBlocking {
        val uri = save(bitmap(64, 64) { canvas, _ -> canvas.drawColor(Color.RED) })
        repository.setImage(first, uri)
        repository.setImage(second, uri)
        assertEquals(1, savedImages().size)

        repository.remove(first)
        assertEquals("", customIcon(first))
        assertEquals(1, savedImages().size)

        repository.setPackIcon(second, "com.icons", "browser")
        assertEquals("pack:com.icons/browser", customIcon(second))
        assertEquals(0, savedImages().size)
    }

    @Test
    fun folderIconAndItsDefaultAreSavedApart() = runBlocking {
        repository.setPackIcon(IconTarget.AllFolders, "com.icons", "default")
        assertEquals("", customIcon(folder))

        repository.setPackIcon(folder, "com.icons", "work")
        assertEquals("pack:com.icons/work", customIcon(folder))
        assertEquals("pack:com.icons/default", customIcon(IconTarget.AllFolders))

        repository.remove(folder)
        assertEquals("", customIcon(folder))
        assertEquals("pack:com.icons/default", customIcon(IconTarget.AllFolders))

        repository.remove(IconTarget.AllFolders)
        assertEquals("", customIcon(IconTarget.AllFolders))
    }

    @Test
    fun imageStaysWhileAFolderOrTheDefaultUsesIt() = runBlocking {
        val uri = save(bitmap(64, 64) { canvas, _ -> canvas.drawColor(Color.RED) })
        listOf(first, folder, IconTarget.AllFolders).forEach { repository.setImage(it, uri) }
        assertEquals(1, savedImages().size)

        repository.remove(first)
        assertEquals(1, savedImages().size)

        database.folderDao().delete(folder.id)
        repository.deleteUnusedImages()
        assertEquals(1, savedImages().size)

        repository.remove(IconTarget.AllFolders)
        assertEquals(0, savedImages().size)
    }

    @Test
    fun targetIsReadBackFromItsValue() {
        listOf(first, folder, IconTarget.AllFolders).forEach {
            assertEquals(it, IconTarget.parse(it.value))
        }
        assertNull(IconTarget.parse(""))
    }

    @Test
    fun cleanUpDeletesTheImagesOfUninstalledApps() = runBlocking {
        val uri = save(bitmap(64, 64) { canvas, _ -> canvas.drawColor(Color.RED) })
        repository.setImage(first, uri)
        val image = image(first)
        repository.deleteUnusedImages()
        assertNotNull(repository.loadImage(image, SIZE))

        database.appInfoDao()
            .deleteAppTransaction(
                first.app.itemType, first.app.targetId, first.app.packageName, 0
            )
        repository.deleteUnusedImages()
        assertEquals(0, savedImages().size)
        assertNull(repository.loadImage(image, SIZE))
    }

    @Test
    fun unreadableImageKeepsTheCurrentIcon() = runBlocking {
        repository.setPackIcon(first, "com.icons", "browser")
        val file = File(directory, "broken.png").apply { writeText("not an image") }

        assertTrue(runCatching { repository.setImage(first, Uri.fromFile(file)) }.isFailure)
        assertEquals("pack:com.icons/browser", customIcon(first))
        assertEquals(0, savedImages().size)
    }

    @Test
    fun onlyFilesWrittenByTheRepositoryAreLoaded() {
        save(bitmap(64, 64) { canvas, _ -> canvas.drawColor(Color.RED) })
        assertNull(repository.loadImage(CustomIcon.Image("../source.png"), SIZE))
        assertNull(CustomIcon.parse(""))
        assertNull(CustomIcon.parse("pack:com.icons"))
        assertNull(CustomIcon.parse("unknown:value"))
    }

    private fun bitmap(width: Int, height: Int, draw: (Canvas, Paint) -> Unit): Bitmap =
        createBitmap(width, height).also { draw(Canvas(it), Paint()) }

    private fun save(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG
    ): Uri {
        val extension = if (format == Bitmap.CompressFormat.PNG) "png" else "jpg"
        val file = File(directory, "source.$extension")
        file.outputStream().use { bitmap.compress(format, 95, it) }
        return Uri.fromFile(file)
    }

    private fun savedImages() = File(directory, "icons").list().orEmpty().toList()

    private suspend fun customIcon(target: IconTarget) = when (target) {
        is IconTarget.App -> with(target.app) {
            database.appInfoDao().getApp(itemType, targetId, packageName, userHandle)?.customIcon
        }

        is IconTarget.Folder -> database.folderDao().getFolder(target.id)?.customIcon
        IconTarget.AllFolders -> preferenceHelper.observe(Prefs.folderIcon).first()
    }

    private suspend fun image(target: IconTarget) =
        CustomIcon.parse(customIcon(target).orEmpty()) as CustomIcon.Image

    private suspend fun load(target: IconTarget): CustomIconImage {
        val icon = repository.loadImage(image(target), SIZE)
        assertNotNull(icon)
        return icon!!
    }

    /** JPEG and scaling change colours slightly. */
    private fun assertColor(expected: Int, actual: Int) {
        val difference = listOf<(Int) -> Int>(Color::alpha, Color::red, Color::green, Color::blue)
            .maxOf { channel -> kotlin.math.abs(channel(expected) - channel(actual)) }
        assertTrue("Expected #%08x but was #%08x".format(expected, actual), difference < 24)
    }

    private fun entity(app: AppPreferenceTarget) = AppInfoEntity(
        packageName = app.packageName,
        itemType = app.itemType,
        targetId = app.targetId,
        userHandle = app.userHandle,
        appName = app.packageName,
        alternateAppName = "",
        isFavourite = false,
        isHidden = false,
        orderIndex = 0,
        launchDelaySeconds = 0
    )

    private companion object {
        const val SIZE = 128

        /** An Exif segment with nothing but orientation 6. Android 8 cannot write one itself. */
        val rotatedBy90Exif = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0, 34) +
                "Exif\u0000\u0000MM\u0000*".toByteArray() +
                byteArrayOf(0, 0, 0, 8, 0, 1) +
                byteArrayOf(1, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0) +
                byteArrayOf(0, 0, 0, 0)
    }
}
