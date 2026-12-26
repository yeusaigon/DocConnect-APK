# Doc Connect

Ứng dụng Android đọc tài liệu PDF & Office **miễn phí, không quảng cáo, không đăng nhập, hoạt động 100% offline** trên điện thoại và máy tính bảng (Android 8.0+ / API 26–35).

Thuộc hệ sinh thái **Connect Open** (`vn.connectopen.doc`) — Tác giả: **Phan Minh Trí**.

---

## Tính năng chính

- **Chỉ đọc — An toàn tuyệt đối với file gốc:** Hỗ trợ đọc offline qua Storage Access Framework (`OpenDocumentTree` / `OpenDocument`) và `ACTION_VIEW` / `ACTION_SEND`, không xin quyền `MANAGE_EXTERNAL_STORAGE`.
- **Định dạng hỗ trợ:**
  - **PDF:** `PdfRenderer` + `Apache PDFBox-Android` (hỗ trợ mở PDF đặt mật khẩu cục bộ, tìm kiếm văn bản trong PDF, nhảy trang nhanh, chế độ đảo màu đêm, khóa lề vừa màn hình `Fit-Width`).
  - **Word & Text:** `.docx`, `.doc`, `.txt`, `.md`, `.json`, `.xml`, `.csv` (mục lục heading, đọc bằng giọng nói TTS offline).
  - **Bảng tính:** `.xlsx`, `.xls`, `.csv` (cuộn 2 chiều, tìm kiếm nhanh theo ô/dòng).
  - **Trình chiếu:** `.pptx`, `.ppt` (xem theo trang slide + ghi chú diễn giả).
- **Bộ công cụ chuyển đổi & chia sẻ offline (Công cụ):**
  - Ảnh -> PDF (nhiều ảnh thành 1 file `.pdf`).
  - Word / Text / Bảng tính / Slide -> PDF (in PDF offline).
  - PDF -> Văn bản (`.txt`) hoặc Tách từng trang ảnh `.png`.
  - Ghép nhiều file PDF & Tách trang PDF theo dải trang (ví dụ `1-3, 5`).
  - Bảng tính `.xlsx` / `.xls` -> `.csv` (UTF-8 BOM chuẩn mở bằng Excel).
  - In tài liệu hệ thống (`PrintManager`) & chia sẻ tức thì qua `FileProvider`.
- **Giao diện Material 3 Adaptive:** Tối ưu cho cả điện thoại (thanh điều hướng dưới) và máy tính bảng / màn hình gập (`NavigationSuiteScaffold` + `ListDetailPaneScaffold` 2 cột).

---

## Kiến trúc 2 nhánh phát hành (Dual-Flavor)

| Flavor | Mục đích | Quyền Internet | Cập nhật |
|---|---|---|---|
| `github` | Phát hành nhanh trên GitHub Releases | Có (`INTERNET`, `ACCESS_NETWORK_STATE`) | Tự kiểm tra bản mới tại `yeusaigon/DocConnect-APK` |
| `play` | Nộp Google Play Console (`.aab`) | **Không** (0 quyền Internet, offline 100%) | Qua Google Play |

---

## Hướng dẫn build từ mã nguồn

Yêu cầu JDK 17+ và Android SDK (compileSdk 35, targetSdk 35, minSdk 26):

```bash
# Chạy kiểm thử đơn vị (Unit Test)
./gradlew testGithubReleaseUnitTest

# Kiểm tra Lint
./gradlew lintGithubRelease

# Build APK bản GitHub (Debug)
./gradlew assembleGithubDebug

# Build APK / AAB Release (khi đã cấu hình keystore)
./gradlew assembleGithubRelease assemblePlayRelease bundlePlayRelease
```

---

## Tải APK chính thức

Tải phiên bản mới nhất tại mục [Releases](https://github.com/yeusaigon/DocConnect-APK/releases/latest).
