package io.github.gvrgowtham.securopass.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.gvrgowtham.securopass.data.model.LoginIdType
import io.github.gvrgowtham.securopass.data.model.VaultCategory
import io.github.gvrgowtham.securopass.data.model.VaultEntryDecrypted
import io.github.gvrgowtham.securopass.security.GeneratorMode
import io.github.gvrgowtham.securopass.security.PassphraseGenOptions
import io.github.gvrgowtham.securopass.security.PassphraseSeparator
import io.github.gvrgowtham.securopass.security.PasswordGenOptions
import io.github.gvrgowtham.securopass.security.PasswordGenerator
import io.github.gvrgowtham.securopass.security.PasswordStrength
import io.github.gvrgowtham.securopass.ui.EditorPrefill
import io.github.gvrgowtham.securopass.ui.components.InsetDivider
import io.github.gvrgowtham.securopass.ui.components.InsetGroupCard
import io.github.gvrgowtham.securopass.ui.theme.LocalSecuroColors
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
        loginIdType: LoginIdType,
        password: String,
        url: String,
        websiteDomain: String,
        appPackageName: String,
        notes: String,
        isFavorite: Boolean
    ) -> Unit
) {
    val initialUsername = existing?.username ?: prefill?.username.orEmpty()
    val initialLoginType = existing?.loginIdType ?: LoginIdType.inferFromValue(initialUsername)
    val hasInitialMore = (existing != null && (
        existing.url.isNotBlank() ||
            existing.websiteDomain.isNotBlank() ||
            existing.appPackageName.isNotBlank() ||
            existing.notes.isNotBlank() ||
            existing.category != VaultCategory.LOGIN
        )) || (prefill != null && (prefill.domain.isNotBlank() || prefill.appPackageName.isNotBlank()))

    var title by remember { mutableStateOf(existing?.title ?: prefill?.title.orEmpty()) }
    var loginIdType by remember { mutableStateOf(initialLoginType) }
    var username by remember { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf(existing?.password ?: prefill?.password.orEmpty()) }
    var url by remember {
        mutableStateOf(
            existing?.url ?: prefill?.domain?.takeIf { it.isNotBlank() }?.let { "https://$it" }.orEmpty()
        )
    }
    var appPackage by remember { mutableStateOf(existing?.appPackageName ?: prefill?.appPackageName.orEmpty()) }
    var category by remember { mutableStateOf(existing?.category ?: VaultCategory.LOGIN) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    val isFavorite = existing?.isFavorite ?: false

    var showPassword by remember { mutableStateOf(true) }
    var showGeneratorTuning by remember { mutableStateOf(false) }
    var showMoreDetails by remember { mutableStateOf(hasInitialMore) }
    var generatorMode by remember { mutableStateOf(GeneratorMode.RANDOM) }
    var genOptions by remember { mutableStateOf(PasswordGenOptions()) }
    var passphraseOptions by remember { mutableStateOf(PassphraseGenOptions()) }

    fun generateCurrent(): String = when (generatorMode) {
        GeneratorMode.RANDOM -> PasswordGenerator.generate(genOptions)
        GeneratorMode.PASSPHRASE -> PasswordGenerator.generatePassphrase(passphraseOptions)
    }

    val canSave = title.isNotBlank() && password.isNotBlank()
    val ext = LocalSecuroColors.current

    BackHandler(onBack = onBack)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existing == null) "New Password" else "Edit Password",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Cancel")
                    }
                },
                actions = {
                    Button(
                        enabled = canSave,
                        onClick = {
                            onSave(
                                existing?.id,
                                title,
                                category,
                                username,
                                loginIdType,
                                password,
                                url,
                                url,
                                appPackage,
                                notes,
                                isFavorite
                            )
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text("Save", fontWeight = FontWeight.SemiBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Core 3-field inset group: Name + Optional Login ID + Password
            InsetGroupCard {
                CleanField(
                    value = title,
                    onValueChange = { title = it },
                    label = "Site or Name",
                    placeholder = "e.g., HDFC Bank, GitHub, Home Wi-Fi"
                )
                InsetDivider()

                // Optional Login ID with 1-tap Email / Phone / Username chips
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${loginIdType.fieldLabel} (optional)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LoginIdType.entries.forEach { type ->
                                val selected = loginIdType == type
                                Surface(
                                    onClick = { loginIdType = type },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        ext.inputFill
                                    }
                                ) {
                                    Text(
                                        text = type.chipLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    CleanField(
                        value = username,
                        onValueChange = { username = it },
                        label = null,
                        placeholder = loginIdType.placeholder,
                        keyboardType = when (loginIdType) {
                            LoginIdType.EMAIL -> KeyboardType.Email
                            LoginIdType.PHONE -> KeyboardType.Phone
                            LoginIdType.USERNAME -> KeyboardType.Text
                        }
                    )
                }

                InsetDivider()

                // Password / PIN field with 1-tap Suggest pill
                Column {
                    CleanField(
                        value = password,
                        onValueChange = { password = it },
                        label = "Password or PIN",
                        placeholder = "Enter or suggest a strong password",
                        isMonospace = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle visibility",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = {
                                generatorMode = GeneratorMode.RANDOM
                                password = PasswordGenerator.generate(genOptions)
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (generatorMode == GeneratorMode.RANDOM) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                ext.inputFill
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (generatorMode == GeneratorMode.RANDOM) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Random",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (generatorMode == GeneratorMode.RANDOM) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                generatorMode = GeneratorMode.PASSPHRASE
                                password = PasswordGenerator.generatePassphrase(passphraseOptions)
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (generatorMode == GeneratorMode.PASSPHRASE) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                ext.inputFill
                            }
                        ) {
                            Text(
                                text = "Passphrase",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (generatorMode == GeneratorMode.PASSPHRASE) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        Surface(
                            onClick = { showGeneratorTuning = !showGeneratorTuning },
                            shape = RoundedCornerShape(999.dp),
                            color = if (showGeneratorTuning) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                ext.inputFill
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Customize generator",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Options",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (password.isNotEmpty()) {
                        PasswordStrengthStrip(
                            password = password,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                        )
                    }

                    AnimatedVisibility(visible = showGeneratorTuning) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ext.inputFill.copy(alpha = 0.6f))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Mode segmented toggle inside Options
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GeneratorMode.entries.forEach { mode ->
                                    val selected = generatorMode == mode
                                    Surface(
                                        onClick = {
                                            generatorMode = mode
                                            password = when (mode) {
                                                GeneratorMode.RANDOM -> PasswordGenerator.generate(genOptions)
                                                GeneratorMode.PASSPHRASE -> PasswordGenerator.generatePassphrase(passphraseOptions)
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }

                            if (generatorMode == GeneratorMode.RANDOM) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Length · ${genOptions.length} characters",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    TextButton(onClick = { password = generateCurrent() }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Regenerate")
                                    }
                                }
                                Slider(
                                    value = genOptions.length.toFloat(),
                                    onValueChange = {
                                        genOptions = genOptions.copy(length = it.toInt())
                                        password = PasswordGenerator.generate(genOptions)
                                    },
                                    valueRange = 8f..40f
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    GenToggle("A-Z", genOptions.includeUppercase) {
                                        genOptions = genOptions.copy(includeUppercase = it)
                                        password = PasswordGenerator.generate(genOptions)
                                    }
                                    GenToggle("a-z", genOptions.includeLowercase) {
                                        genOptions = genOptions.copy(includeLowercase = it)
                                        password = PasswordGenerator.generate(genOptions)
                                    }
                                    GenToggle("0-9", genOptions.includeDigits) {
                                        genOptions = genOptions.copy(includeDigits = it)
                                        password = PasswordGenerator.generate(genOptions)
                                    }
                                    GenToggle("!@#", genOptions.includeSymbols) {
                                        genOptions = genOptions.copy(includeSymbols = it)
                                        password = PasswordGenerator.generate(genOptions)
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Words · ${passphraseOptions.wordCount} words",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    TextButton(onClick = { password = generateCurrent() }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Regenerate")
                                    }
                                }
                                Slider(
                                    value = passphraseOptions.wordCount.toFloat(),
                                    onValueChange = {
                                        passphraseOptions = passphraseOptions.copy(wordCount = it.toInt())
                                        password = PasswordGenerator.generatePassphrase(passphraseOptions)
                                    },
                                    valueRange = 3f..6f,
                                    steps = 2
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Separator",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        PassphraseSeparator.entries.forEach { sep ->
                                            val selected = passphraseOptions.separator == sep
                                            Surface(
                                                onClick = {
                                                    passphraseOptions = passphraseOptions.copy(separator = sep)
                                                    password = PasswordGenerator.generatePassphrase(passphraseOptions)
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surface
                                                }
                                            ) {
                                                Text(
                                                    text = sep.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    GenToggle("Capitalize", passphraseOptions.capitalize) {
                                        passphraseOptions = passphraseOptions.copy(capitalize = it)
                                        password = PasswordGenerator.generatePassphrase(passphraseOptions)
                                    }
                                    GenToggle("Include number", passphraseOptions.includeNumber) {
                                        passphraseOptions = passphraseOptions.copy(includeNumber = it)
                                        password = PasswordGenerator.generatePassphrase(passphraseOptions)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Progressive disclosure for optional details
            InsetGroupCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showMoreDetails = !showMoreDetails }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Website, app, category & notes",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (showMoreDetails) "Optional Autofill & organization fields" else "Tap to add URL, app package, or notes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (showMoreDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = showMoreDetails) {
                    Column {
                        InsetDivider()
                        CleanField(
                            value = url,
                            onValueChange = { url = it },
                            label = "Website URL (for browser Autofill)",
                            placeholder = "https://example.com",
                            keyboardType = KeyboardType.Uri
                        )
                        InsetDivider()
                        CleanField(
                            value = appPackage,
                            onValueChange = { appPackage = it },
                            label = "Android App Package (for app Autofill)",
                            placeholder = "com.example.app"
                        )
                        InsetDivider()
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                text = "Category",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(VaultCategory.entries) { item ->
                                    FilterChip(
                                        selected = category == item,
                                        onClick = { category = item },
                                        label = { Text(item.displayName) },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    )
                                }
                            }
                        }
                        InsetDivider()
                        CleanField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = "Secure Notes",
                            placeholder = "Recovery codes, security questions, or PIN notes",
                            singleLine = false
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CleanField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String?,
    placeholder: String,
    singleLine: Boolean = true,
    isMonospace: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = label?.let { { Text(it, style = MaterialTheme.typography.labelMedium) } },
        placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        maxLines = if (singleLine) 1 else 6,
        textStyle = if (isMonospace) {
            MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
        } else {
            MaterialTheme.typography.bodyLarge
        },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedLabelColor = MaterialTheme.colorScheme.primary,
            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PasswordStrengthStrip(
    password: String,
    modifier: Modifier = Modifier
) {
    val strength = PasswordGenerator.classifyStrength(password)
    val (progress, color) = when (strength) {
        PasswordStrength.WEAK -> 0.25f to SecuroCrimson
        PasswordStrength.FAIR -> 0.52f to SecuroAmber
        PasswordStrength.STRONG -> 0.80f to SecuroEmerald
        PasswordStrength.VERY_STRONG -> 1.0f to SecuroEmerald
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(
            progress = { progress },
            color = color,
            trackColor = LocalSecuroColors.current.inputFill,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
        )
        Text(
            text = strength.label,
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
    }
}

@Composable
private fun GenToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
