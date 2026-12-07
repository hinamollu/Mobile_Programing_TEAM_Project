package com.mobileprograming.teamproject.feature.social

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.ourroom.applyEditorInsets
import com.mobileprograming.teamproject.R

/** 목록 화면(친구/초대/알림/공유)이 같이 쓰는 행 모양 */
sealed class SocialRow {
    data class Section(val title: String) : SocialRow()
    data class Hint(val text: String) : SocialRow()
    data class Item(
        val name: String,
        val info: String = "",
        val badge: String? = null,
        val primary: String? = null,
        val secondary: String? = null,
        val onPrimary: () -> Unit = {},
        val onSecondary: () -> Unit = {},
        val onClick: (() -> Unit)? = null,
    ) : SocialRow()
}

class SocialListAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private var rows: List<SocialRow> = emptyList()

    fun submit(newRows: List<SocialRow>) {
        rows = newRows
        notifyDataSetChanged()
    }

    private class Plain(view: View) : RecyclerView.ViewHolder(view)

    override fun getItemViewType(position: Int) = when (rows[position]) {
        is SocialRow.Section -> R.layout.pm_item_section
        is SocialRow.Hint -> R.layout.social_item_hint
        is SocialRow.Item -> R.layout.social_item_row
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
        Plain(LayoutInflater.from(parent.context).inflate(viewType, parent, false))

    override fun getItemCount() = rows.size

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val view = holder.itemView
        when (val row = rows[position]) {
            is SocialRow.Section -> view.findViewById<TextView>(R.id.pm_name).text = row.title
            is SocialRow.Hint -> view.findViewById<TextView>(R.id.social_hint).text = row.text
            is SocialRow.Item -> bindItem(view, row)
        }
    }

    private fun bindItem(view: View, row: SocialRow.Item) {
        view.findViewById<TextView>(R.id.social_avatar).text = row.name.take(1)
        view.findViewById<TextView>(R.id.social_name).text = row.name
        view.findViewById<TextView>(R.id.social_info).apply {
            text = row.info
            visibility = if (row.info.isBlank()) View.GONE else View.VISIBLE
        }
        view.findViewById<TextView>(R.id.social_badge).apply {
            text = row.badge
            visibility = if (row.badge == null) View.GONE else View.VISIBLE
        }
        fun button(id: Int, label: String?, action: () -> Unit) {
            val b = view.findViewById<Button>(id)
            b.text = label
            b.contentDescription = label?.let { "${row.name} $it" }
            b.visibility = if (label == null) View.GONE else View.VISIBLE
            b.setOnClickListener { action() }
        }
        button(R.id.social_primary, row.primary, row.onPrimary)
        button(R.id.social_secondary, row.secondary, row.onSecondary)
        view.setOnClickListener(row.onClick?.let { click -> View.OnClickListener { click() } })
        view.isClickable = row.onClick != null
    }
}

/** 목록 화면의 공통 뼈대: 상단 바(뒤로가기/제목/오른쪽 글자 버튼) + 목록 */
internal fun androidx.activity.ComponentActivity.setUpSocialList(title: String, actionLabel: String? = null, onAction: () -> Unit = {}): SocialListAdapter {
    enableEdgeToEdge()
    setContentView(R.layout.social_activity_list)
    findViewById<View>(R.id.social_root).applyEditorInsets()
    findViewById<TextView>(R.id.social_title).text = title
    findViewById<View>(R.id.social_back).setOnClickListener { finish() }
    findViewById<TextView>(R.id.social_action).apply {
        if (actionLabel != null) {
            text = actionLabel
            visibility = View.VISIBLE
            setOnClickListener { onAction() }
        }
    }
    val adapter = SocialListAdapter()
    findViewById<RecyclerView>(R.id.social_list).apply {
        layoutManager = LinearLayoutManager(this@setUpSocialList)
        this.adapter = adapter
    }
    return adapter
}

internal fun AlertDialog.tintButtons(): AlertDialog {
    val teal = ContextCompat.getColor(context, R.color.pm_teal)
    getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(teal)
    getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(teal)
    return this
}
