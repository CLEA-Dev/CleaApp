package com.drcmind.cleaapp.ui.auth.login

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.drcmind.cleaapp.ui.components.CleaButton
import com.drcmind.cleaapp.ui.components.CleaLogo
import com.drcmind.cleaapp.ui.components.CleaTextField
import org.koin.androidx.compose.koinViewModel

private object SignInStrings {
    const val title = "Créer votre compte"
    const val subtitle = "Commencez votre suivi en toute sérénité."
    const val fullNameLabel = "Nom complet"
    const val emailLabel = "Email"
    const val passwordLabel = "Mot de passe"
    const val passwordRule = "8 caractères minimum"
    const val passwordConfirmLabel = "Confirmer le mot de passe"
    const val acceptTermsPrefix = "J'accepte les "
    const val terms = "Conditions d'utilisation"
    const val acceptTermsAnd = " et la "
    const val privacy = "Politique de confidentialité"
    const val acceptTermsSuffix = " de CLEA."
    const val submit = "Créer mon compte"
    const val loading = "Création du compte en cours"
    const val back = "Retour"
    const val alreadyHaveAccount = "Déjà un compte ?"
    const val login = "Se connecter"
    const val successMessage = "Inscription réussie, vous pouvez vous connecter."
    const val showPassword = "Afficher le mot de passe"
    const val hidePassword = "Masquer le mot de passe"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignInScreen(
    onBackToLogin: () -> Unit,
    viewModel: SignInViewModel = koinViewModel(),
    onTermsClick: (() -> Unit)? = null,
    onPrivacyClick: (() -> Unit)? = null
) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val successMessage = SignInStrings.successMessage

    LaunchedEffect(state.isSuccess) {
        if (state.isSuccess) {
            snackbarHostState.showSnackbar(successMessage)
            onBackToLogin()
        }
    }

    SignInContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onNameChange = viewModel::onNameChange,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onPasswordConfirmationChange = viewModel::onPasswordConfirmationChange,
        onRegisterClick = viewModel::register,
        onBackToLogin = onBackToLogin,
        onTermsClick = onTermsClick,
        onPrivacyClick = onPrivacyClick
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SignInContent(
    state: SignInState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onPasswordConfirmationChange: (String) -> Unit,
    onRegisterClick: () -> Unit,
    onBackToLogin: () -> Unit,
    onTermsClick: (() -> Unit)? = null,
    onPrivacyClick: (() -> Unit)? = null
) {
    val focusManager = LocalFocusManager.current
    var passwordVisible by remember { mutableStateOf(false) }
    var passwordConfirmationVisible by remember { mutableStateOf(false) }
    var acceptedTerms by remember { mutableStateOf(false) }

    val termsTag = "terms"
    val privacyTag = "privacy"
    val legalText = buildAnnotatedString {
        append(SignInStrings.acceptTermsPrefix)
        pushStringAnnotation(tag = termsTag, annotation = termsTag)
        withStyle(
            SpanStyle(
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline
            )
        ) {
            append(SignInStrings.terms)
        }
        pop()
        append(SignInStrings.acceptTermsAnd)
        pushStringAnnotation(tag = privacyTag, annotation = privacyTag)
        withStyle(
            SpanStyle(
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.SemiBold,
                textDecoration = TextDecoration.Underline
            )
        ) {
            append(SignInStrings.privacy)
        }
        pop()
        append(SignInStrings.acceptTermsSuffix)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { },
                navigationIcon = {
                    IconButton(onClick = onBackToLogin, enabled = !state.isLoading) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = SignInStrings.back
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CleaLogo()

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = SignInStrings.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = SignInStrings.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(28.dp))

                CleaTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = SignInStrings.fullNameLabel,
                    enabled = !state.isLoading,
                    modifier = Modifier.semantics { contentType = androidx.compose.ui.autofill.ContentType.PersonFullName },
                    isError = state.fieldErrors.containsKey("name"),
                    errorMessage = state.fieldErrors["name"]?.firstOrNull(),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                CleaTextField(
                    value = state.email,
                    onValueChange = onEmailChange,
                    label = SignInStrings.emailLabel,
                    enabled = !state.isLoading,
                    modifier = Modifier.semantics { contentType = androidx.compose.ui.autofill.ContentType.EmailAddress },
                    isError = state.fieldErrors.containsKey("email"),
                    errorMessage = state.fieldErrors["email"]?.firstOrNull(),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.AlternateEmail,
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
                    label = SignInStrings.passwordLabel,
                    enabled = !state.isLoading,
                    modifier = Modifier.semantics { contentType = androidx.compose.ui.autofill.ContentType.NewPassword },
                    isError = state.fieldErrors.containsKey("password"),
                    errorMessage = state.fieldErrors["password"]?.firstOrNull()
                        ?: SignInStrings.passwordRule,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next
                    ),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        val image = if (passwordVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = image,
                                contentDescription = if (passwordVisible) {
                                    SignInStrings.hidePassword
                                } else {
                                    SignInStrings.showPassword
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                CleaTextField(
                    value = state.passwordConfirmation,
                    onValueChange = onPasswordConfirmationChange,
                    label = SignInStrings.passwordConfirmLabel,
                    enabled = !state.isLoading,
                    modifier = Modifier.semantics { contentType = androidx.compose.ui.autofill.ContentType.NewPassword },
                    isError = state.fieldErrors.containsKey("password_confirmation"),
                    errorMessage = state.fieldErrors["password_confirmation"]?.firstOrNull(),
                    visualTransformation = if (passwordConfirmationVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (!state.isLoading && acceptedTerms) {
                                focusManager.clearFocus()
                                onRegisterClick()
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
                        val image = if (passwordConfirmationVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                        IconButton(onClick = { passwordConfirmationVisible = !passwordConfirmationVisible }) {
                            Icon(
                                imageVector = image,
                                contentDescription = if (passwordConfirmationVisible) {
                                    SignInStrings.hidePassword
                                } else {
                                    SignInStrings.showPassword
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Checkbox(
                        checked = acceptedTerms,
                        onCheckedChange = { acceptedTerms = it },
                        enabled = !state.isLoading
                    )
                    ClickableText(
                        text = legalText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.padding(top = 12.dp),
                        onClick = { offset ->
                            if (state.isLoading) return@ClickableText
                            legalText.getStringAnnotations(termsTag, offset, offset).firstOrNull()?.let {
                                onTermsClick?.invoke()
                            }
                            legalText.getStringAnnotations(privacyTag, offset, offset).firstOrNull()?.let {
                                onPrivacyClick?.invoke()
                            }
                        }
                    )
                }

                AnimatedVisibility(visible = state.globalError != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 4.dp)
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

                Spacer(modifier = Modifier.height(16.dp))

                CleaButton(
                    text = SignInStrings.submit,
                    onClick = {
                        focusManager.clearFocus()
                        onRegisterClick()
                    },
                    isLoading = state.isLoading,
                    enabled = acceptedTerms,
                    loadingDescription = SignInStrings.loading
                )

                Spacer(modifier = Modifier.height(24.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = SignInStrings.alreadyHaveAccount,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    TextButton(onClick = onBackToLogin, enabled = !state.isLoading) {
                        Text(
                            text = SignInStrings.login,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}
