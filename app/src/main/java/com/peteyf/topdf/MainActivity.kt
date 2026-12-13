package com.peteyf.topdf

import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.peteyf.topdf.convert.ConversionEngine
import com.peteyf.topdf.convert.ConversionOutcome
import com.peteyf.topdf.convert.ConversionSource
import com.peteyf.topdf.convert.LayoutOptions
import com.peteyf.topdf.convert.OrientationMode
import com.peteyf.topdf.convert.PageFormat
import com.peteyf.topdf.data.HistoryEntry
import com.peteyf.topdf.data.HistoryStore
import com.peteyf.topdf.data.Prefs
import com.peteyf.topdf.databinding.ActivityMainBinding
import com.peteyf.topdf.ui.ConversionStatusAdapter
import com.peteyf.topdf.ui.DocumentAdapter
import com.peteyf.topdf.ui.StatusItem
import com.peteyf.topdf.util.FileUtils
import com.peteyf.topdf.util.FileUtils.buildConversionSource
import com.peteyf.topdf.util.FileUtils.createPdfInTree
import com.peteyf.topdf.util.FileUtils.extensionOf
import com.peteyf.topdf.util.FileUtils.openPdf
import com.peteyf.topdf.util.FileUtils.sharePdf
import com.peteyf.topdf.util.FileUtils.suggestedPdfName
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val selected = mutableListOf<ConversionSource>()
    private val statuses = mutableListOf<StatusItem>()
    private lateinit var documentAdapter: DocumentAdapter
    private lateinit var statusAdapter: ConversionStatusAdapter
    private var converting = false
    private var pendingSingleJob: List<ConversionSource>? = null
    private var pendingBatchJobs: List<ConversionSource>? = null

    private val pickDocuments =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNullOrEmpty()) return@registerForActivityResult
            for (uri in uris) {
                selected.add(buildConversionSource(applicationContext, uri))
            }
            refreshDocumentsUi()
        }

    private val createSinglePdf =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
            val sources = pendingSingleJob
            if (uri != null && sources != null) {
                executeConversions(listOf(sources to uri))
            }
            pendingSingleJob = null
        }

    private val pickOutputTree =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
            val sources = pendingBatchJobs
            if (treeUri != null && sources != null) {
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        treeUri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }
                val jobs = mutableListOf<Pair<List<ConversionSource>, Uri>>()
                for (source in sources) {
                    val destination = createPdfInTree(applicationContext, treeUri, suggestedPdfName(source.displayName))
                    if (destination != null) {
                        jobs.add(sourceList(source) to destination)
                    } else {
                        statuses.add(
                            StatusItem(source.displayName, StatusItem.STATE_FAILED, getString(R.string.destination_failed))
                        )
                    }
                }
                refreshStatusUi()
                executeConversions(jobs)
            }
            pendingBatchJobs = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        documentAdapter = DocumentAdapter(selected) { position ->
            if (converting) return@DocumentAdapter
            if (position in selected.indices) {
                selected.removeAt(position)
                documentAdapter.notifyItemRemoved(position)
                refreshDocumentsUi()
            }
        }
        binding.listDocuments.layoutManager = LinearLayoutManager(this)
        binding.listDocuments.adapter = documentAdapter

        statusAdapter = ConversionStatusAdapter(
            statuses,
            onOpen = { position ->
                val item = statuses.getOrNull(position) ?: return@ConversionStatusAdapter
                openStatus(item)
            },
            onShare = { position ->
                val item = statuses.getOrNull(position) ?: return@ConversionStatusAdapter
                shareStatus(item)
            }
        )
        binding.listStatus.layoutManager = LinearLayoutManager(this)
        binding.listStatus.adapter = statusAdapter

        binding.btnSelect.setOnClickListener { pickDocuments.launch(mimeTypes) }
        binding.btnConvert.setOnClickListener { startConversion() }
        refreshDocumentsUi()
        bindOptionControls()
    }

    private fun sourceList(source: ConversionSource): List<ConversionSource> = listOf(source)

    private val mimeTypes = arrayOf(
        "text/*",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/rtf",
        "application/pdf",
        "image/*"
    )

    private fun refreshDocumentsUi() {
        documentAdapter.notifyDataSetChanged()
        val empty = selected.isEmpty()
        binding.textEmpty.visibility = if (empty) View.VISIBLE else View.GONE
        binding.listDocuments.visibility = if (empty) View.GONE else View.VISIBLE
        binding.btnConvert.isEnabled = !empty && !converting
        val allImages = selected.size >= 2 && selected.all { extensionOf(it.displayName) in imageExtensions }
        binding.chkCombine.visibility = if (allImages) View.VISIBLE else View.GONE
        if (!allImages) binding.chkCombine.isChecked = false
    }

    private val imageExtensions =
        setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heif", "heic")

    private fun currentOptions(): LayoutOptions {
        val formats = PageFormat.entries.toTypedArray()
        val orientations = OrientationMode.entries.toTypedArray()
        val marginValues = floatArrayOf(36f, 56f, 72f)
        val fontValues = floatArrayOf(10f, 11f, 12f, 13f, 14f)
        return LayoutOptions(
            pageFormat = formats[binding.spinPageSize.selectedItemPosition.coerceIn(0, formats.size - 1)],
            orientation = orientations[binding.spinOrientation.selectedItemPosition.coerceIn(0, orientations.size - 1)],
            marginPt = marginValues[binding.spinMargin.selectedItemPosition.coerceIn(0, marginValues.size - 1)],
            baseTextSizePt = fontValues[binding.spinFont.selectedItemPosition.coerceIn(0, fontValues.size - 1)],
            pageNumbers = binding.chkPageNumbers.isChecked
        )
    }

    private fun bindOptionControls() {
        binding.spinPageSize.adapter = spinnerAdapter(PageFormat.entries.map { it.label })
        binding.spinOrientation.adapter = spinnerAdapter(OrientationMode.entries.map { it.label })
        binding.spinMargin.adapter = spinnerAdapter(listOf("Narrow", "Normal", "Wide"))
        binding.spinFont.adapter = spinnerAdapter(listOf("10 pt", "11 pt", "12 pt", "13 pt", "14 pt"))

        val saved = Prefs.load(this)
        binding.spinPageSize.setSelection(PageFormat.entries.indexOf(saved.pageFormat).coerceAtLeast(0))
        binding.spinOrientation.setSelection(OrientationMode.entries.indexOf(saved.orientation).coerceAtLeast(0))
        binding.spinMargin.setSelection(
            when {
                saved.marginPt <= 40f -> 0
                saved.marginPt >= 70f -> 2
                else -> 1
            }
        )
        binding.spinFont.setSelection(
            when {
                saved.baseTextSizePt <= 10.5f -> 0
                saved.baseTextSizePt <= 11.5f -> 1
                saved.baseTextSizePt <= 12.5f -> 2
                saved.baseTextSizePt <= 13.5f -> 3
                else -> 4
            }
        )
        binding.chkPageNumbers.isChecked = saved.pageNumbers
    }

    private fun spinnerAdapter(items: List<String>): ArrayAdapter<String> {
        return ArrayAdapter(this, android.R.layout.simple_spinner_item, items).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
    }

    private fun startConversion() {
        if (selected.isEmpty() || converting) {
            if (selected.isEmpty()) Toast.makeText(this, R.string.select_first, Toast.LENGTH_SHORT).show()
            return
        }
        val combineImages = binding.chkCombine.isChecked &&
            selected.size >= 2 &&
            selected.all { extensionOf(it.displayName) in imageExtensions }

        statuses.clear()
        refreshStatusUi()

        if (selected.size == 1 || combineImages) {
            pendingSingleJob = selected.toList()
            val first = selected.first()
            createSinglePdf.launch(suggestedPdfName(first.displayName))
        } else {
            pendingBatchJobs = selected.toList()
            pickOutputTree.launch(null)
        }
    }

    private fun executeConversions(jobs: List<Pair<List<ConversionSource>, Uri>>) {
        if (jobs.isEmpty()) return
        converting = true
        binding.btnConvert.isEnabled = false
        binding.btnSelect.isEnabled = false

        statuses.clear()
        for ((sources, _) in jobs) {
            val label = if (sources.size == 1) {
                sources.first().displayName
            } else {
                "${sources.size} images combined"
            }
            statuses.add(StatusItem(label, StatusItem.STATE_WAITING))
        }
        refreshStatusUi()

        val options = currentOptions()
        val appContext = applicationContext

        lifecycleScope.launch {
            for ((index, job) in jobs.withIndex()) {
                val status = statuses[index]
                status.state = StatusItem.STATE_RUNNING
                statusAdapter.notifyItemChangedAndKeep(index)
                binding.textProgress.text = getString(R.string.converting_progress, index + 1, jobs.size)
                binding.textProgress.visibility = View.VISIBLE

                val (sources, destination) = job
                val outcome = ConversionEngine.convert(appContext, sources, options, destination)
                when (outcome) {
                    is ConversionOutcome.Success -> {
                        status.state = StatusItem.STATE_SUCCESS
                        status.detail = FileUtils.formatBytes(outcome.sizeBytes)
                        status.warnings.addAll(outcome.warnings)
                        status.outputUri = outcome.outputUri
                    }
                    is ConversionOutcome.Failure -> {
                        status.state = StatusItem.STATE_FAILED
                        status.detail = listOfNotNull(outcome.message, outcome.hint).joinToString(" ")
                    }
                }
                statusAdapter.notifyItemChangedAndKeep(index)

                HistoryStore.add(
                    appContext,
                    HistoryEntry(
                        id = UUID.randomUUID().toString(),
                        displayName = status.label,
                        format = if (sources.size == 1) extensionOf(sources.first().displayName) else "images",
                        timestamp = System.currentTimeMillis(),
                        success = outcome is ConversionOutcome.Success,
                        sizeBytes = (outcome as? ConversionOutcome.Success)?.sizeBytes ?: -1L,
                        outputUri = (outcome as? ConversionOutcome.Success)?.outputUri?.toString() ?: "",
                        warnings = outcome.warningsOrEmpty(),
                        errorMessage = (outcome as? ConversionOutcome.Failure)?.message
                    )
                )
            }

            binding.progress.visibility = View.GONE
            binding.textProgress.visibility = View.GONE
            converting = false
            binding.btnConvert.isEnabled = selected.isNotEmpty()
            binding.btnSelect.isEnabled = true
        }
        binding.progress.visibility = View.VISIBLE
        binding.textProgress.text = getString(R.string.converting_progress, 1, jobs.size)
        binding.textProgress.visibility = View.VISIBLE
    }

    private fun ConversionOutcome.warningsOrEmpty(): List<String> =
        (this as? ConversionOutcome.Success)?.warnings ?: emptyList()

    private fun refreshStatusUi() {
        statusAdapter.notifyDataSetChanged()
        binding.listStatus.visibility = if (statuses.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun openStatus(item: StatusItem) {
        val uri = item.outputUri ?: return
        if (!openPdf(this, uri)) {
            Toast.makeText(this, R.string.no_pdf_viewer, Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareStatus(item: StatusItem) {
        val uri = item.outputUri ?: return
        sharePdf(this, uri, item.label)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_history -> {
                startActivity(android.content.Intent(this, HistoryActivity::class.java))
                true
            }
            R.id.action_settings -> {
                startActivity(android.content.Intent(this, SettingsActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
