package com.example.ourroom

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.ImageView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mobileprograming.teamproject.R
import com.mobileprograming.teamproject.data.Backend
import com.mobileprograming.teamproject.data.Furniture
import com.mobileprograming.teamproject.data.formatMeters
import com.mobileprograming.teamproject.data.launchApi
import com.mobileprograming.teamproject.ui.bindEmptyState

class FurnitureFragment : Fragment(R.layout.fragment_furniture) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.findViewById<RecyclerView>(R.id.recyclerViewFurniture).layoutManager =
            LinearLayoutManager(requireContext())
        view.findViewById<View>(R.id.fabAddFurniture).setOnClickListener { openFurnitureEditor() }
        view.findViewById<View>(R.id.furnitureEmpty).bindEmptyState(
            R.drawable.pm_furniture, R.string.empty_furniture_title, R.string.empty_furniture_message,
            R.string.empty_furniture_action, ::openFurnitureEditor)
    }

    private fun openFurnitureEditor() {
        startActivity(Intent(requireContext(), FurnitureEditActivity::class.java))
    }

    override fun onResume() {
        super.onResume()
        refreshFurniture()
    }

    private fun refreshFurniture() {
        launchApi {
            val items = Backend.call { furniture() }
            showFurniture(items)
        }
    }

    private fun showFurniture(items: List<Furniture>) {
        requireView().findViewById<View>(R.id.furnitureEmpty).isVisible = items.isEmpty()
        requireView().findViewById<View>(R.id.fabAddFurniture).isVisible = items.isNotEmpty()
        requireView().findViewById<RecyclerView>(R.id.recyclerViewFurniture).adapter =
            FurnitureAdapter(items, onEdit = { item ->
                startActivity(Intent(requireContext(), FurnitureEditActivity::class.java)
                    .putExtra(FurnitureEditActivity.EXTRA_FURNITURE_ID, item.id))
            }, onDuplicate = { item ->
                launchApi {
                    Backend.call { duplicateFurniture(item.id) }
                    refreshFurniture()
                }
            }, onDelete = { item ->
                AlertDialog.Builder(requireContext())
                    .setTitle("가구를 삭제하시겠습니까?")
                    .setMessage("${item.name}\n이미 배치안에 놓인 가구는 그대로 남습니다.")
                    .setNegativeButton(R.string.pm_cancel, null)
                    .setPositiveButton(R.string.pm_delete) { _, _ ->
                        launchApi {
                            Backend.call { deleteFurniture(item.id) }
                            refreshFurniture()
                        }
                    }.show().applyProjectButtonColor()
            })
    }
}

private class FurnitureAdapter(
    private val furniture: List<Furniture>,
    private val onEdit: (Furniture) -> Unit,
    private val onDuplicate: (Furniture) -> Unit,
    private val onDelete: (Furniture) -> Unit
) :
    RecyclerView.Adapter<FurnitureAdapter.Holder>() {
    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.tvTitle)
        val subtitle: TextView = view.findViewById(R.id.tvSub)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_card, parent, false)
        view.findViewById<ImageView>(R.id.catalogImage).setImageResource(R.drawable.pm_furniture)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = furniture[position]
        holder.title.text = item.name
        holder.subtitle.text = "${item.type} · ${formatMeters(item.width)}m × ${formatMeters(item.length)}m × " +
            "높이 ${formatMeters(item.height)}m"
        holder.itemView.findViewById<View>(R.id.btnMore).setOnClickListener { anchor ->
            PopupMenu(anchor.context, anchor).apply {
                menu.add("가구 수정").setOnMenuItemClickListener { onEdit(item); true }
                menu.add("가구 복제").setOnMenuItemClickListener { onDuplicate(item); true }
                menu.add("가구 삭제").setOnMenuItemClickListener { onDelete(item); true }
                show()
            }
        }
    }

    override fun getItemCount() = furniture.size
}
