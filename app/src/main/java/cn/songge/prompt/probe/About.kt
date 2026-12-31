package cn.songge.prompt.probe

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

private const val PROJECT = "https://github.com/agepine/PineCue"

private fun Context.openProject() {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PROJECT)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, PROJECT, Toast.LENGTH_LONG).show()
    }
}

private fun Context.aboutPage(title: Int, content: LinearLayout.() -> Unit) {
    val page = Section(this, title)
    page.content.addView(ScrollView(this).apply {
        addView(column().apply {
            setPadding(0, dp(6), 0, dp(20))
            content()
        })
    }, -1, -1)
    page.show()
}

// Keep long upstream copyright notices scrollable without laying out a whole book at once.
private fun Context.showNotice(title: Int, file: String) {
    val page = Section(this, title)
    val color = palette().body
    val chunks = assets.open("licenses/$file.txt").bufferedReader().use { it.readText() }
        .split(Regex("(?<=\n)(?=\n)")).filter { it.isNotBlank() }
    page.content.addView(ListView(this).apply {
        divider = null
        adapter = object : ArrayAdapter<String>(context, android.R.layout.simple_list_item_1, chunks) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView as? TextView ?: label("", 14, color).apply {
                    setPadding(dp(5), dp(6), dp(5), dp(6))
                    textDirection = View.TEXT_DIRECTION_LTR
                }
                view.text = getItem(position)?.trimEnd()
                return view
            }
        }
    }, -1, -1)
    page.show()
}

internal fun Context.showAbout() = aboutPage(R.string.about) {
    val c = palette()
    fun LinearLayout.heading(title: Int) = block(label(getString(title), 15, c.muted).bold().apply {
        isAccessibilityHeading = true
    }, 20)
    fun LinearLayout.paragraph(text: String) = block(label(text, 15, c.body).apply {
        setLineSpacing(dp(3).toFloat(), 1f)
        setTextIsSelectable(true)
    }, 8)
    fun LinearLayout.entry(title: Int, click: () -> Unit) = block(row().apply {
        background = panel(c.sheet, 15)
        minimumHeight = dp(54)
        setPadding(dp(14), dp(8), dp(10), dp(8))
        addView(label(getString(title), 16, c.ink), LinearLayout.LayoutParams(0, -2, 1f))
        addView(art(R.drawable.ui_next, c.muted), dp(20), dp(20))
        setOnClickListener { click() }
    }, 8)

    val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
    block(column().apply {
        gravity = Gravity.CENTER
        background = panel("#191921", 20)
        setPadding(0, dp(6), 0, dp(18))
        addView(ImageView(context).apply { setImageResource(R.drawable.pine_mark) }, dp(70), dp(70))
        addView(label("青松提词 · PineCue", 19, "#FFFFFF").bold().apply { gravity = Gravity.CENTER })
        addView(label("v$version", 14, "#C6BAFF").apply { gravity = Gravity.CENTER })
    })
    entry(R.string.privacy) {
        aboutPage(R.string.privacy) {
            for ((title, body) in listOf(
                R.string.audio_privacy to R.string.audio_details,
                R.string.window_privacy to R.string.window_details,
                R.string.local_privacy to R.string.local_details,
                R.string.trace to R.string.trace_details,
                R.string.backup to R.string.export_details,
                R.string.contact to R.string.contact_details
            )) {
                heading(title)
                paragraph(getString(body))
            }
            paragraph(PROJECT)
        }
    }
    entry(R.string.app_license) {
        aboutPage(R.string.app_license) {
            paragraph("GNU GPL v3 · GPL-3.0-only")
            entry(R.string.gpl_full) { showNotice(R.string.gpl_full, "gpl-3.0") }
            heading(R.string.gpl_use)
            paragraph(getString(R.string.gpl_use_body))
            heading(R.string.gpl_share)
            paragraph(getString(R.string.gpl_share_body))
            paragraph(getString(R.string.gpl_warranty))
            heading(R.string.gpl_source)
            paragraph(PROJECT)
            entry(R.string.github_page) { openProject() }
        }
    }
    entry(R.string.model_sources) {
        aboutPage(R.string.model_sources) {
            heading(R.string.speech_source)
            paragraph(getString(R.string.speech_details))
            paragraph("https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-20/tree/98590b7ed6443e77b714204da2757d75e1a642f4")
            heading(R.string.semantic_source)
            paragraph(getString(R.string.semantic_details))
            paragraph("https://huggingface.co/BAAI/bge-small-zh-v1.5/tree/7999e1d3359715c523056ef9478215996d62a620")
        }
    }
    entry(R.string.licenses) {
        aboutPage(R.string.licenses) {
            for ((title, file) in listOf(
                R.string.model_licenses to "models",
                R.string.engine_licenses to "engines",
                R.string.asr_notices to "speech",
                R.string.ort_android to "ort-android",
                R.string.ort_static to "ort-static"
            )) entry(title) { showNotice(title, file) }
            entry(R.string.eigen_sources) {
                aboutPage(R.string.eigen_sources) {
                    assets.open("licenses/eigen-sources.txt").bufferedReader().useLines { lines ->
                        lines.filter { it.isNotBlank() }.forEach { paragraph(it) }
                    }
                }
            }
        }
    }
    entry(R.string.github_page) { openProject() }
}
