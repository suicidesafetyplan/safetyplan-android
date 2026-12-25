package com.moodtools.safetyplan

import android.app.Application
import android.content.Context
import com.moodtools.safetyplan.ui.share.SharedFiles
import kotlinx.coroutines.launch

class SafetyPlanApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        use(AppGraph(this))
        graph.scope.launch { SharedFiles(this@SafetyPlanApp).deleteOld() }
    }

    /** Only [onCreate], and debug builds that start with a separate test folder (`TestStore`), call this. */
    internal fun use(graph: AppGraph) {
        this.graph = graph
        // The hotlines are read before anyone can open Crisis.
        graph.scope.launch { graph.crisis.data.value }
    }
}

/** The app's shared objects, from any context. */
val Context.graph: AppGraph get() = (applicationContext as SafetyPlanApp).graph
