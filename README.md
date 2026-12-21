# Kait Muse Multi

Container Android multi-akun untuk muse.ai dengan isolasi sesi penuh per
profil, tampilan kertas-tinta yang tenang, dan pemantauan kuota tiap akun.

Dibuat oleh Wahyu Adam Husaeni.

## Perubahan terbaru (v0.1.2)

- Identitas visual baru dari ikon peluncur: kertas krem, tinta gelap, dan
  satu aksen amber. Kartu datar bergaris tipis tanpa bayangan, tag bersudut
  kecil (bukan kapsul), angka kuota monospasi, dan meter kuota sepuluh blok.
- Tema Sistem, Terang, dan Gelap bisa dipilih di tab Setelan. Palet terang
  dan gelap sama-sama lulus kontras WCAG AA.
- Setiap layar punya judul, subjudul, dan state kosong/memuat/galat yang
  jelas. Monitor tidak lagi menampilkan angka nol palsu saat masih memuat.
- Keamanan WebView: navigasi utama dibatasi ke domain Muse dan penyedia
  login tepercaya, tautan lain dibuka di browser luar, sehingga halaman
  asing tidak pernah mendapat akses ke jembatan JavaScript KaitBridge.
- Kuota lebih lengkap: status tanpa batas, kuota habis, top up, tanggal
  reset, cek sesi login, dan penanda "Data lama" bila sinkron gagal.
- Dukungan WebView diperiksa: bila profil terpisah belum didukung, aplikasi
  menjelaskan batasannya dan menawarkan pembaruan Android System WebView.
  Penghapusan profil WebView yang tertunda dicoba ulang otomatis.
- Tab Grup lebih andal: baseline balasan diambil setelah halaman siap,
  pengiriman dibatalkan bersih saat tombol Hentikan ditekan, dan hasil
  pemantauan tidak bisa menimpa sesi baru.
- Kunci PIN: jeda 30 detik setelah 5 percobaan salah, konfirmasi sebelum
  mematikan PIN, dan opsi biometrik hanya tampil bila perangkat mendukung.
- Workspace: bar bawah berisi Chat, Cari, Beranda, Muat, Menu, dan Lainnya
  dengan umpan balik bila elemen web Muse tidak ditemukan.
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
  back mengikuti riwayat halaman, bar atas berisi ganti akun cepat dan
  sinkron kuota, serta bar bawah berisi Chat, Cari, Beranda, Muat, Menu,
  dan Lainnya yang memicu elemen web muse.ai.
- **Kartu akun**: kartu datar bergaris tipis, avatar dari galeri, 8 pilihan
  warna kartu dengan indikator kontras, pencarian akun, urutan sisa kuota,
  kartu akun dengan sisa kuota terbanyak, dan pita "Pindah cepat" bila
  akun lebih dari dua.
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
- **Kunci aplikasi**: PIN 4 sampai 8 digit, jeda 30 detik setelah 5 kali
  salah, kode pemulihan sekali tampil untuk reset PIN tanpa menghapus sesi,
  serta opsi buka kunci biometrik bila perangkat mendukung.
- **Tema**: ikuti sistem, terang, atau gelap, dengan palet kertas, tinta,
  dan satu aksen amber yang sama di semua layar.
- **Ekspor dan impor profil**: daftar nama dan warna kartu dalam JSON,
  tanpa sesi login, cookies, atau kata sandi. Versi file divalidasi saat
  impor.

## Cara Pakai

1. Pasang APK dari GitHub Releases atau artifact Actions.
2. Buka aplikasi, ketuk **Tambah Akun**, beri nama dan warna.
3. Login muse.ai di profil itu. Ulangi untuk akun berikutnya.
4. Ketuk kartu untuk membuka akun, atau pakai pita "Pindah cepat" dan
   dropdown nama akun di workspace untuk berpindah cepat.
5. Ketuk **Sinkronkan kuota** di kartu untuk memperbarui kuota akun itu,
   atau **Sinkronkan semua** untuk semuanya.
6. Pilih tema dan aktifkan PIN di tab Setelan bila perangkat dipakai
   bergantian.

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
  ui/                    tema kertas-tinta-amber dan layar Akun, Grup, Monitor, Setelan
  update/                pemeriksa dan pengunduh GitHub Releases
```

Lihat [DESIGN.md](DESIGN.md) untuk palet, tipografi, dial, dan alasan
keputusan desain.

## Lisensi

MIT, lihat [LICENSE](LICENSE). Copyright (c) 2026 Wahyu Adam Husaeni.
