# 宠物寄养平台后端

## 本地启动

使用 JDK 21、MySQL 8.0.16 或更新版本，以及项目自带的 Maven Wrapper。先创建数据库并授予连接账号权限。Spring Boot 启动时，Flyway 会应用 `src/main/resources/db/migration` 中的迁移，并将版本和校验和写入 `flyway_schema_history`。空库会自动建立业务表并写入平台默认配置。 [初始迁移](src/main/resources/db/migration/V1__initial_schema.sql)

空库可以使用以下 SQL 创建。项目根目录的 `init.sql` 与 `migrations/001_*.sql` 至 `003_*.sql` 作为旧版手动初始化和迁移脚本保留。Flyway 接管后，结构变更通过新版本的 Flyway 脚本交付。

```sql
CREATE DATABASE IF NOT EXISTS pet_foster
    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
```

在 PowerShell 7 中从 `backend` 目录启动。下面的变量只作用于当前会话及其子进程。数据库账号须具备业务表所需的读写权限。

```powershell
$env:DB_URL = 'jdbc:mysql://127.0.0.1:3306/pet_foster'
$env:DB_USERNAME = 'pet_foster_app'
$env:DB_PASSWORD = Read-Host -MaskInput '数据库密码'
$env:JWT_SECRET = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
$env:BOOTSTRAP_ADMIN_PHONE = Read-Host '首个管理员手机号'
$env:BOOTSTRAP_ADMIN_PASSWORD = Read-Host -MaskInput '首个管理员密码'
.\mvnw.cmd spring-boot:run
```

默认为 `local`，监听 8080。初始化管理员需要至少 12 字符且最多 72 UTF-8 字节的密码。首次启动成功后可清除两项 `BOOTSTRAP_ADMIN_*` 凭据变量。使用相同凭据重复启动可安全复用管理员。如果手机号已属于其它账号、账号已禁用或密码不符，初始化报错。按需设置 `BOOTSTRAP_ADMIN_ASSISTANT_READ=true` 可给经验证的初始化管理员授予客服消息明文权限。普通注册只允许 `CUSTOMER` 和 `INSTITUTION`，客户注册时同步创建零余额钱包。

`JWT_SECRET` 最少 32 字节，重启后需保留现有令牌时使用同一个环境密钥。默认有效期 30 分钟，可用 `JWT_TTL` 调整到 1 秒至 1 小时。JWT 签发后每次受保护请求会重新读取账号状态，账号禁用期间既有 JWT 返回 `401`。使用 `SPRING_PROFILES_ACTIVE=prod` 启用生产配置，显式提供数据源、JWT 密钥和允许跨域的前端来源 `CORS_ALLOWED_ORIGINS`。

IntelliJ IDEA 打开仓库根目录后，在 Maven 面板关联 `backend/pom.xml` 并同步。`FosterApplication` 的主类是 `com.pawneighbors.foster.FosterApplication`，运行配置使用 Maven 导入的 `foster` 模块类路径及 JDK 21，而不是根目录 `pet-foster` 模块。数据库等变量在本地会话或私有运行配置中提供，不提交 `.idea`、`.env` 或 `application-local.yml`。

## 将已有数据库交给 Flyway

确认 `DB_URL` 指向已有本项目业务表、且没有 `flyway_schema_history` 的数据库，备份后停止旧版服务。使用上面的数据库连接配置，并仅在首次启动启用基线。Flyway 将既有表视作版本 1，再顺序执行 V2 至 V15。已生成的恢复码、凭据版本和已保存的平台配置会保留。

```powershell
$env:SPRING_FLYWAY_BASELINE_ON_MIGRATE = 'true'
try {
    .\mvnw.cmd spring-boot:run
} finally {
    Remove-Item Env:SPRING_FLYWAY_BASELINE_ON_MIGRATE
}
```

迁移账号需要业务表的读写权限及创建或修改表、索引和存储过程的权限。启动后可以查询 `SELECT version, description, type, success FROM flyway_schema_history ORDER BY installed_rank;`。已有库的版本 1 记录类型为 `BASELINE`，其余为 `SQL`。V2 发现同一个账号在两张表里的昵称冲突时会停止迁移。核对并同步两处昵称后，先用同版本 Flyway 在目标库执行 `repair` 清除失败记录，再次启动。

V4 增加宠物照片关联，V5 增加模拟账务，V6 增加客服答复元数据及反馈，V15 增加套餐图片关联。已经应用的脚本须保持原样，以便 Flyway 验证校验和。应用启动先完成 Flyway 迁移，再执行管理员初始化。LangGraph4j checkpoint 表仍由 saver 管理，`demo.sql` 可在本地迁移完成后按需导入。

V11 给机构增加坐标系标记，既有经纬度数值不变，初始标记为 `LEGACY_UNVERIFIED`。这样的记录保留在普通列表和历史快照中，不参与地图标记、区域或距离筛选；机构可通过改址申请重新选点并复核。重新导入 `demo.sql` 不会覆盖已存在的机构位置；不要仅修改旧记录的坐标系标记来启用地图。

V12 增加机构店员账户绑定与员工操作审计。旧机构主账号继续作为唯一店长，无需为既有账号回填；机构、历史订单、结算和钱包归属不变。发布时先备份、应用迁移，并同时更新后端与前端；开放员工创建前确认所有旧后端已停止服务。创建店员后不要回滚到不识别 `staff_institution_id` 的后端，应前向修复。

V13 增加评价治理。V14 迁移订单聊天与可还原未读，增设咨询、阅读状态、图片绑定。发布前备份数据库和媒体，停止旧服务写入，在副本验证升级。不要同时运行两版服务。详见 [实施方案及恢复步骤](../docs/消息中心开发实施方案.md)。

V15 增加套餐环境照片与饮食图片。`media_file` 新增 `SERVICE_PACKAGE_IMAGE` 用途，`service_package_media` 保存套餐、文件、分组和顺序；一张图片只能绑定一个套餐。套餐创建和更新事务会整组替换关联，移除图片只解除关联，等待媒体清理任务回收。公开图片路由为 `GET /api/v1/services/{id}/media/{fileId}`，仅在机构审核通过、账号启用、套餐启用且未归档且图片仍绑定时返回文件。升级时先备份数据库和媒体目录；停用或归档套餐不会删除图片，恢复并重新启用后图片可再次显示。

验证带历史数据的升级时，将 `FOSTER_TEST_UPGRADE_DB_URL` 指向另一个专用空测试库，运行 `.\mvnw.cmd -Dtest=InstitutionStaffMigrationMySqlTest test`；测试先建 V11 并写入测试数据，依次升级至 V13，写入交错的新旧已读记录，再迁移至 V14。

已审核机构的店长可通过 `GET/POST /api/v1/institution/staff` 管理列表与创建，`PATCH /api/v1/institution/staff/{id}/status` 设置 `{ "disabled": true }` 或恢复，`POST /api/v1/institution/staff/{id}/password-reset` 重置。创建与重置的响应仅当次返回有效期 24 小时的临时密码。店员用手机号在机构入口登录，首次只能查看本人会话及调用 `POST /api/v1/me/password`（`currentPassword`、`newPassword`、`confirmPassword`）；改密后须重新登录。门店停用不解除平台封禁。`/api/v1/me` 与登录响应返回 `institutionRole`、`institutionId`、`permissions`、`mustChangePassword`。店员的订单列表、详情与操作响应不包含价格和退款规则快照。

公开搜索 `/api/v1/institutions` 的地理筛选使用 `coordinateSystem=GCJ02`。范围用 `west/south/east/north` 四个字段（不跨反经线），距离用 `longitude/latitude`，可搭配 `radiusKm`；两组不能同传。不带地理筛选的旧调用无需改动。新入驻的 `profile.coordinateSystem` 和改址请求的 `coordinateSystem` 均须为 `GCJ02`。已审核机构通过 `POST /api/v1/institution/location-change-requests` 送审，通过 `GET /api/v1/institution/location-change-requests/latest` 查询（无申请时 `data` 为 `null`）。审核仍走原有队列和详情；有未结束预约时通过请求返回 `409 LOCATION_CHANGE_HAS_OPEN_ORDERS`，申请保留待审。

V7 增加接单截止时间与宠物日期冲突查询索引，迁移时为已有待确认预约设置两小时窗口。新预约须在创建后两小时内确认，且截至计划入住日结束。接单和付款共用超时扫描配置。

预约网页提交时回传报价的 `quoteRevision`，价格或退款规则变化会返回 `QUOTE_CHANGED` 并重新报价。旧接口调用仍可省略该字段。同一宠物的有效预约不能有日期重叠，离店当天可开始下一笔预约。续住沿用原套餐与宠物，从原离店日创建一笔关联订单，按当时价格单独确认和支付。

V8 增加续住关联与订单沟通，V9 将既有管理员的运营操作分配为五项权限，V10 对新预约记录疫苗及特殊照护说明快照。站长可在「账号管理」授予或撤销异常订单处置、退款审核、机构审核、投诉仲裁和提现审核权限。V14 统一咨询和预约聊天，原订单消息 GET、POST 仍可用。实时信号走 STOMP 私有队列。管理看板的「预约对账与投递状态」提供只读检查。后端默认每十分钟巡检一次，有异常时写入日志。

用户登录后须生成一次性恢复码。升级前已获批旧重置且原密码已被覆盖的账号，需要由运营方核验身份后单独处理。

## 阶段 1 接口

所有接口都使用 `/api/v1` 前缀。登录后用 `Authorization: Bearer <accessToken>` 请求受保护接口。账号 ID 以字符串返回。响应体使用 `code`、`message`、`data`，成功码为 `OK`。有效的 `X-Request-Id` 随响应返回并写入日志诊断上下文，无有效值时生成请求标识。

| 方法与路径 | 用途 | 入参 |
| --- | --- | --- |
| `POST /auth/register` | 注册用户或机构账号，返回 `201` | 网页发送 `phone`、`password`、`confirmPassword`、`role`，可选 `nickname` 和 `email`。兼容旧手机号注册请求 |
| `POST /auth/login` | 三类账号登录，返回访问令牌、过期秒数和账号信息 | `identifier`（手机号、邮箱或昵称）、`role`、`password`。兼容原 `phone`、`password` 请求 |
| `GET /me/recovery-code` | 查询当前账号是否设置了恢复码 | 访问令牌 |
| `POST /me/recovery-code` | 生成恢复码，同时撤销上一枚 | 访问令牌、`currentPassword` |
| `POST /auth/recovery/complete` | 使用恢复码设置新密码并撤销旧会话 | `recoveryCode`、`newPassword`、`confirmPassword` |
| `GET /me` | 查询当前账号 | 访问令牌 |
| `GET /institution/me` | 验证机构端角色入口 | 机构访问令牌 |
| `GET /admin/settings` | 读取平台默认参数或已保存值 | 管理员访问令牌 |
| `PATCH /admin/accounts/{id}/status` | 启停用户或机构账号，状态变化与审计同事务提交 | 管理员访问令牌，`status` 为 `ACTIVE` 或 `DISABLED`，`reason` 为非空原因 |

手机号支持中国大陆手机号及 `+86` / `0086` 前缀，统一存为 11 位。错误密码、未知手机号和禁用账号在登录时返回相同业务错误。未认证或令牌失效返回 `401`，角色不足返回 `403`，不存在与跨归属的私有资源统一使用 `404`。

同一身份下邮箱或昵称匹配多个账号时，请使用手机号。恢复码由安全随机数生成，包含 192 位熵，明文仅在生成响应中显示一次，数据库只保存 SHA-256 摘要。生成时校验当前密码，15 分钟内验证失败 5 次后暂时锁定此操作。找回密码只需要恢复码，失效、已使用或未知恢复码统一返回验证失败。重置在同一事务内更新密码、消耗恢复码并提升会话版本。用户重新登录后可生成新的恢复码。

## 阶段 2 接口

| 方法与路径 | 用途 |
| --- | --- |
| `GET/PUT /me/profile` | 读取和替换本人昵称、邮箱、头像和联系偏好。手机号沿用注册账号 |
| `PUT /me/profile/avatar` | 使用本人上传的 `AVATAR` 文件更新头像，请求体为 `avatarFileId` |
| `GET/POST /pets`、`GET/PUT/DELETE /pets/{id}` | 管理本人宠物。创建和更新可传本人上传的 `PET_PHOTO` 文件 ID（`photoFileId`）。删除执行归档，列表默认只显示未归档宠物，可用 `includeArchived=true` 包含历史数据 |
| `POST /media`、`GET /media/{id}` | 上传使用 multipart 的 `purpose`、`file` 字段。PNG、JPEG 和 WebP 可用于图片，PDF 可用于资质。宠物照片可由上传者、持有该宠物预约的机构和可查看该宠物预约的管理员读取 |
| `GET/PUT /institution/profile` | 查看机构资料。机构通过审核后可更新公开资料，时区沿用通过审核时的值 |
| `POST/GET /institution/review-submissions` | 提交 `profile` 和 `documents`，或分页读取本机构审核历史。文档项含 `documentType` 与 `fileId`。驳回后提交会生成新批次 |
| `GET /admin/institutions/reviews`、`GET/PATCH /admin/institutions/reviews/{id}` | 默认列出待审批次，可传 `status`。审批提交 `decision`（`APPROVED` 或 `REJECTED`）与非空 `note`，同步写入审计和通知待投递任务 |
| `PUT /institution/profile/environment-media` | 传入有序的 `fileIds` 替换机构环境图，传空列表移除关联 |
| `GET/POST /institution/services`、`GET/PUT /institution/services/{id}`、`PATCH /institution/services/{id}/status`、`DELETE /institution/services/{id}`、`POST /institution/services/{id}/restore` | 创建、读取、改价、启停、归档和恢复套餐。新套餐为 `INACTIVE`，机构审核通过后可设为 `ACTIVE`；启用要求未来 30 天内至少有一个可售日期。归档会同时停用套餐，存在未结束预约时拒绝归档；列表用 `archived=true` 查看已归档套餐。创建和更新可携带 `environmentFileIds`、`foodFileIds`，整组替换图片；响应返回私有的图片地址 |
| `GET/PUT /institution/services/{id}/capacity-days` | 读取按日容量或批量设置。范围使用 `checkIn`、`checkOut`，写入可选 `capacity`。省略容量时只开放缺失日期，使用套餐默认容量。显式容量低于任意一晚已占数量时整批失败 |
| `GET /institutions`、`GET /institutions/{id}` | 列表和地图共用搜索接口。公开详情返回营业时间、位置、评分、环境图 URL 和有效套餐；套餐中的图片使用公开地址 |
| `GET /services/{id}`、`GET /services/{id}/availability`、`GET /services/{id}/media/{fileId}` | 读取可公开套餐、日期区间的逐日可用量和套餐图片。顶层 `available` 为整段可用量的最小值。未开放的日期显示 `open=false`，可用量为 0。图片只在机构审核通过、账号启用、套餐启用且未归档且图片仍绑定时返回 |

机构资料字段为 `name`、`description`、六位 `cityCode`、`address`、`longitude`、`latitude`、IANA `timeZone`、`contactName`、`contactPhone`、`openingHours`。营业时间示例为 `{"MON":"09:00-18:00","SUN":"CLOSED"}`。套餐字段为 `name`、`petSpecies`、`nightlyPrice`、`defaultCapacity`、`description` 和可选的 `cancellationRuleOverride`；规则对象包含 `beforeCheckInRatio`、`afterCheckInRatio`，可选 `version` 和 `roundingMode`，留空时使用平台默认规则。环境照片和饮食图片分别提交为 `environmentFileIds`、`foodFileIds`，可选且每组最多 6 个由当前机构所有者以 `SERVICE_PACKAGE_IMAGE` 用途上传的文件 ID；PUT 整体替换，空数组表示清空。响应新增 `environmentImages` 与 `foodImages`，值是图片地址。机构套餐列表和详情返回 `cancellationRuleOverride`；列表还会返回未来 30 天可售天数 `bookableDays`。返回的价格使用十进制字符串。

公开搜索支持 `cityCode`、`keyword`、`petSpecies`、`minPrice`、`maxPrice`、`minRating`、`checkIn`、`checkOut`、`longitude`、`latitude`、`radiusKm` 和 `sort`。排序可选 `RATING`、`PRICE`、`DISTANCE`，默认按评分排序。距离排序和半径筛选需要同时传经纬度。分页参数为 `page` 和 `pageSize`，默认 1 和 20，单页最多 100 条。

寄养日期格式为 `YYYY-MM-DD`，入住日计入，离店日排除，一次最多 366 晚。日期根据机构当地时区判定；公开可用量是查询时的读结果，正式占用在阶段 3 的下单事务内完成。资质和环境图的大小与关联数量读取平台 `UPLOAD_LIMITS`，上传目录来自 `UPLOAD_ROOT`。HTTP 上传还受 `UPLOAD_HTTP_MAX_FILE_SIZE` 和 `UPLOAD_HTTP_MAX_REQUEST_SIZE` 限制。媒体格式按文件内容签名识别，扩展名和客户端声明的 MIME 不作为拒绝依据；改名后的 WebP、JPEG 等图片仍可上传，服务端按识别结果保存扩展名和类型。

## 阶段 3 接口

| 方法与路径 | 用途 |
| --- | --- |
| `POST /orders/quote` | 用 `serviceId`、`petId`、`checkIn`、`checkOut` 查询报价，校验宠物与全程容量。报价不产生订单或占位 |
| `POST /orders` | 在报价字段上增加 `requestId`。下单重新计算总额和退款规则，写价格快照并预占每晚容量。相同编号及参数返回原订单 |
| `GET /orders`、`GET /orders/{id}` | 分页查看本人订单，支持 `status` 筛选。详情返回 `order`、`pet`、`cancellationRule` 和 `timeline` |
| `GET /institution/orders`、`GET /institution/orders/{id}` | 机构查看本机构订单及状态历史 |
| `POST /institution/orders/{id}/accept`、`POST /institution/orders/{id}/reject` | 机构接单后保存支付截止时间。拒单提交 `reason` 并释放占用 |
| `POST /orders/{id}/cancel` | 取消本人未支付订单并释放占用，可提交 `reason` |
| `GET /wallet`、`GET /wallet/ledger` | 查看本人模拟余额及分页流水 |
| `POST /wallet/demo-topups` | 演示环境充值，传入全局唯一 `requestId` 和 `amount`。同编号同钱包同金额返回已有流水 |
| `POST /orders/{id}/payments/wallet` | 按订单快照从模拟钱包支付。重复支付返回订单当前状态，已到截止时间时拒绝扣款 |
| `POST/GET /orders/{id}/refund-requests` | 申请退款或查询该订单所有退款记录。申请传 `requestId`、`reason` 和可选 `requestedAmount`。省略金额时按快照规则计算可退上限 |
| `GET /admin/refunds`、`GET/PATCH /admin/refunds/{id}` | 管理员查询审核队列或处理申请。提交 `decision`（`APPROVED` 或 `REJECTED`）和 `note`，批准另传 `approvedAmount`。相同决定可重试 |

金额响应采用两位小数字符串，币种为人民币。相同请求编号改变核心参数时返回 `409 REQUEST_CONFLICT`。套餐若有独立取消规则，优先于平台默认值，实际退款还受原支付流水和申请金额限制。批准部分退款同样结束该订单并释放未履约容量。已入住订单的退款服务支持在批准时传入 `actualCheckoutAt`，审核通过后按实际离店时间结算容量。

本地演示环境默认开放模拟充值，`prod` 默认关闭；部署应不设置该变量或显式设置 `DEMO_TOPUP_ENABLED=false`。关闭时界面隐藏入口，接口拒绝写入。充值请求可传 `method`，接受 `WECHAT`、`ALIPAY`、`BANK_CARD`。省略时兼容旧客户端，历史流水的方式为空。支付期限读取 `ORDER_PAYMENT_TIMEOUT_MINUTES` 平台参数。超时任务默认每 30 秒检查一次，可用 `ORDER_TIMEOUT_SCAN_DELAY` 调整间隔，或用 `ORDER_TIMEOUT_JOB_ENABLED=false` 在测试环境关闭。超时、拒单、取消及退款结果与相关容量和通知任务在同一事务提交。

### 机构钱包与平台财务

Flyway V5 增加费率、结算和机构账务表。此前完结的订单保留在历史报表。上线时尚未完结的已付款订单按首版费率结算。新支付的订单保存当时的费率版本，离店或退款获批结束订单时，按实付减退款的净额分段计费。阈值为 ¥300 和 ¥1,000，三段默认费率为 8%、6%、4%，合计后四舍五入到分。

首次绑定站长时，同时配置 `BOOTSTRAP_SITE_OWNER=true`、`BOOTSTRAP_ADMIN_PHONE` 和 `BOOTSTRAP_ADMIN_PASSWORD`。已有管理员使用当前手机号及密码验证。手机号尚未注册时，初始化会创建管理员，密码至少 12 个字符且最多 72 个 UTF-8 字节。验证后，系统保存唯一站长账户 ID，并可用管理员昵称 `oyzx` 登录。绑定成功后可清除这三个变量。

机构使用 `/api/v1/institution/wallet` 及其 `/ledger`、`/withdrawals` 查看余额和流水、申请模拟提现。站长使用 `/api/v1/admin/finance` 下的 `/revenue`、`/ledger`、`/commission-rule` 和 `/withdrawals` 查看收益、发布费率和审批提现。流水支持 `from`、`to`、`page`，客户及站长流水还接受 `institutionId`，每页最多六条。

## 阶段 4 接口

| 方法与路径 | 用途 |
| --- | --- |
| `POST /institution/orders/{id}/check-in`、`POST /institution/orders/{id}/check-out` | 机构登记实际入住与离店。入住须为订单所在地的计划入住日。提前离店保留实际使用日期及离店当天的占用，释放后续日期 |
| `GET/POST /institution/orders/{id}/health-records`、`GET /orders/{id}/health-records` | 机构录入日报，机构和订单用户可查看。新增包含 `recordDate`、`appetiteStatus`、`energyStatus`、`stoolStatus`、`abnormal`，可附 `note` 和有序 `fileIds` |
| `POST /media`、`GET /media/{id}` | 日报照片和视频使用 `HEALTH_RECORD` 上传。支持 PNG、JPEG、WebP 与 MP4，订单用户可凭令牌获取已关联的附件。每份健康附件只能关联一条日报。浏览器播放视频时可先带令牌请求文件 |
| `GET /notifications`、`GET /notifications/unread-count`、`PATCH /notifications/{id}/read` | 查询本人通知、未读数及标记已读。通知列表可传 `unreadOnly=true`，跳转使用 `resourceType` 和 `resourceId`，目标接口独立校验权限 |
| `GET/POST /orders/{id}/reviews`、`GET /institutions/{id}/reviews` | 已完成订单可评价一次，提交 `stars`（1–5）和 `content`。机构公开评价列表只返回展示中的评价，按时间倒序分页 |
| `GET /institution/reviews`、`PUT /institution/reviews/{id}/reply` | 查询本机构评价（含已下架），提交一次 `content` 作为回复 |
| `POST /institution/reviews/{id}/reports` | 机构对本人机构的可见评价提交一次下架申请，提交 `reason`。已有待处理申请时返回 `409` |
| `GET /admin/reviews`、`PATCH /admin/reviews/{id}` | 管理员按 `status`、`reported`、`institutionId`、`keyword` 分页查看评价；提交 `action`（`HIDE`、`RESTORE`、`DISMISS_REPORTS`）和 `note`。下架与恢复在同一事务重算机构评分并写入审计，下架会同时通过待处理举报 |
| `GET /favorites`、`PUT/DELETE /favorites/{institutionId}` | 分页读取收藏、收藏和取消收藏 |
| `GET/POST /orders/{id}/complaints`、`GET /complaints/{id}` | 用户提交 `category`、`description`，并查看本人订单的投诉及处理历史 |
| `GET /institution/complaints`、`GET /institution/complaints/{id}`、`POST /institution/complaints/{id}/responses` | 机构查看本机构投诉并提交 `content` 作为说明 |
| `GET /admin/complaints`、`GET/PATCH /admin/complaints/{id}`、`POST /admin/complaints/{id}/notes` | 管理员筛选、跟进和仲裁投诉。状态更新提交 `status` 和 `reason`，内部备注提交 `content` |

健康报告按机构本地自然日保存，每个订单每天最多一条。已入住订单的退款审核期间仍可提交日报。退款驳回恢复入住状态；批准时传 `actualCheckoutAt`（ISO 8601 时间），保留实际使用日期并释放剩余容量。投诉的处理状态与订单、退款状态分别保存。

评价默认展示，机构可申请下架，管理员处理后再决定隐藏或恢复。隐藏评价不进入公开列表，机构端仍可查看下架原因；评分总数、总分和平均分由已展示评价重算。新评价、机构回复与评价举报分别写入通知待投递任务，机构端和订单用户可从通知跳转回评价或订单。

业务事务提交后立即触发异步通知投递。定时任务默认每 5 秒扫描一次待投递和失败任务，可配置 `NOTIFICATION_DELIVERY_DELAY` 和 `NOTIFICATION_DELIVERY_ENABLED`。发送失败后按退避时间重试，收件箱对同一任务只保存一条。未绑定上传默认保留 24 小时，清理任务每 10 分钟运行，可配置 `MEDIA_UNBOUND_TTL`、`MEDIA_CLEANUP_DELAY` 与 `MEDIA_CLEANUP_ENABLED`。文件删除失败保留待清理状态以便后续重试。

## 阶段 5 接口

| 方法与路径 | 用途 |
| --- | --- |
| `GET /admin/accounts` | 分页查账号，支持 `role`、`status`、手机号或昵称 `keyword` 筛选。启停继续使用 `PATCH /admin/accounts/{id}/status` |
| `GET /admin/orders`、`GET /admin/orders/{id}` | 查询全平台订单和状态历史。列表支持 `orderNo`、`institutionId`、`status`、`exception` |
| `POST /admin/orders/{id}/cancel` | 关闭支付逾期或逾期未入住的未支付订单，提交 `reason`，释放预占容量 |
| `POST /admin/orders/{id}/refund-requests` | 为已支付且逾期未入住的订单发起退款审核，提交 `requestId` 和 `reason`。退款仍由 `PATCH /admin/refunds/{id}` 审核入账 |
| `POST /admin/orders/{id}/check-out` | 处理逾期未离店订单，提交 `reason`，可用 `actualCheckoutAt`（ISO 8601）登记已确认的实际离店时间。省略时登记当前时间 |
| `GET /admin/settings`、`PUT /admin/settings/{key}` | 查询和更新平台参数，更新提交当前 `version`、JSON `value`、`reason`。版本冲突返回 `409 SETTING_VERSION_CONFLICT` |
| `GET /admin/dashboard` | 账号、机构、待审核退款、未结投诉概览，附按自然日汇总的订单和模拟账务 |
| `GET /admin/dashboard/overview` | 当前平台快照：概览计数、生成时间与平台时区，不受报表日期影响。`todos` 提供待审机构、待审退款和未结投诉各最早 3 条（按送审、申请或建单时间升序，同时间按 ID）；`waitSeconds` 截至快照生成时间。`orderExceptions` 按平台订单列表同一规则和订单时区分别统计三类异常，类别允许重叠，不应相加当作异常订单总数 |
| `GET /admin/dashboard/report` | 独立的区间汇总。接受含首尾的 `from` 和 `to`，或 `days=7/30`（含统计时区当天）；不可同时提供。省略时默认最近 7 日。`institutionId` 限定报表机构，但仍统一使用平台时区；充值不归属到单家机构。`compare=true` 仅用已结束的自然日，与本期起点之前紧邻、等长的自然日对比 |
| `GET /admin/dashboard/report/institutions` | 管理员报表机构筛选项。可按 `keyword` 搜索机构名称或精确 ID，最多返回 20 条，仅返回 ID 和名称 |
| `GET /admin/dashboard/report/events` | 单日事件分页明细；要求 `date`、`metric=CREATED/COMPLETED/PAYMENT/REFUND`，支持报表同一 `institutionId`。创建与完成按各自时间归日，支付和退款按模拟流水记账时间归日 |
| `GET /admin/dashboard/report/export` | **仅站长**可下载所选 `from`、`to`、`institutionId` 的日汇总 CSV。`compare=true` 可附上一等长区间；`comparisonThrough` 可固定到页面显示的本期可比截止日。`period` 和 `comparable` 区分两期与未纳入比较的日期；单机构充值留空。导出重新读取数据，不含客户信息或逐笔明细 |
| `GET /admin/complaints?unresolved=true` | 管理员未结投诉列表及分页总数，包含 `OPEN` 和 `IN_PROGRESS`，不可与单项 `status` 同时指定 |
| `GET /institution/dashboard` | 今日入住、离店、待确认、待支付计数，最多 20 条待办订单，附所选期间汇总 |
| `GET /institution/dashboard/fulfillment` | 已审核机构的今日履约。`queue` 为 `CHECK_IN`（默认）、`DAILY_RECORD` 或 `CHECK_OUT`，`page` 从 1 开始，每页 10 条。响应包含机构当地日期、时区、生成时间、全部待办计数和所选队列分页。 |
| `GET /institution/customers`、`GET /institution/customers/summary`、`GET /institution/customers/{id}`、`GET /institution/customers/{id}/orders` | 查询本机构的客户及其本机构订单历史。列表支持 `keyword`（昵称、手机号或宠物名）与 `segment`（`ALL`、`FOLLOW_UP`、`ACTIVE`、`RETURNING`）；客户项附带进行中、待确认、在店、已完成笔数，已完成消费和寄养过的宠物；`summary` 返回各分组人数与在店宠物数 |
| `GET /institution/reports/orders`、`GET /institution/reports/orders/export` | 读取每日订单、支付、退款和净额，或以相同筛选导出 UTF-8 CSV |

「待入住」仅含机构当地当天计划入住的已付款订单；逾期未入住走既有异常处置流程。「待填日报」仅含已实际入住、未实际离店且允许填报、当天尚未填报的订单（包含已入住但正在审核退款的订单）。「待离店」包含今天到期或更早到期、仍处于已入住状态的订单，按计划离店日从早到晚排列。该接口不改变状态，按当前登录机构限制范围；入住、日报和离店仍走原有写入接口。

异常筛选值为 `PAYMENT_OVERDUE`、`CHECK_IN_OVERDUE`、`CHECK_OUT_OVERDUE`。支付按 UTC 截止时间判断，入住和离店按订单时区判断是否已过计划自然日。管理员操作复用订单业务事务，保存状态历史、原因和审计。

平台参数支持支付期限（1–1440 分钟）、模拟充值上限、退款比例与舍入方式，以及图片、视频、文档大小与每条附件数量限制。退款配置的 `value` 传 `beforeCheckInRatio`、`afterCheckInRatio`、`roundingMode`，规则版本由服务端维护。上传仍受 HTTP 请求上限约束。支付期限在接单时保存，退款规则在下单时保存。

报表传 `from`、`to`，均为含首尾的 `YYYY-MM-DD`，跨度最多 366 日。两项均省略时返回含今日的最近 7 个自然日。平台使用 `PLATFORM_TIME_ZONE`，机构使用自身时区。创建量按下单时间，完成量按实际离店时间，支付和退款按各自的流水时间归日。净额为支付减退款，平台另外汇总模拟充值，机构收入只统计订单流水。JSON 和 CSV 均标记 `SIMULATED_WALLET`。

## 阶段 6 接口

| 方法与路径 | 用途 |
| --- | --- |
| `POST/GET /assistant/conversations`、`GET /assistant/conversations/{id}` | 创建、分页列出和查看本人会话 |
| `POST /assistant/conversations/{id}/close`、`GET /assistant/conversations/{id}/messages` | 关闭会话、分页查看本人消息，消息按最新在前返回 |
| `POST /assistant/chat` | 提交 `conversationId`、`requestId` 和 `message`，可携带 `orderId` 或 `category` |
| `GET /assistant/conversations/{id}/runs/{runId}` | 查询本轮状态及已有回答。相同请求编号和参数复用原记录，修改参数返回 `409` |
| `PUT /assistant/conversations/{id}/runs/{runId}/feedback` | 给本人已答复的运行提交 `{ rating, reason? }`；`rating` 为 `HELPFUL` 或 `NOT_HELPFUL`，只有后者可附 `OFF_TOPIC`、`MISSING_ENTRY` 或 `INACCURATE`。每轮一条，重复提交不会新增，改选覆盖原值 |
| `GET/POST /admin/assistant/knowledge`、`GET/PUT /admin/assistant/knowledge/{id}` | 查询、新建和编辑知识，提交 `category`、`question`、`answer`、`enabled` 和 `reason`，可选逗号分隔的 `keywords` |
| `PATCH /admin/assistant/knowledge/{id}/enabled` | 提交 `enabled` 和 `reason` 启用或停用知识 |
| `GET /admin/assistant/conversations`、`GET /admin/assistant/conversations/{id}` | 只返回会话状态、时间、最新意图及运行状态 |
| `POST /admin/assistant/conversations/{id}/messages` | 具有 `ASSISTANT_MESSAGE_READ` 权限的管理员提交 `reason` 后分页查看消息，操作会写审计 |
| `GET /admin/assistant/runs`、`GET /admin/assistant/runs/{id}`、`GET /admin/assistant/health` | 查询脱敏运行、引用知识及更新时间、模型最近实际调用、checkpoint 可用性，以及最近 7×24 小时的运行和反馈聚合（反馈最多返回 100 组） |

会话列表可按 `status`、`intent`、`runStatus` 和 ISO 8601 时间 `from`、`to` 筛选，运行列表另支持 `conversationId`，使用 `status` 筛选运行状态。时间区间包含起点、排除终点。客服每账号每分钟最多新建十轮，同一会话同时只执行一轮。运行中的相同请求可查询进度，提交不同请求会返回 `409 ASSISTANT_BUSY`。

订单状态只读查询本人订单：可以用指定订单 ID 或订单号；不指定时只在本人仅有一单时自动查询，多单时让用户选择。无效或他人订单不会回退到其他订单。退款、取消和投诉仍只返回办理指引，不代办、不查询退款／投诉进度。完成后，问答和轮询响应可带 `action`、`feedback`，本人历史仅在客服消息上附这些字段。动作 `type` 为 `CHOOSE_ORDER`、`OPEN_ORDER`、`OPEN_REFUND_SECTION`、`OPEN_COMPLAINT_SECTION` 或 `OPEN_ORDER_LIST`；需要具体订单的动作带字符串 `orderId`，其他动作不携带订单 ID。V6 不回填旧运行，旧消息仍可阅读。

FAQ 默认 `ASSISTANT_FAQ_MODE=RULE_ONLY`，配有密钥也不发送模型请求。检索仅使用启用知识，按分类（可选）及规范化文本从 MySQL 取最多 3 条：完整问题命中 +8，每个不同关键词按长度 +2 或 +4。首项至少 4 分且比次项高至少 2 分才返回知识正文；否则提示换关键词或补充问题。

仅在隔离环境使用 `ASSISTANT_FAQ_MODE=MODEL_COMPARE`，对有多个候选的问法进行对照，生产 profile 保持规则模式。配置 `DEEPSEEK_BASE_URL`、`DEEPSEEK_MODEL`、`DEEPSEEK_API_KEY` 后，模型只收到候选 ID、分类和问题标题；调用失败或 ID 不合法时使用同一规则结果并记录失败。模型地址须用 HTTPS，本机替身可用 `127.0.0.1` 的 HTTP。`ASSISTANT_MODEL_TIMEOUT` 默认 8 秒、最大 30 秒。已启用模型但没有近 24 小时的实际调用时，不将旧结果显示为当前健康。评测可运行 `PhaseSixMySqlTest#evaluatesRuleAndModelOnSameLabeledFaqs`，它在同一组标注题上输出正确、错答、澄清／无命中、调用和 P95 耗时；替身结果只说明路径行为，不作为真实 DeepSeek 的质量结论。

发布时先备份并验证独立 V5 副本和空库均可迁到 V6，然后部署后端、最后部署新前端。新字段均为追加；没有新字段的旧会话不会丢失已有消息。

客服采用单应用实例部署。MySQL checkpoint 可由 saver 在首次使用时创建，运行账号需要建表及索引权限。已预建 checkpoint 表的环境可以设置 `ASSISTANT_CHECKPOINT_CREATE_TABLES=false`。维护任务默认每 30 秒检查遗留运行，关闭会话后的 checkpoint 默认保留 7 天，可通过 `ASSISTANT_MAINTENANCE_ENABLED`、`ASSISTANT_MAINTENANCE_DELAY`、`ASSISTANT_CHECKPOINT_RETENTION` 配置。新一轮执行前回收同会话上一轮 checkpoint，用户消息历史继续保存在业务表中。

## 构建与验收

在本地运行单元验证和打包：

```powershell
.\mvnw.cmd clean verify
```

先在专用 MySQL 实例创建空数据库。Spring Boot 集成测试启动时会通过 Flyway 建表，并在测试过程中写入账号、订单、账务、审计和 checkpoint 数据。测试账号还需要创建触发器的权限，用于验证多日预约写入中途失败时的回滚。默认测试用户名为 `root`，密码为空，可用 `FOSTER_TEST_DB_USER` 和 `FOSTER_TEST_DB_PASSWORD` 覆盖。

```powershell
$env:FOSTER_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:33319/pet_foster'
.\mvnw.cmd -Passistant-compat clean verify
.\mvnw.cmd -Passistant-compat dependency:tree
```

已用 Windows、JDK 21.0.11 和 MySQL 8.0.42 验证。Spring Boot 4.1.2 管理 Spring Security 7.1.2 和 Connector/J 9.7.0。工程使用 Maven Wrapper 3.3.4、Maven 3.9.16、MyBatis-Plus 3.5.18.1 和 Nimbus JOSE JWT 10.4。依赖树中 Spring Framework 解析为同一版本。Web 使用 Jackson 3，AI/MySQL saver 通过独立命名空间使用 Jackson 2。

### 客服依赖验证

应用使用 LangGraph4j 1.8.27 的 `langgraph4j-mysql-saver` 和 LangChain4j `langchain4j-open-ai` 1.23.0。`assistant-compat` Maven profile 额外运行阶段 1 的依赖往返测试。主业务可在未配置模型时启动。测试用本地 HTTP 替身验证 Chat Completions 请求与响应，用 MySQL 验证实际的图中断、存取和恢复。

`MysqlSaver.builder().dataSource(...).createOption(CreateOption.CREATE_IF_NOT_EXISTS).build()` 初始化两张 checkpoint 表及索引，读取既有表可用 `CREATE_NONE`。已验证通过同一 `threadId` 加载持久化状态，并在新建图和 saver 实例后使用 `GraphInput.resume()` 继续执行。阶段 6 集成测试覆盖业务会话、模型错误降级、子进程中断恢复和关闭会话清理。真实 DeepSeek 连接需在注入凭据后验收。 [分阶段开发方案](../开发方案.md)

## 统一消息中心

Spring 内置代理适用于单实例。将浏览器源（含端口）加入 `CORS_ALLOWED_ORIGINS`，生产使用 HTTPS/WSS。[反向代理示例](../frontend/deploy/messages.nginx.conf) 需放在站点 server 中。无需 Redis。握手路径为 `/api/v1/ws`，登录 JWT 仅通过 STOMP CONNECT 的 Authorization 传输。订阅 `/user/queue/messages`，发送到 `/app/messages`。禁止记录连接帧、聊天正文与授权头。

- 查询和补偿发送使用 `/api/v1/chat`，新旧入口复用 ChatService。媒体仍走 `/api/v1/media`，上传用途为 CHAT_IMAGE。
- `/api/v1/messages/unread-count` 返回 count、notifications、chat，旧 notifications/unread-count 只统计业务通知。通知可传 category，PATCH notifications/read-all 只影响当前账号。
- 在独立 MySQL 里为 `FOSTER_TEST_DB_URL` 和 `FOSTER_TEST_UPGRADE_DB_URL` 分别准备空库，再执行 `mvn test`。不要把测试变量指向业务库。
