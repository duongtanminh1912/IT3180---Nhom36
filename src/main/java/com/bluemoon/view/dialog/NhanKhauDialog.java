package com.bluemoon.view.dialog;

import com.bluemoon.model.HoKhau;
import com.bluemoon.model.NhanKhau;
import com.bluemoon.util.CurrencyUtil;
import com.bluemoon.view.Form;
import com.bluemoon.view.UiUtil;

import javax.swing.*;
import java.awt.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Hop thoai them hoac sua nhan khau. */
public class NhanKhauDialog extends JDialog {

    private final JTextField txtHoTen    = new JTextField(24);
    private final JTextField txtNgaySinh = new JTextField(12);
    private final JComboBox<String> cbGioiTinh =
            new JComboBox<>(new String[]{"Nam", "Nữ", "Khác"});
    private final JTextField txtCccd     = new JTextField(16);
    private final JTextField txtDienThoai = new JTextField(16);
    private final JComboBox<HoKhau> cbHoKhau = new JComboBox<>();
    private final JTextField txtQuanHe   = new JTextField(16);
    private final JComboBox<String> cbTrangThai = new JComboBox<>();
    /** Ma trang thai cua tung dong trong cbTrangThai, cung thu tu. */
    private final List<String> maTrangThai = new ArrayList<>();

    private final NhanKhau nhanKhau;
    private boolean daLuu = false;

    public NhanKhauDialog(Window cha, NhanKhau sanCo, List<HoKhau> dsHo) {
        super(cha, sanCo == null ? "Thêm nhân khẩu" : "Sửa nhân khẩu",
              ModalityType.APPLICATION_MODAL);

        this.nhanKhau = (sanCo == null) ? new NhanKhau() : sanCo;

        cbHoKhau.addItem(null);
        for (HoKhau h : dsHo) {
            cbHoKhau.addItem(h);
        }
        cbHoKhau.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                    JList<?> ds, Object giaTri, int chiSo,
                    boolean daChon, boolean coTieuDiem) {
                Object hienThi = (giaTri == null) ? "(chưa vào hộ nào)" : giaTri;
                return super.getListCellRendererComponent(
                        ds, hienThi, chiSo, daChon, coTieuDiem);
            }
        });

        Form form = new Form();
        form.them("Họ tên:", txtHoTen);
        form.them("Ngày sinh:", txtNgaySinh);
        form.themGoiY("Ngày ghi dạng dd/MM/yyyy");
        form.them("Giới tính:", cbGioiTinh);
        form.them("CCCD:", txtCccd);
        form.themGoiY("Đúng 12 chữ số, để trống nếu chưa có");
        form.them("Điện thoại:", txtDienThoai);
        form.them("Thuộc hộ:", cbHoKhau);
        form.them("Quan hệ với chủ hộ:", txtQuanHe);
        form.them("Trạng thái:", cbTrangThai);
        themTrangThai(NhanKhau.THUONG_TRU, "Thường trú");
        if (sanCo == null) {
            cbTrangThai.setEnabled(false);
            form.themGoiY("Người mới luôn là Thường trú, ghi biến động sau khi đã thêm");
        } else {
            // Khong cho chon Tam vang o day: phai dang ky o tab Tam tru / Tam
            // vang de co thoi gian va noi den. Chi hien khi nguoi do dang vang.
            if (NhanKhau.TAM_VANG.equals(sanCo.getTrangThai())) {
                themTrangThai(NhanKhau.TAM_VANG, "Tạm vắng");
            }
            themTrangThai(NhanKhau.DA_CHUYEN_DI, "Đã chuyển đi");
            themTrangThai(NhanKhau.DA_MAT, "Đã mất");
            form.themGoiY("Đổi hộ hoặc trạng thái sẽ tự ghi vào lịch sử biến động, ngày hôm nay");
        }

        JButton btnLuu = UiUtil.nutChinh("Lưu");
        JButton btnHuy = UiUtil.nut("Huỷ");
        btnLuu.addActionListener(e -> luu());
        btnHuy.addActionListener(e -> dispose());

        setLayout(new BorderLayout());
        add(form, BorderLayout.CENTER);
        add(Form.thanhNut(btnLuu, btnHuy), BorderLayout.SOUTH);

        napDuLieu(sanCo, dsHo);

        pack();
        setLocationRelativeTo(cha);
        getRootPane().setDefaultButton(btnLuu);
    }

    private void themTrangThai(String ma, String ten) {
        maTrangThai.add(ma);
        cbTrangThai.addItem(ten);
    }

    private void napDuLieu(NhanKhau nk, List<HoKhau> dsHo) {
        if (nk == null) {
            return;
        }
        txtHoTen.setText(nk.getHoTen());
        txtNgaySinh.setText(CurrencyUtil.ngay(nk.getNgaySinh()));
        txtCccd.setText(nk.getCccd());
        txtDienThoai.setText(nk.getSoDienThoai());
        txtQuanHe.setText(nk.getQuanHeChuHo());

        cbGioiTinh.setSelectedIndex(switch (
                nk.getGioiTinh() == null ? "" : nk.getGioiTinh()) {
            case "NAM" -> 0;
            case "NU"  -> 1;
            default    -> 2;
        });
        cbTrangThai.setSelectedIndex(maTrangThai.indexOf(nk.getTrangThai()));

        if (nk.getHoKhauId() != null) {
            for (int i = 0; i < dsHo.size(); i++) {
                if (dsHo.get(i).getId() == nk.getHoKhauId()) {
                    cbHoKhau.setSelectedIndex(i + 1);
                    break;
                }
            }
        }
    }

    private void luu() {
        try {
            nhanKhau.setHoTen(txtHoTen.getText().trim());
            nhanKhau.setNgaySinh(txtNgaySinh.getText().isBlank()
                    ? null : CurrencyUtil.docNgay(txtNgaySinh.getText()));
            nhanKhau.setGioiTinh(switch (cbGioiTinh.getSelectedIndex()) {
                case 0  -> "NAM";
                case 1  -> "NU";
                default -> "KHAC";
            });
            nhanKhau.setCccd(txtCccd.getText().trim());
            nhanKhau.setSoDienThoai(txtDienThoai.getText().trim());

            HoKhau ho = (HoKhau) cbHoKhau.getSelectedItem();
            nhanKhau.setHoKhauId(ho == null ? null : ho.getId());
            nhanKhau.setQuanHeChuHo(txtQuanHe.getText().trim());
            nhanKhau.setTrangThai(maTrangThai.get(cbTrangThai.getSelectedIndex()));
            if (nhanKhau.getNgayThem() == null) {
                nhanKhau.setNgayThem(LocalDate.now());
            }

            daLuu = true;
            dispose();

        } catch (RuntimeException ex) {
            UiUtil.canhBao(this, ex.getMessage());
        }
    }

    public boolean daLuu() {
        return daLuu;
    }

    public NhanKhau getNhanKhau() {
        return nhanKhau;
    }
}
