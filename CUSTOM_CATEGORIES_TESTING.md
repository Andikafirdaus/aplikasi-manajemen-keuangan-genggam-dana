# Tahap 6.11 — Kategori kustom

Branch `feature/custom-categories`, dasar main `de94918`.

Room v3 menambah cached_categories dengan PK (ownerUid, categoryId). MIGRATION_2_3 hanya membuat tabel baru; MIGRATION_1_2 dan skema 1.json/2.json tetap dipertahankan. exportSchema tetap aktif; 3.json akan diekspor KSP saat build manual pengguna (belum dihasilkan oleh agent).

Kategori disinkronkan terpisah dari saldo/transaksi agar kegagalan kategori tidak menutup Dashboard. Snapshot kategori baru mengganti cache satu UID secara atomik setelah pembacaan server berhasil. Logout menghapus kategori bersama cache UID lain dan generation token mencegah penerapan respons sesi lama.

Buat, rename, dan arsip memakai Firestore transaction dengan pemeriksaan data lama serta retry idempoten. Formulir dikunci setelah percobaan kirim; ID/payload dipertahankan selama ViewModel sesi hidup. Jika hasil belum pasti, retry pengiriman yang sama. Jika server mengonfirmasi tetapi refresh gagal, retry hanya refresh. Tidak ada antrean offline atau pemulihan formulir setelah proses aplikasi dimatikan; periksa daftar setelah login ulang sebelum membuat ulang kategori yang hasil simpannya belum pasti.

Rules harus ditinjau dan dipublikasikan manual oleh pengguna. Kategori tidak bisa dihapus; update hanya name/archived, ID/type/createdAt tetap. Transaksi baru atau perubahan kategori memerlukan kategori aktif di UID sama dan jenis sesuai; categoryId yang tidak berubah boleh tetap merujuk kategori arsip.

## Checklist manual

- Upgrade dari Room v2 tanpa clear data; periksa Riwayat dan saldo lama tetap ada.
- Profil → Kelola Kategori: buat ` Kuliah ` untuk Pengeluaran; nama tersimpan `Kuliah`. Tolak kosong/spasi saja dan nama >40 karakter.
- Pastikan Kuliah hanya tampil di formulir Pengeluaran, bukan Pemasukan; pakai untuk transaksi.
- Ganti nama menjadi Pendidikan; Riwayat lama dan Transaksi Terbaru menampilkan nama baru dengan categoryId tetap.
- Arsipkan: baca konfirmasi, coba Batal lalu konfirmasi. Kategori hilang dari pilihan transaksi baru, tetapi label Riwayat tetap tersedia.
- Edit nominal transaksi lama berkategori arsip tanpa mengganti kategori; simpan harus berhasil. Ganti ke kategori aktif juga harus berhasil.
- Buka ulang aplikasi dan periksa label kategori serta saldo; uji cache offline selama sesi terverifikasi.
- Putuskan koneksi saat simpan dan retry; tidak boleh menambah ID baru. Uji simpan terkonfirmasi tetapi refresh gagal.
- Gagalkan pembacaan kategori: saldo/transaksi tetap termuat, label cache dipakai, kategori tidak dikenal memakai label sementara.
- Logout dan ganti UID saat refresh; kategori akun lama tidak boleh muncul.
- Tinjau light/dark, keyboard, scroll, dan penanda bawaan/arsip. Kategori bawaan tidak dapat diedit/diarsipkan.
- Rules: tolak lintas UID, categoryId/type tidak cocok, kategori arsip untuk create/pergantian kategori, field tambahan, perubahan type/createdAt, dan delete kategori.

Belum diuji — menunggu pengujian manual pengguna.
