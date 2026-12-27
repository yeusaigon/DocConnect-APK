# Doc Connect

Ứng dụng Android đọc tài liệu PDF & Office **miễn phí, không quảng cáo, không đăng nhập, hoạt động 100% offline** trên điện thoại, máy gập và máy tính bảng (Android 8.0+ / API 26–35).

Thuộc hệ sinh thái **Connect Open** (`vn.connectopen.doc`) — Tác giả: **Phan Minh Trí**.

---

## Điểm mới nổi bật trong `v4.0.0`

- **Trình kết xuất Rich Office (1A · 100% Offline):**
  - **Word (`.docx`):** Khung trang giấy A4 nổi khối bóng đổ, giữ nguyên màu chữ, highlight, thụt lề, căn đều 2 bên, bảng gộp ô có màu + chuyển 1 chạm **Trang A4 ↔ Di động**.
  - **Excel (`.xlsx` / `.csv`):** Giữ màu nền & chữ từ `styles.xml`, gộp ô (`mergeCells`), độ rộng cột thực tế, căn phải số, báo đỏ số âm, thanh công thức **`fx`** & tab sheet đáy.
  - **PowerPoint (`.pptx`):** Khung Slide đúng tỷ lệ **`16:9` / `4:3`**, màu nền & tọa độ thật của khung chữ/ảnh, ghi chú diễn giả & dải chọn nhanh slide.
- **Auto-Hide Header & Giao diện Thương mại:** TopBar tự trượt ẩn khi cuộn ở cả Thư viện (`enterAlwaysScrollBehavior`) và Trình đọc; tự đổi màu nhấn theo từng loại tài liệu (Đỏ PDF · Cobalt Word · Lục bảo Excel · Cam Slide · Tím Text); icon tệp gradient gập góc.
- **Nhận diện chính xác 4 nhóm thiết bị (`androidx.window:window:1.3.0`):**
  - **Điện thoại dọc / xoay ngang:** Không ép Drawer khi xoay ngang; tự chuyển lưới 2 cột và đọc toàn màn hình.
  - **Máy gập (Foldable):** Chia 2 khung né đúng đường bản lề dọc (`Book`) và chế độ đặt bàn (`Tabletop` nửa trên chiếu slide, nửa dưới điều khiển & ghi chú).
  - **Máy tính bảng (Tablet):** Thanh **Navigation Rail gọn `72dp`** + 2 khung `35% / 65%`.
- **Trang Công cụ thiết kế lại hoàn toàn (17 công cụ 100% offline, không mô tả thừa):** Ảnh→PDF, Office→PDF, PDF→PNG/TXT, Excel→CSV/PDF, Gộp PDF, Tách trang, **Xoay trang 90°/180°/270°**, **Đóng dấu Watermark tiếng Việt**, **Đánh số trang**, **Nén nhẹ PDF**, **Khóa mật khẩu AES-128**, **Gỡ mật khẩu**, **Trích ảnh từ Office (.zip)**, Đọc TTS & In A4.

---

## Kiến trúc 2 nhánh phát hành (Dual-Flavor)

| Flavor | Mục đích | Quyền Internet | Quyền đọc bộ nhớ |
|---|---|---|---|
| `github` | Phát hành nhanh trên GitHub Releases | Có (`INTERNET`, `ACCESS_NETWORK_STATE`) | `MANAGE_EXTERNAL_STORAGE` + `READ_EXTERNAL_STORAGE` (≤29) |
| `play` | Nộp Google Play Console (`.aab`) | **Không** (0 quyền Internet) | `READ_EXTERNAL_STORAGE` (≤29) + SAF `EXTRA_INITIAL_URI` |

---

## Tải APK chính thức

Tải phiên bản mới nhất tại mục [Releases](https://github.com/yeusaigon/DocConnect-APK/releases/latest).
