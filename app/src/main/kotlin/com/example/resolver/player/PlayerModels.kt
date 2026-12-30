package com.example.resolver.player

data class Song(
    val id: String,
    val title: String,
    val artistLine: String = "",
    val artworkUrl: String? = null,
)

data class MusicItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
)

data class Shelf(
    val title: String,
    val items: List<MusicItem>,
)
