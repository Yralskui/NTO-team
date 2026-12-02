package ru.nto.guestmanagement.mobile.ui.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.di.AppContainer

// Логика входа
class LoginViewModel(private val container: AppContainer) : ViewModel() {

    private val api = RequestsApi(container.httpClient)

    // Введённый код
    var code by mutableStateOf("")
        private set

    // Идёт ли запрос
    var isLoading by mutableStateOf(false)
        private set

    // Текст ошибки входа (null — ошибки нет)
    var error by mutableStateOf<String?>(null)
        private set

    // Вход выполнен — пора открывать список
    var loggedIn by mutableStateOf(false)
        private set

    init {
        // Если код сохранён с прошлого запуска — сразу входим, без запроса /auth
        viewModelScope.launch {
            if (container.session.current() != null) {
                loggedIn = true
            }
        }
    }

    // Пользователь меняет код — старую ошибку убираем
    fun changeCode(newCode: String) {
        code = newCode
        error = null
    }

    // Кнопка «Войти» активна только при правильном формате кода
    fun canSubmit(): Boolean {
        return isCodeValid(code) && !isLoading
    }

    // Нажатие «Войти»
    fun login() {
        if (!canSubmit()) return

        isLoading = true
        error = null
        val enteredCode = code

        viewModelScope.launch {
            val result = api.auth(enteredCode)

            if (result is ApiResult.Success) {
                container.session.save(enteredCode)
                loggedIn = true
            } else if (result is ApiResult.Unauthorized) {
                error = "Неверный код"
            } else if (result is ApiResult.Network) {
                error = "Нет связи с сервером. Попробуйте ещё раз"
            } else {
                error = "Не удалось войти. Попробуйте ещё раз"
            }

            isLoading = false
        }
    }
}

// Код: ровно 4 символа, только латинские буквы и цифры
private fun isCodeValid(code: String): Boolean {
    if (code.length != 4) return false
    for (c in code) {
        val ok = c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9'
        if (!ok) return false
    }
    return true
}