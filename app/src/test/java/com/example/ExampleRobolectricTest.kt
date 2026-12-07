package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesManager
import com.example.data.model.Categories
import com.example.data.model.Product
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Laku Kasir Pro", appName)
  }

  @Test
  fun `kasir mode defaults hide products dashboard and expenses`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = PreferencesManager(context)
    val profile = prefs.storeProfile.value
    assertFalse(profile.kasirShowProducts)
    assertFalse(profile.kasirShowDashboard)
    assertFalse(profile.kasirShowExpenses)
    assertTrue(profile.showSupplierSectionInProductForm)
  }

  @Test
  fun `custom category and unit persist and deduplicate preserving Lainnya last`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = PreferencesManager(context)

    val savedCat = prefs.addCustomCategory("  Kopi & Teh ")
    assertEquals("Kopi & Teh", savedCat)
    assertEquals("Kopi & Teh", prefs.addCustomCategory("kopi & teh"))

    val savedUnit = prefs.addCustomUnit(" porsi ")
    assertEquals("porsi", savedUnit)
    assertEquals("porsi", prefs.addCustomUnit("PORSI"))

    val mergedCategories = Categories.mergeWithCustomCategories(prefs.customCategories.value)
    assertTrue(mergedCategories.contains("Kopi & Teh"))
    assertEquals("Lainnya", mergedCategories.last())

    val mergedUnits = Categories.mergeWithCustomUnits(prefs.customUnits.value)
    assertTrue(mergedUnits.contains("porsi"))
    assertEquals("Lainnya", mergedUnits.last())
  }

  @Test
  fun `products sort by displayOrder ascending then id descending`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val dao = db.productDao()
      val id1 = dao.insert(Product(name = "Produk A", category = "Lainnya", displayOrder = 0))
      val id2 = dao.insert(Product(name = "Produk B", category = "Lainnya", displayOrder = 0))
      val id3 = dao.insert(Product(name = "Produk C", category = "Lainnya", displayOrder = 0))

      // Default displayOrder = 0 falls back to newest id first
      val initial = dao.getAllProductsOnce()
      assertEquals(listOf(id3, id2, id1), initial.map { it.id })

      // Reorder: move Produk A to position 0, Produk C to 1, Produk B to 2
      val p1 = initial.first { it.id == id1 }.copy(displayOrder = 0)
      val p3 = initial.first { it.id == id3 }.copy(displayOrder = 1)
      val p2 = initial.first { it.id == id2 }.copy(displayOrder = 2)
      dao.updateAll(listOf(p1, p3, p2))

      val reordered = dao.getAllProductsOnce()
      assertEquals(listOf("Produk A", "Produk C", "Produk B"), reordered.map { it.name })
    } finally {
      db.close()
    }
  }

  @Test
  fun `offline pending cloud delete queue and settings flag persist cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = PreferencesManager(context)

    prefs.setPendingSettingsSync(true)
    assertTrue(prefs.hasPendingSettingsSync())
    prefs.setPendingSettingsSync(false)
    assertFalse(prefs.hasPendingSettingsSync())

    prefs.addPendingDelete("product", "prod_123")
    prefs.addPendingDelete("product", "prod_123") // deduplicated
    prefs.addPendingDelete("tx", "tx_456")

    assertTrue(prefs.isPendingDelete("product", "prod_123"))
    assertTrue(prefs.isPendingDelete("tx", "tx_456"))
    assertEquals(2, prefs.getPendingDeletes().size)

    prefs.removePendingDelete("product", "prod_123")
    assertFalse(prefs.isPendingDelete("product", "prod_123"))
    assertTrue(prefs.isPendingDelete("tx", "tx_456"))
    assertEquals(listOf("tx" to "tx_456"), prefs.getPendingDeletes())

    prefs.removePendingDelete("tx", "tx_456")
    assertTrue(prefs.getPendingDeletes().isEmpty())
  }

  @Test
  fun `image crop box respects zoom and drag limits`() {
    // 1000x1000 square photo in a 600x300 (2:1) viewport -> baseScale = 0.6f, height = 600px -> maxY = 150f
    val (maxX, maxY) = com.example.util.ImageUtils.computeMaxOffsets(
      bitmapWidth = 1000,
      bitmapHeight = 1000,
      viewportWidth = 600f,
      viewportHeight = 300f,
      zoom = 1f
    )
    assertEquals(0f, maxX, 0.01f)
    assertEquals(150f, maxY, 0.01f)

    // Centered at zoom 1x -> full width 1000px, middle 500px height (top = 250)
    val centerCrop = com.example.util.ImageUtils.computeCropBox(
      bitmapWidth = 1000,
      bitmapHeight = 1000,
      viewportWidth = 600f,
      viewportHeight = 300f,
      zoom = 1f,
      offsetX = 0f,
      offsetY = 0f
    )
    assertEquals(0, centerCrop.left)
    assertEquals(250, centerCrop.top)
    assertEquals(1000, centerCrop.width)
    assertEquals(500, centerCrop.height)

    // Drag image down as far as allowed (+maxY -> top = 0), and check over-drag gets clamped
    val topCrop = com.example.util.ImageUtils.computeCropBox(
      bitmapWidth = 1000,
      bitmapHeight = 1000,
      viewportWidth = 600f,
      viewportHeight = 300f,
      zoom = 1f,
      offsetX = 50f,
      offsetY = 999f
    )
    assertEquals(0, topCrop.left)
    assertEquals(0, topCrop.top)
    assertEquals(1000, topCrop.width)
    assertEquals(500, topCrop.height)

    // Zoomed 2x -> maxX = 300f, maxY = 450f, cropW = 500, cropH = 250; dragging right/down (+maxX, +maxY) selects top-left
    val (zoomMaxX, zoomMaxY) = com.example.util.ImageUtils.computeMaxOffsets(1000, 1000, 600f, 300f, 2f)
    assertEquals(300f, zoomMaxX, 0.01f)
    assertEquals(450f, zoomMaxY, 0.01f)

    val zoomedTopLeft = com.example.util.ImageUtils.computeCropBox(1000, 1000, 600f, 300f, 2f, 300f, 450f)
    assertEquals(0, zoomedTopLeft.left)
    assertEquals(0, zoomedTopLeft.top)
    assertEquals(500, zoomedTopLeft.width)
    assertEquals(250, zoomedTopLeft.height)
  }
}
