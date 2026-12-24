package com.hideout.app.data.onedrive

import android.app.Activity
import android.content.Context
import com.microsoft.identity.client.AcquireTokenSilentParameters
import com.microsoft.identity.client.AuthenticationCallback
import com.microsoft.identity.client.IAccount
import com.microsoft.identity.client.IAuthenticationResult
import com.microsoft.identity.client.IPublicClientApplication
import com.microsoft.identity.client.ISingleAccountPublicClientApplication
import com.microsoft.identity.client.PublicClientApplication
import com.microsoft.identity.client.SignInParameters
import com.microsoft.identity.client.exception.MsalException
import com.hideout.app.data.SecureSettings
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class MsalAuthManager(
    private val context: Context,
    private val settings: SecureSettings,
) {
    private var client: ISingleAccountPublicClientApplication? = null
    // MSAL already sends openid, profile, and offline_access. Requesting those
    // reserved scopes here can make Microsoft decline the token request.
    private val scopes = arrayOf("User.Read", "Files.ReadWrite")

    val isConfigured: Boolean
        get() = settings.azureClientId.isNotBlank() &&
            settings.azureClientId != "00000000-0000-0000-0000-000000000000"

    suspend fun initialize() {
        if (!isConfigured) return
        val config = writeConfig(settings.azureClientId)
        client = suspendCancellableCoroutine { cont ->
            PublicClientApplication.createSingleAccountPublicClientApplication(
                context,
                config,
                object : IPublicClientApplication.ISingleAccountApplicationCreatedListener {
                    override fun onCreated(application: ISingleAccountPublicClientApplication) {
                        cont.resume(application)
                    }

                    override fun onError(exception: MsalException) {
                        cont.resumeWithException(exception)
                    }
                },
            )
        }
    }

    suspend fun currentAccount(): IAccount? {
        val app = client ?: return null
        return suspendCancellableCoroutine { cont ->
            app.getCurrentAccountAsync(object : ISingleAccountPublicClientApplication.CurrentAccountCallback {
                override fun onAccountLoaded(activeAccount: IAccount?) {
                    cont.resume(activeAccount)
                }

                override fun onAccountChanged(priorAccount: IAccount?, currentAccount: IAccount?) {
                    cont.resume(currentAccount)
                }

                override fun onError(exception: MsalException) {
                    cont.resumeWithException(exception)
                }
            })
        }
    }

    suspend fun signIn(activity: Activity): IAccount {
        val app = client ?: error("Microsoft sign-in is not configured. Add an Azure client ID in Settings.")
        return suspendCancellableCoroutine { cont ->
            val params = SignInParameters.builder()
                .withActivity(activity)
                .withScopes(scopes.toList())
                .withCallback(object : AuthenticationCallback {
                    override fun onSuccess(authenticationResult: IAuthenticationResult) {
                        cont.resume(authenticationResult.account)
                    }

                    override fun onError(exception: MsalException) {
                        cont.resumeWithException(exception)
                    }

                    override fun onCancel() {
                        cont.resumeWithException(IllegalStateException("Sign-in cancelled"))
                    }
                })
                .build()
            app.signIn(params)
        }
    }

    suspend fun signOut() {
        val app = client ?: return
        suspendCancellableCoroutine { cont ->
            app.signOut(object : ISingleAccountPublicClientApplication.SignOutCallback {
                override fun onSignOut() {
                    cont.resume(Unit)
                }

                override fun onError(exception: MsalException) {
                    cont.resumeWithException(exception)
                }
            })
        }
    }

    suspend fun accessToken(): String {
        val app = client ?: error("Microsoft sign-in is not configured")
        val account = currentAccount() ?: error("Not signed in")
        return suspendCancellableCoroutine { cont ->
            val params = AcquireTokenSilentParameters.Builder()
                .forAccount(account)
                .fromAuthority(account.authority)
                .withScopes(scopes.toList())
                .withCallback(object : AuthenticationCallback {
                    override fun onSuccess(authenticationResult: IAuthenticationResult) {
                        cont.resume(authenticationResult.accessToken)
                    }

                    override fun onError(exception: MsalException) {
                        cont.resumeWithException(exception)
                    }

                    override fun onCancel() {
                        cont.resumeWithException(IllegalStateException("Token cancelled"))
                    }
                })
                .build()
            app.acquireTokenSilentAsync(params)
        }
    }

    private fun writeConfig(clientId: String): File {
        val json = JSONObject()
            .put("client_id", clientId)
            .put("authorization_user_agent", "DEFAULT")
            .put("redirect_uri", "msauth://com.hideout.app/msauth")
            .put("account_mode", "SINGLE")
            .put("broker_redirect_uri_registered", false)
            .put(
                "authorities",
                JSONArray().put(
                    JSONObject()
                        .put("type", "AAD")
                        .put(
                            "audience",
                            JSONObject()
                                .put("type", "PersonalMicrosoftAccount")
                                .put("tenant_id", "consumers"),
                        ),
                ),
            )
        val file = File(context.filesDir, "msal_auth_config.json")
        file.writeText(json.toString())
        return file
    }
}
