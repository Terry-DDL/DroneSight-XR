package dev.dronesight.xr

import dev.dronesight.xr.survey.CoverageCalculator
import dev.dronesight.xr.survey.Facade
import dev.dronesight.xr.survey.Sample
import dev.dronesight.xr.survey.SurveyCamera
import dev.dronesight.xr.survey.SurveyScene
import dev.dronesight.xr.survey.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Host-side unit tests for the deterministic simulated coverage calculation.
 * These exercise the pure Kotlin model only; no SDK or device is involved.
 */
class CoverageTest {

    /** A single FRONT sample on the +z facade, normal pointing at +z. */
    private val frontSample = Sample(Facade.FRONT, Vec3(0f, 0f, 0.6f), Vec3(0f, 0f, 1f))

    @Test
    fun frontCameraCoversFrontSample_backCameraDoesNot() {
        val frontCam = SurveyCamera("front", Vec3(0f, 0f, 2f), Vec3(0f, 0f, -1f), 35f, 3f)
        val backCam = SurveyCamera("back", Vec3(0f, 0f, -2f), Vec3(0f, 0f, 1f), 35f, 3f)

        assertTrue("front camera should see the front facade", frontCam.covers(frontSample))
        assertFalse("rear camera should not see the front facade (back-facing)", backCam.covers(frontSample))
    }

    @Test
    fun outOfRangeAndOutOfConeAreNotCovered() {
        // Same direction as a valid front camera, but too far away.
        val tooFar = SurveyCamera("far", Vec3(0f, 0f, 10f), Vec3(0f, 0f, -1f), 35f, 3f)
        assertFalse("sample beyond range must be uncovered", tooFar.covers(frontSample))

        // Close and front-facing, but aimed away so the sample sits outside the cone.
        val aimedAway = SurveyCamera("aside", Vec3(0f, 0f, 2f), Vec3(1f, 0f, 0f), 35f, 3f)
        assertFalse("sample outside the view cone must be uncovered", aimedAway.covers(frontSample))
    }

    @Test
    fun noCamerasMeansZeroCoverage() {
        val result = CoverageCalculator.evaluate(SurveyScene.samples, emptyList())
        assertEquals(36, result.totalCount)
        assertEquals(0, result.coveredCount)
        assertEquals(0, result.percent)
    }

    @Test
    fun defaultCamerasLeaveBackFacadeUncovered() {
        val result = CoverageCalculator.evaluate(SurveyScene.samples, SurveyScene.defaultCameras)

        // At least one sample must remain uncovered by default.
        assertTrue("default set must leave some samples uncovered", result.coveredCount < result.totalCount)

        // Specifically, no BACK sample should be covered by the default (front/left/right) cameras.
        val backCoveredCount = SurveyScene.samples
            .mapIndexed { i, s -> s to result.covered[i] }
            .count { (s, covered) -> s.facade == Facade.BACK && covered }
        assertEquals("back facade should be uncovered by default", 0, backCoveredCount)
    }

    @Test
    fun addingRearViewpointMonotonicallyIncreasesCoverage() {
        val before = CoverageCalculator.evaluate(SurveyScene.samples, SurveyScene.defaultCameras)
        val withRear = SurveyScene.defaultCameras + SurveyScene.rearCamera
        val after = CoverageCalculator.evaluate(SurveyScene.samples, withRear)

        // Coverage must strictly increase when the rear viewpoint is added...
        assertTrue("adding rear camera must increase coverage", after.coveredCount > before.coveredCount)
        // ...and never drop any previously covered sample (monotonic).
        before.covered.forEachIndexed { i, wasCovered ->
            if (wasCovered) {
                assertTrue("adding a camera must not uncover a covered sample", after.covered[i])
            }
        }

        // Removing it again restores the original count.
        val restored = CoverageCalculator.evaluate(SurveyScene.samples, SurveyScene.defaultCameras)
        assertEquals(before.coveredCount, restored.coveredCount)
    }
}
