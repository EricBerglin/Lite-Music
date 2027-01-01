package com.bilipure.music.ui.components

import android.content.Context
import com.bilipure.music.core.recommendation.RecommendationProfile
import com.bilipure.music.core.recommendation.RecommendationProfilePresets
import com.bilipure.music.core.recommendation.RecommendationProfileStore
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.ui.theme.AppThemeId
import com.bilipure.music.ui.theme.paletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Comprehensive regression test suite for the Stitch-redesigned MikuMiku 「更多」 Side Drawer:
 * - Action Registry completeness (every legacy drawer feature preserved)
 * - Custom Quick Action add / remove / reorder / cap-at-8 / dedup / safe fallback on retired IDs
 * - Persistence across cold restarts via AppPreferences (without affecting other settings or RecommendationProfile)
 * - Explore More auto-deduplication with pinned Quick Actions
 * - Dark & Light adaptive drawer tokens + global theme synchronization
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MikuMoreDrawerTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("bilipure_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun allLegacyDrawerFeaturesArePreservedInRegistry() {
        val allIds = MikuDrawerActionRegistry.ALL_ACTIONS.map { it.stableId }.toSet()
        val requiredLegacyIds = listOf(
            MikuDrawerActionRegistry.ID_VERTICAL_VIDEO,
            MikuDrawerActionRegistry.ID_FOLLOWING_UP,
            MikuDrawerActionRegistry.ID_ANIME_HUB,
            MikuDrawerActionRegistry.ID_LIVE_SEARCH,
            MikuDrawerActionRegistry.ID_MUSIC_HOME,
            MikuDrawerActionRegistry.ID_POSTS_FEED,
            MikuDrawerActionRegistry.ID_AI_PLAYLIST_MATCH,
            MikuDrawerActionRegistry.ID_NOVEL_READER,
            MikuDrawerActionRegistry.ID_Z_LIBRARY,
            MikuDrawerActionRegistry.ID_CHANGHENG_FOCUS,
            MikuDrawerActionRegistry.ID_KOMI_STORE,
            MikuDrawerActionRegistry.ID_ZHIHU_PLUS,
            MikuDrawerActionRegistry.ID_LIFE_GUIDE,
            MikuDrawerActionRegistry.ID_PLAY_HISTORY,
            MikuDrawerActionRegistry.ID_BILI_FAVORITES,
        )
        requiredLegacyIds.forEach { id ->
            assertTrue("Missing legacy drawer action: $id", id in allIds)
        }
        // Zero duplicate stable IDs
        assertEquals(MikuDrawerActionRegistry.ALL_ACTIONS.size, allIds.size)
    }

    @Test
    fun defaultQuickActionsContainEightValidEntries() {
        val defaults = MikuDrawerActionRegistry.resolveQuickActions(null)
        assertEquals(8, defaults.size)
        assertEquals(MikuDrawerActionRegistry.DEFAULT_QUICK_IDS, defaults.map { it.stableId })
    }

    @Test
    fun editorAddRemoveReorderAndDuplicatePreventionWorkAccurately() {
        var ids = MikuDrawerActionRegistry.DEFAULT_QUICK_IDS

        // Already at max 8 -> adding 9th is ignored
        val attempted9th = MikuDrawerActionRegistry.addQuickId(ids, MikuDrawerActionRegistry.ID_CHANGHENG_FOCUS)
        assertEquals(8, attempted9th.size)
        assertFalse(MikuDrawerActionRegistry.ID_CHANGHENG_FOCUS in attempted9th)

        // Remove one, then add Changheng -> succeeds; adding duplicate is rejected
        ids = MikuDrawerActionRegistry.removeQuickId(ids, MikuDrawerActionRegistry.ID_LIVE_SEARCH)
        assertEquals(7, ids.size)
        ids = MikuDrawerActionRegistry.addQuickId(ids, MikuDrawerActionRegistry.ID_CHANGHENG_FOCUS)
        assertEquals(8, ids.size)
        assertEquals(MikuDrawerActionRegistry.ID_CHANGHENG_FOCUS, ids.last())

        val duplicateTry = MikuDrawerActionRegistry.addQuickId(ids, MikuDrawerActionRegistry.ID_CHANGHENG_FOCUS)
        assertEquals(ids, duplicateTry)

        // Reorder: move last item to index 0
        val moved = MikuDrawerActionRegistry.moveQuickId(ids, ids.lastIndex, 0)
        assertEquals(MikuDrawerActionRegistry.ID_CHANGHENG_FOCUS, moved.first())
        assertEquals(8, moved.size)
    }

    @Test
    fun retiredOrTemporarilyUnavailableActionIdsFallBackSafelyWithoutCrashing() {
        val savedWithLegacyRetired = listOf(
            "removed_future_feature_x",
            MikuDrawerActionRegistry.ID_VERTICAL_VIDEO,
            MikuDrawerActionRegistry.ID_VERTICAL_VIDEO, // duplicate
            MikuDrawerActionRegistry.ID_KOMI_STORE,
        )
        val resolved = MikuDrawerActionRegistry.resolveQuickActions(savedWithLegacyRetired)
        assertEquals(
            listOf(MikuDrawerActionRegistry.ID_VERTICAL_VIDEO, MikuDrawerActionRegistry.ID_KOMI_STORE),
            resolved.map { it.stableId },
        )
    }

    @Test
    fun exploreItemsSuppressEntriesPinnedToQuickGrid() {
        val exploreDefault = MikuDrawerActionRegistry.resolveExploreItems(MikuDrawerActionRegistry.DEFAULT_QUICK_IDS.toSet())
        assertTrue(exploreDefault.any { it.stableId == MikuDrawerActionRegistry.ID_KOMI_STORE })
        assertTrue(exploreDefault.any { it.stableId == MikuDrawerActionRegistry.ID_CHANGHENG_FOCUS })

        val pinnedWithKomi = setOf(MikuDrawerActionRegistry.ID_KOMI_STORE, MikuDrawerActionRegistry.ID_Z_LIBRARY)
        val exploreFiltered = MikuDrawerActionRegistry.resolveExploreItems(pinnedWithKomi)
        assertFalse(exploreFiltered.any { it.stableId == MikuDrawerActionRegistry.ID_KOMI_STORE })
        assertFalse(exploreFiltered.any { it.stableId == MikuDrawerActionRegistry.ID_Z_LIBRARY })
        assertTrue(exploreFiltered.any { it.stableId == MikuDrawerActionRegistry.ID_ZHIHU_PLUS })
    }

    @Test
    fun quickActionLayoutPersistsAcrossRestartsAndRestoreDefaultPreservesOtherSettings() {
        val prefs1 = AppPreferences(ctx)
        prefs1.setShowFollowedLiveCapsules(false)
        prefs1.setTheme(AppThemeId.MINT_TEAL_DARK)

        val customOrder = listOf(
            MikuDrawerActionRegistry.ID_CHANGHENG_FOCUS,
            MikuDrawerActionRegistry.ID_MUSIC_HOME,
            MikuDrawerActionRegistry.ID_Z_LIBRARY,
        )
        prefs1.setDrawerQuickActionIds(customOrder)

        // Simulate app restart with fresh AppPreferences instance
        val prefs2 = AppPreferences(ctx)
        assertEquals(customOrder, prefs2.drawerQuickActionIds.value)
        assertFalse(prefs2.showFollowedLiveCapsules.value)
        assertEquals(AppThemeId.MINT_TEAL_DARK, prefs2.themeId.value)

        // Restoring default Quick Actions MUST NOT overwrite other app settings or RecommendationProfile!
        RecommendationProfileStore.resetForTest()
        RecommendationProfileStore.ensureInitialized(ctx)
        val study = RecommendationProfilePresets.focusStudy()
        RecommendationProfileStore.saveProfile(ctx, study, activate = true)

        prefs2.resetDrawerQuickActionIds()
        assertNull(prefs2.drawerQuickActionIds.value)
        assertEquals(8, MikuDrawerActionRegistry.resolveQuickActions(prefs2.drawerQuickActionIds.value).size)
        assertFalse(prefs2.showFollowedLiveCapsules.value)
        assertEquals(AppThemeId.MINT_TEAL_DARK, prefs2.themeId.value)
        assertEquals(RecommendationProfile.PRESET_STUDY_ID, RecommendationProfileStore.activeProfile.value.id)
    }

    @Test
    fun darkAndLightDrawerTokensProvideHighContrastAndHonorCustomThemeAccent() {
        val dark = resolveDrawerTokens(paletteFor(AppThemeId.PURE_BLACK))
        val light = resolveDrawerTokens(paletteFor(AppThemeId.PURE_WHITE_CARD))
        val skyDark = resolveDrawerTokens(paletteFor(AppThemeId.SKY_BLUE_DARK))

        assertTrue(dark.isDark)
        assertFalse(light.isDark)
        assertNotEquals(dark.backdrop, light.backdrop)
        assertNotEquals(dark.textPrimary, dark.backdrop)
        assertNotEquals(light.textPrimary, light.backdrop)
        assertNotEquals(dark.accent, skyDark.accent)
    }
}
