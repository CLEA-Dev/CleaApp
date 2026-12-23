package com.drcmind.cleaapp.ui.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drcmind.cleaapp.ui.components.MedicalDisclaimerFooter
import com.drcmind.cleaapp.ui.home.HomeViewModel
import org.koin.androidx.compose.koinViewModel

/** Lecture d'un article publié, récupéré depuis l'API puis mis en cache. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleDetailScreen(
    slug: String,
    onBack: () -> Unit,
    viewModel: HomeViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(slug) { viewModel.loadArticle(slug) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.article?.title ?: "Article") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                state.isArticleLoading -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )

                state.articleError != null -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = state.articleError.orEmpty(),
                        color = MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(onClick = { viewModel.loadArticle(slug) }) {
                        Text("Réessayer")
                    }
                }

                state.article == null -> Text(
                    text = "Article indisponible.",
                    modifier = Modifier.align(Alignment.Center)
                )

                else -> {
                    val article = state.article!!
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        article.categoryName?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = article.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        article.excerpt?.takeIf { it.isNotBlank() }?.let {
                            Text(text = it, style = MaterialTheme.typography.bodyLarge)
                        }
                        Text(
                            text = renderPlainMarkdown(article.bodyMarkdown.orEmpty()),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        MedicalDisclaimerFooter(
                            text = "Contenu éducatif à titre informatif. En cas de symptôme persistant ou de doute, consultez un professionnel de santé qualifié."
                        )
                    }
                }
            }
        }
    }
}

/** Rendu texte simple du Markdown renvoyé par l'API (sans dépendance HTML). */
internal fun renderPlainMarkdown(markdown: String): String = markdown
    .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
    .replace(Regex("(?m)^#{1,6}\\s*"), "")
    .replace("**", "")
    .replace("__", "")
    .replace(Regex("(?m)^>\\s*"), "")
    .trim()
