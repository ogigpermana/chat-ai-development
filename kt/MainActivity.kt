package com.igoy86.ollamachat.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.igoy86.ollamachat.OllamaChatApplication
import com.igoy86.ollamachat.R
import com.igoy86.ollamachat.ui.adapter.ChatAdapter
import com.igoy86.ollamachat.ui.adapter.ChatHistoryAdapter
import com.igoy86.ollamachat.ui.viewmodel.ChatUiState
import com.igoy86.ollamachat.ui.viewmodel.ChatViewModel
import com.igoy86.ollamachat.ui.viewmodel.ChatViewModelFactory
import com.igoy86.ollamachat.utils.DebugLogger
import java.io.ByteArrayOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var viewModel: ChatViewModel
    private lateinit var adapter: ChatAdapter
    private lateinit var historyAdapter: ChatHistoryAdapter

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var recyclerView: RecyclerView
    private lateinit var rvChatHistory: RecyclerView
    private lateinit var etInput: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var btnAttach: ImageButton
    private lateinit var tvEmpty: TextView
    private lateinit var attachPreviewScroll: HorizontalScrollView
    private lateinit var attachPreviewContainer: LinearLayout

    // Attached image (compressed)
    private var attachedImageBytes: ByteArray? = null

    // Permission launcher
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) openImagePicker()
        else Toast.makeText(this, "Izin storage diperlukan", Toast.LENGTH_SHORT).show()
    }

    // Image picker launcher
    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri -> handleImageSelected(uri) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DebugLogger.log("MainActivity", "onCreate started")

        try {
            setContentView(R.layout.activity_main)
            window.statusBarColor = getColor(R.color.colorPrimary)

            setupViews()
            setupToolbar()
            setupDrawer()
            setupRecyclerView()
            setupViewModel()
            setupInputArea()

            DebugLogger.log("MainActivity", "Setup complete")
        } catch (e: Exception) {
            DebugLogger.log("MainActivity", "CRASH: ${e.message}\n${e.stackTraceToString()}")
        }
    }

    private fun setupViews() {
        drawerLayout = findViewById(R.id.drawerLayout)
        recyclerView = findViewById(R.id.recyclerView)
        etInput = findViewById(R.id.etInput)
        btnSend = findViewById(R.id.btnSend)
        btnAttach = findViewById(R.id.btnAttach)
        tvEmpty = findViewById(R.id.tvEmpty)
        attachPreviewScroll = findViewById(R.id.attachPreviewScroll)
        attachPreviewContainer = findViewById(R.id.attachPreviewContainer)
        rvChatHistory = findViewById(R.id.rvChatHistory)
    }

    private fun setupToolbar() {
        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        // Hamburger button
        toolbar.setNavigationIcon(R.drawable.ic_menu)
        toolbar.setNavigationOnClickListener {
            drawerLayout.openDrawer(GravityCompat.START)
        }

        // Fix status bar overlap
        ViewCompat.setOnApplyWindowInsetsListener(toolbar) { view, insets ->
            val statusBar = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            view.updatePadding(top = statusBar.top)
            insets
        }
    }

    private fun setupDrawer() {
        // New chat button di drawer header
        findViewById<View>(R.id.btnNewChat).setOnClickListener {
            viewModel.startNewChat()
            drawerLayout.closeDrawer(GravityCompat.START)
        }

        // Clear all history
        findViewById<View>(R.id.tvClearAll).setOnClickListener {
            viewModel.clearHistory()
            drawerLayout.closeDrawer(GravityCompat.START)
        }

        // Chat history RecyclerView
        historyAdapter = ChatHistoryAdapter(
            onItemClick = { session ->
                viewModel.loadSession(session.id)
                drawerLayout.closeDrawer(GravityCompat.START)
            },
            onItemLongClick = { session ->
                showSessionBottomSheet(session.id, session.title)
            }
        )

        rvChatHistory.apply {
            adapter = historyAdapter
            layoutManager = LinearLayoutManager(this@MainActivity)
        }
    }

    private fun setupRecyclerView() {
        adapter = ChatAdapter(
            context = this,
            onCopy = { content -> copyToClipboard(content) },
            onShare = { content -> shareText(content) }
        )
        recyclerView.apply {
            adapter = this@MainActivity.adapter
            layoutManager = LinearLayoutManager(this@MainActivity).apply {
                stackFromEnd = true
            }
        }
    }

    private fun setupViewModel() {
        val repository = (application as OllamaChatApplication).chatRepository
        val factory = ChatViewModelFactory(repository)
        viewModel = ViewModelProvider(this, factory)[ChatViewModel::class.java]

        viewModel.messages.observe(this) { messages ->
            adapter.submitList(messages) {
                if (messages.isNotEmpty()) {
                    recyclerView.scrollToPosition(adapter.itemCount - 1)
                }
            }
            tvEmpty.visibility = if (messages.isEmpty()) View.VISIBLE else View.GONE
        }

        viewModel.chatSessions.observe(this) { sessions ->
            historyAdapter.submitList(sessions)
        }

        viewModel.uiState.observe(this) { state ->
            when (state) {
                is ChatUiState.Loading -> {
                    btnSend.setImageResource(R.drawable.ic_stop)
                    btnSend.isEnabled = true
                }
                is ChatUiState.Idle -> {
                    btnSend.setImageResource(R.drawable.ic_send)
                    btnSend.isEnabled = true
                }
                is ChatUiState.Error -> {
                    btnSend.setImageResource(R.drawable.ic_send)
                    btnSend.isEnabled = true
                    Toast.makeText(this, "Error: ${state.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun setupInputArea() {
        btnSend.setOnClickListener {
            if (viewModel.uiState.value is ChatUiState.Loading) {
                viewModel.stopStreaming()
            } else {
                val input = etInput.text.toString()
                if (input.isNotBlank() || attachedImageBytes != null) {
                    viewModel.sendMessage(input, attachedImageBytes)
                    etInput.setText("")
                    clearAttachment()
                }
            }
        }

        btnAttach.setOnClickListener {
            requestImagePicker()
        }
    }

    // ========================
    // Image Attach
    // ========================

    private fun requestImagePicker() {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> openImagePicker()
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED -> openImagePicker()
            else -> permissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private fun openImagePicker() {
        val intent = Intent(Intent.ACTION_PICK).apply {
            type = "image/*"
        }
        imagePickerLauncher.launch(intent)
    }

    private fun handleImageSelected(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri) ?: return
            val original = BitmapFactory.decodeStream(inputStream)
            inputStream.close()

            // Compress & resize — max 512x512, quality 80
            val compressed = compressBitmap(original, maxSize = 512, quality = 80)
            attachedImageBytes = compressed

            // Show thumbnail preview
            showAttachPreview(original)

        } catch (e: Exception) {
            DebugLogger.log("MainActivity", "Image error: ${e.message}")
            Toast.makeText(this, "Gagal memuat gambar", Toast.LENGTH_SHORT).show()
        }
    }

    private fun compressBitmap(bitmap: Bitmap, maxSize: Int, quality: Int): ByteArray {
        // Scale down
        val ratio = minOf(
            maxSize.toFloat() / bitmap.width,
            maxSize.toFloat() / bitmap.height,
            1f // jangan upscale
        )
        val scaled = if (ratio < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt(),
                (bitmap.height * ratio).toInt(),
                true
            )
        } else bitmap

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    private fun showAttachPreview(bitmap: Bitmap) {
        attachPreviewContainer.removeAllViews()

        val imageView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(80.dp, 80.dp).apply {
                marginEnd = 8.dp
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageBitmap(bitmap)
            // Rounded corners via background
            background = ContextCompat.getDrawable(
                this@MainActivity, R.drawable.bg_attach_preview
            )
            clipToOutline = true
        }

        // Remove button (X)
        val removeBtn = ImageButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(24.dp, 24.dp)
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            background = null
            setOnClickListener { clearAttachment() }
        }

        val wrapper = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 8.dp }
            addView(imageView)
            addView(removeBtn, FrameLayout.LayoutParams(24.dp, 24.dp).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.END
            })
        }

        attachPreviewContainer.addView(wrapper)
        attachPreviewScroll.visibility = View.VISIBLE
    }

    private fun clearAttachment() {
        attachedImageBytes = null
        attachPreviewContainer.removeAllViews()
        attachPreviewScroll.visibility = View.GONE
    }

    // ========================
    // Chat Session Bottom Sheet
    // ========================

    private fun showSessionBottomSheet(sessionId: Long, title: String) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.bottom_sheet_session, null)

        view.findViewById<TextView>(R.id.tvSessionTitle).text = title

        view.findViewById<View>(R.id.btnRename).setOnClickListener {
            dialog.dismiss()
            showRenameDialog(sessionId, title)
        }

        view.findViewById<View>(R.id.btnDelete).setOnClickListener {
            viewModel.deleteSession(sessionId)
            dialog.dismiss()
        }

        dialog.setContentView(view)
        dialog.show()
    }

    private fun showRenameDialog(sessionId: Long, currentTitle: String) {
        val editText = EditText(this).apply {
            setText(currentTitle)
            setPadding(48, 24, 48, 24)
        }

        android.app.AlertDialog.Builder(this)
            .setTitle("Ganti Nama")
            .setView(editText)
            .setPositiveButton("Simpan") { _, _ ->
                val newTitle = editText.text.toString().trim()
                if (newTitle.isNotEmpty()) {
                    viewModel.renameSession(sessionId, newTitle)
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ========================
    // Clipboard & Share
    // ========================

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("AI Response", text))
        Toast.makeText(this, "Disalin!", Toast.LENGTH_SHORT).show()
    }

    private fun shareText(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, "Bagikan via"))
    }

    // ========================
    // Back press — tutup drawer dulu
    // ========================

    override fun onBackPressed() {
        if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START)
        } else {
            super.onBackPressed()
        }
    }

    // Extension dp
    private val Int.dp: Int get() = (this * resources.displayMetrics.density).toInt()
}
