package com.bom.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.bom.entity.MaterialCategoryConfig;
import com.bom.erp.ErpMaterialSyncService;
import com.bom.erp.ErpSyncResult;
import com.bom.exception.BusinessException;
import com.bom.mapper.MaterialCategoryConfigMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;

/**
 * 物料类别同步配置服务（多类别列表）。
 * <p>
 * 系统维护「已配置物料类别列表」，每个类别保存后按 MaterialCategoryId
 * 从 ERP 拉取该类别下全部物料。管理员可新增多个类别、删除类别、单独重新同步某类别。
 * 只有已配置的类别才会被同步，ERP 全库物料不会进入本系统。
 */
@Service
public class MaterialCategoryConfigService {

    private static final Logger logger = LoggerFactory.getLogger(MaterialCategoryConfigService.class);

    @Autowired
    private MaterialCategoryConfigMapper configMapper;

    @Autowired
    private ErpMaterialSyncService erpMaterialSyncService;

    /** 获取全部已配置类别（按 id 升序） */
    public List<MaterialCategoryConfig> list() {
        return configMapper.selectList(new QueryWrapper<MaterialCategoryConfig>().orderByAsc("id"));
    }

    /** 按 id 查询单个配置 */
    public MaterialCategoryConfig getById(Long id) {
        return configMapper.selectById(id);
    }

    /** 按类别代码查询（用于去重） */
    public MaterialCategoryConfig getByCategoryId(String categoryId) {
        if (categoryId == null || categoryId.trim().isEmpty()) {
            return null;
        }
        java.util.List<MaterialCategoryConfig> list = configMapper.selectList(
                new QueryWrapper<MaterialCategoryConfig>().eq("category_id", categoryId.trim()));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 保存类别配置（按 categoryId 去重：已存在则更新名称，不存在则新增）。
     * 不再覆盖式单条存储——可配置多个类别。
     */
    public MaterialCategoryConfig save(String categoryId, String categoryName, Long userId) {
        if (categoryId == null || categoryId.trim().isEmpty()) {
            throw new BusinessException("物料类别代码不能为空");
        }
        String code = categoryId.trim();
        MaterialCategoryConfig config = getByCategoryId(code);
        if (config == null) {
            config = new MaterialCategoryConfig();
            config.setCategoryId(code);
            config.setCreatedBy(userId);
            config.setCreatedAt(new Date());
            config.setCategoryName(categoryName == null ? "" : categoryName.trim());
            config.setUpdatedAt(new Date());
            configMapper.insert(config);
            logger.info("新增物料类别配置: categoryId={}, categoryName={}", code, config.getCategoryName());
        } else {
            config.setCategoryName(categoryName == null ? "" : categoryName.trim());
            config.setUpdatedAt(new Date());
            configMapper.updateById(config);
            logger.info("更新物料类别配置: categoryId={}, categoryName={}", code, config.getCategoryName());
        }
        return config;
    }

    /** 删除类别配置（仅删配置，不删已同步进来的物料） */
    public void delete(Long id) {
        if (id == null) {
            throw new BusinessException("配置 id 不能为空");
        }
        configMapper.deleteById(id);
        logger.info("删除物料类别配置: id={}", id);
    }

    /**
     * 按指定类别从 ERP 同步物料。
     * condition 用 ERP 数据字典字段名 MaterialCategoryId 过滤。
     */
    public ErpSyncResult syncByCategoryId(Long id) {
        MaterialCategoryConfig config = id == null ? null : getById(id);
        if (config == null || config.getCategoryId() == null || config.getCategoryId().trim().isEmpty()) {
            throw new BusinessException("类别配置不存在，请刷新后重试");
        }
        return syncByCategoryCode(config.getCategoryId());
    }

    /** 按类别代码同步（内部复用） */
    private ErpSyncResult syncByCategoryCode(String categoryId) {
        String condition = "MaterialCategoryId = '" + categoryId.trim().replace("'", "''") + "'";
        logger.info("按物料类别同步: categoryId={}, condition={}", categoryId, condition);
        return erpMaterialSyncService.syncMaterials(condition);
    }

    /**
     * 同步全部已配置类别（图纸管理页「ERP物料同步」按钮调用）。
     * 逐个类别拉取，汇总新增/更新/失败数；单个类别失败不中断其它类别。
     */
    public ErpSyncResult syncAllConfigured() {
        List<MaterialCategoryConfig> configs = list();
        if (configs.isEmpty()) {
            throw new BusinessException("尚未配置物料类别，请先在「物料类别配置」中新增类别");
        }
        int fetched = 0, inserted = 0, updated = 0, failed = 0, pages = 0;
        StringBuilder detail = new StringBuilder();
        boolean allSuccess = true;
        for (MaterialCategoryConfig config : configs) {
            try {
                ErpSyncResult r = syncByCategoryCode(config.getCategoryId());
                fetched += r.getFetched();
                inserted += r.getInserted();
                updated += r.getUpdated();
                failed += r.getFailed();
                pages += r.getPages();
                detail.append("[").append(config.getCategoryId()).append(" ")
                        .append(config.getCategoryName() == null ? "" : config.getCategoryName())
                        .append("] ").append(r.getMessage()).append("；");
                if (!r.isSuccess()) {
                    allSuccess = false;
                }
            } catch (Exception e) {
                allSuccess = false;
                failed++;
                detail.append("[").append(config.getCategoryId()).append("] 同步失败: ")
                        .append(e.getMessage()).append("；");
                logger.error("按类别同步失败: categoryId={}", config.getCategoryId(), e);
            }
        }
        ErpSyncResult total = new ErpSyncResult();
        total.setSuccess(allSuccess);
        total.setFetched(fetched);
        total.setInserted(inserted);
        total.setUpdated(updated);
        total.setFailed(failed);
        total.setPages(pages);
        total.setMessage("共同步 " + configs.size() + " 个类别：" + detail.toString());
        return total;
    }

    /**
     * 新增类别配置并立即拉取该类别物料（管理页「新增并同步」调用）。
     * 返回配置与同步结果。
     */
    public java.util.Map<String, Object> saveAndSync(String categoryId, String categoryName, Long userId) {
        MaterialCategoryConfig config = save(categoryId, categoryName, userId);
        ErpSyncResult result = syncByCategoryCode(config.getCategoryId());
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("config", config);
        data.put("sync", result);
        return data;
    }
}
