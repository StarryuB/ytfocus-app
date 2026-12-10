Bản VI của docs/CONTRAST.md @ 8d547b02

# Độ tương phản màu

Đo bằng `python3 tools/contrast-scan.py` (độ chói tương đối theo WCAG 2.x) trên `values/colors.xml` và `values-night/colors.xml`. Phép kiểm `tools/contrast-scan-test.js` chạy nó với `--check` và hỏng nếu một cặp bên dưới tụt xuống dưới mức tối thiểu.

Mức tối thiểu: chữ 4,5:1 (3:1 chỉ cho chữ lớn, và ứng dụng không dùng chữ lớn), phần của điều khiển (rãnh và viền của công tắc, thanh tiến trình, vòng focus) 3:1. Ô tô màu trang trí và đường kẻ phân cách không có mức tối thiểu.

Chữ chỉ được vẽ bằng `ink`, `quiet`, `warn` và `page` (trên nút `ink`). Các cặp mà mã dùng:

| Cặp | Sáng | Tối | Tối thiểu |
| --- | --- | --- | --- |
| ink trên page | 16.50 | 17.20 | 4.5 |
| ink trên sheet | 15.24 | 14.55 | 4.5 |
| quiet (ghi chú) trên page | 6.32 | 8.84 | 4.5 |
| quiet (ghi chú) trên sheet | 5.84 | 7.48 | 4.5 |
| warn trên page | 6.03 | 8.30 | 4.5 |
| warn trên sheet | 5.57 | 7.02 | 4.5 |
| page trên ink (nhãn nút) | 16.50 | 17.20 | 4.5 |
| rãnh công tắc ink trên sheet | 15.24 | 14.55 | 3 |
| viền công tắc tắt quiet trên sheet | 5.84 | 7.48 | 3 |
| thanh tiến trình đã đầy ink trên page | 16.50 | 17.20 | 3 |
| vòng focus ink trên page / sheet | 16.50 / 15.24 | 17.20 / 14.55 | 3 |

Không cặp nào dưới mức tối thiểu của nó, nên không đổi màu nào.

Các trạng thái (cùng script, mục "states"). Khi chạm giữ, một lớp ink 10 % phủ lên mục; vòng focus dày 2 dp màu ink; một hàng công tắc bị vô hiệu được vẽ ở độ đục 50 %.

| Trạng thái | Sáng | Tối | Tối thiểu |
| --- | --- | --- | --- |
| đang chạm: chữ ink trên sheet / page | 12.54 / 13.55 | 10.86 / 13.31 | 4.5 |
| đang chạm: ghi chú quiet trên sheet / page | 4.80 / 5.19 | 5.58 / 6.84 | 4.5 |
| đang chạm: nhãn nút (lớp phủ là ink trên ink) | 16.50 | 17.20 | 4.5 |
| vòng focus trên sheet đang chạm | 12.54 | 10.86 | 3 |
| bị vô hiệu: tiêu đề ink ở 50 % trên sheet / page | 3.22 / 3.26 | 4.67 / 4.97 | không có (không hoạt động) |
| bị vô hiệu: ghi chú quiet ở 50 % trên sheet / page | 2.13 / 2.20 | 2.94 / 3.09 | không có (không hoạt động) |

Trạng thái đang chạm và đang focus đều đạt mức tối thiểu, nên không đổi màu nào. Ghi chú quiet trên thẻ đang chạm ở giao diện sáng có ít dư địa nhất (4,80 so với 4,5). Chữ bị vô hiệu thấp hơn 4,5 ở cả hai giao diện, trừ tiêu đề ink ban đêm trên page và trên sheet (4,97 / 4,67); WCAG 1.4.3 miễn cho thành phần không hoạt động, và lý do một công tắc bị vô hiệu cũng được đọc to qua mô tả trạng thái của nó.

Không bắt buộc đạt mức tối thiểu, và cố ý để thấp:
- Nền công tắc tắt `modifier` trên sheet (1,34 sáng, 1,73 tối): viền (5,84 / 7,48) cho thấy trạng thái.
- Thanh tiến trình chưa đầy `rule` trên page (1,32 / 1,60) và đường phân cách `rule` trên sheet (1,22 / 1,35): thanh đã đầy (ink) và chữ mang ý nghĩa.
- Công tắc bị vô hiệu được vẽ ở nửa độ đục. WCAG miễn cho thành phần không hoạt động. Đo trên sheet: ink 3,22 sáng / 4,67 tối, quiet 2,13 / 2,94.

Script không đo: biểu tượng launcher và biểu tượng thông báo (do hệ thống vẽ), chữ đè lên ảnh hoặc video (ứng dụng không vẽ cái nào), và các màu do hệ thống thêm vào (thanh trạng thái, hộp thoại, trang cài đặt của Android).

Màu không dùng: `key` và `ic_launcher_background` được định nghĩa nhưng không được vẽ ở đâu. Nếu một ngày `key` được dùng lại, các tỉ lệ dự kiến của nó đã được ghim trong cùng phép kiểm: làm nền thì đạt với chữ ink, quiet và warn ở cả hai giao diện (sáng 17.10 / 6.55 / 6.25, tối 11.21 / 5.76 / 5.41); làm chữ trên page hoặc sheet thì vô hình (1,04-1,53), nên cách dùng đó không bao giờ được phép.
