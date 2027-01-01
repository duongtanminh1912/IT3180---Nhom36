package com.bluemoon.dao;

import com.bluemoon.config.DatabaseConnection;
import com.bluemoon.model.CanHo;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** Truy cap bang can_ho. */
public class CanHoDAO {

    private static final String CHON = """
            SELECT id, so_can_ho, tang, dien_tich, loai, trang_thai
            FROM can_ho
            """;

    public List<CanHo> findAll() throws SQLException {
        return truyVan(CHON + " ORDER BY tang, so_can_ho");
    }

    /** Can ho chua co ho nao o, dung khi them ho khau moi. */
    public List<CanHo> findTrong() throws SQLException {
        return truyVan(CHON + " WHERE trang_thai = 'TRONG' ORDER BY tang, so_can_ho");
    }

    public CanHo findById(int id) throws SQLException {
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(CHON + " WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    public int insert(CanHo ch) throws SQLException {
        String sql = """
                INSERT INTO can_ho (so_can_ho, tang, dien_tich, loai, trang_thai)
                VALUES (?, ?, ?, ?, ?)
                """;
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps =
                     c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, ch.getSoCanHo());
            ps.setInt(2, ch.getTang());
            ps.setBigDecimal(3, ch.getDienTich());
            ps.setString(4, ch.getLoai());
            ps.setString(5, ch.getTrangThai());
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    ch.setId(rs.getInt(1));
                }
            }
            return ch.getId();
        }
    }

    /**
     * Sua thong tin can ho. Khong ghi trang_thai: cot do do ho khau quyet dinh,
     * xem tinhLaiTrangThai. Ghi lai gia tri cu tu form se de len thay doi cua
     * nguoi vua xep ho vao can nay.
     */
    public void update(CanHo ch) throws SQLException {
        String sql = """
                UPDATE can_ho
                SET so_can_ho = ?, tang = ?, dien_tich = ?, loai = ?
                WHERE id = ?
                """;
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, ch.getSoCanHo());
            ps.setInt(2, ch.getTang());
            ps.setBigDecimal(3, ch.getDienTich());
            ps.setString(4, ch.getLoai());
            ps.setInt(5, ch.getId());
            ps.executeUpdate();
        }
    }

    /**
     * Tinh lai trang thai can ho theo ho THUC SU dang o do. Goi sau khi da ghi
     * ho_khau, trong cung transaction. Dat cung "TRONG" nhu truoc day se sai khi
     * can con ho khac dang o (BUG-19).
     */
    static void tinhLaiTrangThai(Connection c, int canHoId) throws SQLException {
        String sql = """
                UPDATE can_ho
                SET trang_thai = IF(EXISTS(SELECT 1 FROM ho_khau
                                            WHERE can_ho_id = ?
                                              AND trang_thai = 'DANG_O'),
                                    'DANG_O', 'TRONG')
                WHERE id = ?
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, canHoId);
            ps.setInt(2, canHoId);
            ps.executeUpdate();
        }
    }

    /**
     * Khoa dong can ho roi kiem tra chua co ho nao khac dang o (BUG-19).
     *
     * Khoa truoc, kiem tra sau: hai nguoi cung xep ho vao mot can thi nguoi thu
     * hai phai doi va thay ho vua duoc them.
     *
     * @param boQuaHoId ho dang sua, 0 khi them moi
     */
    static void khoaVaKiemTraTrong(Connection c, int canHoId, int boQuaHoId)
            throws SQLException {
        String soCanHo;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT so_can_ho FROM can_ho WHERE id = ? FOR UPDATE")) {
            ps.setInt(1, canHoId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException("Căn hộ không tồn tại");
                }
                soCanHo = rs.getString(1);
            }
        }
        try (PreparedStatement ps = c.prepareStatement("""
                SELECT ma_ho_khau FROM ho_khau
                WHERE can_ho_id = ? AND trang_thai = 'DANG_O' AND id <> ?
                """)) {
            ps.setInt(1, canHoId);
            ps.setInt(2, boQuaHoId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    throw new IllegalArgumentException(
                            "Căn hộ " + soCanHo + " đang có hộ " + rs.getString(1)
                          + " ở, hãy chọn căn hộ trống");
                }
            }
        }
    }

    private List<CanHo> truyVan(String sql) throws SQLException {
        List<CanHo> ds = new ArrayList<>();
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ds.add(map(rs));
            }
        }
        return ds;
    }

    private CanHo map(ResultSet rs) throws SQLException {
        CanHo ch = new CanHo();
        ch.setId(rs.getInt("id"));
        ch.setSoCanHo(rs.getString("so_can_ho"));
        ch.setTang(rs.getInt("tang"));
        ch.setDienTich(rs.getBigDecimal("dien_tich"));
        ch.setLoai(rs.getString("loai"));
        ch.setTrangThai(rs.getString("trang_thai"));
        return ch;
    }

    /** So can ho da ton tai chua. boQuaId = id can dang sua, 0 khi them moi. */
    public boolean trungSoCanHo(String soCanHo, int boQuaId) throws SQLException {
        String sql = "SELECT 1 FROM can_ho WHERE so_can_ho = ? AND id <> ?";
        try (Connection c = DatabaseConnection.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, soCanHo);
            ps.setInt(2, boQuaId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }
}
