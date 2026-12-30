package com.dibabiswas.yoursocially

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth

class AuthActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        auth = FirebaseAuth.getInstance()

        if (auth.currentUser != null) {
            goMain()
            return
        }

        setContentView(R.layout.activity_auth)

        val etEmail = findViewById<TextInputEditText>(R.id.etEmail)
        val etPassword = findViewById<TextInputEditText>(R.id.etPassword)
        val tvError = findViewById<TextView>(R.id.tvAuthError)
        val progress = findViewById<ProgressBar>(R.id.progressAuth)
        val btnLogin = findViewById<MaterialButton>(R.id.btnLogin)
        val btnSignUp = findViewById<MaterialButton>(R.id.btnSignUp)

        fun setLoading(loading: Boolean) {
            progress.visibility = if (loading) View.VISIBLE else View.GONE
            btnLogin.isEnabled = !loading
            btnSignUp.isEnabled = !loading
        }

        fun showError(msg: String) {
            tvError.text = msg
            tvError.visibility = View.VISIBLE
        }

        btnLogin.setOnClickListener {
            val email = etEmail.text?.toString()?.trim().orEmpty()
            val pass = etPassword.text?.toString()?.trim().orEmpty()
            if (email.isEmpty() || pass.length < 6) {
                showError("Enter a valid email and password (6+ characters).")
                return@setOnClickListener
            }
            tvError.visibility = View.GONE
            setLoading(true)
            auth.signInWithEmailAndPassword(email, pass)
                .addOnSuccessListener { goMain() }
                .addOnFailureListener { e ->
                    setLoading(false)
                    showError(e.localizedMessage ?: "Login failed.")
                }
        }

        btnSignUp.setOnClickListener {
            val email = etEmail.text?.toString()?.trim().orEmpty()
            val pass = etPassword.text?.toString()?.trim().orEmpty()
            if (email.isEmpty() || pass.length < 6) {
                showError("Enter a valid email and password (6+ characters).")
                return@setOnClickListener
            }
            tvError.visibility = View.GONE
            setLoading(true)
            auth.createUserWithEmailAndPassword(email, pass)
                .addOnSuccessListener { goMain() }
                .addOnFailureListener { e ->
                    setLoading(false)
                    showError(e.localizedMessage ?: "Sign up failed.")
                }
        }
    }

    private fun goMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
