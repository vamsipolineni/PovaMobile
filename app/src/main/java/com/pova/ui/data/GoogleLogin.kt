package com.pova.ui.data

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.pova.ui.BuildConfig

/** Somebody at Google: their address, and the token that proves it. */
class GoogleLogin(val email: String, val token: String) {
    companion object {
        val isPossible = BuildConfig.GOOGLE_CLIENT.isNotBlank()

        /** Opens Google's window to choose an account. Null when it was closed. */
        suspend fun ask(activity: Activity): GoogleLogin? = try {
            val question = GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_CLIENT).build()).build()
            val answer = GoogleIdTokenCredential.createFrom(CredentialManager.create(activity).getCredential(activity, question).credential.data)
            GoogleLogin(answer.id, answer.idToken)
        } catch (_: GetCredentialCancellationException) {
            null
        } catch (_: NoCredentialException) {
            throw AccountError(0, "NO_GOOGLE_ACCOUNT")
        } catch (e: GetCredentialException) {
            android.util.Log.w("Account", "Google login: ${e.type}")
            throw AccountError(0, "GOOGLE_FAILED")
        } catch (_: GoogleIdTokenParsingException) {
            throw AccountError(0, "GOOGLE_FAILED")
        }
    }
}
