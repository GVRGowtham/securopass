package io.github.gvrgowtham.securopass.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.data.model.VaultEntryDecrypted
import io.github.gvrgowtham.securopass.security.PasswordGenOptions
import io.github.gvrgowtham.securopass.security.PasswordGenerator
import io.github.gvrgowtham.securopass.security.PasswordStrength
import io.github.gvrgowtham.securopass.ui.EditorPrefill
import io.github.gvrgowtham.securopass.ui.theme.SecuroAmber
import io.github.gvrgowtham.securopass.ui.theme.SecuroCrimson
import io.github.gvrgowtham.securopass.ui.theme.SecuroEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditorScreen(
    existing: VaultEntryDecrypted?,
    prefill: EditorPrefill?,
    onBack: () -> Unit,
    onSave: (
        id: String?,
        title: String,
        category: VaultCategory,
        username: String,
        password: String,
        url: String,
        websiteDomain: String,
        appPackageName: String,
        notes: String,
        isFavorite: Boolean
    ) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title ?: prefill?.title.orEmpty()) }
    var category by remember { mutableStateOf(existing?.category ?: VaultCategory.LOGIN) }
    var username by remember { mutableStateOf(existing?.username ?: prefill?.username.orEmpty()) }
    var password by remember { mutableStateOf(existing?.password ?: prefill?.password.orEmpty()) }
    var url by remember {
        mutableStateOf(
            existing?.url ?: prefill?.domain?.takeIf { it.isNotBlank() }?.let { "https://$it" }.orEmpty()
        )
    }
    var appPackage by remember { mutableStateOf(existing?.appPackageName ?: prefill?.appPackageName.orEmpty()) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var isFavorite by remember { mutableStateOf(existing?.isFavorite ?: false) }

    var showPassword by remember { mutableStateOf(true) }
    var showGenerator by remember { mutableStateOf(false) }
    var genOptions by remember { mutableStateOf(PasswordGenOptions()) }

    val canSave = title.isNotBlank() && password.isNotBlank()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Add Password" else "Edit Password") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel")
                    }
                },
                actions = {
                    TextButton(
                        enabled = canSave,
                        onClick = {
                            onSave(
                                existing?.id,
                                title,
                                category,
                                username,
                                password,
                                url,
                                url,
                                appPackage,
                                notes,
                                isFavorite
                            )
                        }
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Text("Save", fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title (e.g., GitHub, HDFC Bank)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(VaultCategory.entries) { item ->
                    FilterChip(
                        selected = category == item,
                        onClick = { category = item },
                        label = { Text(item.displayName) }
                    )
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username or Email") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Row {
                        IconButton(onClick = { showGenerator = !showGenerator }) {
                            Icon(Icons.Default.Casino, contentDescription = "Generate password")
                        }
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle visibility"
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (password.isNotEmpty()) {
                PasswordStrengthBar(password)
            }

            if (showGenerator) {
                PasswordGeneratorCard(
                    options = genOptions,
                    onOptionsChange = { updated ->
                        genOptions = updated
                        password = PasswordGenerator.generate(updated)
                    },
                    onRegenerate = {
                        password = PasswordGenerator.generate(genOptions)
                    }
                )
            }

            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Website URL / Domain (for browser Autofill)") },
                placeholder = { Text("https://example.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = appPackage,
                onValueChange = { appPackage = it },
                label = { Text("Android App Package (optional, for app Autofill)") },
                placeholder = { Text("com.example.app") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Secure Notes (encrypted)") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PasswordStrengthBar(password: String) {
    val strength = PasswordGenerator.classifyStrength(password)
    val bits = PasswordGenerator.estimateEntropyBits(password).toInt()
    val (progress, color) = when (strength) {
        PasswordStrength.WEAK -> 0.25f to SecuroCrimson
        PasswordStrength.FAIR -> 0.50f to SecuroAmber
        PasswordStrength.STRONG -> 0.78f to SecuroEmerald
        PasswordStrength.VERY_STRONG -> 1.0f to SecuroEmerald
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(
            progress = { progress },
            color = color,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = "${strength.label} (~$bits bits entropy)",
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}

@Composable
private fun PasswordGeneratorCard(
    options: PasswordGenOptions,
    onOptionsChange: (PasswordGenOptions) -> Unit,
    onRegenerate: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Password Generator · ${options.length} chars",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedButton(onClick = onRegenerate) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Text("Generate")
                }
            }

            Slider(
                value = options.length.toFloat(),
                onValueChange = { onOptionsChange(options.copy(length = it.toInt())) },
                valueRange = 8f..48f
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ToggleOption("A-Z", options.includeUppercase) {
                    onOptionsChange(options.copy(includeUppercase = it))
                }
                ToggleOption("a-z", options.includeLowercase) {
                    onOptionsChange(options.copy(includeLowercase = it))
                }
                ToggleOption("0-9", options.includeDigits) {
                    onOptionsChange(options.copy(includeDigits = it))
                }
                ToggleOption("!@#", options.includeSymbols) {
                    onOptionsChange(options.copy(includeSymbols = it))
                }
            }
        }
    }
}

@Composable
private fun ToggleOption(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
