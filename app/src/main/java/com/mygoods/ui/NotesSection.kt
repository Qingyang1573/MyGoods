package com.mygoods.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mygoods.core.*

/** A piece with the number shown in its batch and a label that tells pieces apart. */
internal data class NoteTarget(val piece: Piece, val label: String)

/** Notes use the existing per-piece note, so they are already in backups, CSV and search. */
internal fun Inventory.noteTargets(batches: List<Batch>): List<NoteTarget> =
    batches.flatMap { batch ->
        units(batch.id).mapIndexed { index, piece ->
            NoteTarget(
                piece,
                listOfNotNull(
                        if (batches.size > 1) "${displayDate(batch.acquired)} 批" else null,
                        "第 ${index + 1} 件",
                        piece.status.label,
                    )
                    .joinToString(" · "),
            )
        }
    }

/** Feelings usually come from the piece in use, then the next one to open, then the last used. */
internal fun List<NoteTarget>.preferred(): NoteTarget? =
    filter { it.piece.status == Status.ACTIVE }.maxByOrNull { it.piece.activated.orEmpty() }
        ?: firstOrNull { it.piece.status == Status.STOCK }
        ?: filter { it.piece.status == Status.OUT }.maxByOrNull { it.piece.exited.orEmpty() }

internal fun GoodsViewModel.saveNote(pieceId: String, note: String, done: () -> Unit) =
    change("备注已保存", done) { current ->
        val stored = current.pieces.first { it.id == pieceId }
        if (stored.note == note.trim()) current
        else Rules.editPieces(current, listOf(stored.copy(note = note.trim())), "更新备注")
    }

@Composable
internal fun NotesSection(
    targets: List<NoteTarget>,
    batches: List<Batch>,
    write: () -> Unit,
    edit: (String) -> Unit,
    editBatch: (String) -> Unit,
) {
    val pieceNotes = targets.filter { it.piece.note.isNotBlank() }
    val batchNotes = batches.filter { it.note.isNotBlank() }
    var showAll by rememberSaveable { mutableStateOf(false) }
    ContentCard(padding = PaddingValues(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
        SectionTitle("备注") {
            FilledTonalButton(
                onClick = write,
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.heightIn(min = 40.dp),
            ) {
                Icon(Icons.Outlined.EditNote, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("写备注")
            }
        }
        val entries =
            pieceNotes.map { Triple(it.label, it.piece.note) { edit(it.piece.id) } } +
                batchNotes.map { b ->
                    Triple("批次备注 · ${displayDate(b.acquired)}", b.note) { editBatch(b.id) }
                }
        val shown = if (showAll) entries else entries.take(3)
        shown.forEach { (label, note, open) ->
            Column(
                Modifier.fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button, onClickLabel = "编辑备注", onClick = open)
                    .padding(vertical = 6.dp)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Hint(label)
                Text(
                    note,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (showAll) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (entries.size > 3)
            ExpanderRow(
                if (showAll) "收起" else "查看全部 ${entries.size} 条",
                showAll,
                { showAll = !showAll },
            )
    }
}

/**
 * Free-text note editor. With [targets] the user may move between pieces; otherwise it edits the
 * fixed [initial] piece. Switching loads the chosen piece's note.
 */
@Composable
internal fun NoteDialog(
    initial: String,
    targets: List<NoteTarget>,
    pickable: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (pieceId: String, note: String) -> Unit,
) {
    var targetId by rememberSaveable { mutableStateOf(initial) }
    val target = targets.firstOrNull { it.piece.id == targetId } ?: return
    var text by rememberSaveable(targetId) { mutableStateOf(target.piece.note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (target.piece.note.isBlank()) "写备注" else "编辑备注") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Large batches would make an unusable list; offer pieces that matter for notes.
                val offered =
                    (listOf(target) +
                            targets
                                .filter {
                                    it.piece.status == Status.ACTIVE || it.piece.note.isNotBlank()
                                }
                                .take(36) +
                            targets.filter { it.piece.status == Status.STOCK }.take(3) +
                            targets.filter { it.piece.status == Status.OUT }.takeLast(3))
                        .map { it.piece.id }
                        .toSet()
                val options = targets.filter { it.piece.id in offered }
                if (pickable && options.size > 1)
                    Choice(
                        "记在",
                        target.label,
                        options.map { it.label },
                        { label -> targetId = options.first { it.label == label }.piece.id },
                    )
                else Hint(target.label)
                Field("使用感受", text, { text = it }, lines = 5, hint = "比如气味、起泡、肤感、是否回购")
                Hint("只记在这一件上，其他物品不变。可在首页搜索备注里的文字。")
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(target.piece.id, text) },
                enabled = !busy && text.trim() != target.piece.note,
            ) {
                Text("保存", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        shape = MaterialTheme.shapes.extraLarge,
    )
}

@Composable
internal fun WriteNoteChip(write: () -> Unit) {
    Row(
        Modifier.clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(role = Role.Button, onClick = write)
            .padding(start = 8.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            Icons.Outlined.EditNote,
            null,
            Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
            "写备注",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
internal fun PieceNote(note: String, edit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClickLabel = "编辑备注", onClick = edit)
            .heightIn(min = 40.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (note.isBlank()) {
            Icon(
                Icons.Outlined.EditNote,
                null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                "添加备注",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Text(
                "备注",
                Modifier.width(76.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(note, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Icon(
                Icons.Outlined.EditNote,
                "编辑备注",
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
        }
    }
}
