package com.bom.service;

import com.bom.entity.Drawing;
import com.bom.entity.Material;
import com.bom.erp.ErpMaterialSyncService;
import com.bom.exception.BusinessException;
import com.bom.mapper.DrawingMapper;
import com.bom.mapper.MaterialMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.PreDestroy;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class DrawingService {

    private static final Logger logger = LoggerFactory.getLogger(DrawingService.class);
    private static final String BASE_STORAGE_PATH = "E:/projectsRun/uploads/";

    /** ZIP解压支持的文件扩展名：PDF图纸、三维模型、工程图 */
    private static final Set<String> SUPPORTED_EXTENSIONS = new HashSet<>(Arrays.asList(
            "pdf", "sldprt", "sldasm", "slddrw"
    ));

    /** ZIP最大解压条目数，防止ZIP炸弹 */
    private static final int MAX_ZIP_ENTRIES = 500;

    private static final AtomicInteger WRITEBACK_THREAD_SEQ = new AtomicInteger();

    /**
     * ERP 图号回写专用线程池：与 Tomcat 业务线程隔离。
     * 上传请求只提交任务、不等待远程 ERP update.do，避免「N 个匹配物料 = N 次串行远程调用」
     * 把上传耗时线性拉长甚至拖到前端超时。队列满时丢弃并告警（绝不用 CallerRunsPolicy，
     * 否则会退回业务线程执行、重新阻塞上传）。
     */
    private final ExecutorService writebackExecutor = new ThreadPoolExecutor(
            2, 2, 60L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(200),
            r -> {
                Thread t = new Thread(r, "erp-picture-writeback-" + WRITEBACK_THREAD_SEQ.incrementAndGet());
                t.setDaemon(true);
                return t;
            },
            (r, executor) -> logger.warn("ERP图号回写队列已满，丢弃本次回写任务；可用「回写图号到ERP」按钮补录"));

    @Autowired
    private DrawingMapper drawingMapper;

    @Autowired
    private MaterialMapper materialMapper;

    @Autowired
    private ErpMaterialSyncService erpMaterialSyncService;

    /**
     * 上传文件（支持ZIP压缩包或单个文件）
     * <p>
     * 如果是 .zip 文件，自动解压并保存其中的 .pdf / .sldprt / .sldasm / .slddrw 文件，
     * 每个文件创建一条 Drawing 记录。
     * 如果是单个文件，直接保存。
     *
     * @param file       上传的文件
     * @param bomNodeId  BOM节点ID（保留参数，暂不使用）
     * @param materialId 关联物料ID
     * @param uploadedBy 上传用户ID
     * @return 所有创建的Drawing记录列表
     */
    @Transactional
    public List<Drawing> upload(MultipartFile file, Long bomNodeId, Long materialId, Long uploadedBy) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("上传文件不能为空");
        }

        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null) {
            throw new BusinessException("无法获取文件名");
        }

        String lowerName = originalFilename.toLowerCase();
        if (lowerName.endsWith(".zip")) {
            List<Drawing> drawings = uploadZip(file, materialId, uploadedBy);
            return drawings;
        } else {
            Drawing drawing = uploadSingleFile(file, materialId, uploadedBy);
            List<Drawing> result = new ArrayList<>();
            result.add(drawing);
            return result;
        }
    }

    /**
     * 上传ZIP压缩包，解压并保存其中的图纸文件
     */
    private List<Drawing> uploadZip(MultipartFile file, Long materialId, Long uploadedBy) {
        List<Drawing> result = new ArrayList<>();

        // 生成日期目录
        String dateDir = new SimpleDateFormat("yyyy/MM/dd").format(new Date());
        String storageDir = BASE_STORAGE_PATH + dateDir;
        File dir = new File(storageDir);
        if (!dir.exists()) {
            dir.mkdirs();
        }

        // ZIP文件名编码：Windows下创建的ZIP通常使用GBK编码，需指定字符集避免中文乱码
        try (ZipInputStream zis = new ZipInputStream(file.getInputStream(), Charset.forName("GBK"))) {
            ZipEntry entry;
            int entryCount = 0;

            while ((entry = zis.getNextEntry()) != null) {
                if (entryCount++ > MAX_ZIP_ENTRIES) {
                    logger.warn("ZIP文件条目超过上限{}，停止解压", MAX_ZIP_ENTRIES);
                    break;
                }

                // 跳过目录
                if (entry.isDirectory()) {
                    continue;
                }

                // 获取文件名（去除路径前缀）
                String entryName = entry.getName();
                String fileName = entryName;
                int lastSlash = entryName.replace('\\', '/').lastIndexOf('/');
                if (lastSlash >= 0) {
                    fileName = entryName.substring(lastSlash + 1);
                }

                // 检查扩展名
                String lowerFileName = fileName.toLowerCase();
                String extension = "";
                if (lowerFileName.contains(".")) {
                    extension = lowerFileName.substring(lowerFileName.lastIndexOf(".") + 1);
                }

                if (!SUPPORTED_EXTENSIONS.contains(extension)) {
                    logger.debug("跳过不支持的文件: {}", fileName);
                    continue;
                }

                // 保存文件到磁盘
                String savedFilename = UUID.randomUUID().toString().replace("-", "") + "." + extension;
                String storagePath = dateDir + "/" + savedFilename;
                String fullPath = BASE_STORAGE_PATH + storagePath;

                File outFile = new File(fullPath);
                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    byte[] buffer = new byte[8192];
                    int len;
                    while ((len = zis.read(buffer)) > 0) {
                        fos.write(buffer, 0, len);
                    }
                }

                // 创建Drawing记录
                Drawing drawing = new Drawing();
                drawing.setDrawingCode("DRW-" + System.currentTimeMillis() + "-" + result.size());
                drawing.setDrawingName(fileName);
                drawing.setFileFormat(extension);
                drawing.setFileSize(outFile.length());
                drawing.setStoragePath(storagePath);
                drawing.setPreviewPath(null);
                drawing.setPreviewStatus("NONE");
                drawing.setLatestVersion("V1.0");
                drawing.setMaterialId(materialId);
                drawing.setCreatedBy(uploadedBy);
                drawing.setCreatedAt(new Date());
                drawingMapper.insert(drawing);

                result.add(drawing);
                logger.info("ZIP解压上传成功: fileName={}, format={}", fileName, extension);

                zis.closeEntry();
            }
        } catch (IOException e) {
            logger.error("ZIP解压失败", e);
            throw new BusinessException("ZIP解压失败: " + e.getMessage());
        }

        if (result.isEmpty()) {
            throw new BusinessException("压缩包内未找到支持的文件（需包含 .pdf / .sldprt / .sldasm / .slddrw 文件）");
        }

        logger.info("ZIP上传完成，共解压 {} 个图纸文件，materialId={}", result.size(), materialId);
        return result;
    }

    /**
     * 上传单个文件
     */
    private Drawing uploadSingleFile(MultipartFile file, Long materialId, Long uploadedBy) {
        try {
            String dateDir = new SimpleDateFormat("yyyy/MM/dd").format(new Date());
            String storageDir = BASE_STORAGE_PATH + dateDir;
            File dir = new File(storageDir);
            if (!dir.exists()) {
                dir.mkdirs();
            }

            String originalFilename = file.getOriginalFilename();
            String extension = "";
            if (originalFilename != null && originalFilename.contains(".")) {
                extension = originalFilename.substring(originalFilename.lastIndexOf("."));
            }
            String savedFilename = UUID.randomUUID().toString().replace("-", "") + extension;
            String storagePath = dateDir + "/" + savedFilename;
            String fullPath = BASE_STORAGE_PATH + storagePath;

            file.transferTo(new File(fullPath));

            String drawingCode = "DRW-" + System.currentTimeMillis();
            Drawing drawing = new Drawing();
            drawing.setDrawingCode(drawingCode);
            drawing.setDrawingName(originalFilename);
            drawing.setFileFormat(extension.replace(".", "").toLowerCase());
            drawing.setFileSize(file.getSize());
            drawing.setStoragePath(storagePath);
            drawing.setPreviewPath(null);
            drawing.setPreviewStatus("NONE");
            drawing.setLatestVersion("V1.0");
            drawing.setMaterialId(materialId);
            drawing.setCreatedBy(uploadedBy);
            drawing.setCreatedAt(new Date());
            drawingMapper.insert(drawing);

            logger.info("图纸上传成功: drawingCode={}, fileName={}", drawingCode, originalFilename);
            return drawing;
        } catch (IOException e) {
            logger.error("文件上传失败", e);
            throw new BusinessException("文件上传失败: " + e.getMessage());
        }
    }

    /**
     * 批量上传多个图纸文件，根据文件名中的图号自动匹配物料。
     * <p>
     * 文件命名规范："ED2.1-1325-10001-25 框架床身(内置机箱）25轨.pdf"
     * 第一个空格前的部分为图号，用于匹配物料的 drawing_no 或 specification 字段。
     *
     * @param files      多个上传文件
     * @param uploadedBy 上传用户ID
     * @return 匹配结果统计（total/matched/unmatched/skipped/details/drawings）
     */
    public Map<String, Object> batchUpload(MultipartFile[] files, Long uploadedBy) {
        if (files == null || files.length == 0) {
            throw new BusinessException("上传文件不能为空");
        }

        List<Map<String, Object>> details = new ArrayList<>();
        List<Drawing> uploadedDrawings = new ArrayList<>();
        int matched = 0;
        int unmatched = 0;
        int skipped = 0;

        // 缓存：图号 → 物料，避免重复查询
        Map<String, Material> materialCache = new HashMap<>();

        for (int i = 0; i < files.length; i++) {
            MultipartFile file = files[i];
            String fileName = file.getOriginalFilename();
            if (fileName == null) {
                fileName = "unknown_" + i;
            }

            // 检查扩展名
            String extension = getExtension(fileName);
            if (!SUPPORTED_EXTENSIONS.contains(extension)) {
                skipped++;
                logger.warn("批量上传：跳过不支持的文件格式: {}", fileName);
                continue;
            }

            // 提取图号（文件名第一个空格前的部分，去掉扩展名）
            String drawingNo = extractDrawingNo(fileName);

            // 查找匹配物料
            Material material = null;
            if (drawingNo != null && !drawingNo.isEmpty()) {
                material = materialCache.get(drawingNo);
                if (material == null && !materialCache.containsKey(drawingNo)) {
                    material = materialMapper.findByDrawingNo(drawingNo);
                    materialCache.put(drawingNo, material);
                }
            }

            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("fileName", fileName);
            detail.put("drawingNo", drawingNo);
            detail.put("format", extension);

            if (material != null) {
                matched++;
                detail.put("matched", true);
                detail.put("materialId", material.getId());
                detail.put("materialName", material.getMaterialName());
                detail.put("materialCode", material.getMaterialCode());

                try {
                    Drawing drawing = uploadSingleFile(file, material.getId(), uploadedBy);
                    uploadedDrawings.add(drawing);
                    detail.put("drawingId", drawing.getId());
                } catch (Exception e) {
                    logger.error("批量上传：文件保存失败: {}", fileName, e);
                    detail.put("matched", false);
                    detail.put("error", e.getMessage());
                    unmatched++;
                    matched--;
                }
            } else {
                unmatched++;
                detail.put("matched", false);
                detail.put("error", "未找到图号匹配的物料");
            }

            details.add(detail);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", files.length);
        result.put("matched", matched);
        result.put("unmatched", unmatched);
        result.put("skipped", skipped);
        result.put("details", details);
        result.put("drawings", uploadedDrawings);

        logger.info("批量上传完成：共{}个文件，匹配{}个，未匹配{}个，跳过{}个",
                files.length, matched, unmatched, skipped);
        return result;
    }

    /**
     * 同步回写每个物料最新图纸的「图号」到 ERP 图号字段（PictureNumber）。
     * <p>
     * 取每个物料 created_at 最新的一张图纸的 drawing_name，再用 extractDrawingNo 提取纯图号
     * （ERP 的 PictureNumber 只允许英文/数字/英文符号，完整文件名含中文会被拒绝）。
     * 同步执行，ERP 不可达时记录失败并继续下一个物料，失败信息返回给调用方提示用户。
     * 上传本身已落库，回写失败不回滚上传。
     *
     * @param materialIds 本次上传涉及的物料ID集合（内部去重）
     * @return {success, failed, skipped, details:[{materialCode, materialName, pictureNumber, ok, error}]}
     */
    public Map<String, Object> writebackPictureNumber(Set<Long> materialIds) {
        int success = 0;
        int failed = 0;
        int skipped = 0;
        List<Map<String, Object>> details = new ArrayList<>();

        if (materialIds != null && !materialIds.isEmpty()) {
            for (Long materialId : materialIds) {
                Map<String, Object> d = new LinkedHashMap<>();
                if (materialId == null) {
                    continue;
                }
                Material material = materialMapper.findById(materialId);
                if (material == null || material.getMaterialCode() == null || material.getMaterialCode().isEmpty()) {
                    skipped++;
                    d.put("materialId", materialId);
                    d.put("ok", false);
                    d.put("error", "物料不存在或缺少物料编码");
                    details.add(d);
                    continue;
                }
                // findByMaterialId 已按 created_at DESC 排序，取第一条即最新图纸
                List<Drawing> drawings = drawingMapper.findByMaterialId(materialId);
                String latestName = (drawings == null || drawings.isEmpty())
                        ? null : drawings.get(0).getDrawingName();
                // ERP 的 PictureNumber 只允许英文/数字/英文符号；与上传匹配同源，
                // 取文件名第一个空格前的纯图号（如 ED3.2-1530-10002），不回写含中文的完整文件名。
                String pictureNumber = extractDrawingNo(latestName);
                d.put("materialCode", material.getMaterialCode());
                d.put("materialName", material.getMaterialName());
                d.put("pictureNumber", pictureNumber);
                if (pictureNumber == null || pictureNumber.isEmpty()) {
                    skipped++;
                    d.put("ok", false);
                    d.put("error", "该物料无图纸文件或无法提取图号");
                    details.add(d);
                    continue;
                }
                try {
                    erpMaterialSyncService.syncPictureNumber(material.getMaterialCode(), pictureNumber);
                    success++;
                    d.put("ok", true);
                } catch (Exception e) {
                    failed++;
                    d.put("ok", false);
                    d.put("error", e.getMessage());
                    logger.error("ERP图号回写失败: materialCode={}, pictureNumber={}",
                            material.getMaterialCode(), pictureNumber, e);
                }
                details.add(d);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", success);
        result.put("failed", failed);
        result.put("skipped", skipped);
        result.put("details", details);
        return result;
    }

    /**
     * 异步提交 ERP 图号回写：上传请求立即返回，实际 update.do 调用在独立线程池执行。
     * 结果只写日志，不进入上传响应；回写失败不回滚上传，可用手动「回写图号到ERP」补录。
     *
     * @param materialIds 本次上传涉及的物料ID集合（内部做快照去重）
     */
    public void writebackPictureNumberAsync(Set<Long> materialIds) {
        if (materialIds == null || materialIds.isEmpty()) {
            return;
        }
        final Set<Long> ids = new HashSet<>(materialIds);
        try {
            writebackExecutor.submit(() -> {
                try {
                    Map<String, Object> result = writebackPictureNumber(ids);
                    logger.info("ERP图号回写(异步)完成：物料{}个，成功{}，失败{}，跳过{}",
                            ids.size(), result.get("success"), result.get("failed"), result.get("skipped"));
                    Object detailsObj = result.get("details");
                    if (detailsObj instanceof List) {
                        for (Object item : (List<?>) detailsObj) {
                            if (item instanceof Map) {
                                Map<?, ?> d = (Map<?, ?>) item;
                                if (Boolean.FALSE.equals(d.get("ok"))) {
                                    logger.warn("ERP图号回写(异步)失败明细：materialCode={}, error={}",
                                            d.get("materialCode"), d.get("error"));
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    logger.error("ERP图号回写(异步)任务异常", e);
                }
            });
            logger.info("ERP图号回写已提交后台执行：物料 {} 个", ids.size());
        } catch (Exception e) {
            // 提交失败绝不影响上传结果
            logger.warn("ERP图号回写提交失败（不影响上传）：{}", e.getMessage());
        }
    }

    @PreDestroy
    public void shutdownWritebackExecutor() {
        writebackExecutor.shutdown();
    }

    /**
     * 从文件名中提取图号。
     * 规则：去掉扩展名后，取第一个空格前的部分。
     * 例如："ED2.1-1325-10001-25 框架床身(内置机箱）25轨.pdf" → "ED2.1-1325-10001-25"
     * <p>
     * public static：ERP 图号回写也复用此方法，保证「上传匹配」与「回写 ERP」口径同源。
     */
    public static String extractDrawingNo(String fileName) {
        if (fileName == null || fileName.isEmpty()) {
            return null;
        }
        // 去掉扩展名
        String nameWithoutExt = fileName;
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex > 0) {
            nameWithoutExt = fileName.substring(0, dotIndex);
        }
        // 取第一个空格前的部分
        int spaceIndex = nameWithoutExt.indexOf(' ');
        if (spaceIndex > 0) {
            return nameWithoutExt.substring(0, spaceIndex).trim();
        }
        // 没有空格则用整个文件名（去掉扩展名）
        return nameWithoutExt.trim();
    }

    /**
     * 获取文件扩展名（小写，不含点）
     */
    private String getExtension(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf(".") + 1).toLowerCase();
    }

    public String download(Long drawingId) {
        Drawing drawing = drawingMapper.findById(drawingId);
        if (drawing == null) {
            throw new BusinessException("图纸不存在");
        }
        return BASE_STORAGE_PATH + drawing.getStoragePath();
    }

    public List<Drawing> getByBomNodeId(Long bomNodeId) {
        return drawingMapper.findByBomNodeId(bomNodeId);
    }

    public List<Drawing> getByMaterialId(Long materialId) {
        return drawingMapper.findByMaterialId(materialId);
    }

    public List<Drawing> search(String keyword) {
        return drawingMapper.search(keyword);
    }

    public Drawing getById(Long id) {
        return drawingMapper.findById(id);
    }
}
