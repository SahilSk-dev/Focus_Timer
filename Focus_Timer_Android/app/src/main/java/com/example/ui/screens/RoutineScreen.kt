package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RoutineMode
import com.example.data.model.RoutineSlot
import com.example.ui.theme.BgDark
import com.example.ui.theme.DangerRed
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldDark
import com.example.ui.theme.GoldGradientBrush
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LineBorder
import com.example.ui.theme.PanelDark
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextDim
import com.example.ui.theme.TextPrimary
import com.example.viewmodel.FocusViewModel
import java.util.UUID

@Composable
fun RoutineScreen(
    viewModel: FocusViewModel,
    onStartFocusFromRoutine: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeMode by viewModel.routineMode.collectAsState()
    val isTodayHoliday by viewModel.isTodayHoliday.collectAsState()
    val alarmsEnabled by viewModel.routineAlarmsEnabled.collectAsState()
    val allSlots by viewModel.routineSlots.collectAsState()
    val subjects by viewModel.allSubjects.collectAsState()

    var viewingMode by remember(activeMode) { mutableStateOf(activeMode) }
    val nextAlarmLabel = remember(allSlots, activeMode, alarmsEnabled, isTodayHoliday) {
        viewModel.getNextRoutineAlarmSummary()
    }
    val isSundayToday = remember(activeMode) {
        java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SUNDAY
    }

    val modeSlots = remember(allSlots, viewingMode) {
        allSlots.filter { it.mode == viewingMode }.sortedBy { it.totalMinutesOfDay }
    }

    var editingSlot by remember { mutableStateOf<RoutineSlot?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Daily Routine",
                        style = TextStyle(
                            brush = GoldGradientBrush,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (alarmsEnabled) SuccessGreen.copy(alpha = 0.16f) else PanelElevated,
                        border = BorderStroke(
                            1.dp,
                            if (alarmsEnabled) SuccessGreen.copy(alpha = 0.55f) else LineBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (alarmsEnabled) SuccessGreen else TextDim)
                            )
                            Text(
                                text = activeMode.label,
                                color = if (alarmsEnabled) SuccessGreen else TextDim,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Text(
                    text = nextAlarmLabel,
                    color = TextDim,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Restore Default Routine",
                        tint = TextDim,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Surface(
                    onClick = {
                        isCreatingNew = true
                        editingSlot = RoutineSlot(
                            id = "custom_${UUID.randomUUID().toString().take(8)}",
                            mode = viewingMode,
                            hour = 6,
                            minute = 0,
                            endTimeLabel = "07:00 AM",
                            title = "",
                            note = "",
                            subjectTag = null,
                            durationMinutes = 60,
                            enabled = true,
                            alarmRequestCode = viewModel.routineRepository.nextRequestCode()
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = GoldBright
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = BgDark,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Add",
                            color = BgDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = LineBorder.copy(alpha = 0.6f))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Master Alarm & Today Mode Card
            Surface(
                color = PanelDark,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, LineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PanelElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Alarm,
                                    contentDescription = null,
                                    tint = if (alarmsEnabled) GoldBright else TextDim,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Routine Alarms",
                                    color = TextPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (alarmsEnabled) "Active: ${activeMode.label} · Rings until stopped" else "All routine alarms paused",
                                    color = TextDim,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Switch(
                            checked = alarmsEnabled,
                            onCheckedChange = { viewModel.toggleRoutineAlarms() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = BgDark,
                                checkedTrackColor = GoldAccent
                            )
                        )
                    }

                    HorizontalDivider(color = LineBorder.copy(alpha = 0.5f))

                    if (isSundayToday) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Today is Sunday · Auto Sunday Revision active",
                                color = SuccessGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setTodayHoliday(!isTodayHoliday) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Today is Holiday",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (isTodayHoliday) "Holiday alarms active today only" else "Off = School Day (auto-resets tomorrow)",
                                    color = TextDim,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = isTodayHoliday,
                                onCheckedChange = { viewModel.setTodayHoliday(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = BgDark,
                                    checkedTrackColor = SuccessGreen
                                )
                            )
                        }
                    }
                }
            }

            // Mode Preview/Edit Selector (School Day | Holiday | Sunday)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = PanelDark,
                border = BorderStroke(1.dp, LineBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    RoutineMode.entries.forEach { mode ->
                        val isViewing = viewingMode == mode
                        val isActiveToday = activeMode == mode
                        val bg by animateColorAsState(
                            targetValue = if (isViewing) GoldBright else PanelElevated,
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            label = "mode_bg_${mode.id}"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (isViewing) BgDark else TextDim,
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            label = "mode_fg_${mode.id}"
                        )
                        Surface(
                            onClick = { viewingMode = mode },
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = bg,
                            border = if (isViewing) null else BorderStroke(1.dp, LineBorder)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isActiveToday) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (isViewing) BgDark else SuccessGreen)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                }
                                Text(
                                    text = mode.label,
                                    color = fg,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isViewing) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // Routine Slots Timeline
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(modeSlots, key = { it.id }) { slot ->
                    RoutineSlotCard(
                        slot = slot,
                        masterEnabled = alarmsEnabled,
                        onToggle = { viewModel.toggleRoutineSlot(slot.id) },
                        onEdit = {
                            isCreatingNew = false
                            editingSlot = slot
                        },
                        onStartFocus = {
                            viewModel.prepareTimerFromRoutine(slot)
                            onStartFocusFromRoutine()
                        }
                    )
                }
            }
        }
    }

    if (editingSlot != null) {
        RoutineSlotEditorDialog(
            initialSlot = editingSlot!!,
            isNew = isCreatingNew,
            subjectNames = subjects.map { it.name },
            onDismiss = { editingSlot = null },
            onSave = { updated ->
                viewModel.saveRoutineSlot(updated)
                editingSlot = null
            },
            onDelete = if (isCreatingNew) null else {
                {
                    viewModel.deleteRoutineSlot(editingSlot!!.id)
                    editingSlot = null
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Restore Default Routines?", color = GoldBright, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This will reset School Day, Holiday, and Sunday routines back to the built-in schedule.",
                    color = TextPrimary,
                    fontSize = 13.5.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetRoutineDefaults()
                        showResetConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = BgDark)
                ) {
                    Text("Restore", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = TextDim)
                }
            },
            containerColor = PanelDark
        )
    }
}

@Composable
private fun RoutineSlotCard(
    slot: RoutineSlot,
    masterEnabled: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onStartFocus: () -> Unit
) {
    val active = masterEnabled && slot.enabled
    val cat = slot.category()
    val accent = if (active) cat.accent else TextDim.copy(alpha = 0.45f)

    Surface(
        onClick = onEdit,
        color = if (active) cat.accent.copy(alpha = 0.06f) else PanelDark,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) cat.accent.copy(alpha = 0.35f) else LineBorder.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Color Accent Bar
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(74.dp)
                    .background(accent)
            )

            Spacer(modifier = Modifier.width(11.dp))

            // Time Column
            Column(
                modifier = Modifier
                    .width(70.dp)
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = slot.formattedTime(),
                    color = if (active) accent else TextDim,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                if (slot.endTimeLabel.isNotBlank()) {
                    Text(
                        text = "to ${slot.endTimeLabel}",
                        color = TextDim,
                        fontSize = 10.sp
                    )
                }
            }

            // Middle Info Column
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Category Badge Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = cat.badge,
                            color = if (active) accent else TextDim,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (slot.durationMinutes > 0) {
                        val hrs = slot.durationMinutes / 60
                        val rem = slot.durationMinutes % 60
                        val durLabel = if (hrs > 0 && rem > 0) "${hrs}h ${rem}m" else if (hrs > 0) "${hrs}h" else "${rem}m"
                        Text(
                            text = durLabel,
                            color = TextDim,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = slot.title,
                    color = if (active) TextPrimary else TextDim,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (slot.note.isNotBlank()) {
                    Text(
                        text = slot.note,
                        color = TextDim,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (slot.durationMinutes > 0) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        onClick = onStartFocus,
                        color = accent.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Start Focus",
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Right Controls
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Switch(
                    checked = slot.enabled,
                    onCheckedChange = { onToggle() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = BgDark,
                        checkedTrackColor = accent
                    )
                )
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit Routine",
                    tint = TextDim,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RoutineSlotEditorDialog(
    initialSlot: RoutineSlot,
    isNew: Boolean,
    subjectNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (RoutineSlot) -> Unit,
    onDelete: (() -> Unit)?
) {
    var title by remember { mutableStateOf(initialSlot.title) }
    var note by remember { mutableStateOf(initialSlot.note) }
    var endTime by remember { mutableStateOf(initialSlot.endTimeLabel) }
    var durationStr by remember {
        mutableStateOf(if (initialSlot.durationMinutes > 0) initialSlot.durationMinutes.toString() else "")
    }
    var selectedSubject by remember { mutableStateOf(initialSlot.subjectTag ?: "") }
    var showTimePicker by remember { mutableStateOf(false) }

    val timeState = rememberTimePickerState(
        initialHour = initialSlot.hour,
        initialMinute = initialSlot.minute,
        is24Hour = false
    )

    val previewSlot = initialSlot.copy(hour = timeState.hour, minute = timeState.minute)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isNew) "Add Routine Alarm" else "Edit Routine Alarm",
                color = GoldBright,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = { showTimePicker = !showTimePicker },
                    color = PanelElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, LineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Alarm Time", color = TextDim, fontSize = 13.sp)
                        Text(
                            text = previewSlot.formattedTime(),
                            color = GoldBright,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (showTimePicker) {
                    TimePicker(
                        state = timeState,
                        colors = TimePickerDefaults.colors(
                            clockDialColor = PanelElevated,
                            selectorColor = GoldAccent,
                            periodSelectorSelectedContainerColor = GoldAccent,
                            periodSelectorSelectedContentColor = BgDark,
                            timeSelectorSelectedContainerColor = GoldAccent,
                            timeSelectorSelectedContentColor = BgDark
                        )
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (e.g. Mathematics)", color = TextDim) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoldAccent,
                        unfocusedBorderColor = LineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it },
                        label = { Text("End (e.g. 07:00 AM)", color = TextDim) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldAccent,
                            unfocusedBorderColor = LineBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = durationStr,
                        onValueChange = { durationStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Timer (min)", color = TextDim) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GoldAccent,
                            unfocusedBorderColor = LineBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.weight(0.8f)
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note / Cognitive Rule", color = TextDim) },
                    maxLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = GoldAccent,
                        unfocusedBorderColor = LineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (subjectNames.isNotEmpty()) {
                    Text("Link Subject (optional)", color = TextDim, fontSize = 11.5.sp)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        subjectNames.forEach { subj ->
                            val selected = selectedSubject.equals(subj, ignoreCase = true)
                            Surface(
                                onClick = { selectedSubject = if (selected) "" else subj },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) GoldAccent.copy(alpha = 0.22f) else PanelElevated,
                                border = BorderStroke(1.dp, if (selected) GoldBright else LineBorder)
                            ) {
                                Text(
                                    text = subj,
                                    color = if (selected) GoldBright else TextDim,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                if (onDelete != null) {
                    OutlinedButton(
                        onClick = onDelete,
                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete Routine Item")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim().ifBlank { "Study Block" }
                    val dur = durationStr.toIntOrNull()?.coerceIn(0, 720) ?: 0
                    onSave(
                        initialSlot.copy(
                            hour = timeState.hour,
                            minute = timeState.minute,
                            endTimeLabel = endTime.trim(),
                            title = cleanTitle,
                            note = note.trim(),
                            subjectTag = selectedSubject.trim().ifBlank { null },
                            durationMinutes = dur
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = BgDark)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextDim)
            }
        },
        containerColor = PanelDark
    )
}
