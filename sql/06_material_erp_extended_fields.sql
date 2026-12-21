-- =============================================
-- BOM图纸管理系统 - ERP 物料扩展字段 + 订阅号切换
-- 数据库: BOM_DB (SQL Server 2019)
-- 版本: v1.7.0 (2026-12-21)
-- 说明:
--   1) 按 2026-12-21 最新 ERP 接口文档，为 material 表补充名称类字段；
--   2) 订阅号由 MA01 改为 1000，游标 key 前缀随之变化，需清理旧游标。
-- 幂等：可重复执行。
-- =============================================

-- 1. 物料类型名称（ERP MaterialTypeName）
IF NOT EXISTS (SELECT * FROM sys.columns WHERE object_id = OBJECT_ID('material') AND name = 'material_type_name')
    ALTER TABLE material ADD material_type_name NVARCHAR(128);
GO

-- 2. 物料类别名称（ERP MaterialCategoryName）
IF NOT EXISTS (SELECT * FROM sys.columns WHERE object_id = OBJECT_ID('material') AND name = 'material_category_name')
    ALTER TABLE material ADD material_category_name NVARCHAR(256);
GO

-- 3. 基本单位名称（ERP UnitName）
IF NOT EXISTS (SELECT * FROM sys.columns WHERE object_id = OBJECT_ID('material') AND name = 'unit_name')
    ALTER TABLE material ADD unit_name NVARCHAR(128);
GO

-- 4. 清理旧订阅号 MA01 的游标（订阅号已改为 1000）
--    不删除会导致新订阅号首轮仍从 2018 水位全量重拉；删掉后由 init-timestamp 从头同步一次。
DELETE FROM erp_sync_cursor WHERE cursor_key LIKE 'material.MA01.%';
GO

PRINT 'ERP 物料扩展字段与订阅游标清理完成';
GO
