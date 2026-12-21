package com.bom.erp;

/**
 * 正航 T9 ERP 物料基础数据（MaterialData / MaterialGroup）。
 */
public class ErpMaterial {

    /** 物料代码（主键） */
    private String materialId;
    /** 物料名称 */
    private String materialName;
    /** 物料名称-中文简体（ERP MaterialName_chs） */
    private String materialNameChs;
    /** 物料类型代码 */
    private String materialTypeId;
    /** 物料类型名称（ERP MaterialTypeName） */
    private String materialTypeName;
    /** 物料规格 */
    private String materialSpec;
    /** 物料类别代码（ERP MaterialCategoryId） */
    private String materialCategoryId;
    /** 物料类别名称（ERP MaterialCategoryName） */
    private String materialCategoryName;
    /** 基本单位代码 */
    private String unitId;
    /** 基本单位名称（ERP UnitName） */
    private String unitName;
    /** 图号（ERP PictureNumber） */
    private String pictureNumber;
    /** 有效期从（yyyy-MM-dd） */
    private String validityFromDate;
    /** 有效期至（yyyy-MM-dd） */
    private String validityToDate;

    public String getMaterialId() { return materialId; }
    public void setMaterialId(String materialId) { this.materialId = materialId; }
    public String getMaterialName() { return materialName; }
    public void setMaterialName(String materialName) { this.materialName = materialName; }
    public String getMaterialNameChs() { return materialNameChs; }
    public void setMaterialNameChs(String materialNameChs) { this.materialNameChs = materialNameChs; }
    public String getMaterialTypeId() { return materialTypeId; }
    public void setMaterialTypeId(String materialTypeId) { this.materialTypeId = materialTypeId; }
    public String getMaterialTypeName() { return materialTypeName; }
    public void setMaterialTypeName(String materialTypeName) { this.materialTypeName = materialTypeName; }
    public String getMaterialSpec() { return materialSpec; }
    public void setMaterialSpec(String materialSpec) { this.materialSpec = materialSpec; }
    public String getMaterialCategoryId() { return materialCategoryId; }
    public void setMaterialCategoryId(String materialCategoryId) { this.materialCategoryId = materialCategoryId; }
    public String getMaterialCategoryName() { return materialCategoryName; }
    public void setMaterialCategoryName(String materialCategoryName) { this.materialCategoryName = materialCategoryName; }
    public String getUnitId() { return unitId; }
    public void setUnitId(String unitId) { this.unitId = unitId; }
    public String getUnitName() { return unitName; }
    public void setUnitName(String unitName) { this.unitName = unitName; }
    public String getPictureNumber() { return pictureNumber; }
    public void setPictureNumber(String pictureNumber) { this.pictureNumber = pictureNumber; }
    public String getValidityFromDate() { return validityFromDate; }
    public void setValidityFromDate(String validityFromDate) { this.validityFromDate = validityFromDate; }
    public String getValidityToDate() { return validityToDate; }
    public void setValidityToDate(String validityToDate) { this.validityToDate = validityToDate; }
}
