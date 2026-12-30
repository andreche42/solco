package io.github.andreche42.solco.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.andreche42.solco.R
import io.github.andreche42.solco.solco

@OptIn(ExperimentalSharedTransitionApi::class)
private val LocalShared = compositionLocalOf<SharedTransitionScope?> { null }
private val LocalPage = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The sleeve that travels from the shelf to the page of its disc. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedSleeve(id: Long): Modifier {
    val shared = LocalShared.current ?: return this
    val page = LocalPage.current ?: return this
    return with(shared) { sharedElement(rememberSharedContentState("sleeve-$id"), page) }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Navigation(controller: NavHostController = rememberNavController()) {
    // A second tap while a page is already leaving must not pop the one below it.
    val back: () -> Unit = { if (controller.previousBackStackEntry != null) controller.popBackStack() }
    fun openDisc(id: Long) = controller.navigate("disc/$id") { popUpTo("home") }

    val app = LocalContext.current.solco
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val removed = remember(resources) {
        Removed(app.collection, scope, SnackbarHostState(), { resources.getString(R.string.removed, it) }) { resources.getString(R.string.undo) }
    }

    SharedTransitionLayout(Modifier.background(MaterialTheme.colorScheme.surface)) {
        CompositionLocalProvider(LocalShared provides this, LocalRemoved provides removed) {
            NavHost(
                controller,
                startDestination = "home",
                modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(tween(300)) + scaleIn(tween(300), 0.94f) },
                exitTransition = { fadeOut(tween(200)) },
                popEnterTransition = { fadeIn(tween(300)) },
                popExitTransition = { fadeOut(tween(200)) + scaleOut(tween(300), 0.94f) },
            ) {
                page("home") {
                    HomeScreen(
                        onOpen = ::openDisc,
                        onScan = { controller.navigate("scan") { launchSingleTop = true } },
                        onSearch = { controller.navigate("search") { launchSingleTop = true } },
                        onSettings = { controller.navigate("settings") { launchSingleTop = true } },
                    )
                }
                page("scan") {
                    ScanScreen(
                        onBack = back,
                        onOpen = ::openDisc,
                        onSearch = { controller.navigate("search?barcode=$it") },
                        onManual = { controller.navigate("manual?barcode=$it") },
                    )
                }
                page("search?barcode={barcode}", "barcode") { barcode ->
                    SearchScreen(
                        barcode = barcode,
                        onBack = back,
                        onOpen = ::openDisc,
                        onManual = { controller.navigate(if (barcode == null) "manual" else "manual?barcode=$barcode") },
                    )
                }
                page("manual?barcode={barcode}", "barcode") { EditScreen(null, it, onBack = back, onDone = ::openDisc) }
                page("edit/{id}", "id") { EditScreen(it!!.toLong(), null, onBack = back, onDone = { back() }) }
                page("settings") { SettingsScreen(back) }
                page("disc/{id}", "id") { DiscScreen(id = it!!.toLong(), onBack = back, onEdit = { controller.navigate("edit/$it") { launchSingleTop = true } }) }
            }
            val news by app.changelog.news.collectAsStateWithLifecycle()
            if (news.isNotEmpty()) ChangelogSheet(news, app.changelog::told)
            // Above the button to scan.
            Box(Modifier.fillMaxSize()) {
                SnackbarHost(removed.snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp))
            }
        }
    }
}

private fun NavGraphBuilder.page(route: String, argument: String? = null, content: @Composable (String?) -> Unit) {
    val optional = route.contains('?')
    val arguments = listOfNotNull(
        argument?.let { navArgument(it) { type = NavType.StringType; nullable = optional } },
    )
    composable(route, arguments) { entry ->
        CompositionLocalProvider(LocalPage provides this) { content(argument?.let { entry.arguments?.getString(it) }) }
    }
}
