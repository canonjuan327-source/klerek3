# Uang Klerek POS – LAN Web Server (Android)

Aplikasi Android server lokal untuk website `Uang Klerek POS` dari ZIP yang diberikan. HP server menjalankan website dan API analisis; HP lain cukup membuka Chrome menggunakan QR atau alamat IP LAN.

## Build APK otomatis melalui GitHub Actions

Proyek ini sudah dilengkapi workflow di `.github/workflows/build.yml`.

1. Ekstrak ZIP proyek ini di komputer.
2. Buat repository baru di GitHub.
3. Upload **seluruh isi folder `UangKlerekLAN`** ke root repository. Pastikan folder `app`, `gradle` (jika kelak ditambahkan), file `build.gradle`, `settings.gradle`, dan folder `.github` berada langsung di root repository. Jangan hanya mengunggah file ZIP sebagai satu file.
4. Pastikan branch utama bernama `main` atau `master`.
5. Buka tab **Actions**. Workflow `Build Uang Klerek LAN APK` akan berjalan otomatis setelah push. Bisa juga dijalankan manual melalui **Run workflow**.
6. Setelah status workflow hijau, buka detail run tersebut dan unduh artifact **UangKlerekLAN-debug-apk**.
7. Ekstrak artifact untuk mendapatkan `app-debug.apk`, lalu instal di HP server.

Workflow memakai JDK 17, Gradle 8.11.1, Android SDK Platform 36, dan Build Tools 36.0.0. APK yang dihasilkan adalah APK debug untuk pengujian/pemasangan langsung, bukan APK release bertanda tangan untuk distribusi Play Store.

## Isi proyek

- `app/src/main/assets/index.html` – halaman website asli dari `Uang_Klerek_POS_Website(1).zip`.
- `LanWebServer.java` – HTTP server lokal pada IP jaringan HP server, port `8765`.
- `KlerekAnalyzer.java` – implementasi Android untuk API analisis ZIP database SQLite, menggunakan SQLite bawaan Android.
- `MainActivity.java` – dashboard server, QR Code, alamat lokal, tombol mulai/hentikan/salin/buka, dan jumlah pembukaan halaman.
- `LanWebServerService.java` – foreground service agar server tetap aktif saat pengguna berpindah dari layar aplikasi.
- `.github/workflows/build.yml` – workflow build APK otomatis.

## Cara menggunakan aplikasi

1. Instal APK pada HP yang akan dijadikan server.
2. Hubungkan HP server ke Wi-Fi yang sama dengan HP client, atau aktifkan hotspot di HP server lalu sambungkan HP client ke hotspot tersebut.
3. Buka `Uang Klerek LAN` pada HP server.
4. Tekan **Mulai Server**. Tunggu status berubah menjadi **Server aktif**.
5. QR Code akan menampilkan alamat seperti `http://192.168.1.20:8765/`.
6. Scan QR dengan HP client, atau ketik alamat tersebut di Chrome.
7. Biarkan server aktif selama website dipakai. Tombol **Hentikan** akan menutup server.

Jika HP server berpindah jaringan Wi-Fi atau alamat IP berubah, hentikan server lalu jalankan lagi agar QR diperbarui.

## Perilaku jaringan

- Server hanya diikat ke alamat IPv4 lokal yang terdeteksi pada HP server, bukan ke alamat loopback `127.0.0.1`.
- Port default: `8765`.
- Tidak memerlukan koneksi internet setelah APK terpasang dan dependensi website tersedia di dalam APK.
- Semua perangkat harus berada di jaringan yang sama dan router/hotspot tidak boleh mengaktifkan client/AP isolation.
- Aplikasi tidak menyalakan hotspot secara otomatis. Hotspot harus diaktifkan dari pengaturan Android.
- Jika jaringan kantor/toko menerapkan isolasi antarperangkat, gunakan hotspot HP server.

## Pemrosesan data

Website tetap menggunakan halaman asli. API analisis Android membaca tabel transaksi dari database SQLite di ZIP, memfilter berdasarkan `user_id` atau `nik_trans`, menghitung rincian dan ekspor CSV pada browser. File database dibuka sebagai read-only dan salinan sementara hasil ekstrak dihapus setelah dianalisis.

Batas unggahan yang diterapkan: ZIP maksimum 120 MB, satu database maksimum 150 MB, total database hasil ekstrak maksimum 500 MB.

## Keamanan

Server versi awal ini belum memakai login atau kata sandi jaringan. Siapa pun yang terhubung ke jaringan Wi-Fi/hotspot yang sama dan mengetahui alamat server dapat membuka website dan mengirim file untuk dianalisis. Gunakan jaringan tepercaya, jangan membuka server di Wi-Fi publik, dan hentikan server setelah selesai.

## Dependensi

- Android Gradle Plugin 8.10.1
- NanoHTTPD 2.3.1 – server HTTP lokal.
- ZXing Core 3.5.3 – pembuat QR Code.
- Android SQLite API – membaca database SQLite tanpa mengubah file asli.
