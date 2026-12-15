package com.spzgroup.spz.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

// Put this inside a reader screen. Reading time counts only while the reader is
// really on screen: pressing Home, locking the phone or opening another app pauses it.
// The time is saved once a minute, so closing the app loses at most the last minute.
@Composable
fun TrackReadingTime(viewModel: ReaderViewModel) {
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        // Focus mode counts down only while a reader is open
        viewModel.setReaderOpen(true)

        // ON_START: the reader is visible. ON_STOP: the app went to the background
        // or the screen turned off.
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.startCounting()
                Lifecycle.Event.ON_STOP -> viewModel.stopCounting()
                else -> Unit
            }
        }
        // Adding the observer also sends ON_START right away if the app is already visible
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setReaderOpen(false)
            viewModel.stopCounting()
        }
    }

    // Save the counted time once a minute while the reader stays open
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            viewModel.saveCountedTime()
        }
    }
}