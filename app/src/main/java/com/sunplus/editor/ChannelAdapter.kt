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

    // RecyclerView uses its own viewport recycling; keep the complete filtered
    // dataset available instead of appending pages inside a NestedScrollView.
    private val pageSize: Int = Int.MAX_VALUE
    private var displayedCount: Int = items.size

    // Channel names are shaped for RTL display. Cache the rendered value so
    // rebinding rows while scrolling or changing filters does not reshape text.
    private val displayNameCache = LinkedHashMap<String, String>(256, 0.75f, true)

    private fun displayName(raw: String): String {
        displayNameCache[raw]?.let { return it }
        val rendered = SunplusCodec.formatForUi(raw)
        displayNameCache[raw] = rendered
        if (displayNameCache.size > 1200) {
            val oldest = displayNameCache.entries.iterator()
            if (oldest.hasNext()) { oldest.next(); oldest.remove() }
        }
        return rendered
    }

    fun resetDisplayedWindow() {
        val oldCount = displayedCount
        displayedCount = items.size
        notifyDataSetChanged()
    }

    fun appendDisplayedWindow(step: Int = pageSize): Boolean {
        if (displayedCount >= items.size) return false
        val start = displayedCount
        displayedCount = (displayedCount + step.coerceAtLeast(1)).coerceAtMost(items.size)
        notifyItemRangeInserted(start, displayedCount - start)
        return displayedCount < items.size
    }

    fun hasMoreRows(): Boolean = displayedCount < items.size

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
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChannelVH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false)
        return ChannelVH(v)
    }

    override fun onBindViewHolder(holder: ChannelVH, position: Int) {
        val item = items[position]
        holder.tvSatelliteIndex.text = "قمر ${satelliteOrder[item.id] ?: "—"}"
        holder.tvGlobalIndex.text = "ملف ${globalOrder[item.id] ?: "—"}"
        holder.checkSelect.setOnCheckedChangeListener(null)
        holder.checkSelect.isChecked = selectedIds.contains(item.id)
        holder.checkSelect.setOnCheckedChangeListener { _, checked ->
            if (checked) selectedIds.add(item.id) else selectedIds.remove(item.id)
            onSelectionChanged()
        }
        holder.tvName.text = displayName(item.name)
        holder.tvName.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        holder.tvName.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        holder.tvOffset.text = "${item.satellite} • ${item.channelType} • 0x${item.offset.toString(16).uppercase()} • ${item.slotSize}B • ${item.encodingType}"

        holder.itemView.animate().cancel()
        holder.itemView.alpha = 1f
        holder.itemView.translationY = 0f

        val triggerEdit = {
            val pos = holder.adapterPosition
            if (pos != RecyclerView.NO_POSITION) onEditClick(item, pos)
        }
        holder.btnEdit.setOnClickListener { triggerEdit() }
        holder.itemView.setOnClickListener {
            if (item.editable) holder.checkSelect.isChecked = !holder.checkSelect.isChecked
        }
        holder.btnMoveUp.setOnClickListener {
            val pos = holder.adapterPosition
            if (pos != RecyclerView.NO_POSITION) onMoveUp(pos)
        }
        holder.btnMoveDown.setOnClickListener {
            val pos = holder.adapterPosition
            if (pos != RecyclerView.NO_POSITION) onMoveDown(pos)
        }
        holder.btnMoveTo.setOnClickListener { onMoveToNumber(item) }
        holder.btnEdit.isEnabled = item.editable
        holder.btnMoveTo.isEnabled = true
    }

    fun resetAnimations() {
    }

    override fun getItemCount(): Int = displayedCount
}
