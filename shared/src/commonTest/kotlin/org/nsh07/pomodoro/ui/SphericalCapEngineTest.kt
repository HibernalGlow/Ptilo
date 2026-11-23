package org.nsh07.pomodoro.ui

import org.nsh07.pomodoro.ui.spherical.DefaultSphericalNodeSpecs
import org.nsh07.pomodoro.ui.spherical.SPHERICAL_MAX_LAT_RAD
import org.nsh07.pomodoro.ui.spherical.SPHERICAL_MAX_LON_RAD
import org.nsh07.pomodoro.ui.spherical.SphericalCapPreset
import org.nsh07.pomodoro.ui.spherical.SphericalNodeId
import org.nsh07.pomodoro.ui.spherical.SphericalOrbitSlot
import org.nsh07.pomodoro.ui.spherical.defaultSphericalSlotAssignment
import org.nsh07.pomodoro.ui.spherical.presetNodeCoords
import org.nsh07.pomodoro.ui.spherical.projectDispersedActionDroplets
import org.nsh07.pomodoro.ui.spherical.projectSphericalCapLayout
import org.nsh07.pomodoro.ui.spherical.projectSphericalCornerWedges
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
    fun heroDominatesWithDispersedActionDropletsAndFourCornerArrows() {
        val atRest = projectSphericalCapLayout(
            specs = DefaultSphericalNodeSpecs,
            coords = presetNodeCoords(SphericalCapPreset.ARTWORK_FIRST),
            viewLonRad = 0f,
            viewLatRad = 0f,
            viewportWidthDp = 440f,
            viewportHeightDp = 820f,
            isPhone = false,
            illustAspectRatio = 1536f / 2184f,
            hasMultiPage = false,
            cornerArrowsEnabled = true
        )
        val heroRest = atRest.first { it.spec.id == SphericalNodeId.ARTWORK }
        val droplets = projectDispersedActionDroplets(atRest)
        val corners = projectSphericalCornerWedges(atRest, 440f, 820f, isPhone = false)

        assertTrue(heroRest.widthDp >= 320f && heroRest.heightDp >= 460f)
        assertEquals(4, droplets.size, "4 dispersed action droplets should fill left/right top corridors")
        assertEquals(4, corners.size, "4 corner arrows should carve the spherical cap silhouette")

        val focusedRight = projectSphericalCapLayout(
            specs = DefaultSphericalNodeSpecs,
            coords = presetNodeCoords(SphericalCapPreset.ARTWORK_FIRST),
            viewLonRad = SPHERICAL_MAX_LON_RAD * 0.9f,
            viewLatRad = 0f,
            viewportWidthDp = 440f,
            viewportHeightDp = 820f,
            isPhone = false,
            illustAspectRatio = 1536f / 2184f
        )
        val rightExpanded = focusedRight.first { it.slot == SphericalOrbitSlot.RIGHT }
        assertTrue(rightExpanded.widthDp > 160f)

        val focusedBottom = projectSphericalCapLayout(
            specs = DefaultSphericalNodeSpecs,
            coords = presetNodeCoords(SphericalCapPreset.ARTWORK_FIRST),
            viewLonRad = 0f,
            viewLatRad = SPHERICAL_MAX_LAT_RAD * 0.9f,
            viewportWidthDp = 440f,
            viewportHeightDp = 820f,
            isPhone = false,
            illustAspectRatio = 1536f / 2184f
        )
        val botRightExpanded = focusedBottom.first { it.slot == SphericalOrbitSlot.BOTTOM_RIGHT }
        assertTrue(botRightExpanded.heightDp > 200f)
    }

    @Test
    fun customSlotSwapRepositionsSurroundingNodesCleanly() {
        val customSlots = defaultSphericalSlotAssignment().toMutableMap().apply {
            put(SphericalOrbitSlot.RIGHT, SphericalNodeId.INFO)
            put(SphericalOrbitSlot.BOTTOM_LEFT, SphericalNodeId.TAGS)
        }
        val nodes = projectSphericalCapLayout(
            specs = DefaultSphericalNodeSpecs,
            coords = presetNodeCoords(SphericalCapPreset.ARTWORK_FIRST),
            viewLonRad = 0f,
            viewLatRad = 0f,
            viewportWidthDp = 440f,
            viewportHeightDp = 820f,
            isPhone = false,
            slotAssignment = customSlots
        )
        assertEquals(SphericalOrbitSlot.RIGHT, nodes.first { it.spec.id == SphericalNodeId.INFO }.slot)
        assertEquals(SphericalOrbitSlot.BOTTOM_LEFT, nodes.first { it.spec.id == SphericalNodeId.TAGS }.slot)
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
