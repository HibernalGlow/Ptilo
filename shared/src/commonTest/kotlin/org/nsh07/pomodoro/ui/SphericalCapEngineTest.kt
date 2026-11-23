package org.nsh07.pomodoro.ui

import org.nsh07.pomodoro.ui.spherical.DefaultSphericalNodeSpecs
import org.nsh07.pomodoro.ui.spherical.SPHERICAL_MAX_LAT_RAD
import org.nsh07.pomodoro.ui.spherical.SPHERICAL_MAX_LON_RAD
import org.nsh07.pomodoro.ui.spherical.SphericalCapPreset
import org.nsh07.pomodoro.ui.spherical.SphericalNodeId
import org.nsh07.pomodoro.ui.spherical.SphericalOrbitSlot
import org.nsh07.pomodoro.ui.spherical.defaultSphericalSlotAssignment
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
    fun heroDominatesAtRestWhileRimNodesCompressAndExpandWhenFocused() {
        val atRest = projectSphericalCapLayout(
            specs = DefaultSphericalNodeSpecs,
            coords = presetNodeCoords(SphericalCapPreset.ARTWORK_FIRST),
            viewLonRad = 0f,
            viewLatRad = 0f,
            viewportWidthDp = 440f,
            viewportHeightDp = 820f,
            isPhone = false,
            illustAspectRatio = 1536f / 2184f,
            hasMultiPage = false
        )
        val heroRest = atRest.first { it.spec.id == SphericalNodeId.ARTWORK }
        val leftRest = atRest.first { it.slot == SphericalOrbitSlot.LEFT }
        val rightRest = atRest.first { it.slot == SphericalOrbitSlot.RIGHT }
        val actionsRest = atRest.first { it.slot == SphericalOrbitSlot.ACTIONS_BAR }
        val botRightRest = atRest.first { it.slot == SphericalOrbitSlot.BOTTOM_RIGHT }

        // Hero gets huge area at rest (>78% of viewport width) and ACTIONS is an in-space node
        assertTrue(heroRest.widthDp >= 340f, "Hero should occupy vast majority of width at rest")
        assertTrue(heroRest.heightDp >= 480f, "Hero should occupy large vertical area at rest")
        assertEquals(SphericalNodeId.ACTIONS, actionsRest.spec.id)
        assertTrue(leftRest.widthDp <= 40f && rightRest.widthDp <= 40f, "Side edges compress tightly at rest")
        assertTrue(leftRest.deformation.rightBow < 0f && rightRest.deformation.leftBow < 0f)

        // Dragging right edge into focus expands Tags dramatically and shrinks Hero
        val focusedRight = projectSphericalCapLayout(
            specs = DefaultSphericalNodeSpecs,
            coords = presetNodeCoords(SphericalCapPreset.ARTWORK_FIRST),
            viewLonRad = SPHERICAL_MAX_LON_RAD * 0.9f,
            viewLatRad = 0f,
            viewportWidthDp = 440f,
            viewportHeightDp = 820f,
            isPhone = false,
            illustAspectRatio = 1536f / 2184f,
            hasMultiPage = false
        )
        val rightExpanded = focusedRight.first { it.slot == SphericalOrbitSlot.RIGHT }
        assertTrue(rightExpanded.widthDp > rightRest.widthDp * 4f, "Focused right edge must expand dramatically")

        // Dragging bottom into focus expands Comments dramatically
        val focusedBottom = projectSphericalCapLayout(
            specs = DefaultSphericalNodeSpecs,
            coords = presetNodeCoords(SphericalCapPreset.ARTWORK_FIRST),
            viewLonRad = 0f,
            viewLatRad = SPHERICAL_MAX_LAT_RAD * 0.9f,
            viewportWidthDp = 440f,
            viewportHeightDp = 820f,
            isPhone = false,
            illustAspectRatio = 1536f / 2184f,
            hasMultiPage = false
        )
        val botRightExpanded = focusedBottom.first { it.slot == SphericalOrbitSlot.BOTTOM_RIGHT }
        assertTrue(botRightExpanded.heightDp > botRightRest.heightDp * 1.8f, "Focused bottom must expand for full comments")
    }

    @Test
    fun customSlotSwapSupportsInSpaceActionsNode() {
        val customSlots = defaultSphericalSlotAssignment().toMutableMap().apply {
            put(SphericalOrbitSlot.RIGHT, SphericalNodeId.ACTIONS)
            put(SphericalOrbitSlot.ACTIONS_BAR, SphericalNodeId.TAGS)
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
        assertEquals(SphericalOrbitSlot.RIGHT, nodes.first { it.spec.id == SphericalNodeId.ACTIONS }.slot)
        assertEquals(SphericalOrbitSlot.ACTIONS_BAR, nodes.first { it.spec.id == SphericalNodeId.TAGS }.slot)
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
