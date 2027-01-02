-- =====================================================================
--  BlueMoon - Nang cap CSDL DANG CO DU LIEU, buoc 2
--
--  Khi nao can chay: CSDL bluemoon duoc tao truoc ban nay va ban muon giu du
--  lieu. Cai moi tu dau bang 01_schema.sql thi KHONG can chay file nay.
--
--  File nay khong xoa hay sua dong du lieu nao. Sao luu truoc, roi chay dung
--  MOT lan; chay lan hai MySQL bao "Can't DROP" va khong doi gi:
--      mysql -u root -p < database/nang_cap/02_chu_ho_cu.sql
--
--  Noi dung: mot nguoi chi lam chu MOT ho DANG O. Truoc day tinh ca ho da
--  chuyen di, nen chu ho cu quay lai khong lam chu ho moi duoc.
-- =====================================================================

USE bluemoon;

ALTER TABLE ho_khau
  ADD INDEX idx_hokhau_chuho (chu_ho_id),
  DROP INDEX uq_hokhau_chuho,
  ADD UNIQUE INDEX uq_hokhau_chuho_dang_o
      ((CASE WHEN trang_thai = 'DANG_O' THEN chu_ho_id END));
