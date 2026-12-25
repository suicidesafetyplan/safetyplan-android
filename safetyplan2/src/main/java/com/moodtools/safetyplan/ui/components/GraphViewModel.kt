package com.moodtools.safetyplan.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.moodtools.safetyplan.AppGraph
import com.moodtools.safetyplan.graph

/** A screen's view model, made from the app's shared objects. [key] tells two of the same kind apart. */
@Composable
inline fun <reified VM : ViewModel> graphViewModel(key: String? = null, crossinline create: (AppGraph) -> VM): VM {
    val graph = LocalContext.current.graph
    return viewModel(key = key) { create(graph) }
}
