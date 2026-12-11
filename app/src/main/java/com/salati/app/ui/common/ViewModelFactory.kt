package com.salati.app.ui.common

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.salati.app.SalatiApp
import com.salati.app.di.AppContainer

/** Builds ViewModels from the application's [AppContainer] (manual DI). */
inline fun <reified VM : ViewModel> appViewModelFactory(
    crossinline create: (container: AppContainer, app: SalatiApp, handle: SavedStateHandle) -> VM,
): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as SalatiApp
        create(app.container, app, createSavedStateHandle())
    }
}
