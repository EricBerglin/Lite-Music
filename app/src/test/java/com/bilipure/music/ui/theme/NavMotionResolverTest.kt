package com.bilipure.music.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class NavMotionResolverTest {

    @Test
    fun `two-floor switch between 1F Music and 2F Video is symmetric`() {
        assertEquals(
            NavMotionKind.FLOOR_TO_VIDEO,
            NavMotionResolver.resolve(NavRouteRole.MUSIC_ROOT_HOME, NavRouteRole.VIDEO_FLOOR_HOME),
        )
        assertEquals(
            NavMotionKind.FLOOR_TO_VIDEO,
            NavMotionResolver.resolve(NavRouteRole.MUSIC_ROOT_MINE, NavRouteRole.VIDEO_FLOOR_HOME),
        )
        assertEquals(
            NavMotionKind.FLOOR_TO_MUSIC,
            NavMotionResolver.resolve(NavRouteRole.VIDEO_FLOOR_HOME, NavRouteRole.MUSIC_ROOT_HOME),
        )
        assertEquals(
            NavMotionKind.FLOOR_TO_MUSIC,
            NavMotionResolver.resolve(NavRouteRole.VIDEO_FLOOR_HOME, NavRouteRole.MUSIC_ROOT_MINE),
        )
    }

    @Test
    fun `root sibling tabs resolve directional horizontal motion`() {
        assertEquals(
            NavMotionKind.ROOT_TAB_NEXT,
            NavMotionResolver.resolve(NavRouteRole.MUSIC_ROOT_HOME, NavRouteRole.MUSIC_ROOT_MINE),
        )
        assertEquals(
            NavMotionKind.ROOT_TAB_PREV,
            NavMotionResolver.resolve(NavRouteRole.MUSIC_ROOT_MINE, NavRouteRole.MUSIC_ROOT_HOME),
        )
    }

    @Test
    fun `standard detail push and pop respect explicit back flag and root return`() {
        assertEquals(
            NavMotionKind.PUSH,
            NavMotionResolver.resolve(NavRouteRole.MUSIC_ROOT_HOME, NavRouteRole.STANDARD_DETAIL),
        )
        assertEquals(
            NavMotionKind.POP,
            NavMotionResolver.resolve(NavRouteRole.STANDARD_DETAIL, NavRouteRole.MUSIC_ROOT_HOME),
        )
        assertEquals(
            NavMotionKind.PUSH,
            NavMotionResolver.resolve(NavRouteRole.STANDARD_DETAIL, NavRouteRole.STANDARD_DETAIL, isBackNavigation = false),
        )
        assertEquals(
            NavMotionKind.POP,
            NavMotionResolver.resolve(NavRouteRole.STANDARD_DETAIL, NavRouteRole.STANDARD_DETAIL, isBackNavigation = true),
        )
    }

    @Test
    fun `modal tasks open and close symmetrically`() {
        assertEquals(
            NavMotionKind.MODAL_OPEN,
            NavMotionResolver.resolve(NavRouteRole.VIDEO_FLOOR_HOME, NavRouteRole.MODAL_TASK),
        )
        assertEquals(
            NavMotionKind.MODAL_CLOSE,
            NavMotionResolver.resolve(NavRouteRole.MODAL_TASK, NavRouteRole.VIDEO_FLOOR_HOME),
        )
        assertEquals(
            NavMotionKind.MODAL_CLOSE,
            NavMotionResolver.resolve(NavRouteRole.MODAL_TASK, NavRouteRole.STANDARD_DETAIL, isBackNavigation = true),
        )
    }

    @Test
    fun `immersive media and vertical-to-detail parallax resolve accurately`() {
        assertEquals(
            NavMotionKind.MEDIA_ENTER,
            NavMotionResolver.resolve(NavRouteRole.VIDEO_FLOOR_HOME, NavRouteRole.MEDIA_PLAYER),
        )
        assertEquals(
            NavMotionKind.MEDIA_EXIT,
            NavMotionResolver.resolve(NavRouteRole.MEDIA_PLAYER, NavRouteRole.VIDEO_FLOOR_HOME),
        )
        assertEquals(
            NavMotionKind.VERTICAL_TO_DETAIL,
            NavMotionResolver.resolve(NavRouteRole.VERTICAL_VIDEO_FEED, NavRouteRole.MEDIA_PLAYER),
        )
        assertEquals(
            NavMotionKind.DETAIL_TO_VERTICAL,
            NavMotionResolver.resolve(NavRouteRole.MEDIA_PLAYER, NavRouteRole.VERTICAL_VIDEO_FEED),
        )
    }

    @Test
    fun `same route key resolves to replace and all motion kinds build specs safely`() {
        assertEquals(
            NavMotionKind.REPLACE,
            NavMotionResolver.resolve(NavRouteRole.STANDARD_DETAIL, NavRouteRole.STANDARD_DETAIL, sameRouteKey = true),
        )
        NavMotionKind.entries.forEach { kind ->
            assertNotNull(BiliPureMotion.pageTransitionSpec(kind, reducedMotion = false))
            assertNotNull(BiliPureMotion.pageTransitionSpec(kind, reducedMotion = true))
        }
    }
}
