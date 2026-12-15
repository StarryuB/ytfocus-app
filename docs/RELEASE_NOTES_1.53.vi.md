# Ghi chú phát hành YTFocus 1.53 (BẢN NHÁP)

Thay đổi giữa bản trước và bản này. versionCode 63, versionName 1.53.

## Thay đổi
- Một section nhiều card mà vòng quét vừa ẩn card cuối thì section đó bị ẩn ngay trong cùng vòng đó. Trước đây vòng quét chấm các card của nhánh vừa đổi sau khi đã xem section bao quanh, nên section có card cuối bị ẩn bởi tiêu đề tái sử dụng vẫn giữ lại tiêu đề mục và một khoảng trống cho tới vòng quét sau. Nay các section mà vòng đó chạm vào được chấm lại sau khi mọi card đã được chấm. (`tools/rich-section-emptied-test.js`)
- Cửa sổ chờ nút Next của một Short bị chặn không còn sống qua lượt xem. Trước đây nó chỉ được xoá trong nhánh xử lý khi đang ở trang Shorts, nên lượt xem thứ hai vào đúng Short đó so giờ với lượt trước và hiện trang "Video không khả dụng" sau khoảng 250 ms, trước khi nút Next kịp hiện. Nay mọi lần đổi đường dẫn đều xoá toàn bộ trạng thái của lượt xem. (`tools/shorts-skip-test.js`)
- Sau khi chạm Next, ứng dụng chờ theo trạng thái tải của chính trang chứ không theo một mốc thời gian đoán trước: đang có điều hướng, dữ liệu trang vẫn về, hay trình phát còn đang tải thì vẫn chờ, nên một Short kế đến chậm vài giây vẫn tới mà không bị nháy. Feed Shorts không có trạng thái kết thúc (vuốt qua Short cuối của một kênh thì YouTube tải Shorts của kênh khác), nên nhánh này không bao giờ kết luận "Short cuối": nếu không có gì tới và trang đã im, ứng dụng gỡ chính phần che của mình và để trang y như YouTube. Nhánh này không hiện trang "Video không khả dụng" và không quay lại trang trước. Một mốc chặn dài 15 s để một trang bị treo không giữ reel bị ẩn mãi. (`tools/shorts-skip-test.js`, `tools/shorts-flash-test.js`, `tools/shorts-overlay-test.js`)

- Trang "Kết quả đã bị ẩn" đã bị bỏ. Việc ẩn giờ chỉ bằng CSS, đúng cách Unhook làm: script đọc trang rồi thêm class, còn `filters.json` ẩn đi (`.ytf-keyword-hidden { display: none !important; }`). Không chèn gì vào chỗ container bị ẩn và không ghi chữ nào. Trên trang tìm kiếm chỉ câu truy vấn mới ẩn được kết quả, và một DOM mà selector không khớp thì để nguyên như YouTube, nên việc không tìm thấy container không bao giờ làm ẩn cả trang. (`tools/search-hide-css-only-test.js`)

## Chưa kiểm trên máy thật
- Cả ba thay đổi mới chỉ được kiểm bằng test node chạy chính script chèn trong jsdom, cùng bộ test JVM trên cây này.

## Bản dựng
- RC24 được dựng từ e310747d4df4c259b8125c5b8f64154e9737a3ea trên lane/rc19. Tệp `ytf-rc24-e310747d-release.apk`,
  sha256 `1f0cd5d4aec7621cb04c5af06ef31e126e50a509ebed49dfb7c14d9e36c19e29`, 3.297.525 B, versionCode 63 / versionName 1.53.
