package ua.mptu.alertmap.core

/**
 * Категорії помилок, зрозумілі UI (Лаб.5). Технічні деталі (stack trace,
 * повідомлення OkHttp/серіалізатора) користувачу не показуються.
 */
sealed class AppError(val userMessage: String) : Exception(userMessage) {
    class Network : AppError("Немає зв'язку з сервером. Перевірте інтернет і адресу backend.")
    class SourceUnavailable : AppError("Джерело даних про тривоги тимчасово недоступне.")
    class NotFound : AppError("Регіон не знайдено.")
    class Validation(msg: String = "Некоректні вхідні дані.") : AppError(msg)
    class InvalidResponse : AppError("Сервер повернув некоректну відповідь.")
    class Server(val code: Int) : AppError("Помилка сервера ($code). Спробуйте пізніше.")
    class Unknown : AppError("Сталася невідома помилка.")
}

fun Throwable.toAppError(): AppError = this as? AppError ?: AppError.Unknown()
