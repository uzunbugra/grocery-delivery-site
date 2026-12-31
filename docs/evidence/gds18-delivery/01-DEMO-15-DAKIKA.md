# Grocery Delivery Site · 15 dakikalık ekip demosu

Sunum sürümü [v1.0.0](https://github.com/uzunbugra/grocery-delivery-site/releases/tag/v1.0.0), commit `9e32e5f54d885135cc0604972af790085a3430fe`. Ekran paylaşımını tek kişide tutun. Konuşmacı değişirken açık sekmelerden ilerleyin.

## Sunumdan önce

- Release sayfasından Docker imajını ve SHA256SUMS dosyasını indirin. Aşağıdaki komutları iki dosyanın bulunduğu klasörde çalıştırın. Linux’ta ilk komutun karşılığı `sha256sum -c SHA256SUMS`.
- Tarayıcıda ana sayfayı, health çıktısını, sürümü, final CI çalışmasını ve iki kanıt sayfasını açın. Demo için gerçek müşteri verisi kullanmayın.
- Port 18080 boşken başlayın. Prova için yeni bir konteyner kullanın. Gelecekteki en az bir teslimat saatini önceden kontrol edin. Demo ürünü P01 (Whole milk 1 L): yeni veritabanında stoğu 25, bu yüzden 2 birim sorunsuz geçer. P15’in stoğu yalnızca 1 olduğu için 2–5 birim stok hatası verir; demoda kullanmayın. Saat listesinden bugün uygun pencere yoksa yarına geçin.

```sh
shasum -a 256 -c SHA256SUMS
docker load -i grocery-delivery-image.tar.gz
docker run --rm -d --name grocery-gds18-demo --platform linux/amd64 \
  -p 127.0.0.1:18080:8080 \
  grocery-delivery:9e32e5f54d885135cc0604972af790085a3430fe
curl -fsS http://127.0.0.1:18080/health
```

Ana sayfa `http://127.0.0.1:18080/`. Demo hesabı `demo-ada`, şifre `demo-ada-only`. İkinci oturum gerekirse `demo-bora` ve `demo-bora-only`. Sentetik teslimat adresi ve telefon kullanın.

| Süre | Konuşmacı | Gösterilecek |
|---|---|---|
| 00:00–02:00 | Uğur | Mahalle marketi problemi ve sipariş akışı. Kapsamı bir cümlede anlat. Müşteri geri bildiriminden gelen 5 birim sınırı ve akşam kapasitesini göster. |
| 02:00–05:00 | Yusuf | Katalogdan P01 ekle. Önce 6 birimin reddini (5 birim sınırı), sonra 2 birime dönüşü göster. Giriş yap, gelecekteki teslimat saatini seç ve sentetik sipariş oluştur. Sipariş referansını not et. |
| 05:00–07:00 | Uğur | My orders ekranında aynı siparişi aç ve iptal et. İptal durumunu ve teslimat saatlerinin yenilenmesini göster. |
| 07:00–09:30 | Alper | Son stok ve son zaman penceresi yarışında neden tek siparişin başarılı olduğunu SQLite işlemi üzerinden açıkla. Canlı yarışı beklemek yerine final HTTP çıktılarını aç. 10 istemciyle final imajında p95 katalog 23,77 ms, sepet 11,22 ms, sunucu hatası 0. |
| 09:30–11:30 | Selim | Bir gereksinimi testine kadar izle. CR-02 → SR-06/SR-08 → EveningCapacityTest. NFR-02 store testleri ile final HTTP senaryolarının kapsamını açıkla. R-02 verisini küçük örneklem olarak sun. |
| 11:30–14:00 | Buğra | Release ve CI sayfasını aç. 924 Java ve 78 frontend testini, Docker smoke ve veri kalıcılığını göster. RC2 → RC1 → RC2, SIGKILL ve yedekten dönüş kanıtını özetle. |
| 14:00–15:00 | Buğra ve Uğur | Sürüm bağlantısı, kapsam sınırları ve kapanış. Soru süresi bu bir dakikaya dahilse özet cümlesinden sonra soruya geç. |

## Canlı demo aksarsa

- UI açılmazsa health çıktısını ve PDF’deki Şekil 8–11’i kullanın. Sipariş ve iptal sonucunu önceden kaydedilmiş kabul çıktısından gösterin.
- Canlı sipariş tamamlanamazsa o adımı atlayıp sonraki konuşmacıya geçin. Final imajı HTTP logu SC-01, SC-02 ve SC-03 sonuçlarını içerir.
- Final release testi ve RC2 tarayıcı, müşteri kabulü ve rollback sonuçlarının sürüm etiketlerini doğru söyleyin. Refactor #85, final sürümden sonra main’e girdi.
- Kapanışta konteyneri durdurun: `docker stop grocery-gds18-demo`.

## Prova kaydı

Gerçek provadan sonra tarih, katılımcılar, kullanılan sürüm, gerçekleşen süre, takılan adım ve düzeltme sahibini yazın.
