package com.ayomancing.surfia.navigation

import com.ayomancing.surfia.ui.screens.child.ParentPasswordDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.ayomancing.surfia.child.browser.BrowserViewModel
import com.ayomancing.surfia.child.browser.SurfiaBrowserScreen
import com.ayomancing.surfia.child.monitor.rememberMonitorRunning
import android.provider.Settings
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ayomancing.surfia.R
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.di.appContainer
import com.ayomancing.surfia.permissions.AccessibilityGuide
import com.ayomancing.surfia.permissions.rememberSurfiaPermissions
import com.ayomancing.surfia.ui.screens.child.SaviorScreen
import com.ayomancing.surfia.ui.screens.onboarding.AccessibilityGuideDialog
import com.ayomancing.surfia.ui.screens.onboarding.AturUlangKataSandiScreen
import com.ayomancing.surfia.ui.screens.onboarding.ChildOption
import com.ayomancing.surfia.ui.screens.onboarding.LoginScreen
import com.ayomancing.surfia.ui.screens.onboarding.LupaKataSandiScreen
import com.ayomancing.surfia.ui.screens.onboarding.PerizinanScreen
import com.ayomancing.surfia.ui.screens.onboarding.PilihAnakScreen
import com.ayomancing.surfia.ui.screens.onboarding.RegisterScreen
import com.ayomancing.surfia.ui.screens.onboarding.ResetPasswordStep
import com.ayomancing.surfia.ui.screens.onboarding.VerifikasiEmailScreen
import com.ayomancing.surfia.ui.screens.parent.ChildFormDialog
import com.ayomancing.surfia.ui.viewmodel.ChildrenViewModel
import com.ayomancing.surfia.ui.viewmodel.EmailVerificationViewModel
import com.ayomancing.surfia.ui.viewmodel.ForgotPasswordViewModel
import com.ayomancing.surfia.ui.viewmodel.LoginViewModel
import com.ayomancing.surfia.ui.viewmodel.MessageViewModel
import com.ayomancing.surfia.ui.viewmodel.RegisterViewModel
import com.ayomancing.surfia.ui.viewmodel.ResetPasswordViewModel
import com.ayomancing.surfia.ui.viewmodel.SaviorViewModel

/*
 * Stateful "route" composables of onboarding, the account and the child device. Each one owns
 * its ViewModel, collects its state and renders the matching stateless screen (ui/screens),
 * which only gets values and callbacks. Navigation is hoisted too: a route reports what happened
 * ("logged in", "child chosen") and SurfiaNavHost decides where that leads.
 */

/** Shows a ViewModel's one-off messages as toasts while its screen is shown. */
@Composable
internal fun ShowMessages(vm: MessageViewModel) {
    val context = LocalContext.current
    LaunchedEffect(vm) {
        vm.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
}

/** "Belum tersedia" toast for buttons whose screen isn't designed yet. */
@Composable
internal fun rememberComingSoon(): () -> Unit {
    val context = LocalContext.current
    return { Toast.makeText(context, R.string.nav_coming_soon, Toast.LENGTH_SHORT).show() }
}

@Composable
fun PerizinanRoute(onContinue: () -> Unit) {
    val permissions = rememberSurfiaPermissions()
    PerizinanScreen(
        permissions = permissions.items,
        onPermissionClick = permissions.onClick,
        onContinue = onContinue,
        highlightedIndex = permissions.highlightedIndex,
    )
    permissions.accessibilityGuide?.let { guide ->
        AccessibilityGuideDialog(
            available = guide == AccessibilityGuide.Steps,
            onOpenSettings = permissions.onOpenAccessibilitySettings,
            onDismiss = permissions.onDismissGuide,
        )
    }
}

@Composable
fun LoginRoute(
    onLoggedIn: (emailVerified: Boolean) -> Unit,
    onRegister: () -> Unit,
    onForgotPassword: (email: String) -> Unit,
) {
    val container = LocalContext.current.appContainer
    val vm = viewModel { LoginViewModel(container.auth, createSavedStateHandle()) }
    ShowMessages(vm)
    val form by vm.form.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    LoginScreen(
        form = form,
        onFormChange = vm::onFormChange,
        onLogin = { vm.login(onLoggedIn) },
        onForgotPassword = { onForgotPassword(form.email.trim()) },
        onRegister = onRegister,
        busy = busy,
    )
}

/** Lupa Kata Sandi: its own screen, prefilled with the email typed on Login. */
@Composable
fun LupaKataSandiRoute(initialEmail: String, onBackToLogin: () -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel { ForgotPasswordViewModel(container.auth, createSavedStateHandle(), initialEmail) }
    ShowMessages(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    LupaKataSandiScreen(
        email = state.email,
        onEmailChange = vm::onEmailChange,
        sending = state.sending,
        sentTo = state.sentTo,
        resendInSeconds = state.resendInSeconds,
        onSend = vm::send,
        onChangeEmail = vm::editEmail,
        onBackToLogin = onBackToLogin,
    )
}

/**
 * Atur Ulang Kata Sandi, from the link in the reset email. [onPasswordChanged] after a new
 * password was saved and "Masuk" tapped; [onClose] to give up on a used or expired link, or
 * [onRequestNewLink] to ask for another one.
 */
@Composable
fun AturUlangKataSandiRoute(
    oobCode: String,
    onRequestNewLink: () -> Unit,
    onPasswordChanged: () -> Unit,
    onClose: () -> Unit,
) {
    val container = LocalContext.current.appContainer
    val vm = viewModel(key = oobCode) { ResetPasswordViewModel(container.auth, oobCode) }
    ShowMessages(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    AturUlangKataSandiScreen(
        step = state.step,
        password = state.password,
        confirmPassword = state.confirmPassword,
        saving = state.saving,
        onPasswordChange = vm::onPasswordChange,
        onConfirmChange = vm::onConfirmChange,
        onSave = vm::save,
        onRequestNewLink = onRequestNewLink,
        onLogin = { if (state.step is ResetPasswordStep.Done) onPasswordChanged() else onClose() },
    )
}

@Composable
fun RegisterRoute(onRegistered: () -> Unit, onLogin: () -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel { RegisterViewModel(container.auth, createSavedStateHandle()) }
    ShowMessages(vm)
    val form by vm.form.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    RegisterScreen(
        form = form,
        onFormChange = vm::onFormChange,
        onRegister = { vm.register(onRegistered) },
        onLogin = onLogin,
        onTermsClick = rememberComingSoon(),
        busy = busy,
    )
}

@Composable
fun VerifikasiEmailRoute(onVerified: () -> Unit, onChangeAccount: () -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel { EmailVerificationViewModel(container.auth) }
    ShowMessages(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.verified) {
        if (state.verified) onVerified()
    }
    // While the screen is visible (also right after coming back from the mail app), keep
    // checking whether the link was tapped; there is no button for it.
    LifecycleResumeEffect(vm) {
        vm.startWatching()
        onPauseOrDispose { vm.stopWatching() }
    }
    VerifikasiEmailScreen(
        email = state.email,
        resendInSeconds = state.resendInSeconds,
        onResend = vm::resend,
        onChangeAccount = onChangeAccount,
        sending = state.sending,
        hint = if (container.isDemo) stringResource(R.string.verify_demo_hint) else null,
    )
}

@Composable
fun PilihAnakRoute(onChildChosen: (childId: String) -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel { ChildrenViewModel(container.family) }
    ShowMessages(vm)
    val children by vm.children.collectAsStateWithLifecycle()
    // Whether the dialog is open is UI state of this screen only: rememberSaveable is enough.
    var adding by rememberSaveable { mutableStateOf(false) }
    PilihAnakScreen(
        children = children.map { ChildOption(it.id, it.name) },
        onSelectChild = onChildChosen,
        onAddChild = { adding = true },
    )
    if (adding) {
        ChildFormDialog(
            isEdit = false,
            initialName = "",
            initialBirthDate = null,
            initialGender = Gender.Male,
            onSave = { name, birthDate, gender -> vm.save(null, name, birthDate, gender) { adding = false } },
            onDismiss = { adding = false },
        )
    }
}

/** The child device's own screen: its Savior switch, and the way into Surfia's browser. */
@Composable
fun SaviorRoute(childId: String, onOpenBrowser: () -> Unit, onOpenSettings: () -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel(key = childId) { SaviorViewModel(container.family, childId, container.auth) }
    ShowMessages(vm)
    val child by vm.child.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val active = child?.saviorActive == true
    val running = rememberMonitorRunning()
    val context = LocalContext.current
    var askingPassword by rememberSaveable { mutableStateOf(false) }
    SaviorScreen(
        isActive = active,
        // Off needs the parent's password; on needs nothing.
        onToggle = { if (active) askingPassword = true else vm.setActive(true) },
        serviceRunning = running,
        onOpenAccessibility = {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        },
        onOpenBrowser = onOpenBrowser,
        onOpenSettings = onOpenSettings,
    )
    if (askingPassword && active) {
        ParentPasswordDialog(
            busy = busy,
            onConfirm = { password -> vm.turnOff(password) { askingPassword = false } },
            onDismiss = { if (!busy) askingPassword = false },
        )
    }
}

/**
 * Surfia's child browser on [url] (blank: its start page). Waits for the child's profile (from
 * the local cache, at once) because incidents carry the child's name.
 */
@Composable
fun BrowserRoute(childId: String, url: String, onExit: () -> Unit) {
    val container = LocalContext.current.appContainer
    val children by container.family.children().collectAsStateWithLifecycle(initialValue = null)
    val child = children?.firstOrNull { it.id == childId }
    if (child == null) {
        // A moment on a cold start (the profile comes from the local cache): show that it's loading.
        Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    val vm = viewModel(key = "browser-$childId") {
        BrowserViewModel(
            container.classifier, container.family, child.id, child.name,
            log = { android.util.Log.d("SurfiaBrowser", it) },
        )
    }
    // Each new address (from the Savior screen or another browser) is opened once.
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(url) {
        if (url.isNotBlank() && opened != url) {
            opened = url
            vm.onUrlSubmitted(url)
        }
    }
    SurfiaBrowserScreen(viewModel = vm, onExit = onExit)
}
