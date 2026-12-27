package com.diligent.btcsignal;

import android.app.DatePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private static final String NTFY_TOPIC = "diligent_studio";
    private static final long EXPIRY_WINDOW_MS = 30 * 60 * 1000L;
    private static final String PREFS_NAME = "DiligentSignalsCache";
    private static final String KEY_SAVED_MSGS = "saved_ntfy_messages";

    static class Candle {
        long openTime;
        double high;
        double low;
        Candle(long openTime, double high, double low) {
            this.openTime = openTime;
            this.high = high;
            this.low = low;
        }
    }

    static class SignalCardItem {
        String pair;
        String badgeText;
        String headerText;
        String pricesText;
        String status;
        long timestampMs;
        double netPipsImpact;
        String entryStr;
        String slStr;
        String tp1Str;
        String tp2Str;
        boolean isPlaceholder;

        SignalCardItem(String pair, String badgeText, String headerText, String pricesText,
                       String status, long timestampMs, double netPipsImpact,
                       String entryStr, String slStr, String tp1Str, String tp2Str, boolean isPlaceholder) {
            this.pair = pair;
            this.badgeText = badgeText;
            this.headerText = headerText;
            this.pricesText = pricesText;
            this.status = status;
            this.timestampMs = timestampMs;
            this.netPipsImpact = netPipsImpact;
            this.entryStr = entryStr;
            this.slStr = slStr;
            this.tp1Str = tp1Str;
            this.tp2Str = tp2Str;
            this.isPlaceholder = isPlaceholder;
        }
    }

    private final ArrayList<SignalCardItem> allSignals = new ArrayList<>();
    private final ArrayList<SignalCardItem> visibleSignals = new ArrayList<>();
    private ArrayAdapter<SignalCardItem> adapter;

    private TextView tvStatus, tvNetPipsSummary;
    private Button tabLive, tabHistory, btnStartDate, btnEndDate;
    private Button btnPairAll, btnPairBtc, btnPairXau;
    private LinearLayout layoutDateFilter;

    private boolean isHistoryTab = false;
    private String selectedPair = "ALL";
    private Long filterStartMs = null;
    private Long filterEndMs = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        tvNetPipsSummary = findViewById(R.id.tvNetPipsSummary);
        tabLive = findViewById(R.id.tabLive);
        tabHistory = findViewById(R.id.tabHistory);
        btnPairAll = findViewById(R.id.btnPairAll);
        btnPairBtc = findViewById(R.id.btnPairBtc);
        btnPairXau = findViewById(R.id.btnPairXau);
        layoutDateFilter = findViewById(R.id.layoutDateFilter);
        btnStartDate = findViewById(R.id.btnStartDate);
        btnEndDate = findViewById(R.id.btnEndDate);
        Button btnClearDates = findViewById(R.id.btnClearDates);
        Button btnRefresh = findViewById(R.id.btnRefresh);
        ListView listView = findViewById(R.id.listViewSignals);

        adapter = new ArrayAdapter<SignalCardItem>(this, R.layout.item_signal, visibleSignals) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                if (convertView == null) {
                    convertView = LayoutInflater.from(getContext()).inflate(R.layout.item_signal, parent, false);
                }

                SignalCardItem item = getItem(position);
                TextView tvBadge = convertView.findViewById(R.id.tvBadge);
                TextView tvHeader = convertView.findViewById(R.id.tvHeader);
                TextView tvPrices = convertView.findViewById(R.id.tvPrices);
                LinearLayout layoutCopy = convertView.findViewById(R.id.layoutCopyButtons);
                Button btnCopyEntry = convertView.findViewById(R.id.btnCopyEntry);
                Button btnCopySl = convertView.findViewById(R.id.btnCopySl);
                Button btnCopyTp1 = convertView.findViewById(R.id.btnCopyTp1);
                Button btnCopyTp2 = convertView.findViewById(R.id.btnCopyTp2);

                if (item != null) {
                    tvBadge.setText(item.badgeText);
                    tvHeader.setText(item.headerText);
                    tvPrices.setText(item.pricesText);

                    switch (item.status) {
                        case "TP2_COMPLETED":
                        case "TP1_COMPLETED":
                            tvBadge.setTextColor(Color.parseColor("#34D399"));
                            break;
                        case "SL_HIT":
                            tvBadge.setTextColor(Color.parseColor("#F87171"));
                            break;
                        case "ACTIVE":
                            tvBadge.setTextColor(Color.parseColor("#60A5FA"));
                            break;
                        case "CANCELLED":
                            tvBadge.setTextColor(Color.parseColor("#94A3B8"));
                            break;
                        default:
                            tvBadge.setTextColor(Color.parseColor("#FBBF24"));
                            break;
                    }

                    if (item.isPlaceholder) {
                        layoutCopy.setVisibility(View.GONE);
                    } else {
                        layoutCopy.setVisibility(View.VISIBLE);
                        btnCopyEntry.setText("Entry: " + item.entryStr);
                        btnCopySl.setText("SL: " + item.slStr);
                        btnCopyTp1.setText("TP1: " + item.tp1Str);
                        btnCopyTp2.setText("TP2: " + item.tp2Str);

                        btnCopyEntry.setOnClickListener(v -> copyToClipboard("MT5 Entry", item.entryStr));
                        btnCopySl.setOnClickListener(v -> copyToClipboard("MT5 SL", item.slStr));
                        btnCopyTp1.setOnClickListener(v -> copyToClipboard("MT5 TP1", item.tp1Str));
                        btnCopyTp2.setOnClickListener(v -> copyToClipboard("MT5 TP2", item.tp2Str));
                    }
                }
                return convertView;
            }
        };
        listView.setAdapter(adapter);

        tabLive.setOnClickListener(v -> switchTab(false));
        tabHistory.setOnClickListener(v -> switchTab(true));

        btnPairAll.setOnClickListener(v -> selectPair("ALL"));
        btnPairBtc.setOnClickListener(v -> selectPair("BTCUSD"));
        btnPairXau.setOnClickListener(v -> selectPair("XAUUSD"));

        btnStartDate.setOnClickListener(v -> showDatePicker(true));
        btnEndDate.setOnClickListener(v -> showDatePicker(false));
        btnClearDates.setOnClickListener(v -> {
            filterStartMs = null;
            filterEndMs = null;
            btnStartDate.setText("From: Any");
            btnEndDate.setText("To: Any");
            renderCurrentView();
        });

        btnRefresh.setOnClickListener(v -> fetchAndVerifyAllStreams());
        fetchAndVerifyAllStreams();
    }

    private void copyToClipboard(String label, String value) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = ClipData.newPlainText(label, value);
        if (clipboard != null) {
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, "Copied " + label + ": " + value, Toast.LENGTH_SHORT).show();
        }
    }

    private void selectPair(String pair) {
        selectedPair = pair;
        btnPairAll.setBackgroundColor(Color.parseColor("ALL".equals(pair) ? "#0284C7" : "#1E293B"));
        btnPairBtc.setBackgroundColor(Color.parseColor("BTCUSD".equals(pair) ? "#0284C7" : "#1E293B"));
        btnPairXau.setBackgroundColor(Color.parseColor("XAUUSD".equals(pair) ? "#0284C7" : "#1E293B"));
        renderCurrentView();
    }

    private void switchTab(boolean showHistory) {
        isHistoryTab = showHistory;
        if (isHistoryTab) {
            tabHistory.setBackgroundColor(Color.parseColor("#2563EB"));
            tabHistory.setTextColor(Color.WHITE);
            tabLive.setBackgroundColor(Color.parseColor("#334155"));
            tabLive.setTextColor(Color.parseColor("#CBD5E1"));
            layoutDateFilter.setVisibility(View.VISIBLE);
            tvNetPipsSummary.setVisibility(View.VISIBLE);
        } else {
            tabLive.setBackgroundColor(Color.parseColor("#2563EB"));
            tabLive.setTextColor(Color.WHITE);
            tabHistory.setBackgroundColor(Color.parseColor("#334155"));
            tabHistory.setTextColor(Color.parseColor("#CBD5E1"));
            layoutDateFilter.setVisibility(View.GONE);
            tvNetPipsSummary.setVisibility(View.GONE);
        }
        renderCurrentView();
    }

    private void showDatePicker(boolean isStartDate) {
        Calendar cal = Calendar.getInstance();
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            Calendar selected = Calendar.getInstance();
            if (isStartDate) {
                selected.set(year, month, dayOfMonth, 0, 0, 0);
                selected.set(Calendar.MILLISECOND, 0);
                filterStartMs = selected.getTimeInMillis();
                btnStartDate.setText("From: " + dayOfMonth + "/" + (month + 1));
            } else {
                selected.set(year, month, dayOfMonth, 23, 59, 59);
                selected.set(Calendar.MILLISECOND, 999);
                filterEndMs = selected.getTimeInMillis();
                btnEndDate.setText("To: " + dayOfMonth + "/" + (month + 1));
            }
            renderCurrentView();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void renderCurrentView() {
        visibleSignals.clear();
        int activeCount = 0, pendingCount = 0;
        int tpCount = 0, slCount = 0, cancelledCount = 0;
        double netTotalPips = 0.0;

        for (SignalCardItem item : allSignals) {
            if (!"ALL".equals(selectedPair) && !selectedPair.equals(item.pair)) continue;

            boolean isLive = "ACTIVE".equals(item.status) || "PENDING".equals(item.status);

            if (!isHistoryTab) {
                if (isLive) {
                    visibleSignals.add(item);
                    if ("ACTIVE".equals(item.status)) activeCount++;
                    else pendingCount++;
                }
            } else {
                if (!isLive) {
                    if (filterStartMs != null && item.timestampMs < filterStartMs) continue;
                    if (filterEndMs != null && item.timestampMs > filterEndMs) continue;

                    visibleSignals.add(item);
                    netTotalPips += item.netPipsImpact;
                    if ("TP1_COMPLETED".equals(item.status) || "TP2_COMPLETED".equals(item.status)) tpCount++;
                    else if ("SL_HIT".equals(item.status)) slCount++;
                    else if ("CANCELLED".equals(item.status)) cancelledCount++;
                }
            }
        }

        if (!isHistoryTab) {
            if (visibleSignals.isEmpty()) {
                visibleSignals.add(new SignalCardItem("ALL", "[NO LIVE SIGNALS]", "No concurrent Active or Pending orders right now.", "Tap HISTORY to view past concluded trades.", "CANCELLED", 0, 0, "", "", "", "", true));
                tvStatus.setText("Simultaneous Live Orders: 0");
            } else {
                tvStatus.setText("Running Simultaneously (" + visibleSignals.size() + "): " + activeCount + " Active  |  " + pendingCount + " Pending");
            }
        } else {
            double roundedNet = Math.round(netTotalPips * 10.0) / 10.0;
            int filledTrades = tpCount + slCount;
            double winRate = filledTrades > 0 ? Math.round((tpCount * 1000.0) / filledTrades) / 10.0 : 0.0;

            if (roundedNet >= 0) {
                tvNetPipsSummary.setText(String.format(Locale.US, "Net Result: +%.1f Pips   |   Win Rate: %.1f%%", roundedNet, winRate));
                tvNetPipsSummary.setTextColor(Color.parseColor("#34D399"));
            } else {
                tvNetPipsSummary.setText(String.format(Locale.US, "Net Result: %.1f Pips   |   Win Rate: %.1f%%", roundedNet, winRate));
                tvNetPipsSummary.setTextColor(Color.parseColor("#F87171"));
            }

            if (visibleSignals.isEmpty()) {
                visibleSignals.add(new SignalCardItem("ALL", "[EMPTY HISTORY]", "No concluded trades in this filter/date range.", "Tap Reset to view all dates.", "CANCELLED", 0, 0, "", "", "", "", true));
                tvStatus.setText("History: 0 concluded trades");
            } else {
                tvStatus.setText("History (" + visibleSignals.size() + "): " + tpCount + " TP  |  " + slCount + " SL  |  " + cancelledCount + " Cancelled");
            }
        }
        adapter.notifyDataSetChanged();
    }

    private String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", "Mozilla/5.0");
        conn.setConnectTimeout(12000);
        conn.setReadTimeout(12000);
        BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            sb.append(line).append("\n");
        }
        reader.close();
        conn.disconnect();
        return sb.toString();
    }

    private String fetchNtfyWithRetryAndCache() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String cached = prefs.getString(KEY_SAVED_MSGS, "");

        String fresh = null;
        String[] ntfyUrls = new String[] {
            "https://ntfy.sh/" + NTFY_TOPIC + "/json?poll=1",
            "https://ntfy.sh/" + NTFY_TOPIC + "/json?poll=1&since=12h"
        };

        for (int attempt = 0; attempt < 3; attempt++) {
            for (String u : ntfyUrls) {
                try {
                    fresh = httpGet(u);
                    if (fresh != null && !fresh.trim().isEmpty()) break;
                } catch (Exception ignored) {}
            }
            if (fresh != null && !fresh.trim().isEmpty()) break;
            try { Thread.sleep(800); } catch (InterruptedException ignored2) {}
        }

        LinkedHashMap<String, String> mergedMap = new LinkedHashMap<>();
        String combined = (cached + "\n" + (fresh != null ? fresh : "")).trim();
        for (String line : combined.split("\n")) {
            if (line.trim().isEmpty()) continue;
            try {
                JSONObject obj = new JSONObject(line);
                if ("message".equals(obj.optString("event"))) {
                    String msgId = obj.optString("id", line);
                    mergedMap.put(msgId, line);
                }
            } catch (Exception ignored) {}
        }

        StringBuilder savedBuilder = new StringBuilder();
        for (Map.Entry<String, String> entry : mergedMap.entrySet()) {
            savedBuilder.append(entry.getValue()).append("\n");
        }
        String finalJsonLines = savedBuilder.toString();
        if (!finalJsonLines.isEmpty()) {
            prefs.edit().putString(KEY_SAVED_MSGS, finalJsonLines).apply();
        }
        return finalJsonLines;
    }

    private List<Candle> fetchCandles(String pair) {
        String sym = "XAUUSD".equals(pair) ? "PAXGUSDT" : "BTCUSDT";
        List<Candle> candles = new ArrayList<>();

        try {
            String bybitUrl = "https://api.bybit.com/v5/market/kline?category=spot&symbol=" + sym + "&interval=1&limit=1000";
            String raw = httpGet(bybitUrl);
            if (raw != null && raw.contains("\"list\"")) {
                JSONObject root = new JSONObject(raw);
                JSONArray list = root.getJSONObject("result").getJSONArray("list");
                for (int i = list.length() - 1; i >= 0; i--) {
                    JSONArray k = list.getJSONArray(i);
                    candles.add(new Candle(Long.parseLong(k.getString(0)), Double.parseDouble(k.getString(2)), Double.parseDouble(k.getString(3))));
                }
                if (!candles.isEmpty()) return candles;
            }
        } catch (Exception ignored) {}

        try {
            long nowSec = System.currentTimeMillis() / 1000L;
            long startSec = nowSec - (1000 * 60);
            String kucoinSym = "XAUUSD".equals(pair) ? "PAXG-USDT" : "BTC-USDT";
            String kucoinUrl = "https://api.kucoin.com/api/v1/market/candles?type=1min&symbol=" + kucoinSym + "&startAt=" + startSec + "&endAt=" + nowSec;
            String raw = httpGet(kucoinUrl);
            if (raw != null && raw.contains("\"data\"")) {
                JSONObject root = new JSONObject(raw);
                JSONArray list = root.getJSONArray("data");
                for (int i = list.length() - 1; i >= 0; i--) {
                    JSONArray k = list.getJSONArray(i);
                    candles.add(new Candle(Long.parseLong(k.getString(0)) * 1000L, Double.parseDouble(k.getString(3)), Double.parseDouble(k.getString(4))));
                }
                if (!candles.isEmpty()) return candles;
            }
        } catch (Exception ignored) {}

        String[] endpoints = new String[] {
            "https://api.binance.com/api/v3/klines?symbol=" + sym + "&interval=1m&limit=1000",
            "https://api1.binance.com/api/v3/klines?symbol=" + sym + "&interval=1m&limit=1000",
            "https://data-api.binance.vision/api/v3/klines?symbol=" + sym + "&interval=1m&limit=1000"
        };
        for (String url : endpoints) {
            try {
                String raw = httpGet(url);
                if (raw != null && raw.startsWith("[")) {
                    JSONArray arr = new JSONArray(raw);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONArray k = arr.getJSONArray(i);
                        candles.add(new Candle(k.getLong(0), k.getDouble(2), k.getDouble(3)));
                    }
                    if (!candles.isEmpty()) return candles;
                }
            } catch (Exception ignored) {}
        }

        return candles;
    }

    private String evaluateLifecycle(String type, double entry, double sl, double tp1, double tp2, long createdMs, List<Candle> candles) {
        boolean isBuy = type.startsWith("BUY");
        boolean triggered = false;
        boolean hitTp1 = false;
        long nowMs = System.currentTimeMillis();

        for (Candle c : candles) {
            if (c.openTime + 60000L < createdMs) continue;

            if (!triggered) {
                if (c.openTime - createdMs > EXPIRY_WINDOW_MS) return "CANCELLED";
                if (c.low <= entry && c.high >= entry) triggered = true;
            }

            if (triggered) {
                if (isBuy) {
                    if (c.high >= tp2) return "TP2_COMPLETED";
                    if (c.high >= tp1) hitTp1 = true;
                    if (c.low <= sl) return hitTp1 ? "TP1_COMPLETED" : "SL_HIT";
                } else {
                    if (c.low <= tp2) return "TP2_COMPLETED";
                    if (c.low <= tp1) hitTp1 = true;
                    if (c.high >= sl) return hitTp1 ? "TP1_COMPLETED" : "SL_HIT";
                }
            }
        }

        if (!triggered) return (nowMs - createdMs > EXPIRY_WINDOW_MS) ? "CANCELLED" : "PENDING";
        return "ACTIVE";
    }

    private void fetchAndVerifyAllStreams() {
        tvStatus.setText("Auditing simultaneous BTCUSD & XAUUSD signals...");
        new Thread(() -> {
            try {
                List<Candle> btcCandles = fetchCandles("BTCUSD");
                List<Candle> xauCandles = fetchCandles("XAUUSD");

                String ntfyRaw = fetchNtfyWithRetryAndCache();
                String[] lines = ntfyRaw.split("\n");
                ArrayList<SignalCardItem> results = new ArrayList<>();

                for (String line : lines) {
                    if (line.trim().isEmpty()) continue;
                    JSONObject obj = new JSONObject(line);
                    if (!"message".equals(obj.optString("event"))) continue;

                    String msg = obj.optString("message");
                    if (!msg.contains("TYPE:") || !msg.contains("ENTRY:")) continue;

                    String id = "------", pair = "BTCUSD", tf = "5M", type = "";
                    double entry = 0, sl = 0, tp1 = 0, tp2 = 0, pips1 = 0, pips2 = 0;
                    long ts = obj.optLong("time") * 1000L;

                    for (String part : msg.split("\n")) {
                        if (part.startsWith("ID:")) id = part.substring(3).trim();
                        else if (part.startsWith("PAIR:")) pair = part.substring(5).trim();
                        else if (part.startsWith("TF:")) tf = part.substring(3).trim();
                        else if (part.startsWith("TYPE:")) type = part.substring(5).trim();
                        else if (part.startsWith("ENTRY:")) entry = Double.parseDouble(part.substring(6).trim());
                        else if (part.startsWith("SL:")) sl = Double.parseDouble(part.substring(3).trim());
                        else if (part.startsWith("TP1:")) tp1 = Double.parseDouble(part.substring(4).trim());
                        else if (part.startsWith("TP2:")) tp2 = Double.parseDouble(part.substring(4).trim());
                        else if (part.startsWith("TP:")) { tp1 = Double.parseDouble(part.substring(3).trim()); tp2 = tp1; }
                        else if (part.startsWith("PIPS1:")) pips1 = Double.parseDouble(part.substring(6).trim());
                        else if (part.startsWith("PIPS2:")) pips2 = Double.parseDouble(part.substring(6).trim());
                        else if (part.startsWith("PIPS:")) { pips1 = Double.parseDouble(part.substring(5).trim()); pips2 = pips1; }
                        else if (part.startsWith("TS:")) ts = Long.parseLong(part.substring(3).trim());
                    }

                    double defaultMult = "XAUUSD".equals(pair) ? 10.0 : 1.0;
                    double tpDiff = Math.abs(tp1 - entry);
                    double multiplier = (tpDiff > 0 && pips1 > 0) ? Math.round(pips1 / tpDiff) : defaultMult;
                    if (multiplier < 1.0) multiplier = defaultMult;

                    double slPips = Math.round(Math.abs(entry - sl) * multiplier * 10.0) / 10.0;
                    List<Candle> targetCandles = "XAUUSD".equals(pair) ? xauCandles : btcCandles;
                    String status = evaluateLifecycle(type, entry, sl, tp1, tp2, ts, targetCandles);

                    String badge;
                    double netImpact = 0.0;
                    switch (status) {
                        case "TP2_COMPLETED":
                            badge = "[TP2 FULL TARGET HIT: +" + pips2 + " Pips]";
                            netImpact = pips2;
                            break;
                        case "TP1_COMPLETED":
                            badge = "[TP1 HIT: +" + pips1 + " Pips]";
                            netImpact = pips1;
                            break;
                        case "SL_HIT":
                            badge = "[SL HIT: -" + slPips + " Pips]";
                            netImpact = -slPips;
                            break;
                        case "CANCELLED":
                            badge = "[CANCELLED - OUTDATED (0.0 Pips)]";
                            netImpact = 0.0;
                            break;
                        case "ACTIVE":
                            badge = "[ACTIVE - ORDER RUNNING]";
                            break;
                        default:
                            badge = "[PENDING - WAITING FOR ENTRY]";
                            break;
                    }

                    String timeStr = new SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(new Date(ts));
                    String headerText = "#" + id + "  |  " + pair + " (" + tf + ")  |  " + type + "  (" + timeStr + ")";
                    String pricesText = "Entry: " + entry + "  |  SL: " + sl + " (-" + slPips + "p)\n"
                            + "TP1: " + tp1 + " (+" + pips1 + "p)  |  TP2: " + tp2 + " (+" + pips2 + "p)";

                    results.add(new SignalCardItem(
                            pair, badge, headerText, pricesText, status, ts, netImpact,
                            String.valueOf(entry), String.valueOf(sl), String.valueOf(tp1), String.valueOf(tp2), false
                    ));
                }

                Collections.reverse(results);

                runOnUiThread(() -> {
                    if (!results.isEmpty() || allSignals.isEmpty()) {
                        allSignals.clear();
                        allSignals.addAll(results);
                    }
                    renderCurrentView();
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (allSignals.isEmpty()) {
                        tvStatus.setText("Sync error: " + e.getMessage());
                    } else {
                        renderCurrentView();
                    }
                });
            }
        }).start();
    }
}
