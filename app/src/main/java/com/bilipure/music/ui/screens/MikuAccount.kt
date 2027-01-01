package com.bilipure.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bilipure.music.BiliPureApp
import com.bilipure.music.core.recommendation.RecommendationProfileStore
import com.bilipure.music.domain.model.Track
import com.bilipure.music.ui.theme.BiliPurePalette
import com.bilipure.music.ui.theme.LocalBiliPurePalette
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MikuAccount(track: Track?) {
    val activityCtx = LocalContext.current
    val ctx = activityCtx.applicationContext
    val palette = LocalBiliPurePalette.current
    val pickerScope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var entryCached by remember { mutableStateOf(MikuSession.peekCachedSnapshot()) }
    var entrySignedIn by remember { mutableStateOf(entryCached != null) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var pickedAvatarNonce by remember { mutableIntStateOf(0) }
    var pickedAvatarData by remember { mutableStateOf<String?>(null) }
    var pickedAvatarError by remember { mutableStateOf("") }
    var pickingAvatar by remember { mutableStateOf(false) }

    // Register launcher at SettingsScreen Activity level (NOT inside a nested Dialog)
    // and open interactive circular avatar cropper before encoding.
    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        pickedAvatarError = ""
        pendingCropUri = uri
    }

    LaunchedEffect(open) {
        val (active, cached) = withContext(Dispatchers.IO) {
            val isActive = MikuSession.active(ctx)
            val snap = if (isActive) MikuSession.cachedSnapshot(ctx) else null
            isActive to snap
        }
        entrySignedIn = active
        entryCached = cached
    }

    // Polished Settings entry row matching SettingsNavRow & Pure White Card aesthetic
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { open = true }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (entrySignedIn && entryCached != null) {
            MikuAvatarBadge(
                avatarPath = entryCached!!.avatarPath,
                size = 40.dp,
                cornerRadius = 12.dp,
                palette = palette,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accentSoft)
                    .border(
                        width = 0.7.dp,
                        color = palette.accent.copy(alpha = if (palette.isDark) 0.30f else 0.22f),
                        shape = RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (entrySignedIn) Icons.Rounded.CloudDone else Icons.Rounded.Person,
                    contentDescription = null,
                    tint = if (palette.isDark) palette.roseChipText else palette.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (entrySignedIn && entryCached != null) entryCached!!.nickname else "MikuMiku 账号",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.5.sp,
                ),
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = when {
                    entrySignedIn && entryCached != null ->
                        "MID ${entryCached!!.displayMid} · 云端心动歌单 ${entryCached!!.heartbeatTracks.size} 首"
                    entrySignedIn -> "已登录 · 云端同步已连接"
                    else -> "邮箱登录 · 同步头像资料与心动歌单"
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (entrySignedIn) "已登录" else "去登录",
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (entrySignedIn) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (entrySignedIn) palette.accent else palette.textMuted,
            maxLines = 1,
        )
        Spacer(Modifier.width(3.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = palette.textMuted.copy(alpha = 0.72f),
            modifier = Modifier.size(19.dp),
        )
    }

    if (!open) return

    MikuAccountModal(
        track = track,
        pickingAvatar = pickingAvatar,
        pickedAvatarNonce = pickedAvatarNonce,
        pickedAvatarData = pickedAvatarData,
        pickedAvatarError = pickedAvatarError,
        onLaunchAvatarPicker = {
            pickedAvatarError = ""
            avatarPicker.launch("image/*")
        },
        onDismiss = { open = false },
    )

    pendingCropUri?.let { cropUri ->
        MikuAvatarCropDialog(
            uri = cropUri,
            palette = palette,
            onCancel = { pendingCropUri = null },
            onCropped = { dataUri ->
                pickedAvatarData = dataUri
                pickedAvatarError = ""
                pickedAvatarNonce += 1
                pendingCropUri = null
            },
            onError = { err ->
                pickedAvatarError = err
                pickedAvatarNonce += 1
                pendingCropUri = null
            },
        )
    }
}

@Composable
internal fun MikuAccountModal(
    track: Track?,
    pickingAvatar: Boolean,
    pickedAvatarNonce: Int,
    pickedAvatarData: String?,
    pickedAvatarError: String,
    onLaunchAvatarPicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current.applicationContext
    val biliApp = ctx as? BiliPureApp
    val localHeartbeatTracks by (biliApp?.libraryRepository?.favorites?.collectAsState()
        ?: remember { mutableStateOf(emptyList<Track>()) })
    LaunchedEffect(Unit) {
        RecommendationProfileStore.ensureInitialized(ctx)
    }
    val algoProfiles by RecommendationProfileStore.profiles.collectAsState()
    val activeAlgoProfile by RecommendationProfileStore.activeProfile.collectAsState()
    val palette = LocalBiliPurePalette.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var mode by remember { mutableStateOf(MikuAuthMode.PASSWORD_LOGIN) }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var proof by remember { mutableStateOf("") }
    var cooldownSeconds by remember { mutableIntStateOf(MikuSession.sendCooldownSeconds()) }
    val initialCached = remember { MikuSession.peekCachedSnapshot() }
    var busy by remember { mutableStateOf(false) }
    var logged by remember { mutableStateOf(initialCached != null) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf(initialCached) }
    var video by remember { mutableStateOf("") }
    var showEditProfile by remember { mutableStateOf(false) }

    LaunchedEffect(cooldownSeconds) {
        if (cooldownSeconds > 0) {
            delay(1000L)
            cooldownSeconds -= 1
        }
    }

    fun showInfo(text: String) {
        message = text
        isError = false
    }

    fun showErr(text: String) {
        message = text
        isError = true
    }

    fun runTask(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = ""
        isError = false
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showErr(describeAccountFailure(e))
            } finally {
                try {
                    logged = withContext(Dispatchers.IO) { MikuSession.active(ctx) }
                    if (!logged) snapshot = null
                } finally {
                    busy = false
                }
            }
        }
    }

    suspend fun reload(f: Favorite? = null, delete: Boolean = false) {
        snapshot = withContext(Dispatchers.IO) { MikuSession.load(ctx, f, delete) }
    }

    suspend fun enterSignedIn() {
        logged = true
        try {
            reload()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showErr("认证已通过，但同步云端资料失败：${describeAccountFailure(e)}")
        }
    }

    fun switchMode(next: MikuAuthMode) {
        if (mode == next) return
        mode = next
        proof = if (next == MikuAuthMode.PASSWORD_LOGIN) ""
        else MikuSession.reusableVerification(email, register = next == MikuAuthMode.REGISTER)
        code = ""
        password = ""
        confirmPassword = ""
        showPassword = false
        showConfirmPassword = false
        message = ""
        isError = false
    }

    LaunchedEffect(Unit) {
        val (isActive, cached) = withContext(Dispatchers.IO) {
            val active = MikuSession.active(ctx)
            val snap = if (active) MikuSession.cachedSnapshot(ctx) else null
            active to snap
        }
        logged = isActive
        if (!isActive) {
            snapshot = null
        } else if (cached != null && cached.mid > 0L) {
            snapshot = cached
        } else {
            if (cached != null) snapshot = cached
            runTask { reload() }
        }
    }

    val emailValid = MikuAuthRules.emailError(email) == null

    fun submitIfValid(action: () -> Unit) {
        if (busy) return
        val problem = MikuAuthRules.formError(mode, email, proof.isNotEmpty(), code, password, confirmPassword)
        if (problem != null) showErr(problem) else action()
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = !busy,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bgCanvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (!logged) {
                MikuAuthScreen(
                    palette = palette,
                    mode = mode,
                    email = email,
                    emailValid = emailValid,
                    code = code,
                    password = password,
                    confirmPassword = confirmPassword,
                    showPassword = showPassword,
                    showConfirmPassword = showConfirmPassword,
                    proofReady = proof.isNotEmpty(),
                    cooldownSeconds = cooldownSeconds,
                    busy = busy,
                    message = message,
                    isError = isError,
                    onBack = { if (!busy) onDismiss() },
                    onSwitchMode = { switchMode(it) },
                    onEmailChange = {
                        val next = it.trim()
                        if (next != email) {
                            email = next
                            proof = if (mode == MikuAuthMode.PASSWORD_LOGIN) ""
                            else MikuSession.reusableVerification(next, register = mode == MikuAuthMode.REGISTER)
                            code = ""
                            if (isError) message = ""
                        }
                    },
                    onCodeChange = {
                        code = it.filter { ch -> ch in '0'..'9' }.take(6)
                        if (isError) message = ""
                    },
                    onPasswordChange = {
                        password = it
                        if (isError) message = ""
                    },
                    onConfirmPasswordChange = {
                        confirmPassword = it
                        if (isError) message = ""
                    },
                    onTogglePassword = { showPassword = !showPassword },
                    onToggleConfirmPassword = { showConfirmPassword = !showConfirmPassword },
                    onSendCode = { isRegister ->
                        val problem = MikuAuthRules.emailError(email)
                        val target = email
                        if (problem != null) showErr(problem) else runTask {
                            try {
                                proof = withContext(Dispatchers.IO) { MikuSession.send(target, register = isRegister) }
                                code = ""
                            } finally {
                                cooldownSeconds = MikuSession.sendCooldownSeconds()
                            }
                            showInfo(
                                if (mode == MikuAuthMode.FORGOT_PASSWORD) {
                                    "重置验证码已发送，请检查邮箱和垃圾邮件"
                                } else {
                                    "验证码已发送，请检查邮箱和垃圾邮件"
                                }
                            )
                        }
                    },
                    onSubmitPasswordLogin = {
                        val target = email
                        val currentPwd = password
                        submitIfValid {
                            runTask {
                                withContext(Dispatchers.IO) {
                                    MikuSession.loginWithPassword(ctx, target, currentPwd)
                                }
                                password = ""
                                enterSignedIn()
                            }
                        }
                    },
                    onSubmitCodeOrRegister = { isRegister ->
                        val target = email
                        val currentProof = proof
                        val currentCode = code
                        val nextPwd = if (isRegister) password else null
                        submitIfValid {
                            runTask {
                                try {
                                    withContext(Dispatchers.IO) {
                                        MikuSession.login(ctx, target, currentProof, currentCode, nextPwd)
                                    }
                                } finally {
                                    proof = MikuSession.reusableVerification(target, isRegister)
                                }
                                code = ""
                                password = ""
                                proof = ""
                                enterSignedIn()
                            }
                        }
                    },
                    onSubmitResetPassword = {
                        val target = email
                        val currentProof = proof
                        val currentCode = code
                        val nextPwd = password
                        submitIfValid {
                            runTask {
                                try {
                                    withContext(Dispatchers.IO) {
                                        MikuSession.resetPassword(ctx, target, currentProof, currentCode, nextPwd)
                                    }
                                } finally {
                                    proof = MikuSession.reusableVerification(target, register = false)
                                }
                                proof = ""
                                code = ""
                                password = ""
                                confirmPassword = ""
                                enterSignedIn()
                            }
                        }
                    },
                )
            } else {
                MikuSignedInScreen(
                    palette = palette,
                    track = track,
                    snapshot = snapshot,
                    localHeartbeatCount = localHeartbeatTracks.size,
                    activeAlgoName = activeAlgoProfile.name,
                    video = video,
                    busy = busy,
                    message = message,
                    isError = isError,
                    onBack = { if (!busy) onDismiss() },
                    onRefresh = {
                        runTask {
                            reload()
                            showInfo("已同步最新云端账号、心动歌单与收藏")
                        }
                    },
                    onLogout = {
                        runTask {
                            val ok = withContext(Dispatchers.IO) { MikuSession.logout(ctx) }
                            video = ""
                            email = ""
                            password = ""
                            confirmPassword = ""
                            code = ""
                            proof = ""
                            showInfo(
                                (if (ok) "已安全退出账号" else "仅本机退出，服务端未确认") +
                                    "，已签发凭证到期前仍可能有效"
                            )
                        }
                    },
                    onCopyId = { midText ->
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("MikuMiku MID", midText))
                        showInfo("已复制 MID：$midText")
                    },
                    onOpenEditProfile = {
                        if (!busy && snapshot != null) showEditProfile = true
                    },
                    onUploadAlgorithm = {
                        runTask {
                            val json = withContext(Dispatchers.IO) {
                                RecommendationProfileStore.exportCloudStateJson(ctx)
                            }
                            snapshot = withContext(Dispatchers.IO) {
                                MikuSession.syncRecommendationConfig(ctx, json)
                            }
                            showInfo("已将本机 ${algoProfiles.size} 套算法推荐与平台权重保存到云端")
                        }
                    },
                    onRestoreAlgorithm = {
                        val cfgJson = snapshot?.recommendationConfigJson.orEmpty()
                        if (cfgJson.isBlank()) {
                            showErr("云端尚未保存算法配置，可先上传本机算法数据")
                        } else {
                            runTask {
                                val count = withContext(Dispatchers.IO) {
                                    RecommendationProfileStore.importCloudStateJson(ctx, cfgJson)
                                }
                                showInfo("已从云端恢复 $count 套算法方案及平台权重到本机")
                            }
                        }
                    },
                    onUploadHeartbeat = {
                        val toUpload = localHeartbeatTracks.mapNotNull { it.toCloudTrack() }
                        runTask {
                            snapshot = withContext(Dispatchers.IO) {
                                MikuSession.syncHeartbeatPlaylist(ctx, toUpload)
                            }
                            showInfo("已将本机 ${toUpload.size} 首心动歌单保存到云端")
                        }
                    },
                    onRestoreHeartbeat = {
                        val cloudTracks = snapshot?.heartbeatTracks.orEmpty()
                        val repo = biliApp?.libraryRepository
                        if (repo == null) {
                            showErr("本地曲库未就绪，请稍后重试")
                        } else if (cloudTracks.isEmpty()) {
                            showErr("云端心动歌单当前为空，可先上传本机红心歌单")
                        } else {
                            runTask {
                                val converted = cloudTracks.mapNotNull { it.toLocalTrack() }
                                val added = repo.importFavorites(converted)
                                val skipped = (converted.size - added).coerceAtLeast(0)
                                showInfo(
                                    if (added > 0) {
                                        "已恢复 $added 首歌曲到本机红心歌单" +
                                            if (skipped > 0) "（跳过 $skipped 首已有）" else ""
                                    } else {
                                        "云端 ${converted.size} 首歌曲均已在本机红心歌单中"
                                    }
                                )
                            }
                        }
                    },
                    onSaveCurrentTrack = { bvid, cid ->
                        runTask {
                            reload(Favorite("music", "bilibili", "$bvid:$cid"))
                            showInfo("已收藏当前播放歌曲到云端")
                        }
                    },
                    onVideoChange = { video = it.trim() },
                    onAddVideo = {
                        focusManager.clearFocus()
                        val bvid = video
                        runTask {
                            reload(Favorite("video", "bilibili", bvid))
                            video = ""
                            showInfo("已将 $bvid 加入云收藏")
                        }
                    },
                    onRemoveFavorite = { fav ->
                        runTask {
                            reload(fav, delete = true)
                            showInfo("已从云收藏中移除")
                        }
                    },
                )
                val activeData = snapshot
                if (showEditProfile && activeData != null) {
                    MikuEditProfileDialog(
                        palette = palette,
                        snapshot = activeData,
                        busy = busy,
                        picking = pickingAvatar,
                        pickedAvatarNonce = pickedAvatarNonce,
                        pickedAvatarData = pickedAvatarData,
                        pickedAvatarError = pickedAvatarError,
                        onLaunchAvatarPicker = onLaunchAvatarPicker,
                        onDismiss = { if (!busy && !pickingAvatar) showEditProfile = false },
                        onSave = { nextNick, nextAvatar ->
                            runTask {
                                snapshot = withContext(Dispatchers.IO) {
                                    MikuSession.updateProfile(ctx, nextNick, nextAvatar)
                                }
                                showEditProfile = false
                                showInfo("已保存个人资料并同步至云端")
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MikuAuthScreen(
    palette: BiliPurePalette,
    mode: MikuAuthMode,
    email: String,
    emailValid: Boolean,
    code: String,
    password: String,
    confirmPassword: String,
    showPassword: Boolean,
    showConfirmPassword: Boolean,
    proofReady: Boolean,
    cooldownSeconds: Int,
    busy: Boolean,
    message: String,
    isError: Boolean,
    onBack: () -> Unit,
    onSwitchMode: (MikuAuthMode) -> Unit,
    onEmailChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onTogglePassword: () -> Unit,
    onToggleConfirmPassword: () -> Unit,
    onSendCode: (Boolean) -> Unit,
    onSubmitPasswordLogin: () -> Unit,
    onSubmitCodeOrRegister: (Boolean) -> Unit,
    onSubmitResetPassword: () -> Unit,
) {
    val cardShadow = if (palette.isDark) 0.dp else 12.dp
    val cardShape = RoundedCornerShape(28.dp)
    // Must be read inside the Dialog; the outer focus manager cannot dismiss this window's keyboard.
    val dialogFocus = LocalFocusManager.current
    val submit: () -> Unit = {
        if (!busy) {
            dialogFocus.clearFocus()
            when (mode) {
                MikuAuthMode.PASSWORD_LOGIN -> onSubmitPasswordLogin()
                MikuAuthMode.CODE_LOGIN -> onSubmitCodeOrRegister(false)
                MikuAuthMode.REGISTER -> onSubmitCodeOrRegister(true)
                MikuAuthMode.FORGOT_PASSWORD -> onSubmitResetPassword()
            }
        }
    }
    val sendCode: (Boolean) -> Unit = { isRegister ->
        if (!busy) {
            dialogFocus.clearFocus()
            onSendCode(isRegister)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top navigation bar: circular back button + floating Guest Mode pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MikuCircleActionButton(
                palette = palette,
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                enabled = !busy,
                onClick = onBack,
            )
            Surface(
                onClick = onBack,
                enabled = !busy,
                shape = CircleShape,
                color = palette.bgSurface,
                border = BorderStroke(1.dp, palette.glassBorder),
                shadowElevation = if (palette.isDark) 0.dp else 4.dp,
            ) {
                Text(
                    text = "游客模式",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }

        Spacer(Modifier.height(26.dp))

        // Centered brand emblem + heading
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.accentSoft)
                .border(
                    width = 1.dp,
                    color = palette.accent.copy(alpha = if (palette.isDark) 0.30f else 0.16f),
                    shape = RoundedCornerShape(20.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "MikuMiku 账号",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.4).sp,
            ),
            color = palette.textPrimary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "云端同步收藏，独立于第三方登录",
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
            color = palette.textSecondary,
        )

        Spacer(Modifier.height(24.dp))

        // Main Elevated Card (Stitch Pure White Card geometry)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = cardShadow,
                    shape = cardShape,
                    ambientColor = Color.Black.copy(alpha = 0.06f),
                    spotColor = Color.Black.copy(alpha = 0.07f),
                )
                .clip(cardShape)
                .background(palette.bgSurface)
                .border(1.dp, palette.glassBorder, cardShape)
                .padding(horizontal = 20.dp, vertical = 22.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (mode != MikuAuthMode.FORGOT_PASSWORD) {
                    MikuModeSegmentedBar(
                        palette = palette,
                        selected = mode,
                        enabled = !busy,
                        onSelect = onSwitchMode,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "找回并重置密码",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "通过已注册邮箱获取验证码来设置新密码",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            color = palette.textSecondary,
                        )
                    }
                }

                // Email input (shared across all 4 auth modes)
                MikuLabeledField(
                    palette = palette,
                    label = "邮箱地址",
                    value = email,
                    onValueChange = onEmailChange,
                    placeholder = "name@example.com",
                    leadingIcon = Icons.Rounded.MailOutline,
                    enabled = !busy,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                )

                // Mode-specific fields
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "mikuAuthFields",
                ) { activeMode ->
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        when (activeMode) {
                            MikuAuthMode.PASSWORD_LOGIN -> {
                                MikuLabeledField(
                                    palette = palette,
                                    label = "登录密码",
                                    value = password,
                                    onValueChange = onPasswordChange,
                                    placeholder = "请输入登录密码",
                                    leadingIcon = Icons.Rounded.Lock,
                                    enabled = !busy,
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done,
                                    isPassword = true,
                                    passwordVisible = showPassword,
                                    onTogglePassword = onTogglePassword,
                                    onImeAction = submit,
                                )
                            }
                            MikuAuthMode.CODE_LOGIN, MikuAuthMode.REGISTER -> {
                                val isRegister = activeMode == MikuAuthMode.REGISTER
                                MikuLabeledField(
                                    palette = palette,
                                    label = "邮箱验证码",
                                    value = code,
                                    onValueChange = onCodeChange,
                                    placeholder = "请输入 6 位验证码",
                                    leadingIcon = Icons.Rounded.Pin,
                                    enabled = !busy,
                                    keyboardType = KeyboardType.Number,
                                    imeAction = if (isRegister) ImeAction.Next else ImeAction.Done,
                                    onImeAction = submit,
                                    trailingAction = {
                                        MikuSendCodePill(
                                            palette = palette,
                                            enabled = !busy && cooldownSeconds == 0,
                                            highlighted = emailValid,
                                            cooldownSeconds = cooldownSeconds,
                                            onClick = { sendCode(isRegister) },
                                        )
                                    },
                                )
                                if (isRegister) {
                                    MikuLabeledField(
                                        palette = palette,
                                        label = "设置密码",
                                        value = password,
                                        onValueChange = onPasswordChange,
                                        placeholder = "至少 8 位字母与数字组合",
                                        leadingIcon = Icons.Rounded.Lock,
                                        enabled = !busy,
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done,
                                        isPassword = true,
                                        passwordVisible = showPassword,
                                        onTogglePassword = onTogglePassword,
                                        onImeAction = submit,
                                    )
                                }
                            }
                            MikuAuthMode.FORGOT_PASSWORD -> {
                                MikuLabeledField(
                                    palette = palette,
                                    label = "邮箱验证码",
                                    value = code,
                                    onValueChange = onCodeChange,
                                    placeholder = "请输入 6 位重置验证码",
                                    leadingIcon = Icons.Rounded.Pin,
                                    enabled = !busy,
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next,
                                    trailingAction = {
                                        MikuSendCodePill(
                                            palette = palette,
                                            enabled = !busy && cooldownSeconds == 0,
                                            highlighted = emailValid,
                                            cooldownSeconds = cooldownSeconds,
                                            onClick = { sendCode(false) },
                                        )
                                    },
                                )
                                MikuLabeledField(
                                    palette = palette,
                                    label = "设置新密码",
                                    value = password,
                                    onValueChange = onPasswordChange,
                                    placeholder = "至少 8 位字母与数字组合",
                                    leadingIcon = Icons.Rounded.Lock,
                                    enabled = !busy,
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Next,
                                    isPassword = true,
                                    passwordVisible = showPassword,
                                    onTogglePassword = onTogglePassword,
                                )
                                MikuLabeledField(
                                    palette = palette,
                                    label = "确认新密码",
                                    value = confirmPassword,
                                    onValueChange = onConfirmPasswordChange,
                                    placeholder = "再次输入新密码",
                                    leadingIcon = Icons.Rounded.Lock,
                                    enabled = !busy,
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done,
                                    isPassword = true,
                                    passwordVisible = showConfirmPassword,
                                    onTogglePassword = onToggleConfirmPassword,
                                    onImeAction = submit,
                                )
                                if (confirmPassword.isNotEmpty() && password != confirmPassword) {
                                    Text(
                                        text = "两次输入的新密码不一致",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = palette.danger,
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline status / error feedback directly above primary CTA so keyboard never hides it
                if (message.isNotEmpty()) {
                    MikuStatusBanner(
                        palette = palette,
                        message = message,
                        isError = isError,
                    )
                } else {
                    Text(
                        text = when (mode) {
                            MikuAuthMode.PASSWORD_LOGIN -> "请使用已注册的 MikuMiku 账号邮箱登录"
                            MikuAuthMode.CODE_LOGIN -> if (proofReady) "验证码已发送，请输入邮件中的 6 位验证码"
                            else "输入邮箱后点击右侧获取一次性登录验证码"
                            MikuAuthMode.REGISTER -> MikuAuthRules.PASSWORD_HINT
                            MikuAuthMode.FORGOT_PASSWORD -> MikuAuthRules.PASSWORD_HINT + "。验证成功后将自动登录"
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                        color = palette.textSecondary,
                    )
                }

                // Primary Full-Width Pill CTA. Stays tappable when incomplete so the missing input is explained.
                val ctaText = when (mode) {
                    MikuAuthMode.PASSWORD_LOGIN -> "立即登录"
                    MikuAuthMode.CODE_LOGIN -> "验证码登录"
                    MikuAuthMode.REGISTER -> "验证并注册"
                    MikuAuthMode.FORGOT_PASSWORD -> "重置并登录"
                }
                val formReady = MikuAuthRules.formError(mode, email, proofReady, code, password, confirmPassword) == null

                Button(
                    onClick = submit,
                    enabled = !busy,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (formReady) palette.accentFill else palette.accentFill.copy(alpha = 0.6f),
                        contentColor = palette.onAccentFill,
                        disabledContainerColor = palette.accentFill.copy(alpha = 0.36f),
                        disabledContentColor = palette.onAccentFill.copy(alpha = 0.85f),
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = if (palette.isDark || !formReady) 0.dp else 4.dp,
                        pressedElevation = 1.dp,
                        disabledElevation = 0.dp,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            color = palette.onAccentFill,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        text = if (busy) "处理中…" else ctaText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }

                // Centered secondary link below primary button
                val (secondaryLabel, secondaryTarget) = when (mode) {
                    MikuAuthMode.PASSWORD_LOGIN -> "忘记密码？通过邮箱找回" to MikuAuthMode.FORGOT_PASSWORD
                    MikuAuthMode.FORGOT_PASSWORD -> "想起密码了？返回密码登录" to MikuAuthMode.PASSWORD_LOGIN
                    MikuAuthMode.CODE_LOGIN -> "已设密码？切换密码登录" to MikuAuthMode.PASSWORD_LOGIN
                    MikuAuthMode.REGISTER -> "已有账号？去密码登录" to MikuAuthMode.PASSWORD_LOGIN
                }
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = secondaryLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = palette.textSecondary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = !busy) { onSwitchMode(secondaryTarget) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        Spacer(Modifier.weight(1f, fill = false))

        // Bottom Trust Pill (matching Stitch render)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.bgSurface,
            border = BorderStroke(1.dp, palette.glassBorder),
            shadowElevation = if (palette.isDark) 0.dp else 4.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Android Keystore 端侧加密保存 · 不自动上传本地收藏",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = palette.textSecondary,
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun MikuSignedInScreen(
    palette: BiliPurePalette,
    track: Track?,
    snapshot: Snapshot?,
    localHeartbeatCount: Int,
    activeAlgoName: String,
    video: String,
    busy: Boolean,
    message: String,
    isError: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    onCopyId: (String) -> Unit,
    onOpenEditProfile: () -> Unit,
    onUploadAlgorithm: () -> Unit,
    onRestoreAlgorithm: () -> Unit,
    onUploadHeartbeat: () -> Unit,
    onRestoreHeartbeat: () -> Unit,
    onSaveCurrentTrack: (String, Long) -> Unit,
    onVideoChange: (String) -> Unit,
    onAddVideo: () -> Unit,
    onRemoveFavorite: (Favorite) -> Unit,
) {
    val cardShadow = if (palette.isDark) 0.dp else 10.dp
    val cardShape = RoundedCornerShape(26.dp)
    val bvValid = video.matches(Regex("BV[a-zA-Z0-9]{10}"))
    var expandHeartbeatPreview by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Top Navigation Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MikuCircleActionButton(
                palette = palette,
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                enabled = !busy,
                onClick = onBack,
            )
            Text(
                text = "MikuMiku 账号",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.textPrimary,
            )
            MikuCircleActionButton(
                palette = palette,
                icon = Icons.Rounded.Refresh,
                contentDescription = "刷新",
                enabled = !busy,
                loading = busy,
                onClick = onRefresh,
            )
        }

        if (message.isNotEmpty()) {
            MikuStatusBanner(palette = palette, message = message, isError = isError)
        }

        val data = snapshot
        if (data == null) {
            // Loading / empty snapshot card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(cardShadow, cardShape, ambientColor = Color.Black.copy(alpha = 0.06f))
                    .clip(cardShape)
                    .background(palette.bgSurface)
                    .border(1.dp, palette.glassBorder, cardShape)
                    .padding(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            color = palette.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp),
                        )
                        Text(
                            text = "正在同步云端账号资料…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    } else {
                        Text(
                            text = "暂未获取到账号资料，点击右上角刷新重试",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                        Text(
                            text = "退出登录",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.danger,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onLogout)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }
            return@Column
        }

        // 1. Account Identity Card (matching Stitch Signed-In Screen + Avatar / Nickname / MID)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = cardShadow,
                    shape = cardShape,
                    ambientColor = Color.Black.copy(alpha = 0.05f),
                    spotColor = Color.Black.copy(alpha = 0.06f),
                )
                .clip(cardShape)
                .background(palette.bgSurface)
                .border(1.dp, palette.glassBorder, cardShape)
                .padding(horizontal = 18.dp, vertical = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clickable(enabled = !busy) { onOpenEditProfile() },
                ) {
                    MikuAvatarBadge(
                        avatarPath = data.avatarPath,
                        size = 56.dp,
                        cornerRadius = 28.dp,
                        palette = palette,
                    )
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(palette.accentFill)
                            .border(1.8.dp, palette.bgSurface, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = "编辑头像",
                            tint = palette.onAccentFill,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = data.nickname,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.accentSoft)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "云端同步已连接",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = palette.roseChipText,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.bgElevated)
                            .clickable { onCopyId(data.displayMid) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "MID · ${data.displayMid}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = palette.textSecondary,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "复制 MID",
                            tint = palette.textMuted,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = onOpenEditProfile,
                        enabled = !busy,
                        shape = CircleShape,
                        color = palette.accentSoft,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = palette.roseChipText,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "编辑资料",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = palette.roseChipText,
                            )
                        }
                    }
                    Surface(
                        onClick = onLogout,
                        enabled = !busy,
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, palette.divider),
                    ) {
                        Text(
                            text = "退出账号",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = palette.textSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // 2. Algorithm Recommendation Cloud Sync Card (算法推荐云同步)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = cardShadow,
                    shape = cardShape,
                    ambientColor = Color.Black.copy(alpha = 0.05f),
                    spotColor = Color.Black.copy(alpha = 0.06f),
                )
                .clip(cardShape)
                .background(palette.bgSurface)
                .border(1.dp, palette.glassBorder, cardShape)
                .padding(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (palette.isDark) Color(0xFF201A38) else Color(0xFFF0ECFE)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = Color(0xFF7C5CFC),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "算法推荐云同步",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.textPrimary,
                        )
                        Text(
                            text = if (data.hasCloudRecommendationConfig) {
                                "自动同步已开启 ·「$activeAlgoName」· 云端 ${data.cloudAlgorithmProfileCount} 套"
                            } else {
                                "自动同步已开启 · 修改算法后自动备份云端"
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onUploadAlgorithm,
                        enabled = !busy,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentFill,
                            contentColor = palette.onAccentFill,
                            disabledContainerColor = palette.accentFill.copy(alpha = 0.36f),
                            disabledContentColor = palette.onAccentFill.copy(alpha = 0.85f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("保存算法到云端", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Surface(
                        onClick = onRestoreAlgorithm,
                        enabled = !busy && data.hasCloudRecommendationConfig,
                        shape = CircleShape,
                        color = if (!busy && data.hasCloudRecommendationConfig) palette.accentSoft else palette.bgElevated,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = if (data.hasCloudRecommendationConfig) palette.roseChipText else palette.textMuted,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "恢复到本机",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (data.hasCloudRecommendationConfig) palette.roseChipText else palette.textMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // 3. Heartbeat Playlist Cloud Sync Card (云端心动歌单)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = cardShadow,
                    shape = cardShape,
                    ambientColor = Color.Black.copy(alpha = 0.05f),
                    spotColor = Color.Black.copy(alpha = 0.06f),
                )
                .clip(cardShape)
                .background(palette.bgSurface)
                .border(1.dp, palette.glassBorder, cardShape)
                .padding(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accentSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "云端心动歌单",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "自动同步已开启 · 本机 $localHeartbeatCount 首 · 云端 ${data.heartbeatTracks.size} 首",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            color = palette.textSecondary,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onUploadHeartbeat,
                        enabled = !busy,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentFill,
                            contentColor = palette.onAccentFill,
                            disabledContainerColor = palette.accentFill.copy(alpha = 0.36f),
                            disabledContentColor = palette.onAccentFill.copy(alpha = 0.85f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "保存到云端",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                    Surface(
                        onClick = onRestoreHeartbeat,
                        enabled = !busy && data.heartbeatTracks.isNotEmpty(),
                        shape = CircleShape,
                        color = if (!busy && data.heartbeatTracks.isNotEmpty()) {
                            palette.accentSoft
                        } else {
                            palette.bgElevated
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                tint = if (data.heartbeatTracks.isNotEmpty()) palette.roseChipText else palette.textMuted,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "恢复到本机",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = if (data.heartbeatTracks.isNotEmpty()) palette.roseChipText else palette.textMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (data.heartbeatTracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { expandHeartbeatPreview = !expandHeartbeatPreview }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (expandHeartbeatPreview) "收起云端心动歌单" else "查看云端已存曲目（${data.heartbeatTracks.size} 首）",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = palette.textSecondary,
                        )
                        Icon(
                            imageVector = if (expandHeartbeatPreview) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (expandHeartbeatPreview) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.bgElevated)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            data.heartbeatTracks.take(30).forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                        ),
                                        color = palette.textMuted,
                                        modifier = Modifier.width(22.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title.ifBlank { item.trackId },
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = listOfNotNull(
                                                item.artist.takeIf { it.isNotBlank() },
                                                item.trackId,
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            color = palette.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (data.heartbeatTracks.size > 30) {
                                Text(
                                    text = "还有 ${data.heartbeatTracks.size - 30} 首已存云端，点击「恢复到本机」即可全部还原",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = palette.textMuted,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
internal fun MikuCircleActionButton(
    palette: BiliPurePalette,
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = palette.bgSurface,
        border = BorderStroke(1.dp, palette.glassBorder),
        shadowElevation = if (palette.isDark) 0.dp else 4.dp,
        modifier = Modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (loading) {
                CircularProgressIndicator(
                    color = palette.accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

@Composable
private fun MikuModeSegmentedBar(
    palette: BiliPurePalette,
    selected: MikuAuthMode,
    enabled: Boolean,
    onSelect: (MikuAuthMode) -> Unit,
) {
    val tabs = listOf(
        MikuAuthMode.PASSWORD_LOGIN to "密码登录",
        MikuAuthMode.CODE_LOGIN to "验证码登录",
        MikuAuthMode.REGISTER to "新用户注册",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(palette.bgElevated)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        tabs.forEach { (tabMode, label) ->
            val isSelected = selected == tabMode
            val bg by animateColorAsState(
                targetValue = if (isSelected) palette.bgSurface else Color.Transparent,
                animationSpec = tween(180),
                label = "tabBg",
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) palette.textPrimary else palette.textSecondary,
                animationSpec = tween(180),
                label = "tabText",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .shadow(
                        elevation = if (isSelected && !palette.isDark) 3.dp else 0.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.08f),
                        spotColor = Color.Black.copy(alpha = 0.08f),
                    )
                    .clip(CircleShape)
                    .background(bg)
                    .clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(tabMode) },
                    )
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = textColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MikuLabeledField(
    palette: BiliPurePalette,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    enabled: Boolean,
    keyboardType: KeyboardType,
    imeAction: ImeAction,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePassword: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    onImeAction: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) palette.accent else Color.Transparent,
        animationSpec = tween(160),
        label = "fieldBorder",
    )
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = palette.textSecondary,
            modifier = Modifier.padding(start = 2.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(shape)
                .background(palette.bgElevated)
                .border(1.4.dp, borderColor, shape)
                .padding(start = 14.dp, end = if (trailingAction != null) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (focused) palette.accent else palette.textSecondary,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp),
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 14.5.sp,
                        color = palette.textPrimary,
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    visualTransformation = if (isPassword && !passwordVisible) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        imeAction = imeAction,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { onImeAction?.invoke() },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                )
            }
            if (isPassword && onTogglePassword != null) {
                IconButton(
                    onClick = onTogglePassword,
                    enabled = enabled,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = if (passwordVisible) {
                            Icons.Rounded.Visibility
                        } else {
                            Icons.Rounded.VisibilityOff
                        },
                        contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            } else if (trailingAction != null) {
                Spacer(Modifier.width(6.dp))
                trailingAction()
            }
        }
    }
}

@Composable
private fun MikuSendCodePill(
    palette: BiliPurePalette,
    enabled: Boolean,
    highlighted: Boolean,
    cooldownSeconds: Int,
    onClick: () -> Unit,
) {
    val active = enabled && highlighted
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (active) palette.accentSoft else palette.bgSurface.copy(alpha = 0.65f),
    ) {
        Text(
            text = if (cooldownSeconds > 0) "${cooldownSeconds}s" else "获取验证码",
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = if (active) palette.roseChipText else palette.textMuted,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
internal fun MikuInlinePillInput(
    palette: BiliPurePalette,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) palette.accent else Color.Transparent,
        animationSpec = tween(160),
        label = "bvBorder",
    )
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(CircleShape)
            .background(palette.bgElevated)
            .border(1.4.dp, borderColor, CircleShape)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.5.sp,
                color = palette.textPrimary,
            ),
            cursorBrush = SolidColor(palette.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
        )
    }
}

@Composable
internal fun MikuStatusBanner(
    palette: BiliPurePalette,
    message: String,
    isError: Boolean,
) {
    val accentColor = if (isError) palette.danger else palette.success
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(accentColor.copy(alpha = if (palette.isDark) 0.16f else 0.10f))
            .border(
                width = 0.8.dp,
                color = accentColor.copy(alpha = 0.30f),
                shape = RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircleOutline,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = accentColor,
            modifier = Modifier.weight(1f),
        )
    }
}

private data class AvatarPresetOption(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val bgLight: Color,
    val bgDark: Color,
    val tint: Color,
)

private val MIKU_AVATAR_PRESETS = listOf(
    AvatarPresetOption("preset:star", "星光", Icons.Rounded.AutoAwesome, Color(0xFFFCE8F0), Color(0xFF2D1420), Color(0xFFFF5C93)),
    AvatarPresetOption("preset:sakura", "樱花", Icons.Rounded.LocalFlorist, Color(0xFFFFEBF2), Color(0xFF331622), Color(0xFFFF4D88)),
    AvatarPresetOption("preset:miku", "耳机", Icons.Rounded.Headphones, Color(0xFFE6F8F5), Color(0xFF122C29), Color(0xFF1EB8A3)),
    AvatarPresetOption("preset:note", "音符", Icons.Rounded.MusicNote, Color(0xFFE8F5FE), Color(0xFF122638), Color(0xFF38A5EB)),
    AvatarPresetOption("preset:cloud", "云朵", Icons.Rounded.Cloud, Color(0xFFF1EDFF), Color(0xFF211A36), Color(0xFF7C5CFC)),
    AvatarPresetOption("preset:cat", "萌宠", Icons.Rounded.Pets, Color(0xFFFFF4E0), Color(0xFF302412), Color(0xFFF59E0B)),
)

@Composable
internal fun MikuAvatarBadge(
    avatarPath: String,
    size: Dp,
    cornerRadius: Dp,
    palette: BiliPurePalette,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val decodedBitmap = remember(avatarPath) {
        if (avatarPath.startsWith("data:image/")) {
            runCatching {
                val comma = avatarPath.indexOf(',')
                if (comma > 0) {
                    val bytes = Base64.decode(avatarPath.substring(comma + 1), Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                } else null
            }.getOrNull()
        } else null
    }
    if (decodedBitmap != null) {
        Image(
            bitmap = decodedBitmap,
            contentDescription = "用户头像",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(shape)
                .border(1.dp, palette.glassBorder, shape),
        )
        return
    }
    val preset = MIKU_AVATAR_PRESETS.firstOrNull { it.key == avatarPath }
    val bgColor = when {
        preset != null -> if (palette.isDark) preset.bgDark else preset.bgLight
        else -> palette.accentSoft
    }
    val iconTint = preset?.tint ?: palette.accent
    val iconVec = preset?.icon ?: Icons.Rounded.AutoAwesome
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(bgColor)
            .border(
                width = 0.8.dp,
                color = iconTint.copy(alpha = if (palette.isDark) 0.30f else 0.18f),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = iconVec,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(size * 0.48f),
        )
    }
}

private fun decodeBitmapCompat(ctx: Context, uri: Uri): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val decoded = runCatching {
            val source = ImageDecoder.createSource(ctx.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val minSide = minOf(w, h)
                if (minSide > 480) {
                    val scale = 480f / minSide.toFloat()
                    decoder.setTargetSize(
                        (w * scale).toInt().coerceAtLeast(160),
                        (h * scale).toInt().coerceAtLeast(160),
                    )
                }
            }
        }.getOrNull()
        if (decoded != null) return decoded
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        ?: throw IllegalStateException("无法读取所选图片")
    val srcW = bounds.outWidth
    val srcH = bounds.outHeight
    if (srcW <= 0 || srcH <= 0) throw IllegalStateException("图片格式不支持")

    var sample = 1
    while (srcW / (sample * 2) >= 320 && srcH / (sample * 2) >= 320) sample *= 2
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    return ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        ?: throw IllegalStateException("图片解码失败，请换一张常见格式图片")
}

internal fun encodeAvatarFromUri(ctx: Context, uri: Uri): String {
    val raw = decodeBitmapCompat(ctx, uri)
    val side = minOf(raw.width, raw.height).coerceAtLeast(1)
    val xOff = ((raw.width - side) / 2).coerceAtLeast(0)
    val yOff = ((raw.height - side) / 2).coerceAtLeast(0)
    val cropped = if (xOff == 0 && yOff == 0 && raw.width == side && raw.height == side) {
        raw
    } else {
        Bitmap.createBitmap(raw, xOff, yOff, side, side)
    }
    val scaled = if (cropped.width == 160 && cropped.height == 160) {
        cropped
    } else {
        Bitmap.createScaledBitmap(cropped, 160, 160, true)
    }

    var result = ""
    try {
        for (quality in listOf(82, 70, 56, 42)) {
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            if (b64.length <= 44000) {
                result = "data:image/jpeg;base64,$b64"
                break
            }
        }
    } finally {
        if (scaled !== cropped && scaled !== raw && !scaled.isRecycled) scaled.recycle()
        if (cropped !== raw && !cropped.isRecycled) cropped.recycle()
        if (!raw.isRecycled) raw.recycle()
    }
    if (result.isEmpty()) throw IllegalStateException("图片压缩后仍超出大小限制，请换一张图片")
    return result
}

@Composable
internal fun MikuEditProfileDialog(
    palette: BiliPurePalette,
    snapshot: Snapshot,
    busy: Boolean,
    picking: Boolean,
    pickedAvatarNonce: Int,
    pickedAvatarData: String?,
    pickedAvatarError: String,
    onLaunchAvatarPicker: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var draftNickname by remember(snapshot.nickname) { mutableStateOf(snapshot.nickname) }
    var draftAvatar by remember(snapshot.avatarPath) { mutableStateOf(snapshot.avatarPath) }
    var localError by remember { mutableStateOf("") }
    var initialNonce by remember { mutableIntStateOf(pickedAvatarNonce) }

    LaunchedEffect(pickedAvatarNonce) {
        if (pickedAvatarNonce != initialNonce) {
            initialNonce = pickedAvatarNonce
            if (pickedAvatarError.isNotEmpty()) {
                localError = pickedAvatarError
            } else if (!pickedAvatarData.isNullOrEmpty()) {
                draftAvatar = pickedAvatarData
                localError = ""
            }
        }
    }

    val cleanNick = draftNickname.trim()
    val nickValid = cleanNick.length in 1..24

    Dialog(
        onDismissRequest = { if (!busy && !picking) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val shape = RoundedCornerShape(28.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .shadow(
                    elevation = if (palette.isDark) 0.dp else 16.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.10f),
                )
                .clip(shape)
                .background(palette.bgSurface)
                .border(1.dp, palette.glassBorder, shape)
                .padding(horizontal = 20.dp, vertical = 22.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "编辑个人资料",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = palette.textPrimary,
                )

                // Avatar preview + gallery picker button
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clickable(enabled = !busy && !picking) {
                            localError = ""
                            onLaunchAvatarPicker()
                        },
                ) {
                    MikuAvatarBadge(
                        avatarPath = draftAvatar,
                        size = 84.dp,
                        cornerRadius = 42.dp,
                        palette = palette,
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(palette.accentFill)
                            .border(2.dp, palette.bgSurface, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (picking) {
                            CircularProgressIndicator(
                                color = palette.onAccentFill,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = "选择头像",
                                tint = palette.onAccentFill,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }

                Surface(
                    onClick = {
                        localError = ""
                        onLaunchAvatarPicker()
                    },
                    enabled = !busy && !picking,
                    shape = CircleShape,
                    color = palette.accentSoft,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = palette.roseChipText,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (picking) "正在处理图片…" else "从手机相册选择头像",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = palette.roseChipText,
                        )
                    }
                }

                // 6 Curated Preset Avatars
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "或选择内置头像",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        color = palette.textSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MIKU_AVATAR_PRESETS.forEach { preset ->
                            val selected = draftAvatar == preset.key ||
                                (draftAvatar.isEmpty() && preset.key == "preset:star")
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !busy && !picking) {
                                        draftAvatar = preset.key
                                        localError = ""
                                    }
                                    .padding(4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (selected) 2.dp else 0.dp,
                                            color = if (selected) palette.accent else Color.Transparent,
                                            shape = CircleShape,
                                        )
                                        .padding(2.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MikuAvatarBadge(
                                        avatarPath = preset.key,
                                        size = 36.dp,
                                        cornerRadius = 18.dp,
                                        palette = palette,
                                    )
                                }
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = if (selected) palette.accent else palette.textMuted,
                                )
                            }
                        }
                    }
                }

                // Nickname input
                MikuLabeledField(
                    palette = palette,
                    label = "姓名 / 昵称（${cleanNick.length}/24）",
                    value = draftNickname,
                    onValueChange = {
                        if (it.length <= 24) draftNickname = it
                        localError = ""
                    },
                    placeholder = "请输入你的姓名或昵称",
                    leadingIcon = Icons.Rounded.Person,
                    enabled = !busy,
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Done,
                )

                // Immutable MID badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bgElevated)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Badge,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MID · ${snapshot.displayMid}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "账号创建时自动生成，永久固定不可更改",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = palette.textMuted,
                        )
                    }
                }

                if (localError.isNotEmpty()) {
                    MikuStatusBanner(palette = palette, message = localError, isError = true)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        onClick = onDismiss,
                        enabled = !busy && !picking,
                        shape = CircleShape,
                        color = palette.bgElevated,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "取消",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = palette.textSecondary,
                            )
                        }
                    }
                    Button(
                        onClick = { onSave(cleanNick, draftAvatar) },
                        enabled = !busy && !picking && nickValid,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentFill,
                            contentColor = palette.onAccentFill,
                            disabledContainerColor = palette.accentFill.copy(alpha = 0.36f),
                            disabledContentColor = palette.onAccentFill.copy(alpha = 0.85f),
                        ),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                color = palette.onAccentFill,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = if (busy) "保存中…" else "保存资料",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }
        }
    }
}
