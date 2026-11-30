-- Additive, idempotent SKU identity key and uniqueness index.
-- Run after migrate_sku_attribute_value_link.sql; this script is intentionally not automatic.
SET NOCOUNT ON;
SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    IF DB_NAME() <> N'Simpl4'
        THROW 51200, 'This migration is intended for the Simpl4 database only.', 1;

    IF OBJECT_ID(N'dbo.bien_the_san_pham', N'U') IS NULL
       OR OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh', N'U') IS NULL
       OR OBJECT_ID(N'dbo.thuoc_tinh_bien_the', N'U') IS NULL
       OR OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri', N'U') IS NULL
        THROW 51201, 'A required SKU attribute or catalog table is missing.', 1;

    IF COL_LENGTH(N'dbo.bien_the_san_pham', N'ma_san_pham_id') IS NULL
       OR COL_LENGTH(N'dbo.bien_the_san_pham_thuoc_tinh', N'ma_bien_the_id') IS NULL
       OR COL_LENGTH(N'dbo.bien_the_san_pham_thuoc_tinh', N'ma_thuoc_tinh_id') IS NULL
       OR COL_LENGTH(N'dbo.bien_the_san_pham_thuoc_tinh', N'thuoc_tinh_bien_the_gia_tri_id') IS NULL
        THROW 51202, 'The SKU identity source columns are incomplete; apply the attribute-link migration first.', 1;

    IF COL_LENGTH(N'dbo.bien_the_san_pham', N'sku_identity_key') IS NULL
        ALTER TABLE dbo.bien_the_san_pham ADD sku_identity_key VARCHAR(64) NULL;
    ELSE IF NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.bien_the_san_pham')
          AND name = N'sku_identity_key'
          AND system_type_id = 167
          AND max_length = 64
          AND is_nullable = 1
    )
        THROW 51203, 'The existing sku_identity_key column is not nullable VARCHAR(64).', 1;

    IF (SELECT COUNT(*) FROM dbo.thuoc_tinh_bien_the
        WHERE ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 = 'mauSac') <> 1
       OR (SELECT COUNT(*) FROM dbo.thuoc_tinh_bien_the
        WHERE ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 = 'kichThuoc') <> 1
        THROW 51204, 'Expected exactly one mauSac and one kichThuoc attribute definition.', 1;

    DECLARE @ColorAttributeId BIGINT = (
        SELECT id FROM dbo.thuoc_tinh_bien_the
        WHERE ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 = 'mauSac'
    );
    DECLARE @SizeAttributeId BIGINT = (
        SELECT id FROM dbo.thuoc_tinh_bien_the
        WHERE ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 = 'kichThuoc'
    );

    IF EXISTS (
        SELECT bt.id
        FROM dbo.bien_the_san_pham bt
        LEFT JOIN dbo.bien_the_san_pham_thuoc_tinh color_attr
            ON color_attr.ma_bien_the_id = bt.id AND color_attr.ma_thuoc_tinh_id = @ColorAttributeId
        LEFT JOIN dbo.bien_the_san_pham_thuoc_tinh size_attr
            ON size_attr.ma_bien_the_id = bt.id AND size_attr.ma_thuoc_tinh_id = @SizeAttributeId
        WHERE bt.ma_san_pham_id IS NULL
           OR color_attr.id IS NULL OR color_attr.thuoc_tinh_bien_the_gia_tri_id IS NULL
           OR size_attr.id IS NULL OR size_attr.thuoc_tinh_bien_the_gia_tri_id IS NULL
    )
        THROW 51205, 'Every SKU needs linked catalog values for legacy color and size before identity backfill.', 1;

    IF EXISTS (
        SELECT 1
        FROM dbo.bien_the_san_pham_thuoc_tinh sku_attr
        LEFT JOIN dbo.thuoc_tinh_bien_the_gia_tri value
            ON value.id = sku_attr.thuoc_tinh_bien_the_gia_tri_id
        WHERE sku_attr.thuoc_tinh_bien_the_gia_tri_id IS NULL
           OR value.id IS NULL
           OR value.thuoc_tinh_bien_the_id <> sku_attr.ma_thuoc_tinh_id
    )
        THROW 51206, 'A selected SKU attribute has no matching catalog value link; resolve it before backfill.', 1;

    IF EXISTS (
        SELECT ma_bien_the_id, ma_thuoc_tinh_id
        FROM dbo.bien_the_san_pham_thuoc_tinh
        GROUP BY ma_bien_the_id, ma_thuoc_tinh_id
        HAVING COUNT_BIG(*) > 1
    )
        THROW 51209, 'A SKU has multiple values for one attribute; resolve it before identity backfill.', 1;

    CREATE TABLE #SkuIdentity (
        sku_id BIGINT NOT NULL PRIMARY KEY,
        canonical_identity VARCHAR(MAX) NOT NULL
    );

    INSERT INTO #SkuIdentity (sku_id, canonical_identity)
    SELECT bt.id,
           CONVERT(VARCHAR(MAX), 'P:') + CONVERT(VARCHAR(20), bt.ma_san_pham_id)
           + COALESCE((
               SELECT '|A:' + CONVERT(VARCHAR(20), definition.id)
                      + '=V:' + CONVERT(VARCHAR(20), sku_attr.thuoc_tinh_bien_the_gia_tri_id)
               FROM dbo.bien_the_san_pham_thuoc_tinh sku_attr
               JOIN dbo.thuoc_tinh_bien_the definition
                   ON definition.id = sku_attr.ma_thuoc_tinh_id
               WHERE sku_attr.ma_bien_the_id = bt.id
               ORDER BY definition.id
               FOR XML PATH(''), TYPE
           ).value('.', 'VARCHAR(MAX)'), '')
    FROM dbo.bien_the_san_pham bt;

    UPDATE bt
    SET sku_identity_key = LOWER(CONVERT(VARCHAR(64),
        HASHBYTES('SHA2_256', identity_data.canonical_identity), 2))
    FROM dbo.bien_the_san_pham bt
    JOIN #SkuIdentity identity_data ON identity_data.sku_id = bt.id;

    IF EXISTS (
        SELECT sku_identity_key
        FROM dbo.bien_the_san_pham
        GROUP BY sku_identity_key
        HAVING COUNT_BIG(*) > 1
    )
        THROW 51207, 'Duplicate SKU identities exist; review the affected variants before adding the unique index.', 1;

    IF EXISTS (
        SELECT 1 FROM sys.indexes i
        WHERE i.object_id = OBJECT_ID(N'dbo.bien_the_san_pham')
          AND i.name = N'UX_bien_the_san_pham_sku_identity_key'
          AND (
              i.is_unique <> 1 OR i.has_filter <> 1 OR i.type <> 2
              OR (SELECT COUNT(*) FROM sys.index_columns ic
                  WHERE ic.object_id = i.object_id AND ic.index_id = i.index_id
                    AND ic.key_ordinal > 0) <> 1
              OR NOT EXISTS (
                  SELECT 1 FROM sys.index_columns ic
                  JOIN sys.columns c ON c.object_id = ic.object_id AND c.column_id = ic.column_id
                  WHERE ic.object_id = i.object_id AND ic.index_id = i.index_id
                    AND ic.key_ordinal = 1 AND c.name = N'sku_identity_key'
              )
          )
    )
        THROW 51208, 'The intended SKU identity index name is already used by an incompatible index.', 1;

    IF NOT EXISTS (
        SELECT 1 FROM sys.indexes
        WHERE object_id = OBJECT_ID(N'dbo.bien_the_san_pham')
          AND name = N'UX_bien_the_san_pham_sku_identity_key'
    )
        CREATE UNIQUE INDEX UX_bien_the_san_pham_sku_identity_key
            ON dbo.bien_the_san_pham (sku_identity_key)
            WHERE sku_identity_key IS NOT NULL;

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

SELECT COUNT_BIG(*) AS sku_count,
       COUNT_BIG(sku_identity_key) AS sku_with_identity_key
FROM dbo.bien_the_san_pham;
