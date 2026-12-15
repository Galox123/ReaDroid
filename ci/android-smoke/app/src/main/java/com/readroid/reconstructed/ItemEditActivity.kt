package com.readroid.reconstructed

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold

class ItemEditActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Scaffold {
                    ItemEditScreen(
                        repository = LibraryRepository(this@ItemEditActivity),
                        itemId = intent.getStringExtra("ITEM_ID") ?: "",
                        onDismiss = { finish() }
                    )
                }
            }
        }
    }

    override fun onBackPressed() {
        val intent = Intent().apply {
            putExtra("EDITED_ITEM_ID", intent.getStringExtra("ITEM_ID") ?: "")
        }
        setResult(RESULT_OK, intent)
        super.onBackPressed()
    }
}
