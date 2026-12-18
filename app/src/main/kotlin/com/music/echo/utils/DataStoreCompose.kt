package echo.music.iad1tya.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import echo.music.iad1tya.extensions.toEnum
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun <T> rememberPreference(
  key: Preferences.Key<T>,
  defaultValue: T,
): MutableState<T> {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  val state =
    remember(key) {
        context.dataStore.data
          .map { prefs ->
            val value =
              try {
                prefs[key]
              } catch (e: Exception) {
                null
              }
            if (
              value != null &&
                defaultValue != null &&
                (defaultValue !is Set<*>) &&
                value::class != defaultValue::class
            ) {
              defaultValue
            } else {
              (value ?: defaultValue) as T
            }
          }
          .distinctUntilChanged()
      }
      .collectAsState(initial = defaultValue)

  return remember(key) {
    object : MutableState<T> {
      override var value: T
        get() = state.value
        set(value) {
          coroutineScope.launch { context.dataStore.edit { it[key] = value } }
        }

      override fun component1() = value

      override fun component2(): (T) -> Unit = { value = it }
    }
  }
}

private data class ResolvedPreference<T>(val value: T)

/**
 * Like [rememberPreference], but the returned [State] also reports whether the stored value
 * has loaded yet. [rememberPreference] starts from [defaultValue] and replaces it once the
 * DataStore emits, so a setting saved as the opposite of its default briefly renders with
 * the default at cold start — for the snowfall gate that meant snow flashed for a few
 * seconds at app open for anyone who had turned it off. Readers that must never act on the
 * pre-load default use this and check the loaded flag.
 */
@Composable
fun <T> rememberPreferenceWithLoadedState(
  key: Preferences.Key<T>,
  defaultValue: T,
): Pair<MutableState<T>, State<Boolean>> {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  val resolvedFlow =
    remember(key) {
      context.dataStore.data
        .map { prefs ->
          val value =
            try {
              prefs[key]
            } catch (e: Exception) {
              null
            }
          ResolvedPreference(
            if (
              value != null &&
                defaultValue != null &&
                (defaultValue !is Set<*>) &&
                value::class != defaultValue::class
            ) {
              defaultValue
            } else {
              (value ?: defaultValue) as T
            },
          )
        }
        .distinctUntilChanged()
    }
  val resolved = resolvedFlow.collectAsState(initial = null)
  val loaded = remember(key) { derivedStateOf { resolved.value != null } }

  val state =
    remember(key) {
      object : MutableState<T> {
        override var value: T
          get() = resolved.value?.value ?: defaultValue
          set(value) {
            coroutineScope.launch { context.dataStore.edit { it[key] = value } }
          }

        override fun component1() = value

        override fun component2(): (T) -> Unit = { value = it }
      }
    }
  return state to loaded
}

@Composable
inline fun <reified T : Enum<T>> rememberEnumPreference(
  key: Preferences.Key<String>,
  defaultValue: T,
): MutableState<T> {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  val state =
    remember(key) {
        context.dataStore.data
          .map { prefs ->
            val value =
              try {
                prefs[key]
              } catch (e: Exception) {
                null
              }
            (if (value != null && value !is String) null else value as String?).toEnum(
              defaultValue = defaultValue,
            )
          }
          .distinctUntilChanged()
      }
      .collectAsState(initial = defaultValue)

  return remember(key) {
    object : MutableState<T> {
      override var value: T
        get() = state.value
        set(value) {
          coroutineScope.launch { context.dataStore.edit { it[key] = value.name } }
        }

      override fun component1() = value

      override fun component2(): (T) -> Unit = { value = it }
    }
  }
}
