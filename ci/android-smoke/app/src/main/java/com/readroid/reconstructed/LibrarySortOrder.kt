package com.readroid.reconstructed

enum class LibrarySortOrder {
    Title,
    Author,
    AddedAt,
    Favorite
}

private val LibrarySortOrder.label: String
    get() = when (this) {
        LibrarySortOrder.Title -> "Título"
        LibrarySortOrder.Author -> "Autor"
        LibrarySortOrder.AddedAt -> "Data de adição"
        LibrarySortOrder.Favorite -> "Favoritos"
    }
