package com.squeeze.core.scan

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SelfPictureTest {
    private fun pose(top: Double = 0.3, trunk: Double = 0.25, across: Double = 0.24, x: Double = 0.5) = FrontPoseGeometry(
        shoulderLeft = PosePoint(x + across / 2, top), shoulderRight = PosePoint(x - across / 2, top),
        hipLeft = PosePoint(x + across / 3, top + trunk), hipRight = PosePoint(x - across / 3, top + trunk),
        nose = PosePoint(x, top - 0.09),
        elbowLeft = PosePoint(x + across * 0.7, top + trunk * 0.6), elbowRight = PosePoint(x - across * 0.7, top + trunk * 0.6),
        wristLeft = PosePoint(x + across * 0.75, top + trunk * 1.1), wristRight = PosePoint(x - across * 0.75, top + trunk * 1.1),
        kneeLeft = PosePoint(x + across / 3, top + trunk * 2), kneeRight = PosePoint(x - across / 3, top + trunk * 2),
    )

    @Test
    fun nearAndFarPhotosStandTheSame() {
        val near = assertNotNull(SelfPicture.place(pose(), SelfPicture.Extent(.25f, .15f, .75f, 1f), 1080, 1440))
        val far = assertNotNull(SelfPicture.place(pose(top = .4, trunk = .125, across = .12, x = .4), SelfPicture.Extent(.28f, .325f, .52f, .8f), 1080, 1440))
        fun trunk(p: SelfPicture.Placement, share: Double) = share * 1440 * p.scale
        assertTrue(abs(trunk(near, .25) - trunk(far, .125)) < 1)
        assertEquals(58.0, .15 * 1440 * near.scale + near.dy, .5)
        assertEquals(58.0, .325 * 1440 * far.scale + far.dy, .5)
        assertEquals(360.0, .4 * 1080 * far.scale + far.dx, .5)
    }

    @Test
    fun aPhotoEndingAtTheHipsFadesOutBeforeItsEdge() {
        val p = assertNotNull(SelfPicture.place(pose(top = .45, trunk = .4, across = .4), SelfPicture.Extent(.2f, .2f, .8f, 1f), 1080, 1440))
        val end = (1440 * p.scale + p.dy) / SelfPicture.TALL
        assertTrue(p.fadeTo < end && p.fadeFrom < p.fadeTo)
    }

    @Test
    fun aBodySeenFromTheSideIsNotUsed() {
        assertNull(SelfPicture.place(pose(across = .02), SelfPicture.Extent(.4f, .1f, .6f, 1f), 1080, 1440))
    }

    @Test
    fun theOutlineFollowsThePhotosOwnEdge() {
        val w = 80
        val h = 60
        // The person is the bright part from column 40; the reader puts the edge 3 columns off.
        val luma = FloatArray(w * h) { if (it % w >= 40) 0.8f else 0.2f }
        val rough = FloatArray(w * h) { ((it % w - 37 + 4) / 8f).coerceIn(0f, 1f) }
        val fine = Matte.refine(luma, rough, w, h)
        val row = 30 * w
        assertTrue(fine[row + 42] - fine[row + 38] > 0.5f, "${fine[row + 38]} ${fine[row + 42]}")
        assertTrue(fine[row + 70] > 0.99f && fine[row + 8] < 0.01f)
    }

    @Test
    fun onlyThePersonStays() {
        val w = 50
        val a = FloatArray(w * 50) { k -> if (k % w in 5..25) 1f else if (k % w in 40..44 && k / w in 10..20) 1f else 0f }
        Matte.largest(a, w, 50)
        assertEquals(0f, a[15 * w + 42])
        assertEquals(1f, a[15 * w + 10])
    }

    @Test
    fun theWallsColourDoesNotShowAtTheEdge() {
        val w = 40
        val red = 0xFFFF0000.toInt()
        val pixels = IntArray(w * 20) { if (it % w < 20) red else 0xFF00FF00.toInt() }
        val alpha = FloatArray(w * 20) { val x = it % w; if (x < 19) 1f else if (x < 22) 0.5f else 0f }
        Matte.clean(pixels, alpha, w, 20)
        assertEquals(red, pixels[10 * w + 21])
        assertEquals(red, pixels[10 * w + 5])
    }

    @Test
    fun theMusclesAreWhereTheJointsSay() {
        val high = SelfZones.TALL
        val z = SelfZones.paint(pose(top = .27, trunk = .31, across = .4), female = false)
        fun at(half: Int, x: Double, y: Double, shift: Int) = (z[(y * high).toInt() * SelfZones.HALF * 2 + half * SelfZones.HALF + (x * SelfZones.HALF).toInt()] ushr shift) and 0xFF
        assertTrue(at(0, .29, .29, 16) > 200, "shoulder")
        assertTrue(at(0, .42, .33, 8) > 200, "chest")
        assertTrue(at(1, .5, .48, 16) > 200, "abs")
        assertTrue(at(1, .37, .8, 0) > 200, "legs")
        assertEquals(0, at(1, .02, .02, 16))
    }

    @Test
    fun theFaceIsRoundTheNose() {
        val f = assertNotNull(SelfPicture.face(pose()))
        assertTrue(f.left < .5f && f.right > .5f && f.top < .21f && f.bottom > .21f)
    }

    @Test
    fun specksAreNotThePerson() {
        val e = assertNotNull(SelfPicture.extent(BooleanArray(100 * 100) { val x = it % 100; val y = it / 100; (x in 30..59 && y in 20..89) || (x == 2 && y == 3) }, 100, 100))
        assertEquals(SelfPicture.Extent(.3f, .2f, .6f, .9f), e)
    }
}
