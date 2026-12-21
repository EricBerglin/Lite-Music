package com.bilipure.music.ui.screens.novel

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.bilipure.music.core.ebook.EbookItem
import com.bilipure.music.core.ebook.EbookRepository
import com.bilipure.music.core.novel.NovelBook
import com.bilipure.music.core.novel.NovelRepository
import com.bilipure.music.core.novel.NovelUpdateWorker
import com.bilipure.music.core.storage.AppPreferences
import com.bilipure.music.domain.model.Playlist
import com.bilipure.music.player.PlaybackUiState
import com.bilipure.music.ui.screens.ebook.EbookDetailScreen
import com.bilipure.music.ui.screens.ebook.EbookSearchScreen
import com.bilipure.music.ui.screens.ebook.EbookSourceManageScreen
import com.bilipure.music.ui.screens.ebook.PdfReaderScreen

private sealed class NovelNavDestination {
    data object Home : NovelNavDestination()
    data object Search : NovelNavDestination()
    data object EbookSearch : NovelNavDestination()
    data object EbookSourceManage : NovelNavDestination()
    data class Detail(val book: NovelBook, val fromSearch: Boolean = false) : NovelNavDestination()
    data class EbookDetail(val item: EbookItem, val fromSearch: Boolean = false) : NovelNavDestination()
    data class Reader(
        val book: NovelBook,
        val sourceId: String,
        val chapterIndex: Int,
        val charOffset: Int,
        val returnTo: NovelNavDestination,
    ) : NovelNavDestination()
    data class PdfReader(
        val book: NovelBook,
        val pageIndex: Int,
        val returnTo: NovelNavDestination,
    ) : NovelNavDestination()
}

/**
 * Self-contained full-screen navigation host for MikuMiku's unified Novel + Ebook Library module.
 * Automatically dispatches PDF books to [PdfReaderScreen] and EPUB/TXT/Online Novels to [NovelReaderScreen],
 * and imports incoming Android `ACTION_VIEW` / `ACTION_SEND` ebook URIs directly into the unified bookshelf.
 */
@Composable
fun NovelModuleHost(
    repository: NovelRepository,
    ebookRepository: EbookRepository,
    preferences: AppPreferences,
    playbackState: PlaybackUiState,
    userPlaylists: List<Playlist>,
    incomingFileUri: Uri? = null,
    onConsumeIncomingFileUri: () -> Unit = {},
    onToggleMusicPlayPause: () -> Unit,
    onMusicPrev: () -> Unit,
    onMusicNext: () -> Unit,
    onPauseMusicForTts: () -> Unit,
    onPlayCompanionPlaylist: (String) -> Unit,
    onOpenInAppBrowser: (url: String, title: String) -> Unit = { _, _ -> },
    onExitToMusicHome: () -> Unit,
) {
    val context = LocalContext.current
    var currentDest by remember { mutableStateOf<NovelNavDestination>(NovelNavDestination.Home) }
    var lastHomeChannel by remember { mutableIntStateOf(1) }

    fun openAnyBookReader(book: NovelBook, srcId: String, chOrPageIdx: Int, charOffset: Int, returnTo: NovelNavDestination) {
        currentDest = if (book.localFormat.equals("PDF", ignoreCase = true) || book.localFilePath.endsWith(".pdf", ignoreCase = true)) {
            NovelNavDestination.PdfReader(book = book, pageIndex = chOrPageIdx, returnTo = returnTo)
        } else {
            NovelNavDestination.Reader(
                book = book,
                sourceId = srcId,
                chapterIndex = chOrPageIdx,
                charOffset = charOffset,
                returnTo = returnTo,
            )
        }
    }

    LaunchedEffect(Unit) {
        repository.ensureInitialized()
        ebookRepository.ensureInitialized()
        NovelUpdateWorker.syncSchedule(context, preferences.novelReaderConfig.value)
    }

    // Automatically import & open external EPUB / PDF / TXT shared or opened with MikuMiku
    LaunchedEffect(incomingFileUri) {
        val uri = incomingFileUri ?: return@LaunchedEffect
        onConsumeIncomingFileUri()
        val summary = ebookRepository.importLocalUris(context, listOf(uri))
        val imported = summary.importedBooks.firstOrNull()
        if (imported != null) {
            Toast.makeText(context, "已导入《${imported.title}》到统一书架", Toast.LENGTH_SHORT).show()
            val entry = repository.getShelfEntry(imported.id)
            if (entry != null) {
                openAnyBookReader(entry.book, entry.activeSourceId, entry.currentChapterIndex, entry.charOffset, NovelNavDestination.Home)
            }
        } else if (summary.duplicateCount > 0) {
            Toast.makeText(context, "该电子书已在书架中", Toast.LENGTH_SHORT).show()
            lastHomeChannel = 0
            currentDest = NovelNavDestination.Home
        } else {
            val err = summary.unsupportedFiles.firstOrNull() ?: summary.errors.firstOrNull() ?: "暂不支持打开此文件"
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
        }
    }

    AnimatedContent(
        targetState = currentDest,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "novel_ebook_module_nav",
    ) { dest ->
        when (dest) {
            NovelNavDestination.Home -> NovelHomeScreen(
                repository = repository,
                ebookRepository = ebookRepository,
                preferences = preferences,
                initialChannel = lastHomeChannel,
                onChannelChanged = { lastHomeChannel = it },
                onOpenSearch = { currentDest = NovelNavDestination.Search },
                onOpenEbookSearch = { currentDest = NovelNavDestination.EbookSearch },
                onOpenEbookDetail = { item -> currentDest = NovelNavDestination.EbookDetail(item, fromSearch = false) },
                onOpenEbookSourceManager = { currentDest = NovelNavDestination.EbookSourceManage },
                onOpenInAppBrowser = onOpenInAppBrowser,
                onOpenDetail = { book -> currentDest = NovelNavDestination.Detail(book, fromSearch = false) },
                onOpenReader = { book, srcId, chIdx, offset ->
                    openAnyBookReader(book, srcId, chIdx, offset, NovelNavDestination.Home)
                },
                onBack = onExitToMusicHome,
            )

            NovelNavDestination.Search -> NovelSearchScreen(
                repository = repository,
                onOpenBook = { book -> currentDest = NovelNavDestination.Detail(book, fromSearch = true) },
                onBack = { currentDest = NovelNavDestination.Home },
            )

            NovelNavDestination.EbookSearch -> EbookSearchScreen(
                repository = ebookRepository,
                onOpenDetail = { item -> currentDest = NovelNavDestination.EbookDetail(item, fromSearch = true) },
                onBack = {
                    lastHomeChannel = 4
                    currentDest = NovelNavDestination.Home
                },
            )

            NovelNavDestination.EbookSourceManage -> EbookSourceManageScreen(
                repository = ebookRepository,
                onOpenInAppBrowser = onOpenInAppBrowser,
                onBack = {
                    lastHomeChannel = 4
                    currentDest = NovelNavDestination.Home
                },
            )

            is NovelNavDestination.Detail -> NovelDetailScreen(
                initialBook = dest.book,
                repository = repository,
                onStartReading = { book, srcId, chIdx, offset ->
                    openAnyBookReader(book, srcId, chIdx, offset, dest)
                },
                onBack = {
                    currentDest = if (dest.fromSearch) NovelNavDestination.Search else NovelNavDestination.Home
                },
            )

            is NovelNavDestination.EbookDetail -> EbookDetailScreen(
                initialItem = dest.item,
                repository = ebookRepository,
                onOpenInAppBrowser = onOpenInAppBrowser,
                onOpenReader = { book, srcId, chIdx, offset ->
                    openAnyBookReader(book, srcId, chIdx, offset, dest)
                },
                onBack = {
                    currentDest = if (dest.fromSearch) NovelNavDestination.EbookSearch else {
                        lastHomeChannel = 4
                        NovelNavDestination.Home
                    }
                },
            )

            is NovelNavDestination.Reader -> NovelReaderScreen(
                initialBook = dest.book,
                initialSourceId = dest.sourceId,
                initialChapterIndex = dest.chapterIndex,
                initialCharOffset = dest.charOffset,
                repository = repository,
                ebookRepository = ebookRepository,
                preferences = preferences,
                playbackState = playbackState,
                userPlaylists = userPlaylists,
                onToggleMusicPlayPause = onToggleMusicPlayPause,
                onMusicPrev = onMusicPrev,
                onMusicNext = onMusicNext,
                onPauseMusicForTts = onPauseMusicForTts,
                onPlayCompanionPlaylist = onPlayCompanionPlaylist,
                onBack = { currentDest = dest.returnTo },
            )

            is NovelNavDestination.PdfReader -> PdfReaderScreen(
                book = dest.book,
                initialPageIndex = dest.pageIndex,
                novelRepository = repository,
                playbackState = playbackState,
                onToggleMusicPlayPause = onToggleMusicPlayPause,
                onMusicPrev = onMusicPrev,
                onMusicNext = onMusicNext,
                onBack = { currentDest = dest.returnTo },
            )
        }
    }
}
