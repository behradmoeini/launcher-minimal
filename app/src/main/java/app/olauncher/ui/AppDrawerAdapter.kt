package app.olauncher.ui

import android.content.Context
import android.content.pm.LauncherApps
import android.os.UserHandle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Filter
import android.widget.Filterable
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import app.olauncher.R
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.databinding.AdapterAppDrawerBinding
import app.olauncher.databinding.AdapterPrivateSpaceHeaderBinding
import app.olauncher.helper.appLabelScore
import app.olauncher.helper.hideKeyboard
import app.olauncher.helper.isSystemApp
import app.olauncher.helper.showKeyboard

class AppDrawerAdapter(
    private val extras: app.olauncher.data.Extras,
    private var flag: Int,
    private val appLabelGravity: Int,
    private val appClickListener: (AppModel) -> Unit,
    private val appInfoListener: (AppModel) -> Unit,
    private val appDeleteListener: (AppModel) -> Unit,
    private val appHideListener: (AppModel) -> Unit,
    private val appRenameListener: (AppModel, String) -> Unit,
    private val privateSpaceToggleListener: () -> Unit = {},
    private val privateSpaceSettingsListener: () -> Unit = {},
    private val renameStartedListener: (position: Int) -> Unit = {},
    private val pauseListener: (AppModel) -> Unit = {},
    private val groupListener: (AppModel) -> Unit = {},
    private val renameEndedListener: () -> Unit = {},
) : ListAdapter<AppModel, RecyclerView.ViewHolder>(DIFF_CALLBACK), Filterable {

    companion object {
        fun groupKey(app: AppModel) = app.appPackage + "|" + app.user.toString()

        const val VIEW_TYPE_APP = 0
        const val VIEW_TYPE_PRIVATE_HEADER = 1

        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<AppModel>() {
            override fun areItemsTheSame(oldItem: AppModel, newItem: AppModel): Boolean = when {
                oldItem is AppModel.App && newItem is AppModel.App ->
                    oldItem.appPackage == newItem.appPackage && oldItem.user == newItem.user

                oldItem is AppModel.PinnedShortcut && newItem is AppModel.PinnedShortcut ->
                    oldItem.identity == newItem.identity

                oldItem is AppModel.PrivateSpaceHeader && newItem is AppModel.PrivateSpaceHeader -> true

                else -> false
            }

            override fun areContentsTheSame(oldItem: AppModel, newItem: AppModel): Boolean =
                oldItem == newItem
        }
    }

    private var autoLaunch = true
    private var isBangSearch = false
    private var autoLaunchedQuery: String? = null
    var allowAutoLaunch = true
    private val appFilter = createAppFilter()
    private val myUserHandle = android.os.Process.myUserHandle()

    // Lists handed to submitList() are never mutated afterwards: ListAdapter diffs against the
    // list it was given, so editing that list in place (as hiding an app used to do with
    // removeAt + notifyItemRemoved) left the adapter's idea of the rows out of step with the rows
    // on screen and drew some apps twice until they were scrolled away (#794).
    private var appsList: List<AppModel> = emptyList()
    private var appFilteredList: List<AppModel> = emptyList()
    private var currentQuery: CharSequence? = null

    override fun getItemViewType(position: Int): Int {
        return when (currentList.getOrNull(position)) {
            is AppModel.PrivateSpaceHeader -> VIEW_TYPE_PRIVATE_HEADER
            else -> VIEW_TYPE_APP
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_PRIVATE_HEADER -> PrivateSpaceHeaderViewHolder(
                AdapterPrivateSpaceHeaderBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )

            else -> ViewHolder(
                AdapterAppDrawerBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        try {
            val appModel = currentList.getOrNull(position) ?: return
            when (holder) {
                is PrivateSpaceHeaderViewHolder -> {
                    holder.bind(
                        appLabelGravity,
                        privateSpaceToggleListener,
                        privateSpaceSettingsListener,
                    )
                }

                is ViewHolder -> holder.bind(
                    flag,
                    appLabelGravity,
                    myUserHandle,
                    appModel,
                    appClickListener,
                    appDeleteListener,
                    appInfoListener,
                    appHideListener,
                    appRenameListener,
                    renameStartedListener,
                    renameEndedListener,
                    pauseListener,
                    groupListener,
                    extras,
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun getFilter(): Filter = this.appFilter

    private fun createAppFilter(): Filter {
        return object : Filter() {
            override fun performFiltering(charSearch: CharSequence?): FilterResults {
                isBangSearch = charSearch?.startsWith("!") ?: false
                // Off unless the user turned it on: a search narrowed to one app waits for a tap
                autoLaunch = extras.autoOpenSingle && allowAutoLaunch && (charSearch?.startsWith(" ")?.not() ?: true)

                val source = appsList
                val query = charSearch?.toString()?.trim().orEmpty()
                val appFilteredList = when {
                    query.isEmpty() -> source
                    // "#work" lists the apps in that group
                    query.startsWith("#") -> {
                        val group = query.removePrefix("#").trim().lowercase()
                        source.filter { app ->
                            app !is AppModel.PrivateSpaceHeader && app.appPackage.isNotEmpty() &&
                                    (group.isEmpty() || extras.groupOf(groupKey(app))?.startsWith(group) == true)
                        }
                    }
                    else -> source.asSequence()
                        .filter { it !is AppModel.PrivateSpaceHeader && it.appPackage.isNotEmpty() }
                        .map { it to appLabelScore(it.appLabel, query) }
                        .filter { it.second > 0 }
                        // Best match first; among equal matches the app opened most often
                        .sortedWith(compareByDescending<Pair<AppModel, Int>> { it.second }
                            .thenByDescending { if (extras.sortByUsage) extras.launchCount(it.first.appPackage) else 0 })
                        .map { it.first }
                        .toList()
                }

                val filterResults = FilterResults()
                filterResults.values = appFilteredList
                return filterResults
            }

            @Suppress("UNCHECKED_CAST")
            override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
                results?.values?.let {
                    val items = it as List<AppModel>
                    currentQuery = constraint
                    appFilteredList = items
                    submitList(appFilteredList) {
                        autoLaunch(constraint?.toString())
                    }
                }
            }
        }
    }

    private fun autoLaunch(query: String?) {
        // App list refreshes re-run the current query, so launch only once until it changes
        if (query == autoLaunchedQuery) return
        autoLaunchedQuery = null
        try {
            if (itemCount == 1
                && !currentQuery.isNullOrBlank()
                && autoLaunch
                && isBangSearch.not()
                && flag == Constants.FLAG_LAUNCH_APP
                && appFilteredList.isNotEmpty()
                && appFilteredList[0] !is AppModel.PrivateSpaceHeader
                // Skip the empty bottom-padding item, left alone when the app list is empty
                && appFilteredList[0].appPackage.isNotEmpty()
            ) {
                autoLaunchedQuery = query
                appClickListener(appFilteredList[0])
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setAppList(appsList: List<AppModel>) {
        // Add empty app for bottom padding in recyclerview and assign to list
        val withPadding = appsList + AppModel.App(
            appLabel = "",
            key = null,
            appPackage = "",
            activityClassName = "",
            isNew = false,
            user = myUserHandle
        )
        this.appsList = withPadding
        this.appFilteredList = withPadding
        submitList(withPadding)
    }

    /** Drops one app from the list at once, before the reloaded list arrives. */
    fun removeApp(appModel: AppModel) {
        appsList = appsList.filterNot { it == appModel }
        appFilteredList = appFilteredList.filterNot { it == appModel }
        submitList(appFilteredList)
    }

    fun visibleAppCount(): Int = currentList.count { it !is AppModel.PrivateSpaceHeader && it.appPackage.isNotEmpty() }

    fun launchFirstInList() {
        val first = appFilteredList.firstOrNull { it !is AppModel.PrivateSpaceHeader && it.appPackage.isNotEmpty() }
        if (first != null) appClickListener(first)
    }

    class PrivateSpaceHeaderViewHolder(private val binding: AdapterPrivateSpaceHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(
            appLabelGravity: Int,
            toggleListener: () -> Unit,
            settingsListener: () -> Unit,
        ) = with(binding) {
            privateSpaceTitle.gravity = appLabelGravity
            privateSpaceTitle.setOnClickListener { toggleListener() }
            privateSpaceTitle.setOnLongClickListener {
                settingsListener()
                true
            }
        }
    }

    class ViewHolder(private val binding: AdapterAppDrawerBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(
            flag: Int,
            appLabelGravity: Int,
            myUserHandle: UserHandle,
            appModel: AppModel,
            clickListener: (AppModel) -> Unit,
            appDeleteListener: (AppModel) -> Unit,
            appInfoListener: (AppModel) -> Unit,
            appHideListener: (AppModel) -> Unit,
            appRenameListener: (AppModel, String) -> Unit,
            renameStartedListener: (Int) -> Unit,
            renameEndedListener: () -> Unit,
            pauseListener: (AppModel) -> Unit,
            groupListener: (AppModel) -> Unit,
            extras: app.olauncher.data.Extras,
        ) = with(binding) {
            appHideLayout.visibility = View.GONE
            renameLayout.visibility = View.GONE
            appTitle.visibility = View.VISIBLE

            // Show indicators in title based on app type and state
            appTitle.text = buildString {
                append(appModel.appLabel)
                if (appModel.isNew) append(" ✦")
            }
            appTitle.gravity = appLabelGravity
            otherProfileIndicator.isVisible = appModel.user != myUserHandle

            appTitle.setOnClickListener { clickListener(appModel) }

            appTitle.setOnLongClickListener {
                if (appModel.appPackage.isNotEmpty()) {
                    appDelete.alpha = when (
                        appModel is AppModel.PinnedShortcut || !root.context.isSystemApp(appModel.appPackage, appModel.user)
                    ) {
                        true -> 1.0f
                        false -> 0.5f
                    }
                    appDelete.text = if (appModel is AppModel.PinnedShortcut)
                        root.context.getString(R.string.remove)
                    else
                        root.context.getString(R.string.delete)
                    appHide.text = if (flag == Constants.FLAG_HIDDEN_APPS)
                        root.context.getString(R.string.adapter_show)
                    else
                        root.context.getString(R.string.adapter_hide)
                    appTitle.visibility = View.INVISIBLE
                    appHide.alpha = when (appModel is AppModel.PinnedShortcut) {
                        true -> 0.5f
                        false -> 1.0f
                    }
                    appHideLayout.visibility = View.VISIBLE
                    showMenuPage(more = false, canRename = flag != Constants.FLAG_HIDDEN_APPS)
                    appPause.text = root.context.getString(
                        if (extras.isMindful(appModel.appPackage)) R.string.paused else R.string.pause
                    )
                    appPause.alpha = if (appModel is AppModel.PinnedShortcut) 0.5f else 1f
                    appGroup.text = extras.groupOf(groupKey(appModel))?.let { "#$it" }
                        ?: root.context.getString(R.string.group)
                }
                true
            }

            // Configure rename behavior
            appRename.setOnClickListener {
                if (appModel.appPackage.isNotEmpty()) {
                    etAppRename.hint = getAppName(etAppRename.context, appModel.appPackage, appModel.user)
                    etAppRename.setText(appModel.appLabel)
                    etAppRename.setSelectAllOnFocus(true)
                    renameLayout.visibility = View.VISIBLE
                    appHideLayout.visibility = View.GONE
                    etAppRename.imeOptions = EditorInfo.IME_ACTION_DONE
                    // Lift the row above the keyboard before it opens (#410)
                    renameStartedListener(bindingAdapterPosition)
                    etAppRename.showKeyboard()
                }
            }
            etAppRename.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
                appTitle.visibility = if (hasFocus) View.INVISIBLE else View.VISIBLE
            }
            etAppRename.addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) {
                    etAppRename.hint = getAppName(etAppRename.context, appModel.appPackage, appModel.user)
                }

                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) {
                }

                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    etAppRename.hint = ""
                }
            })
            etAppRename.setOnEditorActionListener { _, actionCode, _ ->
                if (actionCode == EditorInfo.IME_ACTION_DONE) {
                    val renameLabel = etAppRename.text.toString().trim()
                    if (renameLabel.isNotBlank() && appModel.appPackage.isNotBlank()) {
                        etAppRename.hideKeyboard()
                        appRenameListener(appModel, renameLabel)
                        renameLayout.visibility = View.GONE
                        renameEndedListener()
                    }
                    return@setOnEditorActionListener true
                }
                false
            }
            tvSaveRename.setOnClickListener {
                etAppRename.hideKeyboard()
                renameEndedListener()
                val renameLabel = etAppRename.text.toString().trim()
                if (renameLabel.isNotBlank() && appModel.appPackage.isNotBlank()) {
                    appRenameListener(appModel, renameLabel)
                    renameLayout.visibility = View.GONE
                } else {
                    appRenameListener(
                        appModel,
                        getAppName(etAppRename.context, appModel.appPackage, appModel.user)
                    )
                    renameLayout.visibility = View.GONE
                }
            }
            appInfo.setOnClickListener { appInfoListener(appModel) }
            appMore.setOnClickListener { showMenuPage(more = true, canRename = flag != Constants.FLAG_HIDDEN_APPS) }
            appBack.setOnClickListener { showMenuPage(more = false, canRename = flag != Constants.FLAG_HIDDEN_APPS) }
            appPause.setOnClickListener {
                pauseListener(appModel)
                appHideLayout.visibility = View.GONE
                appTitle.visibility = View.VISIBLE
            }
            appGroup.setOnClickListener {
                groupListener(appModel)
                appHideLayout.visibility = View.GONE
                appTitle.visibility = View.VISIBLE
            }
            appDelete.setOnClickListener { appDeleteListener(appModel) }
            appMenuClose.setOnClickListener {
                appHideLayout.visibility = View.GONE
                appTitle.visibility = View.VISIBLE
            }
            appRenameClose.setOnClickListener {
                etAppRename.hideKeyboard()
                renameLayout.visibility = View.GONE
                appTitle.visibility = View.VISIBLE
                renameEndedListener()
            }
            appHide.setOnClickListener { appHideListener(appModel) }
        }

        // The long-press menu has two pages of five so each button keeps room for its label:
        // the everyday actions first, the rest behind More.
        private fun showMenuPage(more: Boolean, canRename: Boolean) = with(binding) {
            appHide.isVisible = !more
            appInfo.isVisible = !more
            appDelete.isVisible = !more
            appMore.isVisible = !more
            appRename.isVisible = more && canRename
            appPause.isVisible = more
            appGroup.isVisible = more
            appBack.isVisible = more
        }

        private fun getAppName(context: Context, appPackage: String, user: UserHandle): String {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            return try {
                val activityList = launcherApps.getActivityList(appPackage, user)
                if (activityList.isNotEmpty()) {
                    activityList.first().label.toString()
                } else {
                    val packageManager = context.packageManager
                    packageManager.getApplicationLabel(
                        packageManager.getApplicationInfo(appPackage, 0)
                    ).toString()
                }
            } catch (_: Exception) {
                "" // As a fallback, display an empty string.
            }
        }
    }
}
