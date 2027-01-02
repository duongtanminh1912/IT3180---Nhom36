package com.bluemoon.service;

import com.bluemoon.config.DatabaseConnection;
import com.bluemoon.dao.HoKhauDAO;
import com.bluemoon.dao.KhoanThuDAO;
import com.bluemoon.dao.PhaiThuDAO;
import com.bluemoon.model.HoKhau;
import com.bluemoon.model.KhoanThu;
import com.bluemoon.model.PhaiThu;
import com.bluemoon.util.CurrencyUtil;
import com.bluemoon.util.Session;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Luong 2: tao khoan thu va phat sinh danh sach phai nop.
 *
 * Day la luong kho nhat ve nghiep vu: mot thao tac cua nguoi dung sinh ra hang
 * tram ban ghi, va tat ca phai thanh cong hoac khong gi ca.
 */
public class KhoanThuService {

    private final KhoanThuDAO khoanThuDAO = new KhoanThuDAO();
    private final PhaiThuDAO phaiThuDAO   = new PhaiThuDAO();
    private final HoKhauDAO  hoKhauDAO    = new HoKhauDAO();

    /** Ket qua cua mot lan phat sinh phai thu, de man hinh bao lai cho nguoi dung. */
    public record KetQuaTao(int khoanThuId, int soHoPhatSinh, BigDecimal tongDuKien) {
    }

    /**
     * Mot ho dang o can xem lai trong mot khoan thu, kem so tien se phai nop:
     * ho chua co trong khoan, hoac ho da co nhung so xe da doi (BUG-44).
     *
     * @param nenThem danh dau san. Ho lap truoc khi het han nop kha nang cao la
     *                bi sot; ho lap sau han nop thuong khong phai tra khoan nay.
     * @param daCo    dong phai thu hien tai, null neu ho chua co trong khoan
     */
    public record HoChuaCo(HoKhau ho, BigDecimal soTien, boolean nenThem, PhaiThu daCo) {

        /** So tien tang them (am neu giam) khi ap dung. */
        public BigDecimal chenhLech() {
            return daCo == null ? soTien : soTien.subtract(daCo.getSoTienPhaiNop());
        }
    }

    /**
     * Tao khoan thu, dong thoi phat sinh danh sach phai nop cho tung ho.
     *
     * Toan bo nam trong mot transaction. Neu chen duoc khoan thu roi chet giua
     * chung luc sinh dong phai thu, se co mot khoan thu khong ai no - du lieu
     * hong va rat kho phat hien ve sau.
     */
    public KetQuaTao taoKhoanThu(KhoanThu kt) throws SQLException {
        kiemTraHopLe(kt);

        Connection c = null;
        try {
            c = DatabaseConnection.getConnection();
            c.setAutoCommit(false);

            if (khoanThuDAO.trungTenTrongKy(c, kt.getTenKhoanThu(), kt.getKyThu(), 0)) {
                throw new IllegalArgumentException(
                        "Kỳ " + kt.getKyThu() + " đã có khoản thu tên \""
                      + kt.getTenKhoanThu() + "\"");
            }

            int khoanThuId = khoanThuDAO.insert(c, kt);

            int soHo = 0;
            BigDecimal tongDuKien = BigDecimal.ZERO;

            // Chi khoan bat buoc moi sinh nghia vu nop. Khoan tu nguyen de ho tu
            // quyet muc dong, he thong khong biet truoc con so nen khong sinh dong
            // nao; tien chi xuat hien khi ho thuc su nop.
            if (kt.laBatBuoc()) {
                List<HoKhau> dsHo = hoCanPhatSinh(c, kt);
                soHo = phaiThuDAO.phatSinhHangLoat(c, khoanThuId, dsHo,
                        ho -> tinhSoTien(kt, ho));
                for (HoKhau ho : dsHo) {
                    tongDuKien = tongDuKien.add(tinhSoTien(kt, ho));
                }
            }

            c.commit();
            return new KetQuaTao(khoanThuId, soHo, tongDuKien);

        } catch (SQLException | RuntimeException ex) {
            if (c != null) {
                c.rollback();
            }
            throw ex;
        } finally {
            if (c != null) {
                c.setAutoCommit(true);
                c.close();
            }
        }
    }

    /**
     * Cong thuc tinh so tien mot ho phai nop cho mot khoan thu.
     *
     * Day la trai tim cua nghiep vu thu phi. Tach thanh ham tinh (static, khong
     * cham CSDL) de kiem thu duoc truc tiep va de doc khi bao ve.
     *
     * Lam tron ve don vi dong: tien Viet Nam khong dung phan le, va cot trong
     * CSDL chi giu 2 chu so thap phan nen phai chot lam tron o day thay vi de
     * MySQL tu cat.
     */
    public static BigDecimal tinhSoTien(KhoanThu kt, HoKhau ho) {
        BigDecimal donGia = kt.getDonGia() == null ? BigDecimal.ZERO : kt.getDonGia();

        BigDecimal ketQua = switch (kt.getCachTinh()) {
            case KhoanThu.THEO_DIEN_TICH -> {
                if (ho.getDienTich() == null) {
                    throw new IllegalStateException(
                            "Căn hộ " + ho.getSoCanHo() + " chưa khai diện tích");
                }
                yield ho.getDienTich().multiply(donGia);
            }
            case KhoanThu.THEO_SO_LUONG ->
                    donGia.multiply(BigDecimal.valueOf(ho.getSoLuongTinhPhi()));
            case KhoanThu.SO_TIEN_CO_DINH ->
                    donGia;
            default -> throw new IllegalStateException(
                    "Cách tính không hợp lệ: " + kt.getCachTinh());
        };

        return ketQua.setScale(0, RoundingMode.HALF_UP);
    }

    /**
     * Sua khoan thu.
     *
     * Chi cho sua khi khoan con dang thu va chua co ho nao nop. Da phat sinh giao
     * dich ma sua don gia thi so sach da thu se sai lech, va khong con doi chieu
     * duoc voi bien lai da phat cho cu dan.
     */
    public void capNhat(KhoanThu kt) throws SQLException {
        kiemTraHopLe(kt);

        DatabaseConnection.giaoDich(c -> {
            KhoanThu cu = khoaKhoanDangThu(c, kt.getId(), "sửa");
            int soPhieu = khoanThuDAO.demPhieuThu(c, kt.getId());
            if (soPhieu > 0) {
                throw new IllegalArgumentException(
                        "Khoản thu đã có " + soPhieu
                      + " phiếu thu, không thể sửa (tính cả phiếu đã huỷ). "
                      + "Nếu cần điều chỉnh, hãy tạo khoản thu bổ sung ở kỳ sau.");
            }
            if (khoanThuDAO.trungTenTrongKy(c, kt.getTenKhoanThu(), kt.getKyThu(), kt.getId())) {
                throw new IllegalArgumentException(
                        "Kỳ " + kt.getKyThu() + " đã có khoản thu tên \""
                      + kt.getTenKhoanThu() + "\"");
            }
            khoanThuDAO.update(c, kt);
            tinhLaiPhaiThu(c, cu, kt);
        });
    }

    /**
     * Khoa khoan thu va kiem tra no con dang thu, goi dau tien trong transaction.
     *
     * Khoa TRUOC roi moi dem phieu. Nguoi thu tien cung phai khoa dong nay (xem
     * ThuPhiService.khoaKhoanDangThu), nen da dem xong thi khong the co phieu
     * moi chen vao giua luc kiem tra va luc ghi (BUG-41).
     *
     * @param viec viec dinh lam, de ghep vao cau bao loi
     */
    private KhoanThu khoaKhoanDangThu(Connection c, int khoanThuId, String viec)
            throws SQLException {
        KhoanThu kt = khoanThuDAO.findByIdForUpdate(c, khoanThuId);
        if (kt == null) {
            throw new IllegalArgumentException("Không tìm thấy khoản thu");
        }
        if (KhoanThu.DA_DONG.equals(kt.getTrangThai())) {
            throw new IllegalArgumentException(
                    "Khoản thu này đã đóng, không thể " + viec + ". "
                  + "Nhờ Trưởng ban mở lại khoản thu trước.");
        }
        return kt;
    }

    /**
     * Tinh lai so phai nop cua tung ho sau khi sua khoan thu (BUG-03), nhung CHI
     * khi viec sua lam thay doi so tien (BUG-27).
     *
     * Truoc day sua gi cung xoa het roi phat sinh lai theo cac ho dang o hom nay:
     * chi sua ghi chu ma ho da chuyen di mat luon khoan no, con ho moi den bi ghi
     * no cho thang ho chua o.
     *
     *  - Khong doi gi lien quan den tien: giu nguyen.
     *  - Doi don gia, hoac doi ngay bat dau cua phi gui xe: chi tinh lai cho cac
     *    ho dang co trong khoan. Ho den sau dung boSungHo.
     *  - Doi loai, cach tinh hoac loai xe: nhom ho phai nop da khac han, nen xet
     *    them moi ho dang o.
     */
    private void tinhLaiPhaiThu(Connection c, KhoanThu cu, KhoanThu moi) throws SQLException {
        boolean theoXe = KhoanThu.THEO_SO_LUONG.equals(moi.getCachTinh());
        boolean doiNhomHo = !Objects.equals(cu.getLoai(), moi.getLoai())
                || !Objects.equals(cu.getCachTinh(), moi.getCachTinh())
                || (theoXe && !Objects.equals(cu.getDoiTuong(), moi.getDoiTuong()));
        boolean doiSoTien = cu.getDonGia().compareTo(moi.getDonGia()) != 0
                || (theoXe && !Objects.equals(cu.getNgayBatDau(), moi.getNgayBatDau()));
        if (!doiNhomHo && !doiSoTien) {
            return;
        }

        // Doc danh sach ho TRUOC khi xoa phai thu, xoa roi thi khong con biet ho
        // nao dang co trong khoan nay.
        Map<Integer, HoKhau> dsHo = new LinkedHashMap<>();
        if (moi.laBatBuoc()) {
            for (HoKhau ho : hoKhauDAO.findTrongKhoan(c, moi)) {
                dsHo.put(ho.getId(), ho);
            }
            if (doiNhomHo) {
                for (HoKhau ho : hoKhauDAO.findDangO(c, moi)) {
                    dsHo.putIfAbsent(ho.getId(), ho);
                }
            }
        }
        phaiThuDAO.xoaTheoKhoanThu(c, moi.getId());
        if (moi.laBatBuoc()) {
            phaiThuDAO.phatSinhHangLoat(c, moi.getId(),
                    locHoPhaiNop(moi, new ArrayList<>(dsHo.values())),
                    ho -> tinhSoTien(moi, ho));
        }
    }

    /** Dong khoan thu: khong nhan them tien nua, van giu nguyen so lieu. */
    public void dongKhoanThu(int khoanThuId) throws SQLException {
        khoanThuDAO.capNhatTrangThai(khoanThuId, KhoanThu.DA_DONG);
    }

    /**
     * Mo lai khoan thu da dong de tiep tuc thu. Chi Truong ban duoc lam: dong la
     * chot so, nguoi thu tien tu mo ra duoc thi viec chot khong con y nghia
     * (BUG-36).
     */
    public void moLaiKhoanThu(int khoanThuId) throws SQLException {
        if (!Session.laTruongBan()) {
            throw new IllegalStateException(
                    "Chỉ Trưởng ban mới được mở lại khoản thu đã đóng");
        }
        khoanThuDAO.capNhatTrangThai(khoanThuId, KhoanThu.DANG_THU);
    }

    // ----------------------- Bo sung ho den sau ------------------------

    /**
     * Cac ho dang o ma chua co trong khoan thu nay (BUG-28).
     *
     * Danh sach phai nop chi sinh mot lan luc tao khoan thu, ho chuyen den sau do
     * khong tu duoc them. Phan mem cung khong tu them, vi khong biet ho moi co
     * phai tra cho thang da qua hay khong: nguoi thu xem danh sach nay roi chon.
     *
     * Ho khong phai nop dong nao (vi du khong co xe) thi khong liet ke.
     *
     * Voi phi gui xe, liet ke ca ho da co trong khoan ma so xe da doi sau luc
     * tao, vi du dang ky them xe (BUG-44).
     */
    public List<HoChuaCo> layHoChuaCo(int khoanThuId) throws SQLException {
        KhoanThu kt = khoanThuDAO.findById(khoanThuId);
        if (kt == null || !kt.laBatBuoc() || KhoanThu.DA_DONG.equals(kt.getTrangThai())) {
            return List.of();
        }
        try (Connection c = DatabaseConnection.getConnection()) {
            return timHoChuaCo(c, kt);
        }
    }

    private List<HoChuaCo> timHoChuaCo(Connection c, KhoanThu kt) throws SQLException {
        List<HoChuaCo> ds = new ArrayList<>();
        for (HoKhau ho : hoKhauDAO.findChuaCoTrongKhoan(c, kt)) {
            BigDecimal soTien = tinhSoTien(kt, ho);
            if (soTien.signum() > 0) {
                ds.add(new HoChuaCo(ho, soTien,
                        !ho.getNgayLap().isAfter(kt.getHanNop()), null));
            }
        }
        // Dien tich sua sau thi co y khong tinh lai khoan cu (BUG-40), nen chi xet
        // khoan tinh theo so xe.
        if (KhoanThu.THEO_SO_LUONG.equals(kt.getCachTinh())) {
            Map<Integer, PhaiThu> daCo = phaiThuDAO.findTheoKhoan(c, kt.getId());
            for (HoKhau ho : hoKhauDAO.findTrongKhoan(c, kt)) {
                PhaiThu pt = daCo.get(ho.getId());
                BigDecimal soTien = tinhSoTien(kt, ho);
                if (pt != null && !ho.daChuyenDi()
                        && soTien.compareTo(pt.getSoTienPhaiNop()) != 0) {
                    ds.add(new HoChuaCo(ho, soTien,
                            soTien.compareTo(pt.getSoTienDaNop()) >= 0, pt));
                }
            }
        }
        return ds;
    }

    /**
     * Them cac ho da chon vao khoan thu, va tinh lai cac ho da chon ma so xe da
     * doi. Khong dong toi ho nao khac. Lam duoc ca khi khoan thu da co nguoi nop:
     * khoan thu dang bi khoa nen khong ai ghi phieu chen vao giua.
     */
    public KetQuaTao boSungHo(int khoanThuId, Collection<Integer> dsHoId)
            throws SQLException {
        if (dsHoId.isEmpty()) {
            throw new IllegalArgumentException("Chưa chọn hộ nào");
        }
        KetQuaTao[] ketQua = new KetQuaTao[1];
        DatabaseConnection.giaoDich(c -> {
            KhoanThu kt = khoaKhoanDangThu(c, khoanThuId, "bổ sung hộ");
            if (!kt.laBatBuoc()) {
                throw new IllegalArgumentException(
                        "Khoản đóng góp tự nguyện không có danh sách phải nộp, "
                      + "hộ nào đang ở cũng đóng góp được");
            }
            List<HoKhau> dsThem = new ArrayList<>();
            BigDecimal tong = BigDecimal.ZERO;
            int soTinhLai = 0;
            for (HoChuaCo x : timHoChuaCo(c, kt)) {
                if (!dsHoId.contains(x.ho().getId())) {
                    continue;
                }
                tong = tong.add(x.chenhLech());
                if (x.daCo() == null) {
                    dsThem.add(x.ho());
                    continue;
                }
                if (x.soTien().compareTo(x.daCo().getSoTienDaNop()) < 0) {
                    throw new IllegalArgumentException(
                            "Căn " + x.ho().getSoCanHo() + " đã nộp "
                          + CurrencyUtil.tien(x.daCo().getSoTienDaNop())
                          + ", nhiều hơn số phải nộp mới "
                          + CurrencyUtil.tien(x.soTien())
                          + ". Hãy huỷ phiếu thu và thu lại trước khi tính lại.");
                }
                phaiThuDAO.capNhatPhaiNop(c, x.daCo(), x.soTien());
                soTinhLai++;
            }
            if (dsThem.isEmpty() && soTinhLai == 0) {
                throw new IllegalArgumentException(
                        "Các hộ đã chọn đều đã có trong khoản thu này hoặc đã chuyển đi");
            }
            if (!dsThem.isEmpty()) {
                phaiThuDAO.phatSinhHangLoat(c, khoanThuId, dsThem, ho -> tinhSoTien(kt, ho));
            }
            ketQua[0] = new KetQuaTao(khoanThuId, dsThem.size() + soTinhLai, tong);
        });
        return ketQua[0];
    }

    /** Danh sach ho can sinh dong phai thu khi tao mot khoan bat buoc. */
    private List<HoKhau> hoCanPhatSinh(Connection c, KhoanThu kt) throws SQLException {
        return locHoPhaiNop(kt, hoKhauDAO.findDangO(c, kt));
    }

    /**
     * Bo qua ho co so tien bang 0 (vi du ho khong co xe voi phi gui xe theo so
     * luong). Truoc day cac ho nay van co dong 0 d o trang thai CHUA_NOP va
     * hien trong danh sach "ho chua nop" (BUG-05).
     */
    private List<HoKhau> locHoPhaiNop(KhoanThu kt, List<HoKhau> dsHo) {
        kiemTraDuLieuHo(kt, dsHo);
        List<HoKhau> canNop = new ArrayList<>();
        for (HoKhau ho : dsHo) {
            if (tinhSoTien(kt, ho).signum() > 0) {
                canNop.add(ho);
            }
        }
        if (canNop.isEmpty()) {
            throw new IllegalStateException(
                    "Không hộ nào phải nộp khoản này (ví dụ chưa hộ nào đăng ký loại xe đã chọn)");
        }
        return canNop;
    }

    public void xoa(int khoanThuId) throws SQLException {
        DatabaseConnection.giaoDich(c -> {
            khoaKhoanDangThu(c, khoanThuId, "xoá");
            int soPhieu = khoanThuDAO.demPhieuThu(c, khoanThuId);
            if (soPhieu > 0) {
                throw new IllegalArgumentException(
                        "Khoản thu đã có " + soPhieu
                      + " phiếu thu, không thể xoá (tính cả phiếu đã huỷ)");
            }
            khoanThuDAO.delete(c, khoanThuId);
        });
    }

    public List<KhoanThu> layDanhSach() throws SQLException {
        return khoanThuDAO.findAll();
    }

    public List<KhoanThu> layTheoKy(String kyThu) throws SQLException {
        return khoanThuDAO.findByKy(kyThu);
    }

    public List<String> layDanhSachKy() throws SQLException {
        return khoanThuDAO.layDanhSachKy();
    }

    /** So ho da phat sinh nghia vu cho khoan thu nay. */
    public int demHoPhatSinh(int khoanThuId) throws SQLException {
        return phaiThuDAO.demTheoKhoanThu(khoanThuId);
    }

    // ------------------------- Kiem tra hop le -------------------------

    /**
     * Kiem tra du lieu nhap. Tach rieng va dung static de viet duoc bo kiem thu
     * khong can co so du lieu.
     */
    public static void kiemTraHopLe(KhoanThu kt) {
        if (kt.getTenKhoanThu() == null || kt.getTenKhoanThu().isBlank()) {
            throw new IllegalArgumentException("Chưa nhập tên khoản thu");
        }
        if (kt.getKyThu() == null || kt.getKyThu().isBlank()) {
            throw new IllegalArgumentException(
                    "Chưa nhập kỳ thu, ví dụ 2026-09");
        }
        if (kt.getNgayBatDau() == null || kt.getHanNop() == null) {
            throw new IllegalArgumentException(
                    "Chưa nhập ngày bắt đầu hoặc hạn nộp");
        }
        if (kt.getHanNop().isBefore(kt.getNgayBatDau())) {
            throw new IllegalArgumentException(
                    "Hạn nộp không được trước ngày bắt đầu");
        }
        if (kt.getDonGia() == null || kt.getDonGia().signum() < 0) {
            throw new IllegalArgumentException("Đơn giá không được âm");
        }
        if (kt.laBatBuoc() && kt.getDonGia().signum() <= 0) {
            throw new IllegalArgumentException(
                    "Khoản bắt buộc phải có đơn giá lớn hơn 0");
        }
        if (KhoanThu.THEO_SO_LUONG.equals(kt.getCachTinh())
                && (kt.getDoiTuong() == null || kt.getDoiTuong().isBlank())) {
            throw new IllegalArgumentException(
                    "Cách tính theo số lượng phải chọn loại xe");
        }
    }

    /** Dung lai va bao ro neu co ho thieu du lieu de tinh phi. */
    private void kiemTraDuLieuHo(KhoanThu kt, List<HoKhau> dsHo) {
        if (dsHo.isEmpty()) {
            throw new IllegalStateException(
                    "Chưa có hộ gia đình nào đang ở, không phát sinh được");
        }
        if (!KhoanThu.THEO_DIEN_TICH.equals(kt.getCachTinh())) {
            return;
        }
        List<String> thieu = new ArrayList<>();
        for (HoKhau ho : dsHo) {
            if (ho.getDienTich() == null || ho.getDienTich().signum() <= 0) {
                thieu.add(ho.getSoCanHo());
            }
        }
        if (!thieu.isEmpty()) {
            throw new IllegalStateException(
                    "Các căn hộ sau chưa khai diện tích: "
                  + String.join(", ", thieu));
        }
    }

    /** Ky thu cua thang hien tai, dang 2026-09. Dung dien san vao form. */
    public static String kyThuHienTai() {
        LocalDate homNay = LocalDate.now();
        return String.format("%04d-%02d", homNay.getYear(), homNay.getMonthValue());
    }
}
