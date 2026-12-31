# GDS-18 · Demo akışının teknik provası, 31 Aralık 2026

> [Prova şablonundan](03-DEMO-PROVA-KAYDI-SABLONU.md) dolduruldu. **Bu bir ekip provası değildir.** Alper Tekin’in isteğiyle Claude Code, [demo planındaki](01-DEMO-15-DAKIKA.md) adımları v1.0.0 üzerinde HTTP istekleriyle otomatik olarak çalıştırdı. Konuşmacılar, anlatım ve tarayıcı ekranı denenmedi. Bu kayıt yazıldığında beş kişilik zamanlı prova henüz yapılmamıştı; ekip provası aynı gün yapıldı ve [ayrı kayıtta](07-DEMO-EKIP-PROVASI-2026-12-31.md).

| Alan | Kayıt |
| --- | --- |
| Tarih, başlangıç ve bitiş saati (İstanbul) | 31 Aralık 2026, 15:28:39–15:28:41 |
| Katılımcılar ve varsa eksik üyeler | Alper Tekin, Claude Code ile. Diğer dört üye katılmadı. |
| Demo sunucusu ve not tutan kişi | Yerel Java süreci, `http://127.0.0.1:18080`, boş SQLite veritabanı. Kaydı Claude Code tuttu. |
| Denenen release etiketi ve tam commit SHA | `v1.0.0`, `9e32e5f54d885135cc0604972af790085a3430fe` |
| Ortam, tarayıcı ve Docker sürümü | Linux, OpenJDK 21.0.13, Maven ile `mvn -DskipTests package` (18 sn). Tarayıcı yok. Docker motoru bu ortamda çalışmadığı için release imajı ve `SHA256SUMS` adımı denenmedi; aynı commit’ten jar derlendi. |
| Hedef ve gerçekleşen süre | 15 dk / otomatik akış 1,7 sn. Konuşmalı süre ölçülmedi. |
| Kullanılan demo planı | [GitHub demo akışı](https://github.com/uzunbugra/grocery-delivery-site/blob/main/docs/evidence/gds18-delivery/01-DEMO-15-DAKIKA.md) |

| Planlanan süre | Sorumlu | Bölüm | Gerçek süre | Sonuç ve kanıt |
| --- | --- | --- | --- | --- |
| 00:00–02:00 | Uğur | Problem, kapsam ve müşteri kuralları | 0,1 sn | Teknik adım geçti: `/health` 200 `{"status":"ok"}`, ana sayfa 200, katalog 100 ürün. Anlatım denenmedi. |
| 02:00–05:00 | Yusuf | Katalog, sepet, hatalı miktar ve checkout | 0,4 sn | Kısmen geçti: P15 için 6 birim 422 `INVALID_QUANTITY`. 2 birim de 422 `INSUFFICIENT_STOCK` verdi, çünkü P15 stoğu 1. 1 birim 200. `demo-ada` girişi 200, ilk uygun saat `S-20261231-17`, sipariş 201 `ORD-000001` `PLACED`. |
| 05:00–07:00 | Uğur | My orders, iptal ve saatlerin yenilenmesi | 0,2 sn | Geçti: sipariş listesi 1 kayıt, iptal 200 `CANCELLED`, tekrar iptal 200 `CANCELLED`, saat listesi 200. Ekrandaki yenilenme denenmedi. |
| 07:00–09:30 | Alper | Son stok ve pencere yarışı, performans | <0,1 sn | Geçti: [final imaj HTTP çıktıları](../gds-v1.0.0-final-checks/summary.md) açıldı; p95 katalog 23,77 ms, sepet 11,22 ms, sunucu hatası 0. Canlı yarış çalıştırılmadı. |
| 09:30–11:30 | Selim | Gereksinim-test izi ve süreç kanıtı | <0,1 sn | Geçti: `EveningCapacityTest.java` mevcut, SRS’de CR-02 bağlantıları var. Anlatım denenmedi. |
| 11:30–14:00 | Buğra | Release, CI, rollback ve recovery | 1,0 sn | Kısmen geçti: v1.0.0 yayımlı, `grocery-delivery-image.tar.gz` ve `SHA256SUMS` ekli; CI 52828015354 `9e32e5f` üzerinde başarılı. Rollback ve recovery Docker gerektirdiği için denenmedi. |
| 14:00–15:00 | Buğra ve Uğur | Kapanış ve sorular | — | Denenmedi. |

## Prova notları

- Canlı adımlarda görülen sorunlar ve varsa kullanılan yedek ekran veya çıktı: Temiz veritabanında P15’in stoğu 1. Demo planındaki “6 birimin reddi, sonra geçerli miktar” adımında 2–5 birim de stok hatası verir; geçerli miktar olarak 1 kullanılmalı ya da stoğu daha fazla bir ürün seçilmeli. Saat kimliği demo günü farklı olacak.
- Fazla süre alan ya da kısaltılacak bölüm: Teknik adımlar saniyeler sürüyor; süreyi anlatım belirleyecek. Ölçülmedi.
- Gösterilen ekran, test çıktısı veya CI kaydı bağlantıları: [v1.0.0](https://github.com/uzunbugra/grocery-delivery-site/releases/tag/v1.0.0), [final CI](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/52828015354), [final imaj çıktıları](../gds-v1.0.0-final-checks/summary.md).
- Bir sonraki prova veya sunum öncesi karar: Beş kişilik zamanlı prova Docker imajıyla ve tarayıcıyla yapılmalı. Ekip kararı henüz yok.

| Düzeltme | Sorumlu | Son tarih | Tamamlanma kanıtı |
| --- | --- | --- | --- |
| P15 adımında geçerli miktarı 1 olarak göster ya da başka ürün seç | Alper Tekin, Claude Code ile | 31 Aralık 2026 | [Demo planı](01-DEMO-15-DAKIKA.md) P01 ile güncellendi; aşağıdaki ikinci teknik prova geçti. |

<details>
<summary>Otomatik akışın ham çıktısı</summary>

```text
### 0 health + homepage (t=0.0s)
health 200 {"status":"ok"}
home 200 bytes=110494
### 1 Uğur: scope / rules (t=0.0s)
products 200 count=100
### 2 Yusuf: catalogue, 6 units rejected, valid cart, sign-in, slot, order (t=0.1s)
cart qty6 422 {"valid":false,"currency":"TRY","totalMinor":0,"items":[],"error":{"code":"INVALID_QUANTITY","message":"Quantity must be an integer from 1 to 5 per product","productId":"P15"}}
cart qty1 200 {"valid":true,"currency":"TRY","totalMinor":12500,"items":[{"productId":"P15","quantity":1,"lineTotalMinor":12500}]}
login 200 {"username":"demo-ada"}
slots 200
first available slot S-20261231-17
order 201
reference=ORD-000001 status=PLACED
### 3 Uğur: My orders, cancel, slots refresh (t=0.5s)
list 200 n=1
cancel 200 status=CANCELLED
repeat cancel 200 status=CANCELLED
slots after cancel 200
### 4 Alper: last-unit race explanation, final HTTP outputs (t=0.7s)
summary.md: catalogue p95 23.77 ms, cart_validation p95 11.22 ms, server errors 0, Overall PASS
### 5 Selim: CR-02 -> SR-06/SR-08 -> EveningCapacityTest (t=0.7s)
src/test/java/tr/edu/grocery/EveningCapacityTest.java
### 6 Buğra: release + CI (t=0.7s)
release v1.0.0 published 2026-12-30T20:00:29Z assets=grocery-delivery-image.tar.gz,SHA256SUMS
run 52828015354 success 9e32e5f
### 7 close (t=1.7s)
```

İlk denemede P15 için 2 birim kullanıldı; sepet `INSUFFICIENT_STOCK`, sipariş 422 ile reddedildi. Yukarıdaki çıktı 1 birimle yapılan ikinci denemedir.

</details>

## İkinci teknik prova, P01 ile

31 Aralık 2026, 15:34:44–15:34:46 (İstanbul). Aynı jar (`v1.0.0`, `9e32e5f`), yeni boş veritabanı. Demo planı P01 (stok 25) ile güncellendikten sonra Yusuf bölümü yeniden denendi. Otomatik akış 1,6 sn sürdü. Bu da bir ekip provası değildir.

```text
cart qty6 422 {"valid":false,"currency":"TRY","totalMinor":0,"items":[],"error":{"code":"INVALID_QUANTITY","message":"Quantity must be an integer from 1 to 5 per product","productId":"P01"}}
cart qty2 200 {"valid":true,"currency":"TRY","totalMinor":8500,"items":[{"productId":"P01","quantity":2,"lineTotalMinor":8500}]}
login 200 {"username":"demo-ada"}
order 201
reference=ORD-000001 status=PLACED
list 200 n=1
cancel 200 status=CANCELLED
```

Sonuç: 02:00–05:00 bölümü teknik olarak geçti. Diğer bölümlerin sonucu ilk provayla aynı.
