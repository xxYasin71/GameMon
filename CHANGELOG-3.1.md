# GameMon 3.1.1

## Changes
- Added System / Light / Dark appearance mode selection for the 16 preset themes.
- Added adaptive light and dark surface palettes while preserving each preset's accent colors.
- Added independently stored custom light and dark color palettes.
- Added a persistent game shortcut/profile list.
- Added installed-app selection for game profiles, plus manual package-name entry.
- Added launch and remove actions for saved game profiles.
- Added launcher intent visibility query for installed-app selection.
- Preserved the existing overlay service, metric sampler, root manager, and existing preference keys.
- GPU load, frequency, and temperature metrics are retained and selectable; unsupported hardware paths remain unavailable rather than displaying fabricated values.
- Updated app version to 3.1.1 (versionCode 5).

## Not included / not yet verified
- Per-game automatic profile activation and play history.
- Physical-key mapping and touch injection.
- Audio EQ and screen recording center.
- Real-device testing on HyperOS 4 / Android 17.
- Android Gradle build: this environment does not contain Android SDK / Gradle, so a successful APK build could not be verified here.


## Follow-up correction
- Restored GPU metrics to the selectable metric order and enabled-set parser. Existing saved GPU selections are now retained instead of being silently discarded.

## GameMon 3.2.0 — oyun araçları entegrasyonu
- Usage Access izni verildiğinde oyun öne geldiğinde profil sayaçları ve ölçüm aralığı otomatik uygulanır; oyun oturumları sonlandırıldığında önceki genel ayarlar geri yüklenir.
- Oyun oturumu geçmişi yerel olarak saklanır ve temizlenebilir. Takip için yüzen pencere/OverlayService açık olmalıdır.
- Erişilebilirlik tabanlı ses tuşu eşleme eklendi: ses açma/kapama tuşları oyun profili açıkken ateş/nişan koordinatlarına dokunma hareketi yollar. Güç tuşu eşlemesi Android güvenlik kısıtları nedeniyle sunulmaz.
- Android MediaProjection ile ekran kaydı ve uygulama klasöründeki MP4 kayıtlarını listeleme/silme eklendi. Ses kaydı yapılmaz.
- Android Equalizer çıkış efektini destekleyen cihazlar için Dengeli/Bas/Vokal/Oyun hazır profilleri eklendi. Global ses efektleri OEM tarafından engellenebilir.
- GPU sayaçları ve önceki 16 tema korunmuştur.
