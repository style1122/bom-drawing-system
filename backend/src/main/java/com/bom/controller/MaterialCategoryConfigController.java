package com.bom.controller;

import com.bom.entity.MaterialCategoryConfig;
import com.bom.erp.ErpSyncResult;
import com.bom.exception.BusinessException;
import com.bom.service.AuditLogService;
import com.bom.service.MaterialCategoryConfigService;
import com.bom.util.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;

/**
 * 物料类别同步配置接口（仅管理员）。
 * <p>
 * 系统维护多类别配置列表：新增/保存每个类别后立即拉取该类别全部物料；
 * 可删除类别、对指定类别重新同步。只有已配置类别的物料会进入本系统。
 */
@RestController
@RequestMapping("/api/category-config")
public class MaterialCategoryConfigController {

    @Autowired
    private MaterialCategoryConfigService configService;

    @Autowired
    private AuditLogService auditLogService;

    /** 查询全部已配置类别 */
    @GetMapping
    public Result list() {
        return Result.success(configService.list());
    }

    /**
     * 新增/保存一个类别配置，并立即按该类别从 ERP 拉取物料。
     * 请求体：{"categoryId":"10090600","categoryName":"激光丝杠"}
     */
    @PostMapping
    public ResponseEntity<Result> save(@RequestBody Map<String, String> body, HttpServletRequest request) {
        String categoryId = body == null ? null : body.get("categoryId");
        String categoryName = body == null ? null : body.get("categoryName");
        try {
            Long userId = (Long) request.getAttribute("userId");
            @SuppressWarnings("unchecked")
            Map<String, Object> data = (Map<String, Object>) (Map<?, ?>) configService.saveAndSync(categoryId, categoryName, userId);
            MaterialCategoryConfig config = (MaterialCategoryConfig) data.get("config");
            ErpSyncResult result = (ErpSyncResult) data.get("sync");

            auditLogService.log(userId, "保存物料类别配置", "MATERIAL", config.getId(),
                    config.getCategoryId() + " " + config.getCategoryName(), request.getRemoteAddr());
            auditLogService.log(userId, "按类别同步物料", "MATERIAL", config.getId(),
                    result.getMessage(), request.getRemoteAddr());

            return ResponseEntity.ok(Result.success(
                    "类别已保存，物料同步完成：" + result.getMessage(), config));
        } catch (BusinessException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Result.error(e.getCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Result.error("保存或同步失败: " + e.getMessage()));
        }
    }

    /** 删除一个类别配置（不删除已同步进来的物料） */
    @DeleteMapping("/{id}")
    public ResponseEntity<Result> delete(@PathVariable Long id, HttpServletRequest request) {
        try {
            Long userId = (Long) request.getAttribute("userId");
            configService.delete(id);
            auditLogService.log(userId, "删除物料类别配置", "MATERIAL", id, "", request.getRemoteAddr());
            return ResponseEntity.ok(Result.success("类别配置已删除"));
        } catch (BusinessException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Result.error(e.getCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Result.error("删除失败: " + e.getMessage()));
        }
    }

    /** 对指定类别重新同步物料 */
    @PostMapping("/sync/{id}")
    public ResponseEntity<Result> sync(@PathVariable Long id, HttpServletRequest request) {
        try {
            ErpSyncResult result = configService.syncByCategoryId(id);
            Long userId = (Long) request.getAttribute("userId");
            auditLogService.log(userId, "按类别重新同步物料", "MATERIAL", id,
                    result.getMessage(), request.getRemoteAddr());
            return result.isSuccess()
                    ? ResponseEntity.ok(Result.success(result.getMessage(), result))
                    : ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                            .body(Result.error(result.getMessage()));
        } catch (BusinessException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Result.error(e.getCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Result.error("同步失败: " + e.getMessage()));
        }
    }
}
