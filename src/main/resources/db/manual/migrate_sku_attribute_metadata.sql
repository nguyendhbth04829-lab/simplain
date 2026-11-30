-- Additive only: preserve SKU IDs, legacy color/size columns, images, and transaction references.
-- Run against the same database configured for the application. No legacy columns are dropped.
SET NOCOUNT ON;

IF OBJECT_ID(N'tempdb..#SkuAttributeMigrationFlags') IS NOT NULL
    DROP TABLE #SkuAttributeMigrationFlags;

CREATE TABLE #SkuAttributeMigrationFlags (
    added_attribute_kind BIT NOT NULL DEFAULT (0),
    added_required_flag BIT NOT NULL DEFAULT (0),
    added_image_flag BIT NOT NULL DEFAULT (0)
);
INSERT INTO #SkuAttributeMigrationFlags DEFAULT VALUES;

-- Keep schema changes in their own batch so SQL Server compiles later references
-- to the newly-added columns only after the ALTER statements have completed.
SET XACT_ABORT ON;
BEGIN TRY
    BEGIN TRANSACTION;

    IF OBJECT_ID(N'dbo.thuoc_tinh_bien_the', N'U') IS NULL
       OR OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh', N'U') IS NULL
       OR OBJECT_ID(N'dbo.bien_the_san_pham', N'U') IS NULL
       OR OBJECT_ID(N'dbo.mau_sac', N'U') IS NULL
       OR OBJECT_ID(N'dbo.kich_thuoc', N'U') IS NULL
        THROW 51000, 'Required product-attribute or legacy SKU tables are missing; run the existing attribute migration first.', 1;

    IF COL_LENGTH(N'dbo.bien_the_san_pham', N'ma_mau_sac_id') IS NULL
       OR COL_LENGTH(N'dbo.bien_the_san_pham', N'ma_kich_thuoc_id') IS NULL
        THROW 51005, 'Legacy color/size columns are missing; review the database schema before running this additive backfill.', 1;

    IF COL_LENGTH(N'dbo.thuoc_tinh_bien_the', N'loai_thuoc_tinh') IS NULL
    BEGIN
        ALTER TABLE dbo.thuoc_tinh_bien_the
            ADD loai_thuoc_tinh VARCHAR(40) NOT NULL
                CONSTRAINT DF_thuoc_tinh_bien_the_loai DEFAULT ('GENERAL') WITH VALUES;
        UPDATE #SkuAttributeMigrationFlags SET added_attribute_kind = 1;
    END
    ELSE
    BEGIN
        EXEC sys.sp_executesql N'UPDATE dbo.thuoc_tinh_bien_the SET loai_thuoc_tinh = ''GENERAL'' WHERE loai_thuoc_tinh IS NULL;';
        IF NOT EXISTS (
            SELECT 1 FROM sys.default_constraints dc
            JOIN sys.columns c ON c.object_id = dc.parent_object_id AND c.column_id = dc.parent_column_id
            WHERE dc.parent_object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the') AND c.name = N'loai_thuoc_tinh'
        )
            ALTER TABLE dbo.thuoc_tinh_bien_the
                ADD CONSTRAINT DF_thuoc_tinh_bien_the_loai DEFAULT ('GENERAL') FOR loai_thuoc_tinh;
        ALTER TABLE dbo.thuoc_tinh_bien_the ALTER COLUMN loai_thuoc_tinh VARCHAR(40) NOT NULL;
    END;

    IF COL_LENGTH(N'dbo.thuoc_tinh_bien_the', N'bat_buoc') IS NULL
    BEGIN
        ALTER TABLE dbo.thuoc_tinh_bien_the
            ADD bat_buoc BIT NOT NULL
                CONSTRAINT DF_thuoc_tinh_bien_the_bat_buoc DEFAULT (0) WITH VALUES;
        UPDATE #SkuAttributeMigrationFlags SET added_required_flag = 1;
    END
    ELSE
    BEGIN
        EXEC sys.sp_executesql N'UPDATE dbo.thuoc_tinh_bien_the SET bat_buoc = 0 WHERE bat_buoc IS NULL;';
        IF NOT EXISTS (
            SELECT 1 FROM sys.default_constraints dc
            JOIN sys.columns c ON c.object_id = dc.parent_object_id AND c.column_id = dc.parent_column_id
            WHERE dc.parent_object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the') AND c.name = N'bat_buoc'
        )
            ALTER TABLE dbo.thuoc_tinh_bien_the
                ADD CONSTRAINT DF_thuoc_tinh_bien_the_bat_buoc DEFAULT (0) FOR bat_buoc;
        ALTER TABLE dbo.thuoc_tinh_bien_the ALTER COLUMN bat_buoc BIT NOT NULL;
    END;

    IF COL_LENGTH(N'dbo.thuoc_tinh_bien_the', N'anh_huong_hinh_anh') IS NULL
    BEGIN
        ALTER TABLE dbo.thuoc_tinh_bien_the
            ADD anh_huong_hinh_anh BIT NOT NULL
                CONSTRAINT DF_thuoc_tinh_bien_the_anh_hinh DEFAULT (0) WITH VALUES;
        UPDATE #SkuAttributeMigrationFlags SET added_image_flag = 1;
    END
    ELSE
    BEGIN
        EXEC sys.sp_executesql N'UPDATE dbo.thuoc_tinh_bien_the SET anh_huong_hinh_anh = 0 WHERE anh_huong_hinh_anh IS NULL;';
        IF NOT EXISTS (
            SELECT 1 FROM sys.default_constraints dc
            JOIN sys.columns c ON c.object_id = dc.parent_object_id AND c.column_id = dc.parent_column_id
            WHERE dc.parent_object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the') AND c.name = N'anh_huong_hinh_anh'
        )
            ALTER TABLE dbo.thuoc_tinh_bien_the
                ADD CONSTRAINT DF_thuoc_tinh_bien_the_anh_hinh DEFAULT (0) FOR anh_huong_hinh_anh;
        ALTER TABLE dbo.thuoc_tinh_bien_the ALTER COLUMN anh_huong_hinh_anh BIT NOT NULL;
    END;

    IF COL_LENGTH(N'dbo.bien_the_san_pham_thuoc_tinh', N'ma_mau_hex') IS NULL
        ALTER TABLE dbo.bien_the_san_pham_thuoc_tinh ADD ma_mau_hex VARCHAR(9) NULL;

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
GO

SET XACT_ABORT ON;
BEGIN TRY
    BEGIN TRANSACTION;

    -- Keep legacy-backed attributes required while the old SKU columns remain in use.
    IF NOT EXISTS (SELECT 1 FROM dbo.thuoc_tinh_bien_the WHERE ma_thuoc_tinh = 'mauSac')
        INSERT INTO dbo.thuoc_tinh_bien_the
            (ma_thuoc_tinh, ten_thuoc_tinh, loai_thuoc_tinh, bat_buoc, anh_huong_hinh_anh, kich_hoat, thu_tu)
        VALUES ('mauSac', N'Màu', 'COLOR', 1, 1, 1, 10);

    IF NOT EXISTS (SELECT 1 FROM dbo.thuoc_tinh_bien_the WHERE ma_thuoc_tinh = 'kichThuoc')
        INSERT INTO dbo.thuoc_tinh_bien_the
            (ma_thuoc_tinh, ten_thuoc_tinh, loai_thuoc_tinh, bat_buoc, anh_huong_hinh_anh, kich_hoat, thu_tu)
        VALUES ('kichThuoc', N'Kích thước', 'SIZE', 1, 0, 1, 20);

    IF EXISTS (SELECT 1 FROM #SkuAttributeMigrationFlags WHERE added_attribute_kind = 1)
        UPDATE dbo.thuoc_tinh_bien_the SET loai_thuoc_tinh = 'COLOR' WHERE ma_thuoc_tinh = 'mauSac';
    IF EXISTS (SELECT 1 FROM #SkuAttributeMigrationFlags WHERE added_attribute_kind = 1)
        UPDATE dbo.thuoc_tinh_bien_the SET loai_thuoc_tinh = 'SIZE' WHERE ma_thuoc_tinh = 'kichThuoc';

    IF EXISTS (SELECT 1 FROM #SkuAttributeMigrationFlags WHERE added_required_flag = 1)
        UPDATE dbo.thuoc_tinh_bien_the SET bat_buoc = 1 WHERE ma_thuoc_tinh IN ('mauSac', 'kichThuoc');

    IF EXISTS (SELECT 1 FROM #SkuAttributeMigrationFlags WHERE added_image_flag = 1)
    BEGIN
        UPDATE dbo.thuoc_tinh_bien_the SET anh_huong_hinh_anh = 1 WHERE ma_thuoc_tinh = 'mauSac';
        UPDATE dbo.thuoc_tinh_bien_the SET anh_huong_hinh_anh = 0 WHERE ma_thuoc_tinh = 'kichThuoc';
    END;

    INSERT INTO dbo.bien_the_san_pham_thuoc_tinh (ma_bien_the_id, ma_thuoc_tinh_id, gia_tri, ma_mau_hex)
    SELECT bt.id, tt.id, ms.ten_mau,
           CASE WHEN LEFT(LTRIM(RTRIM(ms.ma_mau)), 1) = '#'
                      AND LEN(LTRIM(RTRIM(ms.ma_mau))) IN (4, 5, 7, 9)
                      AND SUBSTRING(LTRIM(RTRIM(ms.ma_mau)), 2, 8) NOT LIKE '%[^0-9A-Fa-f]%'
                THEN UPPER(LTRIM(RTRIM(ms.ma_mau))) ELSE NULL END
    FROM dbo.bien_the_san_pham bt
    JOIN dbo.mau_sac ms ON ms.id = bt.ma_mau_sac_id
    JOIN dbo.thuoc_tinh_bien_the tt ON tt.ma_thuoc_tinh = 'mauSac'
    WHERE NULLIF(LTRIM(RTRIM(ms.ten_mau)), N'') IS NOT NULL
      AND NOT EXISTS (
          SELECT 1 FROM dbo.bien_the_san_pham_thuoc_tinh x
          WHERE x.ma_bien_the_id = bt.id AND x.ma_thuoc_tinh_id = tt.id
      );

    -- Fill only missing color codes; never overwrite an SKU-specific value already entered.
    UPDATE sku_attr
    SET ma_mau_hex = CASE WHEN LEFT(LTRIM(RTRIM(ms.ma_mau)), 1) = '#'
                               AND LEN(LTRIM(RTRIM(ms.ma_mau))) IN (4, 5, 7, 9)
                               AND SUBSTRING(LTRIM(RTRIM(ms.ma_mau)), 2, 8) NOT LIKE '%[^0-9A-Fa-f]%'
                          THEN UPPER(LTRIM(RTRIM(ms.ma_mau))) ELSE NULL END
    FROM dbo.bien_the_san_pham_thuoc_tinh sku_attr
    JOIN dbo.thuoc_tinh_bien_the tt ON tt.id = sku_attr.ma_thuoc_tinh_id AND tt.ma_thuoc_tinh = 'mauSac'
    JOIN dbo.bien_the_san_pham bt ON bt.id = sku_attr.ma_bien_the_id
    JOIN dbo.mau_sac ms ON ms.id = bt.ma_mau_sac_id
    WHERE sku_attr.ma_mau_hex IS NULL;

    INSERT INTO dbo.bien_the_san_pham_thuoc_tinh (ma_bien_the_id, ma_thuoc_tinh_id, gia_tri)
    SELECT bt.id, tt.id, kt.ten_kich_thuoc
    FROM dbo.bien_the_san_pham bt
    JOIN dbo.kich_thuoc kt ON kt.id = bt.ma_kich_thuoc_id
    JOIN dbo.thuoc_tinh_bien_the tt ON tt.ma_thuoc_tinh = 'kichThuoc'
    WHERE NULLIF(LTRIM(RTRIM(kt.ten_kich_thuoc)), N'') IS NOT NULL
      AND NOT EXISTS (
          SELECT 1 FROM dbo.bien_the_san_pham_thuoc_tinh x
          WHERE x.ma_bien_the_id = bt.id AND x.ma_thuoc_tinh_id = tt.id
      );

    IF EXISTS (
        SELECT 1
        FROM dbo.bien_the_san_pham bt
        JOIN dbo.thuoc_tinh_bien_the tt ON tt.ma_thuoc_tinh IN ('mauSac', 'kichThuoc')
        LEFT JOIN dbo.bien_the_san_pham_thuoc_tinh sku_attr
            ON sku_attr.ma_bien_the_id = bt.id AND sku_attr.ma_thuoc_tinh_id = tt.id
        WHERE sku_attr.id IS NULL OR NULLIF(LTRIM(RTRIM(sku_attr.gia_tri)), N'') IS NULL
    )
        THROW 51001, 'Backfill check failed: at least one SKU is missing its legacy color/size attribute value.', 1;

    IF EXISTS (
        SELECT 1
        FROM dbo.bien_the_san_pham bt
        JOIN dbo.mau_sac ms ON ms.id = bt.ma_mau_sac_id
        JOIN dbo.thuoc_tinh_bien_the tt ON tt.ma_thuoc_tinh = 'mauSac'
        JOIN dbo.bien_the_san_pham_thuoc_tinh sku_attr
            ON sku_attr.ma_bien_the_id = bt.id AND sku_attr.ma_thuoc_tinh_id = tt.id
        WHERE sku_attr.gia_tri <> ms.ten_mau
    )
        THROW 51003, 'Backfill check failed: an existing dynamic color value differs from its legacy value; review before retrying.', 1;

    IF EXISTS (
        SELECT 1
        FROM dbo.bien_the_san_pham bt
        JOIN dbo.kich_thuoc kt ON kt.id = bt.ma_kich_thuoc_id
        JOIN dbo.thuoc_tinh_bien_the tt ON tt.ma_thuoc_tinh = 'kichThuoc'
        JOIN dbo.bien_the_san_pham_thuoc_tinh sku_attr
            ON sku_attr.ma_bien_the_id = bt.id AND sku_attr.ma_thuoc_tinh_id = tt.id
        WHERE sku_attr.gia_tri <> kt.ten_kich_thuoc
    )
        THROW 51004, 'Backfill check failed: an existing dynamic size value differs from its legacy value; review before retrying.', 1;

    IF EXISTS (
        SELECT 1 FROM dbo.bien_the_san_pham_thuoc_tinh
        WHERE NULLIF(LTRIM(RTRIM(ma_mau_hex)), '') IS NOT NULL
          AND NOT (
              LEFT(LTRIM(RTRIM(ma_mau_hex)), 1) = '#'
              AND LEN(LTRIM(RTRIM(ma_mau_hex))) IN (4, 5, 7, 9)
              AND SUBSTRING(LTRIM(RTRIM(ma_mau_hex)), 2, 8) NOT LIKE '%[^0-9A-Fa-f]%'
          )
    )
        THROW 51002, 'Backfill check failed: ma_mau_hex contains an invalid hex color.', 1;

    SELECT COUNT_BIG(*) AS sku_count,
           SUM(CASE WHEN mau.id IS NOT NULL AND NULLIF(LTRIM(RTRIM(mau.gia_tri)), N'') IS NOT NULL THEN CONVERT(BIGINT, 1) ELSE 0 END) AS sku_with_color_value,
           SUM(CASE WHEN size_attr.id IS NOT NULL AND NULLIF(LTRIM(RTRIM(size_attr.gia_tri)), N'') IS NOT NULL THEN CONVERT(BIGINT, 1) ELSE 0 END) AS sku_with_size_value,
           SUM(CASE WHEN mau.ma_mau_hex IS NOT NULL THEN CONVERT(BIGINT, 1) ELSE 0 END) AS sku_with_color_hex
    FROM dbo.bien_the_san_pham bt
    LEFT JOIN dbo.thuoc_tinh_bien_the colorType ON colorType.ma_thuoc_tinh = 'mauSac'
    LEFT JOIN dbo.bien_the_san_pham_thuoc_tinh mau ON mau.ma_bien_the_id = bt.id AND mau.ma_thuoc_tinh_id = colorType.id
    LEFT JOIN dbo.thuoc_tinh_bien_the sizeType ON sizeType.ma_thuoc_tinh = 'kichThuoc'
    LEFT JOIN dbo.bien_the_san_pham_thuoc_tinh size_attr ON size_attr.ma_bien_the_id = bt.id AND size_attr.ma_thuoc_tinh_id = sizeType.id;

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

DROP TABLE #SkuAttributeMigrationFlags;
GO
