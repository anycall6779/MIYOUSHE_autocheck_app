package com.miyoushe.checkin.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.miyoushe.checkin.R

/**
 * 로그 목록 RecyclerView 어댑터
 */
class LogAdapter(
    private val logs: List<String>
) : RecyclerView.Adapter<LogAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvLogEntry: TextView = view.findViewById(R.id.tvLogEntry)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_log_entry, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.tvLogEntry.text = logs[position]
    }

    override fun getItemCount() = logs.size
}
