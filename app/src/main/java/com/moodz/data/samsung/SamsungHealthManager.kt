package com.moodz.data.samsung

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Gerencia a conexão com o app Samsung Health via SDK.
 *
 * SETUP: Adicione o Samsung Health Data SDK JAR em app/libs/
 * Download: https://developer.samsung.com/health/android/data/guide/int-reqs.html
 *
 * Se o SDK não estiver presente, o estado será UNAVAILABLE e o app funciona
 * normalmente sem sincronização Samsung Health.
 */
class SamsungHealthManager private constructor(private val context: Context) {

    enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED, UNAVAILABLE, FAILED }

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    // Referências ao SDK carregadas via reflection para não crashar se o JAR não existir
    private var healthDataStore: Any? = null

    val isConnected: Boolean
        get() = _connectionState.value == ConnectionState.CONNECTED

    val isAvailable: Boolean
        get() = _connectionState.value != ConnectionState.UNAVAILABLE

    fun connect() {
        if (_connectionState.value == ConnectionState.CONNECTED ||
            _connectionState.value == ConnectionState.CONNECTING) return

        try {
            val storeClass = Class.forName("com.samsung.android.sdk.healthdata.HealthDataStore")
            val listenerClass = Class.forName("com.samsung.android.sdk.healthdata.HealthDataStore\$ConnectionListener")

            val listenerProxy = java.lang.reflect.Proxy.newProxyInstance(
                listenerClass.classLoader,
                arrayOf(listenerClass)
            ) { _, method, _ ->
                when (method.name) {
                    "onConnected" -> {
                        Log.d(TAG, "Samsung Health conectado")
                        _connectionState.value = ConnectionState.CONNECTED
                    }
                    "onConnectionFailed" -> {
                        Log.w(TAG, "Falha na conexão Samsung Health")
                        _connectionState.value = ConnectionState.FAILED
                    }
                    "onDisconnected" -> {
                        Log.d(TAG, "Samsung Health desconectado")
                        _connectionState.value = ConnectionState.DISCONNECTED
                    }
                }
                null
            }

            val constructor = storeClass.getConstructor(Context::class.java, listenerClass)
            healthDataStore = constructor.newInstance(context, listenerProxy)

            _connectionState.value = ConnectionState.CONNECTING
            storeClass.getMethod("connectService").invoke(healthDataStore)

        } catch (e: ClassNotFoundException) {
            Log.w(TAG, "Samsung Health SDK não encontrado. Coloque o JAR em app/libs/")
            _connectionState.value = ConnectionState.UNAVAILABLE
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao conectar Samsung Health: ${e.message}")
            _connectionState.value = ConnectionState.FAILED
        }
    }

    fun disconnect() {
        try {
            healthDataStore?.let { store ->
                store.javaClass.getMethod("disconnectService").invoke(store)
            }
        } catch (_: Exception) {}
        healthDataStore = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    fun getStore(): Any? = healthDataStore

    companion object {
        private const val TAG = "SamsungHealthManager"

        @Volatile
        private var instance: SamsungHealthManager? = null

        fun getInstance(context: Context): SamsungHealthManager {
            return instance ?: synchronized(this) {
                instance ?: SamsungHealthManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
