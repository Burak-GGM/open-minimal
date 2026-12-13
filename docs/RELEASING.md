# OpenMinimal 1.1.0 · İlk Google Play sürümü

Bu paket mağaza başvurusu için hazırlandı. Google Play’e gönderim, test kanalı ve üretim sürümü yayıncı tarafından yönetilir.

| Alan | Değer |
|---|---|
| Uygulama | OpenMinimal |
| Uygulama kimliği | `org.openminimal.launcher` |
| Sürüm | 1.1.0 · 103 |
| Android | En düşük API 29 · hedef 36 · derleme 37 |
| Mağaza kategorisi önerisi | Kişiselleştirme |
| Fiyat ve reklam | Ücretsiz · reklam yok · uygulama içi satın alma yok |
| Destek ve gizlilik | burakserce001@gmail.com |
| Ana dil ve çeviri | İngilizce (ABD), Türkçe |
| Giriş | Hesap veya test hesabı gerekmez |

## Teslim dosyaları

- `app/build/outputs/bundle/release/app-release.aab` imzalı mağaza paketidir. Google Play’e yalnızca AAB yüklenir.
- `app/build/outputs/apk/release/app-release.apk` aynı uygulamanın telefona doğrudan kurulan sürümüdür.
- `store/en-US` ve `store/tr-TR` başlığı, kısa ve tam açıklamayı, sürüm notlarını içerir.
- `store/artwork` mağaza simgesini ve özellik görselini içerir. İngilizce mağaza girişi için `store/en-US/phone` içindeki sekiz PNG’yi numara sırasıyla kullanın. Dilerseniz `store/en-US/alternatives` içindeki iki listeden birini başka bir ekranın yerine koyun. Her görselin İngilizce açıklaması `store/en-US/phone-alt-text.txt` içinde. `store/phone` README’de kullanılan ham ekran görüntülerini saklar. [Google Play görsel kuralları](https://support.google.com/googleplay/android-developer/answer/9866151?hl=en)
- `store/video/openminimal-en.mp4` ve `store/video/openminimal-tr.mp4` 24 saniyelik sessiz tanıtımlardır. İlgili dildeki videoyu YouTube’a yükleyip bağlantısını mağaza girişine ekleyin. [Google Play tanıtım videosu](https://support.google.com/googleplay/android-developer/answer/9866151?hl=en)
- `store/privacy.html` uygulama içi politikadan üretilen iki dilli bağımsız sayfadır.
- `build/play/OpenMinimal-1.1.0-source.zip` sürüm kaynaklarıdır. Özel anahtar ve imzalama ayarları dahil değildir.
- `build/play/OpenMinimal-1.1.0-play-kit.zip` AAB, metinler, görseller, iki tanıtım videosu, politika, kaynak arşivi ve bu kılavuzu birlikte saklar. Bu arşiv kişisel hazırlık içindir.
- `app/build/outputs/mapping/release/mapping.txt` dosyasını hata izlerini çözmek için sürüme göre özel olarak arşivleyin.

## Başvurudan önce

1. Gizlilik sayfasını herkese açık, oturum gerektirmeyen, düzenlenemeyen bir HTTPS adresine koyun. Bağlantıyı gizli sekmede ve telefonda deneyin. Play Console'a bu URL’yi ve destek adresini girin. Uygulamada Ayarlar → Hakkında → Gizlilik politikası çevrimdışı çalışır. [Kullanıcı verileri politikası](https://support.google.com/googleplay/android-developer/answer/10144311?hl=en)
2. Mevcut GPLv3 lisansını ve üçüncü taraf bildirimlerini koruyun. Burada seçilen dağıtım yolu için bu sürümün derlenebilir kaynak arşivini alıcılara ücretsiz sunun. İndirme konumunu uygulama dağıtımının yanında açıkça belirtin. Eski arşivlerin üstüne yeni sürümleri yazmayın. Kaynakları alan kişiler de lisans kapsamında yeniden dağıtabilir. [GPLv3 §6(d)](https://www.gnu.org/licenses/gpl-3.0.html#section6)
3. Uygulama kimliğinin ve sürüm kodunun Play Console’da uygun olduğunu doğrulayın. Telefona kurulan APK’nın gelecekte Play’den de güncellenmesi isteniyorsa Play App Signing kurulumunda mevcut **uygulama imzalama anahtarı** ile uyumu koruyun. Yükleme anahtarı ayrı olabilir. Özel anahtarı, yerel ayarları ve parolaları paylaşmayın. [Android imzalama belgeleri](https://developer.android.com/studio/publish/app-signing)
4. Hesabın test koşullarını, [hedef API şartını](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en-GB_ALL) ve ülkeleri doğrulayın. Önce dahili test ve lansman öncesi raporu kontrol edin. 13 Kasım 2023 sonrasında açılan ve kurala tabi bireysel hesaplarda üretim erişimi için en az 12 katılımcının 14 gün kesintisiz kapalı testte kalması gerekir. [Test şartları](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en-419)
5. Yaş derecelendirmesi, hedef kitle, reklam, uygulama erişimi, veri güvenliği ve istenen diğer beyanları yetkili yayıncı onaylamalı. Aşağıdaki notlar uygulamanın teknik davranışını özetler. Onay veya inceleme garantisi vermez.

## İzin ve veri beyanları

- Uygulama özel bir sunucuya, reklam veya analiz SDK’sına veri göndermiyor. Kullanıcı hesabı oluşturulmuyor. Uygulama listesi, düzen, gizleme tercihleri ve kullanım sayıları yerel tutuluyor. Son paketin bağımlılıklarını ve tüm veri akışlarını [Veri güvenliği tanımlarına](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en) göre kontrol edin.
- Kişi araması ve takvim etkinlikleri isteğe bağlıdır. Kullanım erişimi Odak özellikleri içindir. Bildirim erişimi rozet ve medya denetimleri sağlar. Ayrı açılan önizlemeler bildirim içeriğini bellekte kullanır. Erişim reddedildiğinde temel başlatıcı kullanılabilmeli.
- Sistem, gizli liste için cihaz kimlik doğrulamasını yönetir. Gizleme yalnızca başlatıcıyı etkiler. Dosya yedekleri şifrelenmez. Yedekleme, paylaşma, tarayıcı ve sesli arama gibi kullanıcının başlattığı işlemlerde seçilen dış uygulamaların veri akışını ayrıca gözden geçirin. Çevrimdışı mod web aramasına yönlendirmeyi kapatır.
- `AccessibilityService` erişilebilirlik aracı olarak işaretlenmemiştir. Etkinleştirmek isteğe bağlıdır. Yalnızca seçilen hareket ile ekranı kilitler veya bildirim panelini açar. Pencere içeriği veya erişilebilirlik olayları istenmez. Mağaza açıklamasındaki kullanım bildirimini koruyun. [Hizmet beyanı ve video şartları](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en-GB)

### İnceleme videosu için çekim planı

1. Deneme cihazında boş alana basılı tutup ana ekran ayarlarından hareketleri açın. Çift dokunma için ekranı kilitlemeyi seçin.
2. Uygulamadaki açıklamayı okunur tutun. Önce iptal ederek uygulamanın çalışmaya devam ettiğini gösterin. Tekrar açıp onay verdikten sonra Android erişilebilirlik ayarlarına geçişi ve hizmeti etkinleştirmeyi gösterin.
3. Ana ekranda hareketin kilitlemeyi tetiklediğini ve bildirim paneli hareketini gösterin. Kişisel bildirimleri ve PIN girişini kaydetmeyin. Android ayarlarından erişimi geri alın.
4. İnceleyicinin erişebildiği bir video bağlantısını beyana ekleyin. Tanıtım videolarından ayrı hazırlanacak bu hizmet gösterimi pakete dahil değildir.

## Tekrarlanabilir derleme ve denetim

JDK 17 veya 21, Android SDK 37 ve Gradle sarmalayıcısını kullanın. SDK için `ANDROID_HOME` ayarlayın. İmzalama varsa `keystore.properties` proje kökünde ve sürüm kontrolü dışında tutulur. Anahtarsız olarak geliştirme APK’sı ve imzasız sürüm üretilebilir. Sonraki yayınlarda `versionCode` değerini artırın.

```sh
./gradlew --no-daemon -Pkotlin.compiler.execution.strategy=in-process --max-workers=2 \
  testDebugUnitTest assembleDebug lintDebug lintRelease assembleRelease bundleRelease
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
zipalign -c -P 16 4 app/build/outputs/apk/release/app-release.apk
jarsigner -verify app/build/outputs/bundle/release/app-release.aab
bundletool validate --bundle=app/build/outputs/bundle/release/app-release.aab
python3 scripts/prepare-play.py
```

`debug` ve `perf` paket kimliği `org.openminimal.launcher.dev` kullanır. Normal sürüm verileriyle karışmaz. Aynı kimlikte imza uyuşmazlığı varsa kurulumu durdurun. Verileri korumak için uygulamayı kaldırmayın.

## Cihaz kabul kontrolü

- Android 10 ve 16 üzerinde temiz kurulum, 102 → 103 güncellemesi, uygulama yeniden açılışı ve varsayılan ana ekran geçişini kontrol edin.
- Kurulumu hem atlayın hem de gelişmiş ayarları deneyin. Varsayılan durumdayken tekrarlanan kurulum mevcut uygulamaları korumalı.
- Preset Mağazası’nı kurulumdan, uygulama çekmecesinden ve Ayarlar’dan açın. Simgeyi gizleyip Ayarlar’dan geri getirin. Bir tasarımı kendi arka planınızla ve eşleşen duvar kâğıdıyla deneyin. Uygulama konumlarını ve Geri al işlemini kontrol edin.
- Dikey listede favoriyi kaldırıp geri alın. Izgarada simgeyi klasöre taşıyın. Widget ekleme, yapılandırma, boyut sınırları, iptal ve kaldırmayı deneyin.
- Glass ve stok simgeleri, büyük yazı tipi, TalkBack, İngilizce ve Türkçeyi kontrol edin. Kişi, takvim ve bildirim izinlerini hem kabul hem reddetme yollarında deneyin.
- Cihaz kilidi açık ve kapalıyken gizli uygulama yönetimini, yedek dışa aktarmayı, iş profili ve Özel Alan ayrımını doğrulayın. İzin gerektiren testler yalnızca deneme verileriyle yapılmalı.
