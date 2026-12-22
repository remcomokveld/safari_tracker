package dev.mokveld.safari

import android.os.Bundle
import android.text.InputType
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.mokveld.safari.community.CommunityJobs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Development provisioning tool. Disabled in release builds. */
class TesterAccessActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val repository =
            (application as dev.mokveld.safari.overview.SafariGraph.Owner)
                .safariGraph
                .communityAccessRepository
        val form =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                val padding = (24 * resources.displayMetrics.density).toInt()
                setPadding(padding, padding, padding, padding)
            }
        val endpoint =
            EditText(this).apply {
                hint = "Server URL (HTTPS)"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                setSingleLine()
            }
        val token =
            EditText(this).apply {
                hint = "Tester token"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                isSaveEnabled = false
                setSingleLine()
            }
        val status = TextView(this)
        val save = Button(this).apply { text = "Save access" }
        val clear = Button(this).apply { text = "Clear access" }
        form.addView(
            TextView(this).apply {
                text = "Tester access"
                textSize = 24f
            },
        )
        form.addView(
            TextView(this).apply {
                text =
                    "Enter your server URL and personal tester token. These settings only control community access; local recording works without them."
            },
        )
        listOf(endpoint, token, save, clear, status).forEach(form::addView)
        setContentView(ScrollView(this).apply { addView(form) })
        lifecycleScope.launch {
            repository.current()
            endpoint.setText(
                repository.status.value.endpoint
                    ?: CommunityJobs.endpoint(this@TesterAccessActivity),
            )
            repository.status.collect { state ->
                status.text =
                    when {
                        state.generation == null -> "No community access configured."
                        state.paused ->
                            "Server access paused. Enter a valid tester token to resume."
                        else -> "Access configured for ${state.endpoint}."
                    }
            }
        }
        save.setOnClickListener {
            lifecycleScope.launch {
                save.isEnabled = false
                try {
                    repository.configure(endpoint.text.toString(), token.text.toString())
                    token.text.clear()
                    CommunityJobs.schedule(
                        this@TesterAccessActivity,
                        immediate = true,
                        replaceExisting = true,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    status.text = "Could not save access. Check the server URL and tester token."
                } finally {
                    save.isEnabled = true
                }
            }
        }
        clear.setOnClickListener {
            lifecycleScope.launch {
                try {
                    repository.clear()
                    token.text.clear()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    status.text = "Could not clear access. Please try again."
                }
            }
        }
    }
}
