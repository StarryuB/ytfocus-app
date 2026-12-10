Bản VI của docs/REVIVE_TRUTH.md @ e2ceb7ea

# Hồi sinh sau khi khởi động lại máy và sau khi bị kết thúc tiến trình: mục lục kiểm (2026-12-08, không có lỗi mới)

Kiểm tra lại vòng đời khởi động lại máy và kết thúc tiến trình trên base 6e355214. Các tài liệu sở hữu
được liệt kê theo từng câu trả lời; tệp này chỉ thêm phần ánh xạ theo từng câu hỏi và danh sách gộp các
trường hợp im lặng, để lần kiểm sau chỉ soát độ lệch thay vì suy lại từ đầu.

## 1. Có bộ nhận BOOT_COMPLETED không?

Có: `.vpn.BootReceiver` (AndroidManifest.xml:42-44), phần thân ở Watchdog.kt:174 (BootReceiver). Bộ canh chừng
đã sẵn sàng nghĩa là bộ lọc đang bật: `Watchdog.resetDown`, rồi `BootStart.run` bật
dịch vụ ngay với extra khởi động; nếu lần bật bị từ chối thì lùi về hẹn giờ 20 giây
(Watchdog.kt:210 (BOOT_RESTART_MS)). BOOT_COMPLETED được miễn khỏi giới hạn FGS khi chạy nền
và các loại FGS của ứng dụng không nằm trong danh sách bị từ chối của Android 15. Cùng dạng cho một lần cập nhật ứng dụng:
Watchdog.kt:157 (ReplaceReceiver). Tài liệu sở hữu: BOOT_UPDATE_PATHS.md. Ghim: BootStartTest,
BootFailTest, BootConsentTest, BootLifecycleModelTest.

## 2. Bộ lọc có trở lại đúng trạng thái trước khi khởi động lại máy không?

Bit bền là cờ sẵn sàng trong preferences `ytf_watchdog`, ghi bằng commit()
(Watchdog.kt:22 (isArmed)); nó sống qua khởi động lại máy và qua việc tiến trình bị kết thúc, và một lần khởi động với cờ này false
không làm gì (BootStartTest.filterOffDoesNothing). Quyền VPN đã cấp được giữ qua các lần khởi động lại máy (trạng thái
hệ thống). Cài đặt (công tắc, từ khóa, kênh) nằm trong DataStore; danh sách lọc và CA nằm
trên đĩa (bảng BOOT_STORAGE.md). Một khoảng hở có thật: một lần đọc cài đặt chậm hơn 2 giây sau khi khởi động
nguội sẽ dùng các giá trị mặc định dựng sẵn cho đến khi giá trị đầu tiên về (LOW_MEMORY_KILL.md, "Silent
cases"). Không có gì trong chính đường khởi động có thể lặng lẽ tắt một bộ lọc đã sẵn sàng.

## 3. Dịch vụ bị kết thúc: ai hồi sinh nó?

| Trường hợp | Bên hồi sinh | Bằng chứng |
| --- | --- | --- |
| Tiến trình bị kết thúc (hết bộ nhớ, `kill -9`, trình dọn của hãng máy) | hệ thống khởi động lại kiểu sticky (START_STICKY) hoặc hẹn giờ của bộ canh chừng, vốn nằm trong hệ thống và sống sót sau tiến trình | RESTART_PATHS.md dòng 3; ghim CrashRestartPinTest, SystemStartRetryTest |
| Vuốt khỏi màn hình ứng dụng gần đây (Recents) | dịch vụ vẫn ở lại (AndroidManifest.xml:58 stopWithTask="false"); hãng máy vẫn kết thúc tiến trình thì: hẹn giờ kéo về 5 giây (YtVpnService.kt:928 (onTaskRemoved), TaskRemovedPolicy) | ghim TaskRemovedTest |
| Đã đặt VPN luôn bật | hệ thống tự khởi động lại dịch vụ với action android.net.VpnService, kể cả từ trạng thái E | WATCHDOG_STATE_TABLE.md dòng "Always-on start"; ghim AlwaysOnTest |
| Buộc dừng | không ai, cho đến khi có VPN luôn bật, một lần mở ứng dụng (MainActivity.kt:89 (rearmDelayMs)), một lần khởi động máy hoặc một lần cập nhật | WATCHDOG_STATE_TABLE.md trạng thái E; ghim OemKillTest |

Một lần khởi động sticky với intent null khi chưa sẵn sàng bị từ chối (StartGate.kt:30 (stickyStartAllowed)), nên một
tiến trình chết ngay sau khi người dùng dừng không kéo bộ lọc trở lại.

## 4. Giao diện và thông báo có khớp trạng thái dịch vụ thật sau mỗi trường hợp không?

Màn hình chính đọc trạng thái sống từ `YtVpnService.isRunning` (HomeScreen.kt:124) và các cờ đã lưu
(sẵn sàng, ngắt) từ cùng preferences mà bộ canh chừng dùng, nên nút và dòng trạng thái
không thể mâu thuẫn với bên khởi động lại về việc bộ lọc có nên bật hay không. Phía thông báo
đã được lập bảng đầy đủ trong NOTIFICATIONS.md: id 1 đang chạy (do chính dịch vụ đăng), id 2 đã dừng hoặc
khởi động lại bị từ chối, id 4 không có hẹn giờ, id 5 bị chặn khi ở chế độ chặn kết nối. Một cảnh báo "đã dừng" cũ được xóa bởi
bất kỳ lần bật thành công nào (StaleStoppedAlertTest). Một tiến trình đã chết không đăng gì - cảnh báo
xuất hiện ở lần thử khởi động lại, là lúc đầu tiên có thứ gì đó đang chạy để đăng nó.

## Các trường hợp im lặng, gộp lại (đều đã có tài liệu; không có cái nào mới)

1. Buộc dừng khi không có VPN luôn bật, ứng dụng không bao giờ được mở: tắt và im lặng. Android không có callback; ứng dụng
   không sửa được (RESTART_PATHS.md dòng 5, trạng thái E).
2. Bị kết thúc tiến trình, hãng máy chặn lần khởi động lại sticky, Doze làm trễ hẹn giờ: tắt tới khoảng 5 phút cộng một
   khe Doze mà không có cảnh báo, vì không có gì đang chạy để đăng. VPN luôn bật kèm
   chế độ chặn kết nối đóng khoảng hở này (LOW_MEMORY_KILL.md).
3. Một lần khởi động máy mà tiến trình chết trước startForeground thì không có hẹn giờ dự phòng (RESTART_PATHS.md
   dòng 7; ca R3 của rig trong RIG_EXTRA_CHECKS.md sẽ quyết định).
4. Bị kết thúc tiến trình trong khoảng giữa lần bật lúc khởi động máy và `Watchdog.arm`: trạng thái E (WATCHDOG_STATE_TABLE.md
   quan sát 4).
5. Khoảng 2 giây dùng giá trị mặc định của cài đặt sau khi khởi động nguội (LOW_MEMORY_KILL.md).

Trường hợp 1 và 4 là giới hạn của Android; 3 chờ một lần đo trên rig; 2 và 5 là các khoảng rủi ro thấp đã được ghi lại.
Không cái nào là lỗi mã mà lần kiểm này tìm ra, nên không có RED.
