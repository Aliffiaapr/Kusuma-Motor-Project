package com.kusumamotors.admin.adapter

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.kusumamotors.admin.R
import com.kusumamotors.admin.databinding.ItemCalendarDayBinding
import java.util.Date

data class CalendarDay(
    val date: Date,
    val namaHari: String,       // Contoh: "Rab"
    val angkaTanggal: String,   // Contoh: "19"
    val fullDateStr: String,    // Contoh: "2026-08-19"
    var isSelected: Boolean = false
)

class CalendarStripAdapter(
    private var listDays: List<CalendarDay> = emptyList(),
    private val onDateClick: (CalendarDay) -> Unit
) : RecyclerView.Adapter<CalendarStripAdapter.CalendarViewHolder>() {

    inner class CalendarViewHolder(val binding: ItemCalendarDayBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CalendarViewHolder {
        val binding = ItemCalendarDayBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return CalendarViewHolder(binding)
    }

    override fun onBindViewHolder(holder: CalendarViewHolder, position: Int) {
        val item = listDays[position]
        with(holder.binding) {
            tvNamaHari.text = item.namaHari
            tvAngkaTanggal.text = item.angkaTanggal

            if (item.isSelected) {
                containerDay.setBackgroundResource(R.drawable.bg_day_selected)
                tvNamaHari.setTextColor(Color.WHITE)
                tvAngkaTanggal.setTextColor(Color.WHITE)
            } else {
                containerDay.setBackgroundResource(R.drawable.bg_day_unselected)
                tvNamaHari.setTextColor(Color.parseColor("#666666"))
                tvAngkaTanggal.setTextColor(Color.parseColor("#333333"))
            }

            containerDay.setOnClickListener {
                onDateClick(item)
            }
        }
    }

    override fun getItemCount(): Int = listDays.size

    fun submitList(newList: List<CalendarDay>) {
        listDays = newList
        notifyDataSetChanged()
    }
}