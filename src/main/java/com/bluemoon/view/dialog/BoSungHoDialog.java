package com.bluemoon.view.dialog;

import com.bluemoon.model.KhoanThu;
import com.bluemoon.service.KhoanThuService.HoChuaCo;
import com.bluemoon.util.CurrencyUtil;
import com.bluemoon.view.Form;
import com.bluemoon.view.UiUtil;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Hop thoai chon nhung ho dang o ma chua co trong mot khoan thu (BUG-28), hoac
 * da co nhung so xe da doi nen phai tinh lai (BUG-44).
 *
 * Khong them tu dong: ho moi den co phai tra khoan nay hay khong la quyet dinh
 * cua nguoi thu, phan mem chi danh dau san nhung ho co ve bi sot.
 */
public class BoSungHoDialog extends JDialog {

    private static final String[] TEN_COT =
            {"Chọn", "Căn hộ", "Chủ hộ", "Ngày lập hộ", "Đang ghi", "Phải nộp"};

    private final List<HoChuaCo> dsHo;
    private final boolean[] chon;
    private final JLabel lblTong = UiUtil.nhanDam(" ");
    private boolean daLuu = false;

    public BoSungHoDialog(Window cha, KhoanThu kt, List<HoChuaCo> dsHo) {
        super(cha, "Bổ sung, tính lại hộ trong khoản thu", ModalityType.APPLICATION_MODAL);

        this.dsHo = dsHo;
        this.chon = new boolean[dsHo.size()];
        for (int i = 0; i < chon.length; i++) {
            chon[i] = dsHo.get(i).nenThem();
        }

        JTable bang = new JTable(new BangChonHo());
        UiUtil.trangTriBang(bang);
        UiUtil.canPhai(bang, 4, 5);
        UiUtil.datDoRong(bang, 50, 70, 180, 100, 110, 110);
        JScrollPane cuon = new JScrollPane(bang);
        cuon.setPreferredSize(new Dimension(640, 220));

        Form form = new Form();
        form.themCaDong(UiUtil.nhanDam(kt.getTenKhoanThu() + ", kỳ " + kt.getKyThu()));
        form.themCaDong(UiUtil.nhan("Các hộ chưa có trong khoản thu này, hoặc đã đổi số xe:"));
        form.themCaDong(cuon);
        form.themGoiY("Hộ lập trước khi hết hạn nộp ("
                + CurrencyUtil.ngay(kt.getHanNop()) + ") được đánh dấu sẵn. "
                + "Hộ lập sau đó thường không phải trả khoản này.");
        form.themCaDong(lblTong);

        JButton btnThem = UiUtil.nutChinh("Cập nhật khoản thu");
        JButton btnHuy = UiUtil.nut("Huỷ");
        btnThem.addActionListener(e -> luu());
        btnHuy.addActionListener(e -> dispose());

        setLayout(new BorderLayout());
        add(form, BorderLayout.CENTER);
        add(Form.thanhNut(btnThem, btnHuy), BorderLayout.SOUTH);

        capNhatTong();
        pack();
        setLocationRelativeTo(cha);
        getRootPane().setDefaultButton(btnThem);
    }

    private void capNhatTong() {
        BigDecimal tong = BigDecimal.ZERO;
        int soHo = 0;
        for (int i = 0; i < chon.length; i++) {
            if (chon[i]) {
                soHo++;
                tong = tong.add(dsHo.get(i).chenhLech());
            }
        }
        lblTong.setText("Đã chọn " + soHo + " hộ, phải thu thay đổi " + CurrencyUtil.tien(tong));
    }

    private void luu() {
        if (getDsHoId().isEmpty()) {
            UiUtil.canhBao(this, "Hãy đánh dấu ít nhất một hộ");
            return;
        }
        daLuu = true;
        dispose();
    }

    public boolean daLuu() {
        return daLuu;
    }

    /** Id cac ho duoc danh dau. */
    public List<Integer> getDsHoId() {
        List<Integer> ds = new ArrayList<>();
        for (int i = 0; i < chon.length; i++) {
            if (chon[i]) {
                ds.add(dsHo.get(i).ho().getId());
            }
        }
        return ds;
    }

    /** Khac cac bang khac trong ung dung, cot dau la o danh dau sua duoc. */
    private class BangChonHo extends AbstractTableModel {

        @Override
        public int getRowCount() {
            return dsHo.size();
        }

        @Override
        public int getColumnCount() {
            return TEN_COT.length;
        }

        @Override
        public String getColumnName(int cot) {
            return TEN_COT[cot];
        }

        @Override
        public Class<?> getColumnClass(int cot) {
            return cot == 0 ? Boolean.class : String.class;
        }

        @Override
        public boolean isCellEditable(int dong, int cot) {
            return cot == 0;
        }

        @Override
        public Object getValueAt(int dong, int cot) {
            HoChuaCo h = dsHo.get(dong);
            return switch (cot) {
                case 0  -> chon[dong];
                case 1  -> h.ho().getSoCanHo();
                case 2  -> h.ho().getTenChuHo() == null
                           ? "(chưa có chủ hộ)" : h.ho().getTenChuHo();
                case 3  -> CurrencyUtil.ngay(h.ho().getNgayLap());
                case 4  -> h.daCo() == null ? "chưa có"
                           : CurrencyUtil.tien(h.daCo().getSoTienPhaiNop());
                default -> CurrencyUtil.tien(h.soTien());
            };
        }

        @Override
        public void setValueAt(Object giaTri, int dong, int cot) {
            chon[dong] = (Boolean) giaTri;
            fireTableCellUpdated(dong, cot);
            capNhatTong();
        }
    }
}
