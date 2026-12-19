package com.minimo.launcher.ui.home.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.minimo.launcher.R
import com.minimo.launcher.ui.entities.toAppPreferenceTarget
import com.minimo.launcher.ui.home.HomeScreenState
import com.minimo.launcher.ui.home.HomeViewModel
import com.minimo.launcher.ui.settings.app_picker.AppPickerDialog

private enum class Action(@StringRes val label: Int, val icon: Int) {
    Phone(R.string.quick_phone, R.drawable.quick_handset),
    Apps(R.string.quick_all, R.drawable.ic_apps),
    Camera(R.string.quick_camera, R.drawable.quick_camera),
    Event(R.string.quick_event, R.drawable.quick_event),
    Dial(R.string.quick_dial, R.drawable.quick_handset),
    Call(R.string.quick_call, R.drawable.quick_handset),
    Text(R.string.quick_text, R.drawable.quick_message),
    App(R.string.quick_app, R.drawable.ic_apps)
}

private val defaults = listOf(Action.Phone, Action.Apps, Action.Camera)
private val contactModes = listOf(Action.Dial, Action.Call, Action.Text)

private fun Context.notice(@StringRes message: Int) =
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

private fun Context.canCall() = ContextCompat.checkSelfPermission(
    this, Manifest.permission.CALL_PHONE
) == PackageManager.PERMISSION_GRANTED

// Exclude service codes, pauses, extension commands and USSD from one-tap actions.
internal fun plainNumber(input: String): String? =
    input.replace(Regex("[ ().\\-]"), "").takeIf { it.matches(Regex("\\+?[0-9]{3,15}")) }

internal fun phoneIntent(number: String, direct: Boolean, granted: Boolean): Intent {
    val validated = requireNotNull(plainNumber(number))
    val call = direct && granted && validated.count(Char::isDigit) >= 7
    return Intent(if (call) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.fromParts("tel", validated, null))
}

private fun Context.launchAction(action: Action, number: String, vm: HomeViewModel) {
    val intent = when (action) {
        Action.Phone -> Intent(Intent.ACTION_DIAL)
        Action.Camera -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        Action.Event -> Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        Action.Text -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
        Action.Dial, Action.Call -> phoneIntent(number, action == Action.Call, canCall())
        else -> return
    }
    vm.requestHomeAction(intent)
}

@Composable
fun QuickButtons(
    state: HomeScreenState,
    viewModel: HomeViewModel,
    color: Color,
    bottom: Dp,
    onAllApps: () -> Unit
) {
    val context = LocalContext.current
    var editing by rememberSaveable { mutableIntStateOf(-1) }
    var panel by rememberSaveable { mutableStateOf("") }
    val editLabel = stringResource(R.string.quick_edit)

    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = bottom + 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        state.quickButtons.forEachIndexed { index, binding ->
            val parts = binding.split('|', limit = 3)
            val target = if (parts.first() in contactModes.map { it.name }) {
                null
            } else {
                binding.toAppPreferenceTarget()
            }
            val action = when {
                binding.isEmpty() -> defaults[index]
                target != null -> Action.App
                else -> Action.entries.find { it.name == parts[0] } ?: Action.App
            }
            val app = if (target != null) state.allApps.firstOrNull(target::matches) else null
            val shortName = when (action) {
                Action.App -> app?.name ?: stringResource(R.string.quick_missing)
                in contactModes -> parts.getOrNull(2)
                else -> null
            }
            val label = listOfNotNull(stringResource(action.label), shortName).joinToString(", ")
            Column(
                Modifier.weight(1f).heightIn(min = 64.dp).clip(CircleShape)
                    .semantics { contentDescription = label }
                    .combinedClickable(
                        role = Role.Button,
                        onLongClickLabel = editLabel,
                        onLongClick = { editing = index; panel = "menu" },
                        onClick = {
                            when (action) {
                                Action.Apps -> onAllApps()
                                Action.App -> if (app == null) {
                                    editing = index
                                    panel = "picker"
                                } else viewModel.onAppLaunchRequest(app)
                                else -> context.launchAction(action, parts.getOrNull(1).orEmpty(), viewModel)
                            }
                        }
                    ).padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (action != Action.App) {
                    Icon(painterResource(action.icon), null, Modifier.size(if (shortName == null) 27.dp else 20.dp), tint = color)
                }
                if (shortName != null) {
                    Text(shortName, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontSize = if (action == Action.App) 16.sp else 14.sp)
                }
            }
        }
    }
    if (editing !in defaults.indices) return
    fun close() { editing = -1; panel = "" }
    fun save(value: String) { viewModel.setQuickButton(editing, value); close() }

    when (panel) {
        "picker" -> AppPickerDialog(onDismissRequest = { close() }, onAppSelected = { save(it.preferenceValue) })
        "contact" -> ContactEditor(state.quickButtons[editing], { close() }, { save(it) })
        else -> AlertDialog(
            onDismissRequest = { close() },
            title = { Text(editLabel) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Choice(R.string.quick_contact) { panel = "contact" }
                    Choice(R.string.quick_app) { panel = "picker" }
                    (defaults + Action.Event).forEach { choice ->
                        Choice(choice.label) { save(choice.name) }
                    }
                    if (state.quickButtons[editing].isNotEmpty()) {
                        HorizontalDivider()
                        Choice(R.string.quick_clear) { save("") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { close() }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun Choice(@StringRes title: Int, choose: () -> Unit) {
    Text(stringResource(title), Modifier.fillMaxWidth().clickable(onClick = choose).padding(vertical = 14.dp),
        style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun ContactEditor(binding: String, close: () -> Unit, save: (String) -> Unit) {
    val context = LocalContext.current
    val parts = binding.split('|', limit = 3)
    val original = contactModes.find { it.name == parts[0] }
    var mode by rememberSaveable { mutableStateOf(original ?: Action.Dial) }
    var name by rememberSaveable { mutableStateOf(if (original != null) parts.getOrNull(2).orEmpty() else "") }
    var phone by rememberSaveable { mutableStateOf(if (original != null) parts.getOrNull(1).orEmpty() else "") }
    val number = plainNumber(phone)
    fun assign(selected: Action) {
        if (number != null && name.isNotBlank()) save("${selected.name}|${number}|${name.trim()}")
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (!allowed) context.notice(R.string.quick_fallback)
        assign(if (allowed) Action.Call else Action.Dial)
    }
    val choosePhone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        val selected = runCatching {
            val columns = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER)
            context.contentResolver.query(uri, columns, null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0).orEmpty() to it.getString(1).orEmpty() else null
            }
        }.getOrNull()
        if (selected == null) context.notice(R.string.quick_manual) else {
            name = selected.first.take(32)
            phone = selected.second
            mode = Action.Dial
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.quick_contact)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.quick_explain))
                OutlinedButton(onClick = {
                    runCatching {
                        choosePhone.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                    }.onFailure { context.notice(R.string.quick_manual) }
                }) { Text(stringResource(R.string.quick_select)) }
                OutlinedTextField(name, { name = it.take(32) }, singleLine = true,
                    label = { Text(stringResource(R.string.quick_name)) })
                OutlinedTextField(phone, { phone = it.take(40) }, singleLine = true,
                    label = { Text(stringResource(R.string.quick_number)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    isError = phone.isNotBlank() && number == null)
                contactModes.forEach { choice ->
                    Row(Modifier.fillMaxWidth().clickable { mode = choice }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = mode == choice, onClick = null)
                        Text(stringResource(choice.label), Modifier.padding(start = 12.dp))
                    }
                }
                if (mode == Action.Call) Text(stringResource(R.string.quick_consent))
            }
        },
        confirmButton = {
            Button(onClick = {
                if (mode == Action.Call && !context.canCall()) permission.launch(Manifest.permission.CALL_PHONE)
                else assign(mode)
            }, enabled = name.isNotBlank() && number != null &&
                (mode != Action.Call || number.count(Char::isDigit) >= 7)) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}
