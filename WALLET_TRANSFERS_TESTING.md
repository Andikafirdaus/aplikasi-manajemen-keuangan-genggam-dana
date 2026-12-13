# Tahap 6.14 — Transfer Antar Dompet

Branch feature/wallet-transfers dibuat dari main lokal e78fdd8 (Tahap 6.13 dan perbaikan navigasi).
Agen tidak menjalankan build, tes, emulator, download, atau publikasi Rules.

## Penyimpanan dan migrasi

- Satu dokumen users/{uid}/transactions/{transactionId}, type transfer, walletId asal,
  destinationWalletId tujuan, amount, occurredAt, note, createdAt. Tidak ada categoryId pada dokumen transfer.
- Di Room, categoryId transfer berupa string kosong untuk mempertahankan kolom lama;
  destinationWalletId nullable untuk transaksi pemasukan/pengeluaran lama.
- Room versi 5; MIGRATION_4_5 menambah kolom destinationWalletId TEXT tanpa menghapus data.
- exportSchema dan konfigurasi room.schemaLocation tetap aktif. Schema 5.json akan dihasilkan KSP saat pengguna build.
- Transfer memakai ID pending stabil, pengecekan konflik, dan retry refresh-only setelah server mengonfirmasi.
- Saldo dihitung ulang dari seluruh transaksi dan dompet termasuk arsip; transfer tidak masuk Statistik maupun ringkasan income/expense.

## Checklist manual

- [ ] Tinjau C:\Android_App\firestore.rules dan Publish manual sebelum menguji write transfer.
- [ ] Upgrade aplikasi dengan database versi 4 tanpa clear data: riwayat pemasukan/pengeluaran tetap terbaca. Setelah build, periksa schema versi 5 yang diekspor.
- [ ] Catat saldo BRI, Cash, Digital, Total Saldo, Uang Masuk/Keluar dan Statistik sebelum transfer.
- [ ] Tambah → Transfer: asal BRI, tujuan Cash, nominal Rp20.000, tanggal/waktu WIB, catatan opsional. Nominal berformat ribuan saat mengetik dan tidak ada kategori.
- [ ] Setelah simpan: BRI turun Rp20.000, Cash naik Rp20.000, Digital turun Rp20.000, Total Saldo tetap. Statistik, Selisih bulanan dan Pengeluaran per Kategori tidak berubah.
- [ ] Riwayat dan Transaksi Terbaru menampilkan tepat satu transfer dengan BRI → Cash dan Rp20.000. Ikon mata menyembunyikan nominal di Beranda.
- [ ] Edit nominal menjadi Rp30.000: perubahan bersih dari kondisi Rp20.000 hanya BRI turun Rp10.000 dan Cash naik Rp10.000; Total Saldo tetap. Uji juga perubahan asal/tujuan dan tanggal/catatan.
- [ ] Hapus melalui menu aksi: batalkan konfirmasi dahulu, lalu konfirmasi. Kedua saldo kembali ke kondisi sebelum transfer; tidak tersisa entri transfer.
- [ ] Buka ulang aplikasi setelah simpan, setelah edit, dan setelah hapus: saldo dan riwayat tetap benar.
- [ ] Uji asal/tujuan sama, tujuan kosong, nominal 0/kosong/negatif/overflow, catatan >250 karakter: ditolak.
- [ ] Nominal melebihi saldo asal memunculkan konfirmasi; Batal mempertahankan form; konfirmasi boleh menghasilkan saldo asal negatif. Saat edit, peringatan memakai saldo tanpa efek transfer lama.
- [ ] Arsipkan salah satu dompet transfer: saldo dan nama riwayat tetap benar. Transfer baru tidak menawarkan arsip; edit boleh mempertahankan arsip hanya pada posisi semula, atau pindah ke dompet aktif. Arsip asal tidak boleh dipindah ke tujuan, dan sebaliknya.
- [ ] Uji retry jaringan dan ketuk Simpan berulang: satu ID/dokumen, bukan dua transaksi. Jika simpan terkonfirmasi tetapi refresh gagal, retry hanya refresh.
- [ ] Panah dan Back Android: form tambah → pilihan Tambah; edit → Riwayat; layar awal tab tidak ada panah. Dialog peringatan ditutup dulu; penyimpanan yang berjalan tetap terlindungi.
- [ ] Pastikan pemasukan/pengeluaran dan kategori kustom masih dapat dibuat, diedit, dihapus sesuai perilaku sebelumnya.

## Review Rules

- [ ] Tolak UID lain, dompet tidak ada, provider asing, dompet sama, salah satu dompet arsip pada create, amount bukan integer positif, field categoryId/field tambahan pada transfer, atau field wajib hilang.
- [ ] createdAt create harus server timestamp; update tidak boleh mengganti createdAt atau type.
- [ ] Mengganti asal/tujuan harus menuju dompet aktif. Dompet arsip hanya boleh dipertahankan pada posisi yang sama.
- [ ] Bentuk dan kategori dokumen pemasukan/pengeluaran tetap divalidasi; destinationWalletId pada dokumen tersebut ditolak.
