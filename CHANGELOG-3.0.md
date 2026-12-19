# GameMon 3.0 – Çalışma notları

## Bu pakette yapılanlar
- Mevcut tek sayfalı arayüz, 5 bölümlü alt gezinme yapısına ayrıldı: Ana Sayfa, Oyun, Tuşlar, Tema, Ayarlar.
- Mevcut ana sayfa gereksinim kontrolleri, overlay başlat/durdur, konum kilidi ve önizleme korundu.
- Mevcut 8 tema korunarak 8 yeni tema eklendi: Android Classic, HyperOS, Samsung One UI, iOS, Nothing OS, Glass Gaming, Nord, Cyberpunk. Hazır tema sayısı 16.
- GPU metrikleri varsayılanlardan ve sayaç seçim arayüzünden çıkarıldı; eski kaydedilmiş GPU seçimleri de yüklenmiyor.
- Uygulama sürümü 2.0 / versionCode 2'den 3.0 / versionCode 3'e yükseltildi.
- Tuş Eşleme sekmesi eklendi; doğrulanmamış dokunma enjeksiyonu işlevi varmış gibi gösterilmiyor.

## Henüz yapılmayanlar
- Tema başına ayrı açık/koyu palet editörü ve sistem moduna göre otomatik renk dönüşümü.
- Oyun başına otomatik profil ve oyun geçmişi.
- Gerçek tuş yakalama ve root dokunma enjeksiyonu.
- Ses merkezi / EQ.
- Ekran kayıt ve görüntü merkezi.
- Gerçek cihaz testleri.

## Derleme durumu
Bu çalışma ortamında Android SDK, Gradle ve Gradle Wrapper bulunmadığından `assembleDebug` çalıştırılamadı. Bu ZIP derlendiği doğrulanmış bir APK içermez. Android Studio veya GitHub Actions üzerinde derleme ve cihaz testi yapılmalıdır.
