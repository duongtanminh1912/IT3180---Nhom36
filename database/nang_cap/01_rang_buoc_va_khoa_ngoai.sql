-- =====================================================================
--  BlueMoon - Nang cap CSDL DANG CO DU LIEU len cau truc moi
--
--  Khi nao can chay: CSDL bluemoon duoc tao tu ban 01_schema.sql cu va
--  ban muon giu du lieu. Cai moi tu dau thi KHONG can chay file nay.
--
--  File nay khong xoa bang nao (khac voi 01_schema.sql, von xoa ca CSDL).
--  Hay sao luu truoc, roi chay dung MOT lan:
--      mysqldump -u root -p bluemoon > bluemoon_sao_luu.sql
--      mysql -u root -p < database/nang_cap/01_rang_buoc_va_khoa_ngoai.sql
--
--  Noi dung:
--    1. Nam khoa ngoai CASCADE -> RESTRICT: xoa ho hoac nhan khau khong con
--       keo theo hoa don, xe, tam tru, tam vang, bien dong.
--    2. Sau rang buoc CHECK cho so tien va ngay thang.
-- =====================================================================

USE bluemoon;
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------
-- Chot chan: INSERT vao bang tam nay bi CHECK tu choi thi mysql dung lai
-- ngay, luc do CSDL CHUA bi thay doi gi.
-- ---------------------------------------------------------------------
CREATE TEMPORARY TABLE chot_chan (
  lan_nang_cap_truoc INT NOT NULL DEFAULT 0,
  so_dong_vi_pham    INT NOT NULL DEFAULT 0,
  CONSTRAINT csdl_nay_da_nang_cap_roi CHECK (lan_nang_cap_truoc = 0),
  CONSTRAINT con_du_lieu_vi_pham      CHECK (so_dong_vi_pham = 0)
);

INSERT INTO chot_chan (lan_nang_cap_truoc)
SELECT COUNT(*) FROM information_schema.table_constraints
 WHERE constraint_schema = 'bluemoon' AND constraint_name = 'chk_hoadon_tien';

-- ---------------------------------------------------------------------
-- Tim nhung dong trai voi rang buoc moi. Neu phan nay in ra dong nao thi
-- sua dong do truoc, roi chay lai file tu dau.
-- ---------------------------------------------------------------------
CREATE TEMPORARY TABLE vi_pham (can_sua_truoc_khi_nang_cap VARCHAR(255));

INSERT INTO vi_pham
SELECT CONCAT('phai_thu id ', id, ': da nop ', so_tien_da_nop,
              ', phai nop ', so_tien_phai_nop)
  FROM phai_thu
 WHERE so_tien_da_nop < 0 OR so_tien_da_nop > so_tien_phai_nop;

INSERT INTO vi_pham
SELECT CONCAT('khoan_thu id ', id, ': don gia ', don_gia)
  FROM khoan_thu WHERE don_gia < 0;

INSERT INTO vi_pham
SELECT CONCAT('khoan_thu id ', id, ': han nop ', han_nop,
              ' truoc ngay bat dau ', ngay_bat_dau)
  FROM khoan_thu WHERE han_nop < ngay_bat_dau;

INSERT INTO vi_pham
SELECT CONCAT('phuong_tien id ', id, ': ngay ngung ', ngay_ngung,
              ' truoc ngay dang ky ', ngay_dang_ky)
  FROM phuong_tien WHERE ngay_ngung < ngay_dang_ky;

INSERT INTO vi_pham
SELECT CONCAT('hoa_don_dich_vu id ', id, ': so tien ', so_tien)
  FROM hoa_don_dich_vu WHERE so_tien <= 0;

SELECT can_sua_truoc_khi_nang_cap FROM vi_pham;

INSERT INTO chot_chan (so_dong_vi_pham) SELECT COUNT(*) FROM vi_pham;

-- ---------------------------------------------------------------------
-- Sua mot dong sai trong du lieu mau cu: sinh vien di hoc xa bi ghi
-- "Chuyen di" trong khi trang thai la Tam vang. Chi dung toi dong mau do.
-- ---------------------------------------------------------------------
DELETE bd FROM bien_dong_nhan_khau bd
  JOIN nhan_khau nk ON nk.id = bd.nhan_khau_id
 WHERE nk.cccd = '001003007890' AND nk.trang_thai = 'TAM_VANG'
   AND bd.loai_bien_dong = 'CHUYEN_DI' AND bd.ngay_bien_dong = '2025-09-01';

UPDATE tam_vang tv
  JOIN nhan_khau nk ON nk.id = tv.nhan_khau_id
   SET tv.den_ngay = '2029-06-30'
 WHERE nk.cccd = '001003007890' AND nk.trang_thai = 'TAM_VANG'
   AND tv.tu_ngay = '2025-09-01' AND tv.den_ngay = '2026-06-30';

-- ---------------------------------------------------------------------
-- 1. Khoa ngoai: con lich su thi khong xoa duoc dong goc
-- ---------------------------------------------------------------------
ALTER TABLE bien_dong_nhan_khau DROP FOREIGN KEY fk_biendong_nhankhau;
ALTER TABLE bien_dong_nhan_khau
  ADD CONSTRAINT fk_biendong_nhankhau FOREIGN KEY (nhan_khau_id)
      REFERENCES nhan_khau(id) ON DELETE RESTRICT;

ALTER TABLE tam_tru DROP FOREIGN KEY fk_tamtru_hokhau;
ALTER TABLE tam_tru
  ADD CONSTRAINT fk_tamtru_hokhau FOREIGN KEY (ho_khau_id)
      REFERENCES ho_khau(id) ON DELETE RESTRICT;

ALTER TABLE tam_vang DROP FOREIGN KEY fk_tamvang_nhankhau;
ALTER TABLE tam_vang
  ADD CONSTRAINT fk_tamvang_nhankhau FOREIGN KEY (nhan_khau_id)
      REFERENCES nhan_khau(id) ON DELETE RESTRICT;

ALTER TABLE phuong_tien DROP FOREIGN KEY fk_phuongtien_hokhau;
ALTER TABLE phuong_tien
  ADD CONSTRAINT fk_phuongtien_hokhau FOREIGN KEY (ho_khau_id)
      REFERENCES ho_khau(id) ON DELETE RESTRICT;

ALTER TABLE hoa_don_dich_vu DROP FOREIGN KEY fk_hoadon_hokhau;
ALTER TABLE hoa_don_dich_vu
  ADD CONSTRAINT fk_hoadon_hokhau FOREIGN KEY (ho_khau_id)
      REFERENCES ho_khau(id) ON DELETE RESTRICT;

-- ---------------------------------------------------------------------
-- 2. Rang buoc CHECK
-- ---------------------------------------------------------------------
ALTER TABLE khoan_thu
  ADD CONSTRAINT chk_khoanthu_dongia CHECK (don_gia >= 0),
  ADD CONSTRAINT chk_khoanthu_hannop CHECK (han_nop >= ngay_bat_dau);

ALTER TABLE phai_thu
  ADD CONSTRAINT chk_phaithu_danop
      CHECK (so_tien_da_nop BETWEEN 0 AND so_tien_phai_nop);

ALTER TABLE phuong_tien
  ADD CONSTRAINT chk_phuongtien_ngay
      CHECK (ngay_ngung IS NULL OR ngay_ngung >= ngay_dang_ky);

-- De cuoi cung: co rang buoc nay nghia la da nang cap xong.
ALTER TABLE hoa_don_dich_vu
  ADD CONSTRAINT chk_hoadon_tien CHECK (so_tien > 0);

SELECT 'Da nang cap xong CSDL bluemoon' AS ket_qua;
