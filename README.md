# BizMind AI v3.0 — Commercial UMKM POS & AI Business Intelligence

**BizMind AI** adalah aplikasi Android *Point of Sale (POS)* spesialis 3 sektor UMKM (**Retail & Minimarket**, **Coffee Shop & F&B**, serta **Layanan & Jasa**) yang terintegrasi dengan **OpenRouter Free AI Models**, **Cetak Struk Thermal Bluetooth ESC/POS**, **Buku Kasbon**, dan **Firebase Cloud**.

---

## Keunggulan Utama

1. **3 Antarmuka POS Spesialis & Terkunci Permanen Sejak Registrasi**
   - **POS Retail & Minimarket**: Scanner kamera multi-barcode (`1 Barang = Banyak Barcode`), *Smart Scan-to-Link*, kontrol stok fisik gudang, filter stok menipis, dan **Restok Cepat**.
   - **POS Coffee Shop & F&B**: Grid menu visual 2 kolom, mode *Dine-In / Take Away / Delivery*, pilih nomor meja cepat, chip catatan barista/dapur (*Less Ice, Less Sugar, Pedas*), serta **Open Bill** simpan/batalkan meja.
   - **POS Layanan & Jasa**: Mode antrian *Walk-In / Booking / Express*, pencatatan pelanggan & petugas/teknisi, kartu tiket layanan tanpa kerumitan stok gudang, serta simpan antrian kerja aktif.

2. **Pembayaran Lengkap, Tampil QRIS Toko Otomatis & Cetak Struk 3 Metode**
   - Mendukung **Tunai** (kalkulator kembalian & chip nominal cepat), **QRIS** (otomatis menampilkan gambar barcode QRIS statis toko di layar), **Transfer**, serta **Kasbon / DP**.
   - Saklar **Pajak PPN / PB1 Resto** & **Service Charge** opsional.
   - Cetak struk via **Printer Thermal Bluetooth ESC/POS (58mm/80mm)**, **Android Print Manager (Printer Wi-Fi / Simpan PDF Struk)**, dan **Struk Digital WhatsApp**.

3. **Pusat Operasional Kasir: Riwayat Nota, Void Struk, Tutup Kasir & Buku Kasbon**
   - **Riwayat Nota & Void**: Cetak ulang nota mana saja & fitur **Void Transaksi** yang otomatis mengembalikan stok gudang dan mengoreksi omzet harian.
   - **Tutup Kasir (Closing Shift)**: Rekonsiliasi uang fisik tunai di laci kasir (Modal Awal + Tunai + Pelunasan Kasbon − Pengeluaran Laci) terpisah dari uang masuk QRIS & Transfer.
   - **Buku Kasbon & Piutang**: Pengingat **Tagih Sopan via WhatsApp 1-Klik** dan pelunasan piutang terintegrasi.

4. **OpenRouter Free AI Business Consultant + Analitik Produk POS**
   - Terhubung ke `https://openrouter.ai/api/v1/chat/completions` dengan model AI gratis (`openrouter/free`, `Llama 3.3 70B`, `Gemma 3 27B`, `DeepSeek V3`).
   - Membaca angka laporan keuangan **sekaligus** daftar produk terlaris, margin per produk, dan stok menipis dari POS.

5. **Target Omzet, Kalkulator BEP, Export PDF/Excel (CSV) & PIN Keamanan Owner**
   - Pemisah hak akses karyawan kasir vs pemilik usaha menggunakan **PIN Owner 4–6 Digit** terenkripsi **AES-256**.
   - Kalkulator **Break-Even Point (Titik Impas Harian)**, *What-If Decision Simulator*, **Export Laporan PDF 1-Klik**, **Export Excel (CSV)**, serta **Mode Kasir Offline-First**.

---

## Pengembang
- **Nama**: Ashar Adittama
- **Kontak**: asharadittama26@gmail.com
