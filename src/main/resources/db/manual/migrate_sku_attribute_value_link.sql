-- Additive link from legacy SKU attribute snapshots to the attribute-value catalog.
SET NOCOUNT ON;
SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    IF DB_NAME() <> N'Simpl4'
        THROW 51100, 'This migration is intended for the Simpl4 database only.', 1;

    IF OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh', N'U') IS NULL
       OR OBJECT_ID(N'dbo.thuoc_tinh_bien_the', N'U') IS NULL
       OR OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri', N'U') IS NULL
        THROW 51101, 'A required SKU attribute or catalog table is missing.', 1;

    IF COL_LENGTH(N'dbo.bien_the_san_pham_thuoc_tinh', N'id') IS NULL
       OR COL_LENGTH(N'dbo.bien_the_san_pham_thuoc_tinh', N'ma_thuoc_tinh_id') IS NULL
       OR COL_LENGTH(N'dbo.bien_the_san_pham_thuoc_tinh', N'gia_tri') IS NULL
       OR COL_LENGTH(N'dbo.bien_the_san_pham_thuoc_tinh', N'ma_mau_hex') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the', N'id') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the', N'ma_thuoc_tinh') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'id') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'thuoc_tinh_bien_the_id') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'gia_tri') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'gia_tri_chuan') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'ma_mau_hex') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'thu_tu') IS NULL
       OR COL_LENGTH(N'dbo.thuoc_tinh_bien_the_gia_tri', N'kich_hoat') IS NULL
        THROW 51102, 'The existing SKU attribute or catalog schema is incomplete.', 1;

    IF NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh')
          AND name = N'id' AND system_type_id = 127 AND is_nullable = 0
    )
       OR NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh')
          AND name = N'ma_thuoc_tinh_id' AND system_type_id = 127 AND is_nullable = 0
    )
       OR NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh')
          AND name = N'gia_tri' AND system_type_id = 231 AND is_nullable = 0
    )
       OR NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh')
          AND name = N'ma_mau_hex' AND system_type_id = 167
    )
       OR NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the')
          AND name = N'id' AND system_type_id = 127 AND is_nullable = 0
    )
       OR NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the')
          AND name = N'ma_thuoc_tinh'
    )
       OR NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          AND name = N'id' AND system_type_id = 127 AND is_nullable = 0
    )
       OR NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          AND name = N'thuoc_tinh_bien_the_id' AND system_type_id = 127 AND is_nullable = 0
    )
       OR NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          AND name = N'gia_tri' AND system_type_id = 231 AND is_nullable = 0 AND max_length >= 240
    )
       OR NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          AND name = N'gia_tri_chuan' AND system_type_id = 231 AND is_nullable = 0 AND max_length >= 240
    )
       OR NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          AND name = N'ma_mau_hex' AND system_type_id = 167
    )
        THROW 51103, 'The existing SKU attribute or catalog column types are incompatible.', 1;

    IF NOT EXISTS (
        SELECT 1
        FROM sys.indexes i
        WHERE i.object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          AND i.is_unique = 1
          AND i.is_disabled = 0
          AND i.has_filter = 0
          AND (
              SELECT COUNT(*) FROM sys.index_columns ic
              WHERE ic.object_id = i.object_id AND ic.index_id = i.index_id
                AND ic.key_ordinal > 0
          ) = 2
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
    )
        THROW 51104, 'The catalog is missing its unique (attribute, canonical value) key.', 1;

    IF COL_LENGTH(N'dbo.bien_the_san_pham_thuoc_tinh', N'thuoc_tinh_bien_the_gia_tri_id') IS NULL
        ALTER TABLE dbo.bien_the_san_pham_thuoc_tinh
            ADD thuoc_tinh_bien_the_gia_tri_id BIGINT NULL;
    ELSE IF NOT EXISTS (
        SELECT 1 FROM sys.columns
        WHERE object_id = OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh')
          AND name = N'thuoc_tinh_bien_the_gia_tri_id'
          AND system_type_id = 127 AND is_nullable = 1
    )
        THROW 51105, 'The existing catalog-link column is not nullable BIGINT.', 1;

    IF EXISTS (
        SELECT 1 FROM sys.foreign_keys
        WHERE name = N'FK_bien_the_san_pham_thuoc_tinh_gia_tri'
          AND NOT (
              parent_object_id = OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh')
              AND referenced_object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          )
    )
        THROW 51106, 'The intended SKU-value foreign-key name is already used by another constraint.', 1;

    IF NOT EXISTS (
        SELECT 1
        FROM sys.foreign_keys fk
        JOIN sys.foreign_key_columns fkc ON fkc.constraint_object_id = fk.object_id
        JOIN sys.columns pc ON pc.object_id = fkc.parent_object_id AND pc.column_id = fkc.parent_column_id
        JOIN sys.columns rc ON rc.object_id = fkc.referenced_object_id AND rc.column_id = fkc.referenced_column_id
        WHERE fk.name = N'FK_bien_the_san_pham_thuoc_tinh_gia_tri'
          AND fk.parent_object_id = OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh')
          AND fk.referenced_object_id = OBJECT_ID(N'dbo.thuoc_tinh_bien_the_gia_tri')
          AND pc.name = N'thuoc_tinh_bien_the_gia_tri_id'
          AND rc.name = N'id'
          AND fk.is_disabled = 0
          AND fk.is_not_trusted = 0
    )
    BEGIN
        IF EXISTS (
            SELECT 1 FROM sys.foreign_key_columns fkc
            JOIN sys.columns pc ON pc.object_id = fkc.parent_object_id AND pc.column_id = fkc.parent_column_id
            WHERE fkc.parent_object_id = OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh')
              AND pc.name = N'thuoc_tinh_bien_the_gia_tri_id'
        )
            THROW 51107, 'The catalog-link column already has an unexpected foreign key.', 1;

        ALTER TABLE dbo.bien_the_san_pham_thuoc_tinh
            ADD CONSTRAINT FK_bien_the_san_pham_thuoc_tinh_gia_tri
                FOREIGN KEY (thuoc_tinh_bien_the_gia_tri_id)
                REFERENCES dbo.thuoc_tinh_bien_the_gia_tri(id);
    END;

    IF EXISTS (
        SELECT 1 FROM sys.indexes i
        WHERE i.object_id = OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh')
          AND i.name = N'IX_bien_the_san_pham_thuoc_tinh_gia_tri_id'
          AND (
              i.is_unique = 1 OR i.type <> 2 OR
              (SELECT COUNT(*) FROM sys.index_columns ic
               WHERE ic.object_id = i.object_id
                 AND ic.index_id = i.index_id AND ic.key_ordinal > 0) <> 1 OR
              NOT EXISTS (
                  SELECT 1 FROM sys.index_columns ic
                  JOIN sys.columns c ON c.object_id = ic.object_id AND c.column_id = ic.column_id
                  WHERE ic.object_id = i.object_id AND ic.index_id = i.index_id
                    AND ic.key_ordinal = 1 AND c.name = N'thuoc_tinh_bien_the_gia_tri_id'
              )
          )
    )
        THROW 51108, 'The intended SKU-value index name is already used by an incompatible index.', 1;

    IF NOT EXISTS (
        SELECT 1 FROM sys.indexes
        WHERE object_id = OBJECT_ID(N'dbo.bien_the_san_pham_thuoc_tinh')
          AND name = N'IX_bien_the_san_pham_thuoc_tinh_gia_tri_id'
    )
        CREATE INDEX IX_bien_the_san_pham_thuoc_tinh_gia_tri_id
            ON dbo.bien_the_san_pham_thuoc_tinh (thuoc_tinh_bien_the_gia_tri_id);

    IF (SELECT COUNT(*) FROM dbo.thuoc_tinh_bien_the
        WHERE ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 = 'mauSac') <> 1
       OR (SELECT COUNT(*) FROM dbo.thuoc_tinh_bien_the
        WHERE ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 = 'kichThuoc') <> 1
        THROW 51109, 'Expected exactly one mauSac and one kichThuoc attribute definition.', 1;

    DECLARE @ColorAttributeId BIGINT = (
        SELECT id FROM dbo.thuoc_tinh_bien_the
        WHERE ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 = 'mauSac'
    );
    DECLARE @SizeAttributeId BIGINT = (
        SELECT id FROM dbo.thuoc_tinh_bien_the
        WHERE ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 = 'kichThuoc'
    );
    DECLARE @VietnameseChars NVARCHAR(100) =
          NCHAR(225)+NCHAR(224)+NCHAR(7843)+NCHAR(227)+NCHAR(7841)
        + NCHAR(259)+NCHAR(7855)+NCHAR(7857)+NCHAR(7859)+NCHAR(7861)+NCHAR(7863)
        + NCHAR(226)+NCHAR(7845)+NCHAR(7847)+NCHAR(7849)+NCHAR(7851)+NCHAR(7853)
        + NCHAR(233)+NCHAR(232)+NCHAR(7867)+NCHAR(7869)+NCHAR(7865)
        + NCHAR(234)+NCHAR(7871)+NCHAR(7873)+NCHAR(7875)+NCHAR(7877)+NCHAR(7879)
        + NCHAR(237)+NCHAR(236)+NCHAR(7881)+NCHAR(297)+NCHAR(7883)
        + NCHAR(243)+NCHAR(242)+NCHAR(7887)+NCHAR(245)+NCHAR(7885)
        + NCHAR(244)+NCHAR(7889)+NCHAR(7891)+NCHAR(7893)+NCHAR(7895)+NCHAR(7897)
        + NCHAR(417)+NCHAR(7899)+NCHAR(7901)+NCHAR(7903)+NCHAR(7905)+NCHAR(7907)
        + NCHAR(250)+NCHAR(249)+NCHAR(7911)+NCHAR(361)+NCHAR(7909)
        + NCHAR(432)+NCHAR(7913)+NCHAR(7915)+NCHAR(7917)+NCHAR(7919)+NCHAR(7921)
        + NCHAR(253)+NCHAR(7923)+NCHAR(7927)+NCHAR(7929)+NCHAR(7925)
        + NCHAR(273)+NCHAR(272);
    DECLARE @AsciiChars NVARCHAR(100) =
          REPLICATE(N'a', 17) + REPLICATE(N'e', 11) + REPLICATE(N'i', 5)
        + REPLICATE(N'o', 17) + REPLICATE(N'u', 11) + REPLICATE(N'y', 5) + N'dd';

    IF DATALENGTH(@VietnameseChars) <> DATALENGTH(@AsciiChars)
        THROW 51110, 'The canonicalization translation map is malformed.', 1;

    CREATE TABLE #SnapshotBefore (
        pivot_id BIGINT NOT NULL PRIMARY KEY,
        gia_tri_bytes VARBINARY(MAX) NOT NULL,
        ma_mau_hex_bytes VARBINARY(MAX) NULL
    );

    INSERT INTO #SnapshotBefore (pivot_id, gia_tri_bytes, ma_mau_hex_bytes)
    SELECT p.id, CONVERT(VARBINARY(MAX), p.gia_tri), CONVERT(VARBINARY(MAX), p.ma_mau_hex)
    FROM dbo.bien_the_san_pham_thuoc_tinh p WITH (UPDLOCK, HOLDLOCK)
    JOIN dbo.thuoc_tinh_bien_the tt ON tt.id = p.ma_thuoc_tinh_id
    WHERE tt.ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 IN ('mauSac', 'kichThuoc');

    CREATE TABLE #Normalize (
        record_kind CHAR(1) NOT NULL,
        record_id BIGINT NOT NULL,
        attribute_id BIGINT NOT NULL,
        display_value NVARCHAR(1000) NOT NULL,
        ma_mau_hex VARCHAR(9) NULL,
        gia_tri_chuan NVARCHAR(1000) COLLATE Latin1_General_100_BIN2 NULL
    );

    INSERT INTO #Normalize (record_kind, record_id, attribute_id, display_value, ma_mau_hex)
    SELECT 'P', p.id, p.ma_thuoc_tinh_id, CONVERT(NVARCHAR(1000), p.gia_tri), p.ma_mau_hex
    FROM dbo.bien_the_san_pham_thuoc_tinh p
    JOIN dbo.thuoc_tinh_bien_the tt ON tt.id = p.ma_thuoc_tinh_id
    WHERE tt.ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 IN ('mauSac', 'kichThuoc')
    UNION ALL
    SELECT 'C', v.id, v.thuoc_tinh_bien_the_id, CONVERT(NVARCHAR(1000), v.gia_tri), v.ma_mau_hex
    FROM dbo.thuoc_tinh_bien_the_gia_tri v
    WHERE v.thuoc_tinh_bien_the_id IN (@ColorAttributeId, @SizeAttributeId);

    UPDATE n
    SET gia_tri_chuan =
        LOWER(LTRIM(RTRIM(
            REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
                REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(
                    TRANSLATE(LOWER(n.display_value COLLATE Latin1_General_100_CI_AS_SC),
                              @VietnameseChars, @AsciiChars),
                    NCHAR(768), N''), NCHAR(769), N''), NCHAR(770), N''), NCHAR(771), N''),
                    NCHAR(774), N''), NCHAR(777), N''), NCHAR(795), N''), NCHAR(803), N''),
                NCHAR(9), N' '), NCHAR(10), N' '), NCHAR(11), N' '), NCHAR(12), N' '), NCHAR(13), N' ')
        ))) COLLATE Latin1_General_100_BIN2
    FROM #Normalize n;

    WHILE EXISTS (
        SELECT 1 FROM #Normalize
        WHERE gia_tri_chuan COLLATE Latin1_General_100_BIN2 LIKE N'%  %'
    )
        UPDATE #Normalize
        SET gia_tri_chuan = REPLACE(gia_tri_chuan, N'  ', N' ')
        WHERE gia_tri_chuan COLLATE Latin1_General_100_BIN2 LIKE N'%  %';

    UPDATE #Normalize
    SET gia_tri_chuan = LTRIM(RTRIM(gia_tri_chuan));

    IF EXISTS (
        SELECT 1 FROM #Normalize
        WHERE DATALENGTH(display_value) / 2 > 120
           OR DATALENGTH(gia_tri_chuan) / 2 > 120
           OR DATALENGTH(gia_tri_chuan) = 0
    )
        THROW 51111, 'A legacy or catalog value is blank or exceeds the application 120-character limit.', 1;

    IF EXISTS (
        SELECT 1
        FROM #Normalize n
        JOIN dbo.thuoc_tinh_bien_the_gia_tri v ON v.id = n.record_id
        WHERE n.record_kind = 'C'
          AND (
              DATALENGTH(v.gia_tri_chuan) <> DATALENGTH(n.gia_tri_chuan)
              OR CONVERT(VARBINARY(MAX), v.gia_tri_chuan) <> CONVERT(VARBINARY(MAX), n.gia_tri_chuan)
          )
    )
        THROW 51112, 'A legacy attribute catalog row has a canonical key inconsistent with its display value.', 1;

    IF EXISTS (
        SELECT attribute_id, gia_tri_chuan
        FROM #Normalize
        WHERE record_kind = 'C'
        GROUP BY attribute_id, gia_tri_chuan
        HAVING COUNT_BIG(*) > 1
    )
        THROW 51113, 'Duplicate canonical values already exist in a legacy attribute catalog.', 1;

    IF EXISTS (
        SELECT attribute_id, gia_tri_chuan
        FROM #Normalize
        WHERE record_kind = 'P'
          AND attribute_id = @ColorAttributeId
          AND ma_mau_hex IS NOT NULL
          AND DATALENGTH(ma_mau_hex) IN (4, 5, 7, 9)
          AND LEFT(ma_mau_hex, 1) = '#'
          AND SUBSTRING(ma_mau_hex, 2, 8) COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^0-9A-Fa-f]%'
        GROUP BY attribute_id, gia_tri_chuan
        HAVING COUNT(DISTINCT UPPER(ma_mau_hex) COLLATE Latin1_General_100_BIN2) > 1
    )
        THROW 51114, 'A normalized legacy color has conflicting valid hex snapshots.', 1;

    CREATE TABLE #OptionSeed (
        attribute_id BIGINT NOT NULL,
        gia_tri_chuan NVARCHAR(1000) COLLATE Latin1_General_100_BIN2 NOT NULL,
        gia_tri NVARCHAR(1000) NOT NULL,
        ma_mau_hex VARCHAR(9) NULL
    );

    ;WITH SnapshotsWithHex AS (
        SELECT n.attribute_id,
               n.gia_tri_chuan,
               n.display_value,
               CASE WHEN n.attribute_id = @ColorAttributeId
                          AND n.ma_mau_hex IS NOT NULL
                          AND DATALENGTH(n.ma_mau_hex) IN (4, 5, 7, 9)
                          AND LEFT(n.ma_mau_hex, 1) = '#'
                          AND SUBSTRING(n.ma_mau_hex, 2, 8) COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^0-9A-Fa-f]%'
                    THEN UPPER(n.ma_mau_hex) END AS valid_hex,
               n.record_id
        FROM #Normalize n
        WHERE n.record_kind = 'P'
    )
    , OptionSeed AS (
        SELECT DISTINCT attribute_id, gia_tri_chuan,
               FIRST_VALUE(display_value) OVER (
                   PARTITION BY attribute_id, gia_tri_chuan
                   ORDER BY display_value COLLATE Latin1_General_100_BIN2, record_id
                   ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW
               ) AS gia_tri,
               NULLIF(MAX(COALESCE(valid_hex, '')) OVER (
                   PARTITION BY attribute_id, gia_tri_chuan
               ), '') AS ma_mau_hex
        FROM SnapshotsWithHex
    )
    INSERT INTO #OptionSeed (attribute_id, gia_tri_chuan, gia_tri, ma_mau_hex)
    SELECT attribute_id, gia_tri_chuan, gia_tri, ma_mau_hex
    FROM OptionSeed;

    EXEC sys.sp_executesql N'
        IF EXISTS (
            SELECT 1
            FROM dbo.bien_the_san_pham_thuoc_tinh p
            JOIN #Normalize n ON n.record_kind = ''P'' AND n.record_id = p.id
            LEFT JOIN dbo.thuoc_tinh_bien_the_gia_tri v
                ON v.id = p.thuoc_tinh_bien_the_gia_tri_id
            WHERE p.thuoc_tinh_bien_the_gia_tri_id IS NOT NULL
              AND (
                  v.id IS NULL
                  OR v.thuoc_tinh_bien_the_id <> n.attribute_id
                  OR DATALENGTH(v.gia_tri_chuan) <> DATALENGTH(n.gia_tri_chuan)
                  OR CONVERT(VARBINARY(MAX), v.gia_tri_chuan) <> CONVERT(VARBINARY(MAX), n.gia_tri_chuan)
              )
        )
            THROW 51115, ''An existing SKU catalog link conflicts with its legacy snapshot.'', 1;';

    INSERT INTO dbo.thuoc_tinh_bien_the_gia_tri
        (thuoc_tinh_bien_the_id, gia_tri, gia_tri_chuan, ma_mau_hex, thu_tu, kich_hoat)
    SELECT s.attribute_id, s.gia_tri, s.gia_tri_chuan, s.ma_mau_hex, 0, 1
    FROM #OptionSeed s
    WHERE NOT EXISTS (
        SELECT 1
        FROM dbo.thuoc_tinh_bien_the_gia_tri v WITH (UPDLOCK, HOLDLOCK)
        WHERE v.thuoc_tinh_bien_the_id = s.attribute_id
          AND DATALENGTH(v.gia_tri_chuan) = DATALENGTH(s.gia_tri_chuan)
          AND CONVERT(VARBINARY(MAX), v.gia_tri_chuan) = CONVERT(VARBINARY(MAX), s.gia_tri_chuan)
    );

    IF EXISTS (
        SELECT 1
        FROM #OptionSeed s
        WHERE (
            SELECT COUNT_BIG(*)
            FROM dbo.thuoc_tinh_bien_the_gia_tri v
            WHERE v.thuoc_tinh_bien_the_id = s.attribute_id
              AND DATALENGTH(v.gia_tri_chuan) = DATALENGTH(s.gia_tri_chuan)
              AND CONVERT(VARBINARY(MAX), v.gia_tri_chuan) = CONVERT(VARBINARY(MAX), s.gia_tri_chuan)
        ) <> 1
    )
        THROW 51116, 'A normalized legacy value did not resolve to exactly one catalog option.', 1;

    EXEC sys.sp_executesql N'
        UPDATE p
        SET thuoc_tinh_bien_the_gia_tri_id = v.id
        FROM dbo.bien_the_san_pham_thuoc_tinh p
        JOIN #Normalize n ON n.record_kind = ''P'' AND n.record_id = p.id
        JOIN dbo.thuoc_tinh_bien_the_gia_tri v
          ON v.thuoc_tinh_bien_the_id = n.attribute_id
         AND DATALENGTH(v.gia_tri_chuan) = DATALENGTH(n.gia_tri_chuan)
         AND CONVERT(VARBINARY(MAX), v.gia_tri_chuan) = CONVERT(VARBINARY(MAX), n.gia_tri_chuan)
        WHERE p.thuoc_tinh_bien_the_gia_tri_id IS NULL;

        IF EXISTS (
            SELECT 1
            FROM dbo.bien_the_san_pham_thuoc_tinh p
            JOIN #Normalize n ON n.record_kind = ''P'' AND n.record_id = p.id
            LEFT JOIN dbo.thuoc_tinh_bien_the_gia_tri v
              ON v.id = p.thuoc_tinh_bien_the_gia_tri_id
            WHERE p.thuoc_tinh_bien_the_gia_tri_id IS NULL
               OR v.id IS NULL
               OR v.thuoc_tinh_bien_the_id <> n.attribute_id
               OR DATALENGTH(v.gia_tri_chuan) <> DATALENGTH(n.gia_tri_chuan)
               OR CONVERT(VARBINARY(MAX), v.gia_tri_chuan) <> CONVERT(VARBINARY(MAX), n.gia_tri_chuan)
        )
            THROW 51117, ''Not every legacy SKU attribute snapshot links to its matching catalog option.'', 1;';

    IF EXISTS (
        SELECT 1
        FROM #SnapshotBefore b
        LEFT JOIN dbo.bien_the_san_pham_thuoc_tinh p ON p.id = b.pivot_id
        WHERE p.id IS NULL
           OR b.gia_tri_bytes <> CONVERT(VARBINARY(MAX), p.gia_tri)
           OR (
               b.ma_mau_hex_bytes IS NULL AND p.ma_mau_hex IS NOT NULL
           )
           OR (
               b.ma_mau_hex_bytes IS NOT NULL
               AND (
                   p.ma_mau_hex IS NULL
                   OR b.ma_mau_hex_bytes <> CONVERT(VARBINARY(MAX), p.ma_mau_hex)
               )
           )
    )
       OR EXISTS (
        SELECT 1
        FROM dbo.bien_the_san_pham_thuoc_tinh p
        JOIN dbo.thuoc_tinh_bien_the tt ON tt.id = p.ma_thuoc_tinh_id
        LEFT JOIN #SnapshotBefore b ON b.pivot_id = p.id
        WHERE tt.ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 IN ('mauSac', 'kichThuoc')
          AND b.pivot_id IS NULL
    )
        THROW 51118, 'The migration changed or lost a legacy display or color-hex snapshot.', 1;

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;

SELECT DB_NAME() AS database_name,
       COUNT_BIG(*) AS legacy_snapshot_rows,
       SUM(CASE WHEN p.thuoc_tinh_bien_the_gia_tri_id IS NOT NULL THEN 1 ELSE 0 END) AS linked_snapshot_rows
FROM dbo.bien_the_san_pham_thuoc_tinh p
JOIN dbo.thuoc_tinh_bien_the tt ON tt.id = p.ma_thuoc_tinh_id
WHERE tt.ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 IN ('mauSac', 'kichThuoc');

SELECT tt.ma_thuoc_tinh, COUNT_BIG(v.id) AS catalog_value_count
FROM dbo.thuoc_tinh_bien_the tt
LEFT JOIN dbo.thuoc_tinh_bien_the_gia_tri v ON v.thuoc_tinh_bien_the_id = tt.id
WHERE tt.ma_thuoc_tinh COLLATE Latin1_General_100_BIN2 IN ('mauSac', 'kichThuoc')
GROUP BY tt.ma_thuoc_tinh
ORDER BY tt.ma_thuoc_tinh;
