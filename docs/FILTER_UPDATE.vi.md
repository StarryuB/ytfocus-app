Bản VI của docs/FILTER_UPDATE.md @ 9b684f4b

# Cập nhật danh sách lọc: phiên bản, tính toàn vẹn, bộ nhớ đệm, đường truyền (kiểm 2026-12-08, không có lỗi)

Danh sách lọc từ xa (selector, CSS ẩn, mẫu từ khóa có sẵn) cập nhật ngoài APK. Tài liệu này nói điều gì
ngăn một danh sách cũ, hỏng hoặc do kẻ tấn công làm ra thay thế một danh sách tốt. Đọc từ mã nguồn và
được ghim bằng unit test; không chạy với các endpoint thật trong lần kiểm này.

## Quy trình

1. Điều kích hoạt làm mới: VPN bật (YtVpnService.kt:78), lần chèn vào trang đầu tiên (PageInjector.kt:48),
   mở ứng dụng (MainActivity.kt:36, ép buộc). Chạy nền, tối đa một lượt cùng lúc
   (FilterList.kt:651 (Filters.refresh)).
2. Giãn cách: 24 giờ giữa hai lần kiểm tra (FilterList.kt:499 (INTERVAL_MS)), lưu bền ở `filters.checked`;
   ép buộc thì bỏ qua. Đã ghim: FilterListTest.dailySpacingIsRespectedUnlessForced.
3. Các bản sao thử theo thứ tự: raw.githubusercontent.com, cdn.jsdelivr.net @main
   (FilterList.kt:495 (URLS)); nếu tất cả đều lỗi hoặc bị từ chối (không bao giờ tính trường hợp 304), dùng một URL jsDelivr
   ghim theo commit, có sha lấy từ API commit của GitHub (FilterSources.kt:13, :17, :27).
   URL ghim là bất biến, nên json và .sig của nó không thể lẫn tuổi - lỗi đã quan sát ngày 2026-12-05
   do bộ nhớ đệm theo PoP của @main. Đã ghim: FilterSourcesTest (6 test).
4. GET có điều kiện: If-None-Match với ETag đã lưu, nhưng chỉ khi bộ nhớ đệm thật sự chứa
   danh sách mà ETag đó thuộc về (FilterList.kt:515-516, chốt etag trong update): một phản hồi 304 không bao giờ ghim
   một bộ nhớ đệm bị thiếu hoặc hỏng. Đã ghim: FilterAttackTest.notModifiedCannotPinACorruptOrMissingCache,
   FilterListTest.notModifiedKeepsCacheAndSendsEtag.

## Toàn vẹn: chữ ký trước, luôn luôn

- Mọi nội dung ứng viên được xác minh TRƯỚC khi phân tích, lưu hay áp dụng: ECDSA P-256 / SHA-256 trên
  đúng các byte UTF-8, so với khóa công khai X.509 nhúng sẵn (FilterList.kt:303 (FilterVerifier)).
  Không có chữ ký hợp lệ: thử bản sao kế tiếp; nội dung không bao giờ được phân tích hay ghi
  (đã ghim FilterSigTest.updaterRejectsBadSignatureKeepsOldAndWritesNothing,
  FilterUpdateE2ETest.listSignedByAttackerNeverTouchesDisk).
- Khóa riêng không nằm trong ứng dụng hay kho mã. Chữ ký từ khóa khác, trên nội dung cũ hơn,
  với một byte bị đổi, hoặc với một dấu xuống dòng ở cuối đều bị từ chối (FilterSigTest, 12 ghim).
- Bộ nhớ đệm trên đĩa được xác minh lại ở mỗi lần nạp: tệp đệm sửa tay hoặc không có chữ ký bị bỏ qua
  (FilterList.kt:345 (loadList); FilterSigTest.cacheEditedByHandOrWithoutSignatureIsIgnored).

## Phiên bản: chỉ đi lên

- Một danh sách tải về chỉ được áp dụng khi phiên bản của nó cao hơn hẳn bản đang dùng
  (FilterList.kt:510 (update)); bằng hoặc thấp hơn là UNCHANGED và không lưu gì
  (FilterListTest.lowerOrEqualVersionIsNotApplied,
  FilterAttackTest.hijackedListWithLowerOrSameVersionNeverApplies).
- Lúc khởi động, danh sách đóng gói sẵn là mức sàn và bộ nhớ đệm chỉ thay nó khi mới hơn
  (FilterList.kt:295 (pick), :301 (init); FilterListTest.pickKeepsHigherVersionOnly).
- Phiên bản phải là số nguyên thường trong khoảng 1..1_000_000; chuỗi, số thực và số tràn đều bị từ chối
  (FilterAttackTest.versionOverflowAndTypes).

## Bản tải về hỏng, bị cắt, hoặc sai dạng

- Tải: giới hạn cứng 1 MB (FilterList.MAX_BYTES), UTF-8 nghiêm ngặt (byte sai thì lỗi, không thay lặng lẽ bằng
  U+FFFD), nội dung quá dài và nội dung không giải mã được đều là Fail (FilterFetcherHttpTest).
- Phân tích (FilterList.kt:242 (parse)) là được cả hoặc mất cả: schema 1, độ lồng nhau <= 16, không có U+FFFD,
  css không trống <= 400 kB và không có `url(//...)`, `@import`, `expression(`, `</`, `<!--` hay một quy tắc
  mà thành phần cuối khớp mọi thứ; mọi nhóm selector bắt buộc đều có mặt, không trống,
  <= 200 mục, mỗi mục là một selector cân dấu ngoặc, không có quy tắc lồng, không khớp mọi thứ; mẫu có sẵn <= 50,
  tổng từ khóa <= 5000. Trượt bất kỳ điều nào: parse trả null, lượt đó bị TỪ CHỐI và danh sách hiện tại
  được giữ (FilterAttackTest 12 ghim, FilterCssEverythingTest, FilterListTest.rejectsBadInput /
  badBodyKeepsOldList / corruptCacheIsIgnored).
- Việc lưu cũng an toàn khi sập: tệp tạm rồi đổi tên, và ETag chỉ được ghi khi hợp lệ
  (FilterList.kt:392 (save)).

## Đường truyền và các giới hạn đã biết

- Chỉ HTTPS, máy chủ viết cứng là raw.githubusercontent.com, cdn.jsdelivr.net và api.github.com.
  KHÔNG có ghim chứng chỉ TLS: tính toàn vẹn dựa vào chữ ký nội dung, nên kẻ tấn công ở tầng TLS có thể chặn cập nhật
  (giống hệt khi ngoại tuyến) nhưng không thể áp dụng nội dung. Đã biết và chấp nhận, không phải rủi ro ẩn.
- Câu trả lời của API commit GitHub (cho phương án ghim dự phòng) không có chữ ký: kẻ tấn công ghim một sha commit
  cũ sẽ nhận một danh sách cũ có chữ ký hợp lệ, mà bước kiểm tra phiên bản rồi sẽ từ chối. Tệ nhất
  lại là một cập nhật bị chặn.
- Chuyển hướng được theo; đích chuyển hướng vẫn phải trả về nội dung có chữ ký của người duy trì, nên
  nó chỉ có thể thất bại, không bao giờ chèn được gì.

## Ngoại tuyến và các kết quả lỗi

Mọi bản sao đều không tới được hoặc báo lỗi: Outcome.OFFLINE, không ghi gì, danh sách hiện tại được giữ
(FilterListTest.networkErrorFallsToSecondUrlThenOffline, FilterFetcherHttpTest.httpErrorFails /
unreachableHostFails). Không có mạng không bao giờ xóa hay hạ cấp danh sách đang dùng.
