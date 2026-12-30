# Genggam Dana Telegram Bot

Backend menggunakan Telegram Bot API (*long polling*) dan Firebase Admin SDK. Default-nya Firebase Emulator; produksi menggunakan proyek `genggam-dana` dan dimulai dalam mode hanya baca. Tombol **Simpan** membuat dokumen di `users/{uid}/transactions/tg_{chatId}_{messageId}`. Skemanya sama dengan Android: `type`, `amount`, `categoryId`, `walletId`, `occurredAt`, `note`, dan `createdAt` (timestamp server).

Draf dan pembatalan hanya disimpan di RAM selama maksimum 30 menit. Membuka draf, memilih dompet, dan membatalkan tidak menulis ke Firestore. Saat menekan **Simpan**, bot memvalidasi ulang akses akun, dompet, dan kategori, lalu membuat dokumen transaksi dengan operasi create-only. ID dokumen yang tetap mencegah duplikasi, termasuk setelah restart. Jika bot restart sebelum penyimpanan, kirim ulang pesan transaksi; draf Firestore lama tidak dilanjutkan. ID berasal dari pesan yang melengkapi transaksi, bukan teks atau nominal. Percakapan klarifikasi yang belum lengkap masih berada di RAM. Tanggal relatif mengacu pada waktu pengiriman pesan yang menyebut tanggal tersebut; tanpa tanggal eksplisit digunakan tanggal WIB pada pesan yang melengkapi transaksi. Jika tanggal hasil parse sama dengan tanggal WIB pesan acuan, `occurredAt` memakai waktu kirim Telegram hingga detik, termasuk untuk “hari ini” dan “tadi”. Untuk tanggal lain seperti “kemarin”, digunakan pukul 00.00 WIB pada tanggal tersebut.

Jalankan `npm.cmd ci` dari `C:\Android_App\telegram-bot` sebelum menjalankan bot atau tes. Untuk penggunaan manual, jalankan `firebase.cmd emulators:start --only auth,firestore --project demo-genggam-dana` dari `C:\Android_App`, lalu siapkan akun uji dengan provider Google dan email terverifikasi, `allowed_accounts/{email}` aktif, serta profil dan dompet di `users/{uid}`. Gunakan hanya UID dari emulator. Pemetaan lokal ditetapkan operator tepercaya; restart bot setelah mengubah pemetaan. Pencabutan melalui `allowed_accounts.enabled` atau Firebase Auth berlaku pada permintaan berikutnya tanpa restart.

## Prasyarat

- Node.js 20+ (sudah tersedia pada mesin ini)
- Token bot dari `@BotFather`
- Chat ID pribadi Telegram Anda (angka positif; bukan grup/channel)

## Struktur File

- `src/index.js` — entry point long polling dan graceful shutdown
- `src/config.js` — pembaca `.env` lokal dan validasi konfigurasi
- `src/telegram.js` — klien Telegram Bot API (`fetch` + backoff koneksi)
- `src/parser.js` — parser transaksi bahasa Indonesia
- `src/dates.js` — deteksi tanggal WIB (`Asia/Jakarta`)
- `src/amounts.js` — ekstraksi nominal Rupiah
- `src/categories.js` — pemetaan jenis dan kategori bawaan Genggam Dana
- `src/store.js` — konteks klarifikasi dan deduplikasi update di RAM
- `src/ledger.js` — draf, validasi dompet/kategori, dan penulisan Firestore Emulator
- `src/bot.js` — pembatasan akses, alur tanya-jawab, tombol **Simpan**/**Batal**
- `test/parser.test.js` — unit test parser
- `test/bot.test.js` — unit test alur bot, akses, deduplikasi, dan retry polling

## Konfigurasi `.env` (PowerShell)

1. Masuk ke folder bot:

```powershell
Set-Location 'C:\Android_App\telegram-bot'
```

2. Jika file `.env` belum ada, salin dari `.env.example`:

```powershell
Copy-Item '.env.example' '.env'
```

3. Isi `.env` dengan kredensial lokal Anda (file `.env` diabaikan Git):

```env
TELEGRAM_BOT_TOKEN=isi_token_dari_botfather
ALLOWED_CHAT_IDS=123456789
TELEGRAM_CHAT_UID_MAP=123456789=uid_firebase_pengguna
FIREBASE_MODE=emulator
FIREBASE_ALLOW_PRODUCTION_WRITES=false
FIREBASE_PROJECT_ID=demo-genggam-dana
FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9199
FIRESTORE_EMULATOR_HOST=127.0.0.1:8180
POLL_TIMEOUT_SECONDS=25
REQUEST_TIMEOUT_MS=35000
MAX_BACKOFF_MS=30000
```

> Untuk lebih dari satu pengguna pribadi, pisahkan dengan koma dan pastikan pemetaan satu-ke-satu:
> `ALLOWED_CHAT_IDS=123456789,987654321`
> `TELEGRAM_CHAT_UID_MAP=123456789=uid_a,987654321=uid_b`
> Mode emulator (default) membutuhkan project ID `demo-*` dan dua host `127.0.0.1:PORT`.

## Production Read-Only (PowerShell)

Gunakan langkah ini **hanya setelah akses produksi disetujui**. Siapkan ADC tanpa private key dengan `gcloud.cmd auth application-default login --impersonate-service-account EMAIL_SERVICE_ACCOUNT_BACA`. Gunakan service account yang hanya memiliki izin IAM untuk membaca akun Firebase Auth dan dokumen Firestore; operator harus diizinkan mengimpersonasi akun tersebut. Jangan gunakan `Editor` atau `Owner`, dan jangan taruh file ADC maupun private key di repository. Bila perlu, tetapkan quota project ADC dengan `gcloud.cmd auth application-default set-quota-project genggam-dana`.

Di `C:\Android_App\telegram-bot\.env`, ganti blok Firebase menjadi:

```env
FIREBASE_MODE=production
FIREBASE_PROJECT_ID=genggam-dana
FIREBASE_ALLOW_PRODUCTION_WRITES=false
FIREBASE_AUTH_EMULATOR_HOST=
FIRESTORE_EMULATOR_HOST=
```

Sebelum menjalankan `npm.cmd start`, pastikan tidak ada pengaturan lama di sesi PowerShell yang menimpa `.env`:

```powershell
Set-Location 'C:\Android_App\telegram-bot'
Remove-Item Env:FIREBASE_MODE,Env:FIREBASE_PROJECT_ID,Env:FIREBASE_ALLOW_PRODUCTION_WRITES,Env:FIREBASE_AUTH_EMULATOR_HOST,Env:FIRESTORE_EMULATOR_HOST -ErrorAction SilentlyContinue
npm.cmd start
```

Pakai UID produksi pada pemetaan lokal hanya setelah diverifikasi oleh operator. Dalam mode hanya baca, `/akun`, `/dompet`, `/saldo`, `/harian`, `/bulanan`, dan bantuan tersedia; `/riwayat`, pembuatan draf, dan semua tombol transaksi diblokir. Admin SDK memakai IAM dan tidak tunduk pada Firestore Rules; pembatasan akun dan kepemilikan diterapkan oleh bot. Menulis ke produksi memerlukan `FIREBASE_ALLOW_PRODUCTION_WRITES=true`, restart, dan izin IAM tulis tersendiri. Biarkan `false` untuk pengujian baca. Untuk kembali ke emulator, pulihkan blok Firebase Emulator dari `.env.example` dan gunakan UID emulator.

## Menjalankan Unit Test (PowerShell)

```powershell
Set-Location 'C:\Android_App\telegram-bot'
npm.cmd test
```

## Menjalankan Uji Integrasi Firebase Emulator (PowerShell)

Dari root repo `C:\Android_App`:

```powershell
Set-Location 'C:\Android_App'
$env:FIREBASE_MODE='emulator'
$env:FIREBASE_PROJECT_ID='demo-genggam-dana'
firebase.cmd emulators:exec --only auth,firestore --project demo-genggam-dana "npm --prefix C:\Android_App\telegram-bot run test:emulator"
```

## Menjalankan Bot Secara Lokal (PowerShell)

```powershell
Set-Location 'C:\Android_App\telegram-bot'
npm.cmd start
```

Tekan `Ctrl+C` untuk menghentikan bot dengan aman.

## Cara Pakai di Chat Pribadi Bot

Contoh pesan yang didukung:
- `Hari ini aku belanja 10rb buat makan`
- `Beli bensin 25 ribu`
- `Tadi dapat uang 100rb`
- `Kemarin bayar listrik Rp 150.000`

Setelah transaksi terbaca, bot akan menampilkan tombol **sumber dana aktif** milik akun Anda sendiri, lalu tombol **Simpan** dan **Batal**.

Perintah bot:
- `/start` atau `/help` — panduan penggunaan
- `/akun` — cek akun Firebase yang terhubung
- `/dompet` — lihat daftar sumber dana (aktif dan arsip) milik Anda sendiri
- `/saldo` atau “Saldo aku berapa?” — total saldo, tunai, digital, dan saldo per sumber dana, termasuk dompet arsip. Saldo awal dan transfer antardompet diperhitungkan seperti di Android.
- `/harian` atau “Pengeluaran hari ini berapa?” — arus kas hari ini, jumlah transaksi, dan rincian kategori pengeluaran.
- `/bulanan` atau “Rekap bulan ini” — ringkasan yang sama untuk bulan berjalan.
- `/riwayat` — melihat lima transaksi terakhir milik Anda
- `/batal` — membatalkan input yang sedang dilengkapi

Ketiga laporan tersedia dalam mode hanya baca dan tidak membuat draf. Periode mengikuti waktu kirim pesan di Asia/Jakarta dan pengelompokan transaksi menggunakan `occurredAt`. Transfer tidak masuk total atau jumlah transaksi arus kas.

## FCM untuk transaksi pasangan

`FCM_PARTNER_PUSH_ENABLED=false` secara default. Pengirim nyata hanya berjalan di mode produksi dengan opt-in eksplisit dan akses tulis Firestore yang sudah tersedia (`FIREBASE_ALLOW_PRODUCTION_WRITES=true`). Mode emulator tidak membuka koneksi FCM: suite integrasi menyuntikkan pengirim mock. Jangan aktifkan pengiriman hanya untuk menjalankan tes. Pengirim memakai ADC proyek yang sama; perubahan ini tidak memberi izin IAM atau mengaktifkan API apa pun.

Listener memantau transaksi baru pada `users/{partnerUid}/transactions`, baik dari Android maupun Telegram. Backend memeriksa akun Google terverifikasi, allowlist Firestore kedua akun, role admin, kedua arah tautan, dan registrasi perangkat terkini sebelum setiap percobaan. Registrasi yang ada adalah opt-in di server. Jika perangkat logout atau opt-out saat offline, Android tetap menolak pesan untuk registrasi tersebut walaupun salinan server belum terhapus. Payload hanya memuat `type`, `recipientUid`, dan `registrationId`; Android membuat teks generik. Token dan respons FCM mentah tidak dicatat.

`partnerPushState/transactions` menyimpan batas awal dari waktu server, sehingga dokumen lama tidak dikirim. Worker menyambung ulang dengan backoff dan memeriksa transaksi setelah batas awal, termasuk saat bot sempat offline. Edit dan delete tidak memicu pengiriman. Dokumen yang sudah diedit/dihapus sebelum sempat diproses juga dilewati. Perubahan terbaru pada allowlist, tautan, atau registrasi sesudah transaksi dibuat membuat transaksi tersebut tidak memenuhi syarat untuk perangkat itu.

`partnerPushClaims/{partnerUid}/transactions/{transactionId}/devices/{registrationId}` mencatat percobaan sebelum panggilan HTTP eksternal. Jangan hapus penanda selama transaksi terkait masih bisa diputar ulang. Strategi ini **at-most-once untuk percobaan backend**, bukan jaminan pengantaran: proses yang berhenti setelah mencatat penanda atau respons FCM ambigu dapat menyebabkan notifikasi terlewat; permintaan tidak diulang. Backend hanya membaca registrasi perangkat. Penolakan token permanen dicatat tanpa token dengan operasi create-only di bawah `partnerPushClaims`; versi registrasi yang sama kemudian dilewati hingga perangkat memperbaruinya. Klien Android tidak dapat membaca atau menulis penanda maupun batas awal. Penolakan FCM dan kegagalan mencatat penolakan tidak menghentikan listener.

Jalankan pengujian lokal dari proyek induk dengan emulator demo baru dan port sesuai `C:\Android_App\firebase.json` (tanpa membaca `.env` asli):

```powershell
Set-Location 'C:\Android_App'
npm.cmd --prefix telegram-bot test
$env:FIREBASE_MODE = 'emulator'
$env:FIREBASE_PROJECT_ID = 'demo-genggam-dana'
$env:FIREBASE_AUTH_EMULATOR_HOST = '127.0.0.1:9199'
$env:FIRESTORE_EMULATOR_HOST = '127.0.0.1:8180'
firebase.cmd emulators:exec --only auth,firestore --project demo-genggam-dana 'npm --prefix telegram-bot run test:emulator'
```

## Batasan Tahap Ini

- Produksi tidak diakses oleh suite pengujian; uji integrasi hanya berjalan pada emulator.
- Hanya transaksi yang sudah tersimpan bertahan saat bot restart; draf yang belum disimpan harus dikirim ulang.
- Log Firebase memuat tahap dan kode error; log Telegram memuat metode, kode, dan deskripsi standar yang dikenali. Detail mentah tidak dicatat.
- Hanya menerima pesan teks di **percakapan pribadi** dari Chat ID yang tercantum di `ALLOWED_CHAT_IDS`, terpetakan satu-ke-satu ke UID Firebase yang aktif, terverifikasi (`google.com`), terdaftar di `allowed_accounts` (`enabled: true`), dan sudah menyelesaikan onboarding.
- Tidak ada akses lintas akun melalui bot, termasuk bagi akun dengan role `admin`.
- Tidak mengubah fitur aplikasi Android maupun `firestore.rules`.
