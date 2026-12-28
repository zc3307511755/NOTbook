package app.superbook.notes.ui.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.superbook.notes.data.repo.RepeatRules
import app.superbook.notes.domain.ReminderMath
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderPickerDialog(
    initialEventAt: Long? = null,
    initialLead: Int = 0,
    initialRepeat: String = RepeatRules.NONE,
    onDismiss: () -> Unit,
    onSave: (Long, Int, String) -> Unit,
    onClear: (() -> Unit)? = null,
) {
    val initial = remember {
        Calendar.getInstance().apply {
            timeInMillis = initialEventAt ?: (System.currentTimeMillis() + 60 * 60 * 1000L)
        }
    }
    var eventAt by remember { mutableLongStateOf(initial.timeInMillis) }
    var lead by remember { mutableIntStateOf(initialLead) }
    var repeat by remember { mutableStateOf(initialRepeat) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val formatted = remember(eventAt) {
        SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.CHINA).format(Date(eventAt))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("笔记提醒") },
        text = {
            Column {
                Text("提醒时间：$formatted")
                if (error != null) Text(error!!)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { showDate = true }) { Text("选择日期") }
                    TextButton(onClick = { showTime = true }) { Text("选择时间") }
                }
                Spacer(Modifier.height(8.dp))
                Text("提前量")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 5, 15, 30, 60, 1440).forEach { m ->
                        FilterChip(
                            selected = lead == m,
                            onClick = { lead = m },
                            label = { Text(if (m == 0) "准时" else if (m == 1440) "1天" else "${m}分钟") },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("重复")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        RepeatRules.NONE to "不重复",
                        RepeatRules.DAILY to "每天",
                        RepeatRules.WEEKLY to "每周",
                        RepeatRules.MONTHLY to "每月",
                        RepeatRules.YEARLY to "每年",
                    ).forEach { (id, label) ->
                        FilterChip(selected = repeat == id, onClick = { repeat = id }, label = { Text(label) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (ReminderMath.oneShotExpired(eventAt, lead, repeat, System.currentTimeMillis())) {
                    error = "提醒时间已经过了"
                } else {
                    onSave(eventAt, lead, repeat)
                }
            }) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (onClear != null) {
                    TextButton(onClick = onClear) { Text("取消提醒") }
                }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
    )

    if (showDate) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = eventAt)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = dateState.selectedDateMillis
                    if (picked != null) {
                        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = picked }
                        val local = Calendar.getInstance().apply { timeInMillis = eventAt }
                        local.set(Calendar.YEAR, utc.get(Calendar.YEAR))
                        local.set(Calendar.MONTH, utc.get(Calendar.MONTH))
                        local.set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
                        eventAt = local.timeInMillis
                    }
                    showDate = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("取消") } },
        ) {
            DatePicker(state = dateState)
        }
    }

    if (showTime) {
        val cal = Calendar.getInstance().apply { timeInMillis = eventAt }
        val timeState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTime = false },
            title = { Text("选择时间") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val local = Calendar.getInstance().apply { timeInMillis = eventAt }
                    local.set(Calendar.HOUR_OF_DAY, timeState.hour)
                    local.set(Calendar.MINUTE, timeState.minute)
                    local.set(Calendar.SECOND, 0)
                    local.set(Calendar.MILLISECOND, 0)
                    eventAt = local.timeInMillis
                    showTime = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("取消") } },
        )
    }
}
