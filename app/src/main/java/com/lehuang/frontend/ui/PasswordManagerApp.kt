package com.lehuang.frontend.ui

import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable
import com.lehuang.frontend.model.VaultEntry
import com.lehuang.frontend.ui.screens.ArchiveScreen
import com.lehuang.frontend.ui.screens.ChangeAccountPasswordScreen
import com.lehuang.frontend.ui.screens.ChangeMasterPasswordScreen
import com.lehuang.frontend.ui.screens.EntryDetailScreen
import com.lehuang.frontend.ui.screens.EntryEditorScreen
import com.lehuang.frontend.ui.screens.LoginScreen
import com.lehuang.frontend.ui.screens.MasterPasswordSetupScreen
import com.lehuang.frontend.ui.screens.SettingsScreen
import com.lehuang.frontend.ui.screens.UnlockScreen
import com.lehuang.frontend.ui.screens.VaultListScreen

@Serializable private data object VaultRoute
@Serializable private data object ArchiveRoute
@Serializable private data object SettingsRoute
@Serializable private data class DetailRoute(val id: String)
@Serializable private data class EditorRoute(val id: String? = null)
@Serializable private data object ChangeMasterRoute
@Serializable private data object ChangeAccountRoute

@Composable
fun PasswordManagerApp(
    viewModel: AppViewModel,
    biometric: BiometricCoordinator,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is AppEvent.Message -> snackbar.showSnackbar(event.text)
            }
        }
    }
    Box(modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state.gate,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "app gate",
        ) { gate ->
            when (gate) {
                AppGate.Login -> LoginScreen(
                    busy = state.busy,
                    initialUsername = state.username,
                    onLogin = viewModel::login,
                    onRegister = viewModel::register,
                )
                AppGate.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                AppGate.Setup -> MasterPasswordSetupScreen(
                    busy = state.busy,
                    biometricSupported = biometric.isAvailable,
                    onSetup = { password, confirmation, enableBiometric ->
                        viewModel.setupMasterPassword(password, confirmation) {
                            if (enableBiometric) enableBiometric(viewModel, biometric)
                        }
                    },
                )
                AppGate.Locked -> UnlockScreen(
                    username = state.username,
                    busy = state.busy,
                    biometricEnabled = state.biometricAvailable && biometric.isAvailable,
                    onUnlock = viewModel::unlock,
                    onBiometric = { unlockWithBiometric(viewModel, biometric) },
                    onLogout = viewModel::logout,
                )
                AppGate.Main -> MainNavigation(state, viewModel, biometric)
            }
        }
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }
    state.conflictVersion?.let {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("发现同步冲突") },
            text = { Text("选择保留本地密码库，或使用云端版本。") },
            confirmButton = { TextButton(onClick = viewModel::resolveConflictKeepLocal) { Text("保留本地") } },
            dismissButton = { TextButton(onClick = viewModel::resolveConflictUseCloud) { Text("使用云端") } },
        )
    }
}

@Composable
private fun MainNavigation(state: AppUiState, viewModel: AppViewModel, biometric: BiometricCoordinator) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val showBottomBar = backStack?.destination?.let {
        it.hasRoute<VaultRoute>() || it.hasRoute<ArchiveRoute>() || it.hasRoute<SettingsRoute>()
    } ?: true
    Scaffold(
        bottomBar = {
            if (showBottomBar) NavigationBar {
                NavigationBarItem(
                    selected = backStack?.destination?.hasRoute<VaultRoute>() == true,
                    onClick = { navController.navigate(VaultRoute) { launchSingleTop = true; restoreState = true; popUpTo(VaultRoute) { saveState = true } } },
                    icon = { Icon(Icons.Rounded.Lock, contentDescription = "密码库") },
                    label = { Text("密码库") },
                )
                NavigationBarItem(
                    selected = backStack?.destination?.hasRoute<ArchiveRoute>() == true,
                    onClick = { navController.navigate(ArchiveRoute) { launchSingleTop = true; restoreState = true; popUpTo(VaultRoute) { saveState = true } } },
                    icon = { Icon(Icons.Rounded.Archive, contentDescription = "归档") },
                    label = { Text("归档") },
                )
                NavigationBarItem(
                    selected = backStack?.destination?.hasRoute<SettingsRoute>() == true,
                    onClick = { navController.navigate(SettingsRoute) { launchSingleTop = true; restoreState = true; popUpTo(VaultRoute) { saveState = true } } },
                    icon = { Icon(Icons.Rounded.Person, contentDescription = "我的") },
                    label = { Text("我的") },
                )
            }
        },
    ) { padding ->
        NavHost(navController, startDestination = VaultRoute, modifier = Modifier.fillMaxSize().padding(padding)) {
            composable<VaultRoute> {
                VaultListScreen(
                    entries = state.entries,
                    syncStatus = state.syncStatus,
                    onEntry = { navController.navigate(DetailRoute(it)) },
                    onAdd = { navController.navigate(EditorRoute()) },
                    onArchive = viewModel::archiveEntry,
                    modifier = Modifier,
                )
            }
            composable<ArchiveRoute> {
                ArchiveScreen(
                    entries = state.entries,
                    onEntry = { navController.navigate(DetailRoute(it)) },
                    onRestore = viewModel::restoreEntry,
                    onDelete = viewModel::deleteEntryPermanently,
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    username = state.username,
                    serverUrl = state.serverUrl,
                    syncStatus = state.syncStatus,
                    biometricSupported = biometric.isAvailable,
                    biometricEnabled = state.biometricAvailable,
                    onSync = viewModel::retrySync,
                    onBiometricChange = { enabled -> if (enabled) enableBiometric(viewModel, biometric) else viewModel.disableBiometrics() },
                    onChangeMasterPassword = { navController.navigate(ChangeMasterRoute) },
                    onChangeAccountPassword = { navController.navigate(ChangeAccountRoute) },
                    onServerUrl = viewModel::updateServerUrl,
                    onLogout = viewModel::logout,
                )
            }
            composable<DetailRoute> { entry ->
                val id = entry.toRoute<DetailRoute>().id
                viewModel.entry(id)?.let { item ->
                    EntryDetailScreen(
                        entry = item,
                        biometricEnabled = state.biometricAvailable && biometric.isAvailable,
                        onBack = navController::popBackStack,
                        onEdit = { navController.navigate(EditorRoute(item.id)) },
                        onBiometricVerify = { callback ->
                            biometric.authenticate("查看账密", item.title, onSuccess = { callback(true) }, onError = viewModel::showMessage)
                        },
                        onMasterVerify = viewModel::verifyMasterPassword,
                        onMessage = viewModel::showMessage,
                    )
                }
            }
            composable<EditorRoute> { entry ->
                val existing = entry.toRoute<EditorRoute>().id?.let(viewModel::entry)
                EntryEditorScreen(
                    existing = existing,
                    onBack = navController::popBackStack,
                    onSave = { item -> viewModel.upsertEntry(item) { navController.popBackStack() } },
                )
            }
            composable<ChangeMasterRoute> {
                ChangeMasterPasswordScreen(
                    busy = state.busy,
                    onBack = navController::popBackStack,
                    onChange = { old, new, confirmation -> viewModel.changeMasterPassword(old, new, confirmation) { navController.popBackStack() } },
                )
            }
            composable<ChangeAccountRoute> {
                ChangeAccountPasswordScreen(
                    busy = state.busy,
                    onBack = navController::popBackStack,
                    onChange = { old, new, confirmation -> viewModel.changeAccountPassword(old, new, confirmation) {} },
                )
            }
        }
    }
}

private fun enableBiometric(viewModel: AppViewModel, biometric: BiometricCoordinator) {
    val key = viewModel.currentKeyCopy() ?: return
    runCatching {
        val cipher = viewModel.biometricKeyStore().createEncryptionCipher()
        biometric.authenticate(
            title = "启用指纹解锁",
            subtitle = "验证指纹",
            cipher = cipher,
            onSuccess = { authenticatedCipher ->
                try {
                    val actual = authenticatedCipher ?: return@authenticate
                    val wrapped = viewModel.biometricKeyStore().wrapKey(actual, key)
                    viewModel.saveBiometricMaterial(wrapped, actual.iv)
                } finally {
                    key.fill(0)
                }
            },
            onError = { key.fill(0); viewModel.showMessage(it) },
        )
    }.onFailure { key.fill(0); viewModel.showMessage("无法启用指纹：${it.message}") }
}

private fun unlockWithBiometric(viewModel: AppViewModel, biometric: BiometricCoordinator) {
    val material = viewModel.biometricMaterial() ?: return
    try {
        val cipher = viewModel.biometricKeyStore().createDecryptionCipher(material.iv)
        biometric.authenticate(
            title = "解锁密码库",
            subtitle = "验证指纹",
            cipher = cipher,
            onSuccess = { authenticatedCipher ->
                val actual = authenticatedCipher ?: return@authenticate
                val key = viewModel.biometricKeyStore().unwrapKey(actual, material.wrappedKey)
                viewModel.unlockWithBiometricKey(key)
            },
            onError = viewModel::showMessage,
        )
    } catch (_: KeyPermanentlyInvalidatedException) {
        viewModel.disableBiometrics()
        viewModel.showMessage("指纹信息已变化，请使用主密码解锁")
    } catch (error: Exception) {
        viewModel.showMessage("无法使用指纹：${error.message}")
    }
}
