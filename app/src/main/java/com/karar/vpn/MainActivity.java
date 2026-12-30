package com.karar.vpn;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.net.Uri;
import java.util.regex.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.*;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.net.*;
import java.io.*;
import java.util.*;
import go.Seq;
import libv2ray.Libv2ray;

public class MainActivity extends Activity {

    LinearLayout layout, serverList;
    TextView status, engine;
    ArrayList<String> servers = new ArrayList<>();
    ArrayList<CheckBox> checks = new ArrayList<>();
    String pendingConfig;
    Spinner hostSpinner;
    final String[] hostOptions = {
        "adsassets.waze.com",
        "www.pubgmobile.com",
        "web.telegram.org"
    };
    final Handler autoHandler = new Handler(Looper.getMainLooper());
    final Runnable autoRefresh = new Runnable() {
        @Override public void run() {
            if (!isFinishing()) fetchServers();
            autoHandler.postDelayed(this, 600000L);
        }
    };
    static final int VPN_REQUEST = 7001;

    final String SOURCE =
    "https://raw.githubusercontent.com/mrdevmohamed/v2ray-configs/main/Splitted-By-Protocol/vless.txt";

    final String PREF = "karar_vpn_data";
    final String KEY = "servers";
    final String TIME = "last_update";

    int red = Color.rgb(235, 35, 45);
    int dark = Color.rgb(12, 12, 16);
    int panel = Color.rgb(28, 25, 31);

    int dp(int n) {
        return (int)(n * getResources().getDisplayMetrics().density);
    }

    GradientDrawable shape(int color, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(14));
        d.setStroke(dp(1), stroke);
        return d;
    }

    TextView text(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(Color.WHITE);
        t.setTextSize(size);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(12), dp(10), dp(12));
        return t;
    }

    Button button(String value) {
        Button b = new Button(this);
        b.setText(value);
        b.setTextColor(Color.WHITE);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setBackground(shape(red, red));
        return b;
    }

    void addSpace() {
        View v = new View(this);
        layout.addView(v, new LinearLayout.LayoutParams(
            1, dp(8)
        ));
    }

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        layout = new LinearLayout(this);
        layout.setOrientation(1);
        layout.setPadding(dp(16), dp(18), dp(16), dp(20));
        layout.setBackgroundColor(dark);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);

        TextView logo = text("☠ KARAR VPN ☠", 30);
        logo.setTextColor(red);
        logo.setTypeface(null, Typeface.BOLD);
        layout.addView(logo);

        TextView subtitle = text("نظام الاتصال الذكي VLESS", 15);
        layout.addView(subtitle);

        layout.addView(text("اختيار Host", 14));
        hostSpinner = new Spinner(this);
        ArrayAdapter<String> hostAdapter = new ArrayAdapter<>(
            this, android.R.layout.simple_spinner_item, hostOptions);
        hostAdapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item);
        hostSpinner.setAdapter(hostAdapter);
        layout.addView(hostSpinner);

        addSpace();

        status = text("الحالة: غير متصل", 17);
        status.setTextColor(Color.YELLOW);
        status.setBackground(shape(panel, red));
        layout.addView(status);

        engine = text("جاري فحص محرك Xray...", 13);
        layout.addView(engine);

        try {
            Seq.setContext(getApplicationContext());
            engine.setText("محرك Xray يعمل: " +
                Libv2ray.checkVersionX());
            engine.setTextColor(Color.GREEN);
        } catch (Throwable e) {
            engine.setText("خطأ بمحرك Xray: " + e.getMessage());
            engine.setTextColor(red);
        }

        addSpace();

        Button fetch = button("⟳  جلب وتحديث السيرفرات");
        layout.addView(fetch);

        Button copyAll = button("نسخ جميع السيرفرات");
        layout.addView(copyAll);

        Button copySelected = button("نسخ السيرفرات المحددة");
        layout.addView(copySelected);

        Button connectButton = button("اتصال بالسيرفر المحدد");
        layout.addView(connectButton);

        Button disconnectButton = button("فصل الاتصال");
        layout.addView(disconnectButton);

        addSpace();

        TextView heading = text("☠ قائمة السيرفرات ☠", 20);
        heading.setTextColor(red);
        heading.setTypeface(null, Typeface.BOLD);
        layout.addView(heading);

        serverList = new LinearLayout(this);
        serverList.setOrientation(1);
        layout.addView(serverList);

        loadSaved();

        fetch.setOnClickListener(v -> fetchServers());

        copyAll.setOnClickListener(v -> {
            if (servers.isEmpty()) {
                status.setText("لا توجد سيرفرات للنسخ");
                return;
            }
            copyText(joinServers(servers));
            status.setText("تم نسخ جميع السيرفرات");
        });

        copySelected.setOnClickListener(v -> {
            ArrayList<String> selected = new ArrayList<>();
            for (int i = 0; i < checks.size(); i++) {
                if (checks.get(i).isChecked()) {
                    selected.add(servers.get(i));
                }
            }

            if (selected.isEmpty()) {
                status.setText("حدد سيرفر واحد على الأقل");
                return;
            }

            copyText(joinServers(selected));
            status.setText("تم نسخ " + selected.size() + " سيرفر");
        });

        connectButton.setOnClickListener(v -> connectSelected());

        disconnectButton.setOnClickListener(v -> {
            stopService(new Intent(this, KararVpnService.class));
            status.setText("تم طلب فصل الاتصال");
        });

        long last = getSharedPreferences(PREF, 0)
            .getLong(TIME, 0);

        if (servers.isEmpty() ||
            System.currentTimeMillis() - last > 10L * 60 * 1000) {
            fetchServers();
        }
        autoHandler.postDelayed(autoRefresh, 600000L);
    }


    void connectSelected() {
        if (servers.isEmpty()) {
            status.setText("لا توجد سيرفرات");
            return;
        }

        String selected = null;

        for (int i = 0; i < checks.size(); i++) {
            if (checks.get(i).isChecked()) {
                selected = servers.get(i);
                break;
            }
        }

        if (selected == null) selected = servers.get(0);

        try {
            pendingConfig = VlessConfig.build(selected);

            Intent permission =
                android.net.VpnService.prepare(this);

            if (permission != null) {
                startActivityForResult(permission, VPN_REQUEST);
            } else {
                startVpnService();
            }

        } catch (Exception e) {
            status.setText("خطأ بالإعداد: " + e.getMessage());
        }
    }

    void startVpnService() {
        Intent intent = new Intent(this, KararVpnService.class);
        intent.setAction(KararVpnService.ACTION_CONNECT);
        intent.putExtra(KararVpnService.EXTRA_CONFIG, pendingConfig);

        if (android.os.Build.VERSION.SDK_INT >= 26) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }

        status.setText("جاري تشغيل Xray... راقب إشعار التطبيق");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == VPN_REQUEST) {
            if (resultCode == RESULT_OK) {
                startVpnService();
            } else {
                status.setText("لم يتم منح إذن VPN");
            }
        }
    }

    void loadSaved() {
        String saved = getSharedPreferences(PREF, 0)
            .getString(KEY, "");

        if (saved != null && !saved.isEmpty()) {
            servers.clear();
            servers.addAll(Arrays.asList(saved.split("\n")));
            showServers();
            status.setText("تم تحميل " + servers.size() +
                " سيرفر محفوظ");
        } else {
            status.setText("لا توجد سيرفرات محفوظة");
        }
    }

    String processLink(String raw, String newHost) {
        String link = raw.trim();
        if (!link.startsWith("vless://")) return null;

        try {
            Uri uri = Uri.parse(link);
            if (!"ws".equalsIgnoreCase(uri.getQueryParameter("type")))
                return null;

            String security = uri.getQueryParameter("security");
            if (security != null && !security.trim().isEmpty()
                    && !"none".equalsIgnoreCase(security))
                return null;

            String fragment = "";
            int hash = link.indexOf('#');
            if (hash >= 0) {
                fragment = link.substring(hash);
                link = link.substring(0, hash);
            }

            Matcher hostMatch = Pattern.compile(
                "([?&]host=)[^&#]*").matcher(link);
            if (hostMatch.find()) {
                link = hostMatch.replaceFirst("$1" + newHost);
            } else {
                link += (link.contains("?") ? "&" : "?")
                    + "host=" + newHost;
            }

            Matcher sniMatch = Pattern.compile(
                "([?&]sni=)[^&#]*").matcher(link);
            if (sniMatch.find()) {
                link = sniMatch.replaceFirst("$1" + newHost);
            }

            return link + fragment;
        } catch (Exception e) {
            return null;
        }
    }

    String selectedHost() {
        Object value = hostSpinner.getSelectedItem();
        return value == null ? hostOptions[0] : value.toString();
    }

    void fetchServers() {
        status.setText("جاري تحديث السيرفرات...");

        final String chosenHost = selectedHost();
        new Thread(() -> {
            HttpURLConnection connection = null;

            try {
                URL url = new URL(SOURCE);
                connection = (HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);
                connection.setRequestProperty("User-Agent", "KararVPN");

                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream())
                );

                ArrayList<String> fresh = new ArrayList<>();
                String line;

                HashSet<String> seen = new HashSet<>();
                while ((line = reader.readLine()) != null) {
                    String processed = processLink(line, chosenHost);
                    if (processed != null && seen.add(processed)) {
                        fresh.add(processed);
                    }
                }

                reader.close();

                if (fresh.isEmpty()) {
                    throw new Exception("المصدر لم يرجع سيرفرات");
                }

                runOnUiThread(() -> {
                    servers.clear();
                    servers.addAll(fresh);

                    getSharedPreferences(PREF, 0).edit()
                        .putString(KEY, joinServers(servers))
                        .putLong(TIME, System.currentTimeMillis())
                        .apply();

                    showServers();
                    status.setText("تم تحديث " +
                        servers.size() + " سيرفر بنجاح");
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    status.setText("فشل التحديث، السيرفرات المحفوظة باقية");
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        }).start();
    }

    void showServers() {
        serverList.removeAllViews();
        checks.clear();

        for (int i = 0; i < servers.size(); i++) {
            final int index = i;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(1);
            card.setPadding(dp(10), dp(8), dp(10), dp(8));
            card.setBackground(shape(panel, red));

            CheckBox check = new CheckBox(this);
            check.setText("سيرفر رقم " + (i + 1));
            check.setTextColor(Color.WHITE);
            check.setButtonTintList(
                android.content.res.ColorStateList.valueOf(red)
            );

            checks.add(check);
            card.addView(check);

            TextView address = text(
                servers.get(i).split("#")[0], 11
            );
            address.setGravity(Gravity.START);
            address.setMaxLines(2);
            card.addView(address);

            Button copy = button("نسخ هذا السيرفر");
            card.addView(copy);

            copy.setOnClickListener(v -> {
                copyText(servers.get(index));
                status.setText("تم نسخ السيرفر رقم " +
                    (index + 1));
            });

            LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(
                    -1, -2
                );
            params.bottomMargin = dp(8);
            serverList.addView(card, params);
        }
    }

    String joinServers(ArrayList<String> list) {
        StringBuilder result = new StringBuilder();
        for (String s : list) {
            result.append(s).append("\n");
        }
        return result.toString();
    }

    void copyText(String value) {
        android.content.ClipboardManager clipboard =
            (android.content.ClipboardManager)
            getSystemService(CLIPBOARD_SERVICE);

        clipboard.setPrimaryClip(
            ClipData.newPlainText("VLESS", value)
        );
    }
    @Override
    protected void onDestroy() {
        autoHandler.removeCallbacks(autoRefresh);
        super.onDestroy();
    }
}
