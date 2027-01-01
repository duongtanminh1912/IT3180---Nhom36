package com.bluemoon.view.panel;

import com.bluemoon.model.CanHo;
import com.bluemoon.model.HoKhau;
import com.bluemoon.model.NhanKhau;
import com.bluemoon.model.PhaiThu;
import com.bluemoon.service.HoKhauService;
import com.bluemoon.service.ThuPhiService;
import com.bluemoon.util.CurrencyUtil;
import com.bluemoon.view.UiUtil;
import com.bluemoon.view.dialog.CanHoDialog;
import com.bluemoon.view.dialog.HoKhauDialog;
import com.bluemoon.view.table.CongNoTableModel;
import com.bluemoon.view.table.HoKhauTableModel;
import com.bluemoon.view.table.NhanKhauTableModel;

import javax.swing.*;
import javax.swing.event.ListSelectionEvent;
import java.awt.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Man hinh quan ly ho gia dinh.
 *
 * Chia doi theo chieu ngang: ben trai la danh sach ho, ben phai la chi tiet cua
 * ho dang chon gom nhan khau trong ho va cong no. Man hinh nay gom het thong tin
 * cua mot ho vao mot cho, nen la man hinh dang dau tu nhat khi demo.
 */
public class HoKhauPanel extends JPanel {

    private final HoKhauService hoKhauService = new HoKhauService();
    private final ThuPhiService thuPhiService = new ThuPhiService();

    private final HoKhauTableModel modelHo = new HoKhauTableModel();
    private final NhanKhauTableModel modelNhanKhau = new NhanKhauTableModel();
    private final CongNoTableModel modelCongNo = new CongNoTableModel();

    private final JTable bangHo = new JTable(modelHo);
    private final JTable bangNhanKhau = new JTable(modelNhanKhau);
    private final JTable bangCongNo = new JTable(modelCongNo);

    private final JTextField txtTimKiem = new JTextField(20);
    private final JLabel lblTomTat = UiUtil.dongTomTat();
    private final JLabel lblTieuDeChiTiet = UiUtil.nhanDam("Chọn một hộ để xem chi tiết");
    private final JLabel lblTongNo = UiUtil.dongTomTat();

    public HoKhauPanel() {
        setLayout(new BorderLayout());

        add(dungThanhCongCu(), BorderLayout.NORTH);
        add(dungThanChinh(), BorderLayout.CENTER);
        add(lblTomTat, BorderLayout.SOUTH);

        UiUtil.trangTriBang(bangHo);
        UiUtil.trangTriBang(bangNhanKhau);
        UiUtil.trangTriBang(bangCongNo);
        UiUtil.canPhai(bangHo, 2, 3, 5);
        UiUtil.canPhai(bangCongNo, 3, 4, 5);
        UiUtil.datDoRong(bangHo, 80, 80, 50, 100, 170, 90, 100);

        bangHo.getSelectionModel().addListSelectionListener(this::khiChonHo);

        napDanhSach();
    }

    private JPanel dungThanhCongCu() {
        JPanel thanh = UiUtil.thanhCongCu();

        JButton btnThem    = UiUtil.nutChinh("Thêm hộ");
        JButton btnSua     = UiUtil.nut("Sửa");
        JButton btnXoa     = UiUtil.nut("Xoá");
        JButton btnLamMoi  = UiUtil.nut("Làm mới");
        JButton btnCanHo   = UiUtil.nut("Thêm căn hộ");
        JButton btnSuaCanHo = UiUtil.nut("Sửa căn hộ");

        btnThem.addActionListener(e -> themHo());
        btnCanHo.addActionListener(e -> themCanHo());
        btnSuaCanHo.addActionListener(e -> suaCanHo());
        btnSua.addActionListener(e -> suaHo());
        btnXoa.addActionListener(e -> xoaHo());
        btnLamMoi.addActionListener(e -> {
            txtTimKiem.setText("");
            napDanhSach();
        });
        txtTimKiem.addActionListener(e -> timKiem());

        JButton btnTim = UiUtil.nut("Tìm");
        btnTim.addActionListener(e -> timKiem());

        thanh.add(UiUtil.nhan("Tìm:"));
        thanh.add(txtTimKiem);
        thanh.add(btnTim);
        thanh.add(Box.createHorizontalStrut(16));
        thanh.add(btnThem);
        thanh.add(btnSua);
        thanh.add(btnXoa);
        thanh.add(btnLamMoi);
        thanh.add(Box.createHorizontalStrut(16));
        thanh.add(btnCanHo);
        thanh.add(btnSuaCanHo);
        return thanh;
    }

    private JSplitPane dungThanChinh() {
        JScrollPane traiScroll = new JScrollPane(bangHo);
        traiScroll.setBorder(BorderFactory.createTitledBorder("Danh sách hộ gia đình"));

        JTabbedPane tab = new JTabbedPane();
        tab.addTab("Nhân khẩu trong hộ", new JScrollPane(bangNhanKhau));

        JPanel panelNo = new JPanel(new BorderLayout());
        panelNo.add(new JScrollPane(bangCongNo), BorderLayout.CENTER);
        panelNo.add(lblTongNo, BorderLayout.SOUTH);
        tab.addTab("Công nợ", panelNo);

        JPanel phai = new JPanel(new BorderLayout());
        lblTieuDeChiTiet.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        phai.add(lblTieuDeChiTiet, BorderLayout.NORTH);
        phai.add(tab, BorderLayout.CENTER);

        JSplitPane chia = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                                         traiScroll, phai);
        chia.setResizeWeight(0.58);
        chia.setDividerLocation(660);
        return chia;
    }

    // --------------------------- Nap du lieu ---------------------------

    /** Nap lai danh sach ho. Goi sau moi thao tac them, sua, xoa. */
    public void napDanhSach() {
        UiUtil.chayNen(this,
                hoKhauService::layDanhSachHo,
                ds -> {
                    modelHo.setDuLieu(ds);
                    lblTomTat.setText("Tổng " + ds.size() + " hộ gia đình");
                    xoaChiTiet();
                });
    }

    private void timKiem() {
        String tuKhoa = txtTimKiem.getText().trim();
        UiUtil.chayNen(this,
                () -> hoKhauService.timHo(tuKhoa),
                ds -> {
                    modelHo.setDuLieu(ds);
                    lblTomTat.setText(tuKhoa.isEmpty()
                            ? "Tổng " + ds.size() + " hộ gia đình"
                            : "Tìm thấy " + ds.size() + " hộ khớp \"" + tuKhoa + "\"");
                    xoaChiTiet();
                });
    }

    private void khiChonHo(ListSelectionEvent e) {
        if (e.getValueIsAdjusting()) {
            return;
        }
        HoKhau ho = modelHo.getAt(UiUtil.dongDangChon(bangHo));
        if (ho == null) {
            xoaChiTiet();
            return;
        }

        lblTieuDeChiTiet.setText(ho.getSoCanHo() + " — "
                + (ho.getTenChuHo() == null ? "chưa có chủ hộ" : ho.getTenChuHo())
                + "   ·   " + ho.getDienTich() + " m²"
                + "   ·   lập ngày " + CurrencyUtil.ngay(ho.getNgayLap()));

        UiUtil.chayNen(this,
                () -> hoKhauService.layNhanKhauCuaHo(ho.getId()),
                modelNhanKhau::setDuLieu);

        UiUtil.chayNen(this,
                () -> thuPhiService.layToanBoCongNo(ho.getId()),
                ds -> {
                    modelCongNo.setDuLieu(ds);
                    lblTongNo.setText("Tổng còn nợ: " + UiUtil.tien(tinhTongNo(ds)));
                });
    }

    private BigDecimal tinhTongNo(List<PhaiThu> ds) {
        BigDecimal tong = BigDecimal.ZERO;
        for (PhaiThu p : ds) {
            tong = tong.add(p.getConNo());
        }
        return tong;
    }

    private void xoaChiTiet() {
        lblTieuDeChiTiet.setText("Chọn một hộ để xem chi tiết");
        modelNhanKhau.setDuLieu(new ArrayList<>());
        modelCongNo.setDuLieu(new ArrayList<>());
        lblTongNo.setText(" ");
    }

    // ---------------------------- Thao tac -----------------------------

    private void themCanHo() {
        CanHoDialog hop = new CanHoDialog(
                SwingUtilities.getWindowAncestor(this));
        hop.setVisible(true);
        if (!hop.daLuu()) {
            return;
        }
        UiUtil.chayNen(this, () -> {
            hoKhauService.themCanHo(hop.getCanHo());
            return null;
        }, khongDung -> UiUtil.thongBao(this,
                "Đã thêm căn hộ " + hop.getCanHo().getSoCanHo()
              + ". Giờ có thể thêm hộ vào căn hộ này."));
    }

    /** Sua can ho. Chon san can cua ho dang chon trong bang, doi duoc sang can khac. */
    private void suaCanHo() {
        HoKhau ho = modelHo.getAt(UiUtil.dongDangChon(bangHo));
        UiUtil.chayNen(this, hoKhauService::layDanhSachCanHo, dsCanHo -> {
            if (dsCanHo.isEmpty()) {
                UiUtil.canhBao(this, "Chưa có căn hộ nào để sửa");
                return;
            }
            CanHoDialog hop = new CanHoDialog(
                    SwingUtilities.getWindowAncestor(this),
                    dsCanHo, ho == null ? 0 : ho.getCanHoId());
            hop.setVisible(true);
            if (!hop.daLuu()) {
                return;
            }
            UiUtil.chayNen(this, () -> {
                hoKhauService.capNhatCanHo(hop.getCanHo());
                return null;
            }, khongDung -> napDanhSach());
        });
    }

    private void themHo() {
        UiUtil.chayNen(this,
                // Ho moi chua co ai nen chua chon duoc chu ho; gan sau khi them nguoi
                () -> new Object[]{hoKhauService.layCanHoTrong(),
                                   new ArrayList<NhanKhau>()},
                duLieu -> {
                    @SuppressWarnings("unchecked")
                    List<CanHo> dsCanHo = (List<CanHo>) duLieu[0];
                    @SuppressWarnings("unchecked")
                    List<NhanKhau> dsNhanKhau = (List<NhanKhau>) duLieu[1];

                    if (dsCanHo.isEmpty()) {
                        UiUtil.canhBao(this,
                                "Không còn căn hộ trống. Hãy thêm căn hộ trước.");
                        return;
                    }

                    HoKhauDialog hop = new HoKhauDialog(
                            SwingUtilities.getWindowAncestor(this),
                            null, dsCanHo, dsNhanKhau);
                    hop.setVisible(true);
                    if (!hop.daLuu()) {
                        return;
                    }
                    UiUtil.chayNen(this, () -> {
                        hoKhauService.themHo(hop.getHoKhau());
                        return null;
                    }, khongDung -> napDanhSach());
                });
    }

    private void suaHo() {
        HoKhau ho = modelHo.getAt(UiUtil.dongDangChon(bangHo));
        if (ho == null) {
            UiUtil.canhBao(this, "Hãy chọn một hộ trong bảng");
            return;
        }
        // Form ghi thang vao ho, nen phai nho trang thai cu truoc khi mo
        boolean dangO = HoKhau.DANG_O.equals(ho.getTrangThai());

        UiUtil.chayNen(this,
                () -> new Object[]{hoKhauService.layDanhSachCanHo(),
                                   hoKhauService.layNhanKhauCuaHo(ho.getId())},
                duLieu -> {
                    // Chi cho chon can trong va can ho dang o
                    @SuppressWarnings("unchecked")
                    List<CanHo> dsCanHo = ((List<CanHo>) duLieu[0]).stream()
                            .filter(ch -> ch.getId() == ho.getCanHoId()
                                       || "TRONG".equals(ch.getTrangThai()))
                            .toList();
                    @SuppressWarnings("unchecked")
                    List<NhanKhau> dsNhanKhau = (List<NhanKhau>) duLieu[1];

                    HoKhauDialog hop = new HoKhauDialog(
                            SwingUtilities.getWindowAncestor(this),
                            ho, dsCanHo, dsNhanKhau);
                    hop.setVisible(true);
                    if (!hop.daLuu()) {
                        return;
                    }
                    if (dangO && HoKhau.DA_CHUYEN_DI.equals(ho.getTrangThai())
                            && !xacNhanCaHoChuyenDi(ho, dsNhanKhau)) {
                        napDanhSach();
                        return;
                    }
                    UiUtil.chayNen(this, () -> {
                        hoKhauService.capNhatHo(hop.getHoKhau());
                        return null;
                    }, khongDung -> napDanhSach(), ex -> {
                        // Form da ghi vao doi tuong cua bang, nap lai cho dung CSDL
                        UiUtil.hienLoi(this, ex);
                        napDanhSach();
                    });
                });
    }

    /** Cho nguoi dung biet truoc nhung ai trong ho se bi doi trang thai theo. */
    private boolean xacNhanCaHoChuyenDi(HoKhau ho, List<NhanKhau> dsNhanKhau) {
        long soNguoi = dsNhanKhau.stream()
                .filter(nk -> NhanKhau.THUONG_TRU.equals(nk.getTrangThai())
                           || NhanKhau.TAM_VANG.equals(nk.getTrangThai()))
                .count();
        return soNguoi == 0 || UiUtil.xacNhan(this,
                "Chuyển hộ " + ho.getSoCanHo() + " sang Đã chuyển đi?\n"
              + soNguoi + " người đang ở trong hộ cũng được ghi biến động Chuyển đi, "
              + "ngày hôm nay.");
    }

    private void xoaHo() {
        HoKhau ho = modelHo.getAt(UiUtil.dongDangChon(bangHo));
        if (ho == null) {
            UiUtil.canhBao(this, "Hãy chọn một hộ trong bảng");
            return;
        }
        if (!UiUtil.xacNhan(this, "Xoá hộ " + ho.getSoCanHo() + "?")) {
            return;
        }
        UiUtil.chayNen(this, () -> {
            hoKhauService.xoaHo(ho.getId());
            return null;
        }, khongDung -> napDanhSach());
    }
}
