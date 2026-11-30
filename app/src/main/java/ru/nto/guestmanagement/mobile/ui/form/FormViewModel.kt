package ru.nto.guestmanagement.mobile.ui.form

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.CreateRequestBody
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.toApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class FormViewModel(private val container: AppContainer) : ViewModel() {

    private val api = RequestsApi(container.httpClient)


    var fullName by mutableStateOf("")
    var phone by mutableStateOf("")
    var organization by mutableStateOf("")
    var purpose by mutableStateOf("")
    var date by mutableStateOf("")
    var timeFrom by mutableStateOf("")
    var timeTo by mutableStateOf("")


    var attempted by mutableStateOf(false)
        private set


    var isSending by mutableStateOf(false)
        private set


    var serverErrors by mutableStateOf(mapOf<String, String>())
        private set


    var commonError by mutableStateOf<String?>(null)
        private set


    var created by mutableStateOf(false)
        private set


    var sessionExpired by mutableStateOf(false)
        private set


    fun error(field: String): String? {
        if (attempted) {
            val clientError = validate()[field]
            if (clientError != null) return clientError
        }
        return serverErrors[field]
    }


    fun clearServerError(field: String) {
        serverErrors = serverErrors - field
    }


    fun submit() {
        if (isSending) return

        attempted = true
        if (validate().isNotEmpty()) return

        isSending = true
        commonError = null
        viewModelScope.launch {
            send()
            isSending = false
        }
    }

    private fun validate(): Map<String, String> {
        val errors = mutableMapOf<String, String>()

        val name = fullName.trim()
        if (name.length < 5 || name.length > 150) {
            errors["fullName"] = "ФИО должно содержать от 5 до 150 символов"
        }

        if (!isPhoneValid(phone.trim())) {
            errors["phone"] = "Укажите телефон в формате +7XXXXXXXXXX"
        }

        if (organization.trim().length > 150) {
            errors["organization"] = "Организация — не более 150 символов"
        }

        val goal = purpose.trim()
        if (goal.length < 5 || goal.length > 200) {
            errors["purpose"] = "Цель должна содержать от 5 до 200 символов"
        }

        val day = parseDate(date.trim())
        val start = parseTime(timeFrom.trim())
        val end = parseTime(timeTo.trim())

        if (day == null) {
            errors["date"] = "Введите существующую дату в формате ДД.ММ.ГГГГ"
        }

        if (start == null) {
            errors["validFrom"] = "Введите время начала в формате ЧЧ:ММ"
        } else if (day != null) {
            val startDateTime = LocalDateTime.of(day, start)
            val now = container.timeProvider.now()
            if (startDateTime.isBefore(now)) {
                errors["validFrom"] = "Начало не может быть раньше текущего времени"
            }
        }

        if (end == null) {
            errors["validTo"] = "Введите время окончания в формате ЧЧ:ММ"
        } else if (start != null) {
            if (!end.isAfter(start)) {
                errors["validTo"] = "Окончание должно быть позже начала"
            }
        }

        return errors
    }

    private suspend fun send() {
        val code = container.session.current()
        if (code == null) {
            endSession()
            return
        }

        val day = parseDate(date.trim())
        val start = parseTime(timeFrom.trim())
        val end = parseTime(timeTo.trim())
        if (day == null || start == null || end == null) return

        var org: String? = organization.trim()
        if (org == "") org = null

        val body = CreateRequestBody(
            fullName = fullName.trim(),
            phone = phone.trim(),
            organization = org,
            purpose = purpose.trim(),
            validFrom = LocalDateTime.of(day, start).toApi(), // "2026-10-14T10:00:00"
            validTo = LocalDateTime.of(day, end).toApi(),
        )

        val result = api.create(code, body)

        if (result is ApiResult.Success) {
            created = true
        } else if (result is ApiResult.Unauthorized) {
            endSession()
        } else if (result is ApiResult.FieldErrors) {
            serverErrors = result.errors
        } else if (result is ApiResult.Conflict) {
            commonError = "На это время уже есть заявка для указанного телефона"
        } else {
            commonError = "Не удалось отправить заявку. Проверьте соединение и повторите попытку"
        }
    }

    private suspend fun endSession() {
        container.session.clear()
        sessionExpired = true
    }
}

private fun onlyDigits(text: String): Boolean {
    for (c in text) {
        if (c !in '0'..'9') return false
    }
    return true
}

private fun isPhoneValid(text: String): Boolean {
    if (text.length != 12) return false
    if (!text.startsWith("+7")) return false
    return onlyDigits(text.substring(2))
}

private fun parseDate(text: String): LocalDate? {
    if (text.length != 10 || text[2] != '.' || text[5] != '.') return null

    val dayText = text.substring(0, 2)
    val monthText = text.substring(3, 5)
    val yearText = text.substring(6, 10)
    if (!onlyDigits(dayText) || !onlyDigits(monthText) || !onlyDigits(yearText)) return null

    return try {
        LocalDate.of(yearText.toInt(), monthText.toInt(), dayText.toInt()) // для 31.02 будет ошибка
    } catch (e: DateTimeException) {
        null
    }
}

private fun parseTime(text: String): LocalTime? {
    if (text.length != 5 || text[2] != ':') return null

    val hourText = text.substring(0, 2)
    val minuteText = text.substring(3, 5)
    if (!onlyDigits(hourText) || !onlyDigits(minuteText)) return null

    val hour = hourText.toInt()
    val minute = minuteText.toInt()
    if (hour > 23 || minute > 59) return null

    return LocalTime.of(hour, minute)
}