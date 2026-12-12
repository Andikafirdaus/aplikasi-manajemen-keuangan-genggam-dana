# Tahap 6.9 — Transaksi manual

Dasar branch: main `887b765`; branch kerja: `feature/manual-transactions`.

## Data dan migrasi

- Room v2 menambah `cached_transactions` dengan PK `(ownerUid, transactionId)`.
- `MIGRATION_1_2` hanya membuat tabel baru; tabel profil/dompet dan skema v1 tidak diubah.
- `2.json` disiapkan dari deklarasi entitas dan algoritme identity hash Room 2.7.2 yang tersedia lokal. Karena Gradle/KSP tidak dijalankan, hasil ekspor KSP perlu dibandingkan saat build manual pertama.
- Saldo menggunakan seluruh transaksi; ringkasan bulanan memakai occurredAt di Asia/Jakarta.
- Perhitungan memakai BigInteger dan konversi Long exact, bukan penjumlahan yang membungkus overflow.
- Refresh profil, dompet, dan transaksi baru mengganti cache secara atomik setelah semua pembacaan server berhasil. Refresh diserialkan agar respons lama tidak menimpa respons baru.
- Sesi yang ditutup membatalkan pekerjaan ViewModel, membatalkan penerapan respons lama melalui generation token, dan menghapus cache UID tersebut.

## Penyimpanan

Formulir dikunci setelah percobaan kirim pertama. Retry memakai ID dan payload yang sama. Timeout tidak berarti server pasti gagal; retry memeriksa ID yang sama. Setelah server mengonfirmasi, tombol retry hanya memuat ulang dan tidak mengirim ulang transaksi.

ID pengiriman dipertahankan selama instance ViewModel/formulir hidup; tidak ada antrean offline atau pemulihan formulir setelah proses aplikasi dimatikan. Bila aplikasi ditutup saat hasil simpan belum pasti, periksa riwayat setelah login sebelum membuat catatan yang sama.

Rules tidak dipublikasikan oleh agent. Tinjau dan publikasikan `firestore.rules` sebelum pengujian Firebase. Akun aktif admin aplikasi tetap hanya boleh mengakses UID-nya sendiri.

## Checklist pengujian manual pengguna

1. Upgrade instalasi v1 tanpa clear data; periksa profil dan saldo awal tetap ada.
2. Tambah pemasukan lalu pengeluaran; periksa riwayat, lima transaksi terbaru, tiap dompet, total Digital/Cash dan bulanan.
3. Pastikan input 100000 menjadi 100.000; tolak kosong, nol, negatif, pecahan, overflow Long dan catatan >250 karakter.
4. Pengeluaran melebihi saldo meminta konfirmasi; batal tidak menyimpan, konfirmasi mengizinkan saldo negatif.
5. Catat transaksi bulan lalu dan dekat batas tengah malam WIB; saldo berubah, ringkasan hanya memasukkan bulan yang tepat.
6. Klik Simpan berulang; putuskan internet saat kirim; retry tidak membuat ID baru.
7. Simpan terkonfirmasi lalu gagalkan refresh; tampil pesan sudah tersimpan dan retry hanya refresh.
8. Riwayat cache tetap terbaca saat koneksi terputus selama sesi terverifikasi.
9. Logout/pergantian UID saat refresh/simpan: tidak menampilkan atau menerapkan data akun sebelumnya.
10. Tinjau mode terang/gelap, font besar, keyboard, date/time picker dan scroll di atas navbar.
11. Verifikasi Rules: akses lintas UID, update/delete, field tambahan/hilang, tipe/kategori salah, wallet tidak aktif dan createdAt bukan server ditolak.

Belum diuji — menunggu pengujian manual pengguna.
