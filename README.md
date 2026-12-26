# Doc Connect

Ứng dụng Android đọc tài liệu PDF & Office **miễn phí, không quảng cáo, không đăng nhập, hoạt động 100% offline** trên điện thoại và máy tính bảng (Android 8.0+ / API 26–35).

Thuộc hệ sinh thái **Connect Open** (`vn.connectopen.doc`) — Tác giả: **Phan Minh Trí**.

---

## Điểm mới nổi bật trong `v3.0.0`

- **Biểu tượng thương hiệu mới `Doc Lens`:** Chữ **D** tài liệu kết hợp kính đọc cam san hô trên nền xanh Brand Cobalt & Sky (`#06ACFF → #002CCB`), tách biệt rõ ràng với các ứng dụng chia sẻ.
- **Menu 3 gạch (`≡`) tối giản & Mở rộng tối đa không gian:** Loại bỏ Bottom Bar 4 tab, rút gọn TopBar 1 dòng, gộp bộ lọc thành 1 hàng chip có đếm số, gom menu từng tệp vào nút `⋮`.
- **Quét thiết bị thông minh theo 2 nhánh phân phối:**
  - Bản **`github`**: Hỗ trợ quyền *Tất cả tệp* (`MANAGE_EXTERNAL_STORAGE` trên Android 11+ / `READ_EXTERNAL_STORAGE` trên Android 8–10) tự động quét sạch PDF/Word/Excel/Slide trong Download, Documents, Zalo, Telegram chỉ 1 chạm.
  - Bản **`play`**: **0 quyền `INTERNET`, 0 quyền `MANAGE_EXTERNAL_STORAGE`**; tự quét qua `READ_EXTERNAL_STORAGE` ở Android 8–10 và dùng SAF mở thẳng vào `Download` / `Documents` (`EXTRA_INITIAL_URI`) trên Android 11+.
- **Trình đọc toàn màn hình (Immersive Tap-to-Toggle) & Chụm 2 ngón cả 5 định dạng:**
  - Chạm giữa màn hình để ẩn/hiện thanh công cụ, gom nút phụ vào menu `⋮`.
  - **PDF:** Pinch 2 ngón ngay từ `1x` đến `5x`, chạm đúp `2.4x` đúng tâm ngón tay chạm, cuộn dọc mượt khi đang zoom và tự tái render HD (tới `3000px`), chạm số trang góc dưới để nhảy trang nhanh.
  - **Word & Text:** Chụm 2 ngón đổi cỡ chữ tức thì (`11sp–32sp`).
  - **Excel & CSV:** Chụm 2 ngón thu phóng đồng bộ độ rộng cột & chữ (`65%–220%`), cố định dòng tiêu đề.
  - **PowerPoint:** Vuốt ngang mượt (`HorizontalPager`) kết hợp pinch 2 ngón từng slide (`1x–4x`).

---

## Kiến trúc 2 nhánh phát hành (Dual-Flavor)

| Flavor | Mục đích | Quyền Internet | Quyền đọc bộ nhớ |
|---|---|---|---|
| `github` | Phát hành nhanh trên GitHub Releases | Có (`INTERNET`, `ACCESS_NETWORK_STATE`) | `MANAGE_EXTERNAL_STORAGE` + `READ_EXTERNAL_STORAGE` (≤29) |
| `play` | Nộp Google Play Console (`.aab`) | **Không** (0 quyền Internet) | `READ_EXTERNAL_STORAGE` (≤29) + SAF `EXTRA_INITIAL_URI` |

---

## Tải APK chính thức

Tải phiên bản mới nhất tại mục [Releases](https://github.com/yeusaigon/DocConnect-APK/releases/latest).
