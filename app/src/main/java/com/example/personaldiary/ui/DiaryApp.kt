package com.example.personaldiary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalContext
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import android.content.Context
import androidx.compose.foundation.border
import androidx.fragment.app.FragmentActivity
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.security.MessageDigest
import com.example.personaldiary.ui.AuthKeys
import com.example.personaldiary.ui.authDataStore
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.personaldiary.DiaryViewModel
import com.example.personaldiary.data.NoteEntity
import com.example.personaldiary.data.TagEntity
import com.example.personaldiary.data.DiaryRepository.Companion.NO_TAGS_SENTINEL

private object Routes {
    const val List = "list"
    const val Editor = "editor"
}

private fun sha256HexLocal(input: String): String {
    val md = MessageDigest.getInstance("SHA-256")
    return md.digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
}

private fun hashPinLocal(pin: String, salt: String): String = sha256HexLocal("$pin:$salt")

private fun authenticateBiometricLocal(context: Context, onResult: (Boolean) -> Unit) {
    val activity = context as? FragmentActivity ?: run { onResult(false); return }
    val executor = ContextCompat.getMainExecutor(context)
    val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            onResult(true)
        }
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            onResult(false)
        }
        override fun onAuthenticationFailed() {
            onResult(false)
        }
    })
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Подтвердите личность")
        .setNegativeButtonText("Отмена")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        .build()
    prompt.authenticate(info)
}

@Composable
fun DiaryApp(viewModel: DiaryViewModel) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.List) {
        composable(Routes.List) {
            NotesListScreen(
                viewModel = viewModel,
                onCreate = { navController.navigate(Routes.Editor) }
            )
        }
        composable(Routes.Editor + "?id={id}") {
            EditorScreen(viewModel = viewModel, navController = navController)
        }
        composable(Routes.Editor) {
            EditorScreen(viewModel = viewModel, navController = navController)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotesListScreen(
    viewModel: DiaryViewModel,
    onCreate: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showSecurityDialog by remember { mutableStateOf(false) }
    var hasPin by remember { mutableStateOf(false) }
    var biometricsAvailable by remember { mutableStateOf(false) }
    var biometricsEnabled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val prefs = context.authDataStore.data.first()
        hasPin = prefs[AuthKeys.pinHash] != null
        biometricsEnabled = prefs[AuthKeys.biometricsEnabled] == true
        val bm = BiometricManager.from(context)
        biometricsAvailable = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "Личный дневник",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        floatingActionButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FloatingActionButton(onClick = onCreate) {
                    Icon(Icons.Default.Add, contentDescription = null)
                }
                FloatingActionButton(onClick = { showSecurityDialog = true }) {
                    Icon(
                        imageVector = if (hasPin) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        contentDescription = null
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            var tagsExpanded by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Фильтр по тегам", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { tagsExpanded = !tagsExpanded }) {
                    Icon(
                        imageVector = if (tagsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null
                    )
                }
            }
            if (tagsExpanded) {
                Spacer(Modifier.height(8.dp))
                Column {
                    // Permanent "Без тегов" option
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Без тегов")
                        Checkbox(
                            checked = state.selectedTags.contains(NO_TAGS_SENTINEL),
                            onCheckedChange = { viewModel.toggleNoTags() }
                        )
                    }
                    state.tags.forEach { tag ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(tag.name)
                            Checkbox(
                                checked = state.selectedTags.contains(tag.name),
                                onCheckedChange = { viewModel.toggleTag(tag.name) }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                items(state.notes, key = { it.id }) { note ->
                    var dialogOpen by remember { mutableStateOf(false) }
                    var dialogTags by remember { mutableStateOf<List<TagEntity>>(emptyList()) }
                    var isEditing by remember { mutableStateOf(false) }
                    var editContent by remember { mutableStateOf("") }
                    var editTags by remember { mutableStateOf("") }
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable {
                            viewModel.loadTagsForNote(note.id) { dialogTags = it }
                            isEditing = false
                            editContent = note.content
                            editTags = ""
                            dialogOpen = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 2.dp
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                Modifier.weight(1f).padding(end = 8.dp)
                                    .heightIn(min = 56.dp, max = 72.dp)
                            ) {
                                Text(
                                    note.content,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(modifier = Modifier.height(32.dp), onClick = {
                                    viewModel.loadTagsForNote(note.id) { loaded -> dialogTags = loaded }
                                    isEditing = true
                                    editContent = note.content
                                    editTags = ""
                                    dialogOpen = true
                                }) {
                                    Icon(Icons.Filled.Edit, contentDescription = null)
                                }
                                IconButton(modifier = Modifier.height(32.dp), onClick = { viewModel.deleteNote(note.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = null)
                                }
                            }
                        }
                    }
                    if (dialogOpen) {
                        val tagsLine = dialogTags.joinToString(" ") { "#${it.name}" }
                        Dialog(
                            onDismissRequest = { dialogOpen = false },
                            properties = DialogProperties(usePlatformDefaultWidth = false)
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                shape = RoundedCornerShape(16.dp),
                                tonalElevation = 6.dp
                            ) {
                                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                    if (!isEditing) {
                                        if (tagsLine.isNotEmpty()) {
                                            Text(tagsLine, style = MaterialTheme.typography.bodyLarge)
                                            Spacer(Modifier.height(12.dp))
                                        }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(
                                                    width = 1.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .padding(12.dp)
                                        ) {
                                            Text(note.content, style = MaterialTheme.typography.bodyLarge)
                                        }
                                    } else {
                                        // Initialize edit fields when entering edit mode
                                        if (editTags.isEmpty() && dialogTags.isNotEmpty()) {
                                            editTags = dialogTags.joinToString(", ") { it.name }
                                        }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(
                                                    width = 1.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .padding(12.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = editTags,
                                                onValueChange = { editTags = it },
                                                label = { Text("Теги через запятую") },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Spacer(Modifier.height(12.dp))
                                            OutlinedTextField(
                                                value = editContent,
                                                onValueChange = { editContent = it },
                                                label = { Text("Текст заметки") },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(16.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                                    ) {
                                        Button(onClick = {
                                            if (isEditing) {
                                                // Cancel edit, keep dialog open in view mode
                                                isEditing = false
                                            } else {
                                                dialogOpen = false
                                            }
                                        }) { Text(if (isEditing) "Отмена" else "Закрыть", style = MaterialTheme.typography.labelLarge) }

                                        Button(onClick = {
                                            if (!isEditing) {
                                                // Enter edit mode
                                                isEditing = true
                                                editContent = note.content
                                                if (dialogTags.isNotEmpty()) {
                                                    editTags = dialogTags.joinToString(", ") { it.name }
                                                }
                                            } else {
                                                val tags = editTags.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                                                viewModel.saveNote(note.id, editContent, tags) {
                                                    dialogOpen = false
                                                    isEditing = false
                                                }
                                            }
                                        }) { Text(if (!isEditing) "Редактировать" else "Сохранить", style = MaterialTheme.typography.labelLarge) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSecurityDialog) {
        if (hasPin) {
            var pin by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showSecurityDialog = false },
                confirmButton = {
                    Button(onClick = {
                        val ok = runBlocking {
                            val prefs = context.authDataStore.data.first()
                            val salt = prefs[AuthKeys.pinSalt] ?: return@runBlocking false
                            val stored = prefs[AuthKeys.pinHash] ?: return@runBlocking false
                            stored == hashPinLocal(pin, salt)
                        }
                        if (ok) {
                            runBlocking {
                                context.authDataStore.edit {
                                    it.remove(AuthKeys.pinSalt)
                                    it.remove(AuthKeys.pinHash)
                                    it[AuthKeys.biometricsEnabled] = false
                                }
                            }
                            hasPin = false
                            showSecurityDialog = false
                        }
                    }, enabled = pin.isNotEmpty()) { Text("Снять защиту") }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (biometricsAvailable && biometricsEnabled) {
                            OutlinedButton(onClick = {
                                authenticateBiometricLocal(context) { success ->
                                    if (success) {
                                        runBlocking {
                                            context.authDataStore.edit {
                                                it.remove(AuthKeys.pinSalt)
                                                it.remove(AuthKeys.pinHash)
                                                it[AuthKeys.biometricsEnabled] = false
                                            }
                                        }
                                        hasPin = false
                                        showSecurityDialog = false
                                    }
                                }
                            }) { Text("Биометрия") }
                        }
                        OutlinedButton(onClick = { showSecurityDialog = false }) { Text("Отмена") }
                    }
                },
                title = { Text("Снять защиту") },
                text = {
                    Column {
                        Text("Подтвердите PIN, чтобы снять защиту")
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                            label = { Text("PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            )
        } else {
            var pin1 by remember { mutableStateOf("") }
            var pin2 by remember { mutableStateOf("") }
            var enableBio by remember { mutableStateOf(biometricsAvailable) }
            AlertDialog(
                onDismissRequest = { showSecurityDialog = false },
                confirmButton = {
                    Button(onClick = {
                        runBlocking {
                            val salt = System.currentTimeMillis().toString()
                            context.authDataStore.edit {
                                it[AuthKeys.pinSalt] = salt
                                it[AuthKeys.pinHash] = hashPinLocal(pin1, salt)
                                it[AuthKeys.biometricsEnabled] = enableBio && biometricsAvailable
                            }
                        }
                        hasPin = true
                        biometricsEnabled = enableBio && biometricsAvailable
                        showSecurityDialog = false
                    }, enabled = pin1.isNotEmpty() && pin1 == pin2) { Text("Сохранить") }
                },
                dismissButton = { OutlinedButton(onClick = { showSecurityDialog = false }) { Text("Отмена") } },
                title = { Text("Установить PIN") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = pin1,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin1 = it },
                            label = { Text("Введите PIN (до 6 цифр)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = pin2,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin2 = it },
                            label = { Text("Повторите PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (biometricsAvailable) {
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Включить биометрию")
                                Checkbox(checked = enableBio, onCheckedChange = { enableBio = it })
                            }
                        }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorScreen(viewModel: DiaryViewModel, navController: NavHostController) {
    var content by remember { mutableStateOf("") }
    var tagsText by remember { mutableStateOf("") }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Запись") }) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("Текст") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                label = { Text("Теги через запятую") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    val tags = tagsText.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    viewModel.saveNote(null, content, tags) { navController.popBackStack() }
                }) { Text("Сохранить") }
                Button(onClick = { navController.popBackStack() }) { Text("Отмена") }
            }
        }
    }
}


