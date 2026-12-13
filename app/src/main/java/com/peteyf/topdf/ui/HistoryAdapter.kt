package com.peteyf.topdf.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.peteyf.topdf.data.HistoryEntry
import com.peteyf.topdf.databinding.ItemHistoryBinding
import com.peteyf.topdf.util.FileUtils
import java.text.DateFormat
import java.util.Date

class HistoryAdapter(
    private val entries: MutableList<HistoryEntry>,
    private val onOpen: (HistoryEntry) -> Unit,
    private val onShare: (HistoryEntry) -> Unit,
    private val onDelete: (HistoryEntry) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.Holder>() {

    class Holder(val binding: ItemHistoryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemHistoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = entries[position]
        val context = holder.binding.root.context
        holder.binding.textName.text = entry.displayName

        val meta = StringBuilder()
        meta.append(DateFormat.getDateTimeInstance().format(Date(entry.timestamp)))
        if (entry.success && entry.sizeBytes >= 0) {
            meta.append(" · ").append(FileUtils.formatBytes(entry.sizeBytes))
        }
        if (!entry.success) {
            meta.append(" · ").append(entry.errorMessage ?: "Failed")
        }
        holder.binding.textMeta.text = meta

        if (entry.warnings.isEmpty()) {
            holder.binding.textWarning.visibility = View.GONE
        } else {
            holder.binding.textWarning.visibility = View.VISIBLE
            holder.binding.textWarning.text = entry.warnings.joinToString(" ")
        }

        holder.binding.btnOpen.visibility = if (entry.success) View.VISIBLE else View.GONE
        holder.binding.btnShare.visibility = if (entry.success) View.VISIBLE else View.GONE

        holder.binding.btnOpen.setOnClickListener { onOpen(entry) }
        holder.binding.btnShare.setOnClickListener { onShare(entry) }
        holder.binding.btnDelete.setOnClickListener { onDelete(entry) }
    }

    override fun getItemCount(): Int = entries.size
}
