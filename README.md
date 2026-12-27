# Doc Connect

Ứng dụng Android đọc tài liệu PDF & Office **miễn phí, không quảng cáo, không đăng nhập, hoạt động 100% offline** trên điện thoại, máy gập và máy tính bảng (Android 8.0+ / API 26–35).

Thuộc hệ sinh thái **Connect Open** (`vn.connectopen.doc`) — Tác giả: **Phan Minh Trí**.

---

## Điểm mới nổi bật trong `v5.1.0` (Hệ thống Font 3 tầng & Hybrid Pro Engine)

- **Hệ thống Font chữ 3 tầng (Chuẩn Google Play · Nhẹ hơn `v5.0`):**
  - **Tầng 1 — Font cá nhân từ máy (`.ttf` / `.otf` / `.woff2`):** Cho phép tự nạp các file font người dùng có sẵn (ví dụ *Times New Roman*, *VNI*, *UTM*, *SF Pro*...) trong **Cài đặt → Font chữ**; tự đọc bảng tên nhị phân OpenType/TrueType để nhận diện họ font & Bold/Italic, ưu tiên ghi đè cục bộ 100% offline.
  - **Tầng 2 — 6 bộ font mã nguồn mở khớp 1:1 kích thước MS Office (chỉ `968 KB`):** **Tinos** (*Times New Roman*), **Caladea** (*Cambria/Georgia*), **Carlito** (*Calibri/Aptos/Segoe UI*), **Arimo** (*Arial/Tahoma/Verdana*), **Cousine** (*Courier New/Consolas*) và **Be Vietnam Pro**.
  - **Tầng 3 — Chuyển nhanh 4 chế độ Font trong Cài đặt & Menu đọc `⋮`:** *Gốc Office* · *Hệ thống Android (`Roboto`)* · *Be Vietnam* · *Times VN*.
- **Word chuẩn văn bản hành chính Việt Nam (`.docx`, `.odt`, `.rtf`):**
  - Tích hợp lõi mã nguồn mở **`docx-preview` (Apache 2.0)** + **`JSZip`** chạy 100% offline qua luồng cục bộ (0 Base64, không phình RAM) kết hợp 3 bản vá chuyên sâu cho văn bản Việt Nam: hiển thị sắc nét đường gạch ngang VML `<v:line>` dưới Quốc hiệu/Tiêu đề, giữ đúng vị trí ảnh nổi `<wp:anchor>` và căn chuẩn bảng không viền / bảng chữ ký `<w:tblInd>`.
  - Đóng gói bộ font tiếng Việt mã nguồn mở khớp 1:1 kích thước MS Office (**Tinos** = *Times New Roman*, **Carlito** = *Calibri*, **Arimo** = *Arial*), chuyển nhanh **Trang A4 ↔ Di động**, bấm **Mục lục nhảy thẳng tới đoạn**, **Tìm kiếm có đếm `1/N` & nút ▲/▼**.
  - Bổ sung trình đọc định dạng thật cho **`.odt`** và **`.rtf`** (hỗ trợ đầy đủ Unicode tiếng Việt).
- **Excel chuyên sâu (`.xlsx`, `.xls`, `.ods`, `.csv`):**
  - Giải mã đầy đủ **màu chủ đề `xl/theme/theme1.xml` + HLS `tint` + bảng màu `indexed`**, **định dạng số `numFmt`** (`#,##0`, `0.0%`, tiền tệ `₫`, ngày/giờ), **viền ô**, **tự xuống dòng `wrapText`**, chiều cao dòng, ẩn hàng/cột, hiển thị **công thức gốc (`=SUM(...)`) trên thanh `fx`**, và tải phân trang mượt cho bảng tính lớn **>5.000 dòng**.
  - Tích hợp **SheetJS CE (Apache 2.0)** chạy 100% offline đọc bảng tính thật cho file cũ **`.xls` (97–2003)** và **`.ods`**.
- **PowerPoint chuẩn bố cục (`.pptx`):**
  - Kế thừa đầy đủ **`SlideMaster` → `SlideLayout` → `Slide` + `theme1.xml`** (`schemeClr` + `tint`/`shade`/`lumMod`), nền gradient/ảnh nền, nhóm hình `<p:grpSp>`, vẽ **bảng có màu (`a:tbl`)** và **hình khối SVG (mũi tên, đường kẻ, hình học)** trên khung tỷ lệ cố định `960×540` tự co giãn theo màn hình.
- **Gia cố độ ổn định toàn hệ thống:**
  - Chuyển sang **stream tệp & ảnh trực tiếp từ đĩa cache** (`shouldInterceptRequest`), dọn sạch vòng đời `WebView.destroy()`, đọc sẵn tỷ lệ từng trang PDF ngang/dọc không nhảy khung khi cuộn, và cơ chế **Safe Fallback** tự phục hồi khi gặp file XML hỏng.
- **Giữ trọn sức mạnh từ v3–v4:** Logo `Doc Lens`, Menu 3 gạch + Navigation Rail `72dp` trên Tablet, nhận diện 4 nhóm thiết bị (`androidx.window 1.3.0`), Auto-Hide Header, **17 công cụ PDF/Office offline**.

---

## Kiến trúc 2 nhánh phát hành (Dual-Flavor)

| Flavor | Mục đích | Quyền Internet | Quyền đọc bộ nhớ |
|---|---|---|---|
| `github` | Phát hành nhanh trên GitHub Releases | Có (`INTERNET`, `ACCESS_NETWORK_STATE`) | `MANAGE_EXTERNAL_STORAGE` + `READ_EXTERNAL_STORAGE` (≤29) |
| `play` | Nộp Google Play Console (`.aab`) | **Không** (0 quyền Internet) | `READ_EXTERNAL_STORAGE` (≤29) + SAF `EXTRA_INITIAL_URI` |

---

## Tải APK chính thức

Tải phiên bản mới nhất tại mục [Releases](https://github.com/yeusaigon/DocConnect-APK/releases/latest).
