# BOM 图纸管理系统 —— Windows Server 2019 部署文档

> 技术栈：Spring Boot 2.7.18（内嵌 Tomcat 9 / `javax.servlet`）+ MyBatis-Plus 3.5.7 + SQL Server 2019 + Druid
> 前端：Vue 3 + Vite，构建为静态资源由 nginx 托管
> 打包形态：**可执行 JAR**（单文件部署，无需外置 Tomcat）

---

## 1. 架构与部署拓扑

```
[ 浏览器 ]  ──HTTP 80──▶  [ nginx for Windows ]
                                │  /            └── 静态文件：Vue dist
                                │  /api/**      └── 反向代理 ──▶ [ Spring Boot JAR :8080 ]
                                                                      │
                                                                      └──▶ [ SQL Server 2019 :1433 / BOM_DB ]
```

- 后端只提供 `/api/**` 接口；前端页面与静态资源由 nginx 直接返回。
- 后端注册为 Windows 服务（WinSW），开机自启、崩溃自动重启。
- 密钥放在 jar 同目录的**明文 `application.yml`**（已 gitignore，不进版本库），无需环境变量注入；改配置重启服务即生效。

---

## 2. 环境要求

| 组件 | 版本 | 说明 |
|------|------|------|
| Windows Server | 2019 | 64 位 |
| JDK | 8uXXX 64-bit（或 11/17） | Spring Boot 2.7 支持 Java 8–19；需 `java` 在 PATH |
| SQL Server | 2019 | 数据库引擎，混合验证模式 |
| Maven | 3.6+ | 仅构建机需要 |
| Node.js | 18+ | 仅构建前端需要（含 npm） |
| nginx | for Windows 1.24+ | 托管前端 + 反向代理 |
| WinSW | v2/v3 (x64) | 将 JAR 注册为 Windows 服务 |

> 构建机与部署机可同一台，也可分开：只需把 `bom-drawing-system.jar` 与 `frontend/dist` 拷贝到服务器。

---

## 3. 数据库准备（SQL Server 2019）

### 3.1 安装与网络
1. 安装 SQL Server 2019 数据库引擎，身份验证选**混合模式**，设置 `sa` 密码（该密码即后续的 `JDBC_PASSWORD`）。
2. 打开 **SQL Server Configuration Manager** → *SQL Server Network Configuration* → *Protocols for MSSQLSERVER* → **TCP/IP** → 启用（Yes）。
3. 同窗口 *TCP/IP* → *IP Addresses* → 拉到 **IPAll** → `TCP Port = 1433`（清空 TCP Dynamic Ports）。
4. 重启 **SQL Server (MSSQLSERVER)** 服务使配置生效。
5. **Windows 防火墙** → 高级设置 → 入站规则 → 新建规则 → 端口 → TCP 1433 → 允许。

### 3.2 建库与建表
用 SSMS 或 `sqlcmd` 依次执行项目 `sql/` 目录下的脚本：

```sql
-- 01_create_database.sql   建库 BOM_DB（建议排序规则 Chinese_PRC_CI_AS）
-- 02_create_requisition.sql
-- 03_erp_material.sql / 03_update_roles.sql / 04_erp_have_drawing.sql
-- 05_erp_sync_cursor.sql
```

> 若使用专用应用账号（而非 `sa`），请在 BOM_DB 中创建登录名并映射为 db_owner（或最小必需权限）。

---

## 4. 构建

在**构建机**上（仓库根目录）：

```bat
build.bat
```

或手动：

```bat
mvn clean package -DskipTests
cd frontend && npm install && npm run build
```

产物：
- 后端：`backend\target\bom-drawing-system.jar`（finalName=`bom-drawing-system`）
- 前端：`frontend\dist\`

> ⚠️ 本环境未能联网执行 `mvn` 验证编译，请在构建机上执行 `mvn clean package` 确认通过后，
> 再将 jar 部署到服务器。如编译报错，按错误修正后重新打包（迁移已尽量保持与现有代码兼容）。

---

## 5. 配置（jar 同目录明文 application.yml）

配置采用**明文配置文件**，不使用环境变量注入：部署包 = `bom-drawing-system.jar` + 同目录 `application.yml`，
拷到任何机器改改 yml 即可运行，可读性与可移植性最好。

- 源码 `backend/src/main/resources/application.yml` 编译进 jar，提供**默认明文配置**（密码/密钥留空），可入库、可读。
- 部署时在 jar **同目录**放 `application.yml`，Spring Boot 自动优先加载外部文件，按属性覆盖 jar 内同名项，**无需重新打包**。
- 外部 `application.yml` 含真实密钥，已在 `.gitignore` 中忽略（`deploy/windows/application.yml`），**绝不入库**。
- 模板 `deploy/windows/application.example.yml` 不含真实密钥，可入库。

**部署步骤**：把 `application.example.yml` 复制为 `application.yml`，与 jar 放同一目录，填真实值：

| 配置项 | 说明 | 值 |
|--------|------|-----|
| `spring.datasource.druid.url` | SQL Server 连接串 | `jdbc:sqlserver://localhost:1433;databaseName=BOM_DB;encrypt=false;trustServerCertificate=true;sendStringParametersAsUnicode=true` |
| `spring.datasource.druid.username` | 数据库账号 | `sa` |
| `spring.datasource.druid.password` | 数据库密码 | （由 DBA 提供） |
| `erp.base-url` | 正航 ESB 地址 | `http://10.1.1.10:860` |
| `erp.appid` | ERP 应用 ID | （由正航提供） |
| `erp.appsecret` | ERP 密钥 | （由正航提供） |

> `start.bat` 与 `install-service.bat` 启动/安装前会预检同目录 `application.yml` 是否存在，缺失时给出明确提示。
> 改配置后**重启服务**即生效（服务进程启动时读取外部配置文件）。
> 端口、连接池、progid、订阅开关等其余配置用 jar 内默认值即可；如需覆盖，在同一 yml 里加对应项。
>
> ⚠️ **若外部 `application.yml` 缺失**，jar 内默认密码为空，启动会报 SQL Server 登录失败——把配置文件补齐即可，不要改源码回填密钥。
> 2026-12-21 起 ERP 生产环境切换至 10.1.1.10:860，功能编号 `progid=MaterialData`（不再是 Mat01）。
> 订阅同步已关闭（物料只走「物料类别配置 → 按类别同步」），无需配置 ERP 订阅回调地址。

---

## 6. 部署后端（JAR + WinSW 服务）

1. 在服务器建目录 `C:\apps\bom-drawing-system\`。
2. 拷贝：
   - `bom-drawing-system.jar`
   - `deploy\windows\bom-drawing-system.xml`
   - 从 https://github.com/winsw/winsw/releases 下载 `WinSW-x64.exe`，重命名为 **`bom-drawing-system.exe`**，与本目录其余文件同级。
3. 以**管理员**身份运行：
   ```bat
   cd C:\apps\bom-drawing-system
   install-service.bat
   ```
4. 启动服务（可在 `services.msc` 中找到 “BOM Drawing System”，或命令）：
   ```bat
   bom-drawing-system.exe start
   ```
5. 验证：
   - 日志：`C:\apps\bom-drawing-system\logs\bom-system.log`（应用日志）与 `bom-drawing-system.out.log`（WinSW 捕获的控制台）。
   - 接口探活：`curl http://localhost:8080/api/...`（注意登录类接口已放行）。

常用命令：
```bat
bom-drawing-system.exe stop      # 停止
bom-drawing-system.exe restart   # 重启
uninstall-service.bat            # 卸载服务
```

---

## 7. 部署前端（nginx）

1. 建目录 `C:\apps\bom-drawing-system\frontend\`，将 `frontend\dist\` 整个拷贝到 `...\frontend\dist`。
2. 安装 **nginx for Windows**，将 `deploy\nginx\bom-drawing-system.conf` 复制到 `nginx\conf\`。
3. 在 `nginx\conf\nginx.conf` 的 `http { ... }` 内添加：
   ```nginx
   include bom-drawing-system.conf;
   ```
4. 以管理员身份启动 nginx：
   ```bat
   cd C:\apps\nginx
   start nginx.exe
   ```
5. 验证：浏览器访问 `http://<服务器IP>/`，应能打开登录页；接口请求走 `/api/**` 被代理到后端。

> 若 80 端口被 IIS 占用，可改 `listen 80;` 为其他端口（如 8081），或停用 IIS 的默认站点。

---

## 8. 建议目录结构

```
C:\apps\
├── bom-drawing-system\
│   ├── bom-drawing-system.jar
│   ├── bom-drawing-system.exe        (WinSW)
│   ├── bom-drawing-system.xml        (WinSW 配置)
│   ├── logs\                          (应用/服务日志)
│   └── frontend\
│       └── dist\                      (Vue 构建产物)
└── nginx\
    └── conf\
        ├── nginx.conf
        └── bom-drawing-system.conf
```

---

## 9. 运维与故障排查

### 日志
- 应用日志：`C:\apps\bom-drawing-system\logs\bom-system.log`（按天滚动，保留 30 天）。
- 服务控制台：`bom-drawing-system.out.log` / `bom-drawing-system.err.log`（WinSW 生成）。
- nginx 日志：`nginx\logs\access.log` / `error.log`。
- **日志编码（两路不同，有意为之）**：`CONSOLE` appender 输出 **GBK**，匹配中文 Windows `cmd` 代码页 cp936——命令行窗口与 WinSW 捕获的 `bom-drawing-system.out.log` 用记事本直接打开即中文正常；`FILE` appender（`logs/bom-system.log`）保持 **UTF-8**，用 **VS Code / Notepad++ / 现代记事本**打开即正常。若希望命令行窗口也走 UTF-8，改用 `start.bat`（内置 `chcp 65001`）或 Windows Terminal，并将 `backend/src/main/resources/logback-spring.xml` 的 CONSOLE charset 改回 UTF-8 即可。

### 端口冲突
- 若 8080 被占用：在 jar 同目录 `application.yml` 里加 `server.port: 8090`（无需重新打包），并同步修改 nginx `proxy_pass` 的端口，然后重启服务。
- nginx 80 被占用：见第 7 步。

### 常见错误
| 现象 | 原因 / 处理 |
|------|--------------|
| 启动报 `datetime2` / `无效的列类型` | 必须保留 `mybatis-plus.configuration.jdbc-type-for-null: NULL`（已在 application.yml 配置），确保未误删。 |
| 连接 SQL Server 报 TLS / 加密错误 | 开发用 `encrypt=false;trustServerCertificate=true`；生产启用 TLS 时改 `encrypt=true` 并配置证书/信任。 |
| API 返回 401 | 未携带/已失效 token；登录、注册、公开分享、下载、ERP 订阅接口已放行。 |
| API 返回 403 | 写操作需 `ADMIN`/`ENGINEER` 角色（见 RoleInterceptor 映射）。 |
| 服务启动即退出 | 查 `bom-drawing-system.out.log`：多为 `java` 未在 PATH、或 jar 同目录缺 `application.yml`（密钥为空导致登录失败）。 |
| SQL Server 登录失败 / 密码为空 | jar 同目录缺 `application.yml`（源码默认值密码为空）。复制 `application.example.yml` 为 `application.yml` 填真实值后重启；脚本已内置预检。 |
| 启动报 `connect error, url ${JDBC_URL}` | 旧版本（纯 `${ENV_VAR}` 占位、未注入环境变量）的报错。当前版本已改为 jar 同目录明文配置，不应再出现；若出现说明跑的是旧 jar，请替换为最新构建产物。 |
| 前端页面白屏/刷新 404 | 确认 nginx `location /` 有 `try_files $uri $uri/ /index.html;`（SPA 路由兜底）。 |

### 升级流程
1. 构建机重新 `build.bat` 生成新 jar / dist。
2. 停止服务：`bom-drawing-system.exe stop`。
3. 替换 `bom-drawing-system.jar` 与 `frontend\dist`。
4. 启动服务：`bom-drawing-system.exe start`；如改了 nginx 配置需 `nginx -s reload`。

---

## 10. 迁移说明（本次改造要点）

- 由 **Spring MVC + MyBatis（WAR）** 改造为 **Spring Boot 2.7 + MyBatis-Plus（可执行 JAR）**。
- 移除 `web.xml`、`spring/spring-context.xml`、`spring/spring-mvc.xml`、`jdbc.properties`、`erp.properties`、`DruidConfig.java`；
  数据源/MyBatis-Plus/拦截器/上传限制/日志 全部改为 `application.yml` + Java 配置（`BomDrawingSystemApplication`、`WebMvcConfig`、`MybatisPlusConfig`）。
- 8 个实体加 `@TableName/@TableId/@TableField` 注解；7 个 Mapper 接口继承 `BaseMapper<T>`（原有 XML Mapper 语句保留，与 BaseMapper 共用）。
- 兼容 XML Mapper 中的物理分页/联表 SQL；MyBatis-Plus 分页拦截器为 `BaseMapper`/`QueryWrapper` 分页提供支撑。
- 配置走 `application.yml` 明文：jar 内为默认配置（密钥留空），部署时 jar 同目录 `application.yml` 覆盖；不使用环境变量注入。

---

## 11. ERP 实时同步回调地址割接（上线必做）

> **为什么必须改**：改造前 WAR 包的 context-path 由文件名决定为 `/bom`；改造后 Spring Boot 的
> `server.servlet.context-path: /`，接口根路径**去掉了 `/bom`**。ERP 侧的「消息订阅 / 实时推送」
> 回调地址如果仍是旧地址，ERP 推送会命中 404，**实时同步失效**。
> 注意：**定时轮询不受影响**——轮询由本系统主动发起，走 `ERP_BASE_URL`（ESB），与回调地址无关。

### 11.1 地址对照

| 项 | 改造前（WAR） | 改造后（JAR） |
|----|---------------|---------------|
| 旧回调地址 | `http://192.168.40.75:8080/bom/api/erp/subscribe/material` | — |
| 新回调地址（直连后端） | — | `http://192.168.40.75:8080/api/erp/subscribe/material` |
| 新回调地址（走 nginx，nginx 部署于 10.1.1.15:80） | — | `http://10.1.1.15/api/erp/subscribe/material` |

- 对应后端路由：`ErpSubscribeController` 类 `@RequestMapping("/api/erp/subscribe")` + `@PostMapping("/material")`。
- 前端 `baseURL=/api` 本来就不带 `/bom`，**前端无需改动**。

### 11.2 操作清单

1. 登录 ERP 订阅管理界面，把「站点网址 / 调用 API」中的回调地址改为上面的**新地址**。
   - ⚠️ 确认路径完整为 `.../subscribe/material`，不要写成被截断的 `mater`（少 `ial` 会 404）。
2. 保存后，在 ERP 侧手动触发一次物料变更或测试推送，观察后端日志
   `com.bom.erp.ErpSubscriptionService` 是否出现 `ERP订阅…` / `processNotification` 相关记录。
3. 核对订阅号：`sscrid=MA01` 须与 `application.yml` 的 `erp.subscribe.sscrid` 一致；
   若启用签名校验，须保证 ERP 侧登记的 `X-Subscribe-Secret` 与系统侧一致。

### 11.3 验证

- 后端日志出现实时同步记录 = 回调已接通。
- 仍 404 时先 curl 确认后端可达：
  ```bat
  curl http://192.168.40.75:8080/api/erp/subscribe/status
  ```
- 若走 nginx 后仍不通，检查 nginx 的 `location /api/ ` 代理是否指向后端 `http://192.168.40.75:8080`（本例 nginx 与后端跨机，非 `127.0.0.1`）。

---

## 12. ERP 订阅同步修复部署与游标重置（排障清单）

> 已知两类故障，均已修复并合入 `main`：
> - **(a) 增量游标不前进**：旧逻辑取响应根级空字段做水位，导致每轮重拉同一批（提交 `9e9b954`）。
> - **(b) 兜底轮询静默失效（"只有重启才同步"）**：Spring 默认调度线程池=1，全系统仅一个 `@Scheduled` 任务；
>   该轮在 `ErpApiClient.sscrQuery`（ERP `10.1.1.15:860`）卡死（半开连接 / 旧包无限翻页）时占用唯一调度线程，
>   后续所有轮询排队不起跑（提交 `82f56a8`：拉取改独立线程池 + `poll.timeout-sec` 硬超时兜底 + `MAX_PULL_PAGES` 翻页上限）。

### 12.1 部署步骤（含构建）

1. **构建机打包**（本环境 Maven 不可用，必须上构建机）：
   ```bat
   mvn clean package -DskipTests
   ```
   产物 `backend\target\bom-drawing-system.jar` 已内含 `9e9b954` + `82f56a8`。
2. 停止服务 → 替换 `bom-drawing-system.jar` → 启动（见第 6 / 9 节升级流程）。

### 12.2 重置增量游标（部署后必做）

游标 `material.MA01.timestamp` 可能停留在旧值（如 `2018-01-01 00:00:00`）。若不重置，重启后会从该时间戳回放大量历史异动；
修复后游标由明细级水位正确推进，重置为当前时间即可从"现在"开始增量：

```sql
UPDATE erp_sync_cursor
SET cursor_value = CONVERT(varchar, GETDATE(), 120)
WHERE cursor_key = 'material.MA01.timestamp';

-- 确认游标行存在：
SELECT * FROM erp_sync_cursor WHERE cursor_key LIKE 'material.MA01.%';

-- 如需从头全量追（谨慎，会回放全部历史异动）：
-- UPDATE erp_sync_cursor SET cursor_value = '2018-01-01 00:00:00' WHERE cursor_key = 'material.MA01.timestamp';
```

### 12.3 核对实时回调（消息订阅）

参考第 11 节，重点确认：

1. ERP 订阅管理里回调地址为**当前部署地址** `.../api/erp/subscribe/material`，未被旧 `/bom` 前缀或旧 IP/端口拖累。
2. `erp.subscribe.secret`（`application.yml` 默认空）：若部署环境被设为**非空**，ERP 回调必须带 `X-Subscribe-Secret` 头，
   否则 `ErpSubscribeController` 返回 `401 订阅密钥校验失败` 静默拒绝（实时同步"没了"却无感）。
3. **验证**：在 ERP 侧触发一次物料增删改，后端日志应出现
   `收到ERP订阅通知报文` → `处理ERP订阅通知` → `订阅通知直连同步完成`。

### 12.4 验证兜底轮询已恢复（关键）

- **正常**：每 5 分钟 `scheduling-1` 线程输出 `ERP订阅同步完成：新增/修改 N 条，删除 M 条，共 K 页`。
- **异常兜底（ERP 接口卡死时）**：不再静默空窗，而是输出
  `ERP订阅轮询在 240s 内未结束，强制终止本轮（ERP 接口可能卡死），等待下次调度`，且下一轮仍会尝试
  → 表明调度线程不再被长期占用（修复生效）。
- **仍静默失效**：若连续 10+ 分钟无任何 `scheduling-1` / `ERP订阅同步完成` 日志，说明仍有阻塞，
  需查 ERP `10.1.1.10:860` 连通性与 `ErpApiClient` 的 `connect-timeout`(10s) / `read-timeout`(120s)。

### 12.5 相关配置项

| 配置（application.yml） | 默认 | 说明 |
|--------------------------|------|------|
| `erp.subscribe.enabled` | `true` | 订阅同步总开关 |
| `erp.subscribe.poll.enabled` | `true` | 5 分钟兜底轮询开关 |
| `erp.subscribe.poll.interval-ms` | `300000` | 轮询间隔（毫秒） |
| `erp.subscribe.poll.timeout-sec` | `240` | 单轮硬超时（`82f56a8` 新增；ERP 卡死时保护调度线程） |
| `erp.subscribe.sscrid` | `1000` | 订阅号（2026-12-21 起由 MA01 改为 1000），须与 ERP 侧一致 |
| `erp.subscribe.secret` | （空） | 回调密钥；非空时 ERP 须带 `X-Subscribe-Secret` 头 |

---

## 13. 生产环境切换与 ERP 接口升级（2026-12-21 上线必做）

本次切换：部署机 → `10.1.1.10`；ERP ESB → `10.1.1.10:860`；功能编号 `Mat01` → `MaterialData`；
并按最新接口文档补齐物料图号/名称类字段。**物料同步规则改为「只同步管理员配置的物料类别」，
订阅轮询/回调全量通道已关闭**（详见 13.3）。

### 13.1 数据库升级（在 10.1.1.10 的 BOM_DB 执行）

```sql
-- 幂等脚本：新增物料类型名称/类别名称/单位名称列，并清理旧订阅号游标
sqlcmd -S localhost -E -d BOM_DB -I -i 06_material_erp_extended_fields.sql
-- 移除冗余的 ERP 图纸标记列（业务规则：图号非空即代表有图纸）
sqlcmd -S localhost -E -d BOM_DB -I -i 07_drop_erp_have_drawing.sql
-- 新增物料类别同步配置表（管理员配置要同步的 ERP 物料类别，可配多个）
sqlcmd -S localhost -E -d BOM_DB -I -i 08_material_category_config.sql
-- 给类别配置表的 category_id 加唯一索引（防重复配置；由单类别升级为多类别时执行）
sqlcmd -S localhost -E -d BOM_DB -I -i 09_category_config_unique.sql
```
> 06 脚本会在 `material` 表新增 `material_type_name` / `material_category_name` / `unit_name` 三列，
> 并 `DELETE FROM erp_sync_cursor WHERE cursor_key LIKE 'material.MA01.%'`。**这三列必须存在，否则按类别同步会因
> `列名 'material_type_name' 无效` 100% 失败（真实类别测试已验证）。**
> 07 脚本删除 `material.erp_have_drawing` 列——新规则以「ERP 图号 PictureNumber 非空」代表有图纸。
> 08 脚本建类别配置表；09 脚本给 `category_id` 加唯一索引并清理历史重复行。

### 13.2 部署配置（jar 同目录 application.yml，无环境变量）

复制 `deploy/windows/application.example.yml` 为 `application.yml`，与 jar 放同一目录，填真实值：

| 配置项 | 生产值 |
|--------|--------|
| `spring.datasource.druid.url` | `jdbc:sqlserver://localhost:1433;databaseName=BOM_DB;encrypt=false;trustServerCertificate=true;sendStringParametersAsUnicode=true` |
| `spring.datasource.druid.username` | `sa` |
| `spring.datasource.druid.password` | （DBA 提供） |
| `erp.base-url` | `http://10.1.1.10:860` |
| `erp.appid` | （正航提供，生产新值） |
| `erp.appsecret` | （正航提供，生产新值） |

> `application.yml` 已被 gitignore，不进版本库；改配置后重启服务生效，无需重新打包。详见第 5 节。

### 13.3 物料同步规则（重要：订阅通道已关闭）

**本系统只同步管理员配置的物料类别，不同步 ERP 全库物料。** 因此：

- `application.yml` 中 `erp.subscribe.enabled=false`、`erp.subscribe.poll.enabled=false`（Java 侧默认值同样为 false）。
- 定时任务 `scheduledPull` 和回调接口 `/api/erp/subscribe/material` 均已停用，不会再触发 `sscrquery` 全量拉取。
- **ERP 侧无需配置订阅回调地址**（配了也会被本系统拒绝，提示「订阅同步未启用」）。
- 物料进入本系统的唯一方式：管理员在「物料类别配置」新增类别 → 保存后自动按 `MaterialCategoryId = '类别代码'` 拉取该类别全部物料。
- ERP 后续新增物料：若属于已配置类别，在配置页点「重新同步」或图纸页点「ERP物料同步」；若是新类别，新增该类别配置即可自动拉取。

> 背景：`sscrquery` 接口无类别过滤，无游标时从 `init-timestamp`（2018-01-01）全量重拉。
> 真实类别测试时订阅轮询曾在 1 分钟内灌入 18000+ 条全库物料，与「只同步已配置类别」冲突，故彻底关闭。

### 13.4 验证清单

1. jar 同目录存在 `application.yml`（真实密钥已填），启动日志无数据源/登录失败。
2. 启动日志**不再**出现 `ERP 认证成功` / `订阅同步` 相关轮询日志（订阅已关闭）；`GET /api/erp/subscribe/status` 返回 `enabled=false`。
3. `material` 表抽样：`drawing_no`（图号）、`material_category_name` 有 ERP 同步值。
4. 上传图纸文件名按图号能匹配到物料（验证 PictureNumber → drawing_no 生效）。
5. 上传图纸后观察上传结果弹窗提示「ERP图号回写成功 N 个」；到 ERP 核对对应物料 `PictureNumber`（图号）已写入最新图纸文件名。
6. 物料列表不再显示「ERP图纸标记」列；选中物料点「回写图号到ERP」可手动重推。
7. `material` 表确认 `erp_have_drawing` 列已删除（07 脚本）；`material_category_config` 表已创建（08 脚本）且 `category_id` 有唯一索引（09 脚本）。
8. 管理员登录 →「物料类别配置」新增类别（如 `10090600`/激光丝杠）保存，提示「类别已保存，物料同步完成：拉取 31 条…」，`material` 表出现该类别物料。
9. 再新增第二个类别，两个类别物料都在；重复添加同一类别代码只更新不重复插入（唯一约束生效）。
10. 单个类别「重新同步」只影响该类别；「删除」类别后配置列表移除，已同步物料保留。
11. 图纸管理页「ERP物料同步」按钮一次性同步全部已配置类别；未配置时提示先去配置。
12. **关键**：等待 5 分钟以上，`material` 表行数不应无端增长（确认订阅轮询确实关闭，无全量灌库）。
