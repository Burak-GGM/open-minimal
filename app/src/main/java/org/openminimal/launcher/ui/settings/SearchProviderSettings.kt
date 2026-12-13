package org.openminimal.launcher.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import org.openminimal.launcher.R
import org.openminimal.launcher.data.LauncherSettings
import org.openminimal.launcher.data.WebSearch
import org.openminimal.launcher.data.WebSearchEngine
import org.openminimal.launcher.ui.LauncherViewModel

@Composable
internal fun SearchProviderSwitches(settings: LauncherSettings, vm: LauncherViewModel) {
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.setContactsSearchEnabled(true) // Recheck the platform permission, including a denial/revocation.
    }
    val search = settings.search
    SwitchRow(title = stringResource(R.string.search_section_apps), summary = null, checked = search.apps,
        onCheckedChange = { value -> vm.update { it.copy(search = it.search.copy(apps = value)) } })
    SettingsDivider()
    SwitchRow(title = stringResource(R.string.search_section_shortcuts),
        summary = stringResource(R.string.search_shortcuts_summary), checked = search.shortcuts,
        onCheckedChange = { value -> vm.update { it.copy(search = it.search.copy(shortcuts = value)) } })
    SettingsDivider()
    SwitchRow(title = stringResource(R.string.search_section_settings), summary = null, checked = search.systemSettings,
        onCheckedChange = { value -> vm.update { it.copy(search = it.search.copy(systemSettings = value)) } })
    SettingsDivider()
    SwitchRow(title = stringResource(R.string.search_section_contacts), summary = stringResource(R.string.search_contacts_summary),
        checked = search.contacts && vm.hasContactsPermission,
        onCheckedChange = { enabled ->
            when {
                !enabled -> vm.setContactsSearchEnabled(false)
                vm.hasContactsPermission -> vm.setContactsSearchEnabled(true)
                else -> contactsPermission.launch(Manifest.permission.READ_CONTACTS)
            }
        })
    SettingsDivider()
    SwitchRow(title = stringResource(R.string.search_section_calculator), summary = null, checked = search.calculator,
        onCheckedChange = { value -> vm.update { it.copy(search = it.search.copy(calculator = value)) } })
    SettingsDivider()
    SwitchRow(title = stringResource(R.string.search_auto_keyboard), summary = stringResource(R.string.search_auto_keyboard_summary),
        checked = search.autoKeyboard,
        onCheckedChange = { value -> vm.update { it.copy(search = it.search.copy(autoKeyboard = value)) } })
    SettingsDivider()
    SwitchRow(title = stringResource(R.string.search_auto_launch_single), summary = stringResource(R.string.search_auto_launch_single_summary),
        checked = search.autoLaunchSingleMatch,
        onCheckedChange = { value -> vm.update { it.copy(search = it.search.copy(autoLaunchSingleMatch = value)) } })
}

private fun webSearchEngineName(engine: WebSearchEngine): Int = when (engine) {
    WebSearchEngine.SYSTEM -> R.string.web_search_engine_system
    WebSearchEngine.GOOGLE -> R.string.web_search_engine_google
    WebSearchEngine.DUCKDUCKGO -> R.string.web_search_engine_duckduckgo
    WebSearchEngine.BING -> R.string.web_search_engine_bing
    WebSearchEngine.STARTPAGE -> R.string.web_search_engine_startpage
    WebSearchEngine.BRAVE -> R.string.web_search_engine_brave
    WebSearchEngine.CUSTOM -> R.string.web_search_engine_custom
}

/** Which engine "Search the web" opens, plus the custom URL. Disabled while Offline mode or the hand-off is off. */
@Composable
internal fun WebSearchEngineRows(settings: LauncherSettings, vm: LauncherViewModel) {
    val search = settings.search
    val enabled = settings.webSearchAllowed
    ChoiceChips(
        title = stringResource(R.string.web_search_engine),
        summary = stringResource(R.string.web_search_engine_summary),
        options = WebSearchEngine.entries.map { it to stringResource(webSearchEngineName(it)) },
        selected = search.webSearchEngine,
        onSelect = { engine -> vm.update { it.copy(search = it.search.copy(webSearchEngine = engine)) } },
        enabled = enabled,
    )
    if (search.webSearchEngine == WebSearchEngine.CUSTOM) {
        // Local text so the cursor never jumps while the saved value catches up; the field leaves
        // composition (and restarts from the saved value) whenever another engine is picked or reset.
        var text by remember { mutableStateOf(search.webSearchCustomUrl) }
        val valid = text.isBlank() || WebSearch.isValidCustomTemplate(text)
        OutlinedTextField(
            value = text,
            onValueChange = { value ->
                text = value
                vm.update { it.copy(search = it.search.copy(webSearchCustomUrl = value.trim())) }
            },
            enabled = enabled,
            singleLine = true,
            isError = !valid,
            label = { Text(stringResource(R.string.web_search_custom_url)) },
            supportingText = {
                Text(stringResource(if (valid) R.string.web_search_custom_hint else R.string.web_search_custom_invalid, "%s"))
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}
