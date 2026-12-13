<p align="center">
  <img src="assets/readme/hero.png" width="100%" alt="OpenMinimal — Android için klasik ızgara ve dikey liste">
</p>

<p align="center">
  <strong>Android 10+</strong> &nbsp; · &nbsp; Kotlin + Jetpack Compose &nbsp; · &nbsp; Ücretsiz ve reklamsız &nbsp; · &nbsp; <a href="LICENSE">GPLv3</a>
</p>
<p align="center">
  <a href="https://github.com/Burak-GGM/open-minimal/raw/refs/heads/main/store/video/openminimal-tr.mp4"><strong>▶ 24 saniyelik tanıtımı izle</strong></a> &nbsp; · &nbsp;
  <a href="#derleme-ve-kurulum">Derleme ve kurulum</a> &nbsp; · &nbsp;
  <a href="PRIVACY.md#türkçe">Gizlilik</a> &nbsp; · &nbsp;
  <a href="README.md">English</a>
</p>

## İster klasik ızgara ister tek elle gezilen bir liste

OpenMinimal, Android için açık kaynaklı bir ana ekran uygulaması. Hafta içi takviminiz ve klasörleriniz elinizin altında olsun. Hafta sonu yalnızca favorilerinizi görmek için Ayarlar’dan dikey listeye geçin. **Her iki düzen de bıraktığınız gibi kalır.**

<p align="center">
  <a href="store/phone/08-glass.png"><img src="store/phone/08-glass.png" width="30%" alt="Cam stili, klasörler ve çerçevesiz simgeler"></a> &nbsp;
  <a href="store/phone/02-vertical.png"><img src="assets/readme/browse.gif" width="30%" alt="Favorilerden tüm uygulamalara kaydırarak geçiş"></a> &nbsp;
  <a href="store/phone/03-minimal.png"><img src="store/phone/03-minimal.png" width="30%" alt="Yalnızca uygulama adlarını gösteren minimal liste"></a>
</p>
<p align="center"><sub>Cam ızgara &nbsp; · &nbsp; Tek elle gezinme &nbsp; · &nbsp; Yalnızca uygulama adları</sub></p>

- **Klasik ızgara** &nbsp; Klasör oluşturmak için bir simgeyi diğerinin üzerine bırakın. İstediğiniz yerde boşluk bırakın, widget’ları boyutlandırın veya dock’u arama çubuğunun üstüne taşıyın.
- **Dikey liste** &nbsp; Favorilerinizi başparmağınızın eriştiği yere alın. Kenardaki harflerle bir uygulamaya atlayın veya listeyi kaydırarak tüm uygulamalara geçin. Favoriden kaldırmak için uygulamaya basılı tutun.
- **Her iki düzende** &nbsp; Boş alana basılı tutarak widget ekleyin veya ana ekran ayarlarını açın. Çevrimdışı arama yapın, stilinizi kaydedin veya düzeninizi bir dosyaya yedekleyin.

## Her ayrıntıyı ayrı seçin

**Minimal**, **Android**, **Cam** veya **Canlı** stiliyle başlayın. Cam dock’u korurken simgelerin çevresindeki halkaları kapatın. Arama çubuğunu yukarı taşıyın, tek renkli simgeler seçin veya etiketleri gizleyin.

<p align="center">
  <a href="store/phone/04-settings.png"><img src="store/phone/04-settings.png" width="30%" alt="Bağımsız düzen ve stil ayarları"></a> &nbsp;
  <a href="store/phone/06-search.png"><img src="store/phone/06-search.png" width="30%" alt="Arama çubuğu konumu ve şeklinin canlı önizlemesi"></a> &nbsp;
  <a href="store/phone/07-icons.png"><img src="store/phone/07-icons.png" width="30%" alt="Simge görünümü ve cam çerçeve ayarı"></a>
</p>

**Gelişmiş kurulum** isteğe bağlıdır. Altı bölümden dilediğinize geçebilir, değişiklikleri önizleyebilir ve istediğiniz anda bitirebilirsiniz. Tekrar açmak için **Ayarlar → Hakkında → Kurulumu yeniden çalıştır** yolunu izleyin.

| Yapmak istediğiniz | İzlenecek yol |
| --- | --- |
| Cam panelleri koruyup simge halkalarını kapatmak | Simgeler ve stil → Simgeler → Stili takip et → Simgelerin çevresinde cam çerçeve seçeneğini kapatın |
| Favorilerin üstüne takvim yerleştirmek | Dikey liste → Ana ekranı düzenle → Widget ekle |
| Yazmadan uygulama bulmak | Izgarada yukarı kaydırın veya listede harflerin üzerinden geçin |
| Kaldırma işlemini geri almak | Mesajdaki Geri al’a dokunun. Mesajı kapatmak için yana kaydırın. |

## Verileriniz

Hesap, reklam ve analiz yok. Düzeniniz cihazınızda saklanır. Kişiler, bildirim önizlemeleri, takvim ve Odak araçları isteğe bağlıdır. Web araması sorgunuzu başka bir uygulamaya aktarır ve kapatılabilir. Dışa aktarılan yedekler şifrelenmez. [Gizlilik politikasını okuyun](PRIVACY.md#türkçe).

## Derleme ve kurulum

JDK 17 veya 21 ve Android SDK 37 kullanın. SDK yolunu Android Studio’da veya `ANDROID_HOME` ile ayarlayın. Proje dizininde şu komutları çalıştırın.

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest lintDebug
```

`app/build/outputs/apk/debug/app-debug.apk` dosyasını Android 10 veya daha yeni bir cihaz ya da emülatöre kurun. Geliştirme paketi `org.openminimal.launcher.dev` ile normal paket `org.openminimal.launcher` birlikte çalışabilir. OpenMinimal’ı varsayılan yapmadan kurulumu deneyebilirsiniz.

### Katkıda bulunun

[Hata bildirirken](https://github.com/Burak-GGM/open-minimal/issues) Android sürümünü, seçtiğiniz düzen ve stili, ardından hatayı nasıl tekrarlayabileceğimizi belirtin. Ekran görüntülerinden kişisel bilgileri kaldırın. Çeviri için [İngilizce kaynakları](app/src/main/res/values) ve [Türkçe karşılıklarını](app/src/main/res/values-tr) inceleyebilirsiniz.

[Destek](mailto:burakserce001@gmail.com) &nbsp; · &nbsp; [Kaynak kod lisansı](LICENSE) &nbsp; · &nbsp; [AOSP, Lawnchair ve diğer katkılar](NOTICE)
