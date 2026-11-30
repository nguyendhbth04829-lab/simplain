-- Additive only: attribute values belong to definitions and are not linked to SKU rows.
SET NOCOUNT ON;
SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    IF OBJECT_ID(N'dbo.thuoc_tinh_bien_the', N'U') IS NULL
        THROW 51010, 'Required table dbo.thuoc_tinh_bien_the is missing.', 1;

    IF OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri', N'U') IS NULL
    BEGIN
        CREATE TABLE dbo.thuoc_tinh_bien_the_gia_tri (
            id BIGINT IDENTITY(1,1) NOT NULL
                CONSTRAINT PK_thuoc_tinh_bien_the_gia_tri PRIMARY KEY,
            thuoc_tinh_bien_the_id BIGINT NOT NULL,
            gia_tri NVARCHAR(120) NOT NULL,
            gia_tri_chuan NVARCHAR(120) NOT NULL,
            ma_mau_hex VARCHAR(9) NULL,
            thu_tu INT NOT NULL
                CONSTRAINT DF_thuoc_tinh_bien_the_gia_tri_thu_tu DEFAULT (0),
            kich_hoat BIT NOT NULL
                CONSTRAINT DF_thuoc_tinh_bien_the_gia_tri_kich_hoat DEFAULT (1),
            CONSTRAINT FK_thuoc_tinh_bien_the_gia_tri_thuoc_tinh
                FOREIGN KEY (thuoc_tinh_bien_the_id)
                REFERENCES dbo.thuoc_tinh_bien_the(id),
            CONSTRAINT UQ_thuoc_tinh_bien_the_gia_tri_chuan
                UNIQUE (thuoc_tinh_bien_the_id, gia_tri_chuan),
            CONSTRAINT CK_thuoc_tinh_bien_the_gia_tri_thu_tu CHECK (thu_tu >= 0),
            CONSTRAINT CK_thuoc_tinh_bien_the_gia_tri_ma_mau_hex CHECK (
                ma_mau_hex IS NULL OR (
                    LEFT(ma_mau_hex, 1) = '#'
                    AND LEN(ma_mau_hex) IN (4, 5, 7, 9)
                    AND SUBSTRING(ma_mau_hex, 2, 8) NOT LIKE '%[^0-9A-Fa-f]%'
                )
            )
        );
    END;

    IF COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'thuoc_tinh_bien_the_id') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'gia_tri') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'gia_tri_chuan') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'ma_mau_hex') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'thu_tu') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'kich_hoat') IS NULL
        THROW 51011, 'The existing value table is incomplete; review it before applying this migration.', 1;

    IF NOT EXISTS (
        SELECT 1
        FROM sys.foreign_key_columns fkc
        WHERE fkc.parent_object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          AND fkc.parent_column_id = COLUMNPROPERTY(
              OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri'), N'thuoc_tinh_bien_the_id', 'ColumnId')
          AND fkc.referenced_object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the')
          AND fkc.referenced_column_id = COLUMNPROPERTY(
              OBJECT_ID(N'dbo.thuoc_tinh_bien_the'), N'id', 'ColumnId')
    )
        ALTER TABLE dbo.thuoc_tinh_bien_the_gia_tri
            ADD CONSTRAINT FK_thuoc_tinh_bien_the_gia_tri_thuoc_tinh
                FOREIGN KEY (thuoc_tinh_bien_the_id)
                REFERENCES dbo.thuoc_tinh_bien_the(id);

    IF NOT EXISTS (
        SELECT 1
        FROM sys.indexes i
        WHERE i.object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          AND i.is_unique = 1
          AND EXISTS (
              SELECT 1 FROM sys.index_columns ic
              JOIN sys.columns c ON c.object_id = ic.object_id AND c.column_id = ic.column_id
              WHERE ic.object_id = i.object_id AND ic.index_id = i.index_id
                AND ic.key_ordinal = 1 AND c.name = N'thuoc_tinh_bien_the_id'
          )
          AND EXISTS (
              SELECT 1 FROM sys.index_columns ic
              JOIN sys.columns c ON c.object_id = ic.object_id AND c.column_id = ic.column_id
              WHERE ic.object_id = i.object_id AND ic.index_id = i.index_id
                AND ic.key_ordinal = 2 AND c.name = N'gia_tri_chuan'
          )
          AND NOT EXISTS (
              SELECT 1 FROM sys.index_columns ic
              WHERE ic.object_id = i.object_id AND ic.index_id = i.index_id
                AND ic.key_ordinal > 2
          )
    )
        ALTER TABLE dbo.thuoc_tinh_bien_the_gia_tri
            ADD CONSTRAINT UQ_thuoc_tinh_bien_the_gia_tri_chuan
                UNIQUE (thuoc_tinh_bien_the_id, gia_tri_chuan);

    IF NOT EXISTS (
        SELECT 1 FROM sys.default_constraints dc
        JOIN sys.columns c ON c.object_id = dc.parent_object_id AND c.column_id = dc.parent_column_id
        WHERE dc.parent_object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri') AND c.name = N'thu_tu'
    )
        ALTER TABLE dbo.thuoc_tinh_bien_the_gia_tri
            ADD CONSTRAINT DF_thuoc_tinh_bien_the_gia_tri_thu_tu DEFAULT (0) FOR thu_tu;

    IF NOT EXISTS (
        SELECT 1 FROM sys.default_constraints dc
        JOIN sys.columns c ON c.object_id = dc.parent_object_id AND c.column_id = dc.parent_column_id
        WHERE dc.parent_object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri') AND c.name = N'kich_hoat'
    )
        ALTER TABLE dbo.thuoc_tinh_bien_the_gia_tri
            ADD CONSTRAINT DF_thuoc_tinh_bien_the_gia_tri_kich_hoat DEFAULT (1) FOR kich_hoat;

    IF NOT EXISTS (
        SELECT 1 FROM sys.check_constraints
        WHERE parent_object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          AND name = N'CK_thuoc_tinh_bien_the_gia_tri_thu_tu'
    )
        ALTER TABLE dbo.thuoc_tinh_bien_the_gia_tri
            ADD CONSTRAINT CK_thuoc_tinh_bien_the_gia_tri_thu_tu CHECK (thu_tu >= 0);

    IF NOT EXISTS (
        SELECT 1 FROM sys.check_constraints
        WHERE parent_object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          AND name = N'CK_thuoc_tinh_bien_the_gia_tri_ma_mau_hex'
    )
        ALTER TABLE dbo.thuoc_tinh_bien_the_gia_tri
            ADD CONSTRAINT CK_thuoc_tinh_bien_the_gia_tri_ma_mau_hex CHECK (
                ma_mau_hex IS NULL OR (
                    LEFT(ma_mau_hex, 1) = '#'
                    AND LEN(ma_mau_hex) IN (4, 5, 7, 9)
                    AND SUBSTRING(ma_mau_hex, 2, 8) NOT LIKE '%[^0-9A-Fa-f]%'
                )
            );

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

SELECT OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri', N'U') AS value_table_id,
       COUNT_BIG(*) AS value_count
FROM dbo.thuoc_tinh_bien_the_gia_tri;
