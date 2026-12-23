package dev.cubewhy.notesapp

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import dev.cubewhy.notesapp.core.BiometricHelper
import dev.cubewhy.notesapp.core.NotesApp
import dev.cubewhy.notesapp.ui.NotesAppRoot
import dev.cubewhy.notesapp.ui.screens.LockScreen
import dev.cubewhy.notesapp.ui.theme.NotesAppTheme

class MainActivity : FragmentActivity() {
    private val container get() = (application as NotesApp).container

    private var isUnlocked by mutableStateOf(false)
    private var lockError by mutableStateOf<String?>(null)
    private var pendingOpenNoteId by mutableStateOf<String?>(null)
    private var isAuthenticating: Boolean = false
    private var suppressNextLock: Boolean = false
    private var hasAutoPromptedThisLock: Boolean = false
    private var activePrompt: BiometricPrompt? = null

    private val confirmCredentialLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isAuthenticating = false
        if (result.resultCode == RESULT_OK) {
            lockError = null
            isUnlocked = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        isUnlocked = !container.preferences.settings.value.appLockEnabled
        pendingOpenNoteId = intent?.getStringExtra(EXTRA_OPEN_NOTE_ID)

        setContent {
            val settings by container.preferences.settings.collectAsState()

            LaunchedEffect(settings.blockScreenshots) {
                if (settings.blockScreenshots) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            NotesAppTheme(pureBlack = settings.pureBlackDark) {
                if (settings.appLockEnabled && !isUnlocked) {
                    LockScreen(
                        errorMessage = lockError,
                        onAutoPromptUnlock = {
                            if (!hasAutoPromptedThisLock) {
                                hasAutoPromptedThisLock = true
                                promptUnlock(force = false)
                            }
                        },
                        onManualUnlockClick = {
                            lockError = null
                            promptUnlock(force = true)
                        }
                    )
                } else {
                    NotesAppRoot(
                        container = container,
                        pendingOpenNoteId = pendingOpenNoteId,
                        onPendingNoteHandled = { pendingOpenNoteId = null },
                        onSetAuthenticating = { active -> isAuthenticating = active },
                        onSuppressNextLock = { suppressNextLock = true }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_OPEN_NOTE_ID)?.let { noteId ->
            pendingOpenNoteId = noteId
        }
    }

    override fun onStart() {
        super.onStart()
        if (!container.preferences.settings.value.appLockEnabled) {
            isUnlocked = true
        }
        suppressNextLock = false
    }

    override fun onResume() {
        super.onResume()
        // Recover cleanly if a previous system auth dialog was dismissed without delivering a callback.
        if (!isUnlocked && activePrompt == null) {
            isAuthenticating = false
        }
    }

    override fun onStop() {
        super.onStop()
        val appLockOn = container.preferences.settings.value.appLockEnabled
        if (appLockOn && !isAuthenticating && !suppressNextLock && !isChangingConfigurations) {
            isUnlocked = false
            hasAutoPromptedThisLock = false
            lockError = null
        }
    }

    private fun promptUnlock(force: Boolean) {
        if (!force && isAuthenticating) return
        if (!BiometricHelper.canAuthenticate(this)) {
            isUnlocked = true
            return
        }

        if (force) {
            runCatching { activePrompt?.cancelAuthentication() }
            activePrompt = null
        }

        isAuthenticating = true
        val prompt = BiometricHelper.authenticate(
            activity = this,
            title = getString(R.string.lock_auth_title),
            subtitle = getString(R.string.lock_auth_subtitle),
            onSuccess = {
                activePrompt = null
                isAuthenticating = false
                lockError = null
                isUnlocked = true
            },
            onFailure = { err ->
                activePrompt = null
                isAuthenticating = false
                lockError = err
            }
        )
        activePrompt = prompt

        if (prompt == null) {
            launchKeyguardFallback()
        }
    }

    @Suppress("DEPRECATION")
    private fun launchKeyguardFallback() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return
        val intent = km.createConfirmDeviceCredentialIntent(
            getString(R.string.lock_auth_title),
            getString(R.string.lock_auth_subtitle)
        )
        if (intent != null) {
            isAuthenticating = true
            confirmCredentialLauncher.launch(intent)
        } else {
            isAuthenticating = false
        }
    }

    companion object {
        const val EXTRA_OPEN_NOTE_ID = "extra_open_note_id"
    }
}
