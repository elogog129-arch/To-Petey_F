package com.peteyf.topdf

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.peteyf.topdf.data.HistoryEntry
import com.peteyf.topdf.data.HistoryStore
import com.peteyf.topdf.databinding.ActivityHistoryBinding
import com.peteyf.topdf.ui.HistoryAdapter
import com.peteyf.topdf.util.FileUtils

class HistoryActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHistoryBinding
    private lateinit var adapter: HistoryAdapter
    private val entries = mutableListOf<HistoryEntry>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        adapter = HistoryAdapter(
            entries,
            onOpen = { entry -> openEntry(entry) },
            onShare = { entry -> FileUtils.sharePdf(this, Uri.parse(entry.outputUri), entry.displayName) },
            onDelete = { entry ->
                HistoryStore.remove(this, entry.id)
                reload()
            }
        )
        binding.listHistory.layoutManager = LinearLayoutManager(this)
        binding.listHistory.adapter = adapter
        reload()
    }

    private fun openEntry(entry: HistoryEntry) {
        if (!FileUtils.openPdf(this, Uri.parse(entry.outputUri))) {
            Toast.makeText(this, R.string.no_pdf_viewer, Toast.LENGTH_SHORT).show()
        }
    }

    private fun reload() {
        entries.clear()
        entries.addAll(HistoryStore.load(this))
        adapter.notifyDataSetChanged()
        binding.textEmpty.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        binding.listHistory.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_history, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_clear -> {
                HistoryStore.clear(this)
                reload()
                Toast.makeText(this, R.string.history_cleared, Toast.LENGTH_SHORT).show()
                true
            }
            android.R.id.home -> {
                finish()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
