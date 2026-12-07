package com.example

import com.example.util.ImageUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class ImageUtilsTest {

    @Test
    fun `image crop box respects zoom and drag limits`() {
        val (maxX, maxY) = ImageUtils.computeMaxOffsets(
            bitmapWidth = 1000,
            bitmapHeight = 1000,
            viewportWidth = 600f,
            viewportHeight = 300f,
            zoom = 1f
        )
        assertEquals(0f, maxX, 0.01f)
        assertEquals(150f, maxY, 0.01f)

        val centerCrop = ImageUtils.computeCropBox(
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

        val topCrop = ImageUtils.computeCropBox(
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

        val (zoomMaxX, zoomMaxY) = ImageUtils.computeMaxOffsets(1000, 1000, 600f, 300f, 2f)
        assertEquals(300f, zoomMaxX, 0.01f)
        assertEquals(450f, zoomMaxY, 0.01f)

        val zoomedTopLeft = ImageUtils.computeCropBox(1000, 1000, 600f, 300f, 2f, 300f, 450f)
        assertEquals(0, zoomedTopLeft.left)
        assertEquals(0, zoomedTopLeft.top)
        assertEquals(500, zoomedTopLeft.width)
        assertEquals(250, zoomedTopLeft.height)
    }
}
