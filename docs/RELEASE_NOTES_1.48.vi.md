# Ghi chú phát hành YTFocus 1.48 (BẢN NHÁP)

Thay đổi giữa bản trước và bản này. versionCode 58, versionName 1.48.

## Thay đổi
- Giao diện mặc định là tiếng Anh trên mọi máy; tiếng Việt vẫn chọn được trong Settings và được giữ lại. (`L10nDefaultEnChoiceTest`: máy vi-rVN chưa chọn gì ra "en", chọn vi thì ra "vi" và giữ sau khi mở lại.)
- Settings có thêm dòng Chủ đề mở thẳng màn Chủ đề; card ở Màn hình chính giữ nguyên. (`A11ySweep13Test`, `keyboard-nav-more-test.js`: dòng này là Entry thứ năm trong thứ tự Tab.)
- Trình hướng dẫn còn ba màn thay vì bốn: thông báo và miễn trừ pin chung màn 1, rồi chứng chỉ, rồi VPN. Bộ lọc chạy là trình hướng dẫn tự đóng. (`SetupFlowTest`, `SetupSkipCertTest`, `WizardFlowOracleTest`, `RecreateRestoreTest`.)
- Ẩn bảng tin trang chủ chạy lại trên mobile: `ytm-browse` không còn `page-subtype`, ba rule dựa vào thuộc tính đó khớp 0 phần tử nên đã bỏ; rule theo loại trang (`html.ytf-hide-home[data-ytf-page="home"]`) khớp đúng phần tử thật và ẩn được lưới. (`css-sync-test.js`, `header-search-test.js`, fixture `tests/dom-regression/fixtures/home.html.gz`.)
- Trang "Kết quả đã bị ẩn" nói đúng bộ lọc đã ẩn: từ khoá, chủ đề, hay cả hai, bằng cả tiếng Anh và tiếng Việt. (khi đó kiểm bằng một node check riêng, đã bỏ ở 1.53 cùng với chính trang đó: ba trạng thái x hai ngôn ngữ, kèm phía Kotlin ghi nguyên nhân.)
- Bộ lọc tự bật lại khi mở ứng dụng sau khi tiến trình bị dừng: lựa chọn lần trước được nhớ và service được khởi động lại, không phải chạm gì. Buộc dừng vẫn là trường hợp Android không cho ứng dụng tự khôi phục. (`AutoStartTest`, `FgsPathsPinTest`.)

## Chưa kiểm trên máy thật
- Tự bật lại sau khi bị dừng, mặc định tiếng Anh trên máy tiếng Việt, và câu chữ mới của trang "Kết quả đã bị ẩn" mới chỉ được kiểm bằng test JVM và node trên cây này.

## Bản dựng
- RC19 được dựng từ d054f157. Sau đó main lên 60b6cdf7, chỉ thêm cổng chặn xuất bản trong `tools/` và `docs/`; không có dòng mã ứng dụng nào đổi giữa hai commit, nên tệp APK của RC19 vẫn khớp mã ứng dụng trên main.
