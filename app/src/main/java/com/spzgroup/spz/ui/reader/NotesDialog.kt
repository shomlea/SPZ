package com.spzgroup.spz.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.spzgroup.spz.data.Note

// Learning mode: write a note for the current page or chapter, and see all notes of the book.
// Tapping a note jumps to its page or chapter.
@Composable
fun NotesDialog(
    notes: List<Note>,
    currentPosition: Long,
    positionLabel: (Long) -> String, // e.g. 2 -> "Page 3"
    onAdd: (String) -> Unit,
    onDelete: (Note) -> Unit,
    onJump: (Note) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Note for ${positionLabel(currentPosition).lowercase()}") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (notes.isEmpty()) {
                    Text("No notes yet. Write down an idea you want to remember.")
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        notes.forEach { note ->
                            NoteRow(note, positionLabel(note.position), onJump, onDelete)
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onAdd(text)
                    text = "" // ready for the next note
                },
                enabled = text.isNotBlank()
            ) {
                Text("Add note")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun NoteRow(note: Note, label: String, onJump: (Note) -> Unit, onDelete: (Note) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable { onJump(note) }
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(note.text)
        }
        TextButton(onClick = { onDelete(note) }) { Text("Delete") }
    }
}