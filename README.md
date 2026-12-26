# TJ Shield

TJ Shield chặn quảng cáo, tracker và mã độc cho toàn bộ máy Android bằng VPN cục bộ lọc DNS. Không cần root. Lọc diễn ra trên máy; danh sách truy vấn DNS và lịch sử duyệt web không được gửi đi. App vẫn liên lạc với một số máy chủ để tải bộ lọc, xem mục [Máy chủ app liên lạc](#máy-chủ-app-liên-lạc).

Điểm khác biệt đang phát triển: **Chế độ Game**. Quảng cáo trong game vẫn bị chặn như bình thường; khi bạn muốn xem quảng cáo có thưởng để nhận vật phẩm, có thể mở chặn trong vài phút, chỉ riêng cho game đó, rồi tự chặn lại.

## Trạng thái

| Giai đoạn | Nội dung | Trạng thái |
| --- | --- | --- |
| 0 | Nhập mã nguồn BlockAds, đổi tên thành TJ Shield | Xong |
| 1 | Luật cho phép/chặn theo app có hạn giờ | Đang làm |
| 2 | TTL ngắn cho phản hồi bị chặn của app game (engine Go) | Xong |
| 3 | Giao diện Chế độ Game, thông báo gợi ý, Quick Settings tile | Xong |
| 4 | Bộ tên miền SDK quảng cáo và thử trên game thật | Đang làm (đã có danh sách, chưa thử trên game thật) |

### Danh sách SDK quảng cáo game

Khi bật Chế độ Game, các game đã chọn luôn bị chặn tên miền của những SDK quảng cáo phổ biến (AdMob, AppLovin, Unity Ads, ironSource, Liftoff/Vungle, Chartboost, Mintegral, Pangle, Meta Audience Network và một số SDK khác), kể cả khi danh sách lọc đang bật không có. Luật cho phép theo app hoặc luật cho phép chung mà bạn tự đặt vẫn được ưu tiên, và khi tạm mở chặn thì các tên miền này cũng được mở. Danh sách nằm ở [`GameAdSdkDomains.kt`](app/src/main/java/app/pwhs/blockads/data/repository/GameAdSdkDomains.kt).

### Luật ngoại lệ và tracker núp sau CNAME

- Khi app tự biên dịch bộ lọc, luật ngoại lệ dạng `@@||tên-miền^` được giữ lại và chỉ gỡ chặn trong chính bộ lọc đó. Ngoại lệ chỉ áp dụng cho một phần trang web (đường dẫn, loại nội dung) bị bỏ qua, vì chặn bằng DNS không phân biệt được.
- App kiểm tra cả CNAME trong câu trả lời DNS, nên tracker núp dưới tên miền phụ của trang web cũng bị chặn. Nếu một trang bị chặn nhầm, hãy thêm chính tên miền đó vào danh sách cho phép.

## Máy chủ app liên lạc

Phần lớn kế thừa từ BlockAds. Các máy chủ `*.pwhs.app` do nhóm BlockAds vận hành, không thuộc TJ Shield.

| Máy chủ | Khi nào | Gửi đi gì |
| --- | --- | --- |
| Nguồn bộ lọc gốc (GitHub, AdGuard, EasyList...) | Tải các bộ lọc đang bật; app tự biên dịch trên máy | Địa chỉ IP, yêu cầu tải file |
| `raw.githubusercontent.com` (repo TJ Shield) | Lấy danh mục bộ lọc có sẵn | Địa chỉ IP, yêu cầu tải file |
| `filter.pwhs.app` | Dự phòng khi nguồn gốc của bộ lọc lỗi; bộ lọc trên 500.000 luật (HaGeZi TIF); luật tên miền, CSS cho trình duyệt | Địa chỉ IP, yêu cầu tải file |
| `complier.pwhs.app` | Chỉ khi người dùng chọn biên dịch qua máy chủ, hoặc sửa bộ lọc tự thêm trong màn hình chi tiết | URL các bộ lọc người dùng thêm |
| Máy chủ DNS người dùng chọn | Mọi truy vấn DNS | Tên miền được truy vấn (mã hóa nếu chọn DoH/DoT/DoQ) |
| `edge-dns.pwhs.app`, `api.ipify.org`, `icanhazip.com` | Chỉ khi người dùng chạy kiểm tra rò rỉ DNS hoặc xem IP | Địa chỉ IP |
| `suggestqueries.google.com` | Gợi ý tìm kiếm khi gõ trên thanh địa chỉ của trình duyệt trong app | Chữ đang gõ |
| Sentry của TJ Shield | Chỉ khi bản build có `SENTRY_DSN` và người dùng bật báo lỗi | Báo cáo crash |

JavaScript chèn vào trang web chỉ lấy từ APK, không tải từ máy chủ nào.

## Build

```sh
./gradlew assembleGithubDebug
```

Cần JDK 17 và Android SDK. Engine Go (`tunnel.aar`) được tải sẵn từ bản phát hành của BlockAds; khi `tunnel/` bị sửa, xem [docs/TUNNEL.md](docs/TUNNEL.md) để tự build.

## Nguồn gốc và giấy phép

TJ Shield dựa trên [BlockAds](https://github.com/pass-with-high-score/blockads-android) của nhóm pass-with-high-score, nhập từ commit `5f4a8f0d36f45382157aab48f28c837c210987f8` (17/11/2026). README gốc nằm ở [docs/UPSTREAM_README.md](docs/UPSTREAM_README.md).

Mã nguồn phát hành theo giấy phép **GNU GPL v3.0**, giống bản gốc. Xem [LICENSE](LICENSE).
