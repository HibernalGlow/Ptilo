package org.nsh07.pomodoro.ui

import org.nsh07.pomodoro.ui.spherical.DefaultSphericalNodeSpecs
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
    fun fourSideSurroundFillsTopLeftRightBottomWithConcaveHeroDeformation() {
        val nodes = projectSphericalCapLayout(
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
        val hero = nodes.first { it.spec.id == SphericalNodeId.ARTWORK }
        val top = nodes.first { it.slot == SphericalOrbitSlot.TOP }
        val left = nodes.first { it.slot == SphericalOrbitSlot.LEFT }
        val right = nodes.first { it.slot == SphericalOrbitSlot.RIGHT }
        val botLeft = nodes.first { it.slot == SphericalOrbitSlot.BOTTOM_LEFT }

        assertTrue(top.centerY < hero.centerY, "TOP slot must sit above hero")
        assertTrue(left.centerX < hero.centerX, "LEFT slot must sit left of hero")
        assertTrue(right.centerX > hero.centerX, "RIGHT slot must sit right of hero")
        assertTrue(botLeft.centerY > hero.centerY, "BOTTOM slot must sit below hero")

        // Edges facing hero bend concave (< 0), outer edges bend convex (> 0)
        assertTrue(left.deformation.rightBow < 0f && left.deformation.leftBow > 0f)
        assertTrue(right.deformation.leftBow < 0f && right.deformation.rightBow > 0f)
        assertTrue(top.deformation.bottomBow < 0f && top.deformation.topBow > 0f)
        assertTrue(botLeft.deformation.topBow < 0f && botLeft.deformation.bottomBow > 0f)

        // Zero pairwise overlap
        for (i in nodes.indices) {
            for (j in i + 1 until nodes.size) {
                val a = nodes[i]
                val b = nodes[j]
                val overlapX = (a.widthDp + b.widthDp) * 0.5f - abs(a.centerX - b.centerX)
                val overlapY = (a.heightDp + b.heightDp) * 0.5f - abs(a.centerY - b.centerY)
                assertTrue(overlapX <= 0.1f || overlapY <= 0.1f, "Nodes ${a.spec.id} and ${b.spec.id} must not overlap")
            }
        }
    }

    @Test
    fun customSlotSwapRepositionsModulesCleanly() {
        val customSlots = defaultSphericalSlotAssignment().toMutableMap().apply {
            put(SphericalOrbitSlot.TOP, SphericalNodeId.TAGS)
            put(SphericalOrbitSlot.RIGHT, SphericalNodeId.ARTIST)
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
        assertEquals(SphericalOrbitSlot.TOP, nodes.first { it.spec.id == SphericalNodeId.TAGS }.slot)
        assertEquals(SphericalOrbitSlot.RIGHT, nodes.first { it.spec.id == SphericalNodeId.ARTIST }.slot)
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
