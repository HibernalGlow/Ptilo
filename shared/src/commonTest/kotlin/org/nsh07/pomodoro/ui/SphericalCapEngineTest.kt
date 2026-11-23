package org.nsh07.pomodoro.ui

import org.nsh07.pomodoro.ui.spherical.DefaultSphericalNodeSpecs
import org.nsh07.pomodoro.ui.spherical.SPHERICAL_MAX_LON_RAD
import org.nsh07.pomodoro.ui.spherical.SphericalCapPreset
import org.nsh07.pomodoro.ui.spherical.SphericalNodeId
import org.nsh07.pomodoro.ui.spherical.presetCamera
import org.nsh07.pomodoro.ui.spherical.presetNodeCoords
import org.nsh07.pomodoro.ui.spherical.projectSphericalCapLayout
import org.nsh07.pomodoro.ui.spherical.stepSphericalCameraInertia
import org.ptilo.core.domain.ArtworkDetailSettings
import org.ptilo.core.domain.DetailContentLayout
import org.ptilo.core.domain.DetailPresentationStyle
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SphericalCapEngineTest {

    @Test
    fun contentLayoutIsOrthogonalToContainerPresentationStyle() {
        val sideSpherical = ArtworkDetailSettings(
            detailPresentationStyle = DetailPresentationStyle.SIDE_PANEL,
            detailContentLayout = DetailContentLayout.SPHERICAL_CAP
        )
        assertEquals(PtiloDetailLayout.DOCKED_RIGHT, sideSpherical.resolveDetailLayout(isPhone = false))
        assertEquals(DetailContentLayout.SPHERICAL_CAP, sideSpherical.detailContentLayout)

        val centerClassic = ArtworkDetailSettings(
            detailPresentationStyle = DetailPresentationStyle.FLOATING_CENTER,
            detailContentLayout = DetailContentLayout.CLASSIC
        )
        assertEquals(PtiloDetailLayout.CENTER, centerClassic.resolveDetailLayout(isPhone = false))

        val domeSpherical = ArtworkDetailSettings(
            detailPresentationStyle = DetailPresentationStyle.DOME_SHEET,
            detailContentLayout = DetailContentLayout.SPHERICAL_CAP
        )
        assertEquals(PtiloDetailLayout.DOME, domeSpherical.resolveDetailLayout(isPhone = false))
    }

    @Test
    fun liquidPackingFillsViewportWithZeroOverlapAndLargeHero() {
        val narrow = projectSphericalCapLayout(
            specs = DefaultSphericalNodeSpecs,
            coords = presetNodeCoords(SphericalCapPreset.ARTWORK_FIRST),
            viewLonRad = 0f,
            viewLatRad = 0f,
            viewportWidthDp = 390f,
            viewportHeightDp = 780f,
            isPhone = true,
            illustAspectRatio = 1536f / 2184f,
            hasMultiPage = false
        )
        val hero = narrow.first { it.spec.id == SphericalNodeId.ARTWORK }
        assertTrue(hero.widthDp >= 360f, "Hero should span full usable width on portrait")
        assertTrue(hero.heightDp >= 380f, "Hero should occupy large vertical area")
        assertTrue(narrow.none { it.spec.id == SphericalNodeId.THUMBNAILS }, "Single-page work omits redundant page strip")

        // Verify zero pairwise overlap
        for (i in narrow.indices) {
            for (j in i + 1 until narrow.size) {
                val a = narrow[i]
                val b = narrow[j]
                val overlapX = (a.widthDp + b.widthDp) * 0.5f - abs(a.centerX - b.centerX)
                val overlapY = (a.heightDp + b.heightDp) * 0.5f - abs(a.centerY - b.centerY)
                assertTrue(overlapX <= 0.1f || overlapY <= 0.1f, "Nodes ${a.spec.id} and ${b.spec.id} must not overlap")
            }
        }
    }

    @Test
    fun wideViewportFillsFlanksAndPreservesHeroPriority() {
        val infoCam = presetCamera(SphericalCapPreset.INFO_EXPLORE)
        val wide = projectSphericalCapLayout(
            specs = DefaultSphericalNodeSpecs,
            coords = presetNodeCoords(SphericalCapPreset.INFO_EXPLORE),
            viewLonRad = infoCam.lonRad,
            viewLatRad = infoCam.latRad,
            viewportWidthDp = 1280f,
            viewportHeightDp = 800f,
            isPhone = false,
            illustAspectRatio = 0.78f,
            hasMultiPage = true
        )
        val hero = wide.first { it.spec.id == SphericalNodeId.ARTWORK }
        assertTrue(hero.widthDp >= 400f && hero.heightDp >= 600f)
        assertTrue(hero.scale >= 0.55f)
    }

    @Test
    fun sphericalInertiaDecaysAndPullsBackWithinCapBounds() {
        val stepped = stepSphericalCameraInertia(
            lonRad = SPHERICAL_MAX_LON_RAD + 0.35f,
            latRad = 0f,
            velLon = 0.08f,
            velLat = 0f,
            dtMs = 16.67f
        )
        assertTrue(stepped[0] < SPHERICAL_MAX_LON_RAD + 0.35f)
        assertTrue(abs(stepped[2]) < 0.08f)
    }
}
