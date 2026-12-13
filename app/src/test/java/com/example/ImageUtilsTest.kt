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

    @Test
    fun `square product card ratio crops portrait and landscape cleanly`() {
        assertEquals(1.0f, ImageUtils.PRODUCT_CARD_ASPECT_RATIO, 0.001f)

        // Portrait 800x1200 photo in square 400x400 viewport -> full width 800, height 800
        val portraitCenter = ImageUtils.computeCropBox(
            bitmapWidth = 800,
            bitmapHeight = 1200,
            viewportWidth = 400f,
            viewportHeight = 400f,
            zoom = 1f,
            offsetX = 0f,
            offsetY = 0f
        )
        assertEquals(0, portraitCenter.left)
        assertEquals(200, portraitCenter.top)
        assertEquals(800, portraitCenter.width)
        assertEquals(800, portraitCenter.height)

        // Landscape 1200x800 photo dragged left (-maxX) -> right 800x800 square
        val (maxX, maxY) = ImageUtils.computeMaxOffsets(1200, 800, 400f, 400f, 1f)
        assertEquals(100f, maxX, 0.01f)
        assertEquals(0f, maxY, 0.01f)

        val landscapeRight = ImageUtils.computeCropBox(1200, 800, 400f, 400f, 1f, -maxX, 0f)
        assertEquals(400, landscapeRight.left)
        assertEquals(0, landscapeRight.top)
        assertEquals(800, landscapeRight.width)
        assertEquals(800, landscapeRight.height)
    }

    @Test
    fun `zoom out allows 3 steps down to 0_25x and places shrunk photo inside square`() {
        assertEquals(0.25f, ImageUtils.MIN_PHOTO_ZOOM, 0.001f)
        assertEquals(0.25f, ImageUtils.PHOTO_ZOOM_STEP, 0.001f)
        // 3 steps below 1.0f: 0.75f, 0.50f, 0.25f
        val afterThreeZoomOuts = 1.0f - ImageUtils.PHOTO_ZOOM_STEP * 3f
        assertEquals(ImageUtils.MIN_PHOTO_ZOOM, afterThreeZoomOuts, 0.001f)

        val (maxX, maxY) = ImageUtils.computeMaxOffsets(
            bitmapWidth = 1000,
            bitmapHeight = 1000,
            viewportWidth = 400f,
            viewportHeight = 400f,
            zoom = 0.25f
        )
        assertEquals(150f, maxX, 0.01f)
        assertEquals(150f, maxY, 0.01f)

        // Centered 25% placement in 1000x1000 output -> 250x250 centered at [375..625]
        val centered = ImageUtils.computeImagePlacement(
            bitmapWidth = 1000,
            bitmapHeight = 1000,
            viewportWidth = 400f,
            viewportHeight = 400f,
            zoom = 0.25f,
            offsetX = 0f,
            offsetY = 0f,
            outputWidth = 1000,
            outputHeight = 1000
        )
        assertEquals(375f, centered.left, 0.5f)
        assertEquals(375f, centered.top, 0.5f)
        assertEquals(625f, centered.right, 0.5f)
        assertEquals(625f, centered.bottom, 0.5f)

        // Dragged fully bottom-right -> [750..1000]
        val bottomRight = ImageUtils.computeImagePlacement(
            bitmapWidth = 1000,
            bitmapHeight = 1000,
            viewportWidth = 400f,
            viewportHeight = 400f,
            zoom = 0.25f,
            offsetX = 999f,
            offsetY = 999f,
            outputWidth = 1000,
            outputHeight = 1000
        )
        assertEquals(750f, bottomRight.left, 0.5f)
        assertEquals(750f, bottomRight.top, 0.5f)
        assertEquals(1000f, bottomRight.right, 0.5f)
        assertEquals(1000f, bottomRight.bottom, 0.5f)
    }

    @Test
    fun `cloud image digest and base64 extraction work consistently`() {
        val sampleDataUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/"
        assertEquals("/9j/4AAQSkZJRgABAQAAAQABAAD/", ImageUtils.extractBase64Payload(sampleDataUrl))
        assertEquals(null, ImageUtils.extractBase64Payload("res:img_cafe_kopi_susu"))
        assertEquals(null, ImageUtils.extractBase64Payload("data:image/jpeg;base64,"))

        val d1 = ImageUtils.cloudImageDigest(sampleDataUrl)
        val d2 = ImageUtils.cloudImageDigest(sampleDataUrl)
        val d3 = ImageUtils.cloudImageDigest(sampleDataUrl + "A")
        assertEquals(12, d1.length)
        assertEquals(d1, d2)
        assertEquals(true, d1 != d3)
    }
}
