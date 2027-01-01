package com.bluemoon.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Cung cap ket noi toi MySQL.
 *
 * Cau hinh doc theo thu tu uu tien:
 *   1. File db.properties dat canh file .jar  (de doi khi chay tren may khac)
 *   2. File db.properties nam trong classpath (src/main/resources)
 *
 * Nho vay khi nop bai ban khong phai sua code, chi sua file cau hinh.
 */
public final class DatabaseConnection {

    private static final String TEN_FILE = "db.properties";

    private static String url;
    private static String user;
    private static String password;

    static {
        napCauHinh();
    }

    private DatabaseConnection() {
    }

    private static void napCauHinh() {
        Properties p = new Properties();
        boolean daNap = false;

        // 1. File canh file .jar
        Path ngoai = Path.of(TEN_FILE);
        if (Files.exists(ngoai)) {
            try (InputStream in = Files.newInputStream(ngoai)) {
                p.load(in);
                daNap = true;
            } catch (IOException ignored) {
                // Roi xuong buoc 2
            }
        }

        // 2. File trong classpath
        if (!daNap) {
            try (InputStream in = DatabaseConnection.class
                    .getClassLoader().getResourceAsStream(TEN_FILE)) {
                if (in != null) {
                    p.load(in);
                    daNap = true;
                }
            } catch (IOException ignored) {
                // Dung gia tri mac dinh ben duoi
            }
        }

        url = p.getProperty("db.url",
                "jdbc:mysql://localhost:3306/bluemoon"
              + "?useUnicode=true"
              + "&characterEncoding=UTF-8"
              + "&serverTimezone=Asia/Ho_Chi_Minh");
        user     = p.getProperty("db.user", "root");
        password = p.getProperty("db.password", "");
    }

    /**
     * Moi lan goi tra ve mot ket noi moi. Nguoi goi phai dong lai, tot nhat
     * bang try-with-resources.
     */
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    /** Thu ket noi mot lan, dung o man hinh dang nhap de bao loi som va ro. */
    public static void kiemTraKetNoi() throws SQLException {
        try (Connection c = getConnection()) {
            if (!c.isValid(3)) {
                throw new SQLException("Ket noi khong hop le");
            }
        }
    }

    public static String getUrl() {
        return url;
    }

    /**
     * Rollback ma khong lam mat loi goc.
     *
     * Khi mat ket noi giua chung, chinh rollback() cung nem SQLException. Neu de
     * no bay ra thi nguoi dung chi thay "connection closed" thay vi nguyen nhan
     * that (BUG-20), nen loi phu duoc dinh kem vao loi goc.
     */
    public static void rollbackGiuLoi(Connection c, Throwable loiGoc) {
        if (c == null) {
            return;
        }
        try {
            c.rollback();
        } catch (SQLException ex) {
            loiGoc.addSuppressed(ex);
        }
    }

    /**
     * Dong ket noi trong khoi finally, bo qua loi don dep.
     *
     * Den day transaction da commit hoac rollback xong; loi luc dong khong duoc
     * che ket qua that.
     */
    public static void dongEm(Connection c) {
        if (c == null) {
            return;
        }
        try (c) {
            c.setAutoCommit(true);
        } catch (SQLException ignored) {
            // Ket noi da hong, may chu tu huy phien va tra moi khoa
        }
    }

    /** Mot viec chay trong transaction, nhan ket noi dung chung. */
    @FunctionalInterface
    public interface ViecGiaoDich {
        void chay(Connection c) throws SQLException;
    }

    /** Ma loi cua MySQL khi hai transaction cho khoa cua nhau (deadlock). */
    private static final int MA_LOI_DEADLOCK = 1213;
    private static final int SO_LAN_CHAY_TOI_DA = 3;

    /**
     * Chay mot nhom lenh trong MOT transaction: tat ca thanh cong thi commit,
     * co loi o bat ky buoc nao thi rollback toan bo va bao dung loi goc.
     *
     * Hai nguoi lam hai viec cham vao cung nhung dong, vi du mot nguoi chuyen ca
     * ho di con nguoi kia tach ho cho mot nguoi trong ho do, co the cho khoa cua
     * nhau. MySQL khi do huy tron mot ben. Ben bi huy chua ghi gi nen chay lai tu
     * dau, ke ca cac buoc kiem tra trong viec, thay vi bao loi ky thuat.
     */
    public static void giaoDich(ViecGiaoDich viec) throws SQLException {
        for (int lan = 1; ; lan++) {
            try {
                chayMotLan(viec);
                return;
            } catch (SQLException ex) {
                if (ex.getErrorCode() != MA_LOI_DEADLOCK || lan == SO_LAN_CHAY_TOI_DA) {
                    throw ex;
                }
            }
        }
    }

    private static void chayMotLan(ViecGiaoDich viec) throws SQLException {
        Connection c = getConnection();
        try {
            c.setAutoCommit(false);
            viec.chay(c);
            c.commit();
        } catch (SQLException | RuntimeException ex) {
            rollbackGiuLoi(c, ex);
            throw ex;
        } finally {
            dongEm(c);
        }
    }
}
