package id.jdvbusiness.uangklereklan;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import java.io.IOException;

public class LanWebServerService extends Service {
    public static final int PORT = 8765;
    private static final String CHANNEL_ID = "uang_klerek_lan_server";
    private static final int NOTIFICATION_ID = 8765;

    private static volatile LanWebServer server;
    private static volatile String status = "Server belum dijalankan";
    private static volatile String url = "";
    private static volatile String error = "";
    private volatile boolean starting = false;
    private volatile boolean destroyed = false;

    public static boolean isRunning() { return server != null; }
    public static String getStatus() { return status; }
    public static String getUrl() { return url; }
    public static String getError() { return error; }
    public static int getPageViews() { return server == null ? 0 : server.getPageViews(); }

    @Override
    public void onCreate() {
        super.onCreate();
        destroyed = false;
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIFICATION_ID, buildNotification("Menyiapkan server lokal…"));
        if (server == null && !starting) {
            starting = true;
            startServer();
        }
        return START_STICKY;
    }

    private void startServer() {
        status = "Menghubungkan ke jaringan lokal…";
        error = "";
        new Thread(() -> {
            try {
                String ip = LanAddress.findBestIpv4(getApplicationContext());
                if (ip == null || ip.trim().isEmpty()) {
                    error = "Belum menemukan alamat Wi-Fi. Sambungkan HP ke Wi-Fi atau aktifkan hotspot, lalu coba lagi.";
                    status = "Jaringan belum siap";
                    stopSelf();
                    return;
                }
                LanWebServer created = new LanWebServer(getApplicationContext(), ip, PORT);
                created.start(5_000, false);
                if (destroyed) {
                    created.stop();
                    return;
                }
                server = created;
                url = "http://" + ip + ":" + PORT + "/";
                status = "Server aktif";
                updateNotification("Aktif · " + ip + ":" + PORT);
            } catch (IOException | RuntimeException e) {
                error = e.getMessage() == null ? "Gagal menjalankan server." : e.getMessage();
                status = "Gagal menjalankan server";
                stopSelf();
            } finally {
                starting = false;
            }
        }, "UangKlerekServerStart").start();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    "Uang Klerek LAN Server", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Menjaga website Uang Klerek tersedia di jaringan lokal.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return builder.setSmallIcon(R.drawable.ic_server_notification)
                .setContentTitle("Uang Klerek POS")
                .setContentText(text)
                .setContentIntent(pending)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();
    }

    private void updateNotification(String text) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification(text));
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        starting = false;
        LanWebServer current = server;
        server = null;
        if (current != null) current.stop();
        url = "";
        status = error.isEmpty() ? "Server dihentikan" : "Gagal menjalankan server";
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
