package com.theveloper.pixelplay.presentation.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.theveloper.pixelplay.data.gdrive.GDriveRepository
import com.theveloper.pixelplay.data.preferences.AppThemeMode
import com.theveloper.pixelplay.data.preferences.LibraryNavigationMode
import com.theveloper.pixelplay.data.preferences.ThemePreferencesRepository
import com.theveloper.pixelplay.data.preferences.UserPreferencesRepository
import com.theveloper.pixelplay.data.repository.MusicRepository
import com.theveloper.pixelplay.data.worker.SyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SetupUiState(
    val mediaPermissionGranted: Boolean = false,
    val notificationsPermissionGranted: Boolean = false,
    val libraryNavigationMode: String = LibraryNavigationMode.COMPACT_PILL,
    val navBarStyle: String = "default",
    val navBarCornerRadius: Int = 28,
    val alarmsPermissionGranted: Boolean = false,
    val appThemeMode: String = AppThemeMode.FOLLOW_SYSTEM,
    val isGDriveLoggedIn: Boolean = false,
    val gDriveUserEmail: String? = null
) {
    val allPermissionsGranted: Boolean
        get() = mediaPermissionGranted &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || notificationsPermissionGranted)
}

sealed interface SetupEvent {
    data class Message(val value: String) : SetupEvent
}

@HiltViewModel
class SetupViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val themePreferencesRepository: ThemePreferencesRepository,
    private val gDriveRepository: GDriveRepository,
    private val syncManager: SyncManager,
    private val musicRepository: MusicRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(SetupUiState())
    val uiState = _uiState.asStateFlow()
    private val _events = MutableSharedFlow<SetupEvent>()
    val events = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            if (!userPreferencesRepository.initialSetupDoneFlow.first()) {
                themePreferencesRepository.initializeAppThemeMode(AppThemeMode.FOLLOW_SYSTEM)
                userPreferencesRepository.setLibraryNavigationMode(LibraryNavigationMode.COMPACT_PILL)
            }
        }

        viewModelScope.launch {
            gDriveRepository.isLoggedInFlow.collect { loggedIn ->
                _uiState.update {
                    it.copy(
                        isGDriveLoggedIn = loggedIn,
                        gDriveUserEmail = gDriveRepository.userEmail
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                userPreferencesRepository.libraryNavigationModeFlow,
                userPreferencesRepository.navBarStyleFlow,
                userPreferencesRepository.navBarCornerRadiusFlow,
                themePreferencesRepository.appThemeModeFlow
            ) { mode, style, radius, appThemeMode ->
                SetupPrefsUpdate(mode, style, radius, appThemeMode)
            }.collect { update ->
                _uiState.update { state ->
                    state.copy(
                        libraryNavigationMode = update.mode,
                        navBarStyle = update.style,
                        navBarCornerRadius = update.radius,
                        appThemeMode = update.appThemeMode
                    )
                }
            }
        }
    }

    private data class SetupPrefsUpdate(
        val mode: String,
        val style: String,
        val radius: Int,
        val appThemeMode: String
    )

    fun refreshGDriveStatus() {
        _uiState.update {
            it.copy(
                isGDriveLoggedIn = gDriveRepository.isLoggedIn,
                gDriveUserEmail = gDriveRepository.userEmail
            )
        }
    }

    fun checkPermissions(context: Context) {
        val mediaPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

        val notificationsPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        _uiState.update {
            it.copy(
                mediaPermissionGranted = mediaPermissionGranted,
                notificationsPermissionGranted = notificationsPermissionGranted
            )
        }
    }

    fun setAppThemeMode(mode: String) {
        viewModelScope.launch {
            themePreferencesRepository.setAppThemeMode(mode)
        }
    }

    fun setLibraryNavigationMode(mode: String) {
        viewModelScope.launch {
            userPreferencesRepository.setLibraryNavigationMode(mode)
        }
    }

    fun setNavBarStyle(style: String) {
        viewModelScope.launch {
            userPreferencesRepository.setNavBarStyle(style)
        }
    }

    fun setNavBarCornerRadius(radius: Int) {
        viewModelScope.launch {
            userPreferencesRepository.setNavBarCornerRadius(radius)
        }
    }

    fun setSetupComplete() {
        viewModelScope.launch {
            userPreferencesRepository.setInitialSetupDone(true)
            themePreferencesRepository.setAppThemeMode(AppThemeMode.FOLLOW_SYSTEM)
            userPreferencesRepository.setLibraryNavigationMode(LibraryNavigationMode.COMPACT_PILL)
            syncManager.fullSync()
        }
    }
}
