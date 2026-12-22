package com.mateof.kanal.ui.screens.profiles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mateof.kanal.R
import com.mateof.kanal.data.model.Profile
import com.mateof.kanal.data.prefs.AppPreferences
import com.mateof.kanal.ui.components.FocusableSurface
import com.mateof.kanal.ui.screens.settings.PinPrompt
import com.mateof.kanal.ui.theme.KanalColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

val PROFILE_COLORS = listOf(
    Color(0xFF35E0C8),
    Color(0xFFFFC145),
    Color(0xFFB9A2FF),
    Color(0xFFFF8A73),
    Color(0xFF7EE787),
    Color(0xFF4FC3F7)
)

fun profileColor(profile: Profile): Color = PROFILE_COLORS[profile.color.mod(PROFILE_COLORS.size)]

@Composable
fun profileName(profile: Profile): String =
    profile.name.ifBlank { if (profile.isMain) stringResource(R.string.profile_main) else "?" }

@HiltViewModel
class ProfilesViewModel @Inject constructor(
    private val prefs: AppPreferences
) : ViewModel() {
    val profiles: StateFlow<List<Profile>> = prefs.profiles
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val active: StateFlow<Profile?> = prefs.activeProfile
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _askingPin = MutableStateFlow<Profile?>(null)
    val askingPin: StateFlow<Profile?> = _askingPin.asStateFlow()

    private val _chosen = MutableStateFlow(false)
    val chosen: StateFlow<Boolean> = _chosen.asStateFlow()

    fun choose(profile: Profile) = viewModelScope.launch {
        val current = prefs.activeProfile.first()
        if (current.kids && !profile.kids && prefs.hasParentalPin.first()) {
            _askingPin.value = profile
            return@launch
        }
        prefs.setActiveProfile(profile.id)
        _chosen.value = true
    }

    fun submitPin(pin: String) = viewModelScope.launch {
        val target = _askingPin.value ?: return@launch
        if (prefs.parentalPinAccepts(pin)) {
            _askingPin.value = null
            prefs.setActiveProfile(target.id)
            _chosen.value = true
        }
    }

    fun dismissPin() {
        _askingPin.value = null
    }
}

@Composable
fun ProfilesScreen(startup: Boolean, onDone: () -> Unit) {
    val vm: ProfilesViewModel = hiltViewModel()
    val profiles by vm.profiles.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val asking by vm.askingPin.collectAsStateWithLifecycle()
    val chosen by vm.chosen.collectAsStateWithLifecycle()
    val first = remember { FocusRequester() }

    LaunchedEffect(chosen) { if (chosen) onDone() }
    if (!startup) BackHandler { onDone() }
    LaunchedEffect(active?.id, profiles.size) {
        if (profiles.isEmpty() || active == null) return@LaunchedEffect
        repeat(12) {
            if (runCatching { first.requestFocus() }.isSuccess) return@LaunchedEffect
            delay(40)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 48.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                stringResource(R.string.profiles_who),
                style = MaterialTheme.typography.displaySmall,
                color = KanalColors.OnBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(36.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                profiles.forEach { profile ->
                    ProfileTile(
                        profile = profile,
                        selected = profile.id == active?.id,
                        modifier = if (profile.id == active?.id) Modifier.focusRequester(first) else Modifier,
                        onClick = { vm.choose(profile) }
                    )
                }
            }
        }
        asking?.let {
            PinPrompt(onSubmit = vm::submitPin, onDismiss = vm::dismissPin)
        }
    }
}

@Composable
private fun ProfileTile(profile: Profile, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = profileColor(profile)
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.width(150.dp),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        focusedColor = KanalColors.Surface,
        focusBorderColor = color,
        restingBorderColor = if (selected) color.copy(alpha = 0.6f) else Color.Transparent,
        focusedScale = 1.08f
    ) { focused ->
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ProfileAvatar(profile, 96.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                profileName(profile),
                style = MaterialTheme.typography.titleMedium,
                color = if (focused) color else KanalColors.OnBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (profile.kids) {
                Text(
                    stringResource(R.string.profile_kids),
                    style = MaterialTheme.typography.labelSmall,
                    color = KanalColors.OnSurfaceMuted
                )
            }
        }
    }
}

@Composable
fun ProfileAvatar(profile: Profile, size: Dp) {
    val color = profileColor(profile)
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
    ) {
        if (profile.kids) {
            Icon(Icons.Outlined.ChildCare, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.5f))
        } else {
            Text(
                profileName(profile).take(1).uppercase(),
                style = if (size > 60.dp) MaterialTheme.typography.displayMedium else MaterialTheme.typography.titleLarge,
                color = color
            )
        }
    }
}
