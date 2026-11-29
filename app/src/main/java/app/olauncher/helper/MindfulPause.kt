package app.olauncher.helper

import android.content.Context
import android.view.LayoutInflater
import androidx.core.view.isVisible
import app.olauncher.MainViewModel
import app.olauncher.R
import app.olauncher.databinding.DialogBaseBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The mindful pause: a short wait with the question "do you need this now?" before an app the
 * user marked opens. Open stays disabled until the wait is over; Not now just closes.
 */
fun Context.showMindfulPause(scope: CoroutineScope, request: MainViewModel.PauseRequest): OlDialog {
    val dialog = OlDialog(this)
    val b = DialogBaseBinding.inflate(LayoutInflater.from(dialog.context))
    b.tvTitle.text = request.label
    b.tvMessage.isVisible = true
    b.tvNeutral.setText(R.string.not_now)
    b.tvNeutral.isVisible = true
    b.tvAction.setText(R.string.open_app)
    b.tvAction.isEnabled = false
    b.tvAction.alpha = 0.4f
    dialog.setView(b.root)
    b.ivClose.setOnClickListener { dialog.dismiss() }
    b.tvNeutral.setOnClickListener { dialog.dismiss() }
    b.tvAction.setOnClickListener {
        dialog.dismiss()
        request.proceed()
    }
    val job = scope.launch {
        for (left in request.seconds downTo 1) {
            b.tvMessage.text = getString(R.string.pause_question, left)
            delay(1000)
        }
        b.tvMessage.text = getString(R.string.pause_ready)
        b.tvAction.isEnabled = true
        b.tvAction.alpha = 1f
    }
    dialog.setOnDismissListener { job.cancel() }
    dialog.showRespectingStatusBar()
    return dialog
}
