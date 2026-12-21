# Desain Kait Muse Multi

Dokumen ini mencatat arah visual, palet, tipografi, dial, dan alasan setiap
keputusan desain. Sumber acuan: ikon peluncur Kait Muse Multi (kertas krem,
tinta gelap, monogram K di atas ubin amber).

## Arah (Design Read, R-37)

Buku catatan akun: alat kerja tenang untuk memantau banyak akun Muse, bukan
halaman pemasaran. Setiap layar adalah satu halaman ledger dengan judul
tegas, garis tipis pemisah, dan angka monospasi yang sejajar.

**Dial:** ENERGY 2 / RHYTHM 2 / MOTION 1.

- ENERGY 2: antarmuka rapat dan fungsional, tanpa dekorasi besar.
- RHYTHM 2: jarak 14dp antarbagian, 16dp tepi layar, satu aksen per layar.
- MOTION 1: hanya transisi bawaan Compose dan progress indeterminate; tidak
  ada animasi dekoratif, sehingga tidak mengganggu pembacaan kuota.

## Palet

Tiga warna inti (kertas, tinta, permukaan) ditambah satu aksen amber dan
dua warna status nyata (hijau sehat, merah bahaya). Semua rasio dihitung
dengan rumus luminansi relatif WCAG 2.x.

### Terang

| Token | Hex | Pemakaian | Kontras terukur |
|---|---|---|---|
| Paper | `#FBF7EE` | latar layar | Ink 16.88:1, Muted 5.54:1, Accent 5.39:1 |
| Surface | `#FFFFFF` | kartu, bar | Ink 18.05:1, Muted 5.92:1, Accent 5.77:1 |
| SurfaceAlt | `#F3EDDF` | isian, trek meter | Ink 15.46:1, Muted 5.07:1, Accent 4.94:1 |
| Ink | `#191610` | teks utama | semua latar di atas lulus |
| Muted | `#6B6357` | teks sekunder | lulus di Paper, Surface, SurfaceAlt |
| Line | `#E4DCCB` | garis pemisah dekoratif | bukan teks |
| LineStrong | `#8C7F68` | batas kontrol, garis tombol sekunder | 3.92:1 di Surface, 3.67:1 di Paper (non-teks, ambang 3:1) |
| Accent | `#9A5400` | teks aksen, tombol ghost, tautan | 5.39:1 di Paper, 5.77:1 di Surface, 4.94:1 di SurfaceAlt |
| AccentFill | `#FFB000` | tombol utama, monogram | OnAccentFill 10.12:1 |
| OnAccentFill | `#1A1206` | teks di atas AccentFill | 10.12:1 |
| AccentSoft | `#FBEBCB` | kartu akun terbaik, indikator nav | OnAccentSoft 11.00:1 |
| OnAccentSoft | `#4A2A00` | teks di atas AccentSoft | 11.00:1 |
| Good | `#1E7A52` | meter sehat, tag baik | GoodSoft 4.57:1, Surface 5.30:1 |
| GoodSoft | `#DFF3E7` | latar tag baik | 4.57:1 |
| Danger | `#C62828` | galat, aksi berbahaya | DangerSoft 4.60:1, Surface 5.62:1 |
| DangerSoft | `#FBE3E0` | latar tag bahaya, tombol bahaya | 4.60:1 |
| OnDanger | `#FFFFFF` | teks badge belum dibaca | 5.62:1 |

### Gelap

| Token | Hex | Pemakaian | Kontras terukur |
|---|---|---|---|
| Paper | `#121110` | latar layar | Ink 16.46:1, Muted 7.30:1, Accent 11.07:1 |
| Surface | `#1C1A17` | kartu, bar | Ink 15.15:1, Muted 6.72:1, Accent 10.19:1 |
| SurfaceAlt | `#26231E` | isian, trek meter | Ink 13.66:1, Muted 6.06:1, Accent 9.18:1 |
| Ink | `#F5EFE2` | teks utama | semua latar lulus |
| Muted | `#A8A095` | teks sekunder | lulus di semua permukaan |
| Line | `#35312A` | garis pemisah dekoratif | bukan teks |
| LineStrong | `#8A8175` | batas kontrol | 4.53:1 di Surface, 4.92:1 di Paper (non-teks) |
| Accent | `#FFB86B` | teks aksen, tombol ghost | 11.07:1 di Paper, 10.19:1 di Surface, 9.18:1 di SurfaceAlt |
| AccentFill | `#FFB000` | tombol utama, monogram | OnAccentFill 10.12:1 |
| OnAccentFill | `#1A1206` | teks di atas AccentFill | 10.12:1 |
| AccentSoft | `#3A2A12` | kartu akun terbaik, indikator nav | OnAccentSoft 10.88:1 |
| OnAccentSoft | `#FFE0B0` | teks di atas AccentSoft | 10.88:1 |
| Good | `#5FD3A0` | meter sehat, tag baik | GoodSoft 7.56:1, Surface 9.35:1 |
| GoodSoft | `#143126` | latar tag baik | 7.56:1 |
| Danger | `#FF8A80` | galat, aksi berbahaya | DangerSoft 6.61:1, Surface 7.61:1 |
| DangerSoft | `#3A1F1C` | latar tag bahaya, tombol bahaya | 6.61:1 |
| OnDanger | `#2A0A0A` | teks badge belum dibaca | 8.03:1 |

Warna kartu avatar (8 pilihan pengguna) tidak memakai teks tetap: inisial
memakai `readableOn()` yang memilih tinta gelap atau putih berdasarkan
kontras terhitung.

## Tipografi

- Font sistem Android (SansSerif) untuk semua teks: cepat, sudah dikenal,
  tanpa unduhan font tambahan.
- Monospace hanya untuk angka kuota, statistik Monitor, dan kode pemulihan
  supaya digit sejajar antarbaris.
- Skala: headline 26sp, judul layar 21sp, judul kartu 18sp, judul bagian
  15sp, isi 14-15sp, kecil 12sp, label 11sp. Label bar bawah workspace 11sp
  dengan kata pendek (Muat, Menu) supaya muat di 6 kolom pada layar 320dp.

## Bentuk, Spasi, Gerak

- Radius: kartu 14dp, tombol dan kolom isian 12dp, tag status 6dp (bukan
  kapsul), avatar 26% sisi.
- Kartu datar: permukaan + garis 1dp, tanpa bayangan sama sekali.
- Target sentuh minimal 48dp untuk semua tombol, ikon, baris setelan, dan
  baris penerima Grup.
- Jarak: 16dp tepi layar, 14dp antarkartu, 16dp padding dalam kartu.
- Tema default mengikuti sistem, dengan pilihan Terang dan Gelap di Setelan.
  Status bar dan navigation bar mengikuti tema lewat `WindowCompat`.

## Komponen

- `KaitCard`: kolom datar bergaris; versi `onClick` memakai Role.Button.
- `KaitButton`: Primary (AccentFill), Secondary (Surface + garis
  LineStrong), Ghost (teks Accent), Danger (DangerSoft + Danger).
- `KaitTag`: label status bersudut 6dp dengan empat nada (Neutral, Accent,
  Good, Danger).
- `QuotaMeter`: 10 blok, masing-masing 10% pemakaian; hijau di bawah 70%,
  amber 70-89%, merah 90% ke atas; semantik progress bar untuk TalkBack.
- `SectionHeader` dan `ScreenHeader`: judul + garis tipis, motif ledger.
- `SettingRow`: seluruh baris dapat diketuk, Role.Switch, Switch bawaan.
- `ConfirmDialog`: konfirmasi aksi berbahaya dengan tombol bahaya.
- `EmptyState`: judul, penjelasan, dan aksi opsional.

## Alasan Keputusan (R-31)

- **Warna:** kertas krem dan tinta gelap diambil langsung dari ikon
  peluncur; amber adalah satu-satunya aksen supaya status hijau/merah tetap
  terbaca sebagai status, bukan hiasan.
- **Kartu datar tanpa bayangan:** daftar akun padat; bayangan di semua kartu
  membuat layar terasa mengambang dan mengaburkan hierarki. Garis 1dp dan
  warna permukaan sudah memisahkan kartu dari kertas.
- **Tag bersudut 6dp:** membedakan status dari tombol dan menghindari bentuk
  kapsul seragam di semua elemen.
- **Angka monospasi:** sisa kuota dan statistik dibandingkan antarbaris;
  digit monospasi mencegah lebar berubah saat nilai diperbarui.
- **Meter 10 blok:** sisa kuota terbaca sekilas tanpa membaca angka, dan
  konsisten dengan motif ledger.
- **Tipografi sistem:** aplikasi utilitas harus ringan dan akrab; karakter
  datang dari palet dan garis, bukan dari font kustom.
- **Spasi 16/14/16:** ritme tetap dan cukup lega untuk target sentuh 48dp.
- **Gelap sebagai pilihan, bukan paksa:** default mengikuti sistem Android;
  kedua palet diuji kontras dan tata letaknya.
- **Gerak minimal:** satu-satunya animasi adalah progress indeterminate;
  tidak ada animasi masuk yang memperlambat pembacaan.
- **Ikon Material standar:** setiap ikon punya pasangan teks atau
  `contentDescription`; tidak ada ikon dekoratif tanpa makna.
- **Warna avatar 8 pilihan:** preferensi pengguna dari versi sebelumnya
  dipertahankan, tetapi teks inisial dihitung otomatis agar kontras.

## Verifikasi

Lihat ringkasan verifikasi di laporan akhir dan tangkapan layar emulator
`Medium_Phone_API_36.1` (light dan dark, semua tab, dialog, layar kunci).
