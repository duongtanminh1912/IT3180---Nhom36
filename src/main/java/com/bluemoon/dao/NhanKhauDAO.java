package com.bluemoon.dao;

import com.bluemoon.config.DatabaseConnection;
import com.bluemoon.model.NhanKhau;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Truy cap bang nhan_khau. */
public class NhanKhauDAO {

    private static final String CHON = """
            SELECT nk.id, nk.ho_ten, nk.ngay_sinh, nk.gioi_tinh, nk.cccd,
                   nk.so_dien_thoai, nk.ho_khau_id, nk.quan_he_chu_ho,
                   nk.ngay_them, nk.trang_thai,
                   hk.ma_ho_khau, ch.so_can_ho
            FROM nhan_khau nk
            LEFT JOIN ho_khau hk ON hk.id = nk.ho_khau_id
            LEFT JOIN can_ho ch  ON ch.id = hk.can_ho_id
            """;

    public List<NhanKhau> findAll() throws SQLException {
        return truyVan(CHON + " ORDER BY ch.so_can_ho, nk.ho_ten");
    }

    public List<NhanKhau> findByHoKhau(int hoKhauId) throws SQLException {
        String sql = CHON + " WHERE nk.ho_khau_id = ? ORDER BY nk.ngay_sinh";
        List<NhanKhau> ds = new ArrayList<>();
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, hoKhauId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ds.add(map(rs));
                }
            }
        }
        return ds;
    }

    public NhanKhau findById(int id) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(CHON + " WHERE nk.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /**
     * Doc mot nguoi va khoa dong do den het transaction. Cho nao kiem tra trang
     * thai roi moi ghi thi phai doc qua day, neu khong hai nguoi cung bam mot luc
     * deu qua duoc buoc kiem tra.
     *
     * Chi doc tu nhan_khau, khong JOIN, de khong khoa lay dong ho_khau. Vi vay
     * ket qua khong co ma ho khau va so can ho.
     */
    public NhanKhau findByIdForUpdate(Connection c, int id) throws SQLException {
        String sql = """
                SELECT id, ho_ten, ngay_sinh, gioi_tinh, cccd, so_dien_thoai,
                       ho_khau_id, quan_he_chu_ho, ngay_them, trang_thai
                FROM nhan_khau
                WHERE id = ? FOR UPDATE
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapNguoi(rs) : null;
            }
        }
    }

    /** Tim theo ho ten, CCCD hoac so can ho. */
    public List<NhanKhau> timKiem(String tuKhoa) throws SQLException {
        String sql = CHON + """
                 WHERE nk.ho_ten LIKE ?
                    OR nk.cccd LIKE ?
                    OR ch.so_can_ho LIKE ?
                 ORDER BY ch.so_can_ho, nk.ho_ten
                """;
        String mau = "%" + tuKhoa + "%";
        List<NhanKhau> ds = new ArrayList<>();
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

    /** Them trong transaction cua nguoi goi. */
    public int insert(Connection c, NhanKhau nk) throws SQLException {
        String sql = """
                INSERT INTO nhan_khau
                    (ho_ten, ngay_sinh, gioi_tinh, cccd, so_dien_thoai,
                     ho_khau_id, quan_he_chu_ho, ngay_them, trang_thai)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps =
                     c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ganThamSo(ps, nk);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    nk.setId(rs.getInt(1));
                }
            }
            return nk.getId();
        }
    }

    /** Sua trong transaction cua nguoi goi. */
    public void update(Connection c, NhanKhau nk) throws SQLException {
        String sql = """
                UPDATE nhan_khau
                SET ho_ten = ?, ngay_sinh = ?, gioi_tinh = ?, cccd = ?,
                    so_dien_thoai = ?, ho_khau_id = ?, quan_he_chu_ho = ?,
                    ngay_them = ?, trang_thai = ?
                WHERE id = ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ganThamSo(ps, nk);
            ps.setInt(10, nk.getId());
            ps.executeUpdate();
        }
    }

    public void delete(int id) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps =
                     c.prepareStatement("DELETE FROM nhan_khau WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    /** Doi trang thai trong transaction cua nguoi goi. */
    public void capNhatTrangThai(Connection c, int id, String trangThai)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE nhan_khau SET trang_thai = ? WHERE id = ?")) {
            ps.setString(1, trangThai);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    /**
     * Doi trang thai chi khi nguoi do dang o trang thai tuTrangThai. Mot lenh
     * UPDATE duy nhat nen khong can doc truoc roi ghi sau.
     */
    public void capNhatTrangThaiNeu(Connection c, int id, String tuTrangThai,
                                    String sangTrangThai) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE nhan_khau SET trang_thai = ? WHERE id = ? AND trang_thai = ?")) {
            ps.setString(1, sangTrangThai);
            ps.setInt(2, id);
            ps.setString(3, tuTrangThai);
            ps.executeUpdate();
        }
    }

    /**
     * Id nhung nguoi con thuoc ho (thuong tru hoac tam vang), khoa lai de doi
     * trang thai cung luc voi ho (BUG-32).
     */
    public List<Integer> findIdConO(Connection c, int hoKhauId) throws SQLException {
        String sql = """
                SELECT id FROM nhan_khau
                WHERE ho_khau_id = ? AND trang_thai IN ('THUONG_TRU','TAM_VANG')
                ORDER BY id
                FOR UPDATE
                """;
        List<Integer> ds = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, hoKhauId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ds.add(rs.getInt(1));
                }
            }
        }
        return ds;
    }

    /**
     * Dong bo trang thai voi cac dot tam vang, goi truoc khi hien danh sach:
     *   - dang Tam vang ma hom nay khong nam trong dot nao thi ve Thuong tru
     *     (BUG-31). Nguoi khong co dot nao thi giu nguyen;
     *   - dang Thuong tru ma dot dang ky truoc da bat dau thi thanh Tam vang
     *     (BUG-46).
     *
     * Doc truoc, chi UPDATE khi that su co nguoi can doi: UPDATE luon khoa cac
     * dong no quet qua, khong nen chay moi lan mo man hinh.
     */
    public void dongBoTamVang(LocalDate homNay) throws SQLException {
        String dangVang = """
                EXISTS (SELECT 1 FROM tam_vang tv
                         WHERE tv.nhan_khau_id = nk.id
                           AND tv.tu_ngay <= ? AND tv.den_ngay >= ?)
                """;
        try (Connection c = DatabaseConnection.getConnection()) {
            doiTrangThaiTheoNgay(c, "THUONG_TRU", " WHERE nk.trang_thai = 'TAM_VANG'"
                    + " AND EXISTS (SELECT 1 FROM tam_vang x WHERE x.nhan_khau_id = nk.id)"
                    + " AND NOT " + dangVang, homNay);
            doiTrangThaiTheoNgay(c, "TAM_VANG",
                    " WHERE nk.trang_thai = 'THUONG_TRU' AND " + dangVang, homNay);
        }
    }

    private void doiTrangThaiTheoNgay(Connection c, String sang, String dieuKien,
                                      LocalDate homNay) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT 1 FROM nhan_khau nk" + dieuKien + " LIMIT 1")) {
            DaoUtil.setNgay(ps, 1, homNay);
            DaoUtil.setNgay(ps, 2, homNay);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return;
                }
            }
        }
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE nhan_khau nk SET nk.trang_thai = '" + sang + "'" + dieuKien)) {
            DaoUtil.setNgay(ps, 1, homNay);
            DaoUtil.setNgay(ps, 2, homNay);
            ps.executeUpdate();
        }
    }

    /** Lich su cua mot nguoi: so bien dong va so dot tam vang. */
    public record LichSu(int bienDong, int tamVang) {
        public boolean rong() {
            return bienDong + tamVang == 0;
        }
    }

    /** Dem lich su cua mot nguoi, de khong xoa nguoi lam mat theo (BUG-24). */
    public LichSu demLichSu(int nhanKhauId) throws SQLException {
        String sql = """
                SELECT (SELECT COUNT(*) FROM bien_dong_nhan_khau WHERE nhan_khau_id = ?),
                       (SELECT COUNT(*) FROM tam_vang            WHERE nhan_khau_id = ?)
                """;
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, nhanKhauId);
            ps.setInt(2, nhanKhauId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new LichSu(rs.getInt(1), rs.getInt(2));
            }
        }
    }

    /**
     * Chuyen nguoi sang ho khac (tach ho, chuyen den). Quan he voi chu ho cu
     * khong con dung o ho moi nen de trong (BUG-48).
     */
    public void capNhatHoKhau(Connection c, int id, int hoKhauId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE nhan_khau SET quan_he_chu_ho = IF(ho_khau_id <=> ?, quan_he_chu_ho, NULL), "
              + "ho_khau_id = ? WHERE id = ?")) {
            ps.setInt(1, hoKhauId);
            ps.setInt(2, hoKhauId);
            ps.setInt(3, id);
            ps.executeUpdate();
        }
    }

    /**
     * Ho doi chu (BUG-48): nguoi moi mang quan he "Chu ho", nguoi cu khong con
     * mang chu do nua. Quan he that cua nguoi cu thi phan mem khong biet, de
     * trong cho nguoi dung ghi.
     */
    public void doiChuHo(Connection c, Integer chuCuId, Integer chuMoiId) throws SQLException {
        if (chuCuId != null) {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE nhan_khau SET quan_he_chu_ho = NULL "
                  + "WHERE id = ? AND quan_he_chu_ho = ?")) {
                ps.setInt(1, chuCuId);
                ps.setString(2, NhanKhau.QUAN_HE_CHU_HO);
                ps.executeUpdate();
            }
        }
        if (chuMoiId != null) {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE nhan_khau SET quan_he_chu_ho = ? WHERE id = ?")) {
                ps.setString(1, NhanKhau.QUAN_HE_CHU_HO);
                ps.setInt(2, chuMoiId);
                ps.executeUpdate();
            }
        }
    }

    /** Doi trang thai, dung khi ghi nhan bien dong chuyen di hoac tu. */
    public void capNhatTrangThai(int id, String trangThai) throws SQLException {
        String sql = "UPDATE nhan_khau SET trang_thai = ? WHERE id = ?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, trangThai);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    /** Nguoi nay co la chu ho o dau khong, ke ca ho da chuyen di. Dung khi xoa. */
    public boolean dangLaChuHo(int nhanKhauId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM ho_khau WHERE chu_ho_id = ?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, nhanKhauId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    public boolean trungCccd(String cccd, int boQuaId) throws SQLException {
        if (cccd == null || cccd.isBlank()) {
            return false;
        }
        String sql = "SELECT COUNT(*) FROM nhan_khau WHERE cccd = ? AND id <> ?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, cccd);
            ps.setInt(2, boQuaId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    private void ganThamSo(PreparedStatement ps, NhanKhau nk) throws SQLException {
        ps.setString(1, nk.getHoTen());
        DaoUtil.setNgay(ps, 2, nk.getNgaySinh());
        ps.setString(3, nk.getGioiTinh());
        ps.setString(4, (nk.getCccd() == null || nk.getCccd().isBlank())
                        ? null : nk.getCccd());
        ps.setString(5, nk.getSoDienThoai());
        DaoUtil.setInt(ps, 6, nk.getHoKhauId());
        ps.setString(7, nk.getQuanHeChuHo());
        DaoUtil.setNgay(ps, 8, nk.getNgayThem());
        ps.setString(9, nk.getTrangThai());
    }

    private List<NhanKhau> truyVan(String sql) throws SQLException {
        List<NhanKhau> ds = new ArrayList<>();
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ds.add(map(rs));
            }
        }
        return ds;
    }

    /** Cac cot cua rieng bang nhan_khau. */
    private NhanKhau mapNguoi(ResultSet rs) throws SQLException {
        NhanKhau nk = new NhanKhau();
        nk.setId(rs.getInt("id"));
        nk.setHoTen(rs.getString("ho_ten"));
        nk.setNgaySinh(DaoUtil.toLocalDate(rs.getDate("ngay_sinh")));
        nk.setGioiTinh(rs.getString("gioi_tinh"));
        nk.setCccd(rs.getString("cccd"));
        nk.setSoDienThoai(rs.getString("so_dien_thoai"));
        nk.setHoKhauId(DaoUtil.getInteger(rs, "ho_khau_id"));
        nk.setQuanHeChuHo(rs.getString("quan_he_chu_ho"));
        nk.setNgayThem(DaoUtil.toLocalDate(rs.getDate("ngay_them")));
        nk.setTrangThai(rs.getString("trang_thai"));
        return nk;
    }

    private NhanKhau map(ResultSet rs) throws SQLException {
        NhanKhau nk = mapNguoi(rs);
        nk.setMaHoKhau(rs.getString("ma_ho_khau"));
        nk.setSoCanHo(rs.getString("so_can_ho"));
        return nk;
    }
}
