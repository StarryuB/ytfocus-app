package com.ytfocus.app.vpn

/** tearDown can be called from the main thread, the recover thread and onDestroy at once. begin() is true for exactly one caller per run; rearm() opens the next run. */
internal class TearDownGate {
    private var done = false
    @Synchronized fun begin(): Boolean { if (done) return false; done = true; return true }
    @Synchronized fun rearm() { done = false }
    /** [runEp]: the run number a caller read before it checked epoch.isCurrent; null for a caller that owns the run it ends (Stop, revoke, destroy, a start's own failure). */
    @Synchronized fun beginFor(runEp: Int?, epoch: RunEpoch): Boolean = if (runEp != null && !epoch.isCurrent(runEp)) false else begin()
}
