package com.mateof.kanal.ui.screens.detail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mateof.kanal.R
import com.mateof.kanal.data.model.ContentKind
import com.mateof.kanal.data.tmdb.SimilarItem
import com.mateof.kanal.data.tmdb.TmdbPerson
import com.mateof.kanal.ui.components.ArtworkImage
import com.mateof.kanal.ui.components.FocusableSurface
import com.mateof.kanal.ui.theme.KanalColors

@Composable
internal fun SectionHeading(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 2.dp)) {
        Box(
            Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(KanalColors.Accent)
        )
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = KanalColors.OnBackground)
    }
}

@Composable
internal fun CastRow(people: List<TmdbPerson>) {
    if (people.isEmpty()) return
    Column {
        SectionHeading(stringResource(R.string.detail_cast_heading))
        Spacer(Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
        ) {
            items(people, key = { it.name + it.role }) { person ->
                FocusableSurface(
                    onClick = {},
                    modifier = Modifier.width(104.dp),
                    color = KanalColors.Surface.copy(alpha = 0.6f),
                    focusedScale = 1.05f,
                    glow = false
                ) { focused ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(KanalColors.SurfaceVariant)
                        ) {
                            ArtworkImage(person.photo, "", Icons.Outlined.Person)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            person.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (focused) KanalColors.Accent else KanalColors.OnBackground,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (person.role.isNotBlank()) {
                            Text(
                                person.role,
                                style = MaterialTheme.typography.labelSmall,
                                color = KanalColors.OnSurfaceFaint,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SimilarRow(items: List<SimilarItem>, onOpen: (ContentKind, String) -> Unit) {
    if (items.isEmpty()) return
    Column {
        SectionHeading(stringResource(R.string.detail_similar_heading))
        Spacer(Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
        ) {
            items(items, key = { "${it.kind}:${it.id}" }) { item ->
                FocusableSurface(
                    onClick = { onOpen(item.kind, item.id) },
                    modifier = Modifier.width(112.dp),
                    color = KanalColors.BackgroundElevated,
                    focusedColor = KanalColors.BackgroundElevated
                ) { focused ->
                    Column {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                        ) {
                            ArtworkImage(item.cover, item.title, Icons.Outlined.Movie)
                        }
                        Text(
                            item.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (focused) KanalColors.Accent else KanalColors.OnBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}

internal fun openTrailer(context: Context, key: String) {
    val app = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$key")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$key")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(app)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(web)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.detail_trailer_missing, Toast.LENGTH_LONG).show()
        }
    }
}
