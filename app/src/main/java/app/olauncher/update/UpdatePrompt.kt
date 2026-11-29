package app.olauncher.update

import android.view.LayoutInflater
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import app.olauncher.R
import app.olauncher.databinding.DialogBaseBinding
import app.olauncher.helper.OlDialog
import app.olauncher.helper.showToast
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The "a new version is ready" dialog. It comes back every time the home screen does until the
 * update is installed; Later only puts it away for this visit.
 */
class UpdatePrompt(private val activity: AppCompatActivity) {
    private var dialog: OlDialog? = null
    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    /** Checks GitHub (at most every 30 minutes) and shows the dialog when this build is behind. */
    fun checkAndShow(force: Boolean = false, onResult: ((Boolean?) -> Unit)? = null) {
        if (!AppUpdater.enabled) {
            onResult?.invoke(null)
            return
        }
        if (checkJob?.isActive == true) return
        checkJob = activity.lifecycleScope.launch {
            val release = AppUpdater.check(activity, force)
            onResult?.invoke(if (release == null && AppUpdater.lastCheckFailed) null else release != null)
            if (release != null) show(release)
        }
    }

    fun dismiss() {
        if (downloadJob?.isActive == true) return
        dialog?.dismiss()
        dialog = null
    }

    private fun show(release: AppUpdater.Release) {
        if (dialog?.isShowing == true || activity.isFinishing) return
        val d = OlDialog(activity)
        val b = DialogBaseBinding.inflate(LayoutInflater.from(d.context))
        b.tvTitle.setText(R.string.update_available)
        b.tvMessage.text = activity.getString(R.string.update_message, release.commit.take(7))
        b.tvMessage.isVisible = true
        b.tvAction.setText(R.string.update_now)
        b.tvNeutral.setText(R.string.later)
        b.tvNeutral.isVisible = true
        d.setView(b.root)
        d.setCancelable(false)
        b.ivClose.setOnClickListener { if (downloadJob?.isActive != true) d.dismiss() }
        b.tvNeutral.setOnClickListener {
            downloadJob?.cancel()
            d.dismiss()
        }
        b.tvAction.setOnClickListener {
            if (downloadJob?.isActive == true) return@setOnClickListener
            if (!AppUpdater.canInstall(activity)) {
                activity.showToast(activity.getString(R.string.update_allow_install))
                AppUpdater.openInstallPermissionSettings(activity)
                return@setOnClickListener
            }
            b.tvAction.alpha = 0.5f
            downloadJob = activity.lifecycleScope.launch {
                try {
                    val apk = AppUpdater.download(activity, release) { p ->
                        activity.runOnUiThread {
                            b.tvMessage.text = activity.getString(R.string.update_downloading, (p * 100).toInt())
                        }
                    }
                    b.tvMessage.text = activity.getString(R.string.update_message, release.commit.take(7))
                    AppUpdater.install(activity, apk)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    b.tvMessage.text = activity.getString(R.string.update_failed)
                } finally {
                    b.tvAction.alpha = 1f
                }
            }
        }
        dialog = d
        d.showRespectingStatusBar()
    }
}
