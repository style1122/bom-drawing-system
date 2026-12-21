-- =============================================
-- BOM图纸管理系统 - 物料类别同步配置表
-- 数据库: BOM_DB (SQL Server 2019)
-- 版本: v1.9.0 (2026-12-21)
-- 说明: 全局单条配置，管理员填写要同步的 ERP 物料类别，
--       保存后按该类别从 ERP 拉取物料到图纸管理系统。
-- 幂等：可重复执行。
-- =============================================

IF NOT EXISTS (SELECT * FROM sysobjects WHERE name='material_category_config' AND xtype='U')
CREATE TABLE material_category_config (
    id            BIGINT IDENTITY(1,1) PRIMARY KEY,
    category_id   NVARCHAR(64) NOT NULL,          -- ERP 物料类别代码 MaterialCategoryId
    category_name NVARCHAR(256),                  -- ERP 物料类别名称 MaterialCategoryName
    created_by    BIGINT,
    created_at    DATETIME2 DEFAULT GETDATE(),
    updated_at    DATETIME2 DEFAULT GETDATE()
);
GO

PRINT 'material_category_config 表创建完成';
GO
