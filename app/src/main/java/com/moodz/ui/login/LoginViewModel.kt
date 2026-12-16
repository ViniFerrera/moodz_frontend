package com.moodz.ui.login

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moodz.data.api.RetrofitClient
import com.moodz.domain.models.GoogleAuthRequest
import com.moodz.domain.models.LoginRequest
import com.moodz.domain.models.RegisterRequest
import kotlinx.coroutines.launch

class LoginViewModel : ViewModel() {

    private val _loginState = MutableLiveData<LoginState>()
    val loginState: LiveData<LoginState> = _loginState

    fun login(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _loginState.value = LoginState.Error("Preencha email e senha")
            return
        }
        _loginState.value = LoginState.Loading
        viewModelScope.launch {
            try {
                val response = RetrofitClient.create().login(LoginRequest(email, password))
                _loginState.value = LoginState.Success(response.access_token)
            } catch (e: Exception) {
                _loginState.value = LoginState.Error("Email ou senha incorretos")
            }
        }
    }

    fun loginWithGoogle(idToken: String) {
        _loginState.value = LoginState.Loading
        viewModelScope.launch {
            try {
                val response = RetrofitClient.create().loginWithGoogle(GoogleAuthRequest(idToken))
                _loginState.value = LoginState.Success(response.access_token)
            } catch (e: Exception) {
                _loginState.value = LoginState.Error("Falha no login com Google")
            }
        }
    }

    fun setError(message: String) {
        _loginState.value = LoginState.Error(message)
    }

    fun register(email: String, password: String) {
        if (email.isBlank() || password.length < 6) {
            _loginState.value = LoginState.Error("Email válido e senha com mínimo 6 caracteres")
            return
        }
        _loginState.value = LoginState.Loading
        viewModelScope.launch {
            try {
                RetrofitClient.create().register(RegisterRequest(email, password))
                val response = RetrofitClient.create().login(LoginRequest(email, password))
                _loginState.value = LoginState.Success(response.access_token)
            } catch (e: Exception) {
                _loginState.value = LoginState.Error("Erro ao criar conta. Email já cadastrado?")
            }
        }
    }
}

sealed class LoginState {
    object Loading : LoginState()
    data class Success(val token: String) : LoginState()
    data class Error(val message: String) : LoginState()
}
