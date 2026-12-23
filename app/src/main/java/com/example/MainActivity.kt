package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.BuildConfig
import com.example.data.firebase.CloudSyncRepository
import com.example.data.local.AppDatabase
import com.example.data.local.LanguageStore
import com.example.data.offline.EpisodeCheckWorker
import com.example.data.offline.NetworkMonitor
import com.example.data.offline.NotificationHelper
import com.example.data.offline.OfflineDownloadManager
import com.example.data.remote.HttpClientProvider
import com.example.data.remote.MediaRepository
import com.example.model.AppLanguage
import com.example.navigation.KuroMainShell
import com.example.security.GoogleAuthManager
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.KuroStreamTheme
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.stringsFor
import com.example.ui.tv.KuroTvShell
import com.example.ui.tv.KuroTvTheme
import com.example.ui.tv.isTvDevice
import com.example.ui.update.UpdateDialog
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateChecker.UpdateInfo
import com.example.ui.viewmodel.KuroStreamViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        HttpClientProvider.init(applicationContext)
        NotificationHelper.ensureChannels(this)
        EpisodeCheckWorker.schedule(this)
        setContent {
            KuroStreamTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isTv = remember(context) { isTvDevice(context) }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val languageStore = remember(context) { LanguageStore(context.applicationContext) }
    val localLanguage by languageStore.languageFlow.collectAsStateWithLifecycle(initialValue = AppLanguage.EN)

    var pendingUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    LaunchedEffect(Unit) {
        val info = AppUpdateChecker.checkOnce(context.applicationContext, BuildConfig.VERSION_NAME)
        if (info != null && !AppUpdateChecker.dismissedThisProcess) pendingUpdate = info
    }

    var currentUser by remember { mutableStateOf(runCatching { Firebase.auth.currentUser }.getOrNull()) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    // Debug-only guest session so catalogs, reader and players can be exercised on a device
    // without a real Firebase project or Google account; release builds keep the sign-in gate.
    val guestUid = if (BuildConfig.DEBUG) "debug-guest" else null
    val user = currentUser
    if (user == null && guestUid == null) {
        CompositionLocalProvider(LocalAppStrings provides stringsFor(localLanguage)) {
            AuthScreen(
                currentLanguage = localLanguage,
                onSelectLanguage = { lang ->
                    scope.launch { languageStore.setLanguage(lang) }
                },
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            )
        }
    } else {
        val uid = user?.uid ?: guestUid!!
        key(uid) {
            val kuroViewModel: KuroStreamViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val firestore = FirebaseFirestore.getInstance(databaseId)
                        val db = AppDatabase.getInstance(app)
                        val cloudRepo = CloudSyncRepository(
                            firestore,
                            guestUserId = if (user == null) guestUid else null,
                        )
                        val mediaRepo = MediaRepository(db.catalogCacheDao())
                        val downloadManager = OfflineDownloadManager(
                            context = app,
                            downloadDao = db.downloadDao(),
                            mediaRepository = mediaRepo,
                            cloudSyncRepository = cloudRepo,
                        )
                        val networkMonitor = NetworkMonitor(app)
                        KuroStreamViewModel(
                            appContext = app,
                            cloudRepo = cloudRepo,
                            mediaRepo = mediaRepo,
                            downloadManager = downloadManager,
                            networkMonitor = networkMonitor,
                            languageStore = LanguageStore(app),
                            currentUserId = uid,
                        )
                    }
                }
            )
            val prefs by kuroViewModel.preferences.collectAsStateWithLifecycle()
            val activeLanguage = if (prefs.id.isNotBlank()) prefs.parsedAppLanguage else localLanguage
            LaunchedEffect(prefs.id, prefs.appLanguage) {
                if (prefs.id.isNotBlank() && prefs.parsedAppLanguage != localLanguage) {
                    languageStore.setLanguage(prefs.parsedAppLanguage)
                }
            }
            CompositionLocalProvider(LocalAppStrings provides stringsFor(activeLanguage)) {
                if (isTv) {
                    KuroTvTheme {
                        KuroTvShell(
                            viewModel = kuroViewModel,
                            onSignOut = {
                                GoogleAuthManager.signOut(credentialManager, scope) {
                                    currentUser = null
                                }
                            },
                        )
                    }
                } else {
                    KuroMainShell(
                        viewModel = kuroViewModel,
                        onSignOut = {
                            GoogleAuthManager.signOut(credentialManager, scope) {
                                currentUser = null
                            }
                        },
                    )
                }
            }
        }
    }

    pendingUpdate?.let { info ->
        UpdateDialog(
            version = info.version,
            releaseNotes = info.releaseNotes,
            onUpdate = {
                pendingUpdate = null
                scope.launch {
                    AppUpdateChecker.applyUpdate(context.applicationContext, info)
                }
            },
            onLater = {
                AppUpdateChecker.dismissedThisProcess = true
                pendingUpdate = null
            },
        )
    }
}
