package com.peteyf.topdf.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.peteyf.topdf.convert.ConversionSource
import com.peteyf.topdf.databinding.ItemDocumentBinding
import com.peteyf.topdf.util.FileUtils

class DocumentAdapter(
    private val items: MutableList<ConversionSource>,
    private val onRemove: (Int) -> Unit
) : RecyclerView.Adapter<DocumentAdapter.Holder>() {

    class Holder(val binding: ItemDocumentBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemDocumentBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.binding.textName.text = item.displayName
        val meta = buildString {
            append(FileUtils.extensionOf(item.displayName).uppercase().ifEmpty { "?" })
            append(" · ")
            append(if (item.sizeBytes >= 0) FileUtils.formatBytes(item.sizeBytes) else "unknown size")
        }
        holder.binding.textMeta.text = meta
        holder.binding.btnRemove.setOnClickListener { onRemove(holder.bindingAdapterPosition) }
    }

    override fun getItemCount(): Int = items.size
}
