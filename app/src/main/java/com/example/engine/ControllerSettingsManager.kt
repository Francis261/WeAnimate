package com.example.engine

import android.content.Context
import com.example.data.model.ControllerType
import com.example.data.model.DirectionalControllerConfig
import com.example.data.model.HybridControllerConfig
import com.example.data.model.PrecisionControllerConfig
import com.example.data.model.StrokeAssistanceConfig
import com.example.data.model.UniversalControllerSettings
import com.example.data.model.VirtualControllerJsonSerializer
import com.example.data.model.VirtualControllerStore
import com.example.data.model.VirtualJoystickConfig
import com.example.data.model.VirtualMouseConfig
import com.example.data.model.VirtualTouchpadConfig

/**
 * Handles persistent storage for Virtual Drawing Controls across app restarts,
 * workspace reopening, and project switches using the app's existing SharedPreferences.
 */
class ControllerSettingsManager(context: Context) {

    private val prefs = context.getSharedPreferences("weanimate_prefs", Context.MODE_PRIVATE)

    fun loadStore(): VirtualControllerStore {
        val raw = prefs.getString(KEY_STORE, null) ?: return VirtualControllerStore()
        return VirtualControllerJsonSerializer.storeFromJson(raw)
    }

    fun saveStore(store: VirtualControllerStore) {
        prefs.edit().putString(KEY_STORE, VirtualControllerJsonSerializer.storeToJson(store)).apply()
    }

    fun resetController(store: VirtualControllerStore, type: ControllerType): VirtualControllerStore {
        val defaults = VirtualControllerStore.defaultPositions()
        val updatedPos = store.positions.toMutableMap().apply {
            defaults[type]?.let { put(type, it) }
        }
        val next = when (type) {
            ControllerType.JOYSTICK -> store.copy(joystick = VirtualJoystickConfig(), positions = updatedPos)
            ControllerType.MOUSE -> store.copy(mouse = VirtualMouseConfig(), positions = updatedPos)
            ControllerType.TOUCHPAD -> store.copy(touchpad = VirtualTouchpadConfig(), positions = updatedPos)
            ControllerType.DIRECTIONAL -> store.copy(directional = DirectionalControllerConfig(), positions = updatedPos)
            ControllerType.PRECISION -> store.copy(precision = PrecisionControllerConfig(), positions = updatedPos)
            ControllerType.HYBRID -> store.copy(hybrid = HybridControllerConfig(), positions = updatedPos)
        }
        saveStore(next)
        return next
    }

    fun resetUniversal(store: VirtualControllerStore): VirtualControllerStore {
        val next = store.copy(
            universal = UniversalControllerSettings(),
            strokeAssistance = StrokeAssistanceConfig(),
        )
        saveStore(next)
        return next
    }

    companion object {
        private const val KEY_STORE = "virtual_drawing_controllers_v1"
    }
}
