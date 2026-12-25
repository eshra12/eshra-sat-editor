package com.sunplus.editor

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class ChannelAdapter(
    private val items: MutableList<ChannelItem>,
    private val globalOrder: MutableMap<Int, Int>,
    private val satelliteOrder: MutableMap<Int, Int>,
    private val onEditClick: (ChannelItem, Int) -> Unit,
    private val onMoveUp: (Int) -> Unit,
    private val onMoveDown: (Int) -> Unit,
    private val onMoveToNumber: (ChannelItem) -> Unit,
    private val selectedIds: MutableSet<Int>,
    private val onSelectionChanged: () -> Unit
) : RecyclerView.Adapter<ChannelAdapter.ChannelVH>() {

    private var displayedCount: Int = 0
    private val pageSize: Int = 60

    init {
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long = items[position].id.toLong()

    fun resetDisplayedWindow() {
        displayedCount = minOf(items.size, pageSize)
        notifyDataSetChanged()
    }

    fun appendDisplayedWindow(step: Int = 250): Boolean {
        if (displayedCount >= items.size) return false
        val oldCount = displayedCount
        displayedCount = (displayedCount + step.coerceAtLeast(1)).coerceAtMost(items.size)
        notifyItemRangeInserted(oldCount, displayedCount - oldCount)
        return displayedCount < items.size
    }

    fun hasMoreRows(): Boolean = displayedCount < items.size

    fun showAllRemaining() {
        if (displayedCount >= items.size) return
        val oldCount = displayedCount
        displayedCount = items.size
        notifyItemRangeInserted(oldCount, displayedCount - oldCount)
    }

    class ChannelVH(view: View) : RecyclerView.ViewHolder(view) {
        val tvSatelliteIndex: TextView = view.findViewById(R.id.tvSatelliteIndex)
        val tvGlobalIndex: TextView = view.findViewById(R.id.tvGlobalIndex)
        val checkSelect: CheckBox = view.findViewById(R.id.checkSelectChannel)
        val tvName: TextView = view.findViewById(R.id.tvName)
        val tvOffset: TextView = view.findViewById(R.id.tvOffset)
        val btnEdit: Button = view.findViewById(R.id.btnEdit)
        val btnMoveUp: Button = view.findViewById(R.id.btnMoveUp)
        val btnMoveDown: Button = view.findViewById(R.id.btnMoveDown)
        val btnMoveTo: Button = view.findViewById(R.id.btnMoveTo)
        var boundItem: ChannelItem? = null
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChannelVH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false)
        return ChannelVH(v).apply {
            checkSelect.setOnCheckedChangeListener { _, checked ->
                val ch = boundItem ?: return@setOnCheckedChangeListener
                if (checked) selectedIds.add(ch.id) else selectedIds.remove(ch.id)
                onSelectionChanged()
            }
            btnEdit.setOnClickListener {
                val ch = boundItem ?: return@setOnClickListener
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION && ch.editable) onEditClick(ch, pos)
            }
            itemView.setOnClickListener {
                val ch = boundItem ?: return@setOnClickListener
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION && ch.editable) onEditClick(ch, pos)
            }
            btnMoveUp.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onMoveUp(pos)
            }
            btnMoveDown.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onMoveDown(pos)
            }
            btnMoveTo.setOnClickListener {
                val ch = boundItem ?: return@setOnClickListener
                onMoveToNumber(ch)
            }
        }
    }

    override fun onBindViewHolder(holder: ChannelVH, position: Int) {
        val item = items[position]
        holder.boundItem = item
        holder.tvSatelliteIndex.text = "قمر ${satelliteOrder[item.id] ?: "—"}"
        holder.tvGlobalIndex.text = "ملف ${globalOrder[item.id] ?: "—"}"

        holder.checkSelect.setOnCheckedChangeListener(null)
        holder.checkSelect.isChecked = selectedIds.contains(item.id)
        holder.checkSelect.setOnCheckedChangeListener { _, checked ->
            val ch = holder.boundItem ?: return@setOnCheckedChangeListener
            if (checked) selectedIds.add(ch.id) else selectedIds.remove(ch.id)
            onSelectionChanged()
        }

        holder.tvName.text = item.name
        holder.tvName.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        holder.tvName.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        holder.tvOffset.text = "${item.satellite} • ${item.channelType} • 0x${item.offset.toString(16).uppercase()} • ${item.slotSize}B • ${item.encodingType}"

        holder.itemView.animate().cancel()
        holder.itemView.alpha = 1f
        holder.itemView.translationY = 0f

        holder.btnEdit.isEnabled = item.editable
        holder.btnMoveTo.isEnabled = true
    }

    fun resetAnimations() {}

    override fun getItemCount(): Int = displayedCount
}
