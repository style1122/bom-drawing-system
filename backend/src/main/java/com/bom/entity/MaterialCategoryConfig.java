package com.bom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.util.Date;

/**
 * 物料类别同步配置（全局单条）。
 * 管理员填写要同步的 ERP 物料类别代码与名称，保存后按该类别从 ERP 拉取物料。
 */
@TableName("material_category_config")
public class MaterialCategoryConfig {

    @TableId(type = IdType.AUTO)
    private Long id;
    /** ERP 物料类别代码（MaterialCategoryId） */
    @TableField("category_id")
    private String categoryId;
    /** ERP 物料类别名称（MaterialCategoryName） */
    @TableField("category_name")
    private String categoryName;
    @TableField("created_by")
    private Long createdBy;
    @TableField("created_at")
    private Date createdAt;
    @TableField("updated_at")
    private Date updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCategoryId() { return categoryId; }
    public void setCategoryId(String categoryId) { this.categoryId = categoryId; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
}
