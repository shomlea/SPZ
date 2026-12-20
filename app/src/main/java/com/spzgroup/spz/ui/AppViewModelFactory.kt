package com.spzgroup.spz.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.spzgroup.spz.data.AppRepository
import com.spzgroup.spz.data.AppSettings
import com.spzgroup.spz.discover.DiscoverRepository
import com.spzgroup.spz.timer.FocusTimer
import com.spzgroup.spz.ui.discover.DiscoverViewModel
import com.spzgroup.spz.ui.home.HomeViewModel
import com.spzgroup.spz.ui.library.LibraryViewModel
import com.spzgroup.spz.ui.player.PlayerViewModel
import com.spzgroup.spz.ui.reader.AudioPlayerViewModel
import com.spzgroup.spz.ui.reader.ReaderViewModel
import com.spzgroup.spz.ui.reminders.RemindersViewModel

// Lets every ViewModel receive what it needs in its constructor.
class AppViewModelFactory(
    private val repository: AppRepository,
    private val discover: DiscoverRepository,
    private val appContext: Context,
    private val focusTimer: FocusTimer,
    private val settings: AppSettings
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val viewModel = when {
            modelClass.isAssignableFrom(HomeViewModel::class.java) ->
                HomeViewModel(repository, focusTimer, settings)
            modelClass.isAssignableFrom(PlayerViewModel::class.java) -> PlayerViewModel(repository)
            modelClass.isAssignableFrom(LibraryViewModel::class.java) -> LibraryViewModel(repository, discover)
            modelClass.isAssignableFrom(ReaderViewModel::class.java) ->
                ReaderViewModel(repository, focusTimer, settings)
            modelClass.isAssignableFrom(RemindersViewModel::class.java) -> RemindersViewModel(repository)
            modelClass.isAssignableFrom(AudioPlayerViewModel::class.java) ->
                AudioPlayerViewModel(repository, discover, appContext, focusTimer, settings)
            modelClass.isAssignableFrom(DiscoverViewModel::class.java) -> DiscoverViewModel(discover)
            else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
        }
        return viewModel as T
    }
}