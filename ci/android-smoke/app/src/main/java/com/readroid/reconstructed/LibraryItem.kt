package com.readroid.reconstructed

data class LibraryItem(
    val id: String,
    val title: String,
    val author: String = "",
    val description: String = "",
    val category: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false
)
