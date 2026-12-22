package dev.dronesight.xr.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
import dev.dronesight.xr.survey.CoverageCalculator
import dev.dronesight.xr.survey.CoverageResult
import dev.dronesight.xr.survey.Sample
import dev.dronesight.xr.survey.SurveyCamera
import dev.dronesight.xr.survey.SurveyScene
import dev.dronesight.xr.survey.Vec3
import kotlin.math.atan2
import kotlin.math.sqrt

private val COLOR_BUILDING = Color4(0.70f, 0.72f, 0.76f, 1f)
private val COLOR_COVERED = Color4(0.16f, 0.72f, 0.38f, 1f)   // green
private val COLOR_UNCOVERED = Color4(0.86f, 0.24f, 0.24f, 1f) // red
private val COLOR_CAMERA = Color4(0.18f, 0.52f, 0.95f, 1f)    // blue marker
private val COLOR_FRUSTUM = Color4(0.30f, 0.62f, 0.95f, 1f)   // translucent blue

/** Small flat patch half-size (x/y). */
private const val PATCH_HALF = 0.07f

/**
 * Persistent handles to the entities that change when the rear viewpoint is
 * toggled. The scene is built once; the update lambda only mutates these.
 */
private class SceneHandles {
    // For each of the 36 samples: a green variant and a red variant at the same
    // spot. Exactly one is visible, chosen by current coverage.
    val greenPatches = ArrayList<ModelEntity>(SurveyScene.samples.size)
    val redPatches = ArrayList<ModelEntity>(SurveyScene.samples.size)
    // Rear-camera marker and frustum, shown only when the rear viewpoint is on.
    var rearMarker: ModelEntity? = null
    var rearFrustum: ModelEntity? = null
}

private fun ModelEntity.setVisible(visible: Boolean) {
    components[ModelComponent::class.java]?.isVisible = visible
}

@Composable
fun HomeStage() {
    // The only mutable state: whether the optional rear viewpoint is active.
    var rearEnabled by remember { mutableStateOf(false) }

    val coverageOff = remember { CoverageCalculator.evaluate(SurveyScene.samples, SurveyScene.defaultCameras) }
    val coverageOn = remember {
        CoverageCalculator.evaluate(SurveyScene.samples, SurveyScene.defaultCameras + SurveyScene.rearCamera)
    }
    val coverage = if (rearEnabled) coverageOn else coverageOff

    val handles = remember { SceneHandles() }

    SpatialView(
        initial = { content, attachments ->
            buildScene({ entity -> content.addEntity(entity) }, handles)
            applyState(handles, coverage, rearEnabled)

            val panel = attachments.entity(id = "panel")
            panel?.apply {
                // Below eye line and within easy reach; tilted up toward the viewer.
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(0.0f, 0.75f, -1.5f))
                    setEulerAngles(EulerAngles(22f, 0f, 0f))
                }
                content.addEntity(this)
            }
        },
        // Runs on every recomposition (toggle); recolors patches and shows/hides rear entities.
        update = { _, _ ->
            applyState(handles, coverage, rearEnabled)
        },
        attachments = {
            AttachmentPanel(id = "panel") {
                StatsPanel(
                    coverage = coverage,
                    rearEnabled = rearEnabled,
                    onToggleRear = { rearEnabled = !rearEnabled },
                )
            }
        },
    )
}

/** Shows the right patch color per sample and toggles the rear marker/frustum. */
private fun applyState(handles: SceneHandles, coverage: CoverageResult, rearEnabled: Boolean) {
    coverage.covered.forEachIndexed { i, isCovered ->
        handles.greenPatches.getOrNull(i)?.setVisible(isCovered)
        handles.redPatches.getOrNull(i)?.setVisible(!isCovered)
    }
    handles.rearMarker?.setVisible(rearEnabled)
    handles.rearFrustum?.setVisible(rearEnabled)
}

/**
 * Builds every entity exactly once. The root is rotated and pushed back so the
 * user sees an oblique corner: the rear facade plus one adjacent (covered)
 * facade, with all cameras and frusta out in front, never surrounding the user.
 * With the 150-deg yaw, the rear and left facades face the viewer.
 */
private fun buildScene(addEntity: (Entity) -> Unit, handles: SceneHandles) {
    val root = Entity()
    root.components[TransformComponent::class.java]?.apply {
        // Push the scene well forward so no frustum reaches the viewer.
        setPosition(Vector3(0f, 1.25f, -3.2f))
        // Yaw ~150 deg: the rear facade and the left facade both face the user.
        setEulerAngles(EulerAngles(-12f, 150f, 0f))
        setScaleVector(Vector3(0.85f, 0.85f, 0.85f))
    }
    addEntity(root)

    // 1. The building (a single procedural cuboid).
    val buildingMesh = SceneMeshes.meshOf(
        SceneMeshes.boxModel(SurveyScene.HALF_WIDTH, SurveyScene.HALF_HEIGHT, SurveyScene.HALF_DEPTH),
        center = Vec3(0f, 0f, 0f),
        half = Vec3(SurveyScene.HALF_WIDTH, SurveyScene.HALF_HEIGHT, SurveyScene.HALF_DEPTH),
        name = "building",
    )
    root.addChild(ModelEntity(buildingMesh, SceneMeshes.unlit(COLOR_BUILDING)))

    // Shared meshes and materials reused across all patches.
    val patchMesh = SceneMeshes.meshOf(
        SceneMeshes.boxModel(PATCH_HALF, PATCH_HALF, 0.01f),
        center = Vec3(0f, 0f, 0f),
        half = Vec3(PATCH_HALF, PATCH_HALF, 0.01f),
        name = "patch",
    )
    val greenMat = SceneMeshes.unlit(COLOR_COVERED)
    val redMat = SceneMeshes.unlit(COLOR_UNCOVERED)

    // 2. Two coincident patches (green + red) per sample; visibility selects one.
    SurveyScene.samples.forEach { sample ->
        val pos = Vector3(
            sample.position.x + sample.outwardNormal.x * 0.02f,
            sample.position.y + sample.outwardNormal.y * 0.02f,
            sample.position.z + sample.outwardNormal.z * 0.02f,
        )
        val euler = facadeEuler(sample.outwardNormal)

        val green = ModelEntity(patchMesh, greenMat)
        green.components[TransformComponent::class.java]?.apply { setPosition(pos); setEulerAngles(euler) }
        root.addChild(green)
        handles.greenPatches.add(green)

        val red = ModelEntity(patchMesh, redMat)
        red.components[TransformComponent::class.java]?.apply { setPosition(pos); setEulerAngles(euler) }
        root.addChild(red)
        handles.redPatches.add(red)
    }

    // 3. Camera markers and frusta for the default set plus the rear viewpoint.
    //    Rear entities are recorded so update() can show/hide them.
    (SurveyScene.defaultCameras + SurveyScene.rearCamera).forEach { cam ->
        val isRear = cam.id == SurveyScene.rearCamera.id

        val markerMesh = SceneMeshes.meshOf(
            SceneMeshes.boxModel(0.06f, 0.06f, 0.06f),
            center = Vec3(0f, 0f, 0f),
            half = Vec3(0.06f, 0.06f, 0.06f),
            name = "cam_${cam.id}",
        )
        val marker = ModelEntity(markerMesh, SceneMeshes.unlit(COLOR_CAMERA))
        marker.components[TransformComponent::class.java]?.setPosition(SceneMeshes.vec(cam.position))
        root.addChild(marker)

        val frustumLen = cam.range * 0.6f
        val cap = frustumLen * Math.tan(Math.toRadians(cam.halfAngleDeg.toDouble())).toFloat()
        val frustumMesh = SceneMeshes.meshOf(
            SceneMeshes.frustumModel(frustumLen, cap, cap),
            center = Vec3(0f, 0f, frustumLen * 0.5f),
            half = Vec3(cap, cap, frustumLen * 0.5f),
            name = "frustum_${cam.id}",
        )
        val frustum = ModelEntity(frustumMesh, SceneMeshes.unlit(COLOR_FRUSTUM, opacity = 0.22f))
        frustum.components[TransformComponent::class.java]?.apply {
            setPosition(SceneMeshes.vec(cam.position))
            setEulerAngles(forwardEuler(cam.forward))
        }
        root.addChild(frustum)

        if (isRear) {
            handles.rearMarker = marker
            handles.rearFrustum = frustum
        }
    }
}

/** Rotation that aims a +Z-forward mesh along [forward]. */
private fun forwardEuler(forward: Vec3): EulerAngles {
    val len = sqrt(forward.x * forward.x + forward.y * forward.y + forward.z * forward.z)
    val fx = forward.x / len
    val fy = forward.y / len
    val fz = forward.z / len
    val yaw = Math.toDegrees(atan2(fx.toDouble(), fz.toDouble())).toFloat()
    val pitch = Math.toDegrees(atan2((-fy).toDouble(), sqrt((fx * fx + fz * fz).toDouble()))).toFloat()
    return EulerAngles(pitch, yaw, 0f)
}

/** Orients a flat patch (local +Z face) to point along the facade outward normal. */
private fun facadeEuler(normal: Vec3): EulerAngles = forwardEuler(normal)

@Composable
private fun StatsPanel(
    coverage: CoverageResult,
    rearEnabled: Boolean,
    onToggleRear: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(560.dp, 360.dp)
            .clip(RoundedCornerShape(20.dp))
            .backgroundMaterial(true, Material.Regular),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "DroneSight XR",
                color = PicoTheme.colorScheme.labelPrimary,
                style = PicoTheme.typography.titleLarge.copy(fontSize = 34.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                text = "Simulated survey coverage",
                color = PicoTheme.colorScheme.labelSecondary,
                style = PicoTheme.typography.bodyLarge.copy(fontSize = 20.sp),
            )
            Text(
                text = "Covered ${coverage.coveredCount} / ${coverage.totalCount}  (${coverage.percent}%)",
                color = PicoTheme.colorScheme.labelPrimary,
                style = PicoTheme.typography.titleMedium.copy(fontSize = 28.sp),
            )

            LegendRow(COLOR_COVERED, "Green = covered sample")
            LegendRow(COLOR_UNCOVERED, "Red = uncovered sample")

            Spacer(Modifier.height(4.dp))
            Button(onClick = onToggleRear) {
                Text(
                    text = if (rearEnabled) "Remove rear viewpoint" else "Add rear viewpoint",
                    style = PicoTheme.typography.bodyLarge.copy(fontSize = 22.sp),
                )
            }
        }
    }
}

@Composable
private fun LegendRow(swatch: Color4, label: String) {
    Text(
        text = label,
        color = Color(swatch.red, swatch.green, swatch.blue, swatch.alpha),
        style = PicoTheme.typography.bodyLarge.copy(fontSize = 20.sp),
    )
}
