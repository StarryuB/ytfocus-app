# RC checklist: chạy một lần, theo thứ tự, trước khi APK 1.0 ra

Thứ tự chạy ngắn gọn. Bản dài kèm mọi lý do là RELEASING.md; các kiểm tra trên điện thoại nằm trong TESTING.md (A1 đến A7) và docs/device-checks.md. Chỉ tick ô sau khi lệnh in đúng dòng kỳ vọng, và ghi dòng đó lại. Không bao giờ để key, mật khẩu hay đường dẫn keystore trong file này, trong commit hay trong chat. "KHANG" đánh dấu bước chỉ the owner làm hoặc quyết được.

Vai trò: điều phối viên build và ký APK. Chủ danh sách lọc giữ key của filters. Không gửi APK cho the owner; anh ấy tự cài khi anh ấy quyết.

## 1. Đóng băng
- [ ] Một commit trên main là bản RC. Ghi `git rev-parse HEAD`: SHA đó là thứ mọi bước sau tham chiếu tới.
- [ ] `git status --short` rỗng trên máy build. Không còn [ngoặc vuông] nào trong docs/GUIDE.md, docs/GUIDE.vi.md, docs/RELEASE_NOTES_1.0.md (chạy `grep -n '\['` trên từng file và đọc các dòng trùng).

## 2. Test (mỗi lần một gradle, ít nhất 3,8 GB RAM trống)
- [ ] `bash tools/run-full-tests.sh`. Kỳ vọng `BUILD SUCCESSFUL`, rồi dòng `JVM <số test> 0 0`, rồi `FULLDONE`. Cố ý dùng `--rerun-tasks --no-build-cache`.
- [ ] `bash tools/run-parity.sh`. Kỳ vọng `PARITY ALL PASS`. Chép dòng `PARITY TOTAL` vào STATUS.md.
- [ ] `bash tools/run-rc.sh`. Cần các trang thật đã chụp (`YTF_REAL_DIR`, mặc định `/work/ytf`, một thư mục `real*`) và đặt `YTF_REQUIRE_REAL=1`. Kỳ vọng không có `RC FAILED` và có `PARITY ALL PASS`.
- [ ] Test nào đánh dấu skipped đều có lý do trong TESTING.md. Test lỗi không bao giờ bị skip để được xanh.

## 3. Phiên bản
- [ ] `app/build.gradle.kts`: `versionName = "1.0"`, `versionCode` cao hơn mọi APK từng phát hành (1.0 là 78); kiểm giá trị hiện tại trước. Android từ chối versionCode thấp đè lên cao.
- [ ] CHANGELOG.md: chỉ ghi "Verified" cho thứ có test hoặc lần chạy rig chứng thực; phần còn lại xếp "Not verified".
- [ ] Commit "release 1.0", tag `v1.0`, ghi lại SHA. Chạy lại mục 2 trên commit này nếu có gì ngoài file version thay đổi.

## 4. Danh sách lọc: kiểm bây giờ, đăng sau (RELEASING.md mục 2; chỉ bỏ qua nếu `filters/filters.json` bằng danh sách đã đăng)
- [ ] `python3 tools/filters/precheck.py filters/filters.json --same-as ../ytfocus-filters/filters.json`: `PRECHECK OK`.
- [ ] `bash tools/filters/dry-run-release.sh ../ytfocus-filters`: `DRY RUN OK` (chứng minh các script bằng một key dùng tạm; không dùng key thật).
- [ ] Khớp key: `PUBLIC_KEY_B64` trong `FilterList.kt` bằng `pubkey.pem` trong ytfocus-filters (lệnh ở RELEASING.md mục 2, bước 3).
- [ ] `filters/filters.json` kèm trong mã nguồn APK cùng phiên bản. Nếu nó đổi sau bước 3 thì quay lại bước 3.
- [ ] CHƯA ký và CHƯA đăng danh sách này: danh sách kèm theo không bị kiểm chữ ký, và danh sách công khai không được đổi trước khi bản 1.0 chạy trên rig. Ký và đăng là bước 8, với số phiên bản mới nếu danh sách đổi.

## 5. Build và ký APK (điều phối viên)
- [ ] Checkout sạch tag `v1.0`. Export `YTF_KEYSTORE` và `YTF_KS_PASS` mà không echo ra. KHANG cấp hoặc duyệt keystore; nó không bao giờ nằm trong repo.
- [ ] `gradle assembleRelease` (gradle trong `/work/ytf/build`, dưới `flock /tmp/ytf-build.lock`). Kết quả không ký (không có `YTF_KEYSTORE`) là build hỏng.
- [ ] `apksigner verify --print-certs <apk>` hiện đúng chứng chỉ release. Ghi fingerprint SHA-256 và so với bản phát hành trước: khác nghĩa là Android từ chối cập nhật. Chúng không nằm trên PATH; trên rig-a chúng ở trong SDK tại `/work/ytf/build/android-sdk/build-tools/36.0.0/` (35.0.0 cũng có): `BT=/work/ytf/build/android-sdk/build-tools/36.0.0; $BT/apksigner verify --print-certs <apk>` (cần `java`, có ở /usr/bin/java, 21). Đã thử 2026-12-08 trên một APK release cũ để test: in ra DN của signer và digest SHA-256, rc=0.
- [ ] `$BT/aapt dump badging <apk>` (đã thử trên cùng APK: dòng đầu hiện package, versionCode, versionName): versionName 1.0 và versionCode mới.
- [ ] `sha256sum ytfocus-1.0.apk > ytfocus-1.0.apk.sha256`. Ghi hash vào RELEASE_NOTES_1.0.md, STATUS.md và trang release.
- [ ] Copy `app/build/outputs/mapping/release/mapping.txt` cạnh APK và giữ kèm RC này (cùng thư mục với `.sha256`). Build release đổi tên class; không có file này thì tên class trong `lastFailure` và log không dịch ngược về tên nguồn được. Không vứt nó khi dọn thư mục build.

## 6. Cài trên máy sạch và soak rig
- [ ] Chỉ rig (máy ảo): cài đè lên bản trước bằng `adb install -r`, restore baseline, xác nhận Màn hình chính hiện đang chạy, hàng chứng chỉ hiện dấu ✓ (TalkBack đọc "Đã cài"), và một trang được lọc (RELEASING.md, "Build and sign the APK"). Ghi kết quả là kết quả máy ảo.
- [ ] Lần cài đầu tiên trên điện thoại thật là A1 dưới đây: chưa kiểm. the owner quyết khi nào cài lên điện thoại của anh ấy; không gửi APK cho anh ấy (RELEASING.md, "Roles").
- [ ] Cài đè lên bản cũ (một bản phát hành trước): "Ẩn mục gợi ý khi tìm" (`hideInaptShelves`, tách khỏi `hideInapt`) mặc định TẮT với người từng bật `hideInapt`; họ phải bật lại để ẩn khối gợi ý. Ghi vào release notes. Chưa thử trên điện thoại.
- [ ] Soak 48 giờ với APK này (mất hai ngày; bắt đầu ngay khi có APK). Đạt: crash 0, khởi động lại ngoài kế hoạch 0, lỗi P1 mở 0, kèm giờ bắt đầu và kết thúc. Chứng minh được máy ảo, không phải điện thoại. Không đăng trước khi nó kết thúc với các giá trị đó. Người phụ trách (đề xuất): bên rig chạy và báo giờ bắt đầu và kết thúc; người build và ký APK đánh dấu ô.

## 7. Kiểm trên điện thoại (điện thoại của KHANG: chỉ anh ấy quyết khi nào cài gì lên đó)
Mỗi ô cần ngày, thiết bị, phiên bản ứng dụng và tên screenshot hoặc log. Thứ chưa làm vẫn nằm trong release notes dưới dạng chưa kiểm.

### A1 đến A7
Cả bảy: chưa kiểm (nhiều nhất là kiểm trên máy ảo Android 14, redroid, Cromite 153, hoặc bằng test jsdom/JVM). Chỉ tick ô khi có ngày, thiết bị, phiên bản ứng dụng, và tên screenshot hoặc log.
- [ ] A1 Cài chứng chỉ qua Cài đặt, gồm đường dẫn Honor / MagicOS, và Chrome gốc chấp nhận nó. Kiểm: đi theo trình hướng dẫn cài đặt trên điện thoại, mở youtube.com trong Chrome, kỳ vọng không thấy "Your connection is not private". Rồi đóng hẳn trình duyệt (buộc dừng) và mở lại: trang mở ngay sau khi cài tải mà chưa bị lọc (không có `ytf-css`), cùng trang đó được lọc sau khi mở lại (đo trên Cromite, css 0 rồi css 1).
- [ ] A2 Lọc trong Chrome gốc (máy ảo dùng Cromite). Kiểm: tải trang tìm kiếm, trang chủ, trang xem và trang kênh 20 lần; kỳ vọng bộ lọc áp dụng ít nhất 19 lần và không có trang trắng.
- [ ] A3 Android 15 trở lên: loại foreground-service, và tự chạy lại sau khi khởi động lại máy. Kiểm: bật bộ lọc, khởi động lại máy, kỳ vọng VPN quay lại trong 120 s không cần thao tác tay.
- [ ] A4 Pin và Doze. Kiểm: sạc đầy 100%, chạy `adb shell dumpsys batterystats --reset`, để bộ lọc chạy 8 giờ qua đêm khi màn hình tắt, rồi đọc `adb shell dumpsys batterystats --charged com.ytfocus.app` hoặc Cài đặt > Pin > Mức sử dụng pin > YTFocus, và số lần thức dậy của ứng dụng trong `adb shell dumpsys alarm`. Đạt (đề xuất, the owner quyết): `adb shell pidof com.ytfocus.app` in cùng một số trước và sau (không khởi động lại ngoài kế hoạch; APK release không ghi gì vào logcat nên log không cho thấy điều đó) và ứng dụng có tối đa 96 lần thức dậy trong 8 giờ (nhịp kiểm tra khi chạy là mỗi 5 phút, 12 lần một giờ, docs/RESTART_PATHS.md). Mã và doc không có giới hạn phần trăm pin nào và chưa đo, nên phần trăm chỉ được ghi lại (docs/ALTERNATIVES.md).
- [ ] A5 Trang chủ khi đã đăng nhập, trình phát Shorts, trang xem video bị chặn (máy ảo đăng xuất và bị bot check). Kiểm: đăng nhập trên điện thoại và mở từng cái; kỳ vọng Chủ đề áp dụng lên Màn hình chính, Shorts bị chặn được bỏ qua, video bị chặn hiện "Video không khả dụng".
- [ ] A6 VPN luôn bật và "Chặn các đường kết nối không qua VPN". Kiểm: bật cả hai, kết thúc tiến trình ứng dụng (`run-as com.ytfocus.app kill -9 <pid>`, chỉ chạy được trên bản debuggable (docs/RIG_TESTS.md); với APK release cần root, hoặc ghi bước này là không kiểm được; buộc dừng từ Cài đặt xóa báo thức của bộ canh chừng, xem device-checks.md), mở Chrome; kỳ vọng không có mạng khi ứng dụng đang tắt và dịch vụ quay lại trong 90 s (bộ hẹn giờ 60 s của ứng dụng, là nhịp kiểm tra khi bật "Chặn các đường kết nối không qua VPN"; 90 s là mức cho phép khi thử, không phải cam kết).
- [ ] A7 Cập nhật đè lên bản cũ giữ nguyên từ khóa, chủ đề, chứng chỉ và các công tắc. Kiểm: trước khi cập nhật ghi lại từ Màn hình chính số trên Ẩn thành phần trang, trên Chặn theo từ khóa và trên Chủ đề, chữ ở hàng Chứng chỉ, giá trị VPN luôn bật và ngôn ngữ, và từ `adb shell dumpsys package com.ytfocus.app` các dòng versionCode và firstInstallTime; cài 1.0 bằng `adb install -r` đè lên APK trước đó trên điện thoại, mở ứng dụng và đọc lại cùng các giá trị. Đạt (đề xuất): mọi giá trị ở Màn hình chính giống nhau, firstInstallTime giống nhau (là cập nhật, không phải cài lại), versionCode là số mới và hàng Chứng chỉ ghi "Đã cài".


### Không có trình duyệt được hỗ trợ (đo trên máy ảo Android 14, chưa đo trên điện thoại)
- [ ] Trên máy chưa cài Chrome (bản thường, Beta, Dev, Canary) hay Cromite, chạm "Bật bộ lọc". Kỳ vọng: Màn hình chính ghi "Chưa cài Chrome (bản thường, Beta, Dev, Canary) hay Cromite. Bộ lọc chưa bật." kèm nút "Tải Chrome", thông báo "Thiếu trình duyệt" hiện ra, và VPN không bật (không có biểu tượng chìa khóa trên thanh trạng thái: dịch vụ trả về trước khi dựng đường hầm). Chạm "Tải Chrome", cài xong, chạm "Bật bộ lọc": bộ lọc chạy và Màn hình chính ghi "Bộ lọc đang bật".

### Gỡ ứng dụng (đo trên máy ảo Android 14, chưa đo trên điện thoại)
- [ ] Ghi lại danh sách chứng chỉ (Cài đặt > Bảo mật > Mã hoá và thông tin xác thực > Chứng chỉ người dùng), gỡ ứng dụng, rồi mở lại danh sách. Kỳ vọng: CA của YTFocus vẫn còn đó, trước khi gỡ 1 chứng chỉ và sau khi gỡ vẫn 1 chứng chỉ đó, danh sách không đổi; Android giữ chứng chỉ người dùng khi gỡ ứng dụng. Muốn bỏ thì xoá tay ở đó.

### device-checks.md
Tất cả: chưa kiểm. Trích theo tiêu đề từ docs/device-checks.md (bản hiện tại). Ghi phiên bản Android và kết quả vào docs/TESTED-LOG.md.

### Boot và cập nhật (BootReceiver, ReplaceReceiver), phần services mục 3
- [ ] Bật bộ lọc, khởi động lại máy, mở khóa, đợi 60 s: bộ lọc quay lại. Rồi cài APK mới đè lên bản cũ (`adb install -r`) và đợi 60 s. Lặp lại khi bộ lọc đã tắt bằng nút Dừng: không được phép chạy gì cả.
- [ ] Khởi động lại máy và KHÔNG mở khóa điện thoại trong 2 phút (bộ nhớ mã hóa theo credential). BOOT_COMPLETED đến sau khi mở khóa; bộ lọc quay lại sau khi mở khóa, không phải trước. Đúng như thiết kế, nhưng vẫn ghi lại.

### Thu hồi VPN (onRevoke), phần services mục 5
- [ ] Mở một ứng dụng VPN khác trong khi bộ lọc đang bật. Kỳ vọng: cảnh báo "Bộ lọc đã dừng", biểu tượng VPN của ứng dụng kia, không có vòng lặp khởi động lại. Rồi mở YTFocus từ Màn hình chính: nó phải chạy được với DNS còn sống.

### Live regions (thông báo không cần chuyển focus), phần accessibility mục 5
Bật TalkBack. Mỗi dòng: làm thao tác, rồi nghe phần đọc. FAIL nếu TalkBack im lặng.
- [ ] Màn hình chính: chạm nút chính để bật bộ lọc: nghe "Bộ lọc đang bật". Tắt nó: nghe "Bộ lọc đang tắt".
- [ ] Màn hình chính, ghi chú DNS riêng tư: bật bộ lọc khi DNS riêng tư ở chế độ tên máy chủ (strict) (`adb shell settings put global private_dns_mode hostname`, `adb shell settings put global private_dns_specifier dns.google`): ghi chú được đọc khi nó xuất hiện.
- [ ] Màn hình chính: từ chối hộp thoại VPN: ghi chú "Quyền VPN bị từ chối" được đọc.
- [ ] Màn hình chính, hàng chứng chỉ: mở ứng dụng khi CA đã cài (không đọc gì). Gỡ CA (Android 11 đến 13: Cài đặt > Bảo mật > Mã hóa và thông tin xác thực > Thông tin xác thực người dùng; Android 14 trở lên: Cài đặt > Bảo mật và quyền riêng tư > Các chế độ khác về bảo mật và quyền riêng tư > Mã hóa và thông tin xác thực > Thông tin xác thực người dùng, chưa kiểm trên máy), quay lại ứng dụng: ghi chú mới được đọc một lần. Cài lại CA từ ứng dụng: thay đổi được đọc.
- [ ] Màn hình chính, VPN luôn bật: bật "Chặn các đường kết nối không qua VPN" trong cài đặt VPN, tắt bộ lọc trong ứng dụng: ghi chú "Mạng bị chặn khi bộ lọc tắt" được đọc.
- [ ] Trình hướng dẫn cài đặt (`adb shell pm clear com.ytfocus.app`): xong một bước, nội dung của bước tiếp theo được đọc (phần thân là live region). Thanh tiến độ (3 bước) đọc "Bước N trong 3" (ví dụ "Bước 2 trong 3"). Từ chối hộp thoại VPN ở bước 3: ghi chú từ chối được đọc.
- [ ] Màn hình Chứng chỉ: làm cho trình cài đặt không mở được (chỉ máy không có trình cài chứng chỉ mới làm được; hủy hộp thoại hệ thống hoặc không có khóa màn hình không hiện ghi chú: ứng dụng bỏ qua kết quả hộp thoại). Nếu không máy nào làm được, ghi dòng này là không kiểm được.
- [ ] Trình sửa chủ đề: chạm Xóa chủ đề một lần: chủ đề bị xóa ngay, hiện "Đã xóa <tên>" cùng nút "Hoàn tác". Đợi 5 giây: nút biến mất. Chạm Hoàn tác trước đó: chủ đề quay lại.
- [ ] Từ khóa: dán 2.100 dòng: ghi chú "Chỉ giữ 2000 dòng đầu, tối đa 256 KiB, mỗi dòng 200 ký tự. Phần còn lại bị cắt khi lưu." được đọc một lần.

### Gõ tiếng Việt kiểu Telex (bàn phím thật), phần accessibility mục 6
Cài Gboard (hoặc Unikey cho Android) và đặt Vietnamese (Telex). Unit test không giả lập được IME composition, nên đây là cách kiểm duy nhất.
- [ ] Trang Từ khóa (Màn hình chính > Chặn theo từ khóa): gõ `tieesng` và KHÔNG bấm space; từ vẫn gạch chân (đang composing). Bấm Back ngay, mở lại trang: dòng là `tiếng`. FAIL nếu mất, hoặc là `tie` hay `tieesng`.
- [ ] Tương tự trong một chủ đề (Chủ đề > một chủ đề > ô Từ khóa): gõ `tieesng`, bấm Back ngay, mở lại: `tiếng` có ở đó. Lặp lại ở ô Tên và Kênh.
- [ ] Gõ `tieesng`, đợi 1 giây không chạm gì, xem YouTube trong Chrome (bộ lọc đang chạy, trang từ khóa đang mở): từ gõ dở KHÔNG được chặn video (chưa lưu gì cho tới khi từ được commit bằng space hoặc bằng cách rời ô).
- [ ] Commit bằng space: sau khoảng 300 ms văn bản được lưu; tải lại trang YouTube (cài đặt được đọc khi trang tải), rồi một video có tiêu đề chứa `tiếng` bị ẩn. Autocorrect đã tắt: bàn phím không viết hoa hay đổi `skibidi` hoặc `=game`.
- [ ] Bàn phím cứng hoặc IME khác (bàn phím Samsung): lặp lại hai kiểm tra đầu.
Ghi lại: ứng dụng bàn phím và phiên bản, phiên bản Android, và nội dung ô sau khi Back.

## 8. Đăng danh sách lọc (sau soak)
- [ ] KHANG hoặc chủ danh sách: ký bằng key thật, `FILTERS_SIGNING_KEY=<path> ./sign.sh`, kỳ vọng `Verified OK`. Chỉ chủ danh sách có key.
- [ ] Commit `filters.json` và `filters.json.sig` trong một commit local, clone vào thư mục mới, `./verify.sh`: `Verified OK`. Push. Ghi SHA commit.
- [ ] Cả hai URL phục vụ phiên bản mới và chữ ký hợp lệ (raw.githubusercontent.com main, và jsDelivr ghim theo SHA commit; không dùng `@main`).
- [ ] `filters/filters.json` kèm trong mã nguồn APK cùng phiên bản với danh sách đã đăng.

## 9. Đăng APK
- [ ] GitHub release cho `v1.0`: APK, file `.sha256`, RELEASE_NOTES_1.0.md làm phần mô tả, giữ mục “Chưa kiểm chứng trên điện thoại thật”. Ghi rõ ai build, ngày, kết quả soak, và rằng bản này chưa được kiểm trên điện thoại thật.
- [ ] KHANG: báo anh ấy bản release đã có và ở đâu. Không đính kèm APK vào tin nhắn.
- [ ] Tải APK đã đăng và so sha256 với giá trị đã ghi.
- [ ] STATUS.md: APK mới nhất, commit, sha256, phiên bản filters, commit của filters.
- [ ] Theo dõi rig 1 giờ với danh sách đã đăng: Màn hình chính hiện phiên bản danh sách mới, không có lỗi từ chối chữ ký trong log. Người phụ trách (đề xuất): bên rig theo dõi và báo; người build và ký APK đánh dấu ô.

## Nếu một bước lỗi
Dừng. Không sửa `filters.json` sau khi đã ký (ký lại). Không ký bằng debug key hay keystore khác. Bản phát hành hỏng được sửa tiến bằng versionCode cao hơn và phiên bản danh sách lọc mới (RELEASING.md "Rollback").
