# Genggam Dana 1.3.0 — validasi lokal

Proyek: `C:\Android_App`. Build debug: `C:\Android_App\app\build\outputs\apk\debug\app-debug.apk` (`versionCode 4`, `versionName 1.3.0`). APK instrumentasi: `C:\Android_App\app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk`.

## Inventaris perubahan sesi ini

File Kotlin utama (direktori `C:\Android_App\app\src\main\java\com\genggamdana`):

| Area | Diubah | Baru |
|---|---|---|
| Entri & navigasi | `MainActivity.kt`, `ui/GenggamDanaApp.kt`, `ui/onboarding/OnboardingGate.kt` (injeksi draf pada shell setelah onboarding) | — |
| Komponen | — | `ui/components/FinanceComponents.kt`, `FinanceSkeleton.kt`, `LedgerComponents.kt` |
| Pribadi | `ui/dashboard/DashboardScreen.kt`, `ui/transactions/TransactionScreens.kt`, `ExpenseFormFields.kt`, `TransactionViewModel.kt`, `ui/receipts/ReceiptScanSection.kt` | `data/transactions/TransactionDraft.kt` |
| Pengelolaan | `ui/wallets/WalletScreen.kt`, `ui/categories/CategoryScreen.kt` | — |
| Statistik & rekap | `ui/statistics/MonthlyStatisticsScreen.kt` | `ui/statistics/CashFlowReport.kt`, `DailyChart.kt` |
| Profil & notifikasi | `ui/screens/FoundationScreen.kt` | `ui/screens/ProfilePages.kt`, `data/reminders/MonthlyRecapReminder.kt` |
| Admin | `ui/admin/AdminModeScreen.kt`, `AdminDashboard.kt`, `AdminLedger.kt`, `AdminStatistics.kt` | — |

- Versi: `C:\Android_App\app\build.gradle.kts`.
- Drawable baru di `C:\Android_App\app\src\main\res\drawable`: `ic_finance_cash.xml`, `ic_finance_bank.xml`, `ic_finance_more.xml`.
- Instrumentasi di `C:\Android_App\app\src\androidTest\java\com\genggamdana`: `AdminModeTest.kt` dan `DashboardFlowTest.kt` diperbarui; `Release130FlowTest.kt` baru.
- Unit baru: `C:\Android_App\app\src\test\java\com\genggamdana\reminders\Release130LogicTest.kt`.
- Perubahan FCM/rules/Telegram yang sudah ada saat audit bukan bagian dari patch ini. Firebase Emulator menulis log lokal ke `C:\Android_App\firestore-debug.log`.

## Hasil yang dijalankan

| Lingkungan | Hasil |
|---|---|
| Gradle JVM `:app:testDebugUnitTest` | 62 lulus, mencakup parser OCR, kebijakan update APK, logika pengingat existing dan rekap, draf/retry via fake, saldo dan statistik WIB |
| Gradle `:app:assembleDebugAndroidTest`, `:app:assembleDebug`, `:app:compileReleaseKotlin` | Berhasil offline; tidak membuat APK release bertanda tangan |
| Android Emulator Pixel_7 API 37, `:app:connectedDebugAndroidTest` | 26 lulus pada putaran akhir; fixture/fake untuk autentikasi dan data Admin, penyimpanan lokal perangkat asli emulator untuk draf/cache, navigasi dan regresi onboarding |
| Firebase Auth + Firestore Emulator, proyek demo | 1 integrasi lulus: ledger Admin read-only, listener dan aturan existing; bukan pengiriman FCM |
| `git diff --check` | Lulus, dengan peringatan konversi LF/CRLF saja |
| HP fisik, FCM produksi, Google Sign-In produksi, kamera/galeri perangkat, instalasi APK dari GitHub | Tidak dijalankan |

## Batasan

- Logo resmi berizin belum tersedia. BRI, BCA, BNI, Mandiri, SeaBank, Bank Jago, DANA, GoPay, OVO, ShopeePay, dan LinkAja memakai ikon bank/e-wallet lokal generik; Cash memakai ikon uang tunai. ID provider tetap.
- WorkManager bersifat inexact. Pengingat dijadwalkan mulai pukul 09.00 WIB tanggal 1; pembatasan Android dapat menunda atau melewatkannya. Marker per akun/bulan mencegah pengiriman berulang, dan worker memeriksa UID aktif serta izin. Waktu pengiriman nyata dan deep link dari tray masih perlu uji HP.
- Anggaran pasangan tidak ditampilkan karena bukan bagian dari pembacaan yang diizinkan Mode Admin. Layar Admin tidak menampilkan cache pasangan saat konfirmasi server hilang.
- Penyimpanan draf atomik berada di `noBackupFilesDir`; draf pengiriman yang hasilnya belum pasti dikunci agar retry tetap menggunakan ID dan payload yang sama. Tidak ada persistensi foto struk ke draf.

## Checklist pengujian manual HP

Gunakan akun/data uji untuk skenario dengan mutasi atau push.

- [ ] Login Google, onboarding akun baru, logout dan pergantian akun; verifikasi foto/initial dan role yang benar.
- [ ] Light/dark, font besar, layar kecil, TalkBack, dan keyboard: nominal, tombol simpan, dan navbar tetap dapat dijangkau.
- [ ] Beranda: loading, offline dengan cache, retry, sembunyikan nominal, akses anggaran dan Lihat Semua.
- [ ] Draf: isi kedua jenis form, matikan proses, buka kembali, ganti UID, buang dengan konfirmasi, dan coba simpan berulang ketika jaringan gagal.
- [ ] OCR kamera/galeri: preview, koreksi, potong, scan ulang, pakai hasil, lalu simpan secara eksplisit. Tutup form dan verifikasi foto tidak dipulihkan sebagai draf.
- [ ] Edit/hapus transaksi dari menu titik tiga; pindah saldo hanya memindahkan saldo antar sumber dana dan tidak mengubah total.
- [ ] Tambah sumber dana, cari provider, arsip dan aktifkan kembali; saldo awal bukan pemasukan dan arsip tetap dihitung. Uji kategori bawaan dan kustom.
- [ ] Statistik: navigasi bulan, pilih titik grafik, tanggal WIB, bulan kosong, persentase, anggaran dan rekap.
- [ ] Notifikasi: toggle pengeluaran dan jam, izin ditolak/dicabut, rekap tanggal 1 maksimal sekali, deep link, logout dan pergantian akun. Uji FCM pasangan terpisah di lingkungan uji.
- [ ] Admin: tiga tab, filter, riwayat read-only, offline, dan pencabutan link ketika layar terbuka.
- [ ] Pembaruan: cek otomatis/manual dan pemasangan APK dengan jalur pengujian bertanda tangan yang benar; jangan bypass verifikasi.
