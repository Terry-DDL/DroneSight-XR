# DroneSight XR

A small PICO native spatial prototype: inspect a simulated structure before a drone
survey. You see a procedural 3D building surrounded by synthetic survey cameras and
their view frusta. Each facade is sampled on a 3×3 grid, and every sample point is
colored by whether an active camera would cover it. A spatial panel shows the
covered/total count and a legend, and a button adds or removes an extra rear viewpoint,
which visibly changes coverage.

**This is a visual inspection-planning sandbox only.** The data is labeled
*Simulated survey coverage*. It makes no claim of real flight safety, centimetre
accuracy, real reconstruction, live drone telemetry, or complete occlusion.

- **Package ID:** `dev.dronesight.xr`
- **Platform:** PICO native Spatial SDK 6.3.4 (Android / Kotlin)
- **Build:** Android API 35, Java 22, Gradle 8.13 wrapper, AGP 8.13.2

## What it actually does

1. **Real spatial geometry.** All meshes are built procedurally at runtime via the
   Spatial SDK `MeshResource` / `MeshModel` / `ModelEntity` APIs — no imported models:
   - one cuboid building,
   - 36 flat sample patches (4 facades × 3×3 grid), green when covered and red when not,
   - small cube markers at each survey camera position,
   - translucent pyramid frusta showing each camera's view cone.
2. **Deterministic coverage calculation.** `CoverageCalculator` decides, per sample,
   whether any active camera covers it. A camera covers a sample when all hold:
   - **Range:** distance(camera, sample) ≤ camera range,
   - **View cone:** the sample lies within the camera's circular cone half-angle,
   - **Front-facing:** the facade's outward normal faces back toward the camera
     (a basic convex-cuboid visibility proxy, not a full occlusion solve).
   Colors and counts come from this calculation, not from hardcoded states.
3. **Interactive toggle.** The default cameras (front, left, right) deliberately leave
   the rear facade uncovered. *Add rear viewpoint* adds a fourth camera and its frustum,
   which increases the covered count; *Remove rear viewpoint* restores the previous state.

## Coverage model assumptions

- Coordinates are abstract scene units; the building sits at the local origin.
- Building half-extents: width 0.6, height 0.9, depth 0.6.
- Grid: 3×3 interior points per facade at fractions ¼, ½, ¾ → 36 total samples.
- All cameras: cone half-angle 35°, range 3.0, placed 2.2 units out along each axis.
- Front-facing uses the outward facade normal only. On a convex cuboid this is a
  reasonable visibility proxy; it does not model self-occlusion or any real scene.

## Project layout

```
app/src/main/java/dev/dronesight/xr/
  survey/Coverage.kt        # pure-Kotlin vectors, camera, coverage calculator (no SDK deps)
  survey/SurveyScene.kt     # building, 36 sample points, default + rear cameras
  content/SceneMeshes.kt    # procedural box / frustum meshes + unlit materials (SDK)
  content/HomeStage.kt      # assembles the spatial scene and the stats/toggle panel
  Main.kt, platform/*       # template entry points (PICO stage template)
app/src/test/java/dev/dronesight/xr/
  CoverageTest.kt           # 5 JUnit tests for the coverage calculation
```

## Tests

`CoverageTest` holds 5 host-side JUnit tests (pure Kotlin, no device):

1. Front camera covers a front sample; a rear camera does not (back-facing).
2. Out-of-range and out-of-cone samples are uncovered.
3. No cameras → zero coverage, 36 total.
4. Default cameras leave the back facade uncovered.
5. Adding the rear viewpoint increases coverage monotonically; removing restores it.

## Build and run

Set up the environment, then from the project root:

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug --offline --no-daemon --max-workers=1
```

- Runs the unit tests and assembles the debug APK.
- Output: `app/build/outputs/apk/debug/app-debug.apk`.

### On device / emulator
Install and launch the distinct package (`dev.dronesight.xr`) with PICO CLI or ADB, then
look ahead to the building. Use the panel's **Add rear viewpoint** / **Remove rear
viewpoint** button to toggle the fourth camera and watch the rear patches change color
and the count update.

## Provenance and licensing

- Scaffolded from the official PICO Spatial SDK **`stage`** template
  (`pico-cli project create --template stage`, SDK 6.3.4). Template entry-point files
  (`Main.kt`, `platform/*`, Gradle config, resources) are reused as generated. The
  unused `box.usdz` sample asset from the template was removed.
- All coverage logic, scene definition, procedural meshes, the spatial UI panel, and the
  tests are original code, released under the MIT License (see `LICENSE`). MIT is
  permissive and compatible with reuse of the SDK template; SDK/template notices are
  preserved.
- PICO Spatial SDK artifacts are the property of their respective owners and are not
  redistributed in this repository.

## Runtime status

Verified on the PICO emulator (`emulator-5554`): the app installed and launched,
the spatial panel rendered with a readable, clickable **Add rear viewpoint** button,
and the published count started at **Covered 27 / 36 (75%)**. Clicking the button
turned the rear facade's patches from red to green, added the rear camera marker and
its frustum, and updated the count to **36 / 36 (100%)**; clicking again reverted the
patches to red, removed the rear marker and frustum, and restored **27 / 36 (75%)**.
A side view showed a camera marker with its frustum aimed at a covered facade. The
panel did not block the building.

## Scope and limitations

- No backend, networking, storage, CI, real DJI control, camera/passthrough, object
  detection, path planning, or photogrammetry. Not a competition submission.
