package app.gynix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Markdown như web (marked.js): tiêu đề, danh sách, trích dẫn, bảng, đường kẻ, khối code, **đậm**, *nghiêng*, `mã`, liên kết. */
private sealed interface Blk {
    class Para(val text: String) : Blk
    class Head(val level: Int, val text: String) : Blk
    class Item(val marker: String, val indent: Int, val text: String) : Blk
    class Quote(val text: String) : Blk
    class Code(val lang: String, val code: String) : Blk
    class Table(val rows: List<List<String>>) : Blk
    class Img(val alt: String, val url: String) : Blk
    object Rule : Blk
}

private val H_RE = Regex("^(#{1,6})\\s+(.*)$")
private val UL_RE = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val OL_RE = Regex("^(\\s*)(\\d+)[.)]\\s+(.*)$")
private val HR_RE = Regex("^\\s*(-{3,}|\\*{3,}|_{3,})\\s*$")
private val SEP_RE = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")

private val IMG_RE = Regex("^\\s*!\\[([^\\]]*)\\]\\(([^)\\s]+)(?:\\s+\"[^\"]*\")?\\)\\s*$")

private fun splitRow(l: String): List<String> = l.trim().trim('|').split("|").map { it.trim() }

private fun parse(src: String): List<Blk> {
    val out = ArrayList<Blk>()
    val lines = src.replace("\r", "").split("\n")
    var i = 0
    val para = StringBuilder()
    fun flush() { if (para.isNotBlank()) out += Blk.Para(para.toString().trim()); para.setLength(0) }
    while (i < lines.size) {
        val l = lines[i]
        val t = l.trimStart()
        if (t.startsWith("```")) {
            flush()
            val lang = t.removePrefix("```").trim()
            val code = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trimStart().startsWith("```")) { code.append(lines[i]).append('\n'); i++ }
            out += Blk.Code(lang, code.toString().trimEnd('\n'))
            i++; continue
        }
        if (l.isBlank()) { flush(); i++; continue }
        val im = IMG_RE.find(l)
        if (im != null) { flush(); out += Blk.Img(im.groupValues[1], im.groupValues[2]); i++; continue }
        val h = H_RE.find(l)
        if (h != null) { flush(); out += Blk.Head(h.groupValues[1].length, h.groupValues[2]); i++; continue }
        if (HR_RE.matches(l)) { flush(); out += Blk.Rule; i++; continue }
        if (t.startsWith("|") && i + 1 < lines.size && SEP_RE.matches(lines[i + 1]) && lines[i + 1].contains("-")) {
            flush()
            val rows = ArrayList<List<String>>()
            rows += splitRow(l); i += 2
            while (i < lines.size && lines[i].trimStart().startsWith("|")) { rows += splitRow(lines[i]); i++ }
            out += Blk.Table(rows); continue
        }
        val ul = UL_RE.find(l)
        if (ul != null) { flush(); out += Blk.Item("•", ul.groupValues[1].length / 2, ul.groupValues[2]); i++; continue }
        val ol = OL_RE.find(l)
        if (ol != null) { flush(); out += Blk.Item(ol.groupValues[2] + ".", ol.groupValues[1].length / 2, ol.groupValues[3]); i++; continue }
        if (t.startsWith(">")) {
            flush()
            val q = StringBuilder()
            while (i < lines.size && lines[i].trimStart().startsWith(">")) { q.append(lines[i].trimStart().removePrefix(">").trim()).append('\n'); i++ }
            out += Blk.Quote(q.toString().trim()); continue
        }
        if (para.isNotEmpty()) para.append('\n')
        para.append(l); i++
    }
    flush()
    return out
}

private val INLINE = Regex("\\*\\*(.+?)\\*\\*|`([^`\\n]+)`|\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)|(?<![\\w*])\\*([^*\\n]+)\\*(?![\\w*])")

@Composable
private fun md(src: String, base: Color): AnnotatedString {
    val code = Sf3; val acc = Accent
    return remember(src, code, acc, base) {
        buildAnnotatedString {
            var last = 0
            for (m in INLINE.findAll(src)) {
                append(src.substring(last, m.range.first))
                val g = m.groups
                when {
                    g[1] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
                    g[2] != null -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, background = code)) { append(" ${m.groupValues[2]} ") }
                    g[3] != null -> withLink(LinkAnnotation.Url(m.groupValues[4], TextLinkStyles(SpanStyle(color = acc, textDecoration = TextDecoration.Underline)))) { append(m.groupValues[3]) }
                    g[5] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(m.groupValues[5]) }
                }
                last = m.range.last + 1
            }
            append(src.substring(last))
        }
    }
}

@Composable
fun RichText(text: String, color: Color = TextMain) {
    val blocks = remember(text) { parse(text) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        blocks.forEach { b ->
            when (b) {
                is Blk.Para -> SelectionContainer { Text(md(b.text, color), color = color, fontSize = 14.sp, lineHeight = 24.sp) }
                is Blk.Head -> SelectionContainer {
                    Text(md(b.text, color), color = color, fontWeight = FontWeight.Bold, lineHeight = 22.sp,
                        fontSize = when (b.level) { 1 -> 16.sp; 2 -> 14.5.sp; else -> 13.5.sp }, modifier = Modifier.padding(top = 4.dp))
                }
                is Blk.Item -> Row(Modifier.padding(start = (b.indent * 14).dp)) {
                    Text(b.marker, color = Tx2, fontSize = 14.sp, lineHeight = 24.sp, modifier = Modifier.widthIn(min = 18.dp))
                    SelectionContainer { Text(md(b.text, color), color = color, fontSize = 14.sp, lineHeight = 24.sp) }
                }
                is Blk.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(Accent))
                    Spacer(Modifier.width(10.dp))
                    SelectionContainer { Text(md(b.text, color), color = Tx2, fontSize = 14.sp, lineHeight = 24.sp, fontStyle = FontStyle.Italic) }
                }
                is Blk.Rule -> HorizontalDivider(color = Br, modifier = Modifier.padding(vertical = 4.dp))
                is Blk.Table -> TableBlock(b.rows, color)
                is Blk.Img -> MdImage(b.alt, b.url)
                is Blk.Code -> CodeBlock(b.lang, b.code)
            }
        }
    }
}

@Composable
private fun TableBlock(rows: List<List<String>>, color: Color) {
    val cols = rows.maxOf { it.size }
    val widths = (0 until cols).map { c -> (rows.maxOf { (it.getOrNull(c) ?: "").length } * 7 + 22).coerceIn(64, 240).dp }
    Column(Modifier.horizontalScroll(rememberScrollState()).border(1.dp, Br, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp))) {
        rows.forEachIndexed { r, row ->
            Row(Modifier.then(if (r == 0) Modifier.background(Sf3) else Modifier)) {
                for (c in 0 until cols) {
                    Text(
                        md(row.getOrNull(c) ?: "", color), color = color, fontSize = 12.5.sp, fontWeight = if (r == 0) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.width(widths[c]).border(.5.dp, Br).padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}


// ── Tô màu cú pháp gọn nhẹ (thay highlight.js của web): chú thích, chuỗi, số, từ khóa ──
private val KEYWORDS = setOf(
    "if", "else", "elif", "for", "while", "do", "switch", "case", "break", "continue", "return", "function", "def", "class", "struct", "enum", "interface",
    "import", "from", "export", "package", "use", "using", "namespace", "const", "let", "var", "val", "fun", "fn", "int", "float", "double", "long", "char",
    "bool", "boolean", "void", "string", "String", "public", "private", "protected", "static", "final", "new", "this", "self", "super", "try", "catch",
    "finally", "throw", "throws", "async", "await", "yield", "in", "is", "as", "not", "and", "or", "null", "nil", "None", "true", "false", "True", "False",
    "echo", "print", "println", "lambda", "with", "pass", "extends", "implements", "typeof", "match", "impl", "mut", "pub", "mod", "go", "func", "select", "from"
)
private val HASH_LANGS = setOf("py", "python", "sh", "bash", "shell", "zsh", "yaml", "yml", "rb", "ruby", "toml", "r", "perl", "makefile", "dockerfile")
private val DASH_LANGS = setOf("sql", "lua", "hs", "haskell")
private val TOKEN_RE = Regex("\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*'|`[^`]*`|\\b\\d+(?:\\.\\d+)?\\b|\\b[A-Za-z_][A-Za-z0-9_]*\\b")

private fun highlight(code: String, lang: String): AnnotatedString {
    if (code.length > 20000) return AnnotatedString(code)
    val l = lang.lowercase()
    val lineComment = when { l in HASH_LANGS -> "#"; l in DASH_LANGS -> "--"; l == "html" || l == "xml" || l == "json" -> ""; else -> "//" }
    val cKw = Color(0xFFFF7B72); val cStr = Color(0xFFA5D6FF); val cNum = Color(0xFF79C0FF); val cCom = Color(0xFF8B949E)
    return buildAnnotatedString {
        var inBlock = false
        code.split("\n").forEachIndexed { i, line ->
            if (i > 0) append("\n")
            var rest = line
            if (inBlock) {
                val e = rest.indexOf("*/")
                if (e < 0) { withStyle(SpanStyle(color = cCom)) { append(rest) }; return@forEachIndexed }
                withStyle(SpanStyle(color = cCom)) { append(rest.substring(0, e + 2)) }; rest = rest.substring(e + 2); inBlock = false
            }
            // tìm vị trí chú thích dòng (bỏ qua nếu nằm trong chuỗi)
            var cut = -1
            if (lineComment.isNotEmpty()) {
                var q = '\u0000'
                var j = 0
                while (j < rest.length) {
                    val ch = rest[j]
                    if (q != '\u0000') { if (ch == '\\') j++ else if (ch == q) q = '\u0000' }
                    else if (ch == '"' || ch == '\'') q = ch
                    else if (rest.startsWith(lineComment, j)) { cut = j; break }
                    j++
                }
            }
            val codePart = if (cut >= 0) rest.substring(0, cut) else rest
            var last = 0
            for (m in TOKEN_RE.findAll(codePart)) {
                append(codePart.substring(last, m.range.first))
                val t = m.value
                val color = when {
                    t[0] == '"' || t[0] == '\'' || t[0] == '`' -> cStr
                    t[0].isDigit() -> cNum
                    t in KEYWORDS -> cKw
                    else -> null
                }
                if (color != null) withStyle(SpanStyle(color = color)) { append(t) } else append(t)
                last = m.range.last + 1
            }
            append(codePart.substring(last))
            if (cut >= 0) withStyle(SpanStyle(color = cCom)) { append(rest.substring(cut)) }
            else if (lineComment == "//" && codePart.contains("/*") && !codePart.substringAfter("/*").contains("*/")) inBlock = true
        }
    }
}

private fun extFor(lang: String): String = when (lang.lowercase()) {
    "python", "py" -> "py"; "javascript", "js" -> "js"; "typescript", "ts" -> "ts"; "php" -> "php"; "html" -> "html"; "css" -> "css"
    "java" -> "java"; "cpp", "c++" -> "cpp"; "c" -> "c"; "csharp", "cs", "c#" -> "cs"; "ruby", "rb" -> "rb"; "go" -> "go"; "rust", "rs" -> "rs"
    "swift" -> "swift"; "kotlin", "kt" -> "kt"; "shell", "bash", "sh" -> "sh"; "sql" -> "sql"; "json" -> "json"; "yaml", "yml" -> "yml"; "xml" -> "xml"
    "markdown", "md" -> "md"; else -> "txt"
}

/** Nút nhỏ trên đầu khối code: icon + chữ. */
@Composable
private fun CodeAction(icon: IcoDef, label: String, color: Color = Tx2, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(6.dp)).background(PanelHi).border(1.dp, Br, RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Ico(icon, 13.dp, color); Spacer(Modifier.width(5.dp)); Text(label, color = color, fontSize = 11.sp)
    }
}

/** .cb của web: bo 16, viền kính, đầu khối chứa tên ngôn ngữ + nút Sao chép / Tải về (có icon), nền code #0d1117. */
@Composable
fun CodeBlock(lang: String, code: String) {
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1500); copied = false } }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val ok = runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(code.toByteArray()) } }.isSuccess
            Toast.makeText(ctx, if (ok) "Đã lưu file" else "Không lưu được file", Toast.LENGTH_SHORT).show()
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, GlassBr, RoundedCornerShape(16.dp))) {
        Row(Modifier.fillMaxWidth().background(Color(0x0AFFFFFF)).padding(start = 11.dp, end = 8.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(lang.ifEmpty { "code" }, color = Tx2, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
            CodeAction(if (copied) GI.Check else GI.Copy, if (copied) "Đã chép" else "Sao chép", if (copied) Good else Tx2) { clip.setText(AnnotatedString(code)); copied = true }
            Spacer(Modifier.width(6.dp))
            CodeAction(GI.Download, "Tải về") { saver.launch("code_${System.currentTimeMillis() % 100000}.${extFor(lang)}") }
        }
        Box(Modifier.fillMaxWidth().background(Color(0xFF0D1117)).horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp)) {
            val styled = remember(code, lang) { highlight(code, lang) }
            SelectionContainer { Text(styled, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 19.sp, color = Color(0xFFD6DEEB)) }
        }
    }
}
