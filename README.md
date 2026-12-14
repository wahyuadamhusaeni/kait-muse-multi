# Kait Muse Multi

Container Android multi-akun untuk muse.ai dengan isolasi sesi penuh per
profil, gaya modern yang bersih, dan pemantauan kuota tiap akun.

Dibuat oleh Wahyu Adam Husaeni.

## Perubahan v0.1.2

- Gaya modern yang bersih: permukaan lembut, sudut membulat besar,
  bayangan halus, aksen indigo, mode gelap mengikuti sistem.
- Header diberi jarak aman status bar di semua layar.
- Navigasi workspace didesain ulang: bar atas ringkas dan bar bawah
  berisi Chats, Search, Beranda, Muat Ulang, Settings, dan Lainnya.
- Update in app: cek pembaruan otomatis saat aplikasi dibuka, dialog
  versi baru dengan catatan rilis, unduh APK dengan progress dan
  validasi ukuran, izin install dicek sebelum unduh.

## Perubahan v0.1.1

- Perbaikan bug blank putih saat membuka akun: WebView sekarang dibuat
  dari context Activity di dalam workspace, diberi ukuran penuh,
  di-resume saat tampil, dan dimuat ulang sekali bila halaman terlanjur
  selesai sebelum view terpasang.
- Indikator loading dan kartu error dengan tombol Muat Ulang, tidak ada
  lagi layar putih diam. Renderer WebView yang mati dibuat ulang otomatis.
- Kode pemulihan PIN: ditampilkan sekali saat PIN dibuat, bisa dipakai
  reset PIN di layar kunci tanpa menghapus sesi akun.
- Sinkron kuota semua akun berjalan berurutan dan menunggu halaman siap,
  akun yang sedang terbuka tidak lagi terbuang dari kolam WebView.
- Tab Grup tidak lagi menampilkan balasan lama sebagai balasan baru dan
  selesai memantau saat teks balasan stabil.
- Perbaikan unduhan memakai cookies profil yang benar, tautan skema
  lain dibuka aplikasi luar, popup login diarahkan ke WebView yang sama,
  avatar foto besar tidak lagi berisiko kehabisan memori, dan auto-update
  memeriksa izin pemasangan aplikasi.

## Fitur

- **Multi-profil terisolasi**: tambah, ubah nama, hapus, dan reset sesi
  profil. Cookies dan storage tiap akun terpisah lewat ProfileStore
  androidx.webkit, jadi banyak akun Muse bisa login bersamaan.
- **Workspace WebView**: upload file, unduhan ke folder Download, tombol
  back mengikuti riwayat halaman, toolbar atas berisi Home, ganti akun
  cepat, muat ulang, serta pintasan Chats, Search, dan Settings yang
  memicu elemen web muse.ai.
- **Kartu akun modern**: permukaan lembut, sudut membulat besar, bayangan halus, aksen indigo, mode gelap mengikuti sistem
  dan bayangan keras, grid mini semua akun, pencarian akun, avatar dari
  galeri, dan 8 pilihan warna kartu.
- **Kuota otomatis**: sinkron Weekly dan Additional Tokens beserta tanggal
  reset, dibaca dari sesi muse.ai yang sudah login tanpa membuka menu
  pengaturan web.
- **Deteksi akun**: nama akun atau companion yang sedang login tampil di
  kartu, lengkap dengan status VM dan indikator sesi kedaluwarsa.
- **Badge dan notifikasi**: pesan belum dibaca dan approval tertunda
  dihitung per akun, dengan notifikasi Android yang membuka akun terkait.
- **Tab Monitor**: RAM perangkat, heap aplikasi, storage, latensi
  muse.ai, versi WebView, ringkasan VM, unread, approval, serta kuota
  dan scheduled tasks per akun.
- **Bebaskan RAM**: WebView akun ditutup dari memori tanpa menghapus sesi
  login.
- **Tab Grup**: satu prompt dikirim paralel ke beberapa akun terpilih dan
  balasannya dipantau lokal di perangkat, tanpa server perantara.
- **Auto-update**: memeriksa GitHub Releases repo ini, mengunduh APK baru,
  dan membuka installer Android. Berfungsi penuh setelah repo publik.
- **Kunci aplikasi**: PIN 4 sampai 8 digit dengan opsi buka kunci
  biometrik sidik jari atau wajah.
- **Ekspor dan impor profil**: daftar nama dan warna kartu dalam JSON,
  tanpa sesi login, cookies, atau kata sandi.

## Cara Pakai

1. Pasang APK dari GitHub Releases atau artifact Actions.
2. Buka aplikasi, ketuk **Tambah Akun**, beri nama dan warna.
3. Login muse.ai di profil itu. Ulangi untuk akun berikutnya.
4. Ketuk kartu untuk membuka akun, atau pakai grid mini dan dropdown di
   toolbar untuk berpindah cepat.
5. Ketuk **Sinkron Kuota** di kartu untuk memperbarui kuota akun itu, atau
   **Sinkron Semua Kuota** untuk semuanya.
6. Aktifkan PIN di tab Setelan bila perangkat dipakai bergantian.

Catatan: fitur kuota, badge, dan Grup membaca halaman muse.ai yang
sedang login. Bila tampilan web Muse berubah besar, bagian itu mungkin
perlu penyesuaian.

## Build

Prasyarat: JDK 17 dan Android SDK platform 35.

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

APK debug ada di `app/build/outputs/apk/debug/`.

Build release bertanda tangan: salin `keystore.properties.example` menjadi
`keystore.properties`, isi lokasi dan kata sandi keystore, lalu:

```bash
./gradlew assembleRelease
```

Di GitHub Actions, workflow **Build APK** berjalan tiap push ke main dan
mengunggah APK debug sebagai artifact. Workflow **Release APK** berjalan
saat tag `v*` didorong, membangun APK release, dan menerbitkannya ke
GitHub Releases. Keystore release disimpan sebagai GitHub Secrets
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, dan `KEY_PASSWORD`,
tidak pernah masuk repo.

## Struktur

```text
app/src/main/java/id/kakait/musemulti/
  MainActivity.kt        navigasi, kunci aplikasi, pemilih file
  data/                  model profil, kuota, penyimpanan, PIN
  web/                   pool WebView multi-profil, bridge, notifikasi
  ui/                    tema modern dan layar Akun, Grup, Monitor, Setelan
  update/                pemeriksa dan pengunduh GitHub Releases
```

## Lisensi

MIT, lihat [LICENSE](LICENSE). Copyright (c) 2026 Wahyu Adam Husaeni.
