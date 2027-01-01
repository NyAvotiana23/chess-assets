package io.github.nyavotiana23.chessassets.feature.manual

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.nyavotiana23.chessassets.feature.analysis.navigateToAnalysis
import io.github.nyavotiana23.chessassets.feature.editor.navigateToEditor
import io.github.nyavotiana23.chessassets.feature.settings.navigateToSettings
import io.github.nyavotiana23.chessassets.ui.LocalAppSettings
import io.github.nyavotiana23.chessassets.ui.board.rememberBoardFeedback
import kotlinx.serialization.Serializable

@Serializable
data object ManualRoute

@Serializable
data class LessonRoute(val lessonId: String)

fun NavGraphBuilder.manualGraph(navController: NavController) {
    composable<ManualRoute> {
        val viewModel: ManualViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        val language = appLanguage()
        LaunchedEffect(language) { viewModel.onAction(ManualAction.Load(language)) }
        ManualScreen(
            state,
            viewModel::onAction,
            onOpen = { navController.navigate(LessonRoute(it)) },
            onBack = { navController.popBackStack() },
        )
    }
    composable<LessonRoute> {
        val viewModel: LessonViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        val language = appLanguage()
        LaunchedEffect(language) { viewModel.onAction(LessonAction.Load(language)) }
        val feedback = rememberBoardFeedback()
        val settings = LocalAppSettings.current
        LaunchedEffect(viewModel, settings) {
            viewModel.effects.collect { effect ->
                when (effect) {
                    is LessonEffect.Sound -> feedback.play(effect.event, settings)
                }
            }
        }
        LessonScreen(
            state,
            viewModel::onAction,
            BoardLinks(
                analyse = { navController.navigateToAnalysis(fen = it) },
                edit = { navController.navigateToEditor(it) },
                settings = { navController.navigateToSettings() },
            ),
            onBack = { navController.popBackStack() },
        )
    }
}

@Composable
private fun appLanguage(): String = LocalConfiguration.current.locales[0].language

fun NavController.navigateToManual() = navigate(ManualRoute)
