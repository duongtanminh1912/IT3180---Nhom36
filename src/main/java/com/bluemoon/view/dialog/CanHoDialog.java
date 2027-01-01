package com.bluemoon.view.dialog;

import com.bluemoon.model.CanHo;
import com.bluemoon.util.CurrencyUtil;
import com.bluemoon.view.Form;
import com.bluemoon.view.UiUtil;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;
import java.util.List;

/** Hop thoai them can ho vat ly moi (chua co ho nao o) hoac sua can da co. */
public class CanHoDialog extends JDialog {

    private static final String[] MA_LOAI = {CanHo.CAN_HO, CanHo.KIOT, CanHo.PENTHOUSE};

    /** Chon can de sua, chi co khi mo o che do sua. */
    private final JComboBox<CanHo> cbCanHo = new JComboBox<>();
    private final JTextField txtSoCanHo = new JTextField(10);
    private final JSpinner spTang = new JSpinner(new SpinnerNumberModel(1, 1, 30, 1));
    private final JTextField txtDienTich = new JTextField(10);
    private final JComboBox<String> cbLoai =
            new JComboBox<>(new String[]{"Căn hộ", "Kiot", "Penthouse"});

    private final CanHo canHo = new CanHo();
    private boolean daLuu = false;

    /** Them can ho moi. */
    public CanHoDialog(Window cha) {
        this(cha, "Thêm căn hộ", List.of(), 0);
    }

    /**
     * Sua can ho da co (BUG-40).
     *
     * @param dsCanHo moi can ho, ke ca can dang trong
     * @param canHoId can duoc chon san, 0 neu khong co
     */
    public CanHoDialog(Window cha, List<CanHo> dsCanHo, int canHoId) {
        this(cha, "Sửa căn hộ", dsCanHo, canHoId);
    }

    private CanHoDialog(Window cha, String tieuDe, List<CanHo> dsCanHo, int canHoId) {
        super(cha, tieuDe, ModalityType.APPLICATION_MODAL);
        boolean dangSua = !dsCanHo.isEmpty();

        Form form = new Form();
        if (dangSua) {
            form.them("Căn cần sửa:", cbCanHo);
        }
        form.them("Số căn hộ:", txtSoCanHo);
        form.themGoiY("Ví dụ 1802, K102");
        form.them("Tầng:", spTang);
        form.them("Diện tích (m²):", txtDienTich);
        form.themGoiY("Dùng dấu phẩy cho phần lẻ, ví dụ 75,5");
        form.them("Loại:", cbLoai);
        if (dangSua) {
            form.themGoiY("Diện tích mới tính cho khoản thu tạo sau này, công nợ đã có giữ nguyên");
            cbCanHo.addActionListener(e -> napDuLieu());
            for (CanHo ch : dsCanHo) {
                cbCanHo.addItem(ch);
                if (ch.getId() == canHoId) {
                    cbCanHo.setSelectedItem(ch);
                }
            }
        }

        JButton btnLuu = UiUtil.nutChinh("Lưu");
        JButton btnHuy = UiUtil.nut("Huỷ");
        btnLuu.addActionListener(e -> luu());
        btnHuy.addActionListener(e -> dispose());

        setLayout(new BorderLayout());
        add(form, BorderLayout.CENTER);
        add(Form.thanhNut(btnLuu, btnHuy), BorderLayout.SOUTH);

        pack();
        setLocationRelativeTo(cha);
        getRootPane().setDefaultButton(btnLuu);
    }

    /** Dien cac o theo can dang chon de sua. */
    private void napDuLieu() {
        CanHo ch = (CanHo) cbCanHo.getSelectedItem();
        txtSoCanHo.setText(ch.getSoCanHo());
        spTang.setValue(ch.getTang());
        txtDienTich.setText(ch.getDienTich().stripTrailingZeros()
                .toPlainString().replace('.', ','));
        cbLoai.setSelectedIndex(Arrays.asList(MA_LOAI).indexOf(ch.getLoai()));
    }

    private void luu() {
        try {
            // Ghi vao doi tuong rieng, khong dong vao can trong danh sach chon
            CanHo dangChon = (CanHo) cbCanHo.getSelectedItem();
            if (dangChon != null) {
                canHo.setId(dangChon.getId());
            }
            canHo.setSoCanHo(txtSoCanHo.getText().trim());
            canHo.setTang((Integer) spTang.getValue());
            canHo.setDienTich(CurrencyUtil.docDienTich(txtDienTich.getText()));
            canHo.setLoai(MA_LOAI[cbLoai.getSelectedIndex()]);
            daLuu = true;
            dispose();
        } catch (RuntimeException ex) {
            UiUtil.canhBao(this, ex.getMessage());
        }
    }

    public boolean daLuu() {
        return daLuu;
    }

    public CanHo getCanHo() {
        return canHo;
    }
}
