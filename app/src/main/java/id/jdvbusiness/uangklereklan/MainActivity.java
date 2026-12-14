package id.jdvbusiness.uangklereklan;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;

import java.util.EnumMap;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 1001;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView statusText;
    private TextView addressText;
    private TextView viewsText;
    private TextView helpText;
    private ImageView qrImage;
    private Button startButton;
    private Button stopButton;
    private Button copyButton;
    private Button openButton;
    private String lastQrUrl = "";

    private final Runnable refreshRunnable = new Runnable() {
        @Override public void run() {
            refreshState();
            handler.postDelayed(this, 1200);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(16, 17, 18));
        getWindow().setNavigationBarColor(Color.rgb(16, 17, 18));
        buildUi();
        requestNotificationPermission();
        refreshState();
    }

    @Override protected void onResume() {
        super.onResume();
        handler.post(refreshRunnable);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(refreshRunnable);
        super.onPause();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        }
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(Color.rgb(16, 17, 18));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(22), dp(20), dp(30));
        scroll.addView(page);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);
        TextView logo = new TextView(this);
        logo.setText("UK");
        logo.setTextColor(Color.rgb(34, 22, 10));
        logo.setTextSize(17);
        logo.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(round(Color.rgb(255, 173, 79), 15));
        header.addView(logo, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setPadding(dp(12), 0, 0, 0);
        TextView title = text("UANG KLEREK POS", 18, Color.WHITE, true);
        TextView subtitle = text("LOCAL WEB SERVER", 11, Color.rgb(158, 164, 169), true);
        titleBox.addView(title); titleBox.addView(subtitle);
        header.addView(titleBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        page.addView(header);

        TextView intro = text("Jalankan website dari HP ini. HP lain cukup scan QR atau ketik alamat lokal di Chrome.", 14, Color.rgb(184, 190, 194), false);
        LinearLayout.LayoutParams introParams = new LinearLayout.LayoutParams(-1, -2);
        introParams.topMargin = dp(20);
        introParams.bottomMargin = dp(18);
        page.addView(intro, introParams);

        LinearLayout statusCard = card();
        statusText = text("Server belum dijalankan", 15, Color.rgb(255, 190, 121), true);
        TextView statusHint = text("Server hanya dapat diakses dari perangkat pada jaringan lokal yang sama.", 12, Color.rgb(160, 166, 171), false);
        statusCard.addView(statusText);
        LinearLayout.LayoutParams sh = new LinearLayout.LayoutParams(-1, -2); sh.topMargin = dp(6);
        statusCard.addView(statusHint, sh);
        page.addView(statusCard);

        LinearLayout qrCard = card();
        TextView qrTitle = text("SCAN UNTUK MEMBUKA WEBSITE", 12, Color.rgb(255, 179, 93), true);
        qrCard.addView(qrTitle);
        qrImage = new ImageView(this);
        qrImage.setBackground(round(Color.WHITE, 16));
        qrImage.setPadding(dp(12), dp(12), dp(12), dp(12));
        qrImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams qrParams = new LinearLayout.LayoutParams(dp(228), dp(228));
        qrParams.gravity = Gravity.CENTER_HORIZONTAL;
        qrParams.topMargin = dp(16);
        qrCard.addView(qrImage, qrParams);
        addressText = text("Alamat lokal akan muncul setelah server aktif.", 13, Color.WHITE, true);
        addressText.setGravity(Gravity.CENTER);
        addressText.setTextIsSelectable(true);
        LinearLayout.LayoutParams addressParams = new LinearLayout.LayoutParams(-1, -2);
        addressParams.topMargin = dp(15);
        qrCard.addView(addressText, addressParams);
        viewsText = text("Pengunjung: 0", 11, Color.rgb(158, 164, 169), false);
        viewsText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams viewParams = new LinearLayout.LayoutParams(-1, -2); viewParams.topMargin = dp(7);
        qrCard.addView(viewsText, viewParams);
        page.addView(qrCard);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        startButton = button("Mulai Server", true);
        stopButton = button("Hentikan", false);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(0, dp(52), 1);
        actionParams.rightMargin = dp(6);
        actions.addView(startButton, actionParams);
        LinearLayout.LayoutParams actionParams2 = new LinearLayout.LayoutParams(0, dp(52), 1);
        actionParams2.leftMargin = dp(6);
        actions.addView(stopButton, actionParams2);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(-1, -2); actionsParams.topMargin = dp(14);
        page.addView(actions, actionsParams);

        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        copyButton = button("Salin Alamat", false);
        openButton = button("Buka Website", false);
        LinearLayout.LayoutParams tool1 = new LinearLayout.LayoutParams(0, dp(48), 1); tool1.rightMargin = dp(6);
        LinearLayout.LayoutParams tool2 = new LinearLayout.LayoutParams(0, dp(48), 1); tool2.leftMargin = dp(6);
        tools.addView(copyButton, tool1); tools.addView(openButton, tool2);
        LinearLayout.LayoutParams toolsParams = new LinearLayout.LayoutParams(-1, -2); toolsParams.topMargin = dp(10);
        page.addView(tools, toolsParams);

        LinearLayout guide = card();
        TextView guideTitle = text("CARA MENGGUNAKAN", 12, Color.rgb(255, 179, 93), true);
        guide.addView(guideTitle);
        helpText = text("1. Hubungkan HP server dan HP client ke Wi-Fi yang sama.\n2. Tekan Mulai Server pada HP ini.\n3. Scan QR menggunakan HP lain, atau ketik alamat di Chrome.\n4. Biarkan aplikasi ini berjalan selama website digunakan.\n\nBisa juga aktifkan hotspot di HP server, lalu hubungkan HP client ke hotspot tersebut.", 13, Color.rgb(205, 209, 212), false);
        LinearLayout.LayoutParams guideParams = new LinearLayout.LayoutParams(-1, -2); guideParams.topMargin = dp(10);
        guide.addView(helpText, guideParams);
        LinearLayout.LayoutParams guideCardParams = new LinearLayout.LayoutParams(-1, -2); guideCardParams.topMargin = dp(16);
        page.addView(guide, guideCardParams);

        TextView note = text("Privasi: data ZIP yang dipilih di website diproses langsung di HP server. Tidak diunggah ke internet. Gunakan hanya pada Wi-Fi/hotspot tepercaya.", 11, Color.rgb(145, 151, 156), false);
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(-1, -2); noteParams.topMargin = dp(17);
        page.addView(note, noteParams);

        startButton.setOnClickListener(v -> startServer());
        stopButton.setOnClickListener(v -> stopServer());
        copyButton.setOnClickListener(v -> copyAddress());
        openButton.setOnClickListener(v -> openWebsite());
        setContentView(scroll);
    }

    private void startServer() {
        String ip = LanAddress.findBestIpv4(this);
        if (ip == null || ip.trim().isEmpty()) {
            Toast.makeText(this, "Sambungkan HP ke Wi-Fi atau aktifkan hotspot terlebih dahulu.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(this, LanWebServerService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent); else startService(intent);
        statusText.setText("Menyiapkan server…");
    }

    private void stopServer() {
        stopService(new Intent(this, LanWebServerService.class));
        refreshState();
    }

    private void refreshState() {
        boolean running = LanWebServerService.isRunning();
        String url = LanWebServerService.getUrl();
        String status = LanWebServerService.getStatus();
        if (statusText != null) statusText.setText(status);
        if (running && !url.isEmpty()) {
            addressText.setText(url);
            viewsText.setText("Halaman dibuka: " + LanWebServerService.getPageViews() + " kali");
            startButton.setEnabled(false);
            stopButton.setEnabled(true);
            copyButton.setEnabled(true);
            openButton.setEnabled(true);
            if (!url.equals(lastQrUrl)) {
                lastQrUrl = url;
                qrImage.setImageBitmap(makeQr(url));
            }
        } else {
            addressText.setText("Alamat lokal akan muncul setelah server aktif.");
            viewsText.setText("Pengunjung: 0");
            startButton.setEnabled(true);
            stopButton.setEnabled(false);
            copyButton.setEnabled(false);
            openButton.setEnabled(false);
            if (!lastQrUrl.isEmpty()) {
                lastQrUrl = "";
                qrImage.setImageDrawable(null);
            }
            String error = LanWebServerService.getError();
            if (error != null && !error.isEmpty()) helpText.setText("Server gagal dijalankan: " + error + "\n\n" +
                    "Pastikan HP terhubung ke Wi-Fi atau hotspot, lalu tekan Mulai Server lagi.");
        }
    }

    private void copyAddress() {
        String url = LanWebServerService.getUrl();
        if (url.isEmpty()) return;
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("Alamat Uang Klerek POS", url));
        Toast.makeText(this, "Alamat lokal disalin.", Toast.LENGTH_SHORT).show();
    }

    private void openWebsite() {
        String url = LanWebServerService.getUrl();
        if (url.isEmpty()) return;
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (Exception e) { Toast.makeText(this, "Tidak ada browser yang tersedia.", Toast.LENGTH_SHORT).show(); }
    }

    private Bitmap makeQr(String value) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 1);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            BitMatrix matrix = new MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 640, 640, hints);
            Bitmap bitmap = Bitmap.createBitmap(matrix.getWidth(), matrix.getHeight(), Bitmap.Config.RGB_565);
            for (int y = 0; y < matrix.getHeight(); y++) {
                for (int x = 0; x < matrix.getWidth(); x++) {
                    bitmap.setPixel(x, y, matrix.get(x, y) ? Color.BLACK : Color.WHITE);
                }
            }
            return bitmap;
        } catch (Exception e) { return null; }
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(17), dp(17), dp(17), dp(17));
        box.setBackground(round(Color.rgb(25, 28, 30), 18, Color.rgb(52, 57, 61)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(10);
        // Margin is included by callers for the first card when needed.
        box.setLayoutParams(params);
        return box;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setLineSpacing(dp(3), 1f);
        return view;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(primary ? Color.rgb(33, 22, 11) : Color.WHITE);
        button.setBackground(round(primary ? Color.rgb(255, 173, 79) : Color.rgb(43, 47, 50), 13,
                primary ? Color.rgb(255, 173, 79) : Color.rgb(71, 77, 82)));
        button.setPadding(dp(8), dp(8), dp(8), dp(8));
        return button;
    }

    private GradientDrawable round(int color, int radius) { return round(color, radius, color); }
    private GradientDrawable round(int color, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (stroke != color) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
