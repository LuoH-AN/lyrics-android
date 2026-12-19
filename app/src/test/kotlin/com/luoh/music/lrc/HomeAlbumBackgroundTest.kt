package com.luoh.music.lrc

import android.graphics.Bitmap
import android.graphics.Color
import com.luoh.music.lrc.ui.home.blendHomeAlbumArtwork
import com.luoh.music.lrc.ui.home.estimateAlbumLuminance
import com.luoh.music.lrc.ui.home.homeAlbumScrim
import com.luoh.music.lrc.ui.home.prepareHomeAlbumBackground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeAlbumBackgroundTest {
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun interruptedCoverBlendIsSmallAndPreservesTheVisibleColorsWithoutRecyclingInputs() {
        val red = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val blue = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val blended = blendHomeAlbumArtwork(red, blue, .4f)
        assertEquals(240, blended.width)
        assertEquals(240, blended.height)
        assertEquals(153, Color.red(blended.getPixel(120, 120)))
        assertEquals(102, Color.blue(blended.getPixel(120, 120)))
        assertFalse(red.isRecycled)
        assertFalse(blue.isRecycled)
        blended.recycle(); red.recycle(); blue.recycle()
    }

    @Test fun repeatedArtworkKeepsThePreparedBitmapEvenWhenMetadataUsesANewInstance() {
        val cover = Bitmap.createBitmap(512, 256, Bitmap.Config.ARGB_8888)
        cover.eraseColor(Color.CYAN)
        val background = requireNotNull(prepareHomeAlbumBackground(cover))
        val resent = requireNotNull(cover.copy(Bitmap.Config.ARGB_8888, false))
        assertNotSame(cover, resent)
        assertSame(background, prepareHomeAlbumBackground(resent, background))
        assertFalse(cover.isRecycled)
        assertFalse(resent.isRecycled)
        assertFalse(background.isRecycled)
        resent.recycle()
        background.recycle()
        cover.recycle()
    }

    @Test fun changedArtworkReplacesThePreparedBitmapWithoutClearingThePreviousOne() {
        val cover = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        cover.eraseColor(Color.RED)
        val previous = requireNotNull(prepareHomeAlbumBackground(cover))
        cover.eraseColor(Color.BLUE)
        val next = requireNotNull(prepareHomeAlbumBackground(cover, previous))
        assertNotSame(previous, next)
        assertEquals(Color.RED, previous.getPixel(80, 80))
        assertEquals(Color.BLUE, next.getPixel(80, 80))
        assertFalse(previous.isRecycled)
        next.recycle()
        previous.recycle()
        cover.recycle()
    }

    @Test fun coverEdgesAreBlurredWithoutChangingSharedArtwork() {
        val cover = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        for (y in 0 until 160) for (x in 0 until 160) {
            cover.setPixel(x, y, if (x < 80) Color.BLACK else Color.WHITE)
        }
        val blurred = requireNotNull(prepareHomeAlbumBackground(cover))
        assertTrue(Color.red(blurred.getPixel(79, 80)) > 0)
        assertTrue(Color.red(blurred.getPixel(80, 80)) < 255)
        assertEquals(Color.BLACK, cover.getPixel(79, 80))
        assertEquals(Color.WHITE, cover.getPixel(80, 80))
        assertFalse(cover.isRecycled)
        blurred.recycle()
        cover.recycle()
    }

    @Test fun missingRecycledAndNeutralArtworkKeepTheirExpectedFallbackAndColors() {
        assertNull(prepareHomeAlbumBackground(null))
        val cover = Bitmap.createBitmap(512, 256, Bitmap.Config.ARGB_8888)
        cover.eraseColor(Color.GRAY)
        val blurred = requireNotNull(prepareHomeAlbumBackground(cover))
        assertEquals(240, blurred.width)
        assertEquals(120, blurred.height)
        assertEquals(Color.GRAY, blurred.getPixel(120, 60))
        assertFalse(cover.isRecycled)
        blurred.recycle()
        cover.recycle()
        assertNull(prepareHomeAlbumBackground(cover))
    }

    @Test fun blurStrengthZeroPreservesSharpEdgeAndHigherStrengthBlursWider() {
        val cover = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        for (y in 0 until 160) for (x in 0 until 160) {
            cover.setPixel(x, y, if (x < 80) Color.BLACK else Color.WHITE)
        }
        val sharp = requireNotNull(prepareHomeAlbumBackground(cover, blurPercent = 0))
        val gentle = requireNotNull(prepareHomeAlbumBackground(cover, blurPercent = 25))
        val strong = requireNotNull(prepareHomeAlbumBackground(cover, blurPercent = 100))
        assertEquals(Color.BLACK, sharp.getPixel(79, 80))
        assertEquals(Color.WHITE, sharp.getPixel(80, 80))
        assertTrue(Color.red(strong.getPixel(72, 80)) > Color.red(gentle.getPixel(72, 80)))
        sharp.recycle(); gentle.recycle(); strong.recycle(); cover.recycle()
    }

    @Test fun adaptiveScrimProtectsBrightCoversAndPreservesCrispBlendResolution() {
        val dark = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(18, 18, 22)) }
        val bright = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(245, 245, 248)) }
        val darkScrim = homeAlbumScrim(estimateAlbumLuminance(dark), blurPercent = 50)
        val brightScrim = homeAlbumScrim(estimateAlbumLuminance(bright), blurPercent = 50)
        val crispDarkScrim = homeAlbumScrim(estimateAlbumLuminance(dark), blurPercent = 0)
        assertTrue(brightScrim.middle > darkScrim.middle + 0.18f)
        assertTrue(crispDarkScrim.middle < darkScrim.middle)
        val crispBlend = blendHomeAlbumArtwork(dark, bright, 0.5f, blurPercent = 0)
        assertEquals(512, crispBlend.width)
        assertEquals(512, crispBlend.height)
        crispBlend.recycle(); dark.recycle(); bright.recycle()
    }
}
