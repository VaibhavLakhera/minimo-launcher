package com.minimo.launcher.utils

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HomePressedNotifier @Inject constructor() {
    // Each event says whether Home was pressed from another app, with the launcher off screen.
    private val _homePressedEvent = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val homePressedEvent = _homePressedEvent.asSharedFlow()

    fun notifyHomePressed(fromAnotherApp: Boolean) {
        _homePressedEvent.tryEmit(fromAnotherApp)
    }
}