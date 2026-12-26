package com.drcmind.cleaapp.ui.auth.login

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.drcmind.cleaapp.ui.components.CleaButton
import com.drcmind.cleaapp.ui.components.CleaLogo
import com.drcmind.cleaapp.ui.components.CleaTextField
import com.drcmind.cleaapp.ui.components.SocialLoginButton
import com.drcmind.cleaapp.ui.theme.CleaAppTheme
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    viewModel: LoginViewModel = koinViewModel(),
    onSignInNavigation: () -> Unit,
    onForgotPasswordClick: (() -> Unit)? = null,
    onGoogleSignInClick: (() -> Unit)? = null
) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val googleUnavailableMessage = "La connexion avec Google sera bientôt disponible."

    LaunchedEffect(state.isSuccess) {
        if (state.isSuccess) {
            onLoginSuccess()
        }
    }

    LoginContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onLoginClick = viewModel::login,
        onSignInNavigation = onSignInNavigation,
        onForgotPasswordClick = onForgotPasswordClick,
        onGoogleSignInClick = {
            if (onGoogleSignInClick != null) {
                onGoogleSignInClick()
            } else {
                scope.launch {
                    snackbarHostState.showSnackbar(googleUnavailableMessage)
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LoginContent(
    state: LoginState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onLoginClick: () -> Unit,
    onSignInNavigation: () -> Unit,
    onGoogleSignInClick: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onForgotPasswordClick: (() -> Unit)? = null
) {
    val focusManager = LocalFocusManager.current
    var passwordVisible by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CleaLogo()

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Votre santé, en toute sérénité.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(32.dp))

                CleaTextField(
                    value = state.email,
                    onValueChange = onEmailChange,
                    label = "Email",
                    enabled = !state.isLoading,
                    modifier = Modifier.semantics { contentType = ContentType.EmailAddress },
                    isError = state.fieldErrors.containsKey("email"),
                    errorMessage = state.fieldErrors["email"]?.firstOrNull(),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Email,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                CleaTextField(
                    value = state.password,
                    onValueChange = onPasswordChange,
                    label = "Mot de passe",
                    enabled = !state.isLoading,
                    modifier = Modifier.semantics { contentType = ContentType.Password },
                    isError = state.fieldErrors.containsKey("password"),
                    errorMessage = state.fieldErrors["password"]?.firstOrNull(),
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (!state.isLoading) {
                                focusManager.clearFocus()
                                onLoginClick()
                            }
                        }
                    ),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        val icon = if (passwordVisible) {
                            Icons.Filled.Visibility
                        } else {
                            Icons.Filled.VisibilityOff
                        }
                        val description = if (passwordVisible) {
                            "Masquer le mot de passe"
                        } else {
                            "Afficher le mot de passe"
                        }
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = icon,
                                contentDescription = description,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )

                if (onForgotPasswordClick != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onForgotPasswordClick,
                            enabled = !state.isLoading
                        ) {
                            Text(
                                text = "Mot de passe oublié ?",
                                color = MaterialTheme.colorScheme.secondary,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(20.dp))
                }

                AnimatedVisibility(visible = state.globalError != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = state.globalError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                CleaButton(
                    text = "Se connecter",
                    onClick = {
                        focusManager.clearFocus()
                        onLoginClick()
                    },
                    isLoading = state.isLoading,
                    loadingDescription = "Connexion en cours"
                )

                Spacer(modifier = Modifier.height(28.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Text(
                        text = "Ou se connecter avec",
                        modifier = Modifier.padding(horizontal = 12.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                SocialLoginButton(
                    text = "Votre compte Google",
                    onClick = onGoogleSignInClick,
                    enabled = !state.isLoading,
                    leadingIcon = {
                        Image(
                            imageVector = GoogleLogo,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                )

                Spacer(modifier = Modifier.height(28.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Pas encore de compte ?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    TextButton(
                        onClick = onSignInNavigation,
                        enabled = !state.isLoading
                    ) {
                        Text(
                            text = "S'inscrire",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Login - Light", showBackground = true, showSystemUi = true)
@Composable
private fun LoginLightPreview() {
    CleaAppTheme(darkTheme = false) {
        LoginContent(
            state = LoginState(email = "amina@clea.com"),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
            onSignInNavigation = {},
            onGoogleSignInClick = {}
        )
    }
}

@Preview(
    name = "Login - Dark",
    showBackground = true,
    showSystemUi = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun LoginDarkPreview() {
    CleaAppTheme(darkTheme = true) {
        LoginContent(
            state = LoginState(email = "amina@clea.com"),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
            onSignInNavigation = {},
            onGoogleSignInClick = {}
        )
    }
}

@Preview(
    name = "Login - Error & Large Font",
    showBackground = true,
    fontScale = 1.5f
)
@Composable
private fun LoginErrorLargeFontPreview() {
    CleaAppTheme(darkTheme = false) {
        LoginContent(
            state = LoginState(
                email = "amina@clea.com",
                globalError = "E-mail ou mot de passe incorrect."
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
            onSignInNavigation = {},
            onGoogleSignInClick = {}
        )
    }
}

@Preview(name = "Login - Loading", showBackground = true)
@Composable
private fun LoginLoadingPreview() {
    CleaAppTheme(darkTheme = false) {
        LoginContent(
            state = LoginState(
                email = "amina@clea.com",
                password = "••••••••",
                isLoading = true
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
            onSignInNavigation = {},
            onGoogleSignInClick = {}
        )
    }
}

// Icône Google vectorielle en Compose (pas de ressource XML/drawable).
private val GoogleLogo: ImageVector by lazy {
    ImageVector.Builder(
        name = "GoogleLogo",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        addPath(
            PathParser().parsePathString(
                "M23.745,12.27c0,-0.79 -0.07,-1.54 -0.19,-2.27h-11.3v4.51h6.47c-0.29,1.48 -1.14,2.73 -2.4,3.58v3h3.86c2.26,-2.09 3.56,-5.17 3.56,-8.82z"
            ).toNodes(),
            fill = SolidColor(Color(0xFF4285F4))
        )
        addPath(
            PathParser().parsePathString(
                "M12.255,24c3.24,0 5.95,-1.08 7.93,-2.91l-3.86,-3c-1.08,0.72 -2.45,1.16 -4.07,1.16 -3.13,0 -5.78,-2.11 -6.73,-4.96h-3.98v3.09C3.515,21.3 7.565,24 12.255,24z"
            ).toNodes(),
            fill = SolidColor(Color(0xFF34A853))
        )
        addPath(
            PathParser().parsePathString(
                "M5.525,14.29c-0.25,-0.72 -0.38,-1.49 -0.38,-2.29s0.14,-1.57 0.38,-2.29V6.62h-3.98a11.86,11.86 0 0,0 0,10.76l3.98,-3.09z"
            ).toNodes(),
            fill = SolidColor(Color(0xFFFBBC05))
        )
        addPath(
            PathParser().parsePathString(
                "M12.255,4.75c1.77,0 3.35,0.61 4.6,1.8l3.42,-3.42C18.205,1.19 15.495,0 12.255,0c-4.69,0 -8.74,2.7 -10.71,6.62l3.98,3.09c0.95,-2.85 3.6,-4.96 6.73,-4.96z"
            ).toNodes(),
            fill = SolidColor(Color(0xFFEA4335))
        )
    }.build()
}
