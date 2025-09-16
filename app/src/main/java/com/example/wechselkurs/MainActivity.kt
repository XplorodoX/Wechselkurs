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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
    var wechselkurs by remember { mutableStateOf<Double?>(null) }
    var ergebnis by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val history = remember { mutableStateListOf<Conversion>() }

    val waehrungen = listOf("EUR", "USD", "GBP", "CHF", "JPY", "CZK")

    val focusManager = LocalFocusManager.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Wechselkursrechner", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = betrag,
            onValueChange = { betrag = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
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
                onSelected = { quellWaehrung = it },
                modifier = Modifier.weight(1f)
            )

            OutlinedButton(
                onClick = {
                    val tmp = quellWaehrung
                    quellWaehrung = zielWaehrung
                    zielWaehrung = tmp
                    ergebnis = ""
                    wechselkurs = null
                    if (betrag.isNotBlank() && !isLoading) {
                        error = null
                        isLoading = true
                        scope.launch {
                            try {
                                val rate = withContext(Dispatchers.IO) {
                                    fetchWechselkurs(quellWaehrung, zielWaehrung)
                                }
                                wechselkurs = rate
                                val betragDouble = betrag.replace(",", ".").toDoubleOrNull()
                                if (betragDouble != null) {
                                    val zielBetrag = betragDouble * rate
                                    val betragFmt = formatCurrency(betragDouble, quellWaehrung)
                                    val zielFmt = formatCurrency(zielBetrag, zielWaehrung)
                                    ergebnis = "$betragFmt → $zielFmt"
                                    // add to history (max 5)
                                    history.add(0, Conversion(System.currentTimeMillis(), quellWaehrung, zielWaehrung, betragDouble, rate, zielBetrag))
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
            ) {
                Text("⇄")
            }

            DropdownMenuBox(
                label = "Nach",
                selected = zielWaehrung,
                options = waehrungen,
                onSelected = { zielWaehrung = it },
                modifier = Modifier.weight(1f)
            )
        }
        Button(
            onClick = {
                error = null
                isLoading = true
                ergebnis = ""
                wechselkurs = null
                scope.launch {
                    try {
                        val rate = withContext(Dispatchers.IO) {
                            fetchWechselkurs(quellWaehrung, zielWaehrung)
                        }
                        wechselkurs = rate
                        val betragDouble = betrag.replace(",", ".").toDoubleOrNull()
                        if (betragDouble != null) {
                            val zielBetrag = betragDouble * rate
                            val betragFmt = formatCurrency(betragDouble, quellWaehrung)
                            val zielFmt = formatCurrency(zielBetrag, zielWaehrung)
                            ergebnis = "$betragFmt → $zielFmt"
                            // add to history (max 5)
                            history.add(0, Conversion(System.currentTimeMillis(), quellWaehrung, zielWaehrung, betragDouble, rate, zielBetrag))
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
        if (wechselkurs != null && ergebnis.isNotBlank()) {
            ResultCard(
                title = "Ergebnis",
                result = ergebnis,
                subtitle = "Kurs: 1 $quellWaehrung = ${formatCurrency(wechselkurs!!, zielWaehrung)}"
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

private fun fetchWechselkurs(from: String, to: String): Double {
    if (from.equals(to, ignoreCase = true)) return 1.0

    // 1) Versuch: exchangerate.host
    try {
        val resp = httpGet("https://api.exchangerate.host/convert?from=${from}&to=${to}&amount=1")
        val json = JSONObject(resp)
        val success = json.optBoolean("success", true)
        if (success) {
            val info = json.optJSONObject("info")
            if (info != null && info.has("rate")) {
                return info.getDouble("rate")
            }
            // Alternativ: result / amount
            val result = json.optDouble("result", Double.NaN)
            val amount = json.optJSONObject("query")?.optDouble("amount", 1.0) ?: 1.0
            if (!result.isNaN() && amount != 0.0) {
                return result / amount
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
        return rates.getDouble(to)
    }

    throw IllegalStateException("Kein Wechselkurs gefunden für ${from}->${to}.")
}

@Composable
fun DropdownMenuBox(label: String, selected: String, options: List<String>, onSelected: (String) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: $selected")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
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
private fun ResultCard(title: String, result: String, subtitle: String) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(result, style = MaterialTheme.typography.headlineSmall)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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