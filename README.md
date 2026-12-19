# GameMon

Oyun sırasında ekranın üstünde küçük, yarı saydam bir pencerede FPS, kare süresi, CPU yükü ve frekansı, sıcaklıklar, RAM ve pil bilgisini gösterir. Pencere, tema ve uygulama arayüzü baştan sona özelleştirilebilir. Ek kütüphane yok; yalnızca Kotlin standart kütüphanesi ve Android çerçevesi.

## Root (KernelSU Next)
Android, normal uygulamaların başka bir uygulamanın FPS'ini ya da CPU yükünü okumasına izin vermez. GameMon bu verileri **root** yetkisiyle (`su`) okur. KernelSU Next, KernelSU, SukiSU, APatch ve Magisk'in `su`'su ile çalışması beklenir; KernelSU Next hedeflenen yöneticidir.

- Uygulama açılınca otomatik root ister. KernelSU Next'in onay akışı sürüme göre değişir; pencere çıkmazsa KernelSU Next > Süper kullanıcı listesinden GameMon'u aç ve uygulamada "Root iste"ye bas.
- "KernelSU Next'i aç" düğmesi yöneticiyi açar, kurulu değilse indirme sayfasını açar.
- Ölçüm için tek bir kalıcı root kabuğu açık tutulur (her ölçümde yeni `su` süreci açılmaz). Pencere kapanınca kabuk da kapanır.

## APK üretme
**Bilgisayarda:** Android Studio ile bu klasörü aç, `Build > Build APK(s)`.
**Bilgisayarsız:** Klasörü bir GitHub deposuna yükle. `Actions > APK derle > Run workflow` çalıştır, bitince çıkan `GameMon-apk` dosyasını indir (içinden `app-release.apk`).

## Telefonda kurulum
1. GameMon'u kur ve aç. Root, üstte gösterme ve bildirim izinlerini ver.
2. "Pencereyi başlat"a bas, pencereyi sürükleyip yerleştir, "Konumu kilitle"yi aç.
3. HyperOS'ta pil için GameMon'u "Kısıtlama yok" yap ve son uygulamalarda kilitle, yoksa arka planda kapanabilir.

## Özelleştirme
- **Gösterilecek bilgiler:** FPS, kare süresi, CPU yük-frekans-sıcaklık, RAM (% ve GB), pil sıcaklığı, pil yüzdesi, gövde sıcaklığı. Her biri AÇIK/KAPALI düğmesiyle açılıp kapanır, ▲▼ ile sıralanır ve “Ad” ile pencerede görünen etiketi değiştirilebilir (örn. BAT → PİL). Düzen: gruplu, liste ya da yatay. Kapalı bilgi için hiçbir ölçüm komutu çalışmaz (pil tasarrufu).
- **Pencere görünümü:** yazı boyutu, arka plan koyuluğu, köşe yuvarlaklığı, çerçeve, yazı tipi, kalın değerler, ölçüm sıklığı (1/2/3/5 sn).
- **Uyarı eşikleri:** CPU sıcaklığı, pil, gövde, yük, RAM ve FPS düşüşü eşikleri.
- **Tema:** 16 hazır tema (Matrix, Siber, Okyanus, Kehribar, Kızıl, Mor, Mono, Gündüz, Android Classic, HyperOS, Samsung One UI, iOS, Nothing OS, Glass Gaming, Nord, Cyberpunk) ve 9 rengi tek tek ayarlanabilen özel tema (RGB kaydırıcı, HEX, hızlı renkler).
- **Arayüz:** düğme yüksekliği, köşe yuvarlaklığı, yazı boyutu, düğme stili.
- Üstteki **önizleme** her değişikliği anında gösterir.

## Ölçüm notları
- FPS, ön plandaki uygulamanın SurfaceFlinger TimeStats toplam kare sayacının iki örnek arasındaki farkından hesaplanır. Zaman, komutun çalıştığı anda okunan `/proc/uptime` ile ölçülür; böylece kabuk gecikmesi hesaba karışmaz. En az 1,8 sn'lik pencere kullanılır.
- CPU yükü `/proc/stat` farkından, CPU frekansı en yüksek çekirdekten okunur.
- CPU sıcaklığı sistemin termal servisinden (yoksa termal bölgelerin ortancasından) okunan işlemci sıcaklığıdır. Pil ve gövde sıcaklığı ayrıca gösterilir.
- Ekran kapalıyken ölçüm durur.

## Sorun giderme
Değerler boş ya da yanlışsa uygulamadaki "Sorun giderme" bölümünden "Rapor oluştur"a bas, oyuna geç, 10 sn bekle. Rapor otomatik kopyalanır.


## GameMon 3.0 arayüz güncellemesi
- Ana Sayfa, Oyun Merkezi, Tuş Eşleme, Kişiselleştirme ve Ayarlar alt gezinmesi eklendi.
- Mevcut 8 tema korunarak 8 yeni tema eklendi (toplam 16).
- GPU yükü, frekansı ve sıcaklığı sayaçları seçilebilir durumdadır. Cihaz ilgili sensörü/erişim yolunu sunmuyorsa gerçek değer yerine `--` gösterilir.
- Tuş Eşleme ekranı şu an teknik durum/plan ekranıdır. Android 17 + HyperOS üzerinde fiziksel tuş yakalama ve dokunma enjeksiyonu henüz doğrulanmadığı için çalışıyor olarak sunulmaz.
- Oyun geçmişi, otomatik oyun profilleri, ses merkezi ve kayıt merkezi bu sürümde henüz tamamlanmış değildir.

## GameMon 3.1.1 update

GameMon now includes System / Light / Dark appearance modes for the 16 preset themes and separately saved custom light/dark palettes and a persistent game shortcut manager. Games can be selected from installed launcher apps or added by package name, then launched or removed from the Game Center. Existing overlay and measurement code has been retained.

The following features remain future work: automatic per-game profile activation, play history, physical-key mapping/touch injection, audio EQ, and recording management. These are not represented as completed functionality.


### 3.1.1 correction
- GPU load, frequency and temperature entries are restored to the selectable metric list. Previously saved GPU selections are no longer discarded by preference parsing.
- If a device does not expose a readable GPU sensor path, the UI reports the value as unavailable; no synthetic GPU readings are generated.


## GameMon 3.2.0 — oyun araçları
- Oyun profili düzenlemesi: her oyun için ölçüm aralığı ve açık sayaçlar ayrı kaydedilir. Usage Access izni ve GameMon yüzen penceresi açıkken oyun öne geldiğinde profil otomatik uygulanır; oyundan çıkınca önceki genel ayarlar geri yüklenir.
- Oyun geçmişi: tamamlanan oturumların süresi yerel olarak kaydedilir. Geçmiş, oyun oturumu algılaması için Kullanım erişimi gerektirir.
- Tuş eşleme: Android Erişilebilirlik hizmeti etkinleştirildiğinde ses açma tuşu ateş, ses kısma tuşu nişan dokunuşu gönderir. Eşleme koordinatları yüzde olarak ayarlanır. Güç tuşu Android tarafından güvenlik nedeniyle eşlenemez; oyunlar erişilebilirlik dokunuşlarını engelleyebilir. Anti-cheat atlatma yapılmaz.
- Ses merkezi: Android Equalizer API üzerinden Dengeli/Bas/Vokal/Oyun profilleri denenir. Bazı üretici yazılımları global çıkış efektini engeller; böyle bir durumda uygulama başarısız olduğunu bildirir.
- Ekran kaydı: Android MediaProjection onayıyla sessiz MP4 ekran kaydı yapılır; dosyalar uygulamanın özel Movies klasörüne kaydedilir ve uygulama içinden listelenip silinebilir.
- Bu özellikler Android cihazda izin verildikten sonra kullanılabilir. Derleme ortamında Android SDK bulunmadığı için bu kaynak arşivinin APK derlemesi bu oturumda doğrulanamamıştır. Gerçek cihaz/oyun uyumluluğu ayrıca test edilmelidir.
