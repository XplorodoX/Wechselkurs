package com.example.wechselkurs
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.AnnotatedString
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Currency
import com.example.wechselkurs.ui.theme.WechselkursTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WechselkursTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    WechselkursRechnerUI(Modifier.padding(innerPadding))
                }
            }
        }
    }
}


@Composable
fun WechselkursRechnerUI(modifier: Modifier = Modifier) {
    var betrag by remember { mutableStateOf("") }
    var quellWaehrung by remember { mutableStateOf("EUR") }
    var zielWaehrung by remember { mutableStateOf("USD") }
    var rateInfo by remember { mutableStateOf<RateInfo?>(null) }
    var ergebnis by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val history = remember { mutableStateListOf<Conversion>() }
    val favorites = remember { mutableStateListOf<String>() }

    val waehrungen = listOf("EUR", "USD", "GBP", "CHF", "JPY", "CZK")

    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Wechselkursrechner", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = betrag,
            onValueChange = { betrag = sanitizeAmountInput(it) },
            label = { Text("Betrag") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = { focusManager.clearFocus() }
            )
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            DropdownMenuBox(
                label = "Von",
                selected = quellWaehrung,
                options = waehrungen,
                favorites = favorites,
                onSelected = { quellWaehrung = it },
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val tmp = quellWaehrung
                    quellWaehrung = zielWaehrung
                    zielWaehrung = tmp
                    ergebnis = ""
                    rateInfo = null
                    if (betrag.isNotBlank() && !isLoading) {
                        error = null
                        isLoading = true
                        scope.launch {
                            try {
                                val info = withContext(Dispatchers.IO) {
                                    fetchWechselkurs(quellWaehrung, zielWaehrung)
                                }
                                rateInfo = info
                                val betragDouble = betrag.replace(",", ".").toDoubleOrNull()
                                if (betragDouble != null) {
                                    val zielBetrag = betragDouble * info.rate
                                    val betragFmt = formatCurrency(betragDouble, quellWaehrung)
                                    val zielFmt = formatCurrency(zielBetrag, zielWaehrung)
                                    ergebnis = "$betragFmt → $zielFmt"
                                    history.add(0, Conversion(System.currentTimeMillis(), quellWaehrung, zielWaehrung, betragDouble, info.rate, zielBetrag))
                                    while (history.size > 5) history.removeAt(history.lastIndex)
                                } else {
                                    error = "Ungültiger Betrag"
                                }
                            } catch (e: Exception) {
                                error = e.message ?: "Unbekannter Fehler beim Abrufen"
                            } finally {
                                isLoading = false
                            }
                        }
                    }
                },
                enabled = !isLoading
            ) { Text("⇄") }

            DropdownMenuBox(
                label = "Nach",
                selected = zielWaehrung,
                options = waehrungen,
                favorites = favorites,
                onSelected = { zielWaehrung = it },
                modifier = Modifier.weight(1f)
            )
        }
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                error = null
                isLoading = true
                ergebnis = ""
                rateInfo = null
                scope.launch {
                    try {
                        val info = withContext(Dispatchers.IO) {
                            fetchWechselkurs(quellWaehrung, zielWaehrung)
                        }
                        rateInfo = info
                        val betragDouble = betrag.replace(",", ".").toDoubleOrNull()
                        if (betragDouble != null) {
                            val zielBetrag = betragDouble * info.rate
                            val betragFmt = formatCurrency(betragDouble, quellWaehrung)
                            val zielFmt = formatCurrency(zielBetrag, zielWaehrung)
                            ergebnis = "$betragFmt → $zielFmt"
                            // add to history (max 5)
                            history.add(0, Conversion(System.currentTimeMillis(), quellWaehrung, zielWaehrung, betragDouble, info.rate, zielBetrag))
                            while (history.size > 5) history.removeAt(history.lastIndex)
                        } else {
                            error = "Ungültiger Betrag"
                        }
                    } catch (e: Exception) {
                        error = e.message ?: "Unbekannter Fehler beim Abrufen"
                    } finally {
                        isLoading = false
                    }
                }
            },
            enabled = !isLoading && betrag.isNotBlank()
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Lädt...")
            } else {
                Text("Kurs abrufen")
            }
        }
        if (rateInfo != null && ergebnis.isNotBlank()) {
            ResultCard(
                title = "Ergebnis",
                result = ergebnis,
                subtitle = "Kurs: 1 $quellWaehrung = ${formatCurrency(rateInfo!!.rate, zielWaehrung)}",
                footer = listOfNotNull(
                    rateInfo!!.date?.let { "Stand: $it" },
                    "Quelle: ${rateInfo!!.provider}"
                ).joinToString("  •  "),
                onCopy = {
                    val text = "${ergebnis} (Kurs: 1 $quellWaehrung = ${formatCurrency(rateInfo!!.rate, zielWaehrung)}; ${rateInfo!!.provider}${rateInfo!!.date?.let { ", $it" } ?: ""})"
                    clipboard.setText(AnnotatedString(text))
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onShare = {
                    val text = "${ergebnis}\nKurs: 1 $quellWaehrung = ${formatCurrency(rateInfo!!.rate, zielWaehrung)}\nQuelle: ${rateInfo!!.provider}${rateInfo!!.date?.let { " ($it)" } ?: ""}"
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Ergebnis teilen"))
                }
            )
        }
        if (history.isNotEmpty()) {
            Text("Verlauf", style = MaterialTheme.typography.titleMedium)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(history) { item ->
                    HistoryItemRow(item)
                }
            }
        }
        if (error != null) {
            Text("Fehler: $error", color = MaterialTheme.colorScheme.error)
        }
    }
}

data class Conversion(
    val timestamp: Long,
    val from: String,
    val to: String,
    val amount: Double,
    val rate: Double,
    val result: Double
)

@Composable
private fun HistoryItemRow(item: Conversion) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val amountFmt = formatCurrency(item.amount, item.from)
            val resultFmt = formatCurrency(item.result, item.to)
            Text("$amountFmt → $resultFmt", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Kurs: 1 ${item.from} = ${formatCurrency(item.rate, item.to)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                formatShortDateTime(item.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatShortDateTime(ts: Long): String {
    return try {
        val df = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        df.format(Date(ts))
    } catch (_: Exception) {
        ""
    }
}

// --- Netzwerk & Parsing ---
private fun httpGet(urlStr: String, connectTimeoutMs: Int = 8000, readTimeoutMs: Int = 8000): String {
    val url = URL(urlStr)
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = connectTimeoutMs
        readTimeout = readTimeoutMs
        setRequestProperty("User-Agent", "WechselkursApp/1.0")
    }
    conn.inputStream.bufferedReader().use { reader ->
        return reader.readText()
    }
}

data class RateInfo(val rate: Double, val date: String?, val provider: String)

private fun fetchWechselkurs(from: String, to: String): RateInfo {
    if (from.equals(to, ignoreCase = true)) return RateInfo(1.0, null, "lokal")

    // 1) Versuch: exchangerate.host
    try {
        val resp = httpGet("https://api.exchangerate.host/convert?from=${from}&to=${to}&amount=1")
        val json = JSONObject(resp)
        val success = json.optBoolean("success", true)
        if (success) {
            val info = json.optJSONObject("info")
            if (info != null && info.has("rate")) {
                return RateInfo(info.getDouble("rate"), json.optString("date", null), "exchangerate.host")
            }
            // Alternativ: result / amount
            val result = json.optDouble("result", Double.NaN)
            val amount = json.optJSONObject("query")?.optDouble("amount", 1.0) ?: 1.0
            if (!result.isNaN() && amount != 0.0) {
                return RateInfo(result / amount, json.optString("date", null), "exchangerate.host")
            }
        } else {
            val errMsg = json.optJSONObject("error")?.optString("type")
            // Bei Fehler: auf nächste API fallen
        }
    } catch (_: Exception) {
        // Fallback
    }

    // 2) Fallback: Frankfurter API (EZB), kein Key nötig
    val resp2 = httpGet("https://api.frankfurter.app/latest?from=${from}&to=${to}")
    val json2 = JSONObject(resp2)
    val rates = json2.optJSONObject("rates")
    if (rates != null && rates.has(to)) {
        return RateInfo(rates.getDouble(to), json2.optString("date", null), "frankfurter.app")
    }

    throw IllegalStateException("Kein Wechselkurs gefunden für ${from}->${to}.")
}

private fun sanitizeAmountInput(raw: String): String {
    if (raw.isEmpty()) return ""
    // unify decimal separator to '.' for internal representation
    var s = raw.replace(',', '.')
    // allow only digits and one '.'
    val sb = StringBuilder()
    var dotSeen = false
    for (ch in s) {
        if (ch.isDigit()) {
            sb.append(ch)
        } else if (ch == '.') {
            if (!dotSeen) {
                sb.append(ch)
                dotSeen = true
            }
        }
    }
    s = sb.toString()
    // strip leading zeros except when like "0." or "0"
    s = s.trimStart('0')
    if (s.startsWith('.')) s = "0$s"
    if (s.isEmpty()) s = "0"
    // optional: limit to 2 decimals
    val dotIdx = s.indexOf('.')
    if (dotIdx >= 0 && s.length > dotIdx + 3) {
        s = s.substring(0, dotIdx + 3)
    }
    return s
}

@Composable
fun DropdownMenuBox(
    label: String,
    selected: String,
    options: List<String>,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    favorites: List<String> = emptyList()
) {
    var expanded by remember { mutableStateOf(false) }
    val displayOptions = remember(options, favorites) {
        val favSet = favorites.toSet()
        val favs = options.filter { it in favSet }
        val rest = options.filter { it !in favSet }
        favs + rest
    }
    Box(modifier = modifier) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: $selected")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            displayOptions.forEach { option ->
                DropdownMenuItem(
                    text = { Text(if (favorites.contains(option)) "★ $option" else option) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ResultCard(
    title: String,
    result: String,
    subtitle: String,
    footer: String? = null,
    onCopy: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(result, style = MaterialTheme.typography.headlineSmall)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!footer.isNullOrBlank()) {
                Text(footer, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onCopy != null || onShare != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (onCopy != null) {
                        TextButton(onClick = onCopy) { Text("Kopieren") }
                    }
                    if (onShare != null) {
                        TextButton(onClick = onShare) { Text("Teilen") }
                    }
                }
            }
        }
    }
}

private fun formatCurrency(amount: Double, code: String): String {
    return try {
        val nf = NumberFormat.getCurrencyInstance().apply {
            currency = Currency.getInstance(code)
            maximumFractionDigits = when (code.uppercase()) {
                "JPY" -> 0
                else -> 2
            }
        }
        nf.format(amount)
    } catch (_: Exception) {
        String.format("%.2f %s", amount, code)
    }
}

@Preview(showBackground = true)
@Composable
fun WechselkursRechnerPreview() {
    WechselkursTheme {
        WechselkursRechnerUI()
    }
}