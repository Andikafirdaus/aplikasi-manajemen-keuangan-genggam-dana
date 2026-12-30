# Notifikasi transaksi pasangan (Android)

Pengaturan di Profil hanya tersedia untuk admin. Opt-in disimpan per akun dan perangkat, tidak dipulihkan dari backup, dan awalnya nonaktif. Logout segera menutup penerimaan lokal dan mencoba menghapus registrasi dengan sesi lama selama maksimal tiga detik. Jika offline, dokumen mungkin masih ada di Firestore. Saat akun itu kembali, aplikasi mencoba membersihkannya sebelum membuat ID registrasi baru. Pesan atau tap dari registrasi lama tidak membuka Mode Admin. Preferensi opt-in tetap diingat untuk akun yang sama.

## Kontrak integrasi (belum ada pengirim)

Registrasi: `deviceRegistrations/{adminUid}/devices/{registrationId}`. Dokumen berisi `token` dan `updatedAt`. Jangan log token. Pengirim tepercaya nantinya harus memeriksa akun admin aktif dan tautan pasangan timbal balik sebelum mengirim. Kirim hanya **data-only** dengan tiga bidang string:

| Bidang | Nilai |
| --- | --- |
| `type` | `partner_transaction` |
| `recipientUid` | UID admin dari path registrasi |
| `registrationId` | ID dokumen registrasi |

Jangan sertakan blok FCM `notification` (termasuk `android.notification`), judul, nominal, kategori, nama pasangan, catatan, atau metadata transaksi lainnya. Android dapat menampilkan blok `notification` di latar belakang tanpa melewati validasi aplikasi. Penerima membuat teks generik sendiri; tap hanya melanjutkan setelah pemeriksaan akun dan tautan langsung dari server. Data Mode Admin tetap dilindungi oleh rules dan pemantauan akses yang sudah ada.

## Validasi lokal

```powershell
& 'C:\Android_App\gradlew.bat' :app:testDebugUnitTest :app:assembleDebug
Set-Location 'C:\Android_App'
firebase.cmd emulators:exec --only auth,firestore --project demo-genggam-dana 'node --test functions/test/admin-expense-spark.test.js'
```

Untuk verifikasi perangkat di lingkungan uji terpisah: periksa switch admin dan kondisi awal nonaktif, izin ditolak atau dicabut, token diperbarui, logout offline dan ganti akun, teks pada layar terkunci, serta tap ketika tautan aktif, dicabut, atau server tidak dapat dijangkau. Emulator Firestore menguji aturan penyimpanan, bukan pengantaran FCM.
