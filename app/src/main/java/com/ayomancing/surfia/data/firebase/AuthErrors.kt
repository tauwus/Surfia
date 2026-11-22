package com.ayomancing.surfia.data.firebase

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthActionCodeException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException

/**
 * User-facing auth error messages (Indonesian). The repositories have no Context, so these live
 * here instead of in string resources; the UI shows `Result.exceptionOrNull()?.message` as is.
 * Shared by the Firebase and demo implementations.
 */
object AuthMessages {
    const val MISSING_FIELDS = "Email dan kata sandi wajib diisi."
    const val MISSING_NAME = "Nama wajib diisi."
    const val INVALID_EMAIL = "Format email tidak valid."
    const val WRONG_CREDENTIALS = "Email atau kata sandi salah."
    const val USER_NOT_FOUND = "Akun dengan email ini tidak ditemukan."
    const val USER_DISABLED = "Akun ini telah dinonaktifkan."
    const val EMAIL_IN_USE = "Email sudah digunakan oleh akun lain."
    const val WEAK_PASSWORD = "Kata sandi terlalu lemah. Gunakan minimal 6 karakter."
    const val NETWORK = "Tidak ada koneksi internet. Periksa jaringan Anda lalu coba lagi."
    const val TOO_MANY_REQUESTS = "Terlalu banyak percobaan. Coba lagi beberapa saat lagi."
    const val NOT_SIGNED_IN = "Anda belum masuk ke akun."
    const val GENERIC = "Terjadi kesalahan. Silakan coba lagi."
    const val INVALID_LINK = "Link verifikasi sudah dipakai atau kedaluwarsa. Kirim ulang link dari aplikasi."
    const val WRONG_PASSWORD = "Kata sandi orang tua salah."
    const val MISSING_PASSWORD = "Masukkan kata sandi orang tua."
    const val INVALID_RESET_LINK = "Link atur ulang kata sandi sudah dipakai atau kedaluwarsa. Minta link baru."
}

/** Maps a FirebaseAuth failure to a clear Indonesian message. */
internal fun authErrorMessage(error: Throwable, invalidLink: String = AuthMessages.INVALID_LINK): String = when (error) {
    is FirebaseAuthActionCodeException -> invalidLink
    // Weak password is a subclass of invalid credentials, so it must come first.
    is FirebaseAuthWeakPasswordException -> AuthMessages.WEAK_PASSWORD
    is FirebaseAuthUserCollisionException -> AuthMessages.EMAIL_IN_USE
    is FirebaseAuthInvalidUserException ->
        if (error.errorCode == "ERROR_USER_DISABLED") AuthMessages.USER_DISABLED else AuthMessages.USER_NOT_FOUND
    is FirebaseAuthInvalidCredentialsException ->
        if (error.errorCode == "ERROR_INVALID_EMAIL") AuthMessages.INVALID_EMAIL else AuthMessages.WRONG_CREDENTIALS
    is FirebaseNetworkException -> AuthMessages.NETWORK
    is FirebaseTooManyRequestsException -> AuthMessages.TOO_MANY_REQUESTS
    else -> AuthMessages.GENERIC
}
