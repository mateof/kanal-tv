package com.mateof.kanal.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mateof.kanal.R
import com.mateof.kanal.core.formatDayAndClock
import com.mateof.kanal.data.sync.CabazoSync
import com.mateof.kanal.data.sync.Pairing
import com.mateof.kanal.ui.components.ButtonTone
import com.mateof.kanal.ui.components.KanalButton
import com.mateof.kanal.ui.components.KanalTextField
import com.mateof.kanal.ui.isCompact
import com.mateof.kanal.ui.theme.KanalColors
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class CabazoViewModel @Inject constructor(private val sync: CabazoSync) : ViewModel() {
    val status = sync.status

    fun link(server: String) = sync.startPairing(server)
    fun cancel() = sync.cancelPairing()
    fun syncNow() = sync.syncNow()
    fun unlink() = sync.unlink()
}

/** Ajustes → Sincronización: link this device to a Cabazo server, or see how it is going. */
@Composable
fun CabazoSyncPanel(vm: CabazoViewModel) {
    val status by vm.status.collectAsStateWithLifecycle()
    val snap = status.snapshot
    val link = snap?.link
    var serverDraft by remember(snap?.server) { mutableStateOf(snap?.server.orEmpty()) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            stringResource(R.string.cabazo_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = KanalColors.OnSurfaceMuted
        )

        if (link == null) {
            when (val pairing = status.pairing) {
                is Pairing.Waiting -> CodeCard(pairing, onCancel = vm::cancel)
                else -> {
                    KanalTextField(
                        value = serverDraft,
                        onValueChange = { serverDraft = it },
                        label = stringResource(R.string.cabazo_server),
                        placeholder = "http://nas.local:8090",
                        supportingText = stringResource(R.string.cabazo_server_hint),
                        keyboardType = KeyboardType.Uri,
                        modifier = if (isCompact) Modifier.fillMaxWidth() else Modifier.width(560.dp)
                    )
                    if (pairing is Pairing.Failed) {
                        Text(pairingError(pairing.error), style = MaterialTheme.typography.bodyMedium, color = KanalColors.Warning)
                    }
                    KanalButton(
                        text = stringResource(if (pairing is Pairing.Requesting) R.string.cabazo_requesting else R.string.cabazo_link),
                        onClick = { vm.link(serverDraft) },
                        icon = Icons.Outlined.CloudSync,
                        tone = ButtonTone.Primary,
                        enabled = serverDraft.isNotBlank() && pairing !is Pairing.Requesting
                    )
                }
            }
            return@Column
        }

        Column(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(KanalColors.BackgroundElevated)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                stringResource(R.string.cabazo_linked, link.userName),
                style = MaterialTheme.typography.titleMedium,
                color = KanalColors.OnBackground
            )
            Text(
                stringResource(R.string.cabazo_database, link.databaseName, link.projectName),
                style = MaterialTheme.typography.bodyMedium,
                color = KanalColors.OnSurfaceMuted
            )
            Text(link.server, style = MaterialTheme.typography.bodySmall, color = KanalColors.OnSurfaceFaint)
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    status.syncing -> stringResource(R.string.cabazo_syncing)
                    snap.lastSyncAt > 0 -> stringResource(R.string.cabazo_last_sync, formatDayAndClock(snap.lastSyncAt))
                    else -> stringResource(R.string.cabazo_never)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = KanalColors.OnBackground
            )
            if (status.pending > 0) {
                Text(
                    stringResource(R.string.cabazo_pending, status.pending),
                    style = MaterialTheme.typography.bodySmall,
                    color = KanalColors.OnSurfaceMuted
                )
            }
            snap.lastError?.let { error ->
                Text(syncError(error), style = MaterialTheme.typography.bodyMedium, color = KanalColors.Warning)
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            KanalButton(
                stringResource(R.string.cabazo_sync_now),
                vm::syncNow,
                icon = Icons.Outlined.CloudSync,
                tone = ButtonTone.Primary,
                enabled = !status.syncing
            )
            KanalButton(stringResource(R.string.cabazo_unlink), vm::unlink, icon = Icons.Outlined.LinkOff, tone = ButtonTone.Danger)
        }
    }
}

@Composable
private fun CodeCard(pairing: Pairing.Waiting, onCancel: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(KanalColors.BackgroundElevated)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(stringResource(R.string.cabazo_code_title), style = MaterialTheme.typography.titleMedium, color = KanalColors.OnBackground)
        Text(
            pairing.code.userCode,
            fontSize = 44.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 4.sp,
            color = KanalColors.Accent
        )
        Text(
            stringResource(R.string.cabazo_code_open, pairing.code.verificationUriComplete),
            style = MaterialTheme.typography.bodyMedium,
            color = KanalColors.OnSurfaceMuted
        )
        Text(stringResource(R.string.cabazo_waiting), style = MaterialTheme.typography.bodySmall, color = KanalColors.OnSurfaceFaint)
        KanalButton(stringResource(R.string.common_cancel), onCancel)
    }
}

@Composable
private fun pairingError(code: String): String = when (code) {
    "invalid_url" -> stringResource(R.string.cabazo_error_invalid_url)
    "offline" -> stringResource(R.string.cabazo_error_offline)
    "expired_token" -> stringResource(R.string.cabazo_error_expired)
    "access_denied" -> stringResource(R.string.cabazo_error_denied)
    else -> stringResource(R.string.cabazo_error_generic, code)
}

@Composable
private fun syncError(code: String): String = when {
    code == "offline" -> stringResource(R.string.cabazo_error_offline)
    code == "unauthorized" -> stringResource(R.string.cabazo_error_unauthorized)
    code == "schema_pending" -> stringResource(R.string.cabazo_error_schema_pending)
    code.startsWith("rejected:") -> stringResource(R.string.cabazo_error_rejected, code.substringAfter(':').toIntOrNull() ?: 0)
    code.startsWith("server:") -> stringResource(R.string.cabazo_error_server, code.substringAfter(':'))
    else -> stringResource(R.string.cabazo_error_generic, code.substringAfter(':'))
}
