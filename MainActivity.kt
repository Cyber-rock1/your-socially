package com.dibabiswas.yoursocially

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var adapter: PostAdapter
    private lateinit var topAppBar: View
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var layoutFullApp: View
    private lateinit var webViewFullApp: WebView
    private lateinit var webProgress: ProgressBar
    private lateinit var tvUpdateStatus: TextView
    private lateinit var tvProfileEmail: TextView
    private lateinit var btnSignOut: MaterialButton

    private var selectedPhotoUri: Uri? = null
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private var fullAppLoaded = false
    private var postsLoaded = false

    companion object {
        private const val LOCAL_APP_VERSION = "v32.4"
        private const val VERSION_JSON_URL = "https://cyber-rock1.github.io/your-socially/version.json"
    }

    private val pickMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            findViewById<ImageView>(R.id.ivSelectedPhoto).apply {
                setImageURI(uri)
                visibility = View.VISIBLE
            }
        }
    }

    private val webFileChooserLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val callback = fileUploadCallback
        fileUploadCallback = null
        if (callback == null) return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val data = result.data!!
            val uris = mutableListOf<Uri>()
            val clipData = data.clipData
            if (clipData != null) {
                for (i in 0 until clipData.itemCount) {
                    clipData.getItemAt(i).uri?.let { uris.add(it) }
                }
            } else {
                data.data?.let { uris.add(it) }
            }
            callback.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
        } else {
            callback.onReceiveValue(null)
        }
    }

    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Toast.makeText(
            this,
            if (granted) "Notifications enabled!" else "Notification permission denied.",
            Toast.LENGTH_SHORT
        ).show()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        topAppBar = findViewById(R.id.topAppBar)
        tvProfileEmail = findViewById(R.id.tvProfileEmail)
        tvUpdateStatus = findViewById(R.id.tvUpdateStatus)
        btnSignOut = findViewById(R.id.btnSignOut)

        swipeRefresh = findViewById(R.id.swipeRefresh)
        val layoutCreate = findViewById<View>(R.id.layoutCreate)
        layoutFullApp = findViewById(R.id.layoutFullApp)
        val layoutProfile = findViewById<View>(R.id.layoutProfile)
        webViewFullApp = findViewById(R.id.webViewFullApp)
        webProgress = findViewById(R.id.webProgress)
        val rvPosts = findViewById<RecyclerView>(R.id.rvPosts)
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNav)
        val tvHeaderTitle = findViewById<TextView>(R.id.tvHeaderTitle)

        refreshAuthUi()
        setupFullAppWebView()

        adapter = PostAdapter(
            mutableListOf(),
            onLike = { post ->
                if (post.id.isNotEmpty()) {
                    db.collection("native_posts").document(post.id)
                        .update("likes", FieldValue.increment(1))
                        .addOnSuccessListener { loadPosts() }
                }
            },
            onShare = { post ->
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${post.author}: ${post.text}\n\nYour Socially (DIBA App)")
                }
                startActivity(Intent.createChooser(share, "Share Post"))
            }
        )

        rvPosts.layoutManager = LinearLayoutManager(this)
        rvPosts.adapter = adapter
        swipeRefresh.setOnRefreshListener { loadPosts() }

        bottomNav.setOnItemSelectedListener { item ->
            val isFull = item.itemId == R.id.nav_full_app
            topAppBar.visibility = if (isFull) View.GONE else View.VISIBLE
            layoutFullApp.visibility = if (isFull) View.VISIBLE else View.GONE
            swipeRefresh.visibility = if (item.itemId == R.id.nav_feed) View.VISIBLE else View.GONE
            layoutCreate.visibility = if (item.itemId == R.id.nav_create) View.VISIBLE else View.GONE
            layoutProfile.visibility = if (item.itemId == R.id.nav_profile) View.VISIBLE else View.GONE

            tvHeaderTitle.text = when (item.itemId) {
                R.id.nav_create -> "Create Post"
                R.id.nav_profile -> "Profile"
                R.id.nav_feed -> "Native Feed"
                else -> "Your Socially"
            }

            if (isFull && !fullAppLoaded) {
                fullAppLoaded = true
                webViewFullApp.loadUrl(getString(R.string.web_app_url))
            }
            if (item.itemId == R.id.nav_feed && !postsLoaded) {
                postsLoaded = true
                loadPosts()
            }
            true
        }

        // Launch directly into Full Your Socially V32.4 (A to Z Same to Same)
        bottomNav.selectedItemId = R.id.nav_full_app

        findViewById<MaterialButton>(R.id.btnOpenFullApp).setOnClickListener {
            fullAppLoaded = true
            webViewFullApp.loadUrl(getString(R.string.web_app_url))
            bottomNav.selectedItemId = R.id.nav_full_app
        }

        findViewById<MaterialButton>(R.id.btnShareApp).setOnClickListener {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Check out Your Socially (DIBA App): ${getString(R.string.web_app_url)}")
            }
            startActivity(Intent.createChooser(share, "Share Your Socially"))
        }

        findViewById<MaterialButton>(R.id.btnPickPhoto).setOnClickListener {
            pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }

        findViewById<MaterialButton>(R.id.btnPublishPost).setOnClickListener {
            val user = auth.currentUser
            if (user == null) {
                Toast.makeText(this, "Please sign in first for Native Feed posting.", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this, AuthActivity::class.java))
                return@setOnClickListener
            }
            val etText = findViewById<TextInputEditText>(R.id.etPostText)
            val body = etText.text?.toString()?.trim().orEmpty()
            if (body.isEmpty()) {
                Toast.makeText(this, "Write something first!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val data = hashMapOf(
                "author" to (user.email?.substringBefore("@") ?: "DIBA User"),
                "uid" to user.uid,
                "text" to body,
                "likes" to 0L,
                "createdAt" to System.currentTimeMillis()
            )
            db.collection("native_posts").add(data)
                .addOnSuccessListener {
                    etText.setText("")
                    selectedPhotoUri = null
                    findViewById<ImageView>(R.id.ivSelectedPhoto).visibility = View.GONE
                    Toast.makeText(this, "Post published!", Toast.LENGTH_SHORT).show()
                    bottomNav.selectedItemId = R.id.nav_feed
                    loadPosts()
                }
                .addOnFailureListener { e ->
                    Toast.makeText(this, e.localizedMessage ?: "Failed to publish.", Toast.LENGTH_SHORT).show()
                }
        }

        findViewById<MaterialButton>(R.id.btnEnableNotifications).setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    Toast.makeText(this, "Notifications are already enabled!", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Notifications enabled on this Android version!", Toast.LENGTH_SHORT).show()
            }
        }

        btnSignOut.setOnClickListener {
            if (auth.currentUser != null) {
                auth.signOut()
                refreshAuthUi()
                Toast.makeText(this, "Signed out of native session.", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(Intent(this, AuthActivity::class.java))
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (layoutFullApp.visibility == View.VISIBLE && webViewFullApp.canGoBack()) {
                    webViewFullApp.goBack()
                } else if (layoutFullApp.visibility != View.VISIBLE) {
                    bottomNav.selectedItemId = R.id.nav_full_app
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        checkWebVersion()
    }

    override fun onResume() {
        super.onResume()
        refreshAuthUi()
    }

    private fun refreshAuthUi() {
        val user = auth.currentUser
        if (user != null) {
            tvProfileEmail.text = user.email ?: "Your Socially Member"
            btnSignOut.text = "Sign Out (Native)"
        } else {
            tvProfileEmail.text = "Your Socially V32.4"
            btnSignOut.text = "Native Sign In"
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupFullAppWebView() {
        val settings = webViewFullApp.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.allowFileAccess = false
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.setSupportZoom(false)
        settings.setSupportMultipleWindows(false)
        settings.mediaPlaybackRequiresUserGesture = false

        webViewFullApp.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url ?: return false
                val scheme = url.scheme.orEmpty().lowercase()
                val host = url.host.orEmpty().lowercase()

                if (scheme == "mailto" || scheme == "tel" || scheme == "sms" || scheme == "whatsapp") {
                    return try {
                        startActivity(Intent(Intent.ACTION_VIEW, url))
                        true
                    } catch (_: Exception) {
                        true
                    }
                }

                return if (host.contains("cyber-rock1.github.io") ||
                    host.contains("your-socially.firebaseapp.com") ||
                    host.contains("accounts.google.com") ||
                    host.contains("firebaseapp.com") ||
                    host.contains("googleapis.com")
                ) {
                    false
                } else {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, url))
                    } catch (_: Exception) {
                    }
                    true
                }
            }
        }

        webViewFullApp.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress in 1..99) {
                    webProgress.visibility = View.VISIBLE
                    webProgress.progress = newProgress
                } else {
                    webProgress.visibility = View.GONE
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                fileUploadCallback?.onReceiveValue(null)
                fileUploadCallback = filePathCallback
                val intent = try {
                    fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                } catch (_: Exception) {
                    Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                }
                return try {
                    webFileChooserLauncher.launch(intent)
                    true
                } catch (_: Exception) {
                    fileUploadCallback = null
                    false
                }
            }
        }
    }

    private fun checkWebVersion() {
        Thread {
            try {
                val conn = (URL(VERSION_JSON_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                if (conn.responseCode == 200) {
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    val remoteVer = JSONObject(text).optString("version", "")
                    if (remoteVer.isNotEmpty()) {
                        runOnUiThread {
                            if (remoteVer.equals(LOCAL_APP_VERSION, ignoreCase = true)) {
                                tvUpdateStatus.text = "Synced with live ($remoteVer)"
                            } else {
                                tvUpdateStatus.text = "New web version live: $remoteVer"
                            }
                        }
                    }
                }
                conn.disconnect()
            } catch (_: Exception) {
                // Keep default status text offline
            }
        }.start()
    }

    private fun loadPosts() {
        swipeRefresh.isRefreshing = true
        db.collection("native_posts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(30)
            .get()
            .addOnSuccessListener { snap ->
                val list = snap.documents.map { d ->
                    Post(
                        id = d.id,
                        author = d.getString("author") ?: "Your Socially User",
                        text = d.getString("text") ?: "",
                        createdAt = d.getLong("createdAt") ?: 0L,
                        likes = d.getLong("likes") ?: 0L
                    )
                }
                if (list.isEmpty()) {
                    adapter.replaceAll(
                        listOf(
                            Post(
                                author = "Diba Biswas (DIBA)",
                                text = "Welcome to Your Socially V32.4! Tap 'Your Socially' below for the full app or 'Post' to share a native update.",
                                createdAt = System.currentTimeMillis()
                            )
                        )
                    )
                } else {
                    adapter.replaceAll(list)
                }
                swipeRefresh.isRefreshing = false
            }
            .addOnFailureListener {
                adapter.replaceAll(
                    listOf(
                        Post(
                            author = "Diba Biswas (DIBA)",
                            text = "Welcome to Your Socially V32.4! Pull down to refresh or tap 'Your Socially' below.",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                )
                swipeRefresh.isRefreshing = false
            }
    }
}
