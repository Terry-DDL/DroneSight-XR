package dev.dronesight.xr.survey

import kotlin.math.sqrt

/**
 * Pure-Kotlin, SDK-independent coverage model for DroneSight XR.
 *
 * This is a deterministic SIMULATED survey-coverage calculation, not a real
 * reconstruction, occlusion solve or flight plan. It decides, for a simple
 * convex cuboid building, which facade sample points would be "covered" by a
 * set of synthetic survey cameras.
 *
 * A sample point is covered by a camera when ALL of the following hold:
 *   1. Range:        distance(camera, sample) <= camera.range
 *   2. View cone:    the sample lies inside the camera's circular view cone,
 *                    i.e. the angle between the camera's forward direction and
 *                    the camera->sample direction is <= camera.halfAngleDeg.
 *   3. Front-facing: the facade's outward normal faces back toward the camera,
 *                    i.e. dot(facadeNormal, sampleToCamera) > 0. On a convex
 *                    cuboid this is a basic visibility proxy; it is NOT a full
 *                    occlusion test and makes no real-world accuracy claim.
 *
 * All units are abstract scene units.
 */

/** Minimal immutable 3D vector used only by the coverage math (no SDK types). */
data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    fun length(): Float = sqrt(dot(this))
    /** Returns a unit vector, or (0,0,0) for a zero-length input. */
    fun normalized(): Vec3 {
        val len = length()
        return if (len <= 1e-6f) Vec3(0f, 0f, 0f) else Vec3(x / len, y / len, z / len)
    }
}

/** Which facade of the building a sample belongs to. */
enum class Facade { FRONT, BACK, LEFT, RIGHT }

/** One facade sample point in world space together with its outward normal. */
data class Sample(val facade: Facade, val position: Vec3, val outwardNormal: Vec3)

/**
 * A synthetic survey camera.
 *
 * @param position world position of the camera.
 * @param forward  unit direction the camera looks along (normalized on use).
 * @param halfAngleDeg half-angle of the circular view cone, in degrees.
 * @param range maximum distance at which a sample can be covered.
 */
data class SurveyCamera(
    val id: String,
    val position: Vec3,
    val forward: Vec3,
    val halfAngleDeg: Float,
    val range: Float,
) {
    private val forwardUnit: Vec3 = forward.normalized()
    private val cosHalfAngle: Float =
        Math.cos(Math.toRadians(halfAngleDeg.toDouble())).toFloat()

    /** True if this camera covers [sample] under the range/cone/front-facing rules. */
    fun covers(sample: Sample): Boolean {
        val toSample = sample.position - position
        val distance = toSample.length()
        if (distance > range || distance <= 1e-6f) return false

        // View cone test: angle(forward, toSample) <= halfAngle.
        val dirToSample = toSample.normalized()
        if (forwardUnit.dot(dirToSample) < cosHalfAngle) return false

        // Front-facing test: facade normal must face back toward the camera.
        val sampleToCamera = (position - sample.position).normalized()
        return sample.outwardNormal.dot(sampleToCamera) > 0f
    }
}

/** Result of evaluating all samples against a set of active cameras. */
data class CoverageResult(
    val coveredCount: Int,
    val totalCount: Int,
    /** Per-sample covered flag, aligned with the input sample order. */
    val covered: List<Boolean>,
) {
    val percent: Int
        get() = if (totalCount == 0) 0 else Math.round(100f * coveredCount / totalCount)
}

object CoverageCalculator {
    /**
     * Evaluates every sample against every active camera. A sample counts as
     * covered when at least one active camera covers it.
     */
    fun evaluate(samples: List<Sample>, cameras: List<SurveyCamera>): CoverageResult {
        val flags = samples.map { sample -> cameras.any { it.covers(sample) } }
        return CoverageResult(
            coveredCount = flags.count { it },
            totalCount = samples.size,
            covered = flags,
        )
    }
}
