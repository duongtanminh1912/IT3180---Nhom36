package com.bluemoon.dao;

import com.bluemoon.config.DatabaseConnection;
import com.bluemoon.model.HoKhau;
import com.bluemoon.model.KhoanThu;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** Truy cap bang ho_khau. */
public class HoKhauDAO {

    /**
     * Cac cot va cac bang dung chung cho moi cau SELECT.
     *
     * Dem nhan khau bang cau con thay vi JOIN + GROUP BY: mot ho co the chua co
     * nhan khau nao, va cach nay giu nguyen so dong tra ve dung bang so ho.
     */
    private static final String COT = """
            SELECT hk.id, hk.ma_ho_khau, hk.can_ho_id, hk.chu_ho_id,
                   hk.ngay_lap, hk.trang_thai,
                   ch.so_can_ho, ch.tang, ch.dien_tich,
                   nk.ho_ten AS ten_chu_ho,
                   (SELECT COUNT(*) FROM nhan_khau n
                     WHERE n.ho_khau_id = hk.id
                       AND n.trang_thai IN ('THUONG_TRU','TAM_VANG')) AS so_nhan_khau
            """;

    private static final String TU = """
            FROM ho_khau hk
            JOIN can_ho ch ON ch.id = hk.can_ho_id
            LEFT JOIN nhan_khau nk ON nk.id = hk.chu_ho_id
            """;

    private static final String CHON = COT + TU;

    public List<HoKhau> findAll() throws SQLException {
        String sql = CHON + " ORDER BY ch.tang, ch.so_can_ho";
        try (Connection c = DatabaseConnection.getConnection()) {
            return truyVan(c, sql);
        }
    }

    public List<HoKhau> findDangO() throws SQLException {
        String sql = CHON + """
                 WHERE hk.trang_thai = 'DANG_O'
                 ORDER BY ch.tang, ch.so_can_ho
                """;
        try (Connection c = DatabaseConnection.getConnection()) {
            return truyVan(c, sql);
        }
    }

    /**
     * Cac ho can lam viec o tab Thu phi (BUG-42): moi ho dang o, va ho da chuyen
     * di neu
     *   - con no, de thu not; hoac
     *   - con phieu thu thuoc khoan dang mo. Phieu do van huy duoc, neu an ho di
     *     ngay khi no ve 0 thi thu nham khong con cho nao de sua.
     *
     * Ho da chuyen di xep cuoi danh sach.
     */
    public List<HoKhau> findDeThuPhi() throws SQLException {
        String sql = CHON + """
                 WHERE hk.trang_thai = 'DANG_O'
                    OR EXISTS (SELECT 1 FROM phai_thu p
                                WHERE p.ho_khau_id = hk.id
                                  AND p.trang_thai <> 'DA_NOP_DU')
                    OR EXISTS (SELECT 1 FROM phieu_thu t
                                 JOIN khoan_thu kt ON kt.id = t.khoan_thu_id
                                WHERE t.ho_khau_id = hk.id
                                  AND t.da_huy = 0
                                  AND kt.trang_thai = 'DANG_THU')
                 ORDER BY hk.trang_thai <> 'DANG_O', ch.tang, ch.so_can_ho, hk.id
                """;
        try (Connection c = DatabaseConnection.getConnection()) {
            return truyVan(c, sql);
        }
    }

    /**
     * Cac ho dang o, dung khi phat sinh mot khoan thu moi.
     *
     * Nhan Connection tu ben ngoai de tham gia cung transaction voi cac thao tac
     * khac. Neu DAO tu mo ket noi rieng, no se nam o transaction khac va lenh
     * rollback se khong con tac dung.
     */
    public List<HoKhau> findDangO(Connection c, KhoanThu kt) throws SQLException {
        return truyVanTinhPhi(c, kt, "hk.trang_thai = 'DANG_O'", false);
    }

    /** Cac ho DANG CO trong khoan thu nay, ke ca ho nay da chuyen di. */
    public List<HoKhau> findTrongKhoan(Connection c, KhoanThu kt) throws SQLException {
        return truyVanTinhPhi(c, kt, """
                EXISTS (SELECT 1 FROM phai_thu p
                         WHERE p.ho_khau_id = hk.id AND p.khoan_thu_id = ?)
                """, true);
    }

    /** Cac ho dang o nhung CHUA co trong khoan thu nay (BUG-28). */
    public List<HoKhau> findChuaCoTrongKhoan(Connection c, KhoanThu kt) throws SQLException {
        return truyVanTinhPhi(c, kt, """
                hk.trang_thai = 'DANG_O'
                AND NOT EXISTS (SELECT 1 FROM phai_thu p
                                 WHERE p.ho_khau_id = hk.id AND p.khoan_thu_id = ?)
                """, true);
    }

    /**
     * Cac ho kem so xe phai tinh phi trong mot khoan thu.
     *
     * Xe bi tinh phi khi co gui trong thoi gian cua khoan thu: dang ky khong
     * muon hon han nop va tinh den ngay bat dau van chua ngung. Khong xet "hom
     * nay con gui khong": xe hen ngung thang sau thi thang nay van phai tra
     * (BUG-29), con xe moi dang ky thi khong phai tra cho khoan cua thang truoc.
     *
     * @param dieuKien menh de WHERE
     * @param theoId   true khi dieuKien co mot dau ? danh cho id khoan thu
     */
    private List<HoKhau> truyVanTinhPhi(Connection c, KhoanThu kt, String dieuKien,
                                        boolean theoId) throws SQLException {
        // Cot dem xe chi can khi khoan thu tinh theo so luong phuong tien.
        // Cac truong hop khac tra ve 0 de cau lenh khong phai dem them bang.
        boolean demXe = KhoanThu.THEO_SO_LUONG.equals(kt.getCachTinh());
        String cotDemXe = !demXe
                ? "0"
                : """
                  (SELECT COUNT(*) FROM phuong_tien pt
                    WHERE pt.ho_khau_id = hk.id
                      AND pt.loai_xe = ?
                      AND pt.ngay_dang_ky <= ?
                      AND (pt.ngay_ngung IS NULL OR pt.ngay_ngung > ?))
                  """;
        String sql = COT + ", " + cotDemXe + " AS so_luong_tinh_phi " + TU
                   + " WHERE " + dieuKien
                   + " ORDER BY ch.tang, ch.so_can_ho";

        List<HoKhau> ds = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            int viTri = 1;
            if (demXe) {
                ps.setString(viTri++, kt.getDoiTuong());
                DaoUtil.setNgay(ps, viTri++, kt.getHanNop());
                DaoUtil.setNgay(ps, viTri++, kt.getNgayBatDau());
            }
            if (theoId) {
                ps.setInt(viTri, kt.getId());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    HoKhau h = map(rs);
                    h.setSoLuongTinhPhi(rs.getInt("so_luong_tinh_phi"));
                    ds.add(h);
                }
            }
        }
        return ds;
    }

    public HoKhau findById(int id) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(CHON + " WHERE hk.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /** Tim theo so can ho, ma ho khau hoac ten chu ho. */
    public List<HoKhau> timKiem(String tuKhoa) throws SQLException {
        String sql = CHON + """
                 WHERE ch.so_can_ho LIKE ?
                    OR hk.ma_ho_khau LIKE ?
                    OR nk.ho_ten LIKE ?
                 ORDER BY ch.tang, ch.so_can_ho
                """;
        String mau = "%" + tuKhoa + "%";
        List<HoKhau> ds = new ArrayList<>();
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, mau);
            ps.setString(2, mau);
            ps.setString(3, mau);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ds.add(map(rs));
                }
            }
        }
        return ds;
    }

    public int insert(HoKhau h) throws SQLException {
        String sql = """
                INSERT INTO ho_khau (ma_ho_khau, can_ho_id, chu_ho_id,
                                     ngay_lap, trang_thai)
                VALUES (?, ?, ?, ?, ?)
                """;
        try (Connection c = DatabaseConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                if (HoKhau.DANG_O.equals(h.getTrangThai())) {
                    CanHoDAO.khoaVaKiemTraTrong(c, h.getCanHoId(), 0);
                }
                try (PreparedStatement ps =
                             c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, h.getMaHoKhau());
                    ps.setInt(2, h.getCanHoId());
                    DaoUtil.setInt(ps, 3, h.getChuHoId());
                    DaoUtil.setNgay(ps, 4, h.getNgayLap());
                    ps.setString(5, h.getTrangThai());
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        if (rs.next()) {
                            h.setId(rs.getInt(1));
                        }
                    }
                }
                CanHoDAO.tinhLaiTrangThai(c, h.getCanHoId());
                c.commit();
                return h.getId();
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    /**
     * Sua ho trong transaction cua nguoi goi. Doi can ho hoac chuyen di thi
     * trang thai can ho cu va moi cung doi theo (BUG-06 mo rong).
     *
     * @return trang thai va chu ho TRUOC khi sua, de tang nghiep vu biet ho nay
     *         co vua chuyen di (BUG-32) hay vua doi chu (BUG-48) khong
     */
    public TruocKhiSua update(Connection c, HoKhau h) throws SQLException {
        int canHoCu;
        TruocKhiSua cu;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT can_ho_id, trang_thai, chu_ho_id FROM ho_khau WHERE id = ? FOR UPDATE")) {
            ps.setInt(1, h.getId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException("Không tìm thấy hộ khẩu");
                }
                canHoCu = rs.getInt("can_ho_id");
                cu = new TruocKhiSua(rs.getString("trang_thai"),
                                     DaoUtil.getInteger(rs, "chu_ho_id"));
            }
        }
        if (HoKhau.DANG_O.equals(h.getTrangThai())) {
            CanHoDAO.khoaVaKiemTraTrong(c, h.getCanHoId(), h.getId());
        }
        String sql = """
                UPDATE ho_khau
                SET ma_ho_khau = ?, can_ho_id = ?, chu_ho_id = ?,
                    ngay_lap = ?, trang_thai = ?
                WHERE id = ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, h.getMaHoKhau());
            ps.setInt(2, h.getCanHoId());
            DaoUtil.setInt(ps, 3, h.getChuHoId());
            DaoUtil.setNgay(ps, 4, h.getNgayLap());
            ps.setString(5, h.getTrangThai());
            ps.setInt(6, h.getId());
            ps.executeUpdate();
        }
        if (canHoCu != h.getCanHoId()) {
            CanHoDAO.tinhLaiTrangThai(c, canHoCu);
        }
        CanHoDAO.tinhLaiTrangThai(c, h.getCanHoId());
        return cu;
    }

    /** Nhung thu cua ho truoc mot lan sua ma tang nghiep vu can so sanh. */
    public record TruocKhiSua(String trangThai, Integer chuHoId) {
    }

    /**
     * Xoa ho va tra can ho ve trang thai TRONG, trong mot transaction. Truoc
     * day can ho van la DANG_O nen khong chon lai duoc khi them ho moi (BUG-06).
     */
    public void delete(int id) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection()) {
            c.setAutoCommit(false);
            try {
                Integer canHoId = null;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT can_ho_id FROM ho_khau WHERE id = ? FOR UPDATE")) {
                    ps.setInt(1, id);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            canHoId = rs.getInt(1);
                        }
                    }
                }
                try (PreparedStatement ps =
                             c.prepareStatement("DELETE FROM ho_khau WHERE id = ?")) {
                    ps.setInt(1, id);
                    ps.executeUpdate();
                }
                if (canHoId != null) {
                    CanHoDAO.tinhLaiTrangThai(c, canHoId);
                }
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    /**
     * Ho DANG O ma nguoi nay lam chu, null neu khong co. Ho da chuyen di van giu
     * ten chu cu de doi chieu cong no, nhung khong giu chan nguoi do (BUG-47).
     */
    public HoKhau findByChuHo(int nhanKhauId) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(CHON
                     + " WHERE hk.chu_ho_id = ? AND hk.trang_thai = 'DANG_O'")) {
            ps.setInt(1, nhanKhauId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /**
     * Ho co dang o khong, khoa chung dong do den het transaction. Dung khi them
     * nguoi vao ho: trong luc giu khoa, khong ai doi duoc ho sang Da chuyen di
     * (BUG-32).
     */
    public boolean khoaNeuDangO(Connection c, int hoKhauId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT trang_thai FROM ho_khau WHERE id = ? LOCK IN SHARE MODE")) {
            ps.setInt(1, hoKhauId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && HoKhau.DANG_O.equals(rs.getString(1));
            }
        }
    }

    /**
     * Nguoi nay da la chu ho cua mot ho dang o khac (khac boQuaHoId) chua.
     * Mot nguoi chi duoc lam chu mot ho dang o (BUG-10, BUG-47).
     */
    public boolean laChuHoNoiKhac(int nhanKhauId, int boQuaHoId) throws SQLException {
        String sql = "SELECT 1 FROM ho_khau WHERE chu_ho_id = ? AND id <> ? "
                   + "AND trang_thai = 'DANG_O'";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, nhanKhauId);
            ps.setInt(2, boQuaHoId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Ho da co phieu thu hoac nghia vu phai thu nao chua.
     *
     * Phai dem ca phai_thu: khoa ngoai phai_thu.ho_khau_id khong co ON DELETE,
     * nen ho da duoc phat sinh khoan thu (du chua nop dong nao) ma xoa thi
     * MySQL bao loi rang buoc thay vi thong bao de hieu.
     */
    public boolean coGiaoDich(int hoKhauId) throws SQLException {
        String sql = """
                SELECT (SELECT COUNT(*) FROM phieu_thu WHERE ho_khau_id = ?)
                     + (SELECT COUNT(*) FROM phai_thu  WHERE ho_khau_id = ?)
                """;
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, hoKhauId);
            ps.setInt(2, hoKhauId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    /** Nhung thu gan voi mot ho ngoai cong no: hoa don, xe, khach tam tru. */
    public record DuLieuKem(int hoaDon, int xe, int tamTru) {
        public boolean rong() {
            return hoaDon + xe + tamTru == 0;
        }
    }

    /** Dem du lieu gan voi mot ho, de khong xoa ho lam mat theo (BUG-23). */
    public DuLieuKem demDuLieuKem(int hoKhauId) throws SQLException {
        String sql = """
                SELECT (SELECT COUNT(*) FROM hoa_don_dich_vu WHERE ho_khau_id = ?),
                       (SELECT COUNT(*) FROM phuong_tien     WHERE ho_khau_id = ?),
                       (SELECT COUNT(*) FROM tam_tru         WHERE ho_khau_id = ?)
                """;
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 1; i <= 3; i++) {
                ps.setInt(i, hoKhauId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new DuLieuKem(rs.getInt(1), rs.getInt(2), rs.getInt(3));
            }
        }
    }

    public boolean trungMaHoKhau(String ma, int boQuaId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM ho_khau WHERE ma_ho_khau = ? AND id <> ?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, ma);
            ps.setInt(2, boQuaId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    private List<HoKhau> truyVan(Connection c, String sql) throws SQLException {
        List<HoKhau> ds = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ds.add(map(rs));
            }
        }
        return ds;
    }

    private HoKhau map(ResultSet rs) throws SQLException {
        HoKhau h = new HoKhau();
        h.setId(rs.getInt("id"));
        h.setMaHoKhau(rs.getString("ma_ho_khau"));
        h.setCanHoId(rs.getInt("can_ho_id"));
        h.setChuHoId(DaoUtil.getInteger(rs, "chu_ho_id"));
        h.setNgayLap(DaoUtil.toLocalDate(rs.getDate("ngay_lap")));
        h.setTrangThai(rs.getString("trang_thai"));
        h.setSoCanHo(rs.getString("so_can_ho"));
        h.setTang(rs.getInt("tang"));
        h.setDienTich(rs.getBigDecimal("dien_tich"));
        h.setTenChuHo(rs.getString("ten_chu_ho"));
        h.setSoNhanKhau(rs.getInt("so_nhan_khau"));
        return h;
    }
}
