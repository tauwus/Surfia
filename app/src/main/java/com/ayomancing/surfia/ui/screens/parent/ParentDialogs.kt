package com.ayomancing.surfia.ui.screens.parent

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.ui.components.SegmentedTabs
import com.ayomancing.surfia.ui.components.SurfiaTextField
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Dialogs the Figma file doesn't design but the app needs: adding/editing a child, adding a
 * website rule and editing the parent profile. Plain Material 3 dialogs with Surfia's fields.
 */

private val DateLabel = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("id-ID"))

/** Tambah / edit anak: name, birth date (date picker) and gender. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildFormDialog(
    isEdit: Boolean,
    initialName: String,
    initialBirthDate: LocalDate?,
    initialGender: Gender,
    onSave: (name: String, birthDate: LocalDate?, gender: Gender) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var birthEpochDay by rememberSaveable { mutableStateOf(initialBirthDate?.toEpochDay()) }
    var genderIndex by rememberSaveable { mutableStateOf(Gender.entries.indexOf(initialGender)) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val birthDate = birthEpochDay?.let(LocalDate::ofEpochDay)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (isEdit) R.string.dialog_child_edit_title else R.string.dialog_child_add_title),
                style = ArimoStyles.title,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SurfiaTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.dialog_child_name),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(stringResource(R.string.dialog_child_birth_date), style = ArimoStyles.label)
                    Text(
                        text = birthDate?.let(DateLabel::format) ?: stringResource(R.string.dialog_child_pick_date),
                        style = ArimoStyles.field,
                        color = if (birthDate == null) SurfiaTheme.colors.textHint else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { pickingDate = true },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(stringResource(R.string.dialog_child_gender), style = ArimoStyles.label)
                    SegmentedTabs(
                        options = Gender.entries.map { it.label },
                        selectedIndex = genderIndex,
                        onSelect = { genderIndex = it },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, birthDate, Gender.entries[genderIndex]) }) {
                Text(stringResource(R.string.dialog_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
        },
    )

    if (pickingDate) {
        val todayMillis = LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = birthDate?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        birthEpochDay = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                    }
                    pickingDate = false
                }) { Text(stringResource(R.string.dialog_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.dialog_cancel)) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/** Tambah website: an address and whether it is allowed or blocked. */
@Composable
fun AddWebsiteDialog(onAdd: (address: String, blocked: Boolean) -> Unit, onDismiss: () -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    var blockedIndex by rememberSaveable { mutableStateOf(1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_site_title), style = ArimoStyles.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SurfiaTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = stringResource(R.string.dialog_site_address),
                    placeholder = stringResource(R.string.dialog_site_hint),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                SegmentedTabs(
                    options = listOf(
                        stringResource(R.string.dialog_site_allow),
                        stringResource(R.string.dialog_site_block),
                    ),
                    selectedIndex = blockedIndex,
                    onSelect = { blockedIndex = it },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(address, blockedIndex == 1) }) { Text(stringResource(R.string.dialog_add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
        },
    )
}

/** Edit profil: name and phone number (the email is the sign-in and stays). */
@Composable
fun EditProfileDialog(
    initialName: String,
    initialPhone: String,
    onSave: (name: String, phone: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var phone by rememberSaveable { mutableStateOf(initialPhone) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_profile_title), style = ArimoStyles.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SurfiaTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.dialog_profile_name),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                SurfiaTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = stringResource(R.string.dialog_profile_phone),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, phone) }) { Text(stringResource(R.string.dialog_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
        },
    )
}
