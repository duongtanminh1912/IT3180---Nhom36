package com.bluemoon.view.panel;

import com.bluemoon.model.KhoanThu;
import com.bluemoon.service.KhoanThuService;
import com.bluemoon.util.CurrencyUtil;
import com.bluemoon.util.Session;
import com.bluemoon.view.UiUtil;
import com.bluemoon.view.dialog.BoSungHoDialog;
import com.bluemoon.view.dialog.KhoanThuDialog;
import com.bluemoon.view.table.KhoanThuTableModel;

import javax.swing.*;
import javax.swing.event.ListSelectionEvent;
import java.awt.*;
import java.sql.SQLException;

/**
 * Man hinh danh muc khoan thu.
 *
 * Tao mot khoan bat buoc se dong thoi phat sinh nghia vu nop cho toan bo ho
 * dang o, nen sau khi luu man hinh bao lai so ho va tong tien du kien de nguoi
 * dung kiem tra ngay - do la cach phat hien som neu chon nham don gia.
 */
public class KhoanThuPanel extends JPanel {

    private final KhoanThuService service = new KhoanThuService();
    private final KhoanThuTableModel model = new KhoanThuTableModel();
    private final JTable bang = new JTable(model);

    private final JLabel lblTomTat = UiUtil.dongTomTat();
    private final JLabel lblChiTiet = UiUtil.dongTomTat();

    public KhoanThuPanel() {
        setLayout(new BorderLayout());

        add(dungThanhCongCu(), BorderLayout.NORTH);
        add(new JScrollPane(bang), BorderLayout.CENTER);

        JPanel duoi = new JPanel(new BorderLayout());
        duoi.add(lblChiTiet, BorderLayout.NORTH);
        duoi.add(lblTomTat, BorderLayout.SOUTH);
        add(duoi, BorderLayout.SOUTH);

        UiUtil.trangTriBang(bang);
        UiUtil.canPhai(bang, 3);
        UiUtil.datDoRong(bang, 240, 90, 120, 110, 110, 100, 90);

        bang.getSelectionModel().addListSelectionListener(this::khiChonKhoanThu);

        napDanhSach();
    }

    private JPanel dungThanhCongCu() {
        JPanel thanh = UiUtil.thanhCongCu();

        JButton btnTao    = UiUtil.nutChinh("Tạo khoản thu mới");
        JButton btnSua    = UiUtil.nut("Sửa");
        JButton btnXoa    = UiUtil.nut("Xoá");
        JButton btnLamMoi = UiUtil.nut("Làm mới");
        JButton btnDong   = UiUtil.nut("Đóng / Mở lại");
        JButton btnBoSung = UiUtil.nut("Bổ sung / tính lại hộ");

        btnTao.addActionListener(e -> taoKhoanThu());
        btnDong.addActionListener(e -> doiTrangThai());
        btnBoSung.addActionListener(e -> boSungHo());
        btnSua.addActionListener(e -> suaKhoanThu());
        btnXoa.addActionListener(e -> xoaKhoanThu());
        btnLamMoi.addActionListener(e -> napDanhSach());

        thanh.add(btnTao);
        thanh.add(btnSua);
        thanh.add(btnXoa);
        thanh.add(btnBoSung);
        thanh.add(btnDong);
        thanh.add(btnLamMoi);
        thanh.add(Box.createHorizontalStrut(16));
        thanh.add(UiUtil.nhan(
                "Khoản bắt buộc phát sinh cho mọi hộ đang ở lúc tạo"));
        return thanh;
    }

    public void napDanhSach() {
        UiUtil.chayNen(this, service::layDanhSach, ds -> {
            model.setDuLieu(ds);
            lblTomTat.setText("Tổng " + ds.size() + " khoản thu");
            lblChiTiet.setText(" ");
        });
    }

    private void khiChonKhoanThu(ListSelectionEvent e) {
        if (e.getValueIsAdjusting()) {
            return;
        }
        KhoanThu kt = model.getAt(UiUtil.dongDangChon(bang));
        if (kt == null) {
            lblChiTiet.setText(" ");
            return;
        }
        UiUtil.chayNen(this, () -> moTaPhatSinh(kt), lblChiTiet::setText);
    }

    /** Dong mo ta duoi bang: bao nhieu ho phai nop, con ho nao chua duoc tinh. */
    private String moTaPhatSinh(KhoanThu kt) throws SQLException {
        if (!kt.laBatBuoc()) {
            return "Khoản tự nguyện: không phát sinh nghĩa vụ, "
                 + "tiền chỉ ghi nhận khi hộ thực sự nộp";
        }
        String moTa = "Khoản này đã phát sinh nghĩa vụ cho "
                    + service.demHoPhatSinh(kt.getId()) + " hộ";
        int soChuaCo = service.layHoChuaCo(kt.getId()).size();
        return soChuaCo == 0 ? moTa : moTa + "  ·  còn " + soChuaCo
                + " hộ chưa có trong khoản này hoặc đã đổi số xe, "
                + "bấm Bổ sung / tính lại hộ để xem";
    }

    // ---------------------------- Thao tac -----------------------------

    private void taoKhoanThu() {
        KhoanThuDialog hop = new KhoanThuDialog(
                SwingUtilities.getWindowAncestor(this), null);
        hop.setVisible(true);
        if (!hop.daLuu()) {
            return;
        }

        UiUtil.chayNen(this,
                () -> service.taoKhoanThu(hop.getKhoanThu()),
                ketQua -> {
                    napDanhSach();
                    if (ketQua.soHoPhatSinh() > 0) {
                        UiUtil.thongBao(this,
                                "Đã tạo khoản thu và phát sinh cho "
                              + ketQua.soHoPhatSinh() + " hộ.\n"
                              + "Tổng phải thu dự kiến: "
                              + CurrencyUtil.tien(ketQua.tongDuKien()));
                    } else {
                        UiUtil.thongBao(this,
                                "Đã tạo khoản đóng góp tự nguyện.\n"
                              + "Tiền sẽ được ghi nhận khi từng hộ nộp.");
                    }
                });
    }

    private void suaKhoanThu() {
        KhoanThu kt = model.getAt(UiUtil.dongDangChon(bang));
        if (kt == null) {
            UiUtil.canhBao(this, "Hãy chọn một khoản thu trong bảng");
            return;
        }
        if (KhoanThu.DA_DONG.equals(kt.getTrangThai())) {
            UiUtil.canhBao(this, "Khoản thu này đã đóng.\n"
                    + "Nhờ Trưởng ban mở lại khoản thu trước khi sửa.");
            return;
        }

        KhoanThuDialog hop = new KhoanThuDialog(
                SwingUtilities.getWindowAncestor(this), kt);
        hop.setVisible(true);
        if (!hop.daLuu()) {
            napDanhSach();   // form co the da sua doi tuong cua bang (BUG-49)
            return;
        }
        UiUtil.chayNen(this, () -> {
            service.capNhat(hop.getKhoanThu());
            return null;
        }, khongDung -> napDanhSach(), ex -> {
            // Form da ghi vao doi tuong cua bang, nap lai cho dung CSDL
            UiUtil.hienLoi(this, ex);
            napDanhSach();
        });
    }

    /** Them ho den sau vao khoan thu dang chon. Nguoi dung tu chon ho nao (BUG-28). */
    private void boSungHo() {
        KhoanThu kt = model.getAt(UiUtil.dongDangChon(bang));
        if (kt == null) {
            UiUtil.canhBao(this, "Hãy chọn một khoản thu trong bảng");
            return;
        }
        if (!kt.laBatBuoc()) {
            UiUtil.canhBao(this, "Khoản tự nguyện không có danh sách phải nộp,\n"
                    + "hộ nào đang ở cũng đóng góp được.");
            return;
        }
        if (KhoanThu.DA_DONG.equals(kt.getTrangThai())) {
            UiUtil.canhBao(this, "Khoản thu này đã đóng.\n"
                    + "Nhờ Trưởng ban mở lại khoản thu trước khi bổ sung hộ.");
            return;
        }
        UiUtil.chayNen(this, () -> service.layHoChuaCo(kt.getId()), dsHo -> {
            if (dsHo.isEmpty()) {
                UiUtil.canhBao(this, "Không có hộ nào cần bổ sung: mọi hộ đang ở\n"
                        + "và phải nộp khoản này đều đã có, đúng số tiền.");
                return;
            }
            BoSungHoDialog hop = new BoSungHoDialog(
                    SwingUtilities.getWindowAncestor(this), kt, dsHo);
            hop.setVisible(true);
            if (!hop.daLuu()) {
                return;
            }
            UiUtil.chayNen(this,
                    () -> service.boSungHo(kt.getId(), hop.getDsHoId()),
                    ketQua -> {
                        napDanhSach();
                        UiUtil.thongBao(this, "Đã cập nhật " + ketQua.soHoPhatSinh()
                                + " hộ trong khoản \"" + kt.getTenKhoanThu() + "\".\n"
                                + "Phải thu thay đổi: "
                                + CurrencyUtil.tien(ketQua.tongDuKien()));
                    });
        });
    }

    /**
     * Dong khoan thu (khong nhan them tien) hoac mo lai. So lieu da thu va
     * cong no van giu nguyen, chi chan ghi nhan nop moi. Ai cung dong duoc, chi
     * Truong ban mo lai duoc (BUG-36).
     */
    private void doiTrangThai() {
        KhoanThu kt = model.getAt(UiUtil.dongDangChon(bang));
        if (kt == null) {
            UiUtil.canhBao(this, "Hãy chọn một khoản thu");
            return;
        }
        boolean dangThu = KhoanThu.DANG_THU.equals(kt.getTrangThai());
        if (!dangThu && !Session.laTruongBan()) {
            UiUtil.canhBao(this, "Chỉ Trưởng ban mới được mở lại khoản thu đã đóng.");
            return;
        }
        String hoi = dangThu
                ? "Đóng khoản thu \"" + kt.getTenKhoanThu() + "\" kỳ " + kt.getKyThu()
                  + "?\nSau khi đóng sẽ không ghi nhận thêm tiền cho khoản này."
                  + (Session.laTruongBan() ? "" : "\nChỉ Trưởng ban mới mở lại được.")
                : "Mở lại khoản thu \"" + kt.getTenKhoanThu() + "\" để tiếp tục thu?";
        if (!UiUtil.xacNhan(this, hoi)) {
            return;
        }
        UiUtil.chayNen(this, () -> {
            if (dangThu) {
                service.dongKhoanThu(kt.getId());
            } else {
                service.moLaiKhoanThu(kt.getId());
            }
            return null;
        }, khongDung -> napDanhSach());
    }

    private void xoaKhoanThu() {
        KhoanThu kt = model.getAt(UiUtil.dongDangChon(bang));
        if (kt == null) {
            UiUtil.canhBao(this, "Hãy chọn một khoản thu trong bảng");
            return;
        }
        if (!UiUtil.xacNhan(this,
                "Xoá khoản thu \"" + kt.getTenKhoanThu() + "\"?\n"
              + "Mọi dòng phải nộp của khoản này cũng bị xoá theo.")) {
            return;
        }
        UiUtil.chayNen(this, () -> {
            service.xoa(kt.getId());
            return null;
        }, khongDung -> napDanhSach());
    }
}
