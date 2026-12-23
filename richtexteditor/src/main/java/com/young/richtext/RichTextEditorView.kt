package com.young.richtext

import com.young.foundation.R as FoundationR

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.toColorInt
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class RichTextEditorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val btnBold: View
    private val btnItalic: View
    private val btnUnderline: View
    private val btnSize: View
    private val btnColor: View
    private val btnMarkdown: View
    private val btnHtml: View
    val toolbarScroll: View
    val toolbarDivider: View
    val editor: EditText

    /** Optional host presentation for transient messages; standalone AAR users keep system Toasts. */
    var onMessage: ((CharSequence) -> Unit)? = null

    private fun showMessage(messageRes: Int) {
        val message = context.getText(messageRes)
        onMessage?.invoke(message) ?: Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    var isMarkdownMode = false
        private set

    /** Accent used for the active Markdown toggle; hosts can set it to follow their theme. */
    var markdownActiveColor: Int = 0xFF00FF88.toInt()

    val text: Editable?
        get() = editor.text

    val plainText: String
        get() = editor.text?.toString().orEmpty()

    init {
        orientation = VERTICAL
        LayoutInflater.from(context).inflate(R.layout.view_rich_text_editor, this, true)

        toolbarScroll = findViewById(R.id.rich_toolbar_scroll)
        toolbarDivider = findViewById(R.id.rich_toolbar_divider)
        editor = findViewById(R.id.rich_et_editor)
        btnBold = findViewById(R.id.rich_btn_bold)
        btnItalic = findViewById(R.id.rich_btn_italic)
        btnUnderline = findViewById(R.id.rich_btn_underline)
        btnSize = findViewById(R.id.rich_btn_size)
        btnColor = findViewById(R.id.rich_btn_color)
        btnMarkdown = findViewById(R.id.rich_btn_markdown)
        btnHtml = findViewById(R.id.rich_btn_html)

        // Save/restore typed rich text across config changes (rotation/fold).
        // ponytail: huge (>~500KB) payloads still ride the state Bundle — if that ever
        // throws TransactionTooLargeException, hoist text into RichTextEditorViewModel instead.
        editor.isSaveEnabled = true

        setupUnderlineButton()
        setupFormatting()
    }

    fun setHint(hint: CharSequence) {
        editor.hint = hint
    }

    fun setEditorBackground(resId: Int) {
        editor.setBackgroundResource(resId)
    }

    fun setEditorHeight(heightPx: Int) {
        val lp = editor.layoutParams
        lp.height = heightPx
        editor.layoutParams = lp
    }

    private fun setupUnderlineButton() {
        val label = SpannableStringBuilder("U")
        label.setSpan(UnderlineSpan(), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        (btnUnderline as? TextView)?.text = label
    }

    private fun setupFormatting() {
        btnBold.setOnClickListener { applySpan { StyleSpan(Typeface.BOLD) } }
        btnItalic.setOnClickListener { applySpan { StyleSpan(Typeface.ITALIC) } }
        btnUnderline.setOnClickListener { applySpan { UnderlineSpan() } }
        btnSize.setOnClickListener { showSizePopup(it) }
        btnColor.setOnClickListener { showColorPopup(it) }
        btnMarkdown.setOnClickListener { toggleMarkdownMode() }
        btnHtml.setOnClickListener { insertHtmlSnippet() }
    }

    private fun applySpan(spanFactory: () -> Any) {
        val rawStart = editor.selectionStart
        val rawEnd = editor.selectionEnd
        val start = minOf(rawStart, rawEnd)
        val end = maxOf(rawStart, rawEnd)
        if (start < 0 || start == end) {
            showMessage(FoundationR.string.rich_text_select_text)
            return
        }
        val spannable = editor.text as SpannableStringBuilder
        spannable.setSpan(spanFactory(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun requireSelection(): Pair<Int, Int>? {
        val start = minOf(editor.selectionStart, editor.selectionEnd)
        val end = maxOf(editor.selectionStart, editor.selectionEnd)
        if (start < 0 || start == end) {
            showMessage(FoundationR.string.rich_text_select_text)
            return null
        }
        return start to end
    }

    private fun showSizePopup(anchor: View) {
        val (start, end) = requireSelection() ?: return
        val popup = PopupMenu(context, anchor)
        popup.menu.add(0, 0, 0, context.getString(FoundationR.string.rich_text_size_small))
        popup.menu.add(0, 1, 1, context.getString(FoundationR.string.rich_text_size_medium))
        popup.menu.add(0, 2, 2, context.getString(FoundationR.string.rich_text_size_large))
        popup.menu.add(0, 3, 3, context.getString(FoundationR.string.rich_text_size_xlarge))
        popup.setOnMenuItemClickListener { item ->
            val sizeSp = when (item.itemId) {
                0 -> 12
                1 -> 16
                2 -> 22
                3 -> 30
                else -> 16
            }
            val spannable = editor.text as SpannableStringBuilder
            spannable.setSpan(
                AbsoluteSizeSpan(sizeSp, true),
                start,
                end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            true
        }
        popup.show()
    }

    private fun showColorPopup(anchor: View) {
        val (start, end) = requireSelection() ?: return
        val popup = PopupMenu(context, anchor)
        val colors = listOf(
            context.getString(FoundationR.string.rich_text_color_green) to "#00FF88",
            context.getString(FoundationR.string.rich_text_color_red) to "#FF5555",
            context.getString(FoundationR.string.rich_text_color_blue) to "#55AAFF",
            context.getString(FoundationR.string.rich_text_color_yellow) to "#FFDD57",
            context.getString(FoundationR.string.rich_text_color_white) to "#FFFFFF"
        )
        colors.forEachIndexed { index, (name, _) ->
            popup.menu.add(0, index, index, name)
        }
        popup.setOnMenuItemClickListener { item ->
            val colorHex = colors[item.itemId].second
            val spannable = editor.text as SpannableStringBuilder
            spannable.setSpan(
                ForegroundColorSpan(Color.parseColor(colorHex)),
                start,
                end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            true
        }
        popup.show()
    }

    private fun toggleMarkdownMode() {
        isMarkdownMode = !isMarkdownMode
        (btnMarkdown as? TextView)?.setTextColor(
            if (isMarkdownMode) markdownActiveColor else "#66FFFFFF".toColorInt()
        )
        val msg = if (isMarkdownMode) FoundationR.string.rich_text_md_on else FoundationR.string.rich_text_md_off
        showMessage(msg)
    }

    private fun insertHtmlSnippet() {
        val popup = PopupMenu(context, btnHtml)
        popup.menu.add(0, 0, 0, context.getString(FoundationR.string.rich_text_html_image, "png"))
        popup.menu.add(0, 1, 1, context.getString(FoundationR.string.rich_text_html_image, "gif"))
        popup.menu.add(0, 2, 2, context.getString(FoundationR.string.rich_text_html_image, "svg"))
        popup.menu.add(0, 3, 3, context.getString(FoundationR.string.rich_text_html_heading))
        popup.menu.add(0, 4, 4, context.getString(FoundationR.string.rich_text_html_link))
        popup.setOnMenuItemClickListener { item ->
            val snippet = when (item.itemId) {
                0 -> "<img src=\"$EXAMPLE_IMAGE_PNG\" width=\"200\" />"
                1 -> "<img src=\"$EXAMPLE_IMAGE_GIF\" width=\"200\" />"
                2 -> "<img src=\"$EXAMPLE_IMAGE_SVG\" width=\"200\" />"
                3 -> "<h3>Heading</h3>"
                4 -> "<a href=\"$EXAMPLE_LINK\">Link Text</a>"
                else -> ""
            }
            val pos = editor.selectionStart
            editor.text?.insert(pos, snippet)
            true
        }
        popup.show()
    }

    companion object {
        const val EXAMPLE_IMAGE_PNG =
            "https://images.cnblogs.com/cnblogs_com/tobecrazy/2504287/o_260505005950_ChatGPT%20Image%20May%204,%202026,%2009_28_05%20PM.png"
        const val EXAMPLE_IMAGE_GIF =
            "https://images.cnblogs.com/cnblogs_com/tobecrazy/2505855/o_260513081240_789.gif"
        const val EXAMPLE_IMAGE_SVG =
            "https://github.com/tobecrazy/Aircraft/blob/main/class_diagram.svg?raw=1"
        const val EXAMPLE_LINK = "https://www.cnblogs.com/tobecrazy"

        private const val IMAGE_TAP_SCHEME = "aircraft-image"
        private val SUPPORTED_IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "svg"
        )

        fun processMarkdown(input: String): String {
            var result = input

            result = result.replace(
                Regex("```([\\s\\S]*?)```"),
                "<pre style=\"background:#1E2233;padding:12px;border-radius:6px;overflow-x:auto;\"><code style=\"color:#00FF88;\">$1</code></pre>"
            )
            result = result.replace(Regex("(?m)^#{6}\\s+(.+)$"), "<h6>$1</h6>")
            result = result.replace(Regex("(?m)^#{5}\\s+(.+)$"), "<h5>$1</h5>")
            result = result.replace(Regex("(?m)^#{4}\\s+(.+)$"), "<h4>$1</h4>")
            result = result.replace(Regex("(?m)^#{3}\\s+(.+)$"), "<h3>$1</h3>")
            result = result.replace(Regex("(?m)^#{2}\\s+(.+)$"), "<h2>$1</h2>")
            result = result.replace(Regex("(?m)^#\\s+(.+)$"), "<h1>$1</h1>")
            result = result.replace(Regex("(?m)^-{3,}$"), "<hr style=\"border-color:#4400FF88;\" />")
            result = result.replace(Regex("(?m)^-\\s+(.+)$"), "<li>$1</li>")
            result = result.replace(Regex("\\*\\*(.+?)\\*\\*"), "<b>$1</b>")
            result =
                result.replace(Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)"), "<i>$1</i>")
            result = result.replace(Regex("~~(.+?)~~"), "<s>$1</s>")
            result = result.replace(
                Regex("`([^`]+)`"),
                "<code style=\"background:#1E2233;padding:2px 6px;border-radius:3px;color:#00FF88;\">$1</code>"
            )
            result = result.replace(
                Regex("!\\[([^]]*)]\\(([^)]+)\\)"),
                "<img src=\"$2\" alt=\"$1\" style=\"max-width:100%;\" />"
            )
            result = result.replace(
                Regex("\\[([^]]+)]\\(([^)]+)\\)"),
                "<a href=\"$2\" style=\"color:#55AAFF;\">$1</a>"
            )
            result = result.replace("\n", "<br>\n")

            return result
        }

        fun plainTextToHtml(input: String): String {
            if (input.isEmpty()) return ""
            val escaped = input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")

            val urlRegex = Regex("(https?://[^\\s<]+)")
            return escaped
                .split(Regex("\r?\n[ \t]*\r?\n"))
                .filter { it.isNotBlank() }
                .joinToString("\n") { paragraph ->
                    val linked = paragraph.replace(urlRegex) { match ->
                        val url = match.value
                        "<a href=\"$url\" style=\"color:#55AAFF;\">$url</a>"
                    }
                    "<p>${linked.replace(Regex("\r?\n"), "<br>")}</p>"
                }
        }

        fun makeImagesClickable(html: String): String {
            val imageTagRegex = Regex(
                "<img\\b[^>]*\\bsrc\\s*=\\s*\"([^\"]+)\"[^>]*>",
                RegexOption.IGNORE_CASE
            )
            return imageTagRegex.replace(html) { match ->
                val imageTag = match.value
                val src = match.groupValues[1]
                val link = "$IMAGE_TAP_SCHEME://open?src=${encodeUrl(src)}"
                "<a href=\"$link\">$imageTag</a>"
            }
        }

        fun buildImageTapUrl(src: String): String = "$IMAGE_TAP_SCHEME://open?src=${encodeUrl(src)}"

        fun isImageTapUrl(url: String): Boolean = url.startsWith("$IMAGE_TAP_SCHEME://")

        fun isImageFormatSupportedForPreview(fileNameOrExtension: String): Boolean {
            val normalized = fileNameOrExtension
                .substringAfterLast('/')
                .substringBefore('?')
                .substringAfterLast('.')
                .trim()
                .lowercase()
            return normalized in SUPPORTED_IMAGE_EXTENSIONS
        }

        fun extractImageSrcFromTapUrl(url: String): String? {
            val query = url.substringAfter('?', "")
            if (query.isEmpty()) return null
            val srcParam = query.split('&').firstOrNull { it.startsWith("src=") } ?: return null
            val encodedSrc = srcParam.substringAfter('=', "")
            if (encodedSrc.isEmpty()) return null
            return URLDecoder.decode(encodedSrc, StandardCharsets.UTF_8.name())
        }

        private fun encodeUrl(input: String): String =
            URLEncoder.encode(input, StandardCharsets.UTF_8.name())
    }
}
