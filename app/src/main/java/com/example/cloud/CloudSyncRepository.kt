package com.example.cloud

import android.content.Context
import com.example.R
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BrushStyle
import com.example.data.model.CustomBrushPreset
import com.example.data.model.ProjectData
import com.example.data.model.SymbolItem
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing cloud backup.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeCloudProjects(uid: String): Flow<List<CloudProjectRecord>> = flow {
        val path = "users/$uid/projects"
        emitAll(
            userDoc(uid).collection("projects")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CloudProjectRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudAssets(uid: String): Flow<List<CloudAssetRecord>> = flow {
        val path = "users/$uid/assets"
        emitAll(
            userDoc(uid).collection("assets")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CloudAssetRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun uploadProject(project: ProjectData): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docId = FirestoreCodec.sanitizeDocId(project.id)
        val path = "users/$uid/projects/$docId"
        return try {
            val payloadMap = FirestoreCodec.jsonObjectToMap(JSONObject(AnimationJsonSerializer.toJson(project)))
            val ref = userDoc(uid).collection("projects").document(docId)
            val existing = ref.get().await()
            val title = project.title.trim().ifBlank { "Untitled" }.take(100)
            val fps = project.fps.coerceIn(1, 60).toLong()
            val frameCount = project.frameCount.coerceIn(1, 2000).toLong()
            val aspect = project.aspectRatio.toDouble().coerceIn(0.1, 10.0)
            val layerCount = project.layers.size.coerceIn(0, 200).toLong()
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "title" to title,
                        "fps" to fps,
                        "frameCount" to frameCount,
                        "aspectRatio" to aspect,
                        "layerCount" to layerCount,
                        "payload" to payloadMap,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "fps" to fps,
                        "frameCount" to frameCount,
                        "aspectRatio" to aspect,
                        "layerCount" to layerCount,
                        "payload" to payloadMap,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudProject(projectId: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docId = FirestoreCodec.sanitizeDocId(projectId)
        val path = "users/$uid/projects/$docId"
        return try {
            userDoc(uid).collection("projects").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun uploadAssets(symbols: List<SymbolItem>): Result<Int> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        var uploaded = 0
        for (sym in symbols.take(60)) {
            val docId = FirestoreCodec.sanitizeDocId(sym.id)
            val path = "users/$uid/assets/$docId"
            try {
                val ref = userDoc(uid).collection("assets").document(docId)
                val existing = ref.get().await()
                val elementsList = sym.elements.take(500).map {
                    FirestoreCodec.jsonObjectToMap(AnimationJsonSerializer.strokeToJsonPublic(it))
                }
                val name = sym.name.trim().ifBlank { "Asset" }.take(64)
                val folder = sym.folder.trim().take(40)
                val tags = sym.tags.trim().take(120)
                if (existing.exists()) {
                    ref.update(
                        mapOf(
                            "name" to name,
                            "folder" to folder,
                            "tags" to tags,
                            "elementCount" to elementsList.size.toLong(),
                            "elements" to elementsList,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                } else {
                    ref.set(
                        mapOf(
                            "userId" to uid,
                            "name" to name,
                            "folder" to folder,
                            "tags" to tags,
                            "elementCount" to elementsList.size.toLong(),
                            "elements" to elementsList,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
                uploaded++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, path)
                return Result.failure(e)
            }
        }
        return Result.success(uploaded)
    }

    suspend fun downloadAssets(uid: String): Result<List<SymbolItem>> {
        val path = "users/$uid/assets"
        return try {
            val snap = userDoc(uid).collection("assets").get().await()
            val items = snap.toObjects(
                CloudAssetRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ).map { rec ->
                val els = rec.elements.mapNotNull { elMap ->
                    runCatching {
                        AnimationJsonSerializer.strokeFromJsonPublic(FirestoreCodec.mapToJsonObject(elMap))
                    }.getOrNull()
                }
                SymbolItem(
                    id = rec.id.ifBlank { java.util.UUID.randomUUID().toString() },
                    name = rec.name.ifBlank { "Asset" },
                    elements = els,
                    createdAt = rec.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                    folder = rec.folder,
                    tags = rec.tags,
                )
            }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun uploadStudioPrefs(
        favorites: List<BrushStyle>,
        recents: List<BrushStyle>,
        presets: List<CustomBrushPreset>,
    ): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "users/$uid/preferences/studio"
        return try {
            val ref = userDoc(uid).collection("preferences").document("studio")
            val existing = ref.get().await()
            val favNames = favorites.map { it.name }.distinct().take(120)
            val recNames = recents.map { it.name }.distinct().take(32)
            val presetMaps = presets.take(48).map { FirestoreCodec.presetToMap(it) }
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "favoriteBrushes" to favNames,
                        "recentBrushes" to recNames,
                        "brushPresets" to presetMaps,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "favoriteBrushes" to favNames,
                        "recentBrushes" to recNames,
                        "brushPresets" to presetMaps,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun downloadStudioPrefs(uid: String): Result<CloudStudioPrefs?> {
        val path = "users/$uid/preferences/studio"
        return try {
            val snap = userDoc(uid).collection("preferences").document("studio").get().await()
            if (!snap.exists()) return Result.success(null)
            Result.success(
                snap.toObject(
                    CloudStudioPrefs::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun decodeProjectRecord(record: CloudProjectRecord): ProjectData? =
        runCatching {
            val json = FirestoreCodec.mapToJsonObject(record.payload).toString()
            AnimationJsonSerializer.fromJson(json)
        }.getOrNull()
}
