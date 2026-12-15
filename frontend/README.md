# 爪爪邻居前端

Vue 单页应用包含公开门户、宠物主人中心、寄养机构工作区和管理后台。 [前端开发方案](../前端开发方案.md) · [阶段 7 验收](../docs/stage-7-verification.md)

## 启动与检查

使用 Node.js 22.18+（22.x）或 24.12+ 和 npm。在 `frontend` 目录执行：

```powershell
npm ci
Copy-Item .env.example .env.local
npm run dev
```

前端默认地址为 `http://localhost:5173`，Vite 将 `/api/v1` 转发到 `http://127.0.0.1:8080`。后端需要 JDK 21、已初始化的 MySQL 8 和本地 JWT 配置。后端使用其他端口时，把 `API_PROXY_TARGET` 改为实际地址。 [后端运行说明](../backend/README.md)

```powershell
npm run lint
npm test
npm run build
npm run preview
```

生产构建输出到 `dist/`。部署时先把 `/api/v1/**` 转给后端，其他前端路由按 history 模式回退到 `index.html`。独立 API 域名可用 `VITE_API_BASE_URL` 指定完整 API 前缀，并在后端配置 `CORS_ALLOWED_ORIGINS`。邮箱、电话、版权及备案从 `.env.local` 或部署环境读取，空配置会省略相应内容。

### 统一消息中心

全站登录后由 Pinia 管理单条 STOMP 连接，关闭弹窗继续接收消息。Vite 的 `/api/v1` 代理支持 WebSocket，独立 API 使用相同的 `VITE_API_BASE_URL` 推导 ws/wss。生产将 [WebSocket 转发配置](./deploy/messages.nginx.conf) 引入 server，保留原 HTTP API 和 SPA 路由。将实际前端源加入后端 `CORS_ALLOWED_ORIGINS`。心跳 10 秒，退避重连上限 30 秒，离线时前台每 5 秒校准，恢复后停止定时查询。

原三端 notifications 路由打开通知面板，订单哈希 `#order-conversation` 定位对应预约。草稿与图片预览只存于当前页面的登录周期，刷新或退出会清除。Enter 发送，Shift+Enter 换行，Esc 关闭。

在独立测试环境运行后端和通知投递任务，按下文设置联调账号和 `E2E_REAL_API=1`，执行 `npm run test:e2e -- message-center stage4 --trace off`。用例会注册临时用户、创建机构、预约、图片及会话，勿使用业务库。详见 [消息中心验收](../docs/消息中心开发实施方案.md)。

### 高德地图配置

1. 在高德开放平台创建 **Web 端（JS API）** 应用，配置实际访问域名白名单。将 JS API Key 放入前端构建环境的 `VITE_AMAP_KEY`；该 Key 会随应用交付给浏览器。**安全密钥**只用于代理，不添加 `VITE_` 前缀，不提交到仓库。
2. 本地可在未跟踪的 `.env.local` 中设置 `AMAP_SECURITY_JS_CODE`，由 Vite 开发服务器提供同源代理。生产环境采用下方反向代理配置，不依赖 Vite，也不直接在页面注入安全密钥。
3. 在 HTTPS 部署域名实测底图、地址联想与反查、GPS 转换，以及一个已核对的机构点位。按覆盖地区和实际用途核对供应商授权及配额。地图未配置或加载失败时保留列表、手填位置与文字审核；浏览器不允许定位时保留其他筛选。

生产 Nginx 示例（放入站点 `server`，位于 SPA 回退之外；`$amap_jscode` 由部署系统单独注入，示例不含密钥）：

```nginx
location /_AMapService/v4/map/styles {
    set $args "$args&jscode=$amap_jscode";
    proxy_ssl_server_name on;
    proxy_pass https://webapi.amap.com/v4/map/styles;
}
location /_AMapService/v3/vectormap {
    set $args "$args&jscode=$amap_jscode";
    proxy_ssl_server_name on;
    proxy_pass https://fmap01.amap.com/v3/vectormap;
}
location /_AMapService/ {
    set $args "$args&jscode=$amap_jscode";
    proxy_ssl_server_name on;
    proxy_pass https://restapi.amap.com/;
}
```

代理仅转发到固定高德域名；部署时启用限流，不在访问日志里记录该路径的地址、坐标或代理注入的密钥。地图仅标记当前页的已复核机构；区域和附近搜索互相替换，仍使用同一套城市、日期、价格等筛选。

## 浏览器联调

安装一次 Chromium 后运行公开页测试。使用本机 Chrome 时可设置 `PW_CHANNEL=chrome`。

```powershell
npx playwright install chromium
npm run test:e2e
```

真实接口验收使用专用数据库。先按后端文档初始化数据库及管理员账号，设置 `DEMO_TOPUP_ENABLED=true` 后启动当前源码构建的后端。测试会注册账号、提交机构文档和审核、发布测试套餐、写入模拟充值并停用本轮的测试账号。

```powershell
$env:API_PROXY_TARGET = 'http://127.0.0.1:8080'
$env:E2E_REAL_API = '1'
$env:E2E_ADMIN_PHONE = Read-Host '测试管理员手机号'
$env:E2E_ADMIN_PASSWORD = Read-Host -MaskInput '测试管理员密码'
npm run test:e2e
```

浏览器验收覆盖两种注册、三角色登录与刷新、同角色回跳、跨角色 403、404、退出、四种机构状态、过期会话及停用后的单次登录跳转。Playwright 使用独立浏览器上下文。真实接口样例保留响应结构、媒体元数据和写入字段，账号、手机号、资源 ID 已替换。带偏移的离店时间通过 JSON 绑定后进入业务层并返回预期的资源 404，缺少偏移的值返回 400。设置 `E2E_SAMPLE_FILE` 可另存样例。 [脱敏接口样例](./tests/fixtures/stage1-real-api.json)

阶段 2 的三角色联调从机构上传图片和 PDF 开始，涵盖管理员驳回与通过、机构重提和历史、资料与环境图、套餐和日容量、公开详情、预约前补建宠物、资料编辑与归档。两晚区间分别验证第二晚未开放、容量为零和恢复可订。浏览器地图测试拦截 SDK 脚本，不消耗真实配额。 [阶段 2 联调测试](./tests/e2e/stage2.spec.js)

阶段 3 从机构详情选择套餐、宠物和日期，获取报价后提交预约。机构在「寄养预约」接单，用户回到「我的预约」查看付款截止时间。余额不足时可进入模拟钱包充值后返回同一订单。已付款用户从订单详情申请退款，管理员在「退款审核」填写决定，用户通过订单和钱包流水查看结果。 [阶段 3 联调测试](./tests/e2e/stage3.spec.js)

阶段 3 测试验证报价失效、改价、归档宠物和容量变化，模拟提交响应丢失后用原编号重试，并核对余额不足、重复支付、拒单、未付款取消以及退款驳回后再申请和部分退款到账。要实测付款到期，在独立数据库中将平台参数 `ORDER_PAYMENT_TIMEOUT_MINUTES` 设为 `1`，以较短的 `ORDER_TIMEOUT_SCAN_DELAY`（例如 `PT2S`）启动后端，并设置 `E2E_STAGE3_TIMEOUT=1`。

阶段 4 使用上海当地当天的订单，验证机构登记入住、录入一份日报并上传 PNG 和 MP4、用户从异常通知跳到日报、其他账号无法打开订单和附件，以及机构登记离店。结单后可评价一次，机构可回复一次，公开详情显示评价和回复。测试还覆盖收藏增删、投诉通知、机构说明、管理员推进和仲裁、后台内部备注的可见范围，以及退款待审时录入日报、驳回恢复入住、确认实际离店后批准退款并核对钱包入账。运行时启用通知投递，并使用支持 H.264 的 Chrome（`PW_CHANNEL=chrome`）检查 MP4。 [阶段 4 联调测试](./tests/e2e/stage4.spec.js)

机构工作台优先显示「今日履约」的待入住、待填日报和待离店队列。点击待办会进入预约的对应操作区域，不会自动提交；从详情返回时保留队列和页码并重新读取。待确认、待支付保留为预约列表快捷入口。机构客户按待确认、进行中、回头客分组，可搜索昵称、手机号或宠物名；客户档案先列出进行中的预约和下一步操作，再展示历史订单时间线。「订单报表」独立承载历史区间、趋势、表格及 CSV。管理员可在看板查看平台概览，在「平台订单」筛选和处理逾期订单，在「账号管理」启停用户或机构账号，并在「平台参数」编辑支付、退款、充值和上传设置。遇到版本冲突时，表单保留草稿，显示服务器最新值，核对后可重新提交。

阶段 5 联调测试使用 `E2E_STAGE5_DB_PORT` 指定本机独立 MySQL 端口，测试通过该实例的本地空密码 root 账号和 `mysql` 客户端调整测试订单与流水的时间。后端的 `DB_URL` 指向同一个测试库，启动时设置 `ORDER_TIMEOUT_JOB_ENABLED=false`，便于人工处置支付逾期样例。运行包含阶段 5 的全量回归时使用 `npm run test:e2e -- --workers=1`，避免其他用例读到阶段 5 临时修改的平台参数。若测试端口已占用，可用 `E2E_PORT` 指定另一空闲端口。 [阶段 5 联调测试](./tests/e2e/stage5.spec.js)

公开页测试覆盖首页跳过开场、锚点、桌面横向流程、触屏轨道、减少动态效果、离开首页后的清理，以及后端不可用时的本地客服示例。

阶段 6 从首页「咨询 AI 客服」、宠物主人工作区或订单详情「咨询这笔订单」进入。从订单详情进入只关联订单，不自动发送；名下多笔订单时可在会话中分页选择，确认后再发送。答复可直达订单详情、退款区或投诉区，不代为提交。提交结果未知时使用原请求编号复查，同一轮支持「有帮助／没解决」反馈，可改选。管理后台展示知识库、脱敏会话与运行记录、最近七天的运行和反馈汇总。消息正文仅在管理员填写理由并通过服务端权限校验后展示，读取会写入审计日志。

阶段 6 的浏览器用例默认使用替身验证处理中、降级、失败、会话忙、限流和断网复查。真实用例需启动指向独立 MySQL 测试库的后端，并准备两个管理员，其中仅明文查看账号拥有 `ASSISTANT_MESSAGE_READ`。按后端说明初始化测试管理员，明文查看账号设置 `BOOTSTRAP_ADMIN_ASSISTANT_READ=true`。真实用例以默认 `RULE_ONLY` 验证知识答复、订单闭环和反馈，不需要 DeepSeek 密钥；它会创建测试用户、机构、订单和客服数据。

```powershell
$env:E2E_STAGE6_REAL_API = '1'
$env:E2E_STAGE6_ADMIN_PHONE = Read-Host '普通测试管理员手机号'
$env:E2E_STAGE6_ADMIN_PASSWORD = Read-Host -MaskInput '普通测试管理员密码'
$env:E2E_STAGE6_READER_PHONE = Read-Host '有明文查看权限的测试管理员手机号'
$env:E2E_STAGE6_READER_PASSWORD = Read-Host -MaskInput '有明文查看权限的测试管理员密码'
npm run test:e2e -- tests/e2e/stage6.spec.js --workers=1
```

验收覆盖访客登录回跳、非用户角色访问提示、三类咨询、重试不重复、会话刷新和关闭、跨用户隔离、知识启停、运行记录、健康状态和授权读取。后端 `PhaseSixMySqlTest` 另用本地模型替身核对模型答复、异常恢复和审计行。 [阶段 6 浏览器用例](./tests/e2e/stage6.spec.js) · [后端测试说明](../backend/README.md#集成测试)

## 共用约定

- `shared/api/http.js` 导出 JSON 和 Blob 客户端，统一生成 `X-Request-Id`、处理服务错误和取消请求。公开 API 显式使用 `authRequired: false`。页面使用 `signal` 取消读取，接口层保留 ID、金额与日期原值。
- `sessionStorage` 保存标签页会话，刷新时用 `/me` 复核。受保护请求的 401 按发出请求时的会话处理，退出同时取消该会话的挂起请求、清理未读状态并回收私有媒体 URL。
- 用户默认进入 `/account`，管理员进入 `/admin/dashboard`。机构审核通过后进入 `/institution/dashboard`，无档案、待审和驳回时进入 `/institution/onboarding`。
