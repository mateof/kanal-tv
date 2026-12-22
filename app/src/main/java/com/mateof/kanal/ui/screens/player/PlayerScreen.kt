package com.mateof.kanal.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import android.util.TypedValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.StopCircle
import com.mateof.kanal.data.model.ContentKind
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.PlayerView
import androidx.compose.ui.res.stringResource
import com.mateof.kanal.R
import com.mateof.kanal.cast.CastDevice
import com.mateof.kanal.link.KanalPeer
import com.mateof.kanal.ui.cast.CastDeviceList
import com.mateof.kanal.data.db.ChannelEntity
import com.mateof.kanal.core.resolve
import com.mateof.kanal.core.formatClock
import com.mateof.kanal.core.formatDuration
import com.mateof.kanal.data.prefs.SubtitleLook
import com.mateof.kanal.data.prefs.SubtitleSize
import com.mateof.kanal.ui.cast.CastPanelRequests
import com.mateof.kanal.ui.components.ActionMenu
import com.mateof.kanal.ui.components.ArtworkImage
import com.mateof.kanal.ui.components.ChannelGuide
import com.mateof.kanal.ui.components.MenuAction
import com.mateof.kanal.ui.components.ButtonTone
import com.mateof.kanal.ui.components.FocusableSurface
import com.mateof.kanal.ui.components.HeldSeek
import com.mateof.kanal.ui.components.SEEK_SETTLE_MS
import com.mateof.kanal.ui.components.KanalButton
import com.mateof.kanal.ui.components.KanalTextField
import com.mateof.kanal.ui.components.ProgrammeDetail
import com.mateof.kanal.ui.components.ProgrammeDialog
import com.mateof.kanal.ui.components.SeekBar
import com.mateof.kanal.ui.components.ThinProgress
import com.mateof.kanal.ui.components.scrollingTitle
import com.mateof.kanal.core.SleepTimer
import com.mateof.kanal.ui.isCompact
import com.mateof.kanal.ui.isTelevision
import com.mateof.kanal.ui.theme.KanalColors
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlinx.coroutines.launch

private const val OSD_TIMEOUT_MS = 6_000L

/**
 * Who owns the D-pad at any moment.
 *
 * The player has to serve two jobs with the same four arrow keys: driving
 * playback (zapping, seeking) and operating the on-screen controls. Mixing them
 * makes the buttons unreachable — the root box swallows every arrow, focus
 * never moves and, on a remote with no MENU key, there is no way in at all.
 * So the modes are explicit and only [Mode.Watching] consumes the arrows.
 */
private enum class Mode { Watching, Menu, Channels, Tracks, Guide, Cast, Sleep, Record }

private val RECORD_PRESETS = listOf(30, 60, 90, 120, 180)
private const val SKIP_INTRO_WINDOW_MS = 10 * 60_000L

private fun speedLabel(speed: Float): String =
    if (speed % 1f == 0f) "${speed.toInt()}×" else "${speed.toString().trimEnd('0')}×"

/**
 * How long landscape is enforced after the gesture asks for it, before the
 * accelerometer is given the screen back.
 */
private const val ORIENTATION_HOLD_MS = 6_000L

/** How long the brightness or volume column stays after the finger lifts. */
private const val LEVEL_LINGER_MS = 900L

/**
 * The window's own brightness, or the system's while the window has not set
 * one. Read from the setting as a share of 255, which on newer phones is not
 * quite what the slider shows, but only decides where the dial starts.
 */
private fun currentBrightness(activity: Activity?): Float {
    val own = activity?.window?.attributes?.screenBrightness ?: -1f
    if (own >= 0f) return own
    val system = runCatching {
        android.provider.Settings.System.getInt(
            activity?.contentResolver,
            android.provider.Settings.System.SCREEN_BRIGHTNESS
        )
    }.getOrNull() ?: return 0.5f
    return (system / 255f).coerceIn(0f, 1f)
}

/**
 * Only this window, never the system setting: no permission is needed and the
 * phone is back to its own brightness as soon as the player goes. Never quite
 * zero, which some screens take as off.
 */
private fun applyBrightness(activity: Activity?, value: Float) {
    val window = activity?.window ?: return
    window.attributes = window.attributes.apply { screenBrightness = value.coerceIn(0.01f, 1f) }
}

private fun currentVolume(audio: android.media.AudioManager): Float {
    val max = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
    if (max <= 0) return 0f
    return audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) / max.toFloat()
}

/** Without the system's panel: the app draws its own column over the picture. */
private fun applyVolume(audio: android.media.AudioManager, value: Float): Float {
    val max = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
    if (max <= 0) return 0f
    val step = kotlin.math.round(value * max).toInt().coerceIn(0, max)
    // Do-not-disturb can refuse it; the dial then just shows where it stayed.
    runCatching { audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, step, 0) }
    return step / max.toFloat()
}

private val TILE_WIDTH = 104.dp
private val TILE_GAP = 12.dp

@Composable
fun PlayerScreen(
    kind: String,
    itemId: String,
    startMillis: Long,
    /** Receives the live channel just watched, so the list can keep it playing. */
    onBack: (String?) -> Unit
) {
    val vm: PlayerViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val inPip by vm.inPip.collectAsStateWithLifecycle()
    val sleepLeft by vm.sleepRemainingMs.collectAsStateWithLifecycle()
    val onTelevision = isTelevision()

    var mode by remember { mutableStateOf(Mode.Watching) }
    var osdVisible by remember { mutableStateOf(true) }
    var osdTick by remember { mutableIntStateOf(0) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    // Set when OK opens the control bar, cleared when its key-up is swallowed.
    var swallowCentreUp by remember { mutableStateOf(false) }
    var centreForNext by remember { mutableStateOf(false) }
    // Where the arrows have taken a film while watching. The player only goes
    // there once the key is let go: seeking on every repeat restarted the
    // download at each step, and the next repeat moved it again.
    var seekTarget by remember { mutableStateOf<Long?>(null) }
    var seekCommitAt by remember { mutableLongStateOf(0L) }
    val heldSeek = remember { HeldSeek() }
    LaunchedEffect(seekCommitAt) {
        if (seekCommitAt == 0L) return@LaunchedEffect
        delay(SEEK_SETTLE_MS)
        seekTarget?.let(vm::seekTo)
        seekTarget = null
    }

    val stageFocus = remember { FocusRequester() }
    val tracksFocus = remember { FocusRequester() }
    val guideFocus = remember { FocusRequester() }
    val castFocus = remember { FocusRequester() }
    var detail by remember { mutableStateOf<ProgrammeDetail?>(null) }

    val context = LocalContext.current
    LaunchedEffect(state.recordMessage) {
        val text = state.recordMessage ?: return@LaunchedEffect
        android.widget.Toast.makeText(context, text.resolve(context), android.widget.Toast.LENGTH_LONG).show()
        vm.clearRecordMessage()
    }
    val activity = remember(context) { context.findActivity() }
    val swipeThreshold = with(LocalDensity.current) { 110.dp.toPx() }
    val hintThreshold = with(LocalDensity.current) { PlayerGestures.HintTravelDp.toPx() }
    val scope = rememberCoroutineScope()

    // How far the finger has travelled, and how much of that is still applied:
    // [settle] is 1 while the finger is down and animates to 0 to spring the
    // picture back. Kept apart so the drag itself writes a plain state and does
    // not have to start a coroutine for every one of the moves a finger makes.
    var dragTravel by remember { mutableStateOf(Offset.Zero) }
    // Fingers down at the widest point of the current drag: three is a cast.
    var dragFingers by remember { mutableIntStateOf(1) }
    // Set while a drag owns the touch. With more than one finger down the tap
    // detector does not see the drag consume the moves, and three fingers held
    // still at the top of a swipe opened the menu as a long press.
    val dragOwnsTouch = remember { booleanArrayOf(false) }
    val settle = remember { Animatable(1f) }
    // The side dial being turned, kept on screen a moment after the finger lifts.
    var levelReading by remember { mutableStateOf<LevelReading?>(null) }
    var levelReleasedAt by remember { mutableLongStateOf(0L) }
    // Its side outlives the reading, or the column would jump across as it fades.
    var levelSide by remember { mutableStateOf(PlayerLevel.Volume) }
    LaunchedEffect(levelReleasedAt) {
        if (levelReleasedAt == 0L) return@LaunchedEffect
        delay(LEVEL_LINGER_MS)
        levelReading = null
    }
    val audio = remember(context) { context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager }
    // A television has no orientation to change, a picture already lying on its
    // side has nothing to gain from being turned, and old Androids have no small
    // window: none of the three is hinted at where it cannot happen.
    // On a phone or tablet the small window is the app's own corner, which any
    // Android can draw; on a television it is still the system's.
    val canPip = !onTelevision || android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O

    var forcedLandscape by remember { mutableStateOf(false) }
    // Bumped every time landscape is asked for, to re-arm the release below.
    var orientationHold by remember { mutableIntStateOf(0) }
    // Bumped whenever the bars may have come back by themselves, to hide them again.
    var barsTick by remember { mutableIntStateOf(0) }
    val configuration = LocalConfiguration.current
    val canGoFullscreen = !onTelevision &&
        configuration.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE

    /**
     * The picture owns the whole screen for as long as it is up. On a phone or
     * a tablet the status bar used to stay over it — clock, battery and all —
     * because the bars were only hidden once fullscreen had been *asked* for.
     *
     * Re-applied on every configuration change instead of once on entry:
     * requesting landscape *is* a configuration change and the system puts the
     * bars back across one, which is why the bar survived on a tablet that had
     * to turn to obey. Coming back from the small window or from another app
     * restores them too, hence [barsTick].
     */
    LaunchedEffect(configuration, inPip, barsTick) {
        val window = activity?.window ?: return@LaunchedEffect
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    /**
     * Forcing landscape is held only long enough for the device to be turned.
     *
     * Kept forever it would mean the screen never obeys the accelerometer again:
     * turning a tablet back upright did nothing, because the app was still
     * insisting on landscape. After the hold the sensor gets it back, and if the
     * device is by then being held sideways it simply stays sideways.
     */
    LaunchedEffect(orientationHold) {
        if (orientationHold == 0) return@LaunchedEffect
        delay(ORIENTATION_HOLD_MS)
        // Only handed back when the device is actually willing to turn. With
        // auto-rotate switched off, releasing would snap straight back to the
        // locked orientation and the gesture would look like it did nothing —
        // and turning the tablet would not bring it back, because the system is
        // ignoring the sensor in the first place.
        if (autoRotates(context)) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    fun goFullscreenLandscape() {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        orientationHold++
        forcedLandscape = true
    }

    fun leaveFullscreen() {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        forcedLandscape = false
    }

    // Whatever the gestures did to the screen belongs to the player, so it is
    // undone on the way out rather than left for the next screen to inherit.
    DisposableEffect(activity) {
        onDispose {
            val window = activity?.window ?: return@onDispose
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            window.attributes = window.attributes.apply {
                screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            WindowInsetsControllerCompat(window, window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val isLive = state.playable?.isLive == true
    // Something sent from another device is not in the list here, so there is nothing to hand back.
    fun liveChannelId(): String? = state.playable?.takeIf { it.isLive && it.sourceId.isNotBlank() }?.itemId

    /**
     * Away from a television the small window stays inside the app, so the rest
     * of it can still be used: the system's own shrinks the whole activity and
     * leaves nothing to browse. Leaving the app still uses the system's.
     */
    fun shrink() {
        if (!onTelevision && vm.minimize()) {
            mode = Mode.Watching
            onBack(null)
        } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            vm.enterPip()
        }
    }

    fun poke() {
        osdVisible = true
        osdTick++
    }

    fun openMenu() {
        // The menu acts on the channel playing, so a browsed one is dropped
        // rather than left to make the two disagree about what is on screen.
        vm.cancelBrowse()
        osdVisible = true
        osdTick++
        mode = Mode.Menu
    }

    LaunchedEffect(kind, itemId, startMillis) { vm.load(kind, itemId, startMillis) }

    // ON_STOP and not ON_PAUSE: in a floating window the app is paused but still
    // on screen, and cutting the stream there would defeat the whole point of it.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onStandby() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onReturn(); barsTick++ }

    // A window that small has room for the picture and nothing else, so any
    // panel still open is put away as it shrinks.
    LaunchedEffect(inPip) {
        if (inPip) {
            mode = Mode.Watching
            osdVisible = false
            detail = null
        }
    }

    // Focus follows the mode, so the arrows always land where the user expects.
    // The control bar and the track panel appear with the same frame that
    // changes the mode, so their target may not be attached yet: keep trying
    // for a moment instead of silently leaving focus on the video.
    // Also keyed on the sheet: when it closes, focus has to come back to the bar
    // or the arrows have nothing to move from and the remote goes dead.
    LaunchedEffect(mode, detail == null) {
        val target = when (mode) {
            // The strip is driven by the arrows at the root, not by focus.
            Mode.Watching, Mode.Channels -> stageFocus
            // These anchor their own first row as they appear.
            Mode.Menu, Mode.Sleep, Mode.Record -> return@LaunchedEffect
            Mode.Tracks -> tracksFocus
            Mode.Guide -> guideFocus
            Mode.Cast -> castFocus
        }
        repeat(12) {
            if (runCatching { target.requestFocus() }.isSuccess) return@LaunchedEffect
            delay(40)
        }
    }

    // The bar only fades out while watching; it must stay while it is being used.
    // A browsed channel expires with it, so the next press reports the channel
    // actually playing rather than resuming a walk the user has left behind.
    LaunchedEffect(osdTick, mode) {
        if (mode != Mode.Watching) return@LaunchedEffect
        delay(OSD_TIMEOUT_MS)
        osdVisible = false
        vm.cancelBrowse()
    }

    val creditsWindow = (state.durationMs / 20).coerceIn(15_000L, 60_000L)
    val creditsShown = state.upcoming != null && !state.upcomingDismissed && state.nextUp == null &&
        !inPip && mode == Mode.Watching && state.playable?.isLive == false &&
        state.durationMs > 0 && state.durationMs - state.positionMs <= creditsWindow

    fun goBack() {
        when (mode) {
            Mode.Tracks, Mode.Guide, Mode.Cast, Mode.Sleep, Mode.Record -> mode = Mode.Menu
            Mode.Channels -> {
                vm.cancelBrowse()
                mode = Mode.Watching
            }
            Mode.Menu -> mode = Mode.Watching
            // The title sitting over the picture has to go the moment BACK is
            // pressed, not on the next auto-hide tick. A channel being browsed
            // goes with it: the band and what it is reporting are one thing.
            Mode.Watching -> when {
                creditsShown -> vm.dismissUpcoming()

                state.browse != null -> {
                    vm.cancelBrowse()
                    osdVisible = false
                }

                osdVisible -> osdVisible = false
                else -> onBack(liveChannelId())
            }
        }
    }

    // Kept for gesture navigation, which never produces a key event. The remote's
    // BACK key is handled in the key preview below, because with the player in
    // the tree the event never reached this dispatcher.
    BackHandler(enabled = detail == null) { goBack() }

    // Keep now/next honest across a programme changeover while the OSD is up.
    LaunchedEffect(isLive) {
        if (!isLive) return@LaunchedEffect
        while (true) {
            delay(60_000)
            vm.refreshNowNext()
        }
    }

    val gesturesEnabled = mode == Mode.Watching && detail == null && !inPip

    // derivedStateOf so a drag only recomposes when the answer changes, not on
    // every one of the sixty offsets a second the finger produces.
    val pendingGesture by remember(canGoFullscreen, canPip, hintThreshold) {
        derivedStateOf {
            (dragTravel * settle.value)
                .takeIf { it.getDistance() > hintThreshold }
                ?.let { PlayerGestures.pending(it, canGoFullscreen, canPip, dragFingers) }
        }
    }
    val gestureArmed by remember(canGoFullscreen, canPip, swipeThreshold) {
        derivedStateOf {
            val travelled = dragTravel * settle.value
            val gesture = PlayerGestures.pending(travelled, canGoFullscreen, canPip, dragFingers)
            PlayerGestures.progress(travelled, gesture, swipeThreshold) >= 1f
        }
    }

    fun springBack(stiffness: Float = Spring.StiffnessMediumLow) {
        scope.launch {
            settle.animateTo(0f, spring(stiffness = stiffness))
            dragTravel = Offset.Zero
            dragFingers = 1
            settle.snapTo(1f)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // A finger has no OK key, so the picture itself is the control: a
            // tap brings the title and the guide back, holding opens the menu,
            // and a tap while something is showing puts it away.
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = { if (!dragOwnsTouch[0]) openMenu() },
                    onTap = {
                        // Anything showing goes away, including the title band:
                        // switching mode alone left it up until its timer ran
                        // out, which read as the tap not having worked.
                        if (mode != Mode.Watching || osdVisible) {
                            mode = Mode.Watching
                            osdVisible = false
                            vm.cancelBrowse()
                        } else {
                            poke()
                        }
                    }
                )
            }
            // Gestures for the hand, mirroring what the remote does with keys.
            // Only while watching: with a panel open the drag belongs to the
            // panel, and firing a gesture from under it would be a surprise.
            .pointerInput(swipeThreshold, gesturesEnabled, canGoFullscreen, canPip) {
                if (!gesturesEnabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val zone = PlayerGestures.zoneOf(down.position.x, size.width)
                    val slop = viewConfiguration.touchSlop
                    var travel = Offset.Zero
                    var fingers = 1
                    // Past the slop the drag is ours: the tap detector then sees it consumed.
                    var committed = false
                    var dial: PlayerLevel? = null
                    var dialStart = 0f
                    // Once a dial has been turned the drag was that and nothing else:
                    // letting go must not also read it as a swipe up or down.
                    var turnedDial = false
                    var lifted = false

                    fun dropDial() {
                        if (dial != null) levelReleasedAt = android.os.SystemClock.uptimeMillis()
                        dial = null
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed == 0) {
                                lifted = true
                                break
                            }
                            if (pressed > fingers) {
                                fingers = pressed
                                // A dial is a one-finger thing, and a cast counts
                                // from the moment the third finger lands.
                                dropDial()
                                if (fingers >= 3) {
                                    travel = Offset.Zero
                                    turnedDial = false
                                }
                            }
                            val moving = event.changes.filter { it.pressed && it.previousPressed }
                            if (moving.isEmpty()) continue
                            val delta = moving.fold(Offset.Zero) { acc, c -> acc + c.positionChange() } /
                                moving.size.toFloat()
                            travel += delta
                            if (!committed) {
                                if (travel.getDistance() < slop) continue
                                committed = true
                                dragOwnsTouch[0] = true
                                // The sides turn a dial only when the drag starts
                                // upright: sideways from there is still "back".
                                if (fingers == 1 && abs(travel.y) > abs(travel.x)) {
                                    dial = when (zone) {
                                        TouchZone.Left -> PlayerLevel.Brightness
                                        TouchZone.Right -> PlayerLevel.Volume.takeIf { !audio.isVolumeFixed }
                                        TouchZone.Centre -> null
                                    }
                                    dialStart = when (dial) {
                                        PlayerLevel.Brightness -> currentBrightness(activity)
                                        PlayerLevel.Volume -> currentVolume(audio)
                                        null -> 0f
                                    }
                                }
                            }
                            val turning = dial
                            if (turning != null) {
                                val target = PlayerGestures.level(dialStart, travel.y, size.height)
                                val reached = when (turning) {
                                    PlayerLevel.Brightness -> target.also { applyBrightness(activity, it) }
                                    PlayerLevel.Volume -> applyVolume(audio, target)
                                }
                                levelReading = LevelReading(turning, reached)
                                levelSide = turning
                                turnedDial = true
                                levelReleasedAt = 0L
                            } else {
                                dragFingers = fingers
                                dragTravel = travel
                            }
                            event.changes.forEach { if (it.pressed) it.consume() }
                        }
                    } finally {
                        dragOwnsTouch[0] = false
                        dropDial()
                        if (!lifted) {
                            // Cancelled: a panel opened, say. Nothing fires.
                            springBack(Spring.StiffnessMedium)
                        } else if (committed && !turnedDial) {
                            val fired = PlayerGestures
                                .pending(travel, canGoFullscreen, canPip, fingers)
                                ?.takeIf { PlayerGestures.progress(travel, it, swipeThreshold) >= 1f }
                            // Sprung back whatever happens: when the gesture does
                            // not take — a small window the system refuses, say —
                            // the picture has to return rather than stay askew.
                            springBack()
                            when (fired) {
                                PlayerGesture.Back -> onBack(liveChannelId())
                                PlayerGesture.Fullscreen -> goFullscreenLandscape()
                                PlayerGesture.Pip -> shrink()
                                PlayerGesture.Cast -> {
                                    mode = Mode.Cast
                                    vm.searchCastDevices()
                                }
                                null -> Unit
                            }
                        }
                    }
                }
            }
            // Preview, not onKeyEvent: a key event reaches the focused child
            // first and only then bubbles to its ancestors. Compose fires a click
            // on KEY_UP, so the up of the very OK that opened the bar was landing
            // on the button that had just taken focus — one press opened the bar
            // and activated its first button. Only the root sees the event early
            // enough to swallow it.
            .onPreviewKeyEvent { event ->
                // BACK is handled here rather than through BackHandler: with the
                // player view in the tree the key never reached the activity's
                // dispatcher, so the panels could not be closed with the remote.
                // The sheet keeps its own handler, so let it through for that.
                if (event.key == Key.Back && detail == null) {
                    if (event.type == KeyEventType.KeyUp) goBack()
                    return@onPreviewKeyEvent true
                }
                val centre = event.key == Key.DirectionCenter || event.key == Key.Enter
                if (swallowCentreUp && centre && event.type == KeyEventType.KeyUp) {
                    swallowCentreUp = false
                    true
                } else {
                    false
                }
            }
            .focusRequester(stageFocus)
            .focusable()
            .onKeyEvent { event ->
                val arrow = event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                if (event.type == KeyEventType.KeyUp && arrow && seekTarget != null) {
                    seekCommitAt = System.currentTimeMillis()
                    return@onKeyEvent true
                }
                val centreKey = event.key == Key.DirectionCenter || event.key == Key.Enter
                if (event.type == KeyEventType.KeyUp && centreKey && centreForNext) {
                    centreForNext = false
                    vm.playNextEpisode()
                    return@onKeyEvent true
                }
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false

                // The strip is a list of its own and answers the arrows itself;
                // everywhere else outside Watching they belong to Compose's
                // focus system.
                if (mode == Mode.Channels) {
                    return@onKeyEvent when (event.key) {
                        Key.DirectionLeft, Key.DirectionUp -> { vm.browse(-1); poke(); true }
                        Key.DirectionRight, Key.DirectionDown -> { vm.browse(1); poke(); true }
                        Key.DirectionCenter, Key.Enter -> {
                            swallowCentreUp = true
                            vm.playBrowsed()
                            mode = Mode.Watching
                            poke()
                            true
                        }

                        else -> false
                    }
                }
                if (mode != Mode.Watching) return@onKeyEvent false
                when (event.key) {
                    // Both arrows open the strip rather than one of them
                    // stepping through channels on its own: two ways of picking
                    // a channel, on keys next to each other, would only be a
                    // question about which one the user is in.
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (isLive) {
                            vm.openStrip()
                            mode = Mode.Channels
                        }
                        poke()
                        true
                    }

                    Key.DirectionLeft, Key.DirectionRight -> {
                        poke()
                        if (!isLive) {
                            val direction = if (event.key == Key.DirectionLeft) -1 else 1
                            val from = seekTarget ?: state.positionMs
                            val end = state.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
                            seekTarget = (from + direction * heldSeek.step(event.nativeKeyEvent.repeatCount))
                                .coerceIn(0L, end)
                            seekCommitAt = 0L
                        }
                        true
                    }

                    // Held OK is the remote's long press. The repeat counter is
                    // what this reads rather than the system's long-press flag,
                    // which is only raised for a view that asked to track the
                    // key; the repeats arrive either way. A short press just
                    // brings the title and the guide back.
                    Key.DirectionCenter, Key.Enter -> {
                        val pending = seekTarget
                        if (pending != null) {
                            seekTarget = null
                            seekCommitAt = 0L
                            vm.seekTo(pending)
                            poke()
                        } else if (event.nativeKeyEvent.repeatCount > 0) {
                            centreForNext = false
                            swallowCentreUp = true
                            openMenu()
                        } else if (creditsShown) {
                            centreForNext = true
                        } else {
                            // Confirms the channel being browsed; with nothing
                            // browsed it is just "show me what is on".
                            vm.playBrowsed()
                            poke()
                        }
                        true
                    }

                    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> {
                        vm.togglePlayPause(); poke(); true
                    }

                    Key.MediaNext, Key.MediaSkipForward -> {
                        if (state.upcoming != null) {
                            vm.playNextEpisode()
                            true
                        } else {
                            false
                        }
                    }

                    Key.Menu, Key.Info -> {
                        openMenu(); true
                    }

                    else -> false
                }
            }
    ) {
        val player = vm.player
        if (player != null) {
            AndroidView(
                factory = { context ->
                    PlayerView(context).apply {
                        useController = false
                        setKeepContentOnPlayerReset(true)
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        setPlayer(player)
                    }
                },
                update = { view ->
                    view.player = player
                    view.resizeMode = resizeMode
                    view.subtitleView?.applyLook(state.subtitleSize, state.subtitleLook)
                    // Holding the last frame is right for a stumble mid-channel,
                    // where the picture returns in a moment. On a change of
                    // channel it is wrong: it would leave the previous channel
                    // on screen for as long as the new one takes to arrive.
                    view.setKeepContentOnPlayerReset(!state.switching)
                },
                // Read inside the layer block on purpose: the picture can then
                // follow the finger frame by frame without recomposing the
                // whole player around it.
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val travelled = dragTravel * settle.value
                        val transform = gestureTransform(
                            travelled,
                            PlayerGestures.pending(travelled, canGoFullscreen, canPip, dragFingers),
                            swipeThreshold
                        )
                        translationX = transform.translationX
                        translationY = transform.translationY
                        scaleX = transform.scale
                        scaleY = transform.scale
                        alpha = transform.alpha
                    }
            )
        }

        // Says what letting go would do, and lights up once it would actually
        // do it: a gesture can then be started, seen and taken back.
        if (!inPip) {
            GestureHint(
                gesture = pendingGesture,
                armed = gestureArmed,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Brightness on the left, volume on the right: each next to its own thumb.
        if (!inPip) {
            LevelIndicator(
                reading = levelReading,
                modifier = Modifier
                    .align(
                        if (levelSide == PlayerLevel.Brightness) Alignment.CenterStart
                        else Alignment.CenterEnd
                    )
                    .padding(horizontal = 32.dp)
            )
        }

        if (!inPip && (state.loading || (state.buffering && state.error == null))) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    color = KanalColors.Accent,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(56.dp)
                )
                // Say what is happening: a silent reconnection looks identical to
                // a stall, and the user deserves to know the app is on it.
                if (state.reconnectAttempt > 0) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.player_reconnecting, state.reconnectAttempt),
                        style = MaterialTheme.typography.labelLarge,
                        color = KanalColors.OnSurfaceMuted
                    )
                }
            }
        }

        state.error?.takeIf { !inPip }?.let { errorText ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(40.dp)
                    .focusGroup(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    errorText.resolve(),
                    style = MaterialTheme.typography.titleLarge,
                    color = KanalColors.Error
                )
                // What the server actually answered, once it has been asked.
                // "No recognisable format" alone leaves the user with nothing to
                // act on; "answered 403" or "sent text instead of video" does.
                state.errorAccount?.let { account ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(
                            R.string.error_account_busy,
                            account.activeConnections,
                            account.maxConnections
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = KanalColors.OnSurfaceMuted,
                        textAlign = TextAlign.Center
                    )
                }
                state.errorDetail?.let { detail ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        detail.resolve(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = KanalColors.OnSurfaceMuted,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    KanalButton(stringResource(R.string.common_retry), vm::retry, tone = ButtonTone.Primary)
                    KanalButton(stringResource(R.string.common_back), { onBack(liveChannelId()) })
                }
            }
        }

        state.stats?.takeIf { !inPip }?.let { stats ->
            // Below the way out on a phone, which owns that corner.
            StatsOverlay(
                stats,
                Modifier
                    .align(Alignment.TopStart)
                    .padding(top = if (onTelevision) 0.dp else 56.dp)
            )
        }

        // With the system bars hidden a phone has no back key in sight, and
        // the swipe that also leaves is not something anyone guesses. It comes
        // and goes with the title band. Not on a television: the remote has
        // BACK, and a focusable button there would only be one more stop for
        // the arrows.
        if (!onTelevision) {
            AnimatedVisibility(
                visible = osdVisible && mode == Mode.Watching && state.error == null && !inPip,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(16.dp)
            ) {
                FocusableSurface(
                    onClick = { onBack(liveChannelId()) },
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    color = Color(0x9905070C),
                    focusedScale = 1f
                ) {
                    Icon(
                        Icons.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        tint = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }

        // Band and strip stack at the foot of the picture: the band says what
        // the selection is, the strip shows where it sits among the rest.
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
            AnimatedVisibility(
                visible = osdVisible && state.error == null && !inPip,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Osd(
                    state = state,
                    pendingSeekMs = seekTarget,
                    onSeekTo = { target -> vm.seekTo(target); poke() }
                )
            }

            if (mode == Mode.Channels && !inPip) {
                ChannelStrip(
                    channelIds = state.channelIds,
                    rows = state.stripChannels,
                    selected = state.browse?.index ?: state.channelIndex,
                    onPick = { index ->
                        // A finger has no OK: the tap both chooses and tunes.
                        vm.browseTo(index)
                        vm.playBrowsed()
                        mode = Mode.Watching
                        poke()
                    }
                )
            }
        }

        // Everything that used to sit as a row of icons over the picture. Held
        // OK on the remote, or a long press of the finger, brings it up.
        if (mode == Mode.Menu && !inPip) {
            val playable = state.playable
            ActionMenu(
                title = playable?.title.orEmpty(),
                subtitle = state.now?.title,
                onDismiss = { mode = Mode.Watching },
                actions = buildList {
                    // First on purpose: it is what gets reached for when the
                    // picture has frozen, and that should be one press away.
                    if (playable != null) {
                        add(
                            MenuAction(stringResource(R.string.player_reload), Icons.Outlined.Refresh) {
                                vm.reload(); mode = Mode.Watching
                            }
                        )
                    }
                    if (playable != null && !playable.isLive) {
                        add(
                            MenuAction(
                                label = if (state.playing) {
                                    stringResource(R.string.player_pause)
                                } else {
                                    stringResource(R.string.player_play)
                                },
                                icon = if (state.playing) {
                                    Icons.Outlined.Pause
                                } else {
                                    Icons.Outlined.PlayArrow
                                }
                            ) { vm.togglePlayPause(); mode = Mode.Watching; poke() }
                        )
                        add(
                            MenuAction(stringResource(R.string.player_back_10), Icons.Outlined.Replay10) {
                                vm.seekBy(-10_000); mode = Mode.Watching; poke()
                            }
                        )
                        add(
                            MenuAction(stringResource(R.string.player_forward_10), Icons.Outlined.Forward10) {
                                vm.seekBy(10_000); mode = Mode.Watching; poke()
                            }
                        )
                        if (playable.kind == ContentKind.SERIES && state.positionMs < SKIP_INTRO_WINDOW_MS) {
                            add(
                                MenuAction(stringResource(R.string.player_skip_intro), Icons.Outlined.FastForward) {
                                    vm.skipIntro(); mode = Mode.Watching; poke()
                                }
                            )
                        }
                        state.upcoming?.let { upcoming ->
                            add(
                                MenuAction(
                                    stringResource(R.string.player_next_episode),
                                    Icons.Outlined.SkipNext
                                ) { vm.playNextEpisode(); mode = Mode.Watching }
                            )
                        }
                        add(
                            MenuAction(
                                stringResource(R.string.player_speed, speedLabel(state.speed)),
                                Icons.Outlined.Speed,
                                active = state.speed != 1f
                            ) { vm.cycleSpeed() }
                        )
                    }
                    if (playable != null && playable.isLive && playable.sourceId.isNotBlank() && playable.kind == ContentKind.LIVE && !playable.itemId.contains('@')) {
                        val recording = state.recording
                        add(
                            if (recording != null) {
                                MenuAction(stringResource(R.string.recording_stop), Icons.Outlined.StopCircle, active = true) {
                                    vm.stopRecording(); mode = Mode.Watching
                                }
                            } else {
                                MenuAction(stringResource(R.string.recording_record), Icons.Outlined.FiberManualRecord) {
                                    mode = Mode.Record
                                }
                            }
                        )
                    }
                    if (state.canFavorite) {
                        add(
                            MenuAction(
                                label = if (state.isFavorite) {
                                    stringResource(R.string.live_remove_favorite)
                                } else {
                                    stringResource(R.string.live_add_favorite)
                                },
                                icon = if (state.isFavorite) {
                                    Icons.Filled.Star
                                } else {
                                    Icons.Outlined.StarOutline
                                },
                                active = state.isFavorite,
                                // Stays open: the entry changing is the only
                                // confirmation the press did anything.
                                onClick = vm::toggleFavorite
                            )
                        )
                    }
                    // The strip answers the arrows, which a phone has none of;
                    // without this it would be a television-only feature.
                    if (playable != null && playable.isLive && state.channelIds.isNotEmpty()) {
                        add(
                            MenuAction(
                                stringResource(R.string.player_channels),
                                Icons.Outlined.LiveTv
                            ) {
                                vm.openStrip()
                                mode = Mode.Channels
                                poke()
                            }
                        )
                    }
                    if (playable != null && playable.isLive && state.now != null) {
                        add(
                            MenuAction(stringResource(R.string.player_details), Icons.Outlined.Info) {
                                detail = ProgrammeDetail(
                                    programme = state.now ?: return@MenuAction,
                                    channelName = playable.title,
                                    channelLogo = playable.logo
                                )
                                mode = Mode.Watching
                            }
                        )
                    }
                    if (playable != null && playable.isLive && state.guideDays.isNotEmpty()) {
                        add(
                            MenuAction(stringResource(R.string.player_guide), Icons.Outlined.CalendarMonth) {
                                mode = Mode.Guide
                            }
                        )
                    }
                    add(
                        MenuAction(
                            stringResource(R.string.player_image_mode, resizeLabel(resizeMode)),
                            Icons.Outlined.AspectRatio
                        ) {
                            // Stays open on purpose: finding the right one means
                            // trying them, and reopening the menu each time to
                            // do it would be tedious.
                            resizeMode = nextResizeMode(resizeMode)
                        }
                    )
                    add(
                        MenuAction(stringResource(R.string.player_audio_subtitles), Icons.Outlined.Tune) {
                            mode = Mode.Tracks
                        }
                    )
                    add(
                        MenuAction(
                            stringResource(R.string.player_stats),
                            Icons.Outlined.Analytics,
                            active = state.stats != null
                        ) { vm.toggleStats() }
                    )
                    add(
                        MenuAction(stringResource(R.string.cast_send), Icons.Outlined.Cast) {
                            mode = Mode.Cast
                            vm.searchCastDevices()
                        }
                    )
                    // A television has one orientation and no accelerometer, so
                    // offering to turn the picture there would be nonsense.
                    if (!onTelevision) {
                        add(
                            if (forcedLandscape) {
                                MenuAction(
                                    stringResource(R.string.player_leave_fullscreen),
                                    Icons.Outlined.FullscreenExit
                                ) { leaveFullscreen(); mode = Mode.Watching }
                            } else {
                                MenuAction(
                                    stringResource(R.string.player_fullscreen),
                                    Icons.Outlined.Fullscreen
                                ) { goFullscreenLandscape(); mode = Mode.Watching }
                            }
                        )
                    }
                    add(
                        MenuAction(
                            label = sleepLeft?.let {
                                stringResource(R.string.settings_sleep_running, formatDuration(it))
                            } ?: stringResource(R.string.settings_sleep_timer),
                            icon = Icons.Outlined.Bedtime,
                            active = sleepLeft != null
                        ) { mode = Mode.Sleep }
                    )
                    if (canPip) {
                        add(
                            MenuAction(
                                stringResource(R.string.player_pip),
                                Icons.Outlined.PictureInPictureAlt
                            ) { shrink() }
                        )
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = creditsShown,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 32.dp, bottom = if (osdVisible) 150.dp else 40.dp)
        ) {
            state.upcoming?.let { upcoming ->
                NextEpisodeCard(
                    title = upcoming.title,
                    showHint = !isCompact,
                    onClick = { vm.playNextEpisode() }
                )
            }
        }

        // Offered wherever the player happens to be: an episode ending is not
        // something the user asked for at that moment, so it has to interrupt.
        state.nextUp?.takeIf { !inPip }?.let { queued ->
            ActionMenu(
                title = stringResource(R.string.player_next_up, queued.secondsLeft),
                subtitle = queued.title,
                onDismiss = { vm.cancelNextUp() },
                actions = listOf(
                    MenuAction(
                        stringResource(R.string.player_watch_now),
                        Icons.Outlined.PlayArrow
                    ) { vm.playNextNow() },
                    MenuAction(
                        stringResource(R.string.common_cancel),
                        Icons.Outlined.Pause
                    ) { vm.cancelNextUp() }
                )
            )
        }

        // Presets only: the point of reaching for this mid-film is not to do
        // arithmetic. The exact minute lives in Ajustes for whoever wants it.
        if (mode == Mode.Record && !inPip) {
            ActionMenu(
                title = stringResource(R.string.recording_record),
                subtitle = stringResource(R.string.recording_hint),
                onDismiss = { mode = Mode.Menu },
                actions = buildList {
                    state.now?.let { programme ->
                        add(
                            MenuAction(stringResource(R.string.recording_until_end, programme.title), Icons.Outlined.FiberManualRecord) {
                                vm.record(RECORD_UNTIL_END); mode = Mode.Watching
                            }
                        )
                    }
                    RECORD_PRESETS.forEach { minutes ->
                        add(
                            MenuAction(stringResource(R.string.settings_sleep_minutes, minutes), Icons.Outlined.Timer) {
                                vm.record(minutes); mode = Mode.Watching
                            }
                        )
                    }
                }
            )
        }

        if (mode == Mode.Sleep && !inPip) {
            ActionMenu(
                title = stringResource(R.string.settings_sleep_timer),
                subtitle = sleepLeft?.let {
                    stringResource(R.string.settings_sleep_running, formatDuration(it))
                },
                onDismiss = { mode = Mode.Menu },
                actions = buildList {
                    SleepTimer.PRESETS.forEach { minutes ->
                        add(
                            MenuAction(
                                stringResource(R.string.settings_sleep_minutes, minutes),
                                Icons.Outlined.Timer
                            ) {
                                vm.startSleep(minutes)
                                mode = Mode.Watching
                            }
                        )
                    }
                    if (sleepLeft != null) {
                        add(
                            MenuAction(
                                stringResource(R.string.settings_sleep_cancel),
                                Icons.Outlined.Bedtime
                            ) {
                                vm.cancelSleep()
                                mode = Mode.Watching
                            }
                        )
                    }
                }
            )
        }

        if (mode == Mode.Cast && !inPip) {
            CastSheet(
                state = state,
                focusRequester = castFocus,
                onSearch = vm::searchCastDevices,
                onPick = { device -> vm.castTo(device); mode = Mode.Watching },
                onPickPeer = { peer -> vm.castToPeer(peer); mode = Mode.Watching },
                onBringBack = { vm.stopCast() },
                onAdd = { vm.addCastDevice(it) },
                onClose = { mode = Mode.Menu },
                onTryRelay = { vm.castViaPhone(); mode = Mode.Watching }
            )
        }

        if (mode == Mode.Tracks && !inPip) {
            TrackPanel(
                state = state,
                focusRequester = tracksFocus,
                onSelect = { option -> vm.selectTrack(option); poke() },
                onDisableSubtitles = { vm.disableSubtitles(); poke() },
                onClose = { mode = Mode.Menu },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        detail?.let { open ->
            ProgrammeDialog(detail = open, onDismiss = { detail = null; poke() })
        }

        if (mode == Mode.Guide && !inPip) {
            GuidePanel(
                state = state,
                focusRequester = guideFocus,
                onSelectDay = { day -> vm.selectGuideDay(day); poke() },
                onProgrammeClick = { programme ->
                    detail = ProgrammeDetail(
                        programme = programme,
                        channelName = state.playable?.title.orEmpty(),
                        channelLogo = state.playable?.logo.orEmpty()
                    )
                },
                onClose = { mode = Mode.Menu },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

/**
 * The full guide of the channel being watched, day by day. Deliberately a panel
 * you open rather than something always on screen: the OSD already gives now
 * and next, and this is for when the user wants more.
 */
@Composable
private fun GuidePanel(
    state: PlayerUiState,
    focusRequester: FocusRequester,
    onSelectDay: (Long) -> Unit,
    onProgrammeClick: (com.mateof.kanal.data.db.EpgEntity) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(520.dp)
            .fillMaxHeight(0.94f)
            .padding(20.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(KanalColors.BackgroundElevated.copy(alpha = 0.95f))
            .padding(22.dp)
            .focusRequester(focusRequester)
            .focusGroup()
    ) {
        Text(
            state.playable?.title.orEmpty(),
            style = MaterialTheme.typography.titleLarge,
            color = KanalColors.OnBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            stringResource(R.string.live_schedule),
            style = MaterialTheme.typography.labelMedium,
            color = KanalColors.OnSurfaceFaint
        )
        Spacer(Modifier.height(14.dp))

        ChannelGuide(
            days = state.guideDays,
            selectedDay = state.selectedDay,
            programmes = state.dayProgrammes,
            modifier = Modifier.weight(1f),
            emptyMessage = stringResource(R.string.player_no_guide),
            onSelectDay = onSelectDay,
            onProgrammeClick = onProgrammeClick
        )

        Spacer(Modifier.height(14.dp))
        KanalButton(stringResource(R.string.common_close), onClose, tone = ButtonTone.Primary)
    }
}

/**
 * The channels either side of the one playing, as a row of logos.
 *
 * Deliberately not a set of focusable tiles: on a remote the arrows drive the
 * selection from the root of the screen, so a playlist of hundreds of channels
 * does not turn into hundreds of focus stops for the D-pad to walk through, and
 * the selection moves before anything is tuned. A finger gets the shorter route
 * — a tap picks and changes in one go.
 *
 * Tiles whose row has not been fetched yet show their position instead of a
 * logo, which is what the window loading is for: the strip spans the whole list
 * but only ever holds the part of it anywhere near the screen.
 */
@Composable
private fun ChannelStrip(
    channelIds: List<String>,
    rows: Map<String, ChannelEntity>,
    selected: Int,
    onPick: (Int) -> Unit
) {
    if (channelIds.isEmpty()) return
    val listState = rememberLazyListState()
    val tilePx = with(LocalDensity.current) { (TILE_WIDTH + TILE_GAP).roundToPx() }

    // Centred rather than simply scrolled into view: landing the selection on
    // the edge of the screen hides the very channels the user is heading
    // towards, which is the whole point of walking the strip.
    LaunchedEffect(selected) {
        if (selected < 0) return@LaunchedEffect
        val viewport = listState.layoutInfo.viewportSize.width
        val offset = if (viewport > tilePx) -((viewport - tilePx) / 2) else 0
        listState.animateScrollToItem(selected, offset)
    }

    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color(0x8005070C), 1f to Color(0xF205070C)))
            .padding(vertical = 16.dp),
        contentPadding = PaddingValues(horizontal = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(TILE_GAP)
    ) {
        itemsIndexed(channelIds, key = { _, id -> id }) { index, id ->
            ChannelTile(
                channel = rows[id],
                position = index + 1,
                selected = index == selected,
                onClick = { onPick(index) }
            )
        }
    }
}

@Composable
private fun ChannelTile(
    channel: ChannelEntity?,
    position: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 900f),
        label = "tileScale"
    )
    Box(
        modifier = Modifier
            .size(TILE_WIDTH, 66.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) KanalColors.SurfaceVariant else KanalColors.BackgroundElevated.copy(alpha = 0.7f))
            .border(
                BorderStroke(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) KanalColors.Accent else KanalColors.Outline
                ),
                RoundedCornerShape(12.dp)
            )
            // Tap only, and no clickable: making every tile focusable would put
            // the whole playlist in the D-pad's way.
            .pointerInput(onClick) { detectTapGestures { onClick() } }
    ) {
        when {
            channel == null -> Text(
                position.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = KanalColors.OnSurfaceFaint,
                modifier = Modifier.align(Alignment.Center)
            )

            channel.logo.isNotBlank() -> ArtworkImage(
                url = channel.logo,
                label = channel.name,
                fallbackIcon = Icons.Outlined.LiveTv,
                contentScale = ContentScale.Fit,
                padding = 8.dp
            )

            // Whole name, small and wrapped, rather than the shared fallback of
            // a generic icon over two letters. Plenty of playlists carry no
            // logos at all, and there "La 1 HD" and "La 2 HD" both came out as
            // "LA" beneath the same picture of a television — every tile alike,
            // which is the one thing the strip exists to avoid.
            else -> Text(
                text = channel.name,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) KanalColors.OnBackground else KanalColors.OnSurfaceMuted,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 6.dp)
            )
        }
    }
}

/**
 * What is playing, and how far in.
 *
 * Deliberately nothing to operate: the actions moved to a menu behind a long
 * press, so this band stays out of the way of the picture it sits on. The one
 * exception is the progress bar, which is not a control so much as the position
 * itself, and is worth dragging directly.
 */
@Composable
private fun Osd(
    state: PlayerUiState,
    /** Where the arrows have taken the film while watching, not yet sought to. */
    pendingSeekMs: Long?,
    onSeekTo: (Long) -> Unit
) {
    val playable = state.playable ?: return
    val isCompactWidth = isCompact

    // While the arrows are walking the list the band reports the channel being
    // looked at, not the one playing. Everything below reads these rather than
    // the state directly, so there is one place where the two can differ.
    val browse = state.browse
    val title = browse?.title ?: playable.title
    val logo = browse?.logo ?: playable.logo
    val subtitle = browse?.subtitle ?: playable.subtitle
    val position = browse?.index ?: state.channelIndex
    val now = browse?.now ?: state.now
    val next = browse?.next ?: state.next

    Column(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0xF205070C))
            )
            .padding(start = 56.dp, end = 56.dp, top = 60.dp, bottom = 40.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (logo.isNotBlank()) {
                Box(
                    Modifier
                        .size(84.dp, 52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x33FFFFFF))
                ) {
                    ArtworkImage(
                        url = logo,
                        label = title,
                        fallbackIcon = Icons.Outlined.ClosedCaption,
                        contentScale = ContentScale.Fit,
                        padding = 6.dp
                    )
                }
                Spacer(Modifier.width(18.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    // Tinted while browsing, so a glance tells the band apart
                    // from the one reporting the channel actually playing.
                    color = if (browse != null) KanalColors.Accent else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    buildString {
                        if (subtitle.isNotBlank()) append(subtitle)
                        if (state.channelCount > 0 && position >= 0) {
                            if (isNotEmpty()) append("  ·  ")
                            append(
                                stringResource(
                                    R.string.player_channel_position,
                                    position + 1,
                                    state.channelCount
                                )
                            )
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = KanalColors.OnSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        if (playable.isLive && now != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${formatClock(now.start)} – ${formatClock(now.stop)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = KanalColors.OnSurfaceMuted
                )
                Spacer(Modifier.width(14.dp))
                // A long programme name is exactly the part worth reading, so it
                // scrolls instead of being cut with an ellipsis.
                Text(
                    now.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = KanalColors.Accent,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .weight(1f)
                        .scrollingTitle()
                )
            }
            Spacer(Modifier.height(8.dp))
            val total = (now.stop - now.start).toFloat()
            val elapsed = (System.currentTimeMillis() - now.start).toFloat()
            ThinProgress(if (total > 0) elapsed / total else 0f, Modifier.fillMaxWidth())

            if (now.description.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    now.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = KanalColors.OnSurfaceMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(if (isCompactWidth) 1f else 0.72f)
                )
            }
            next?.let { next ->
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.player_next_label) + "  ",
                        style = MaterialTheme.typography.labelSmall,
                        color = KanalColors.Secondary
                    )
                    Text(
                        "${formatClock(next.start)}  ${next.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = KanalColors.OnSurfaceFaint,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .weight(1f)
                            .scrollingTitle()
                    )
                }
            }
        } else if (state.durationMs > 0) {
            var scrubbed by remember { mutableStateOf<Long?>(null) }
            val scrubbing = scrubbed ?: pendingSeekMs
            SeekBar(
                positionMs = pendingSeekMs ?: state.positionMs,
                durationMs = state.durationMs,
                onSeek = { target -> onSeekTo(target) },
                onScrub = { scrubbed = it },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            val shown = scrubbing ?: state.positionMs
            Text(
                buildString {
                    append(formatDuration(shown))
                    append(" / ")
                    append(formatDuration(state.durationMs))
                    scrubbing?.let { target ->
                        val delta = target - state.positionMs
                        val sign = if (delta >= 0) "+" else "−"
                        append("   ·   $sign${formatDuration(kotlin.math.abs(delta))}")
                    } ?: run {
                        // Not while buffering: after a seek the player is stopped
                        // but on its way, and calling that "paused" reads as if
                        // the jump had failed.
                        if (!state.playing && !state.buffering) {
                            append("   ·   ").append(stringResource(R.string.player_paused))
                        }
                    }
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (scrubbing != null) KanalColors.Accent else KanalColors.OnSurfaceMuted
            )
        }

        Spacer(Modifier.height(16.dp))
        // The one line that says how to reach everything else. Without it the
        // long press is invisible: there is nothing on screen to suggest it.
        Text(
            text = when {
                browse != null -> stringResource(R.string.player_hint_browse)
                playable.isLive -> stringResource(R.string.player_hint_live)
                else -> stringResource(R.string.player_hint_vod)
            },
            style = MaterialTheme.typography.labelSmall,
            color = KanalColors.OnSurfaceFaint
        )
    }
}

@Composable
private fun TrackPanel(
    state: PlayerUiState,
    focusRequester: FocusRequester,
    onSelect: (TrackOption) -> Unit,
    onDisableSubtitles: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(430.dp)
            .fillMaxHeight(0.92f)
            .padding(24.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(KanalColors.BackgroundElevated.copy(alpha = 0.95f))
            .padding(24.dp)
            .focusRequester(focusRequester)
            .focusGroup()
    ) {
        Text(stringResource(R.string.player_audio_subtitles), style = MaterialTheme.typography.titleLarge, color = KanalColors.OnBackground)
        Spacer(Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(stringResource(R.string.player_audio), style = MaterialTheme.typography.labelMedium, color = KanalColors.OnSurfaceFaint)
            }
            if (state.audioTracks.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.player_no_audio_tracks),
                        style = MaterialTheme.typography.bodySmall,
                        color = KanalColors.OnSurfaceFaint
                    )
                }
            }
            items(state.audioTracks, key = { "a-${it.id}" }) { option ->
                TrackRow(option) { onSelect(option) }
            }

            item {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.player_subtitles), style = MaterialTheme.typography.labelMedium, color = KanalColors.OnSurfaceFaint)
            }
            if (state.subtitleTracks.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.player_no_subtitle_tracks),
                        style = MaterialTheme.typography.bodySmall,
                        color = KanalColors.OnSurfaceFaint
                    )
                }
            }
            items(state.subtitleTracks, key = { "s-${it.id}" }) { option ->
                TrackRow(option) { onSelect(option) }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KanalButton(stringResource(R.string.player_no_subtitles), onDisableSubtitles)
            KanalButton(stringResource(R.string.common_close), onClose, tone = ButtonTone.Primary)
        }
    }
}

/**
 * The devices found on the network, and where the stream currently is.
 *
 * Drawn as an overlay inside the screen like the other sheets, so it obeys the
 * same focus rules as the rest of the player.
 */
@Composable
private fun CastSheet(
    state: PlayerUiState,
    focusRequester: FocusRequester,
    onSearch: () -> Unit,
    onPick: (CastDevice) -> Unit,
    onPickPeer: (KanalPeer) -> Unit,
    onBringBack: () -> Unit,
    onAdd: (String) -> Unit,
    onClose: () -> Unit,
    onTryRelay: () -> Unit
) {
    var address by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(KanalColors.BackgroundElevated.copy(alpha = 0.95f))
            .padding(24.dp)
            .focusGroup()
    ) {
        Text(
            stringResource(R.string.cast_title),
            style = MaterialTheme.typography.titleLarge,
            color = KanalColors.OnBackground
        )
        Spacer(Modifier.height(16.dp))

        state.castingTo?.let { name ->
            Text(
                stringResource(R.string.cast_playing_on, name),
                style = MaterialTheme.typography.titleSmall,
                color = KanalColors.Accent
            )
            if (state.castViaPhone) {
                Text(
                    stringResource(R.string.cast_via_phone),
                    style = MaterialTheme.typography.bodySmall,
                    color = KanalColors.OnSurfaceMuted
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        state.castError?.let { reason ->
            Text(
                stringResource(R.string.cast_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = KanalColors.Error
            )
            state.castHint?.let { hint ->
                Spacer(Modifier.height(6.dp))
                Text(
                    hint.resolve(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = KanalColors.OnSurfaceMuted
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                reason,
                style = MaterialTheme.typography.labelSmall,
                color = KanalColors.OnSurfaceFaint
            )
            if (state.castCanTryRelay) {
                Spacer(Modifier.height(10.dp))
                KanalButton(stringResource(R.string.cast_try_via_phone), onTryRelay, tone = ButtonTone.Primary)
            }
            Spacer(Modifier.height(12.dp))
        }

        CastDeviceList(
            peers = state.castPeers,
            devices = state.castDevices,
            searching = state.castSearching,
            pairing = state.castPairing,
            onPickPeer = onPickPeer,
            onPickDevice = onPick,
            modifier = Modifier.weight(1f)
        )

        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            KanalTextField(
                value = address,
                onValueChange = { address = it },
                label = stringResource(R.string.cast_address),
                supportingText = stringResource(R.string.cast_address_hint),
                modifier = Modifier.width(if (isCompact) 260.dp else 420.dp)
            )
            KanalButton(
                stringResource(R.string.cast_add),
                { onAdd(address) },
                enabled = address.isNotBlank() && !state.castSearching
            )
        }

        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.castingTo != null) {
                KanalButton(stringResource(R.string.cast_bring_back), onBringBack)
                KanalButton(stringResource(R.string.cast_panel_open), { CastPanelRequests.request() })
            }
            // The anchor is a button, never the address field: landing on a
            // text field throws the on-screen keyboard up over the sheet before
            // the user has even seen the list.
            KanalButton(
                stringResource(R.string.cast_search_again),
                onSearch,
                modifier = Modifier.focusRequester(focusRequester),
                enabled = !state.castSearching
            )
            KanalButton(stringResource(R.string.common_close), onClose, tone = ButtonTone.Primary)
        }
    }
}

@Composable
private fun TrackRow(option: TrackOption, onClick: () -> Unit) {
    FocusableSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (option.selected) KanalColors.SurfaceVariant else Color.Transparent,
        focusedColor = KanalColors.Accent,
        focusedScale = 1.0f
    ) { focused ->
        Text(
            text = (if (option.selected) "● " else "○ ") +
                (option.name ?: stringResource(R.string.player_track_number, option.number)) +
                option.details,
            style = MaterialTheme.typography.bodySmall,
            color = when {
                focused -> KanalColors.OnAccent
                option.selected -> KanalColors.Accent
                else -> KanalColors.OnSurfaceMuted
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

private fun nextResizeMode(current: Int): Int = when (current) {
    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
}

@Composable
private fun resizeLabel(mode: Int): String = when (mode) {
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> stringResource(R.string.player_zoom)
    AspectRatioFrameLayout.RESIZE_MODE_FILL -> stringResource(R.string.player_stretch)
    else -> stringResource(R.string.player_adjust)
}

/**
 * Bitrate, buffer and dropped frames over the picture.
 *
 * Turns "va a trompicones" into something with numbers in it. A buffer that
 * empties while the bitrate holds up is a connection that cannot keep the pace;
 * frames piling up in the dropped counter with the buffer full is a device that
 * cannot decode what it is being sent. They need very different answers, and
 * from the sofa they look identical.
 */
@Composable
private fun StatsOverlay(stats: PlaybackStats, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .padding(start = 40.dp, top = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xCC05070C))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        val lines = buildList {
            if (stats.resolution.isNotBlank()) {
                add(
                    buildString {
                        append(stats.resolution)
                        if (stats.frameRate > 0) append("  ·  %.0f fps".format(stats.frameRate))
                        if (stats.videoCodec.isNotBlank()) append("  ·  ").append(stats.videoCodec)
                    }
                )
            }
            if (stats.bitrateKbps > 0) {
                add(
                    if (stats.measuredBitrate) {
                        stringResource(R.string.player_stats_measured, stats.bitrateKbps)
                    } else {
                        "${stats.bitrateKbps} kbps"
                    }
                )
            }
            if (stats.audioCodec.isNotBlank()) {
                add("${stats.audioCodec}  ·  ${stats.audioChannels}ch")
            }
            add(stringResource(R.string.player_stats_buffer, stats.bufferedMs / 1000))
            add(stringResource(R.string.player_stats_dropped, stats.droppedFrames))
        }
        lines.forEach { line ->
            Text(
                line,
                style = MaterialTheme.typography.labelMedium,
                color = KanalColors.OnSurfaceMuted
            )
        }
    }
}

/**
 * Subtitles as chosen in the settings.
 *
 * The platform's own caption settings are ignored on purpose: on a television
 * they are buried where nobody finds them, and half the sticks ship with them
 * unset. The edge and the box are what make a subtitle readable over a bright
 * picture — size alone does not.
 */
private fun SubtitleView.applyLook(size: SubtitleSize, look: SubtitleLook) {
    setApplyEmbeddedStyles(false)
    setApplyEmbeddedFontSizes(false)
    setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, size.sp)
    val white = android.graphics.Color.WHITE
    val yellow = android.graphics.Color.rgb(255, 222, 89)
    val black = android.graphics.Color.BLACK
    setStyle(
        when (look) {
            SubtitleLook.PLAIN -> CaptionStyleCompat(
                white, android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_NONE, black, null
            )

            SubtitleLook.OUTLINED -> CaptionStyleCompat(
                white, android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE, black, null
            )

            SubtitleLook.BOXED -> CaptionStyleCompat(
                white, android.graphics.Color.argb(160, 0, 0, 0), android.graphics.Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_NONE, black, null
            )

            SubtitleLook.YELLOW -> CaptionStyleCompat(
                yellow, android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE, black, null
            )
        }
    )
}

/**
 * The composition's context is a wrapper around the activity, not the activity
 * itself, so orientation and system bars have to be reached through the chain.
 */
/** Whether the system itself follows the accelerometer. */
private fun autoRotates(context: Context): Boolean = runCatching {
    Settings.System.getInt(
        context.contentResolver,
        Settings.System.ACCELEROMETER_ROTATION
    ) == 1
}.getOrDefault(false)

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
private fun NextEpisodeCard(title: String, showHint: Boolean, onClick: () -> Unit) {
    FocusableSurface(
        onClick = onClick,
        modifier = Modifier.widthIn(max = 360.dp),
        shape = RoundedCornerShape(16.dp),
        color = KanalColors.Surface.copy(alpha = 0.94f),
        restingBorderColor = KanalColors.Accent,
        glow = false
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                Icons.Outlined.SkipNext,
                contentDescription = null,
                tint = KanalColors.Accent,
                modifier = Modifier.size(34.dp)
            )
            Column {
                Text(
                    stringResource(R.string.player_next_episode),
                    style = MaterialTheme.typography.labelMedium,
                    color = KanalColors.Accent
                )
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = KanalColors.OnBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (showHint) stringResource(R.string.player_next_episode_hint) else stringResource(R.string.player_watch_now),
                    style = MaterialTheme.typography.bodySmall,
                    color = KanalColors.OnSurfaceMuted
                )
            }
        }
    }
}
