package com.example.expressivecalculator

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val historySaver = listSaver<List<HistoryItem>, String>(
    save = { list -> list.map { "${it.expression}\u0001${it.result}" } },
    restore = { list ->
        list.map {
            val p = it.split("\u0001", limit = 2)
            HistoryItem(p[0], p.getOrElse(1) { "" })
        }
    }
)

data class CalcKey(
    val label: String,
    val container: Color,
    val content: Color,
    val icon: ImageVector? = null,
    val isDigit: Boolean = false,
    val onClick: () -> Unit
)

@Composable
private fun rememberPagerDragModifier(
    pagerState: PagerState,
    pageCount: Int
): Modifier {
    val scope = rememberCoroutineScope()
    return Modifier.draggable(
        orientation = Orientation.Horizontal,
        state = rememberDraggableState { delta ->
            pagerState.dispatchRawDelta(delta)
        },
        onDragStopped = { velocity ->
            val current = pagerState.currentPage + pagerState.currentPageOffsetFraction
            val target = when {
                velocity < -350f -> pagerState.currentPage + 1
                velocity > 350f -> pagerState.currentPage - 1
                else -> current.roundToInt()
            }.coerceIn(0, pageCount - 1)
            scope.launch {
                pagerState.animateScrollToPage(target)
            }
        }
    )
}

@Composable
fun CalculatorScreen(
    themeIndex: Int,
    onThemeSelect: (Int) -> Unit,
    initialPage: Int = 0,
    lang: String = "ru",
    onLangSelect: (String) -> Unit = {},
    autoUpdate: Boolean = true,
    onAutoUpdateChange: (Boolean) -> Unit = {},
    beta: Boolean = false,
    onBetaChange: (Boolean) -> Unit = {},
    onDesignSelect: (Int) -> Unit = {}
) {
    val s = LocalStrings.current
    val haptic = LocalHapticFeedback.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
        configuration.screenWidthDp > configuration.screenHeightDp

    val pageCount = 5
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, pageCount - 1),
        pageCount = { pageCount }
    )

    var expression by rememberSaveable { mutableStateOf("") }
    var result by rememberSaveable { mutableStateOf("0") }
    var history by rememberSaveable(stateSaver = historySaver) {
        mutableStateOf(CalcPrefs.loadHistory(ctx))
    }
    var justEvaluated by rememberSaveable { mutableStateOf(false) }
    var degreeMode by rememberSaveable {
        mutableStateOf(ctx.getSharedPreferences("calc_prefs", Context.MODE_PRIVATE).getBoolean("degree", true))
    }
    var ans by rememberSaveable { mutableStateOf(0.0) }
    var memory by rememberSaveable { mutableStateOf(0.0) }
    var error by rememberSaveable { mutableStateOf(false) }

    var checking by remember { mutableStateOf(false) }
    var updateStatusKey by remember { mutableStateOf<String?>(null) }
    val updateStatus: String? = remember(updateStatusKey, s) {
        when (val k = updateStatusKey) {
            null -> null
            "up_to_date" -> s.upToDate
            "error" -> s.checkError
            "downloading" -> s.downloading
            "installing" -> s.installing
            "need_perm" -> s.needInstallPerm
            else -> if (k.startsWith("available:")) s.updateAvailable.format(k.substringAfter("available:")) else k
        }
    }

    val df = remember { DecimalFormat("0.##########", DecimalFormatSymbols(Locale.US)) }

    fun fmt(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return s.error
        if (v == Math.floor(v) && Math.abs(v) < 1e15) return v.toLong().toString()
        return df.format(v)
    }

    fun liveEval(expr: String): String? {
        if (expr.isEmpty()) return "0"
        return try {
            val v = ExpressionEvaluator.evaluate(expr, degreeMode)
            if (v.isNaN() || v.isInfinite()) null else fmt(v)
        } catch (_: Exception) { null }
    }

    fun append(token: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        error = false
        if (justEvaluated && (token.firstOrNull()?.isDigit() == true || token == "π" || token == "e" || token == "(")) {
            expression = token
        } else {
            expression += token
        }
        justEvaluated = false
        liveEval(expression)?.let { result = it }
    }

    fun appendOperator(op: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        error = false
        justEvaluated = false
        if (expression.isEmpty()) { if (op == "−") expression = op; return }
        val ops = setOf('+', '−', '×', '÷', '^')
        expression = if (expression.last() in ops) expression.dropLast(1) + op else expression + op
        liveEval(expression)?.let { result = it }
    }

    fun appendFunc(name: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        error = false
        justEvaluated = false
        expression += "$name("
    }

    fun backspace() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (expression.isNotEmpty()) {
            val multi = listOf("sin(", "cos(", "tan(", "asin(", "acos(", "atan(", "ln(", "log(", "sqrt(", "√(")
            val m = multi.firstOrNull { expression.endsWith(it) }
            expression = if (m != null) expression.dropLast(m.length) else expression.dropLast(1)
            result = liveEval(expression) ?: result
        }
    }

    fun clear() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        error = false
        if (expression.isNotEmpty()) {
            expression = ""
            result = "0"
            justEvaluated = false
        } else {
            result = "0"
        }
    }

    fun toggleSign() {
        if (expression.isEmpty()) return
        expression = if (expression.startsWith("-(") && expression.endsWith(")"))
            expression.substring(2, expression.length - 1)
        else "-($expression)"
        result = liveEval(expression) ?: result
    }

    fun applyReciprocal() {
        if (expression.isEmpty()) { expression = "1/("; return }
        expression = "1/($expression)"
        result = liveEval(expression) ?: result
    }

    fun applySquared() {
        if (expression.isEmpty()) return
        expression = "($expression)^2"
        result = liveEval(expression) ?: result
    }

    fun applyFact() {
        if (expression.isEmpty()) return
        val last = expression.last()
        if (last.isDigit() || last == ')' || last == 'π' || last == 'e') {
            expression += "!"
            result = liveEval(expression) ?: result
        }
    }

    fun calculate() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (expression.isBlank()) return
        try {
            val v = ExpressionEvaluator.evaluate(expression, degreeMode)
            if (v.isNaN() || v.isInfinite()) { error = true; result = s.error; return }
            val f = fmt(v)
            result = f
            ans = v
            error = false
            history = (listOf(HistoryItem(expression, f)) + history).take(100)
            justEvaluated = true
        } catch (_: Exception) {
            error = true
            result = s.error
        }
    }

    fun copyResult() {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("result", result))
        scope.launch { snackbar.showSnackbar(s.copiedPrefix + result) }
    }

    fun shareResult() {
        val text = if (expression.isBlank()) result else "$expression = $result"
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        ctx.startActivity(android.content.Intent.createChooser(send, if (lang == "en") "Share" else "Поделиться"))
    }

    fun currentValue(): Double =
        liveEval(expression)?.replace(",", "")?.toDoubleOrNull() ?: if (justEvaluated) ans else 0.0

    fun memoryAdd() { val v = currentValue(); memory += v; scope.launch { snackbar.showSnackbar("M+ → ${fmt(memory)}") } }
    fun memorySub() { val v = currentValue(); memory -= v; scope.launch { snackbar.showSnackbar("M- → ${fmt(memory)}") } }
    fun memoryClear() { memory = 0.0; scope.launch { snackbar.showSnackbar(s.memoryCleared) } }
    fun memoryRecall() { append(fmt(memory)) }

    fun checkUpdates(manual: Boolean) {
        if (checking) return
        checking = true
        if (manual) updateStatusKey = null
        scope.launch {
            val res = withContext(Dispatchers.IO) { UpdateChecker.fetchLatest(beta) }
            val rel = res.release
            if (!res.ok) {
                if (manual) updateStatusKey = "error"
            } else if (rel == null || !UpdateChecker.isNewer(rel.version, AppInfo.VERSION)) {
                if (manual) updateStatusKey = "up_to_date"
            } else {
                updateStatusKey = "available:" + rel.version
                if (!UpdateChecker.hasInstallPermission(ctx)) {
                    UpdateChecker.requestInstallPermission(ctx)
                    updateStatusKey = "need_perm"
                } else {
                    updateStatusKey = "downloading"
                    val ok = withContext(Dispatchers.IO) { UpdateChecker.downloadAndInstall(ctx, rel.apkUrl) }
                    updateStatusKey = if (ok) "installing" else "error"
                }
            }
            checking = false
        }
    }

    LaunchedEffect(autoUpdate, beta) {
        if (autoUpdate) checkUpdates(false)
    }

    val cs = MaterialTheme.colorScheme
    val numC = cs.secondaryContainer; val numT = cs.onSecondaryContainer
    val opC = cs.primary; val opT = cs.onPrimary
    val fnC = cs.tertiaryContainer; val fnT = cs.onTertiaryContainer
    val actC = cs.surfaceContainerHigh; val actT = cs.onSurface
    val clrC = cs.primaryContainer; val clrT = cs.onPrimaryContainer
    val memC = cs.tertiary; val memT = cs.onTertiary
    val eqC = cs.primary; val eqT = cs.onPrimary

    val simpleKeys = listOf(
        CalcKey("AC", clrC, clrT) { clear() },
        CalcKey("⌫", actC, actT, Icons.AutoMirrored.Rounded.Backspace) { backspace() },
        CalcKey("%", opC, opT) { append("%") },
        CalcKey("÷", opC, opT) { appendOperator("÷") },

        CalcKey("7", numC, numT, isDigit = true) { append("7") },
        CalcKey("8", numC, numT, isDigit = true) { append("8") },
        CalcKey("9", numC, numT, isDigit = true) { append("9") },
        CalcKey("×", opC, opT) { appendOperator("×") },

        CalcKey("4", numC, numT, isDigit = true) { append("4") },
        CalcKey("5", numC, numT, isDigit = true) { append("5") },
        CalcKey("6", numC, numT, isDigit = true) { append("6") },
        CalcKey("−", opC, opT) { appendOperator("−") },

        CalcKey("1", numC, numT, isDigit = true) { append("1") },
        CalcKey("2", numC, numT, isDigit = true) { append("2") },
        CalcKey("3", numC, numT, isDigit = true) { append("3") },
        CalcKey("+", opC, opT) { appendOperator("+") },

        CalcKey("±", actC, actT) { toggleSign() },
        CalcKey("0", numC, numT, isDigit = true) { append("0") },
        CalcKey(".", numC, numT, isDigit = true) { append(".") },
        CalcKey("=", eqC, eqT) { calculate() }
    )

    val advancedKeys = listOf(
        CalcKey(if (degreeMode) "DEG" else "RAD", actC, actT) { degreeMode = !degreeMode },
        CalcKey("MC", memC, memT) { memoryClear() },
        CalcKey("MR", memC, memT) { memoryRecall() },
        CalcKey("M+", memC, memT) { memoryAdd() },
        CalcKey("M-", memC, memT) { memorySub() },

        CalcKey("sin", fnC, fnT) { appendFunc("sin") },
        CalcKey("cos", fnC, fnT) { appendFunc("cos") },
        CalcKey("tan", fnC, fnT) { appendFunc("tan") },
        CalcKey("(", fnC, fnT) { append("(") },
        CalcKey(")", fnC, fnT) { append(")") },

        CalcKey("ln", fnC, fnT) { appendFunc("ln") },
        CalcKey("log", fnC, fnT) { appendFunc("log") },
        CalcKey("√", fnC, fnT) { append("√(") },
        CalcKey("x²", fnC, fnT) { applySquared() },
        CalcKey("xʸ", fnC, fnT) { appendOperator("^") },

        CalcKey("1/x", fnC, fnT) { applyReciprocal() },
        CalcKey("n!", fnC, fnT) { applyFact() },
        CalcKey("π", fnC, fnT) { append("π") },
        CalcKey("e", fnC, fnT) { append("e") },
        CalcKey("÷", opC, opT) { appendOperator("÷") },

        CalcKey("7", numC, numT, isDigit = true) { append("7") },
        CalcKey("8", numC, numT, isDigit = true) { append("8") },
        CalcKey("9", numC, numT, isDigit = true) { append("9") },
        CalcKey("%", opC, opT) { append("%") },
        CalcKey("×", opC, opT) { appendOperator("×") },

        CalcKey("4", numC, numT, isDigit = true) { append("4") },
        CalcKey("5", numC, numT, isDigit = true) { append("5") },
        CalcKey("6", numC, numT, isDigit = true) { append("6") },
        CalcKey("⌫", actC, actT, Icons.AutoMirrored.Rounded.Backspace) { backspace() },
        CalcKey("−", opC, opT) { appendOperator("−") },

        CalcKey("1", numC, numT, isDigit = true) { append("1") },
        CalcKey("2", numC, numT, isDigit = true) { append("2") },
        CalcKey("3", numC, numT, isDigit = true) { append("3") },
        CalcKey("ANS", fnC, fnT) { append(fmt(ans)) },
        CalcKey("+", opC, opT) { appendOperator("+") },

        CalcKey("0", numC, numT, isDigit = true) { append("0") },
        CalcKey(".", numC, numT, isDigit = true) { append(".") },
        CalcKey("±", actC, actT) { toggleSign() },
        CalcKey("AC", clrC, clrT) { clear() },
        CalcKey("=", eqC, eqT) { calculate() }
    )

    val simpleLabels = setOf("0","1","2","3","4","5","6","7","8","9",".","AC","⌫","%","÷","×","−","+","±","=")
    val functionKeys = advancedKeys.filter { it.label !in simpleLabels }

    fun goTo(page: Int) {
        val target = page.coerceIn(0, pageCount - 1)
        scope.launch { pagerState.animateScrollToPage(target) }
    }

    val everywhereSwipe = rememberPagerDragModifier(pagerState, pageCount)
    val navItems = listOf(
        BottomBarItem("simple", s.tabSimple, Icons.Rounded.Calculate),
        BottomBarItem("scientific", s.tabScientific, Icons.Rounded.Functions),
        BottomBarItem("history", s.tabHistory, Icons.Rounded.History),
        BottomBarItem("memory", s.tabMemory, Icons.Rounded.Save),
        BottomBarItem("settings", s.tabSettings, Icons.Rounded.Settings)
    )

    val page = pagerState.currentPage

    Box(Modifier.fillMaxSize()) {
                        if (isLandscape) {
            Box(
                Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(8.dp)
            ) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(end = 68.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.weight(0.42f).fillMaxHeight()) {
                        KeypadGrid(simpleKeys, cols = 4)
                    }

                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DisplayPanel(
                            expression = expression,
                            result = result,
                            error = error,
                            onCopy = { copyResult() },
                            onShare = { shareResult() }
                        )

                        HorizontalPager(
                            state = pagerState,
                            userScrollEnabled = false,
                            modifier = Modifier.fillMaxWidth().weight(1f)
                        ) { p ->
                            when (p) {
                                0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        s.appName,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = cs.primary
                                    )
                                }
                                1 -> KeypadGrid(functionKeys, cols = 5)
                                2 -> HistoryPanel(
                                    history = history,
                                    onPick = { item ->
                                        expression = item.expression
                                        result = item.result
                                        goTo(0)
                                    },
                                    onDelete = { item ->
                                        history = history.filterNot { it == item }
                                    },
                                    onClear = {
                                        history = emptyList()
                                        scope.launch { snackbar.showSnackbar(s.clearHistory) }
                                    }
                                )
                                3 -> MemoryPanel(
                                    memory = memory,
                                    ans = ans,
                                    degreeMode = degreeMode,
                                    onToggleDegree = { degreeMode = !degreeMode },
                                    onMemoryAdd = { memoryAdd() },
                                    onMemorySub = { memorySub() },
                                    onMemoryClear = { memoryClear() },
                                    onMemoryRecall = { memoryRecall(); goTo(0) },
                                    onInsert = { token -> append(token); goTo(0) }
                                )
                                4 -> SettingsPanel(
                                    themeIndex = themeIndex,
                                    onThemeSelect = onThemeSelect,
                                    degreeMode = degreeMode,
                                    onToggleDegree = { degreeMode = !degreeMode },
                                    lang = lang,
                                    onLangSelect = onLangSelect,
                                    autoUpdate = autoUpdate,
                                    onAutoUpdateChange = onAutoUpdateChange,
                                    beta = beta,
                                    onBetaChange = onBetaChange,
                                    checking = checking,
                                    updateStatus = updateStatus,
                                    onCheckUpdates = { checkUpdates(true) }, onDesignSelect = onDesignSelect
                                )
                            }
                        }
                    }
                }

                FloatingVerticalBar(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    items = navItems,
                    pagerState = pagerState,
                    onSelect = { idx -> goTo(idx) }
                )
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .padding(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .then(everywhereSwipe)
                ) {
                    Row(
                        Modifier.align(Alignment.CenterStart),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Calculate, null, tint = cs.primary, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            s.appName,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = cs.primary
                        )
                        if (memory != 0.0) {
                            Spacer(Modifier.width(8.dp))
                            Surface(shape = MaterialTheme.shapes.small, color = cs.tertiary) {
                                Text(
                                    "M",
                                    Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    color = cs.onTertiary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                    if (expression.isNotEmpty()) {
                        MorphIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = s.clear,
                            container = actC,
                            content = actT,
                            modifier = Modifier.align(Alignment.CenterEnd)
                        ) { clear() }
                    }
                }

                DisplayPanel(
                    expression = expression,
                    result = result,
                    error = error,
                    onCopy = { copyResult() }, onShare = { shareResult() },
                    swipeModifier = everywhereSwipe
                )

                Box(Modifier.fillMaxWidth().weight(1f)) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { p ->
                        when (p) {
                            0 -> KeypadGrid(simpleKeys, cols = 4)
                            1 -> KeypadGrid(advancedKeys, cols = 5)
                            2 -> HistoryPanel(
                                history = history,
                                onPick = { item ->
                                    expression = item.expression
                                    result = item.result
                                    goTo(0)
                                },
                                onDelete = { item ->
                                    history = history.filterNot { it == item }
                                },
                                onClear = {
                                    history = emptyList()
                                    scope.launch { snackbar.showSnackbar(s.clearHistory) }
                                }
                            )
                            3 -> MemoryPanel(
                                memory = memory,
                                ans = ans,
                                degreeMode = degreeMode,
                                onToggleDegree = { degreeMode = !degreeMode },
                                onMemoryAdd = { memoryAdd() },
                                onMemorySub = { memorySub() },
                                onMemoryClear = { memoryClear() },
                                onMemoryRecall = { memoryRecall(); goTo(0) },
                                onInsert = { token -> append(token); goTo(0) }
                            )
                            4 -> SettingsPanel(
                                themeIndex = themeIndex,
                                onThemeSelect = onThemeSelect,
                                degreeMode = degreeMode,
                                onToggleDegree = { degreeMode = !degreeMode },
                                lang = lang,
                                onLangSelect = onLangSelect,
                                autoUpdate = autoUpdate,
                                onAutoUpdateChange = onAutoUpdateChange,
                                beta = beta,
                                onBetaChange = onBetaChange,
                                checking = checking,
                                updateStatus = updateStatus,
                                onCheckUpdates = { checkUpdates(true) }, onDesignSelect = onDesignSelect
                            )
                        }
                    }
                }
            }

            FloatingBottomBar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
                items = navItems,
                pagerState = pagerState,
                onSelect = { idx -> goTo(idx) }
            )
        }

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isLandscape) 8.dp else 104.dp)
        )
    }
}

@Composable
private fun KeypadGrid(keys: List<CalcKey>, cols: Int) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        keys.chunked(cols).forEach { row ->
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row.forEach { key ->
                    MorphButton(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        containerColor = key.container,
                        contentColor = key.content,
                        reverseMorph = key.isDigit,
                        onClick = key.onClick
                    ) {
                        if (key.icon != null) {
                            Icon(key.icon, key.label.ifEmpty { "Backspace" }, Modifier.size(20.dp))
                        } else {
                            Text(
                                key.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = if (cols == 5) 13.sp else 16.sp,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MorphButton(
    modifier: Modifier = Modifier,
    containerColor: Color,
    contentColor: Color,
    reverseMorph: Boolean = false,
    lightPress: Boolean = false,
    wrapContent: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scope = rememberCoroutineScope()

    val restCorner = if (reverseMorph) 28f else 50f
    val pressedCorner = if (reverseMorph) 50f else 16f

    val corner = remember { Animatable(restCorner) }
    var pulse by remember { mutableStateOf(false) }

    LaunchedEffect(pressed, pulse) {
        if (pressed || pulse) {
            corner.animateTo(
                targetValue = pressedCorner,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        } else {
            corner.animateTo(
                targetValue = restCorner,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    val active = pressed || pulse
    val targetContainer = if (active) {
        if (lightPress) lerp(containerColor, Color.White, 0.25f) else contentColor
    } else containerColor
    val targetContent = if (active) {
        if (lightPress) contentColor else containerColor
    } else contentColor

    val animatedContainer by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = tween(durationMillis = 120),
        label = "containerColor"
    )
    val animatedContent by animateColorAsState(
        targetValue = targetContent,
        animationSpec = tween(durationMillis = 120),
        label = "contentColor"
    )

    Surface(
        modifier = modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                onClick()
                val distRest = abs(corner.value - restCorner)
                val distPressed = abs(corner.value - pressedCorner)
                if (distRest <= distPressed) {
                    scope.launch {
                        pulse = true
                        delay(90)
                        pulse = false
                    }
                }
            }
        ),
        color = animatedContainer,
        contentColor = animatedContent,
        shape = RoundedCornerShape(percent = corner.value.roundToInt()),
        tonalElevation = if (active) 0.dp else 1.dp
    ) {
        Box(if (wrapContent) Modifier.wrapContentSize(Alignment.Center) else Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content()
        }
    }
}

@Composable
private fun MorphIconButton(
    icon: ImageVector,
    contentDescription: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    MorphButton(
        modifier = modifier.size(38.dp),
        containerColor = container,
        contentColor = content,
        onClick = onClick
    ) {
        Icon(icon, contentDescription, Modifier.size(18.dp))
    }
}

@Composable
private fun DisplayPanel(
    expression: String,
    result: String,
    error: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit = {},
    swipeModifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    Surface(
        Modifier.fillMaxWidth().heightIn(min = 76.dp, max = 108.dp).then(swipeModifier),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.End
        ) {
            Text(
                expression.ifEmpty { s.ready },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                MorphIconButton(
                    icon = Icons.Rounded.ContentCopy,
                    contentDescription = s.copy,
                    container = MaterialTheme.colorScheme.tertiaryContainer,
                    content = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = onCopy
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    result,
                    fontSize = 32.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HistoryPanel(
    history: List<HistoryItem>,
    onPick: (HistoryItem) -> Unit,
    onDelete: (HistoryItem) -> Unit,
    onClear: () -> Unit
) {
    val s = LocalStrings.current
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                s.historyTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.primary,
                modifier = Modifier.weight(1f)
            )
            if (history.isNotEmpty()) {
                MorphIconButton(
                    icon = Icons.Rounded.DeleteSweep,
                    contentDescription = s.clearHistory,
                    container = cs.errorContainer,
                    content = cs.onErrorContainer,
                    onClick = onClear
                )
            }
        }

        if (history.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    s.historyEmpty,
                    style = MaterialTheme.typography.bodyLarge,
                    color = cs.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(history) { item ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable { onPick(item) },
                        shape = MaterialTheme.shapes.large,
                        color = cs.surfaceContainerHigh
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.expression,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "= ${item.result}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.primary
                                )
                            }
                            MorphIconButton(
                                icon = Icons.Rounded.Delete,
                                contentDescription = s.deleteEntry,
                                container = cs.surfaceContainerHighest,
                                content = cs.onSurfaceVariant
                            ) { onDelete(item) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryPanel(
    memory: Double,
    ans: Double,
    degreeMode: Boolean,
    onToggleDegree: () -> Unit,
    onMemoryAdd: () -> Unit,
    onMemorySub: () -> Unit,
    onMemoryClear: () -> Unit,
    onMemoryRecall: () -> Unit,
    onInsert: (String) -> Unit
) {
    val s = LocalStrings.current
    val cs = MaterialTheme.colorScheme
    val df = remember { DecimalFormat("0.##########", DecimalFormatSymbols(Locale.US)) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainerHigh
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(s.memoryTitle, style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    df.format(memory),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemoryAction("MC", cs.primaryContainer, cs.onPrimaryContainer, onMemoryClear, Modifier.weight(1f))
                    MemoryAction("MR", cs.primaryContainer, cs.onPrimaryContainer, onMemoryRecall, Modifier.weight(1f))
                    MemoryAction("M+", cs.tertiaryContainer, cs.onTertiaryContainer, onMemoryAdd, Modifier.weight(1f))
                    MemoryAction("M-", cs.tertiaryContainer, cs.onTertiaryContainer, onMemorySub, Modifier.weight(1f))
                }
            }
        }

        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.constantsTitle, style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemoryAction(if (degreeMode) "DEG" else "RAD", cs.secondaryContainer, cs.onSecondaryContainer, onToggleDegree, Modifier.weight(1f))
                    MemoryAction("π", cs.secondaryContainer, cs.onSecondaryContainer, { onInsert("π") }, Modifier.weight(1f))
                    MemoryAction("e", cs.secondaryContainer, cs.onSecondaryContainer, { onInsert("e") }, Modifier.weight(1f))
                    MemoryAction("ANS", cs.secondaryContainer, cs.onSecondaryContainer, { onInsert(df.format(ans)) }, Modifier.weight(1f))
                }
            }
        }

        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(s.supportedOps, style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                Text(
                    s.supportedOpsBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface
                )
            }
        }
    }
}

@Composable
private fun SettingsPanel(
    themeIndex: Int,
    onThemeSelect: (Int) -> Unit,
    degreeMode: Boolean,
    onToggleDegree: () -> Unit,
    lang: String,
    onLangSelect: (String) -> Unit,
    autoUpdate: Boolean,
    onAutoUpdateChange: (Boolean) -> Unit,
    beta: Boolean,
    onBetaChange: (Boolean) -> Unit,
    checking: Boolean,
    updateStatus: String?,
    onCheckUpdates: () -> Unit,
    onDesignSelect: (Int) -> Unit
) {
    val s = LocalStrings.current
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    s.designTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )
                PillSelector(
                    options = listOf(s.designRegular, s.designGlass),
                    selectedIndex = if (LocalDesignStyle.current == DesignStyle.Glass) 1 else 0,
                    onSelect = { onDesignSelect(it) },
                    modifier = Modifier.fillMaxWidth(),
                    height = 52.dp
                )
                Text(
                    s.designGlassDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }
        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    s.appearance,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )
                APP_THEMES.chunked(4).forEachIndexed { rowIndex, row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEachIndexed { colIndex, theme ->
                            val index = rowIndex * 4 + colIndex
                            val selected = index == themeIndex
                            val swatch = if (theme.hue < 0f) Color(0xFF607D8B) else Color.hsl(theme.hue, 0.55f, 0.65f)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    Modifier
                                        .size(58.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) cs.primary else cs.outline,
                                            shape = CircleShape
                                        )
                                        .padding(4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    MorphButton(
                                        modifier = Modifier.fillMaxSize(),
                                        containerColor = swatch,
                                        contentColor = if (swatch.luminance() > 0.5f) Color.Black else Color.White,
                                        onClick = { onThemeSelect(index) }
                                    ) {
                                        if (selected) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    s.themeNames.getOrElse(index) { "" },
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (selected) cs.primary else cs.onSurfaceVariant
                                )
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    s.language,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )
                PillSelector(
                    options = listOf(s.langRu, s.langEn),
                    selectedIndex = if (lang == "en") 1 else 0,
                    onSelect = { idx -> onLangSelect(if (idx == 1) "en" else "ru") },
                    modifier = Modifier.fillMaxWidth(),
                    height = 52.dp
                )
            }
        }

        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainer
        ) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    s.angleMode,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )
                PillSelector(
                    options = listOf("DEG", "RAD"),
                    selectedIndex = if (degreeMode) 0 else 1,
                    onSelect = { idx -> if ((idx == 0) != degreeMode) onToggleDegree() },
                    modifier = Modifier.fillMaxWidth(),
                    height = 52.dp
                )
            }
        }

        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    s.updatesTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )
                Text(
                    s.versionLabel.format(AppInfo.VERSION),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.autoUpdate, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                        Text(s.autoUpdateDesc, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Switch(checked = autoUpdate, onCheckedChange = onAutoUpdateChange)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.beta, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                        Text(s.betaDesc, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Switch(checked = beta, onCheckedChange = onBetaChange)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val checkBg = if (checking) cs.surfaceContainerHighest else cs.primary
                    val checkFg = if (checking) cs.onSurfaceVariant else cs.onPrimary
                    MorphButton(
                        modifier = Modifier.height(44.dp),
                        containerColor = checkBg,
                        contentColor = checkFg,
                        wrapContent = true,
                        lightPress = true,
                        onClick = { if (!checking) onCheckUpdates() }
                    ) {
                        Row(
                            Modifier.padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (checking) {
                                CircularProgressIndicator(
                                    Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = checkFg
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                s.checkUpdates,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (updateStatus != null) {
                        Text(
                            updateStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    s.ecosystem,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )
                Text(
                    s.ecosystemBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface
                )
                Text(
                    s.nativeEngine.format(NativeBridge.version()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface
                )
            }
        }

        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.surfaceContainer
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    s.aaTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )
                Text(
                    s.aaBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface
                )
            }
        }
    }
}


@Composable
private fun MemoryAction(
    label: String,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    MorphButton(
        modifier = modifier.height(52.dp),
        containerColor = container,
        contentColor = content,
        onClick = onClick
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

object ExpressionEvaluator {
    fun evaluate(expr: String, degreeMode: Boolean): Double {
        val normalized = expr
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("π", "pi")
            .replace(" ", "")
        return Parser(normalized, degreeMode).parse()
    }

    private class Parser(val s: String, val degreeMode: Boolean) {
        var pos = 0
        fun peek(): Char = if (pos < s.length) s[pos] else '\u0000'
        fun next(): Char = if (pos < s.length) s[pos++] else '\u0000'

        fun parse(): Double {
            val v = expr()
            if (pos < s.length) throw IllegalArgumentException("Ошибка: ${s.substring(pos)}")
            return v
        }

        fun expr(): Double {
            var v = term()
            while (true) when (peek()) {
                '+' -> { next(); v += term() }
                '-' -> { next(); v -= term() }
                else -> return v
            }
        }

        fun term(): Double {
            var v = factor()
            while (true) when (peek()) {
                '*' -> { next(); v *= factor() }
                '/' -> {
                    next()
                    val d = factor()
                    if (d == 0.0) throw IllegalArgumentException("Деление на 0")
                    v /= d
                }
                else -> return v
            }
        }

        fun factor(): Double {
            when (peek()) {
                '+' -> { next(); return factor() }
                '-' -> { next(); return -factor() }
            }
            val base = postfix()
            if (peek() == '^') { next(); val exp = factor(); return Math.pow(base, exp) }
            return base
        }

        fun postfix(): Double {
            var v = primary()
            while (peek() == '!') { next(); v = factorial(v) }
            if (peek() == '%') { next(); v /= 100.0 }
            return v
        }

        fun primary(): Double {
            when (val c = peek()) {
                '(' -> {
                    next()
                    val v = expr()
                    if (next() != ')') throw IllegalArgumentException("Не хватает )")
                    return v
                }
                '√' -> {
                    next()
                    if (peek() == '(') {
                        next()
                        val v = expr()
                        if (next() != ')') throw IllegalArgumentException("Не хватает )")
                        return Math.sqrt(v)
                    }
                    return Math.sqrt(factor())
                }
                'p' -> { next(); next(); return Math.PI }
                else -> {
                    if (c.isDigit() || c == '.') return number()
                    if (c.isLetter()) return word()
                    throw IllegalArgumentException("Символ: $c")
                }
            }
        }

        fun number(): Double {
            val start = pos
            while (peek().isDigit() || peek() == '.') next()
            return s.substring(start, pos).toDouble()
        }

        fun word(): Double {
            val start = pos
            while (peek().isLetter()) next()
            val w = s.substring(start, pos).lowercase()
            if (peek() == '(') {
                next()
                val v = expr()
                if (next() != ')') throw IllegalArgumentException("Не хватает )")
                return when (w) {
                    "sin" -> Math.sin(toRad(v))
                    "cos" -> Math.cos(toRad(v))
                    "tan" -> Math.tan(toRad(v))
                    "asin" -> fromRad(Math.asin(v))
                    "acos" -> fromRad(Math.acos(v))
                    "atan" -> fromRad(Math.atan(v))
                    "ln" -> Math.log(v)
                    "log" -> Math.log10(v)
                    "sqrt" -> Math.sqrt(v)
                    "abs" -> Math.abs(v)
                    else -> throw IllegalArgumentException("Функция: $w")
                }
            } else {
                return when (w) {
                    "pi" -> Math.PI
                    "e" -> Math.E
                    else -> throw IllegalArgumentException("Слово: $w")
                }
            }
        }

        fun toRad(v: Double): Double = if (degreeMode) Math.toRadians(v) else v
        fun fromRad(v: Double): Double = if (degreeMode) Math.toDegrees(v) else v

        fun factorial(x: Double): Double {
            if (x < 0 || x != Math.floor(x) || x > 170)
                throw IllegalArgumentException("Факториал: только целые 0..170")
            var r = 1.0
            var n = x.toInt()
            while (n > 1) { r *= n; n-- }
            return r
        }
    }
}