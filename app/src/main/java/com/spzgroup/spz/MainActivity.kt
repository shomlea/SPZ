package com.spzgroup.spz

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spzgroup.spz.timer.FocusMode
import com.spzgroup.spz.ui.AppViewModelFactory
import com.spzgroup.spz.ui.discover.DiscoverScreen
import com.spzgroup.spz.ui.discover.DiscoverViewModel
import com.spzgroup.spz.ui.home.HomeScreen
import com.spzgroup.spz.ui.home.HomeViewModel
import com.spzgroup.spz.ui.library.LibraryScreen
import com.spzgroup.spz.ui.library.LibraryViewModel
import com.spzgroup.spz.ui.player.PlayerScreen
import com.spzgroup.spz.ui.player.PlayerViewModel
import com.spzgroup.spz.ui.reader.ReaderRouter
import com.spzgroup.spz.ui.reminders.RemindersScreen
import com.spzgroup.spz.ui.reminders.RemindersViewModel
import com.spzgroup.spz.ui.theme.CircadianFilter
import com.spzgroup.spz.ui.theme.SPZTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val app get() = application as SpzApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Light icons on a transparent bar, since the app is always dark
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val factory = AppViewModelFactory(app.repository, app.discover, applicationContext, app.focusTimer, app.settings)

        setContent {
            SPZTheme {
                val nightFilterOn by app.settings.nightFilter.collectAsState()
                val nightIntensity by app.settings.nightIntensity.collectAsState()
                val nightPreview by app.settings.nightPreview.collectAsState()

                CircadianFilter(enabled = nightFilterOn, intensity = nightIntensity, preview = nightPreview) {
                    SPZApp(factory)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // The focus-mode timer only counts while the app is on screen
        app.focusTimer.setAppVisible(true)
        // Files may have been deleted while the app was closed
        lifecycleScope.launch {
            app.repository.refreshAvailability()
            // Downloads may have finished or failed while the app was closed
            app.discover.sync()
        }
    }

    override fun onStop() {
        super.onStop()
        app.focusTimer.setAppVisible(false)
    }
}

@Composable
fun SPZApp(factory: AppViewModelFactory) {
    var currentTab by rememberSaveable { mutableStateOf(AppTab.HOME) }

    // Id of the title open in a reader or player, or null while we show the tabs
    var openBookId by rememberSaveable { mutableStateOf<Long?>(null) }

    // Reminders open from the card on Home, on top of the tabs
    var showReminders by rememberSaveable { mutableStateOf(false) }

    // Created once and kept while the activity lives, so switching tabs keeps their state
    val homeViewModel: HomeViewModel = viewModel(factory = factory)
    val playerViewModel: PlayerViewModel = viewModel(factory = factory)
    val libraryViewModel: LibraryViewModel = viewModel(factory = factory)
    val remindersViewModel: RemindersViewModel = viewModel(factory = factory)
    val discoverViewModel: DiscoverViewModel = viewModel(factory = factory)

    // Kept here so Discover remembers how far you scrolled after opening a book
    val discoverGridState = rememberLazyGridState()

    val bookId = openBookId
    when {
        bookId != null -> ReaderRouter(
            bookId = bookId,
            factory = factory,
            onClose = { openBookId = null }
        )

        showReminders -> {
            // The phone's back button goes back to Home
            BackHandler { showReminders = false }
            Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                RemindersScreen(
                    viewModel = remindersViewModel,
                    onBack = { showReminders = false },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }

        else -> {
            // Back on another tab goes to Home first, instead of closing the app
            BackHandler(enabled = currentTab != AppTab.HOME) { currentTab = AppTab.HOME }
            MainTabs(currentTab, { currentTab = it }) { screenModifier ->
                when (currentTab) {
                    AppTab.HOME -> HomeScreen(
                        viewModel = homeViewModel,
                        onOpenBook = { openBookId = it },
                        onOpenReminders = { showReminders = true },
                        modifier = screenModifier
                    )
                    AppTab.PLAYER -> PlayerScreen(
                        viewModel = playerViewModel,
                        onOpenBook = { openBookId = it },
                        modifier = screenModifier
                    )
                    AppTab.DISCOVER -> DiscoverScreen(
                        viewModel = discoverViewModel,
                        gridState = discoverGridState,
                        onOpenBook = { openBookId = it },
                        modifier = screenModifier
                    )
                    AppTab.LIBRARY -> LibraryScreen(
                        viewModel = libraryViewModel,
                        onOpenBook = { openBookId = it },
                        modifier = screenModifier
                    )
                }
            }
        }
    }

    // The "time's up" pop-up appears on top of any screen, including the readers
    val timer by homeViewModel.timerState.collectAsState()
    if (timer.finished) {
        val activity = if (timer.mode == FocusMode.READING) "reading" else "listening"
        val minutes = timer.totalMs / 60_000
        AlertDialog(
            onDismissRequest = { homeViewModel.dismissTimerPopup() },
            title = { Text("Focus session done") },
            text = { Text("You finished your $minutes-minute $activity session. Nicely done.") },
            confirmButton = {
                TextButton(onClick = { homeViewModel.dismissTimerPopup() }) { Text("OK") }
            }
        )
    }
}

// The tabs screen: bottom bar plus the selected tab's content
@Composable
private fun MainTabs(
    current: AppTab,
    onSelect: (AppTab) -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = { BottomBar(current = current, onSelect = onSelect) }
    ) { innerPadding ->
        content(Modifier.padding(innerPadding))
    }
}

@Composable
private fun BottomBar(current: AppTab, onSelect: (AppTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    NavigationBar(containerColor = colors.surfaceContainer) {
        AppTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == current,
                onClick = { onSelect(tab) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label) },
                // Amber for the selected tab, muted for the others
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.primary,
                    selectedTextColor = colors.primary,
                    indicatorColor = colors.primaryContainer,
                    unselectedIconColor = colors.onSurfaceVariant,
                    unselectedTextColor = colors.onSurfaceVariant
                )
            )
        }
    }
}

enum class AppTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    PLAYER("Player", Icons.Rounded.Headphones),
    DISCOVER("Discover", Icons.Rounded.Explore),
    LIBRARY("Library", Icons.Rounded.LocalLibrary)
}