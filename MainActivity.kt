package ru.nikita.smartfill

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import java.util.UUID

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SmartFillScreen() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartFillScreen() {
    val context = LocalContext.current
    var entries by remember { mutableStateOf(VaultStore.load(context)) }
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<LoginEntry?>(null) }
    var query by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    fun persist(list: List<LoginEntry>) { entries = list.toMutableList(); VaultStore.save(context, list) }
    MaterialTheme {
        Scaffold(topBar = { TopAppBar(title = { Text("SmartFill") }) },
            floatingActionButton = { FloatingActionButton(onClick = {
                editing = null; title = ""; domain = ""; username = ""; password = ""; notes = ""; showEditor = true
            }) { Text("+") } }) { pad ->
            Column(Modifier.padding(pad).padding(16.dp)) {
                Text("Менеджер паролей", style = MaterialTheme.typography.titleLarge)
                Text("Данные хранятся локально и шифруются Android Keystore.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Поиск по сайту или логину") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    val bm = BiometricManager.from(context)
                    if (bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS && context is FragmentActivity) {
                        val executor = ContextCompat.getMainExecutor(context)
                        val prompt = BiometricPrompt(context, executor, object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { message = "Проверка пройдена." }
                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { message = errString.toString() }
                        })
                        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Проверка личности").setSubtitle("Подтвердите доступ к SmartFill").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL).build())
                    } else message = "Настройте биометрию или блокировку экрана Android."
                }) { Text("Проверить биометрию") }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(entries.filter { query.isBlank() || listOf(it.title,it.domain,it.username).any { s -> s.contains(query,true) } }, key = { it.id }) { item ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Text(item.domain)
                                Text(item.username)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = {
                                        editing = item; title = item.title; domain = item.domain; username = item.username; password = item.password; notes = item.notes; showEditor = true
                                    }) { Text("Изменить") }
                                    TextButton(onClick = { persist(entries.filterNot { it.id == item.id }) }) { Text("Удалить") }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showEditor) AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editing == null) "Новая запись" else "Изменить запись") },
            text = { Column {
                OutlinedTextField(title, { title = it }, label = { Text("Название") }, singleLine = true)
                OutlinedTextField(domain, { domain = it }, label = { Text("Домен или package name") }, singleLine = true)
                OutlinedTextField(username, { username = it }, label = { Text("Логин") }, singleLine = true)
                OutlinedTextField(password, { password = it }, label = { Text("Пароль") }, singleLine = true)
                OutlinedTextField(notes, { notes = it }, label = { Text("Заметки") })
            } },
            confirmButton = { TextButton(onClick = {
                if (title.isNotBlank() && domain.isNotBlank()) {
                    val value = LoginEntry(editing?.id ?: UUID.randomUUID().toString(), title, domain, username, password, notes)
                    persist((entries.filterNot { it.id == value.id } + value))
                } else message = "Заполни название и домен."
                showEditor = false
            }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Отмена") } }
        )
        message?.let { AlertDialog(onDismissRequest = { message = null }, confirmButton = { TextButton(onClick = { message = null }) { Text("ОК") } }, text = { Text(it) }) }
    }
}
