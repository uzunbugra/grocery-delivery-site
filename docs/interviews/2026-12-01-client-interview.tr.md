# Market Teslimat Sitesi Görüşme Notları

Original Turkish interview notes, kept unchanged as evidence for [GDS-02](https://github.com/uzunbugra/grocery-delivery-site/issues/2). The English summary and decisions are in [STAKEHOLDERS.md, section 7.3](../STAKEHOLDERS.md#73-interview-record).

| | |
| --- | --- |
| Interview | 2026-12-01, in person |
| Participants | Uğur Kurt (Product Owner, interviewer), Selim Kara (note-taker), Sıla Karaköse (client role-player) |
| Source file | `Market_Teslimat_Sitesi_Mulakat_Soru_Cevap.docx`, typed up on 2026-12-01 |

## Mağaza ve ürünler

**1. Online katalog kaç ürünle başlasın? Hangi kategoriler en önemli? (A1)**

Market müdürü: İlk sürüm 100 ürünle başlasın. Ekmek ve unlu mamuller, süt ürünleri ve yumurta, sebze-meyve, temel gıda, içecek ve temizlik ürünlerine öncelik verilsin.

**2. Stok ne sıklıkla değişiyor ve kim güncelliyor?**

Market müdürü: Müdür veya vardiya sorumlusu, ürün geldiğinde ve raftaki miktarın azaldığını ya da tükendiğini fark ettiğinde stoğu günceller. Ekmek, süt ve yumurta gibi hızlı satılan ürünler açılışta kontrol edilir.

**3. Müşteri bir üründen tam olarak kaç tane kaldığını mı görsün, yoksa yalnızca “stokta var / yok” mu? Neden? (A6)**

Market müdürü: Katalogda “Stokta var” veya “Stokta yok” gösterilsin. Dükkândaki satışlar aynı stoğu etkilediği için adet hızla değişebilir. İstenen miktar karşılanamıyorsa müşteri sepette bilgilendirilsin.

## Sepet ve sipariş

**4. Bir müşteri bir üründen en fazla kaç tane alabilsin? (A2)**

Market müdürü: Bir siparişte aynı üründen en fazla 5 satış birimi alınabilsin. Örneğin 10’lu yumurta için sınır 5 pakettir. İlk sürümde bu sınır tüm ürünlere uygulansın.

**5. Müşteri ürünü sepete eklediğinde ürün onun için ayrılsın mı, yoksa ancak siparişi verdiğinde mi ayrılsın? (A5)**

Market müdürü: Sepete ekleme stok ayırmaz. Sipariş onayından hemen önce ürün miktarları ve teslimat aralığı yeniden kontrol edilir. İkisi de uygunsa sipariş oluşturulur, ürünler ve teslimat yeri ayrılır.

**6. Sipariş verirken bir ürün tükenmişse ne olsun? Sipariş tamamen iptal mi olsun, yoksa o ürün çıkarılıp devam mı edilsin? (A5)**

Market müdürü: Müşteri etkilenen ürünü çıkarsın veya miktarı mevcut stoğa indirsin. Güncellenen toplamı görüp yeniden onaylasın. Sepet boş kalırsa sipariş oluşturulmasın.

**7. Ürün ya da teslimat saati dolduğunda müşteri nasıl bir mesaj görsün?**

Market müdürü: “Tam yağlı süt tükendi. Ürünü sepetinizden çıkarıp alışverişe devam edebilirsiniz.” Teslimat aralığı dolarsa “Bugün 18.00–19.00 aralığı doldu. Devam etmek için başka bir teslimat saati seçin.”

**8. Fiyatlar hangi para biriminde olsun? İlk sürümde indirim ya da teslimat ücreti olsun mu? (A8)**

Market müdürü: Fiyatlar Türk lirası (₺) olarak gösterilsin. İlk sürümde indirim ve teslimat ücreti uygulanmasın. Sepette birim fiyat, miktar ve ödenecek toplam görünsün.

## Teslimat saatleri

**9. Teslimat saat aralıkları ne kadar uzun olsun, örneğin 1 saat? Hangi saatler arasında teslimat yapıyorsun? (A3)**

Market müdürü: 10.00–20.00 arasında birer saatlik teslimat aralıkları sunulsun. İlk aralık 10.00–11.00, son aralık 19.00–20.00. Aynı gün için başlangıcına en az bir saat kalan aralıklar seçilebilsin.

**10. Bir saat aralığına en fazla kaç teslimat sığar? Bunu neye göre sayıyorsun: sipariş sayısı mı, ürün adedi mi, ağırlık mı? Çalışanınla bu sayıya nasıl karar veriyorsunuz? Saate göre değişiyor mu? (A3, ileride değişiklik talebi)**

Market müdürü: İlk sürümde her aralık için en fazla 4 sipariş alınsın. Müdür ve teslimat çalışanı bu sayıyı yakın adreslere gidiş, teslim ve dönüş için sipariş başına yaklaşık 15 dakika ayırarak belirler. Kapasite sipariş sayısı üzerinden takip edilir. Yoğun saatlerde teslimatlar yetişmezse o saatlerin sınırı yeniden değerlendirilebilir.

**11. Müşteri kaç gün sonrasına kadar teslimat saati seçebilsin?**

Market müdürü: Müşteri bugün ve sonraki iki gün için aralık seçebilsin.

## İptal ve müşteri hesabı

**12. Müşteri siparişini ne zamana kadar iptal edebilsin? (A4)**

Market müdürü: Müşteri, teslimat aralığının başlamasına en az bir saat varken siteden iptal edebilsin. Örneğin 18.00–19.00 teslimatı en geç 17.00’de iptal edilebilir. Sonraki talepleri müdür telefonla değerlendirir.

**13. İptal edilen siparişin teslimat saati hemen başka müşterilere açılsın mı? (A4)**

Market müdürü: İptal onaylanınca ayrılan ürünler satılabilir stoğa hemen dönsün ve teslimat kapasitesi serbest bırakılsın. Aralık hâlâ siparişe açıksa başka bir müşteri bu yeri seçebilsin.

**14. Müşteriler hesap açıp giriş yaparak mı sipariş versin? Bir siparişi yalnızca onu veren kişi mi iptal edebilsin? (A9)**

Market müdürü: Katalog herkese açık olsun. Sipariş vermek için hesap ve giriş gerekli olsun. Müşteri, süresi içinde yalnızca kendi siparişini “Siparişlerim” ekranından iptal edebilsin.

## İlk sürüm ve demo beklentileri

**15. İlk sürümde ürünleri görme, sepeti doğrulama, sipariş verme, teslimat saati seçme ve iptal etme özelliklerini planlıyoruz. Bu sıralamaya katılıyor musun? Eklemek ya da çıkarmak istediğin bir şey var mı?**

Market müdürü: Müşteri ürünleri görür, sepeti kontrol eder, teslimat aralığını seçer ve siparişi onaylar. Teslimat için adres ve telefon numarası alınır. İptal seçeneği, onaydan sonra “Siparişlerim” ekranında bulunur.

**16. 6 Aralık’ta ilk sürümü göstereceğiz. Ürün listesi ve sepette neyi görürsen “bu işe yarar” dersin?**

Market müdürü: Katalogda ürün adı, satış birimi, fiyat ve stok durumu okunabilsin. Sepette miktar değişince toplam hemen güncellensin. Altıncı satış birimi istendiğinde 5 birim sınırı gösterilsin. Sepetteki bir ürün sonradan tükenirse müşteri hangi ürünün etkilendiğini görüp kalan ürünlerle devam edebilsin.

**17. Sana nasıl ve ne sıklıkla ulaşabiliriz? Haftada bir uygun mu? (A7)**

Market müdürü: Haftada bir, aynı sohbetten 1–2 kısa soru iletilebilir. Kural değişikliği istendiğinde mevcut kural ve önerilen değişiklik birlikte paylaşılır. Müdür rolündeki katılımcı gerekçeli onay veya ret verir.

