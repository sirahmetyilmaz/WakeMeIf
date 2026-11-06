# ⏰ Uyandır

Seçtiğin uygulamalara (WhatsApp, Gmail, Outlook, SMS, Telegram…) önemli bir mesaj geldiğinde,
telefon sessizde olsa bile **alarm çalan** küçük bir Android uygulaması.

## Özellikler
- **Kurallar:** her kural için ayrı uygulama, anahtar kelime, kişi/numara, saat aralığı ve gün seçimi
- Türkçe karakter ve büyük/küçük harf duyarsız eşleşme (`gorusme` = `Görüşme`)
- Numara eşleşmesi `+90`, baştaki `0` ve boşluklardan bağımsız
- "Kelime VE kişi" modu
- Alarm: ses seçimi, ses seviyesi, yavaş yavaş artan ses, titreşim, süre, erteleme
- Kilit ekranında tam ekran alarm, "Durdur ve mesajı aç"
- Alarm geçmişi
- Koyu / açık tema

## Gizlilik
Uygulamanın **INTERNET izni yoktur**; bildirimler sadece telefonda işlenir, hiçbir yere gönderilmez.
Hiçbir üçüncü taraf kütüphane kullanılmaz (sadece Android API'leri).

## Derleme
Gereken: Android SDK (compileSdk 36), JDK 17–21.

```bash
gradle assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` dosyasında `sdk.dir` Android SDK yolunu göstermelidir (Android Studio otomatik oluşturur).

## Kurulumdan sonra
1. Uygulamadaki **Kurulum** kartında eksik izinleri ver (bildirim erişimi zorunlu).
2. Samsung: Ayarlar → Pil → Arka plan kullanım sınırları → Asla uyumayan uygulamalar → Uyandır.
3. Kuralı aç → **Test et** ile alarmı dene.
