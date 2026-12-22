package dev.dronesight.xr.survey

/**
 * Deterministic definition of the simulated inspection scene: a cuboid building
 * centered at the origin, a 3x3 sample grid on each of its four facades, and the
 * survey cameras. All values are fixed and modest so results are reproducible.
 *
 * Coordinate convention (right-handed, metres as abstract units):
 *   +x right, +y up, +z toward the viewer (so -z is "into" the scene / FRONT faces +z).
 */
object SurveyScene {

    // Building half-extents. Width (x) x Height (y) x Depth (z).
    const val HALF_WIDTH = 0.6f
    const val HALF_HEIGHT = 0.9f
    const val HALF_DEPTH = 0.6f

    /** Grid resolution per facade (GRID x GRID samples). */
    const val GRID = 3

    /** Camera cone half-angle and range shared by all survey cameras. */
    const val CAMERA_HALF_ANGLE_DEG = 35f
    const val CAMERA_RANGE = 3.0f

    /**
     * Builds the 3x3 sample grid for one facade.
     *
     * @param normal outward unit normal of the facade.
     * @param uAxis in-plane axis spanning the facade width (unit).
     * @param vAxis in-plane axis spanning the facade height (unit).
     * @param halfU half-size of the facade along uAxis.
     * @param halfV half-size of the facade along vAxis.
     */
    private fun facadeSamples(
        facade: Facade,
        normal: Vec3,
        uAxis: Vec3,
        vAxis: Vec3,
        halfU: Float,
        halfV: Float,
    ): List<Sample> {
        // Facade plane center sits one depth out from the building center along the normal.
        val centerOffset = when (facade) {
            Facade.FRONT, Facade.BACK -> HALF_DEPTH
            Facade.LEFT, Facade.RIGHT -> HALF_WIDTH
        }
        val center = Vec3(normal.x * centerOffset, normal.y * centerOffset, normal.z * centerOffset)

        val samples = ArrayList<Sample>(GRID * GRID)
        // Evenly spaced interior points: fractions 1/4, 2/4, 3/4 across the facade.
        for (vi in 0 until GRID) {
            for (ui in 0 until GRID) {
                val fu = (ui + 1f) / (GRID + 1f) // 0.25, 0.5, 0.75
                val fv = (vi + 1f) / (GRID + 1f)
                val offU = (fu * 2f - 1f) * halfU
                val offV = (fv * 2f - 1f) * halfV
                val pos = Vec3(
                    center.x + uAxis.x * offU + vAxis.x * offV,
                    center.y + uAxis.y * offU + vAxis.y * offV,
                    center.z + uAxis.z * offU + vAxis.z * offV,
                )
                samples.add(Sample(facade, pos, normal))
            }
        }
        return samples
    }

    /** All 4 facades x 9 samples = 36 sample points, in a fixed deterministic order. */
    val samples: List<Sample> by lazy {
        val up = Vec3(0f, 1f, 0f)
        val right = Vec3(1f, 0f, 0f)
        buildList {
            // FRONT faces +z, spans x (width) and y (height).
            addAll(facadeSamples(Facade.FRONT, Vec3(0f, 0f, 1f), right, up, HALF_WIDTH, HALF_HEIGHT))
            // BACK faces -z.
            addAll(facadeSamples(Facade.BACK, Vec3(0f, 0f, -1f), Vec3(-1f, 0f, 0f), up, HALF_WIDTH, HALF_HEIGHT))
            // LEFT faces -x, spans z (depth) and y (height).
            addAll(facadeSamples(Facade.LEFT, Vec3(-1f, 0f, 0f), Vec3(0f, 0f, -1f), up, HALF_DEPTH, HALF_HEIGHT))
            // RIGHT faces +x.
            addAll(facadeSamples(Facade.RIGHT, Vec3(1f, 0f, 0f), Vec3(0f, 0f, 1f), up, HALF_DEPTH, HALF_HEIGHT))
        }
    }

    /**
     * Default cameras: three positioned around the front/left/right of the
     * building. They deliberately leave the BACK facade uncovered so toggling
     * a rear viewpoint produces a visible increase in coverage.
     */
    val defaultCameras: List<SurveyCamera> = listOf(
        SurveyCamera("front", Vec3(0f, 0f, 2.2f), Vec3(0f, 0f, -1f), CAMERA_HALF_ANGLE_DEG, CAMERA_RANGE),
        SurveyCamera("left", Vec3(-2.2f, 0f, 0f), Vec3(1f, 0f, 0f), CAMERA_HALF_ANGLE_DEG, CAMERA_RANGE),
        SurveyCamera("right", Vec3(2.2f, 0f, 0f), Vec3(-1f, 0f, 0f), CAMERA_HALF_ANGLE_DEG, CAMERA_RANGE),
    )

    /** The optional rear viewpoint the user can add/remove; it covers the BACK facade. */
    val rearCamera: SurveyCamera =
        SurveyCamera("rear", Vec3(0f, 0f, -2.2f), Vec3(0f, 0f, 1f), CAMERA_HALF_ANGLE_DEG, CAMERA_RANGE)
}
