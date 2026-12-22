package com.mateof.kanal.ui.screens.search

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import com.mateof.kanal.ui.components.KanalButton
import com.mateof.kanal.ui.actions.WithChannelActions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.compose.ui.res.stringResource
import com.mateof.kanal.R
import com.mateof.kanal.data.prefs.AppPreferences
import com.mateof.kanal.data.repo.ContentRepository
import com.mateof.kanal.data.repo.SearchResults
import com.mateof.kanal.ui.components.ChannelCard
import com.mateof.kanal.ui.components.MessageState
import com.mateof.kanal.ui.components.PosterCard
import com.mateof.kanal.ui.components.SearchField
import com.mateof.kanal.ui.contentInset
import com.mateof.kanal.ui.screens.home.CardRow
import com.mateof.kanal.ui.theme.KanalColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

object SearchLaunch {
    val pending = MutableStateFlow<Pair<String, Boolean>?>(null)
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val prefs: AppPreferences,
    private val content: ContentRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow(SearchResults())
    val results: StateFlow<SearchResults> = _results.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private var job: Job? = null

    /** Debounced: on a remote every keystroke is a laborious D-pad journey. */
    fun onQueryChange(value: String) {
        _query.value = value
        job?.cancel()
        if (value.trim().length < 2) {
            _results.value = SearchResults()
            _searching.value = false
            return
        }
        job = viewModelScope.launch {
            delay(300)
            _searching.value = true
            val source = prefs.activeSource.first()
            _results.value = if (source == null) SearchResults() else content.search(source.id, value)
            _searching.value = false
        }
    }
}

@Composable
fun SearchScreen(
    onOpenChannel: (String) -> Unit,
    onOpenMovie: (String) -> Unit,
    onOpenSeries: (String) -> Unit
) {
    val vm: SearchViewModel = hiltViewModel()
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val voiceIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }
    val canListen = remember { context.packageManager.queryIntentActivities(voiceIntent, 0).isNotEmpty() }
    val listen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(vm::onQueryChange)
    }
    val startListening = {
        runCatching { listen.launch(Intent(voiceIntent).putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(R.string.search_voice_prompt))) }
        Unit
    }
    val launch by SearchLaunch.pending.collectAsStateWithLifecycle()
    LaunchedEffect(launch) {
        val (text, voice) = launch ?: return@LaunchedEffect
        SearchLaunch.pending.value = null
        if (text.isNotBlank()) vm.onQueryChange(text)
        if (voice && canListen) startListening()
    }

    WithChannelActions { onChannelActions ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 32.dp, bottom = 60.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            item {
                Column(Modifier.padding(start = contentInset, end = contentInset)) {
                    Text(stringResource(R.string.nav_search), style = MaterialTheme.typography.headlineMedium, color = KanalColors.OnBackground)
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SearchField(
                            value = query,
                            onValueChange = vm::onQueryChange,
                            placeholder = stringResource(R.string.search_hint),
                            modifier = Modifier.fillMaxWidth(if (canListen) 0.55f else 0.6f)
                        )
                        if (canListen) {
                            Spacer(Modifier.width(14.dp))
                            KanalButton(
                                text = stringResource(R.string.search_voice),
                                onClick = startListening,
                                icon = Icons.Outlined.Mic
                            )
                        }
                    }
                    if (searching) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.search_searching),
                            style = MaterialTheme.typography.labelMedium,
                            color = KanalColors.OnSurfaceFaint
                        )
                    } else if (query.trim().length >= 2) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            pluralStringResource(R.plurals.count_results, results.total, results.total),
                            style = MaterialTheme.typography.labelMedium,
                            color = KanalColors.OnSurfaceFaint
                        )
                    }
                }
            }

            if (query.trim().length < 2) {
                item {
                    MessageState(
                        title = stringResource(R.string.search_min_letters),
                        description = stringResource(R.string.search_help),
                        icon = Icons.Outlined.Search,
                        modifier = Modifier.height(340.dp)
                    )
                }
            } else if (results.isEmpty && !searching) {
                item {
                    MessageState(
                        title = stringResource(R.string.search_no_results),
                        description = stringResource(R.string.search_try_other),
                        icon = Icons.Outlined.Search,
                        modifier = Modifier.height(340.dp)
                    )
                }
            }

            if (results.channels.isNotEmpty()) {
                item {
                    CardRow(title = stringResource(R.string.common_channels), trailing = "${results.channels.size}") {
                        items(results.channels, key = { it.streamId }) { channel ->
                            ChannelCard(
                                name = channel.name,
                                logoUrl = channel.logo,
                                number = channel.number,
                                onClick = { onOpenChannel(channel.streamId) },
                                onLongClick = { onChannelActions(channel.streamId, channel.name) }
                            )
                        }
                    }
                }
            }
            if (results.movies.isNotEmpty()) {
                item {
                    CardRow(title = stringResource(R.string.common_movies), trailing = "${results.movies.size}") {
                        items(results.movies, key = { it.streamId }) { movie ->
                            PosterCard(
                                title = movie.name,
                                imageUrl = movie.cover,
                                subtitle = movie.categoryName,
                                rating = movie.rating,
                                onClick = { onOpenMovie(movie.streamId) }
                            )
                        }
                    }
                }
            }
            if (results.series.isNotEmpty()) {
                item {
                    CardRow(title = stringResource(R.string.common_series), trailing = "${results.series.size}") {
                        items(results.series, key = { it.seriesId }) { serie ->
                            PosterCard(
                                title = serie.name,
                                imageUrl = serie.cover,
                                subtitle = serie.categoryName,
                                rating = serie.rating,
                                onClick = { onOpenSeries(serie.seriesId) }
                            )
                        }
                    }
                }
            }
        }
    }
}
