# Bằng chứng trước/sau: hideHome và hideExplore (13/12/2026, ~12:31 +07)

## Môi trường đo
- Trình duyệt: Chromium 154.0.8037.57 thật trên rig the build machine-rig-a, chạy headed (Xvfb), UA "Mozilla/5.0 (Linux; Android 14; Pixel 8) ... Chrome/131.0.0.0 Mobile Safari/537.36", viewport 412x915.
- Trang: HTML do chính proxy của YTFocus phục vụ (harness dựng lại từ tip 29abd8a4, cổng 8965, qua relay 8970 thêm header X-YTF-Auth). Mỗi ảnh đều có style#ytf-css = 1.
- Cách bật/tắt: thêm/bỏ đúng class mà app dùng trên <html> (ytf-hide-home, ytf-hide-explore), giữ nguyên vị trí cuộn. Đây là thao tác app làm khi người dùng gạt công tắc, không phải bấm trong UI app trên máy Android.

## hideHome — https://m.youtube.com/
- Lúc đo trang tự chuyển về https://m.youtube.com/ (title "YouTube"), đăng xuất.
- Thẻ hiển thị trong khung feed: TẮT = 0, BẬT = 0. Số 0 vì phiên không đăng nhập này YouTube không dựng thẻ nào ở home (khung feed rỗng), không phải vì công tắc hỏng.
- Ảnh: hideHome-off.png (bỏ class: thấy khung feed rỗng của YouTube) và hideHome-on.png (có class: khung feed bị ẩn, còn lại trang trắng).
- Số đo định lượng trước đó (cùng ngày, quét 21 công tắc trên trang thật): hideHome 4 phần tử khớp, 4 đang hiện → 0 sau khi bật.

## hideExplore — https://m.youtube.com/feed/trending
- /feed/trending tự chuyển về https://m.youtube.com/ (YouTube đổi hướng khi chưa đăng nhập), nên ảnh chụp là trang chủ, không phải trang Trending.
- Phần tử khớp: 0 trên trang này; mục Explore nằm trong guide/pivot bar nên không xuất hiện ở trạng thái chưa đăng nhập này.
- Ảnh: hideExplore-off.png và hideExplore-on.png (giống nhau vì không có phần tử đích trên trang).
- Số đo định lượng trước đó: hideExplore 1 phần tử hiện → 0 khi bật, đo trên trang /feed/trending lúc YouTube còn trả trang Trending (cùng ngày).

## Kết luận thẳng
- Bằng chứng ảnh này chỉ đủ cho hideHome (khác biệt thấy được: khung feed rỗng vs bị ẩn).
- hideExplore KHÔNG chứng minh được bằng ảnh ở phiên đăng xuất này; muốn ảnh có ý nghĩa phải đo trong phiên có guide/Explore thật (đăng nhập) hoặc trên desktop có sidebar.
- Việc đo đúng "bấm công tắc trong app" phải làm trên máy Android Y với app RC37; lần này chưa làm vì đang chạy soak và chuẩn bị 6 phép thử chức năng.
