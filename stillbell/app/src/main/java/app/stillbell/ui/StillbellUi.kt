package app.stillbell.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import app.stillbell.ui.look.HomeActions
import app.stillbell.ui.look.Page
import app.stillbell.ui.look.SittingActions
import kotlinx.serialization.Serializable

@Serializable
private data object Main : NavKey

@Serializable
private data object Journal : NavKey

@Serializable
private data object Settings : NavKey

@Serializable
private data object Privacy : NavKey

@Composable
fun StillbellUi(state: MainState, timer: TimerViewModel) {
    state.look.look.Theme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val stack = rememberNavBackStack(Main)
            fun back() {
                if (stack.size > 1) stack.removeAt(stack.lastIndex)
            }
            // Opened from the notification, the sit itself is what the user wants to see.
            val sitting = state.stage is Stage.Sitting
            LaunchedEffect(sitting) {
                if (sitting) while (stack.size > 1) back()
            }
            NavDisplay(
                backStack = stack,
                onBack = ::back,
                entryProvider = entryProvider {
                    entry<Main> {
                        MainScreen(
                            state = state,
                            timer = timer,
                            openJournal = { stack.add(Journal) },
                            openSettings = { stack.add(Settings) },
                        )
                    }
                    entry<Journal> { JournalRoute(onBack = ::back) }
                    entry<Settings> { SettingsRoute(onBack = ::back, openPrivacy = { stack.add(Privacy) }) }
                    entry<Privacy> { PrivacyScreen(onBack = ::back) }
                },
            )
        }
    }
}

@Composable
private fun MainScreen(
    state: MainState,
    timer: TimerViewModel,
    openJournal: () -> Unit,
    openSettings: () -> Unit,
) {
    val look = state.look.look
    AnimatedContent(
        targetState = state.stage,
        contentKey = { it::class },
        transitionSpec = { fadeIn(tween(600)) togetherWith fadeOut(tween(300)) },
        label = "stage",
    ) { stage ->
        when (stage) {
            is Stage.Home -> {
                var page by rememberSaveable { mutableStateOf<Page?>(null) }
                look.Home(
                    timer = stage.timer,
                    streak = stage.streak,
                    actions = HomeActions(
                        setMinutes = { minutes -> timer.update { it.withMinutes(minutes) } },
                        open = { page = it },
                        begin = timer::begin,
                        openJournal = openJournal,
                        openSettings = openSettings,
                    ),
                )
                if (stage.mediaMuted) MutedNotice()
                page?.let { first ->
                    TimerSheet(first, stage.timer, onChange = timer::update, onDismiss = { page = null })
                }
            }
            is Stage.Sitting -> {
                var ending by rememberSaveable { mutableStateOf(false) }
                val sit = stage.sit
                val sat = sit.plan.satMs(sit.positionMs)
                val end = {
                    if (sat < MIN_KEPT_MS) {
                        timer.end(sit, keep = false)
                    } else {
                        timer.pause()
                        ending = true
                    }
                }
                // Back leaves the app rather than ending the sit, and the sit carries on in the background.
                look.Sitting(sit, SittingActions(pause = timer::pause, resume = timer::resume, end = end))
                if (ending) {
                    EndDialog(
                        satMs = sat,
                        onKeep = { timer.end(sit, keep = true) },
                        onDiscard = { timer.end(sit, keep = false) },
                        onContinue = {
                            ending = false
                            timer.resume()
                        },
                    )
                }
            }
            is Stage.Finished -> {
                BackHandler(onBack = timer::dismissFinished)
                look.Finished(stage.sit, stage.streak, onDone = timer::dismissFinished)
            }
        }
    }
}

private const val MIN_KEPT_MS = 60_000L
