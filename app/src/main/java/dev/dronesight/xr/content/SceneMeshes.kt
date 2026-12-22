package dev.dronesight.xr.content

import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import dev.dronesight.xr.survey.Vec3

/**
 * Helpers that turn plain scene geometry into real PICO Spatial mesh resources
 * and materials. All geometry is built procedurally here (no imported models).
 */
object SceneMeshes {

    fun vec(v: Vec3): Vector3 = Vector3(v.x, v.y, v.z)

    /** Flat, unlit, optionally translucent material of a single color. */
    fun unlit(color: Color4, opacity: Float = 1f): UnlitMaterial {
        val mode = if (opacity < 1f) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE
        return UnlitMaterial.create(mode).apply {
            setBaseColor(color)
            setOpacity(opacity)
            setCullingMode(MaterialCullingMode.NONE)
        }
    }

    /**
     * A thin axis-aligned box (two triangles per face) used both for the
     * building and for small flat sample patches. Half-extents in x/y/z.
     */
    fun boxModel(hx: Float, hy: Float, hz: Float): MeshModel {
        val p = listOf(
            Vector3(-hx, -hy, -hz), Vector3(hx, -hy, -hz), Vector3(hx, hy, -hz), Vector3(-hx, hy, -hz),
            Vector3(-hx, -hy, hz), Vector3(hx, -hy, hz), Vector3(hx, hy, hz), Vector3(-hx, hy, hz),
        )
        val idx = listOf(
            // -z, +z
            0, 2, 1, 0, 3, 2,
            4, 5, 6, 4, 6, 7,
            // -x, +x
            0, 7, 3, 0, 4, 7,
            1, 2, 6, 1, 6, 5,
            // -y, +y
            0, 1, 5, 0, 5, 4,
            3, 6, 2, 3, 7, 6,
        )
        val uv = p.map { Vector2(0f, 0f) }
        return MeshModel(positions = p, triangleIndices = idx, uv0 = uv)
    }

    /**
     * A view frustum drawn as thin translucent triangles: a pyramid from the
     * camera apex out to a rectangular far cap, oriented along +Z locally.
     * The entity's transform orients and positions it in the scene.
     *
     * @param range distance from apex to the far cap.
     * @param halfW half-width of the far cap.
     * @param halfH half-height of the far cap.
     */
    fun frustumModel(range: Float, halfW: Float, halfH: Float): MeshModel {
        val apex = Vector3(0f, 0f, 0f)
        val a = Vector3(-halfW, -halfH, range)
        val b = Vector3(halfW, -halfH, range)
        val c = Vector3(halfW, halfH, range)
        val d = Vector3(-halfW, halfH, range)
        val p = listOf(apex, a, b, c, d)
        val idx = listOf(
            // four side triangles from apex to each far edge
            0, 1, 2,
            0, 2, 3,
            0, 3, 4,
            0, 4, 1,
            // far cap
            1, 4, 3, 1, 3, 2,
        )
        val uv = p.map { Vector2(0f, 0f) }
        return MeshModel(positions = p, triangleIndices = idx, uv0 = uv)
    }

    fun meshOf(model: MeshModel, center: Vec3, half: Vec3, name: String): MeshResource {
        val bounds = BoundingBox(
            center = Vector3(center.x, center.y, center.z),
            halfExtent = Vector3(half.x, half.y, half.z),
        )
        return MeshResource.createWithMeshModel(model = model, bounds = bounds, name = name)
    }
}
