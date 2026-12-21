-- =============================================
-- BOM图纸管理系统 - 移除冗余的 ERP 图纸标记字段
-- 数据库: BOM_DB (SQL Server 2019)
-- 版本: v1.8.0 (2026-12-21)
-- 说明:
--   业务规则简化为「ERP 图号(PictureNumber)不为空即代表有图纸」，
--   独立是否有图纸标记(CU_HaveDrawing / erp_have_drawing)不再使用，
--   本脚本删除本地 material 表的冗余列。
-- 幂等：可重复执行。
-- =============================================

-- 删除 material.erp_have_drawing 列（若存在）
IF EXISTS (SELECT * FROM sys.columns WHERE object_id = OBJECT_ID('material') AND name = 'erp_have_drawing')
BEGIN
    -- 若该列上建过索引/约束，SQL Server 会阻止 DROP，需先删除依赖对象（本系统未建）
    ALTER TABLE material DROP COLUMN erp_have_drawing;
    PRINT '已删除 material.erp_have_drawing 列';
END
ELSE
BEGIN
    PRINT 'material.erp_have_drawing 列不存在，无需删除';
END
GO
