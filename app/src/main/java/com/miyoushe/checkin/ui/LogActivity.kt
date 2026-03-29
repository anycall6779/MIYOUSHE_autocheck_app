package com.miyoushe.checkin.ui

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.miyoushe.checkin.R
import com.miyoushe.checkin.adapter.LogAdapter
import com.miyoushe.checkin.data.PrefsManager

class LogActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_log)

        prefs = PrefsManager(this)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }

        findViewById<Button>(R.id.btnClearLogs).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("로그 삭제")
                .setMessage("모든 출석 기록을 삭제하시겠습니까?")
                .setPositiveButton("삭제") { _, _ ->
                    prefs.clearLogs()
                    loadLogs()
                }
                .setNegativeButton("취소", null)
                .show()
        }

        loadLogs()
    }

    private fun loadLogs() {
        val logs = prefs.getLogs()
        val recycler = findViewById<RecyclerView>(R.id.recyclerLogs)
        val emptyView = findViewById<TextView>(R.id.tvEmptyLogs)

        if (logs.isEmpty()) {
            recycler.visibility = View.GONE
            emptyView.visibility = View.VISIBLE
        } else {
            recycler.visibility = View.VISIBLE
            emptyView.visibility = View.GONE
            recycler.layoutManager = LinearLayoutManager(this)
            recycler.adapter = LogAdapter(logs)
        }
    }
}
