-- DEFERRED: do not run while any application, report, stored procedure, or integration reads/writes
-- ma_mau_sac_id or ma_kich_thuoc_id. Current application code still depends on both.
-- First migrate every caller, deploy that version, back up the database, and review dependencies.
-- Change the explicit gate below to 1 only after those checks are complete.
SET XACT_ABORT ON;
BEGIN TRANSACTION;

DECLARE @ConfirmNoLegacyCodeDependencies BIT = 0;
IF @ConfirmNoLegacyCodeDependencies <> 1
    THROW 51100, 'Drop blocked: confirm that every application and database caller has been migrated, then set the manual gate to 1.', 1;

IF COL_LENGTH(N'dbo.bien_the_san_pham', N'ma_mau_sac_id') IS NULL
   OR COL_LENGTH(N'dbo.bien_the_san_pham', N'ma_kich_thuoc_id') IS NULL
    THROW 51101, 'Expected legacy SKU columns were not found; no change was made.', 1;

IF NOT EXISTS (SELECT 1 FROM dbo.thuoc_tinh_bien_the WHERE ma_thuoc_tinh = 'mauSac')
   OR NOT EXISTS (SELECT 1 FROM dbo.thuoc_tinh_bien_the WHERE ma_thuoc_tinh = 'kichThuoc')
    THROW 51104, 'Drop blocked: dynamic legacy attribute definitions are missing.', 1;

IF EXISTS (
    SELECT 1
    FROM dbo.bien_the_san_pham bt
    JOIN dbo.thuoc_tinh_bien_the tt ON tt.ma_thuoc_tinh = 'mauSac'
    LEFT JOIN dbo.bien_the_san_pham_thuoc_tinh sku_attr
        ON sku_attr.ma_bien_the_id = bt.id AND sku_attr.ma_thuoc_tinh_id = tt.id
    LEFT JOIN dbo.mau_sac ms ON ms.id = bt.ma_mau_sac_id
    WHERE ms.id IS NULL OR sku_attr.id IS NULL OR sku_attr.gia_tri <> ms.ten_mau
)
    THROW 51102, 'Drop blocked: dynamic color values are missing or differ from legacy values.', 1;

IF EXISTS (
    SELECT 1
    FROM dbo.bien_the_san_pham bt
    JOIN dbo.thuoc_tinh_bien_the tt ON tt.ma_thuoc_tinh = 'kichThuoc'
    LEFT JOIN dbo.bien_the_san_pham_thuoc_tinh sku_attr
        ON sku_attr.ma_bien_the_id = bt.id AND sku_attr.ma_thuoc_tinh_id = tt.id
    LEFT JOIN dbo.kich_thuoc kt ON kt.id = bt.ma_kich_thuoc_id
    WHERE kt.id IS NULL OR sku_attr.id IS NULL OR sku_attr.gia_tri <> kt.ten_kich_thuoc
)
    THROW 51103, 'Drop blocked: dynamic size values are missing or differ from legacy values.', 1;

DECLARE @dropForeignKeys NVARCHAR(MAX) = N'';
SELECT @dropForeignKeys = @dropForeignKeys
    + N'ALTER TABLE ' + QUOTENAME(OBJECT_SCHEMA_NAME(fk.parent_object_id))
    + N'.' + QUOTENAME(OBJECT_NAME(fk.parent_object_id))
    + N' DROP CONSTRAINT ' + QUOTENAME(fk.name) + N';'
FROM sys.foreign_keys fk
WHERE fk.parent_object_id = OBJECT_ID(N'dbo.bien_the_san_pham')
  AND EXISTS (
      SELECT 1
      FROM sys.foreign_key_columns fkc
      JOIN sys.columns c ON c.object_id = fkc.parent_object_id AND c.column_id = fkc.parent_column_id
      WHERE fkc.constraint_object_id = fk.object_id
        AND c.name IN (N'ma_mau_sac_id', N'ma_kich_thuoc_id')
  );

IF @dropForeignKeys <> N'' EXEC sys.sp_executesql @dropForeignKeys;

ALTER TABLE dbo.bien_the_san_pham DROP COLUMN ma_mau_sac_id, ma_kich_thuoc_id;
COMMIT TRANSACTION;
