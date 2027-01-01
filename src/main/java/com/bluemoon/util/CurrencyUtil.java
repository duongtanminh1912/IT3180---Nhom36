package com.bluemoon.util;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.regex.Pattern;

/** Dinh dang tien te va ngay thang theo kieu Viet Nam. Dung chung toan he thong. */
public final class CurrencyUtil {

    private static final Locale VN = Locale.forLanguageTag("vi-VN");

    /**
     * Dinh dang ngay dd/MM/uuuu, bat buoc dung ngay co that.
     *
     * Hai chi tiet de bo sot:
     *
     *  - ResolverStyle.STRICT: che do mac dinh (SMART) am tham sua ngay khong
     *    ton tai thanh ngay gan nhat, 31/02/2026 tro thanh 28/02/2026. Nguoi
     *    dung go nham se khong duoc bao gi va ngay nop tien luu vao sai.
     *  - uuuu thay vi yyyy: o che do STRICT, yyyy la "nam trong ky nguyen" nen
     *    doi phai co them ky nguyen di kem, khong thi nem loi. uuuu la nam theo
     *    lich thong thuong.
     */
    private static final DateTimeFormatter NGAY =
            DateTimeFormatter.ofPattern("dd/MM/uuuu")
                             .withResolverStyle(ResolverStyle.STRICT);

    private CurrencyUtil() {
    }

    /** 641750 -> "641.750 d" */
    public static String tien(BigDecimal soTien) {
        if (soTien == null) {
            return "";
        }
        return NumberFormat.getInstance(VN).format(soTien) + " đ";
    }

    /** 641750 -> "641.750" (khong co don vi, dung cho o nhap lieu) */
    public static String so(BigDecimal soTien) {
        if (soTien == null) {
            return "";
        }
        return NumberFormat.getInstance(VN).format(soTien);
    }

    /*
     * Ba cach viet so tien duoc chap nhan. Dau ngan cach hang nghin luon dung
     * truoc DUNG ba chu so, dau thap phan dung truoc mot hoac hai chu so, nen
     * khong the nham hai loai voi nhau.
     */
    /** 641750 | 8500,5 | 8500.50 */
    private static final Pattern KHONG_NGAN_CACH =
            Pattern.compile("-?\\d+([.,]\\d{1,2})?");
    /** 641.750 | 1.234.567 | 8.500,50 */
    private static final Pattern NGAN_CACH_CHAM =
            Pattern.compile("-?[1-9]\\d{0,2}(\\.\\d{3})+(,\\d{1,2})?");
    /** 641,750 | 1,234,567 | 8,500.50 */
    private static final Pattern NGAN_CACH_PHAY =
            Pattern.compile("-?[1-9]\\d{0,2}(,\\d{3})+(\\.\\d{1,2})?");

    /**
     * Doc so tien nguoi dung go vao. Chap nhan "641.750", "641750", "641 750"
     * va don gia co phan le nhu "8500,5".
     *
     * Khong duoc xoa het dau cham, dau phay roi doc phan con lai: "8500,5" se
     * thanh 85005, don gia tang gap muoi ma khong ai bao gi (BUG-30). Cach viet
     * nao khong ro nghia thi bao loi de nguoi dung go lai.
     */
    public static BigDecimal docTien(String nhapVao) {
        if (nhapVao == null || nhapVao.isBlank()) {
            throw new IllegalArgumentException("Chưa nhập số tiền");
        }
        // \u00A0 va \u202F la hai loai dau cach khong ngat dong, hay lan vao
        // khi sao chep tu Excel hoac trang web.
        String s = nhapVao.replaceAll("[\\s\\u00A0\\u202FđĐ]", "");
        if (KHONG_NGAN_CACH.matcher(s).matches()) {
            return new BigDecimal(s.replace(',', '.'));
        }
        if (NGAN_CACH_CHAM.matcher(s).matches()) {
            return new BigDecimal(s.replace(".", "").replace(',', '.'));
        }
        if (NGAN_CACH_PHAY.matcher(s).matches()) {
            return new BigDecimal(s.replace(",", ""));
        }
        throw new IllegalArgumentException(
                "Số tiền không hợp lệ: " + nhapVao.trim()
              + ". Ví dụ cách viết đúng: 641.750");
    }

    /** Doc so tien nop hoac so tien hoa don: phai la so nguyen dong. */
    public static BigDecimal docTienNguyen(String nhapVao) {
        BigDecimal v = docTien(nhapVao);
        if (!laSoNguyen(v)) {
            throw new IllegalArgumentException(
                    "Số tiền phải là số nguyên đồng, không có phần lẻ: " + nhapVao.trim()
                  + ". Ví dụ cách viết đúng: 641.750");
        }
        return v;
    }

    /** 641750 va 641750.00 la so nguyen dong, 641750.5 thi khong. */
    public static boolean laSoNguyen(BigDecimal soTien) {
        return soTien.stripTrailingZeros().scale() <= 0;
    }

    /**
     * Doc dien tich nguoi dung go vao: "75,5" hoac "75.5" -> 75.50.
     * Khac docTien: o day dau phay/cham la phan thap phan, khong phai ngan cach
     * hang nghin, vi dien tich can ho khong bao gio toi 1.000 m2.
     */
    public static BigDecimal docDienTich(String nhapVao) {
        if (nhapVao == null || nhapVao.isBlank()) {
            throw new IllegalArgumentException("Chưa nhập diện tích");
        }
        try {
            BigDecimal v = new BigDecimal(nhapVao.trim().replace(",", "."));
            if (v.signum() <= 0) {
                throw new IllegalArgumentException("Diện tích phải lớn hơn 0");
            }
            return v.setScale(2, java.math.RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Diện tích không hợp lệ: " + nhapVao);
        }
    }

    /** LocalDate -> "30/09/2026" */
    public static String ngay(LocalDate ngay) {
        return ngay == null ? "" : ngay.format(NGAY);
    }

    /** "30/09/2026" -> LocalDate */
    public static LocalDate docNgay(String nhapVao) {
        if (nhapVao == null || nhapVao.isBlank()) {
            throw new IllegalArgumentException("Chua nhap ngay");
        }
        try {
            return LocalDate.parse(nhapVao.trim(), NGAY);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException(
                    "Ngay khong hop le, can dang dd/MM/yyyy: " + nhapVao);
        }
    }
}
