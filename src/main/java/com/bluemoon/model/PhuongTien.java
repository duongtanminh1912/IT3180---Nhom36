package com.bluemoon.model;

import java.time.LocalDate;

/**
 * Phuong tien cua mot ho, dung de tinh phi gui xe (khoan thu THEO_SO_LUONG).
 *
 * Xe ngung gui khong bi xoa ma dat ngay_ngung, de van tra loi duoc cau hoi
 * "thang truoc ho nay gui bao nhieu xe". ngay_ngung la ngay dau tien xe khong
 * con gui, co the la mot ngay trong tuong lai neu chu xe bao truoc.
 *
 * Xe nao bi tinh phi trong mot dot thu: xem HoKhauDAO.truyVanTinhPhi.
 */
public class PhuongTien {

    public static final String XE_MAY = "XE_MAY";
    public static final String O_TO   = "O_TO";

    private int id;
    private int hoKhauId;
    private String bienSo;
    private String loaiXe = XE_MAY;
    private LocalDate ngayDangKy;
    private LocalDate ngayNgung;

    // Lay tu bang ho_khau va can_ho khi JOIN
    private String maHoKhau;
    private String soCanHo;

    public int getId()                      { return id; }
    public void setId(int id)               { this.id = id; }

    public int getHoKhauId()                { return hoKhauId; }
    public void setHoKhauId(int v)          { this.hoKhauId = v; }

    public String getBienSo()               { return bienSo; }
    public void setBienSo(String v)         { this.bienSo = v; }

    public String getLoaiXe()               { return loaiXe; }
    public void setLoaiXe(String v)         { this.loaiXe = v; }

    public LocalDate getNgayDangKy()        { return ngayDangKy; }
    public void setNgayDangKy(LocalDate v)  { this.ngayDangKy = v; }

    public LocalDate getNgayNgung()         { return ngayNgung; }
    public void setNgayNgung(LocalDate v)   { this.ngayNgung = v; }

    public String getMaHoKhau()             { return maHoKhau; }
    public void setMaHoKhau(String v)       { this.maHoKhau = v; }

    public String getSoCanHo()              { return soCanHo; }
    public void setSoCanHo(String v)        { this.soCanHo = v; }

    /**
     * Hom nay xe con gui khong. Da hen ngay ngung nhung chua toi ngay do thi
     * van la dang gui (BUG-29).
     */
    public boolean dangGui() {
        return ngayNgung == null || ngayNgung.isAfter(LocalDate.now());
    }

    public String getTenLoaiXe() {
        return tenLoaiXe(loaiXe);
    }

    public static String tenLoaiXe(String loaiXe) {
        if (loaiXe == null) {
            return "";
        }
        return switch (loaiXe) {
            case XE_MAY -> "Xe máy";
            case O_TO   -> "Ô tô";
            default     -> loaiXe;
        };
    }
}
