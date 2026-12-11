# Tahap 6.7 — Validasi onboarding

## Sebelum pengujian Firebase langsung

Publikasikan isi `firestore.rules` secara manual melalui Firebase Console.
Agent tidak men-deploy rules. File ini khusus tahap onboarding; edit profil,
tambah wallet setelah onboarding, dan fitur admin belum diizinkan.
Jangan commit `app/google-services.json`.

## Pengujian manual yang masih diperlukan

1. Login menggunakan akun Google yang terdaftar dan aktif di `allowed_accounts`.
2. Untuk UID baru, pastikan onboarding muncul tanpa navbar.
3. Isi nama (1–60 karakter setelah trim), pilih beberapa bank/e-wallet atau Cash saja.
4. Masukkan Rupiah utuh (hanya digit); saldo nol valid. Periksa ringkasan dan total.
5. Simpan dan periksa di Console: `users/{uid}` dan `users/{uid}/wallets/{providerId}`.
   Cash wajib tersedia. `openingBalance` harus integer, timestamp berasal dari server.
   Tidak boleh ada collection transaksi atau field role pada profil.
6. Tutup dan buka aplikasi lagi. Profil selesai harus langsung masuk Beranda.
7. Coba dua perangkat menyelesaikan onboarding UID yang sama. Saldo yang lebih dulu
   disimpan tidak boleh ditimpa oleh pengiriman kedua.
8. Putuskan koneksi ketika pemeriksaan profil atau simpan. Error harus tetap menutup
   Beranda; coba kembali setelah koneksi pulih. Transaksi yang sudah terlanjur commit
   tetap aman saat retry karena profil selesai tidak ditimpa.
9. Logout selama onboarding, lalu login akun lain: nama, pilihan, dan saldo harus reset.
10. Tinjau light/dark mode, layar kecil/landscape, keyboard, font besar, dan scroll.

Profil yang sudah ada tetapi belum `onboardingCompleted == true` diarahkan ke form,
namun penyimpanan ditolak tanpa menimpa dokumen tersebut. Rules yang diberikan
melarang update profil; kondisi data tidak lengkap ini memerlukan pemeriksaan manual.

## Validasi otomatis

```powershell
.\gradlew.bat --offline assembleDebug testDebugUnitTest
.\gradlew.bat --offline connectedDebugAndroidTest
```

Automated test memakai fake repository, bukan akun Google atau Firestore produksi.
Test mencakup validasi nama/Long/overflow, katalog provider, Cash saja, multi-wallet,
pemeriksaan server yang gagal/retry, loading/simpan ganda, reset UID/logout,
onboarding tanpa navbar, serta regresi Login/auth/navigasi.
Test tersebut tidak membuktikan bahwa Rules atau penyimpanan Firestore nyata berhasil.
