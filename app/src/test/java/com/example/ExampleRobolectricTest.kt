package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PreferencesManager
import com.example.data.model.Categories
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
}
