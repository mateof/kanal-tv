package com.mateof.kanal.data.model

import kotlinx.serialization.Serializable

const val MAIN_PROFILE = "main"

@Serializable
data class Profile(
    val id: String,
    val name: String = "",
    val color: Int = 0,
    val kids: Boolean = false
) {
    val isMain: Boolean get() = id == MAIN_PROFILE
}

@Serializable
data class TrackChoice(
    val audio: String = "",
    val subtitle: String = "",
    val subtitlesOff: Boolean = false
)
