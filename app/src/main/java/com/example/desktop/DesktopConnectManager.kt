package com.example.desktop

import android.content.Context
import android.graphics.Bitmap
import com.example.data.repository.AnimationRepository
import com.example.viewmodel.EditorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Process-scoped coordinator owning the Desktop Connect server lifecycle,
 * live QR bitmap, reactive status Flow, and throttled state/preview pushes
 * from the active [EditorViewModel].
 */
object DesktopConnectManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var appContext: Context? = null
    private var repository: AnimationRepository? = null
    private var attachedEditorVm: EditorViewModel? = null
    private var openProjectHandler: ((String) -> Unit)? = null

    private val lifecycleMutex = Mutex()
    private var observeJob: Job? = null
    private var pushJob: Job? = null
    private var lastPushedProjectId: String? = null
    private var lastPushedRevision: Int = -1
    private var lastPushedFrame: Int = -1
    private var lastPushedLayer: Int = -1
    private var lastPushedPlaying: Boolean = false
    private var lastPushedAiRunning: Boolean = false

    val security = DesktopSecurityManager()

    private val bridge by lazy {
        DesktopEditorBridge(
            context = appContext,
            repositoryProvider = { repository },
            editorViewModelProvider = { attachedEditorVm },
            onOpenProjectRequested = { pid -> openProjectHandler?.invoke(pid) },
            onStatusChangedCallback = { refreshStatus() },
            onClientAuthCallback = { clientId, _ ->
                scope.launch(Dispatchers.IO) { pushFrameToClient(clientId) }
            },
        )
    }

    @Volatile
    private var server: DesktopConnectServer? = null

    private val _status = MutableStateFlow(DesktopServerStatus())
    val status: StateFlow<DesktopServerStatus> = _status.asStateFlow()

    private val _qrBitmap = MutableStateFlow<Bitmap?>(null)
    val qrBitmap: StateFlow<Bitmap?> = _qrBitmap.asStateFlow()

    private val _showSheet = MutableStateFlow(false)
    val showSheet: StateFlow<Boolean> = _showSheet.asStateFlow()

    private val _tlsEnabled = MutableStateFlow(false)
    val tlsEnabled: StateFlow<Boolean> = _tlsEnabled.asStateFlow()

    private val _keepAliveInBackground = MutableStateFlow(true)
    val keepAliveInBackground: StateFlow<Boolean> = _keepAliveInBackground.asStateFlow()

    private val _publicBaseUrl = MutableStateFlow<String?>(null)
    val publicBaseUrl: StateFlow<String?> = _publicBaseUrl.asStateFlow()

    private const val PREFS_NAME = "desktop_connect_prefs"
    private const val KEY_PUBLIC_URL = "public_base_url"

    fun init(
        context: Context,
        editorViewModel: EditorViewModel,
        onOpenProject: (String) -> Unit,
    ) {
        val ctx = context.applicationContext
        if (appContext == null) {
            appContext = ctx
            repository = AnimationRepository(ctx)
            val savedUrl = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PUBLIC_URL, null)
                ?.let { DesktopSecurityManager.normalizePublicBaseUrl(it) }
            _publicBaseUrl.value = savedUrl
            security.setAllowedPublicOrigin(savedUrl)
            refreshStatus()
        }
        openProjectHandler = onOpenProject
        if (attachedEditorVm !== editorViewModel) {
            attachedEditorVm = editorViewModel
            startObservingEditor(editorViewModel)
        }
    }

    fun setPublicBaseUrl(rawUrl: String?): Result<Unit> {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            _publicBaseUrl.value = null
            security.setAllowedPublicOrigin(null)
            server?.setPublicBaseUrl(null)
            appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()?.remove(KEY_PUBLIC_URL)?.apply()
            refreshStatus()
            return Result.success(Unit)
        }
        val normalized = DesktopSecurityManager.normalizePublicBaseUrl(trimmed)
            ?: return Result.failure(
                IllegalArgumentException("Enter a root http:// or https:// URL without paths, query strings, or spaces (e.g., https://studio.trycloudflare.com)."),
            )
        _publicBaseUrl.value = normalized
        security.setAllowedPublicOrigin(normalized)
        server?.setPublicBaseUrl(normalized)
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putString(KEY_PUBLIC_URL, normalized)?.apply()
        refreshStatus()
        return Result.success(Unit)
    }

    fun setShowSheet(show: Boolean) {
        _showSheet.value = show
    }

    fun setTlsEnabled(enabled: Boolean) {
        if (_tlsEnabled.value == enabled) return
        _tlsEnabled.value = enabled
        val wasRunning = _status.value.state == DesktopServerState.RUNNING
        if (wasRunning) {
            scope.launch(Dispatchers.IO) {
                lifecycleMutex.withLock {
                    server?.stop()
                    server = null
                    startServerInternal(DesktopProtocol.DEFAULT_PORT)
                }
            }
        } else {
            refreshStatus()
        }
    }

    fun setKeepAliveInBackground(enabled: Boolean) {
        _keepAliveInBackground.value = enabled
        val ctx = appContext ?: return
        if (_status.value.state == DesktopServerState.RUNNING) {
            if (enabled) DesktopConnectService.start(ctx) else DesktopConnectService.stop(ctx)
        }
        refreshStatus()
    }

    fun startServer(preferredPort: Int = DesktopProtocol.DEFAULT_PORT) {
        val ctx = appContext ?: return
        if (repository == null) repository = AnimationRepository(ctx)
        scope.launch(Dispatchers.IO) {
            lifecycleMutex.withLock {
                startServerInternal(preferredPort)
            }
        }
    }

    private fun startServerInternal(preferredPort: Int) {
        val ctx = appContext ?: return
        if (server == null) {
            server = DesktopConnectServer(
                security = security,
                backend = bridge,
                preferredPort = preferredPort,
                allowLoopbackFallback = true,
                useTls = _tlsEnabled.value,
                allowAnyInterface = true,
                initialPublicBaseUrl = _publicBaseUrl.value,
            )
        }
        val res = server?.start()
        refreshStatus()
        if (res?.isSuccess == true && _keepAliveInBackground.value) {
            DesktopConnectService.start(ctx)
        }
    }

    fun stopServer() {
        pushJob?.cancel()
        val ctx = appContext
        scope.launch(Dispatchers.IO) {
            lifecycleMutex.withLock {
                server?.stop()
                server = null
                if (ctx != null) DesktopConnectService.stop(ctx)
                refreshStatus()
            }
        }
    }

    fun toggleServer() {
        if (_status.value.state == DesktopServerState.RUNNING) stopServer() else startServer()
    }

    fun regeneratePairingCode() {
        server?.regeneratePairingCode()
        refreshStatus()
    }

    fun revokeSession(sessionId: String) {
        scope.launch(Dispatchers.IO) {
            server?.revokeSession(sessionId)
            refreshStatus()
        }
    }

    fun disconnectAll() {
        scope.launch(Dispatchers.IO) {
            server?.revokeAllSessions()
            refreshStatus()
        }
    }

    private fun refreshStatus() {
        val base = server?.currentStatus() ?: DesktopServerStatus(
            tlsEnabled = _tlsEnabled.value,
            publicBaseUrl = _publicBaseUrl.value,
        )
        val next = base.copy(
            keepAliveInBackground = _keepAliveInBackground.value,
            publicBaseUrl = base.publicBaseUrl ?: _publicBaseUrl.value,
        )
        _status.value = next
        val urlForQr = next.pairingUrl ?: next.url
        if (next.state == DesktopServerState.RUNNING && !urlForQr.isNullOrBlank()) {
            scope.launch(Dispatchers.Default) {
                val bmp = runCatching { QrCodeGenerator.renderToBitmap(urlForQr, sizePx = 520) }.getOrNull()
                _qrBitmap.value = bmp
            }
        } else {
            _qrBitmap.value = null
        }
    }

    private fun startObservingEditor(vm: EditorViewModel) {
        observeJob?.cancel()
        observeJob = scope.launch {
            vm.uiState.collect { st ->
                val srv = server ?: return@collect
                if (!srv.hasAuthenticatedClients()) return@collect
                val pid = st.project?.id
                val needFrameRender =
                    pid != lastPushedProjectId ||
                        st.revision != lastPushedRevision ||
                        st.currentFrameIndex != lastPushedFrame ||
                        st.activeLayerIndex != lastPushedLayer ||
                        st.isPlaying != lastPushedPlaying
                val aiChanged = st.aiArtistState.isRunning != lastPushedAiRunning
                lastPushedProjectId = pid
                lastPushedRevision = st.revision
                lastPushedFrame = st.currentFrameIndex
                lastPushedLayer = st.activeLayerIndex
                lastPushedPlaying = st.isPlaying
                lastPushedAiRunning = st.aiArtistState.isRunning

                // Throttle state & preview pushes to ~20 fps max while playing / drawing,
                // and ALWAYS perform serialization/rendering on Default and socket I/O on IO
                // (never on Android Main thread, which throws NetworkOnMainThreadException).
                pushJob?.cancel()
                pushJob = scope.launch(Dispatchers.IO) {
                    delay(if (st.isPlaying) 45L else 30L)
                    val editorJson = withContext(Dispatchers.Default) {
                        bridge.serializeEditorState(st)
                    }
                    srv.broadcastEvent("state.updated", editorJson, revision = st.revision)
                    if (needFrameRender || aiChanged) {
                        val packet = withContext(Dispatchers.Default) {
                            bridge.renderPreviewPacket(st, maxEdge = if (st.isPlaying) 720 else 1080)
                        }
                        if (packet != null) {
                            srv.broadcastBinaryFrame(packet.bytes)
                        }
                    }
                }
            }
        }
    }

    private suspend fun pushFrameToClient(clientId: String) {
        val srv = server ?: return
        val vm = attachedEditorVm ?: return
        val snapshot = vm.uiState.value
        val packet = withContext(Dispatchers.Default) {
            bridge.renderPreviewPacket(snapshot, maxEdge = 1080)
        }
        if (packet != null) {
            withContext(Dispatchers.IO) {
                srv.sendBinaryToClient(clientId, packet.bytes)
            }
        }
    }
}
