package com.readroid.reconstructed

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class LibraryHistoryEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val type: String,
    val itemId: String,
    val itemTitle: String,
    val timestamp: Long = System.currentTimeMillis(),
    val details: String? = null
)

class LibraryRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("reconstructed_library", Context.MODE_PRIVATE)
    private val itemsKey = "library_items"
    private val historyKey = "library_history"
    private val sortOrderKey = "library_sort_order"
    private val darkThemeKey = "library_dark_theme"

    fun getDarkTheme(): Boolean = prefs.getBoolean(darkThemeKey, false)

    fun saveDarkTheme(enabled: Boolean) {
        prefs.edit().putBoolean(darkThemeKey, enabled).apply()
    }

    fun getSortOrder(): LibrarySortOrder {
        val ordinal = prefs.getInt(sortOrderKey, LibrarySortOrder.Title.ordinal)
        return LibrarySortOrder.values().firstOrNull { it.ordinal == ordinal } ?: LibrarySortOrder.Title
    }

    suspend fun saveSortOrder(order: LibrarySortOrder) {
        prefs.edit().putInt(sortOrderKey, order.ordinal).apply()
    }

    fun getItems(): List<LibraryItem> {
        val raw = prefs.getString(itemsKey, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.getJSONObject(index)
                LibraryItem(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    author = obj.optString("author", ""),
                    description = obj.optString("description", ""),
                    category = obj.optString("category", ""),
                    addedAt = obj.optLong("addedAt", System.currentTimeMillis()),
                    isFavorite = obj.optBoolean("isFavorite", false)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun getSortedItems(order: LibrarySortOrder): List<LibraryItem> {
        return getItems().sortedWith(compareBy(order))
    }

    private fun compareBy(order: LibrarySortOrder): Comparator<LibraryItem> = when (order) {
        LibrarySortOrder.Title -> compareBy({ it.title.lowercase() })
        LibrarySortOrder.Author -> compareBy({ it.author.lowercase() })
        LibrarySortOrder.AddedAt -> compareByDescending({ it.addedAt })
        LibrarySortOrder.Favorite -> compareByDescending<LibraryItem> { it.isFavorite }.thenBy { it.title.lowercase() }
    }

    suspend fun saveItems(items: List<LibraryItem>) {
        val array = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("title", item.title)
            obj.put("author", item.author)
            obj.put("description", item.description)
            obj.put("category", item.category)
            obj.put("addedAt", item.addedAt)
            obj.put("isFavorite", item.isFavorite)
            array.put(obj)
        }
        prefs.edit().putString(itemsKey, array.toString()).apply()
    }

    suspend fun addItem(item: LibraryItem) {
        val current = getItems()
        saveItems((current + item).distinctBy { it.id })
        recordAdd(item)
    }

    suspend fun removeItem(id: String) {
        val current = getItems()
        val item = current.firstOrNull { it.id == id } ?: return
        saveItems(current.filter { it.id != id })
        recordRemove(item)
    }

    suspend fun toggleFavorite(id: String) {
        val current = getItems()
        val item = current.firstOrNull { it.id == id } ?: return
        saveItems(current.map { if (it.id == id) it.copy(isFavorite = !item.isFavorite) else it })
    }

    fun getItemById(id: String): LibraryItem? {
        return getItems().firstOrNull { it.id == id }
    }

    suspend fun editItem(updatedItem: LibraryItem) {
        val current = getItems()
        val existing = current.firstOrNull { it.id == updatedItem.id } ?: return
        saveItems(current.map { if (it.id == updatedItem.id) updatedItem else it })
        recordEdit(existing, updatedItem)
    }

    fun recordView(item: LibraryItem) {
        val history = getHistory()
        val entry = LibraryHistoryEntry(type = "VIEW", itemId = item.id, itemTitle = item.title)
        saveHistory(history + entry)
    }

    private fun recordAdd(item: LibraryItem) {
        val history = getHistory()
        val entry = LibraryHistoryEntry(type = "ADD", itemId = item.id, itemTitle = item.title)
        saveHistory(history + entry)
    }

    private fun recordEdit(oldItem: LibraryItem, newItem: LibraryItem) {
        val history = getHistory()
        val details = "de '${oldItem.title}' para '${newItem.title}'"
        val entry = LibraryHistoryEntry(type = "EDIT", itemId = newItem.id, itemTitle = newItem.title, details = details)
        saveHistory(history + entry)
    }

    private fun recordRemove(item: LibraryItem) {
        val history = getHistory()
        val entry = LibraryHistoryEntry(type = "REMOVE", itemId = item.id, itemTitle = item.title)
        saveHistory(history + entry)
    }

    fun getHistory(): List<LibraryHistoryEntry> {
        val raw = prefs.getString(historyKey, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.getJSONObject(index)
                LibraryHistoryEntry(
                    id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                    type = obj.getString("type"),
                    itemId = obj.getString("itemId"),
                    itemTitle = obj.getString("itemTitle"),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    details = obj.optString("details", "").takeIf { it.isNotEmpty() }
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveHistory(history: List<LibraryHistoryEntry>) {
        val array = JSONArray()
        history.forEach { entry ->
            val obj = JSONObject()
            obj.put("id", entry.id)
            obj.put("type", entry.type)
            obj.put("itemId", entry.itemId)
            obj.put("itemTitle", entry.itemTitle)
            obj.put("timestamp", entry.timestamp)
            obj.put("details", entry.details ?: "")
            array.put(obj)
        }
        prefs.edit().putString(historyKey, array.toString()).apply()
    }
}
