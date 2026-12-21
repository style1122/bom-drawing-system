-- =============================================
-- BOM图纸管理系统 - 物料类别配置唯一约束
-- 数据库: BOM_DB (SQL Server 2019)
-- 版本: v1.9.0 (2026-12-21)
-- 说明:
--   物料类别配置由「全局单条」改为「多类别列表」，按 category_id 去重，
--   给 category_id 加唯一索引防止重复配置同一类别。
-- 幂等：可重复执行。
-- =============================================

-- 先清理历史重复数据：同一 category_id 只保留 id 最小的一条
DELETE FROM material_category_config
WHERE id NOT IN (
    SELECT MIN(id) FROM material_category_config GROUP BY category_id
);
GO

-- 加唯一索引（若不存在）
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE name = 'UQ_material_category_config_category_id' AND object_id = OBJECT_ID('material_category_config'))
    CREATE UNIQUE INDEX UQ_material_category_config_category_id
    ON material_category_config(category_id);
GO

PRINT '物料类别配置唯一约束完成';
GO
