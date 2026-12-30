package com.example.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface AiSecretCipher {
    fun encrypt(plainText: String): String
    fun decrypt(cipherText: String): String
}

/**
 * Hardware-backed Android Keystore AES-GCM cipher used to encrypt user-entered API keys at rest.
 */
object AndroidKeystoreSecretCipher : AiSecretCipher {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "weanimate_ai_provider_vault_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    override fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(1 + iv.size + encrypted.size)
        packed[0] = iv.size.toByte()
        System.arraycopy(iv, 0, packed, 1, iv.size)
        System.arraycopy(encrypted, 0, packed, 1 + iv.size, encrypted.size)
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    override fun decrypt(cipherText: String): String {
        val packed = Base64.decode(cipherText, Base64.NO_WRAP)
        val ivLen = packed[0].toInt() and 0xFF
        val iv = packed.copyOfRange(1, 1 + ivLen)
        val enc = packed.copyOfRange(1 + ivLen, packed.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(enc), Charsets.UTF_8)
    }
}

/**
 * Persistent store for built-in + custom AI providers, selected active provider/model,
 * and encrypted API keys kept strictly inside [noBackupFilesDir].
 */
class AiProviderStore(
    private val storageDir: File,
    private val cipher: AiSecretCipher = AndroidKeystoreSecretCipher,
) {
    constructor(context: Context) : this(
        storageDir = File(context.applicationContext.noBackupFilesDir, "ai_providers"),
        cipher = AndroidKeystoreSecretCipher,
    )

    private val configFile: File get() = File(storageDir, "providers_config.json")
    private val keysFile: File get() = File(storageDir, "provider_keys.enc")

    fun loadRegistry(): AiProviderRegistryState {
        val defaults = AiDefaultProviders.all
        val loadedConfig = readConfigJson()
        val mergedProviders = if (loadedConfig == null) {
            defaults
        } else {
            val savedById = loadedConfig.providers.associateBy { it.id }
            val builtIns = defaults.map { def ->
                val override = savedById[def.id]
                if (override == null) def
                else {
                    val retired = AiDefaultProviders.retiredModelIdsByProvider[def.id].orEmpty()
                    val hadRetired = override.models.any { it.id in retired }
                    val keptModels = override.models.filterNot { it.id in retired }
                    val mergedModels = keptModels.ifEmpty { def.models }
                    def.copy(
                        baseUrl = override.baseUrl.ifBlank { def.baseUrl },
                        supportsVision = if (def.id == AiDefaultProviders.NVIDIA_ID && hadRetired) def.supportsVision else override.supportsVision,
                        models = mergedModels,
                        enabled = override.enabled,
                    )
                }
            }
            val customOnly = loadedConfig.providers.filter { !it.isBuiltIn && AiDefaultProviders.byId(it.id) == null }
            builtIns + customOnly
        }

        val keyMap = readKeysMap()
        val activeProviderId = loadedConfig?.activeProviderId
            ?.takeIf { id -> mergedProviders.any { it.id == id } }
            ?: AiDefaultProviders.GEMINI_ID
        val activeProvider = mergedProviders.firstOrNull { it.id == activeProviderId } ?: mergedProviders.first()
        val activeModelId = loadedConfig?.activeModelId
            ?.takeIf { mId -> activeProvider.models.any { it.id == mId } }
            ?: activeProvider.models.firstOrNull()?.id
            ?: AiStudioModelOption.DEFAULT.modelId

        return AiProviderRegistryState(
            providers = mergedProviders,
            activeProviderId = activeProvider.id,
            activeModelId = activeModelId,
            configuredKeyIds = keyMap.keys,
            maskedKeyHints = keyMap.mapValues { (_, v) -> maskApiKeyHint(v) },
            roleAssignments = loadedConfig?.roleAssignments.orEmpty(),
            imageGenMode = loadedConfig?.imageGenMode ?: AiImageGenMode.AUTO,
        )
    }

    fun saveRegistry(state: AiProviderRegistryState) {
        if (!storageDir.exists()) storageDir.mkdirs()
        val arr = JSONArray()
        state.providers.forEach { p ->
            val modelsArr = JSONArray()
            p.models.forEach { m ->
                modelsArr.put(
                    JSONObject().apply {
                        put("id", m.id.trim())
                        put("displayName", m.displayName.trim().ifBlank { m.id.trim() })
                        put("supportsVision", m.supportsVision)
                        put("maxOutputTokens", m.maxOutputTokens.coerceIn(1024, 65_536))
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name.trim())
                    put("protocol", p.protocol.name)
                    put("baseUrl", p.baseUrl.trim())
                    put("isBuiltIn", p.isBuiltIn)
                    put("requiresApiKey", p.requiresApiKey)
                    put("supportsVision", p.supportsVision)
                    put("enabled", p.enabled)
                    put("accentColorArgb", p.accentColorArgb)
                    put("description", p.description)
                    put("models", modelsArr)
                }
            )
        }
        val rolesObj = JSONObject()
        state.roleAssignments.forEach { (role, ref) ->
            rolesObj.put(
                role.name,
                JSONObject()
                    .put("providerId", ref.providerId)
                    .put("modelId", ref.modelId),
            )
        }
        val root = JSONObject().apply {
            put("activeProviderId", state.activeProviderId)
            put("activeModelId", state.activeModelId)
            put("imageGenMode", state.imageGenMode.name)
            put("roleAssignments", rolesObj)
            put("providers", arr)
        }
        writeAtomically(configFile, root.toString())
    }

    fun getApiKey(providerId: String): String = readKeysMap()[providerId].orEmpty()

    fun saveApiKey(providerId: String, apiKey: String) {
        val clean = apiKey.trim()
        val map = readKeysMap().toMutableMap()
        if (clean.isEmpty()) {
            map.remove(providerId)
        } else {
            map[providerId] = clean
        }
        writeKeysMap(map)
    }

    fun clearApiKey(providerId: String) {
        val map = readKeysMap().toMutableMap()
        if (map.remove(providerId) != null) {
            writeKeysMap(map)
        }
    }

    fun upsertProvider(config: AiProviderConfig): AiProviderRegistryState {
        val cur = loadRegistry()
        val existingIdx = cur.providers.indexOfFirst { it.id == config.id }
        val updatedList = if (existingIdx >= 0) {
            cur.providers.toMutableList().also { it[existingIdx] = config }
        } else {
            cur.providers + config
        }
        // loadRegistry() normalises the active model against the provider's *previous* model
        // list, so a model that was just added and selected in the editor but not yet saved
        // would be silently dropped here. Carry the raw selection over and let the registry
        // re-validate it against the updated list.
        val raw = readConfigJson()
        val rawModelId = raw?.activeModelId?.takeIf { it.isNotBlank() }
        val rawProviderId = raw?.activeProviderId?.takeIf { it.isNotBlank() }
        val next = cur.copy(
            providers = updatedList,
            activeProviderId = rawProviderId?.takeIf { id -> updatedList.any { it.id == id } }
                ?: cur.activeProviderId,
            activeModelId = rawModelId ?: cur.activeModelId,
        )
        saveRegistry(next)
        return loadRegistry()
    }

    fun deleteCustomProvider(providerId: String): AiProviderRegistryState {
        val cur = loadRegistry()
        val target = cur.providers.firstOrNull { it.id == providerId } ?: return cur
        if (target.isBuiltIn) return cur
        clearApiKey(providerId)
        val remaining = cur.providers.filterNot { it.id == providerId }
        val nextActiveProvider = if (cur.activeProviderId == providerId) {
            remaining.firstOrNull { it.id == AiDefaultProviders.GEMINI_ID } ?: remaining.first()
        } else {
            remaining.firstOrNull { it.id == cur.activeProviderId } ?: remaining.first()
        }
        val nextActiveModel = if (cur.activeProviderId == providerId) {
            nextActiveProvider.models.firstOrNull()?.id ?: AiStudioModelOption.DEFAULT.modelId
        } else cur.activeModelId
        val next = cur.copy(
            providers = remaining,
            activeProviderId = nextActiveProvider.id,
            activeModelId = nextActiveModel,
        )
        saveRegistry(next)
        return loadRegistry()
    }

    fun selectActive(providerId: String, modelId: String): AiProviderRegistryState {
        val cur = loadRegistry()
        val provider = cur.providers.firstOrNull { it.id == providerId } ?: return cur
        val resolvedModel = modelId.trim().takeIf { it.isNotEmpty() }
            ?: provider.models.firstOrNull()?.id
            ?: return cur
        val next = cur.copy(activeProviderId = provider.id, activeModelId = resolvedModel)
        saveRegistry(next)
        return next
    }

    fun resetBuiltInProvider(providerId: String): AiProviderRegistryState {
        val def = AiDefaultProviders.byId(providerId) ?: return loadRegistry()
        return upsertProvider(def)
    }

    fun saveRoleAssignment(role: AiModelRole, ref: AiModelRoleRef?): AiProviderRegistryState {
        val cur = loadRegistry()
        val nextRoles = cur.roleAssignments.toMutableMap()
        if (ref == null || ref.providerId.isBlank() || ref.modelId.isBlank()) {
            nextRoles.remove(role)
        } else {
            nextRoles[role] = ref
        }
        val next = cur.copy(roleAssignments = nextRoles)
        saveRegistry(next)
        return next
    }

    fun saveImageGenMode(mode: AiImageGenMode): AiProviderRegistryState {
        val cur = loadRegistry()
        val next = cur.copy(imageGenMode = mode)
        saveRegistry(next)
        return next
    }

    private data class LoadedConfig(
        val activeProviderId: String,
        val activeModelId: String,
        val providers: List<AiProviderConfig>,
        val roleAssignments: Map<AiModelRole, AiModelRoleRef>,
        val imageGenMode: AiImageGenMode,
    )

    private fun readConfigJson(): LoadedConfig? {
        if (!configFile.exists()) return null
        return runCatching {
            val root = JSONObject(configFile.readText())
            val arr = root.optJSONArray("providers") ?: JSONArray()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").trim()
                    val name = o.optString("name", "").trim()
                    if (id.isEmpty() || name.isEmpty()) continue
                    val protocol = runCatching {
                        AiProviderProtocol.valueOf(o.optString("protocol", "OPENAI_COMPATIBLE"))
                    }.getOrDefault(AiProviderProtocol.OPENAI_COMPATIBLE)
                    val modelsArr = o.optJSONArray("models") ?: JSONArray()
                    val models = buildList {
                        for (j in 0 until modelsArr.length()) {
                            val m = modelsArr.optJSONObject(j) ?: continue
                            val mId = m.optString("id", "").trim()
                            if (mId.isEmpty()) continue
                            add(
                                AiProviderModelEntry(
                                    id = mId,
                                    displayName = m.optString("displayName", mId).trim().ifBlank { mId },
                                    supportsVision = m.optBoolean("supportsVision", true),
                                    maxOutputTokens = m.optInt("maxOutputTokens", 16_384).coerceIn(1024, 65_536),
                                )
                            )
                        }
                    }
                    add(
                        AiProviderConfig(
                            id = id,
                            name = name,
                            protocol = protocol,
                            baseUrl = o.optString("baseUrl", "").trim(),
                            isBuiltIn = o.optBoolean("isBuiltIn", false),
                            requiresApiKey = o.optBoolean("requiresApiKey", protocol != AiProviderProtocol.FIREBASE_GEMINI),
                            supportsVision = o.optBoolean("supportsVision", true),
                            models = models,
                            enabled = o.optBoolean("enabled", true),
                            accentColorArgb = o.optLong("accentColorArgb", 0xFFFF1F71L),
                            description = o.optString("description", ""),
                        )
                    )
                }
            }
            val rolesObj = root.optJSONObject("roleAssignments")
            val parsedRoles = buildMap<AiModelRole, AiModelRoleRef> {
                if (rolesObj != null) {
                    val keys = rolesObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val role = runCatching { AiModelRole.valueOf(k) }.getOrNull() ?: continue
                        val entry = rolesObj.optJSONObject(k) ?: continue
                        val pId = entry.optString("providerId", "").trim()
                        val mId = entry.optString("modelId", "").trim()
                        if (pId.isNotEmpty() && mId.isNotEmpty()) {
                            put(role, AiModelRoleRef(pId, mId))
                        }
                    }
                }
            }
            val imgMode = runCatching {
                AiImageGenMode.valueOf(root.optString("imageGenMode", AiImageGenMode.AUTO.name))
            }.getOrDefault(AiImageGenMode.AUTO)
            LoadedConfig(
                activeProviderId = root.optString("activeProviderId", AiDefaultProviders.GEMINI_ID),
                activeModelId = root.optString("activeModelId", AiStudioModelOption.DEFAULT.modelId),
                providers = list,
                roleAssignments = parsedRoles,
                imageGenMode = imgMode,
            )
        }.getOrNull()
    }

    private fun readKeysMap(): Map<String, String> {
        if (!keysFile.exists()) return emptyMap()
        return runCatching {
            val raw = keysFile.readText().trim()
            if (raw.isEmpty()) return emptyMap()
            val decrypted = cipher.decrypt(raw)
            val o = JSONObject(decrypted)
            val map = mutableMapOf<String, String>()
            val it = o.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = o.optString(k, "").trim()
                if (v.isNotEmpty()) map[k] = v
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun writeKeysMap(map: Map<String, String>) {
        if (!storageDir.exists()) storageDir.mkdirs()
        if (map.isEmpty()) {
            if (keysFile.exists()) keysFile.delete()
            return
        }
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k, v) }
        val encrypted = cipher.encrypt(o.toString())
        writeAtomically(keysFile, encrypted)
    }

    private fun writeAtomically(target: File, content: String) {
        val tmp = File(storageDir, "${target.name}.${SecureRandom().nextInt(99999)}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }
}
