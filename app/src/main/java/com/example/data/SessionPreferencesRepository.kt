package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AngleUnit
import com.example.model.MathSolution
import com.example.model.MathSolutionJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mathStepDataStore by preferencesDataStore(name = "mathstep_prefs")

class SessionPreferencesRepository(private val context: Context) {

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode_override")
        val HISTORY_JSON = stringPreferencesKey("recent_history_json")
        val ONLY_POWERS_MODE = booleanPreferencesKey("only_powers_mode")
        val MEMORY_VALUE = doublePreferencesKey("scientific_memory_value")
        val ANGLE_UNIT = stringPreferencesKey("angle_unit_mode")
        val USE_CALCULATOR_INTERFACE = booleanPreferencesKey("use_calculator_interface")
    }

    val darkModeFlow: Flow<Boolean?> = context.mathStepDataStore.data.map { prefs ->
        prefs[Keys.DARK_MODE]
    }

    val preferPowerFormFlow: Flow<Boolean> = context.mathStepDataStore.data.map { prefs ->
        prefs[Keys.ONLY_POWERS_MODE] ?: false
    }

    val memoryValueFlow: Flow<Double> = context.mathStepDataStore.data.map { prefs ->
        prefs[Keys.MEMORY_VALUE] ?: 0.0
    }

    val angleUnitFlow: Flow<AngleUnit> = context.mathStepDataStore.data.map { prefs ->
        AngleUnit.fromRaw(prefs[Keys.ANGLE_UNIT])
    }

    val useCalculatorInterfaceFlow: Flow<Boolean> = context.mathStepDataStore.data.map { prefs ->
        prefs[Keys.USE_CALCULATOR_INTERFACE] ?: false
    }

    val historyFlow: Flow<List<MathSolution>> = context.mathStepDataStore.data.map { prefs ->
        val raw = prefs[Keys.HISTORY_JSON].orEmpty()
        MathSolutionJson.listFromJsonString(raw)
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.mathStepDataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = enabled
        }
    }

    suspend fun setPreferPowerForm(enabled: Boolean) {
        context.mathStepDataStore.edit { prefs ->
            prefs[Keys.ONLY_POWERS_MODE] = enabled
        }
    }

    suspend fun setMemoryValue(value: Double) {
        context.mathStepDataStore.edit { prefs ->
            prefs[Keys.MEMORY_VALUE] = value
        }
    }

    suspend fun setAngleUnit(unit: AngleUnit) {
        context.mathStepDataStore.edit { prefs ->
            prefs[Keys.ANGLE_UNIT] = unit.name
        }
    }

    suspend fun setUseCalculatorInterface(enabled: Boolean) {
        context.mathStepDataStore.edit { prefs ->
            prefs[Keys.USE_CALCULATOR_INTERFACE] = enabled
        }
    }

    suspend fun saveHistory(history: List<MathSolution>) {
        val json = MathSolutionJson.listToJsonString(history.take(6))
        context.mathStepDataStore.edit { prefs ->
            prefs[Keys.HISTORY_JSON] = json
        }
    }

    suspend fun clearHistory() {
        context.mathStepDataStore.edit { prefs ->
            prefs.remove(Keys.HISTORY_JSON)
        }
    }
}
