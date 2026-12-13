package com.peteyf.topdf.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.peteyf.topdf.R
import com.peteyf.topdf.databinding.ItemStatusBinding
import com.peteyf.topdf.util.FileUtils

class StatusItem(
    val label: String,
    var state: Int = STATE_WAITING,
    var detail: String? = null,
    val warnings: MutableList<String> = mutableListOf(),
    var outputUri: android.net.Uri? = null
) {
    companion object {
        const val STATE_WAITING = 0
        const val STATE_RUNNING = 1
        const val STATE_SUCCESS = 2
        const val STATE_FAILED = 3
    }
}

class ConversionStatusAdapter(
    private val items: MutableList<StatusItem>,
    private val onOpen: (Int) -> Unit,
    private val onShare: (Int) -> Unit
) : RecyclerView.Adapter<ConversionStatusAdapter.Holder>() {

    class Holder(val binding: ItemStatusBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemStatusBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val context = holder.binding.root.context
        holder.binding.textLabel.text = item.label
        holder.binding.textDetail.text = item.detail
        holder.binding.textDetail.visibility = if (item.detail.isNullOrEmpty()) View.GONE else View.VISIBLE

        val stateText: String
        val stateColor: Int
        when (item.state) {
            StatusItem.STATE_RUNNING -> {
                stateText = context.getString(R.string.status_running)
                stateColor = ContextCompat.getColor(context, R.color.brand_primary)
            }
            StatusItem.STATE_SUCCESS -> {
                stateText = context.getString(R.string.status_success)
                stateColor = ContextCompat.getColor(context, R.color.success_green)
            }
            StatusItem.STATE_FAILED -> {
                stateText = context.getString(R.string.status_failed)
                stateColor = ContextCompat.getColor(context, R.color.error_red)
            }
            else -> {
                stateText = context.getString(R.string.status_waiting)
                stateColor = ContextCompat.getColor(context, R.color.warning_amber)
            }
        }
        holder.binding.textState.text = stateText
        holder.binding.textState.setTextColor(stateColor)

        if (item.warnings.isEmpty()) {
            holder.binding.textWarnings.visibility = View.GONE
        } else {
            holder.binding.textWarnings.visibility = View.VISIBLE
            holder.binding.textWarnings.text = context.getString(R.string.warning_prefix) + " " +
                item.warnings.joinToString(" ")
        }

        val showActions = item.state == StatusItem.STATE_SUCCESS
        holder.binding.btnOpen.visibility = if (showActions) View.VISIBLE else View.GONE
        holder.binding.btnShare.visibility = if (showActions) View.VISIBLE else View.GONE
        holder.binding.btnOpen.setOnClickListener { onOpen(holder.bindingAdapterPosition) }
        holder.binding.btnShare.setOnClickListener { onShare(holder.bindingAdapterPosition) }
    }

    override fun getItemCount(): Int = items.size

    fun notifyItemChangedAndKeep(position: Int) {
        if (position in items.indices) notifyItemChanged(position)
    }
}
