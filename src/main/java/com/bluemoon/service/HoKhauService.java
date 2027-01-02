package com.bluemoon.service;

import com.bluemoon.config.DatabaseConnection;
import com.bluemoon.dao.*;
import com.bluemoon.model.*;
import com.bluemoon.util.CurrencyUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Nghiep vu quan ly ho khau, nhan khau, bien dong, tam tru va tam vang. */
public class HoKhauService {

    private final HoKhauDAO   hoKhauDAO   = new HoKhauDAO();
    private final NhanKhauDAO nhanKhauDAO = new NhanKhauDAO();
    private final BienDongDAO bienDongDAO = new BienDongDAO();
    private final CanHoDAO    canHoDAO    = new CanHoDAO();
    private final TamTruTamVangDAO tamDAO = new TamTruTamVangDAO();
    private final PhuongTienDAO phuongTienDAO = new PhuongTienDAO();

    // ----------------------------- HO KHAU -----------------------------

    public List<HoKhau> layDanhSachHo() throws SQLException {
        return hoKhauDAO.findAll();
    }

    public List<HoKhau> layHoDangO() throws SQLException {
        return hoKhauDAO.findDangO();
    }

    /** Ho dang o, kem ho da chuyen di nhung con no hoac con phieu huy duoc. */
    public List<HoKhau> layHoDeThuPhi() throws SQLException {
        return hoKhauDAO.findDeThuPhi();
    }

    public HoKhau layHo(int id) throws SQLException {
        return hoKhauDAO.findById(id);
    }

    public List<HoKhau> timHo(String tuKhoa) throws SQLException {
        if (tuKhoa == null || tuKhoa.isBlank()) {
            return hoKhauDAO.findAll();
        }
        return hoKhauDAO.timKiem(tuKhoa.trim());
    }

    public void themHo(HoKhau h) throws SQLException {
        kiemTraHo(h);
        kiemTraChuHo(h);
        if (hoKhauDAO.trungMaHoKhau(h.getMaHoKhau(), 0)) {
            throw new IllegalArgumentException(
                    "Mã hộ khẩu đã tồn tại");
        }
        hoKhauDAO.insert(h);
    }

    /**
     * Sua ho. Doi trang thai sang Da chuyen di thi moi nguoi con thuoc ho cung
     * chuyen di theo, moi nguoi co mot dong bien dong (BUG-32); xe cua ho ngung
     * gui va khach tam tru het han tu hom nay (BUG-45). Khong lam vay thi
     * danh sach nhan khau van dem ho la thuong tru.
     */
    public void capNhatHo(HoKhau h) throws SQLException {
        kiemTraHo(h);
        kiemTraChuHo(h);
        if (hoKhauDAO.trungMaHoKhau(h.getMaHoKhau(), h.getId())) {
            throw new IllegalArgumentException(
                    "Mã hộ khẩu đã tồn tại");
        }
        DatabaseConnection.giaoDich(c -> {
            HoKhauDAO.TruocKhiSua cu = hoKhauDAO.update(c, h);
            if (!Objects.equals(cu.chuHoId(), h.getChuHoId())) {
                nhanKhauDAO.doiChuHo(c, cu.chuHoId(), h.getChuHoId());
            }
            if (!HoKhau.DANG_O.equals(cu.trangThai()) || !h.daChuyenDi()) {
                return;
            }
            LocalDate homNay = LocalDate.now();
            phuongTienDAO.ngungTheoHo(c, h.getId(), homNay);
            tamDAO.ketThucTamTruTheoHo(c, h.getId(), homNay);
            for (int nhanKhauId : nhanKhauDAO.findIdConO(c, h.getId())) {
                bienDongDAO.insert(c, taoBienDong(nhanKhauId,
                        BienDongNhanKhau.CHUYEN_DI, h.getId(), null,
                        "Cả hộ chuyển đi"));
                nhanKhauDAO.capNhatTrangThai(c, nhanKhauId, NhanKhau.DA_CHUYEN_DI);
                tamDAO.ketThucTamVang(c, nhanKhauId, homNay, true);
            }
        });
    }

    /**
     * Xoa ho gia dinh.
     *
     * Ho da tung nop tien thi khong duoc xoa - xoa di la mat lich su thu chi.
     * Ho con hoa don, xe hay khach tam tru cung vay (BUG-23). Truong hop chuyen
     * di, hay doi trang thai thanh DA_CHUYEN_DI thay vi xoa.
     */
    public void xoaHo(int hoKhauId) throws SQLException {
        if (hoKhauDAO.coGiaoDich(hoKhauId)) {
            throw new IllegalArgumentException(
                    "Hộ này đã có khoản phải thu hoặc lịch sử nộp tiền nên không thể xoá. "
                  + "Nếu hộ chuyển đi, hãy đổi trạng thái thành Đã chuyển đi.");
        }
        List<NhanKhau> dsNhanKhau = nhanKhauDAO.findByHoKhau(hoKhauId);
        if (!dsNhanKhau.isEmpty()) {
            throw new IllegalArgumentException(
                    "Hộ này còn " + dsNhanKhau.size()
                  + " nhân khẩu, hãy chuyển hoặc xoá hết trước");
        }
        HoKhauDAO.DuLieuKem kem = hoKhauDAO.demDuLieuKem(hoKhauId);
        if (!kem.rong()) {
            throw new IllegalArgumentException(
                    "Hộ này còn " + lietKe(kem.hoaDon(), "hoá đơn dịch vụ",
                                           kem.xe(), "phương tiện",
                                           kem.tamTru(), "đăng ký tạm trú")
                  + " nên không thể xoá. "
                  + "Nếu hộ chuyển đi, hãy đổi trạng thái thành Đã chuyển đi.");
        }
        hoKhauDAO.delete(hoKhauId);
    }

    // ---------------------------- NHAN KHAU ----------------------------

    // Moi cho doc danh sach nguoi deu dua nguoi het han tam vang ve Thuong tru
    // truoc (BUG-31). Chuong trinh khong co tien trinh chay ngam nen day la luc
    // som nhat trang thai cu co the bi nhin thay.

    public List<NhanKhau> layDanhSachNhanKhau() throws SQLException {
        nhanKhauDAO.dongBoTamVang(LocalDate.now());
        return nhanKhauDAO.findAll();
    }

    public List<NhanKhau> layNhanKhauCuaHo(int hoKhauId) throws SQLException {
        nhanKhauDAO.dongBoTamVang(LocalDate.now());
        return nhanKhauDAO.findByHoKhau(hoKhauId);
    }

    /**
     * Nhung nguoi chon duoc lam chu ho: nguoi trong ho, kem chu ho hien tai neu
     * nguoi do nay da sang ho khac. Thieu nguoi nay thi mo form sua ho cu roi bam
     * Luu la mat ten chu ho (BUG-47).
     */
    public List<NhanKhau> layNguoiChonLamChu(HoKhau ho) throws SQLException {
        List<NhanKhau> ds = new ArrayList<>(layNhanKhauCuaHo(ho.getId()));
        Integer chuId = ho.getChuHoId();
        if (chuId != null && ds.stream().noneMatch(n -> n.getId() == chuId)) {
            NhanKhau chu = nhanKhauDAO.findById(chuId);
            if (chu != null) {
                ds.add(chu);
            }
        }
        return ds;
    }

    public List<NhanKhau> timNhanKhau(String tuKhoa) throws SQLException {
        nhanKhauDAO.dongBoTamVang(LocalDate.now());
        if (tuKhoa == null || tuKhoa.isBlank()) {
            return nhanKhauDAO.findAll();
        }
        return nhanKhauDAO.timKiem(tuKhoa.trim());
    }

    public void themNhanKhau(NhanKhau nk) throws SQLException {
        kiemTraNhanKhau(nk);
        if (!NhanKhau.THUONG_TRU.equals(nk.getTrangThai())) {
            throw new IllegalArgumentException(
                    "Nhân khẩu mới phải ở trạng thái Thường trú. "
                  + "Thêm xong mới ghi biến động hoặc đăng ký tạm vắng.");
        }
        if (nhanKhauDAO.trungCccd(nk.getCccd(), 0)) {
            throw new IllegalArgumentException("Số CCCD đã tồn tại");
        }
        DatabaseConnection.giaoDich(c -> {
            if (nk.getHoKhauId() != null) {
                kiemTraHoDangO(c, nk.getHoKhauId());
            }
            nhanKhauDAO.insert(c, nk);
        });
    }

    /**
     * Sua thong tin nhan khau.
     *
     * Doi ho hoac doi trang thai tren form cung la mot bien dong nhan khau, nen
     * duoc ghi vao lich su trong cung transaction (BUG-34). Truoc day chi dong
     * nhan_khau thay doi, khong ai biet nguoi do chuyen di tu khi nao.
     */
    public void capNhatNhanKhau(NhanKhau nk) throws SQLException {
        kiemTraNhanKhau(nk);
        if (nhanKhauDAO.trungCccd(nk.getCccd(), nk.getId())) {
            throw new IllegalArgumentException("Số CCCD đã tồn tại");
        }
        HoKhau hoLamChu = hoKhauDAO.findByChuHo(nk.getId());
        if (hoLamChu != null
                && !Integer.valueOf(hoLamChu.getId()).equals(nk.getHoKhauId())) {
            throw new IllegalArgumentException(
                    "Người này đang là chủ hộ. Hãy đổi chủ hộ trước khi chuyển sang hộ khác.");
        }
        if (daRoiDi(nk.getTrangThai())) {
            chanChuHoRoiDi(hoLamChu);
        }
        DatabaseConnection.giaoDich(c -> {
            NhanKhau cu = nhanKhauDAO.findByIdForUpdate(c, nk.getId());
            if (cu == null) {
                throw new IllegalArgumentException("Không tìm thấy nhân khẩu");
            }
            BienDongNhanKhau bd = bienDongKhiSua(c, cu, nk);
            nhanKhauDAO.update(c, nk);
            if (bd != null) {
                bienDongDAO.insert(c, bd);
                // Nguoi roi di han, hoac vua quay lai, thi khong con la tam vang
                if (daRoiDi(cu.getTrangThai()) || daRoiDi(nk.getTrangThai())) {
                    tamDAO.ketThucTamVang(c, nk.getId(), LocalDate.now(),
                            daRoiDi(nk.getTrangThai()));
                }
            }
        });
    }

    /**
     * Bien dong tuong ung voi viec sua ho hoac trang thai, null khi khong doi gi
     * trong hai thu do. Nem loi neu thay doi nay phai lam o man hinh khac.
     */
    private BienDongNhanKhau bienDongKhiSua(Connection c, NhanKhau cu, NhanKhau moi)
            throws SQLException {
        String tu  = cu.getTrangThai();
        String den = moi.getTrangThai();
        boolean doiTrangThai = !Objects.equals(tu, den);
        boolean doiHo = !Objects.equals(cu.getHoKhauId(), moi.getHoKhauId());
        if (!doiTrangThai && !doiHo) {
            return null;
        }
        String ghiChu = NhanKhau.DA_MAT.equals(tu)
                ? "Đính chính khi sửa nhân khẩu, trước đó ghi nhầm là đã mất"
                : "Ghi tự động khi sửa nhân khẩu";

        // Chuyen di hoac mat: ho dung yen de con biet nguoi do roi di tu dau
        if (daRoiDi(den)) {
            if (doiHo) {
                throw new IllegalArgumentException(
                        "Người đã chuyển đi hoặc đã mất thì giữ nguyên hộ cũ. "
                      + "Nếu người này chuyển sang hộ khác trong chung cư, "
                      + "hãy để trạng thái Thường trú.");
            }
            return taoBienDong(moi.getId(),
                    NhanKhau.DA_MAT.equals(den) ? BienDongNhanKhau.TU
                                                : BienDongNhanKhau.CHUYEN_DI,
                    cu.getHoKhauId(), null, ghiChu);
        }

        // Tam vang can thoi gian va noi den, form nay khong co hai o do
        if (doiTrangThai && NhanKhau.TAM_VANG.equals(den)) {
            throw new IllegalArgumentException(
                    "Hãy đăng ký tạm vắng ở tab Tạm trú / Tạm vắng "
                  + "để ghi được thời gian và nơi đến.");
        }
        if (doiTrangThai && NhanKhau.TAM_VANG.equals(tu)
                && tamDAO.conTamVangHieuLuc(c, moi.getId(), LocalDate.now())) {
            throw new IllegalArgumentException(
                    "Người này còn đăng ký tạm vắng chưa hết hạn. "
                  + "Hãy kết thúc đăng ký đó ở tab Tạm trú / Tạm vắng.");
        }

        boolean quayLai = daRoiDi(tu);
        if (!quayLai && !doiHo) {
            return null;        // het tam vang, khong phai bien dong
        }
        if (moi.getHoKhauId() == null) {
            throw new IllegalArgumentException(
                    "Người đang ở phải thuộc một hộ. "
                  + "Nếu người này dọn đi, hãy chọn trạng thái Đã chuyển đi.");
        }
        kiemTraHoDangO(c, moi.getHoKhauId());
        boolean chuyenDen = quayLai || cu.getHoKhauId() == null;
        return taoBienDong(moi.getId(),
                chuyenDen ? BienDongNhanKhau.CHUYEN_DEN : BienDongNhanKhau.TACH_HO,
                cu.getHoKhauId(), moi.getHoKhauId(), ghiChu);
    }

    /**
     * Xoa nhan khau, chi danh cho nguoi nhap nham. Nguoi da co bien dong hoac tam
     * vang thi khong duoc xoa, vi lich su do se mat theo (BUG-24).
     */
    public void xoaNhanKhau(int nhanKhauId) throws SQLException {
        if (nhanKhauDAO.dangLaChuHo(nhanKhauId)) {
            throw new IllegalArgumentException(
                    "Người này đang là chủ hộ. "
                  + "Hãy đổi chủ hộ sang người khác trước khi xoá.");
        }
        NhanKhauDAO.LichSu lichSu = nhanKhauDAO.demLichSu(nhanKhauId);
        if (!lichSu.rong()) {
            throw new IllegalArgumentException(
                    "Người này đã có " + lietKe(lichSu.bienDong(), "biến động",
                                                lichSu.tamVang(), "đăng ký tạm vắng")
                  + " nên không thể xoá. "
                  + "Nếu người này không còn ở đây, hãy ghi biến động Chuyển đi.");
        }
        nhanKhauDAO.delete(nhanKhauId);
    }

    // --------------------------- BIEN DONG -----------------------------

    /**
     * Ghi nhan mot bien dong nhan khau va cap nhat trang thai nguoi do.
     *
     * Bien dong va trang thai luon di cung nhau: ghi nhan "chuyen di" ma van de
     * trang thai THUONG_TRU thi bao cao nhan khau se sai.
     */
    public void ghiNhanBienDong(BienDongNhanKhau bd) throws SQLException {
        if (bd.getNgayBienDong() == null) {
            throw new IllegalArgumentException(
                    "Chưa chọn ngày biến động");
        }
        if (bd.getNgayBienDong().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException(
                    "Ngày biến động không được ở tương lai");
        }

        // Bien dong, trang thai va ho khau luon di cung nhau trong MOT
        // transaction (BUG-13): ghi nhan "chuyen di" ma van de trang thai
        // THUONG_TRU thi bao cao nhan khau se sai. Khoa nguoi do ngay tu dau de
        // trang thai vua kiem tra khong doi truoc khi ghi.
        DatabaseConnection.giaoDich(c -> {
            NhanKhau nk = nhanKhauDAO.findByIdForUpdate(c, bd.getNhanKhauId());
            kiemTraBienDong(c, bd, nk);
            // Ho cu lay tu CSDL, khong tin gia tri man hinh gui xuong (BUG-21)
            bd.setHoKhauCuId(nk.getHoKhauId());
            bienDongDAO.insert(c, bd);
            switch (bd.getLoaiBienDong()) {
                case BienDongNhanKhau.CHUYEN_DI ->
                        nhanKhauDAO.capNhatTrangThai(c, bd.getNhanKhauId(),
                                NhanKhau.DA_CHUYEN_DI);
                case BienDongNhanKhau.TU ->
                        nhanKhauDAO.capNhatTrangThai(c, bd.getNhanKhauId(),
                                NhanKhau.DA_MAT);
                case BienDongNhanKhau.CHUYEN_DEN ->
                        nhanKhauDAO.capNhatTrangThai(c, bd.getNhanKhauId(),
                                NhanKhau.THUONG_TRU);
                default -> {
                    // TACH_HO chi doi ho khau, SINH chi ghi lich su: trang thai
                    // (thuong tru hoac tam vang) giu nguyen
                }
            }
            if (!BienDongNhanKhau.TACH_HO.equals(bd.getLoaiBienDong())
                    && !BienDongNhanKhau.SINH.equals(bd.getLoaiBienDong())) {
                tamDAO.ketThucTamVang(c, bd.getNhanKhauId(), LocalDate.now(),
                        !BienDongNhanKhau.CHUYEN_DEN.equals(bd.getLoaiBienDong()));
            }
            if (doiHo(bd)) {
                nhanKhauDAO.capNhatHoKhau(c, bd.getNhanKhauId(), bd.getHoKhauMoiId());
            }
        });
    }

    /** Bien dong lam nguoi do chuyen sang ho khac. */
    private static boolean doiHo(BienDongNhanKhau bd) {
        return BienDongNhanKhau.TACH_HO.equals(bd.getLoaiBienDong())
            || BienDongNhanKhau.CHUYEN_DEN.equals(bd.getLoaiBienDong());
    }

    /** Bien dong co hop le voi tinh trang hien tai cua nguoi do khong. */
    private void kiemTraBienDong(Connection c, BienDongNhanKhau bd, NhanKhau nk)
            throws SQLException {
        if (nk == null) {
            throw new IllegalArgumentException("Không tìm thấy nhân khẩu");
        }
        if (nk.getNgaySinh() != null && bd.getNgayBienDong().isBefore(nk.getNgaySinh())) {
            throw new IllegalArgumentException(
                    "Ngày biến động không được trước ngày sinh ("
                  + CurrencyUtil.ngay(nk.getNgaySinh()) + ")");
        }
        String loai = bd.getLoaiBienDong();
        if (NhanKhau.DA_MAT.equals(nk.getTrangThai())) {
            throw new IllegalArgumentException(
                    "Người này đã mất, không ghi nhận thêm biến động được. "
                  + "Nếu ghi nhầm, hãy sửa trạng thái ở danh sách nhân khẩu.");
        }
        // Nguoi da chuyen di thi khong tach ho hay chuyen di lan nua duoc
        // (BUG-33, BUG-37): phai chuyen den truoc da.
        if (NhanKhau.DA_CHUYEN_DI.equals(nk.getTrangThai())
                && !BienDongNhanKhau.CHUYEN_DEN.equals(loai)
                && !BienDongNhanKhau.TU.equals(loai)) {
            throw new IllegalArgumentException(
                    "Người này đã chuyển đi. "
                  + "Nếu người này quay lại, hãy ghi biến động Chuyển đến trước.");
        }
        if (BienDongNhanKhau.CHUYEN_DI.equals(loai) || BienDongNhanKhau.TU.equals(loai)) {
            chanChuHoRoiDi(hoKhauDAO.findByChuHo(nk.getId()));
        }

        // Tach ho va chuyen den phai chuyen nguoi sang ho moi. Truoc day chi
        // ghi lai bien dong ma nhan_khau.ho_khau_id khong doi (BUG-11), va
        // ho_khau_moi_id tro toi ho khong ton tai van duoc luu (BUG-12).
        if (doiHo(bd)) {
            if (bd.getHoKhauMoiId() == null) {
                throw new IllegalArgumentException(
                        "Tách hộ hoặc chuyển đến phải chọn hộ mới");
            }
            if (!hoKhauDAO.khoaNeuDangO(c, bd.getHoKhauMoiId())) {
                throw new IllegalArgumentException(
                        "Hộ mới không tồn tại hoặc đã chuyển đi");
            }
            // Chuyen den lai dung ho cu (vi du di hoc ve) la hop le; tach ho thi
            // ho moi phai khac ho dang o.
            if (BienDongNhanKhau.TACH_HO.equals(loai)
                    && bd.getHoKhauMoiId().equals(nk.getHoKhauId())) {
                throw new IllegalArgumentException(
                        "Hộ mới trùng với hộ hiện tại của người này");
            }
            // Chu ho ghi Chuyen den vao chinh ho minh thi khong roi ho nao ca; ho
            // cu da chuyen di thi khong giu chan nguoi nay nua (BUG-47)
            if (!bd.getHoKhauMoiId().equals(nk.getHoKhauId())
                    && hoKhauDAO.findByChuHo(nk.getId()) != null) {
                throw new IllegalArgumentException(
                        "Người này đang là chủ hộ. Hãy đổi chủ hộ trước khi chuyển sang hộ khác.");
            }
        } else if (bd.getHoKhauMoiId() != null
                && hoKhauDAO.findById(bd.getHoKhauMoiId()) == null) {
            throw new IllegalArgumentException("Hộ mới không tồn tại");
        }
    }

    public List<BienDongNhanKhau> layDanhSachBienDong() throws SQLException {
        return bienDongDAO.findAll();
    }

    public List<BienDongNhanKhau> layBienDongCuaNguoi(int nhanKhauId)
            throws SQLException {
        return bienDongDAO.findByNhanKhau(nhanKhauId);
    }

    // ----------------------- TAM TRU / TAM VANG ------------------------

    public List<TamTru> layDanhSachTamTru() throws SQLException {
        return tamDAO.findAllTamTru();
    }

    public void themTamTru(TamTru tt) throws SQLException {
        if (tt.getHoTen() == null || tt.getHoTen().isBlank()) {
            throw new IllegalArgumentException("Chưa nhập họ tên");
        }
        kiemTraKhoangNgay(tt.getTuNgay(), tt.getDenNgay());
        DatabaseConnection.giaoDich(c -> {
            kiemTraHoDangO(c, tt.getHoKhauId());
            tamDAO.insertTamTru(c, tt);
        });
    }

    public void xoaTamTru(int id) throws SQLException {
        tamDAO.deleteTamTru(id);
    }

    public List<TamVang> layDanhSachTamVang() throws SQLException {
        nhanKhauDAO.dongBoTamVang(LocalDate.now());
        return tamDAO.findAllTamVang();
    }

    /**
     * Dang ky tam vang. Hom nay nam trong dot do thi doi luon trang thai sang
     * TAM_VANG. Dot da qua (khai bo sung) chi luu lich su; dot chua bat dau thi
     * den ngay dongBoTamVang moi doi (BUG-46).
     */
    public void themTamVang(TamVang tv) throws SQLException {
        if (tv.getNhanKhauId() <= 0) {
            throw new IllegalArgumentException("Chưa chọn nhân khẩu");
        }
        kiemTraKhoangNgay(tv.getTuNgay(), tv.getDenNgay());
        LocalDate homNay = LocalDate.now();
        nhanKhauDAO.dongBoTamVang(homNay);
        NhanKhau nk = nhanKhauDAO.findById(tv.getNhanKhauId());
        if (nk == null) {
            throw new IllegalArgumentException("Không tìm thấy nhân khẩu");
        }
        if (!NhanKhau.THUONG_TRU.equals(nk.getTrangThai())) {
            throw new IllegalArgumentException(
                    "Chỉ đăng ký tạm vắng cho người đang thường trú");
        }
        DatabaseConnection.giaoDich(c -> {
            tamDAO.insertTamVang(c, tv);
            if (!tv.getTuNgay().isAfter(homNay) && !tv.getDenNgay().isBefore(homNay)) {
                nhanKhauDAO.capNhatTrangThai(c, tv.getNhanKhauId(), NhanKhau.TAM_VANG);
            }
        });
    }

    /**
     * Xoa (ket thuc) mot dang ky tam vang.
     *
     * Neu nguoi do dang o trang thai TAM_VANG va hom nay khong nam trong dot nao
     * khac thi tra ve THUONG_TRU. Khong lam vay thi nguoi da ve van bi tinh la
     * vang mat mai mai. Nguoi da chuyen di hoac da mat thi giu nguyen trang thai.
     */
    public void xoaTamVang(int id) throws SQLException {
        DatabaseConnection.giaoDich(c -> {
            Integer nhanKhauId = tamDAO.findNhanKhauIdCuaTamVang(c, id);
            tamDAO.deleteTamVang(c, id);
            if (nhanKhauId != null
                    && !tamDAO.conTamVangHieuLuc(c, nhanKhauId, LocalDate.now())) {
                nhanKhauDAO.capNhatTrangThaiNeu(c, nhanKhauId,
                        NhanKhau.TAM_VANG, NhanKhau.THUONG_TRU);
            }
        });
    }

    // ------------------------------ CAN HO -----------------------------

    public List<CanHo> layDanhSachCanHo() throws SQLException {
        return canHoDAO.findAll();
    }

    public List<CanHo> layCanHoTrong() throws SQLException {
        return canHoDAO.findTrong();
    }

    public void themCanHo(CanHo ch) throws SQLException {
        kiemTraCanHo(ch);
        canHoDAO.insert(ch);
    }

    /**
     * Sua can ho nhap sai so, tang, dien tich hoac loai (BUG-40).
     *
     * Khong dong toi phai_thu da sinh: dien tich moi chi tinh cho khoan thu tao
     * tu luc nay, khoan cu da bao cho cu dan thi giu nguyen.
     */
    public void capNhatCanHo(CanHo ch) throws SQLException {
        kiemTraCanHo(ch);
        canHoDAO.update(ch);
    }

    /** Kiem tra chung cho them va sua can ho. ch.getId() la 0 khi them moi. */
    private void kiemTraCanHo(CanHo ch) throws SQLException {
        if (ch.getSoCanHo() == null || ch.getSoCanHo().isBlank()) {
            throw new IllegalArgumentException("Chưa nhập số căn hộ");
        }
        if (ch.getDienTich() == null || ch.getDienTich().signum() <= 0) {
            throw new IllegalArgumentException(
                    "Diện tích phải lớn hơn 0");
        }
        if (ch.getTang() < 1 || ch.getTang() > 30) {
            throw new IllegalArgumentException("Tầng phải từ 1 đến 30");
        }
        ch.setSoCanHo(ch.getSoCanHo().trim());
        if (canHoDAO.trungSoCanHo(ch.getSoCanHo(), ch.getId())) {
            throw new IllegalArgumentException(
                    "Căn hộ " + ch.getSoCanHo() + " đã tồn tại");
        }
    }

    // ------------------------- Kiem tra hop le -------------------------

    private void kiemTraHo(HoKhau h) {
        if (h.getMaHoKhau() == null || h.getMaHoKhau().isBlank()) {
            throw new IllegalArgumentException("Chưa nhập mã hộ khẩu");
        }
        if (h.getCanHoId() <= 0) {
            throw new IllegalArgumentException("Chưa chọn căn hộ");
        }
        if (h.getNgayLap() == null) {
            throw new IllegalArgumentException("Chưa chọn ngày lập");
        }
        if (h.getNgayLap().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException(
                    "Ngày lập không được ở tương lai");
        }
    }

    /**
     * Mot nguoi chi lam chu mot ho (BUG-10), phai thuoc chinh ho do va, khi ho
     * con dang o, chua chuyen di hoac mat (BUG-21).
     */
    private void kiemTraChuHo(HoKhau h) throws SQLException {
        if (h.getChuHoId() == null) {
            return;
        }
        // Ho da chuyen di giu ten chu cu, du nguoi do nay da vao ho khac (BUG-47)
        if (h.daChuyenDi() && h.getId() > 0) {
            HoKhau cu = hoKhauDAO.findById(h.getId());
            if (cu != null && h.getChuHoId().equals(cu.getChuHoId())) {
                return;
            }
        }
        if (hoKhauDAO.laChuHoNoiKhac(h.getChuHoId(), h.getId())) {
            throw new IllegalArgumentException(
                    "Người này đang là chủ hộ của một hộ khác");
        }
        NhanKhau chuHo = nhanKhauDAO.findById(h.getChuHoId());
        if (chuHo == null) {
            throw new IllegalArgumentException("Không tìm thấy nhân khẩu làm chủ hộ");
        }
        if (!Integer.valueOf(h.getId()).equals(chuHo.getHoKhauId())) {
            throw new IllegalArgumentException(
                    "Chủ hộ phải là người trong hộ. "
                  + "Hãy thêm hộ trước, đưa người đó vào hộ rồi mới chọn làm chủ hộ.");
        }
        if (HoKhau.DANG_O.equals(h.getTrangThai()) && daRoiDi(chuHo.getTrangThai())) {
            throw new IllegalArgumentException(
                    "Chủ hộ đã chuyển đi hoặc đã mất, hãy chọn người khác trong hộ. "
                  + "Nếu cả hộ quay lại: để trống chủ hộ rồi lưu, ghi biến động "
                  + "Chuyển đến cho từng người, sau đó chọn lại chủ hộ.");
        }
    }

    /** Ho nhan them nguoi hoac khach tam tru phai ton tai va dang o (BUG-32). */
    private void kiemTraHoDangO(Connection c, int hoKhauId) throws SQLException {
        if (!hoKhauDAO.khoaNeuDangO(c, hoKhauId)) {
            throw new IllegalArgumentException(
                    "Hộ này không tồn tại hoặc đã chuyển đi, không thêm người vào được");
        }
    }

    /** Dong bien dong he thong tu ghi, ngay la hom nay. */
    private static BienDongNhanKhau taoBienDong(int nhanKhauId, String loai,
                                                Integer hoCuId, Integer hoMoiId,
                                                String ghiChu) {
        BienDongNhanKhau bd = new BienDongNhanKhau();
        bd.setNhanKhauId(nhanKhauId);
        bd.setLoaiBienDong(loai);
        bd.setNgayBienDong(LocalDate.now());
        bd.setHoKhauCuId(hoCuId);
        bd.setHoKhauMoiId(hoMoiId);
        bd.setGhiChu(ghiChu);
        return bd;
    }

    /** (2, "xe", 0, "hoa don", 1, "tam tru") -> "2 xe, 1 tam tru" */
    private static String lietKe(Object... soVaTen) {
        List<String> phan = new ArrayList<>();
        for (int i = 0; i < soVaTen.length; i += 2) {
            if ((int) soVaTen[i] > 0) {
                phan.add(soVaTen[i] + " " + soVaTen[i + 1]);
            }
        }
        return String.join(", ", phan);
    }

    private static boolean daRoiDi(String trangThaiNhanKhau) {
        return NhanKhau.DA_CHUYEN_DI.equals(trangThaiNhanKhau)
            || NhanKhau.DA_MAT.equals(trangThaiNhanKhau);
    }

    /**
     * Ho dang o thi phai doi chu ho truoc khi ghi chu ho chuyen di hoac mat. Ca
     * ho don di thi doi trang thai ho truoc, van giu duoc ten chu ho de doi chieu.
     */
    private static void chanChuHoRoiDi(HoKhau hoLamChu) {
        if (hoLamChu != null && HoKhau.DANG_O.equals(hoLamChu.getTrangThai())) {
            throw new IllegalArgumentException(
                    "Người này đang là chủ hộ của căn " + hoLamChu.getSoCanHo()
                  + ". Hãy đổi chủ hộ trước, hoặc đổi trạng thái hộ thành Đã chuyển đi "
                  + "nếu cả hộ dọn đi.");
        }
    }

    private void kiemTraNhanKhau(NhanKhau nk) {
        if (nk.getHoTen() == null || nk.getHoTen().isBlank()) {
            throw new IllegalArgumentException("Chưa nhập họ tên");
        }
        if (nk.getNgaySinh() != null && nk.getNgaySinh().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException(
                    "Ngày sinh không được ở tương lai");
        }
        if (nk.getCccd() != null && !nk.getCccd().isBlank()
                && !nk.getCccd().matches("^\\d{12}$")) {
            throw new IllegalArgumentException("CCCD phải gồm đúng 12 chữ số");
        }
        if (nk.getNgayThem() == null) {
            nk.setNgayThem(LocalDate.now());
        }
    }

    private void kiemTraKhoangNgay(LocalDate tuNgay, LocalDate denNgay) {
        if (tuNgay == null || denNgay == null) {
            throw new IllegalArgumentException(
                    "Chưa nhập đủ ngày bắt đầu và kết thúc");
        }
        if (denNgay.isBefore(tuNgay)) {
            throw new IllegalArgumentException(
                    "Ngày kết thúc không được trước ngày bắt đầu");
        }
    }
}
