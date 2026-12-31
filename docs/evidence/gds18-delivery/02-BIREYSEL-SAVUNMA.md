# Bireysel savunma · Ekip 42

Her üye kendi anlatımını GitHub’daki katkı ve kanıtlarla eşleştirsin. İlk cevapta ne yaptığını, bir kararın nedenini ve sonucu gösteren testi söyle.

## Uğur Kurt · Ürün kapsamı, müşteri ve sipariş ekranı

- **Açılış:** Müşteri geri bildirimini kurallara çevirdim. Sipariş durumu, iptal ve iptal sonrası teslimat saatlerinin yenilenmesi üzerinde çalıştım.
- **Neden 3 akşam siparişi?** Tek teslimat aracının kapasitesi nedeniyle müşteri 17.00, 18.00 ve 19.00’da başlayan pencerelerde 4 yerine 3 sipariş istedi. CR-02 değişiklik kaydını ve iptalden sonra saatin açıldığını göster.
- **İptal sonucu belirsizse ne olur?** Başarı mesajı yalnızca iptal durumu doğrulanınca gösterilir. Teslimat saatleri de bu doğrulamadan sonra yenilenir.
- **TDD:** Sepet sonuçları `434b202` → `044f080` → `cfe78ba`. Refactor ortak DOM test düzenini çıkardı, 19/19 geçti.
- Kanıtlar [#75](https://github.com/uzunbugra/grocery-delivery-site/pull/75), [#79](https://github.com/uzunbugra/grocery-delivery-site/pull/79) ve [müşteri kabulü](https://github.com/uzunbugra/grocery-delivery-site/issues/15#issuecomment-8231122140).

## Selim Kara · SRS, doğrulama ve süreç

- **Açılış:** Gereksinimleri kurallara ve testlere bağladım. Sepet doğrulaması ve CR-02 akşam kapasitesi üzerinde çalıştım.
- **Sepet kontrolü neden stok ayırmaz?** Sepet düzenlenebilir. Sipariş onayında sunucu güncel stok ve kapasiteyi işlem içinde yeniden kontrol eder.
- **NFR-02 nasıl ölçüldü?** Son birim, son teslimat yeri ve tekrarlanan iptal her iki store üzerinde tekrarlandı. HTTP testleri final imajında gerçek isteklerle aynı davranışların belirli örneklerini doğruladı.
- **R-02 neyi gösteriyor?** Tarayıcı kontrolü kaydı önce 2/7, sonra 2/2. Sonraki iki PR resmî kabulden önce merge edildi. Bu veri kayıt oranını gösterir, etkiyi tek başına ölçmez.
- **TDD:** `6c4229a` → `e2c7ddb` → `ec09e3a`. Doğrulama hata sonuçları ortaklaştırıldı, son çalıştırma 59/59.
- Kanıtlar [#62](https://github.com/uzunbugra/grocery-delivery-site/pull/62), [#73](https://github.com/uzunbugra/grocery-delivery-site/pull/73), [#17](https://github.com/uzunbugra/grocery-delivery-site/issues/17).

## Buğra Uzun · İptal, oturum ve sürüm yönetimi

- **Açılış:** Sipariş API’si, oturuma bağlı yetkilendirme, atomik iptal, CI/CD ve final sürümün yayımlanması üzerinde çalıştım. Sürüm imajlarıyla rollback ve recovery provasını yaptım.
- **İki iptal neden iki kere stok bırakmaz?** Sunucu siparişin sahibini doğrular. Durum ve rezervasyonlar tek işlem içinde güncellenir. Tekrar iptalde mevcut CANCELLED sonucu döner.
- **Rollback ile yedekten dönüş arasındaki fark nedir?** Rollback’te RC1 aynı SQLite diskini açar ve yeni sipariş oluşturabilir. Yedek geri yüklemede ayrı diskte yedek anındaki sipariş, stok ve kullanım geri gelir.
- **Kota dolduğunda CI nasıl değişti?** #81’de rapor yükleme hatası test sonucuna yansımıyor. Test adımı başarısızsa iş başarısız. Belge değişimlerinde imaj test ediliyor ve kaydedilmiyor. Release imajı yükleme adımı seçilirse başarı zorunlu.
- **TDD:** `951f849` → `adab2bd`. 31 Aralık’taki `5f533c8` refactor’ı iptal politikası eşlemesini ayırdı. Önce ve sonra 924/924 Java testi geçti. #85 final sürümden sonra merge edildi.
- Kanıtlar [#52](https://github.com/uzunbugra/grocery-delivery-site/pull/52), [#83](https://github.com/uzunbugra/grocery-delivery-site/pull/83), [#85](https://github.com/uzunbugra/grocery-delivery-site/pull/85), [final sürüm](https://github.com/uzunbugra/grocery-delivery-site/releases/tag/v1.0.0).

## Alper Tekin · Atomik sipariş, SQLite ve performans

- **Açılış:** Sipariş yerleştirme, stok ve teslimat kapasitesinin SQLite’ta güncellenmesi ve yük testi üzerinde çalıştım.
- **Son birime iki müşteri gelirse?** Kapasite ve stok kontrolleri rezervasyonla aynı işlemde. Koşullu güncellemeler ve sınır kontrolleri ikinci korumayı sağlıyor. Bir istek başarılı, diğeri beklenen stok veya slot hatasını alır.
- **422 cevapları neden performans hatası sayılmıyor?** Testte 200 istek bilinçli olarak kural dışı. Yalnız beklenen hata koduna sahip 422 iş kuralı reddi olarak sayılır. Beklenmeyen yanıt ve 5xx çalışmayı başarısız kılar.
- **TDD:** `e25e4ad` → `7102b8e` → `a6e7ee6`. Refactor durum değiştirmeyen sepet kurallarını ayırdı, 235/235 geçti.
- Kanıtlar [#29](https://github.com/uzunbugra/grocery-delivery-site/pull/29), [#38](https://github.com/uzunbugra/grocery-delivery-site/issues/38), [#84](https://github.com/uzunbugra/grocery-delivery-site/pull/84). Alper’in RC2 p95 sonuçları 32,81 ve 21,66 ms. Final imaj tekrarının sonuçları ayrı.

## Yusuf Eren Bozkurt · Checkout ve hata sonrası toparlanma

- **Açılış:** Katalog, sepet ve checkout üzerinde çalıştım. Kullanıcının stok veya saat değişirse sepetini düzeltebilmesini sağladım.
- **Checkout açıldıktan sonra stok değişirse?** Yerleştirme isteği sunucuda tekrar kontrol edilir. 422 gelirse kullanıcı etkilenen ürünü veya dolan saati görür ve sepetini düzelterek yeniden onaylar.
- **Erişilebilirlik nasıl sınandı?** Hata odağı ve durum mesajları otomatik testlerle, sipariş ve iptal akışı RC2’de klavyeyle kontrol edildi. Geniş ekranda katalogdan sepete tab sırası bilinen sınırlama.
- **TDD:** `fec1687` → `6e5f265` → `9dbe3cf`. Checkout onay yardımcısı çıkarıldı ve hata temizleme yeniden kullanıldı. 54/54 geçti.
- Kanıtlar [#53](https://github.com/uzunbugra/grocery-delivery-site/pull/53), [checkout test kaydı](https://github.com/uzunbugra/grocery-delivery-site/blob/v1.0.0/docs/CHECKOUT_UI.md) ve [RC2 klavye testi](https://github.com/uzunbugra/grocery-delivery-site/issues/15#issuecomment-8230962599).
