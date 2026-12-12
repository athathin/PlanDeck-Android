package com.athathin.plandeck

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.athathin.plandeck.data.Note
import com.athathin.plandeck.data.Op
import com.athathin.plandeck.data.Repo
import com.athathin.plandeck.ui.Palette
import com.athathin.plandeck.ui.Pd
import com.athathin.plandeck.ui.PlanDeckTheme
import java.time.LocalDateTime

/** Picks the note a note widget shows (or makes a new checklist for it). */
class NoteWidgetSetup : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget))
        if (widget == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val repo = Repo.get(this)
        val notes = repo.plan.value.notes.sortedWith(compareBy<Note> { !it.pinned }.thenByDescending { it.updated })

        fun pick(id: String) {
            repo.setWidgetNote(widget, id)
            Widgets.draw(this)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget))
            finish()
        }

        setContent {
            PlanDeckTheme {
                Column(Modifier.fillMaxSize().background(Pd.Background).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) {
                    Text("Which note?", color = Pd.Text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = {
                        val n = Note(text = "Checklist\n☐ ", color = "Green", created = LocalDateTime.now().withNano(0), updated = LocalDateTime.now().withNano(0))
                        repo.change(Op("putNote", note = n))
                        pick(n.id)
                    }) { Text("+  A new checklist") }
                    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(notes, key = { it.id }) { n ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(Palette.tintColor(n.color))
                                       .clickable { pick(n.id) }.padding(14.dp)) {
                                Text(n.title, color = Pd.Text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (n.body.isNotEmpty()) Text(n.body, color = Pd.Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (notes.isEmpty()) Box(Modifier.fillMaxWidth().padding(top = 24.dp)) { Text("No notes yet: make a new checklist above.", color = Pd.Muted) }
                }
            }
        }
    }
}
