# 智慧课程平台 · 部署与运行
版本 1.8 本地联合版  |  2026 年 12 月 30 日  |  Python 编程与数据分析基础

**[Windows 教师包使用说明](../README.md)**　全部解压后双击 Wenshu 文件夹中的 START.cmd，直接进入作业。两端共用右上角教学 AI 状态。教学服务由平台管理员统一配置。教师与学生登录后可直接使用已开通的功能。详见[教学数据、工作流与构建说明](delivery/windows/README.md)。

**开发环境演示**　[七项 AI 体验](delivery/教学AI.md) · [Agent 桌面接入](cli/README.md)。数据库和构建产物准备好后，在本目录运行 `python3 delivery/teacher.py`。此入口使用 15438 和 18138，下方第 3、4 节的双终端方式适合开发，二选一即可。

从「备课中心 → 教学便签」打开常用操作。知识图谱的「3D 知识球」支持拖转、缩放、键盘选点、查看直接关联和切回平面。学生端「AI 助理 → 用 AI 分析」可对照本班报告解读任务进度并得到复习练习。

基于 ffa6841，仍是一门课程、多教学班。教师登录后进入「备课中心」查看日程、讲义、学情与组卷审阅。知识图谱支持在已有图上从课件增量提取，保存须有课程维护权。无模型时可使用本地提取。正式任务必须关联有效知识点。学生、试卷快照、批改及成绩沿用原有流程。

在「成绩分析」可切换五个视图。在「备课中心 → 教学日程 → 调课与换版」选择未来课次，先核对影响再确认，任务截止时间与原文件保留。学生提交附件前有本机格式提醒。

教师从「知识图谱 → 从课件构图」选择 AI 提取或本地提取，预览结果会标明生成方式。[教学 AI](delivery/教学AI.md) 使用服务端配置的 DeepSeek Flash。外部 Agent 从「教师头像 → 外部 Agent」下载 CLI 并创建密钥，终端登录一次即可。课程 AI 服务独立配置。CLI 提交预览后由教师确认送审，发布仍需单独操作。

教师从「备课中心 → 课堂反馈」选课次、验题并开放练习，并在补讲课次直接查看前后两次练习对照与统一教学证据板；课件构图支持疑似代码符号初筛提示与课程出处共享分页撤回。学生在本班任务中心作答、独立复测和查看讲评，原有学生端契约保持不变（运行时主应用共 200 条路径、241 个操作）。练习不计入正式成绩。[跨组核对脚本](delivery/verify_joint.py)的参数和示例见联调说明。

[单课联调与验收路径](docs/课程大脑联调.md) · [OpenAPI](delivery/openapi.json) · [CLI 和 MCP](cli/README.md) · [存量数据库升级](delivery/database/迁移与回滚.md)

新库由 init.py 一并建备课表。原版数据库先备份，只补 04-teaching.sql，勿重跑初始化。下方为原有部署说明，端口可按环境调整，旧版验收记录只对应各自历史版本。

## 1  安装前确认
平台围绕一门 Python 课程组织教学班。教师管理课程目录、知识图谱、题库、组卷、考试、报告批改、成绩与视频学情。学生在所属班级学习、交卷并查看已发布反馈。关闭 AI 后，规则组卷、客观题判分、人工批改和统计均可用。

在仓库根目录打开两个 PowerShell 7 终端，分别运行后端和 Web 前端。请为演示使用独立的空数据库。

| 目录 | 内容 |
|---|---|
| [backend](backend) · [frontend](frontend) | Spring Boot 服务与 Vue Web 端 |
| [delivery/database](delivery/database) | 建库脚本、Python 题库和虚构演示数据 |
| [delivery/dify/python-gemini](delivery/dify/python-gemini) | 六个工作流、一个学习助理 Chatflow 和离线画布 |
| [docs](docs) | API 文档、阶段验收记录、迁移脚本和批改测试样例 |
| [frontend_honmors_second](frontend_honmors_second) | 独立的鸿蒙工程，不参与本次 Web 构建 |

本机配置、密钥、上传资料、验收截图和交付压缩包仅保留在本地。阶段记录中的截图链接指向本机留档。后端测试需要 [TASK-07 虚构报告样例](docs/TASK-07/samples)，请保留其相对目录。若本地演示库或上传目录位于 `backend/target` 下，先迁移并备份数据，再运行清理构建目录的命令。

| 依赖或路径 | 版本与用途 |
|---|---|
| backend | Spring Boot 4.1.0，Java 目标版本 17，本次用 JDK 21。设置 JAVA_HOME 指向 JDK 根目录 |
| backend/.mvn | 已附 Maven Wrapper。首次运行需要下载发行版和依赖，Linux 可执行 sh mvnw |
| frontend | Vue 3、TypeScript、Element Plus、Vite 8。建议 Node 22.16+ 和 npm 11，保留 package-lock.json |
| delivery/database | MySQL 8.0 或 8.4，utf8mb4，东八区。Python 3.10+ 用于初始化，演示模式另需 bcrypt |
| delivery/dify | 可选工作流。关闭 AI 时可直接使用本机 MySQL，无需 Docker 或模型账号 |

## 2  准备数据库
优先使用现成空的 MySQL 实例。下例假设主机 127.0.0.1、端口 3307，已有数据库请使用实例实际端口及授权账号。仅初始化时需要建库建表权限，正式运行应另配仅有业务库权限的账号。密码在当前进程内输入，不要保存在命令历史或前端环境中。

```powershell
$env:SMART_COURSE_DB_PASSWORD = Read-Host 'MySQL 密码' -MaskInput
$env:SMART_COURSE_DB_USERNAME = 'root'
$port = 3307
$db = 'smart_course_demo'
```

若尚无 MySQL，可用安装完成且引擎已启动的 Docker Desktop 代替本地实例。下列命令仅用于新建独立测试环境，宿主端口及容器名需空闲。已有实例可跳过。镜像基于 mysql:8.4，首次构建需要网络。独立卷保留数据，停止时不要加 -v。Kingbase 为可选兼容配置，本次未启用。

```powershell
docker compose -f backend/docker-compose.yml.example up -d mysql
docker compose -f backend/docker-compose.yml.example logs --tail 20 mysql
```

等数据库就绪，在同一窗口继续。密码输入提示只在演示初始化时出现。演示账号共用本次自行设置的 12 至 64 字节密码，仅限本地隔离使用。

```powershell
python -m pip install PyMySQL cryptography bcrypt
python delivery/database/init.py --port $port --database $db --user $env:SMART_COURSE_DB_USERNAME --demo
```

01-schema.sql 建 35 张表，02-python.sql 初始化课程、目录、128 个有效节点、255 条关系及 300 道公共题。演示模式另用 accounts.json 和 03-demo.sql 创建 demoTeacher、demo01 至 demo61、两个教学班、6 道自有题、两份试卷、三次考试和作业记录。demo01 对应学生 700001，教师 41001，主班 700。两班有交叉选课。成绩由业务记录汇总，未写入 AI 结果。

正式初始化请改用新的库名 smart_course 并去掉 --demo，启动前同步修改下方数据库地址。正式库不预置登录口令。按学校账号管理流程开通账号，需注册/找回密码时启用邮件并配置 SMTP。将有权管理目录的教师编号设为 SMART_COURSE_CATALOG_EDITORS。系统不会主动初始化正式学生名单。

非空库会中止。MySQL 的 DDL 可能自动提交，失败时请先检查库名、权限和错误位置，在全新空库重试。升级旧库前请阅读[迁移与回滚](delivery/database/迁移与回滚.md)。勿用初始化脚本覆盖旧库。演示结束先停止服务，按库名确认隔离边界后由管理员归档或移除专用演示库。

## 3  运行后端
继续使用初始化时的终端。首次构建时，以下命令会从无密钥示例补齐缺少的 `application.properties`。使用仓库已有私有配置时请先检查覆盖关系。

```powershell
$env:SMART_COURSE_DB_URL = "jdbc:mysql://127.0.0.1:$port/$($db)?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai"
$env:SMART_COURSE_CATALOG_EDITORS = '41001'
$env:SMART_COURSE_MAIL_ENABLED = 'false'
$env:SERVER_ADDRESS = '127.0.0.1'
$env:SERVER_PORT = '8080'
# 如需课程 AI，通过受控环境为后端注入 WENSHU_DEEPSEEK_API_KEY
$env:FILE_UPLOAD_DIR = 'uploads'
Set-Location backend
if (!(Test-Path src/main/resources/application.properties)) {
  Copy-Item config/application-defaults.properties.example src/main/resources/application.properties
}
.\mvnw.cmd package
java -jar target/backend-0.0.1-SNAPSHOT.jar
```

开发时也可在 backend 执行 .\mvnw.cmd spring-boot:run。看到 Started BackendApplication 后检查 http://127.0.0.1:8080/v3/api-docs 和 http://127.0.0.1:8080/swagger-ui/index.html。接口前缀 /api。相对上传路径以启动工作目录为基准，默认是 backend/uploads。保持目录可读写并与数据库一起备份。上述 SSL 参数仅用于回环开发库，远程数据库请配置证书和受限账号。

## 4  运行 Web 与现场检查
在另一终端执行以下命令。Vite 将 API、附件等请求代理到本机 8080。若端口冲突请同步调整 frontend/vite.config.ts 和服务端口。生产部署用 npm run build 生成 dist，部署在同源反向代理后，保留附件鉴权、WebSocket 升级和前端路由回退。

```powershell
Set-Location frontend
npm ci --no-audit --no-fund
npm run dev -- --host 127.0.0.1 --port 5173 --strictPort
```

打开 http://127.0.0.1:5173。教师和学生建议分别使用普通窗口和隐私窗口。退出时分别在两个终端按 Ctrl+C。前端回归用 npm run test 和 npm run build，后端回归用 .\mvnw.cmd test。

1. demoTeacher 选择演示 01 班，在成绩分析查看成绩分布、知识点分析和热力图。切换 02 班检查空数据。题库可筛选题型，自动组卷后预览，再发布给指定班级。
2. demo01 在学习任务中进入新考试，保存并交卷。教师到任务中心完成主观题评分，截止后处理缺交并发布成绩。学生在成绩反馈和学习报告查看结果。
3. 数据清洗实验报告允许提交自备无隐私 PDF 或 Word。请在任务开放时间操作。解析测试文件仅供自动化测试，无法复现历史模型回答。
4. 仓库不含视频和原提交附件。请在教学资源上传自有教学视频，绑定知识点，发布视频任务，在视频学习中标注片段。用学生账号正常播放后再查覆盖率与时间轴。需至少 10 个有效样本且变量有变化才显示相关性，练习时应先学习再开考。无资源的新库不显示历史热力图。

## 5  可选服务与隐私

[教学 AI 部署与验收](delivery/教学AI.md) 说明七项功能和费用归属。未配置时保留人工教学操作。使用外部模型前确认材料获准发送。登录票据随服务重启失效。

| 变量 | 配置方式 |
|---|---|
| WENSHU_AI_PROVIDER | 管理员指定 course（默认）、school 或 off。服务不可用时不自动改用其他服务 |
| WENSHU_DEEPSEEK_API_KEY | 课程专用 DeepSeek 密钥，服务端注入后使用 deepseek-flash。由课程服务承担教师及学生的调用用量 |
| WENSHU_SCHOOL_DIFY_KEY、WENSHU_DIFY_URL | 可选的学校应用与服务地址，仅由受控后端读取 |
| SMART_COURSE_MAIL_ENABLED | 默认为 false。启用时配置 SMART_COURSE_MAIL_HOST、PORT、USERNAME、PASSWORD、FROM 各同前缀变量 |
| SMART_COURSE_DDL | 默认 validate，不用 create 或 create-drop 操作现有库 |

教师新增学生时若未指定密码，系统为每个账号单独生成初始密码。批量导入完成后请分别向本人安全分发，提示学生首次登录即改密。关闭初始密码窗口后不能再次查看。仅通过 HTTPS 或本地回环地址使用此功能。

## 6  常见问题
| 现象 | 排查方式 |
|---|---|
| Wrapper 或 npm 无法下载 | 确认可信镜像、证书、代理和网络。缓存齐全才可使用 Maven -o 与 npm ci --offline |
| 数据库连接失败或缺列 | 检查端口、库名、MySQL 就绪日志、授权、时区和迁移版本。不要关闭结构校验掩盖缺列 |
| 无法登录或越权 | 区分演示库与基础库。核对大小写、角色、班级及是否重启。401 重新登录，403 核对归属 |
| AI 返回 503 或 502 | 检查服务开关、模型、DSL 变量和服务端校验。禁止反复重试耗费额度，改用人工批改 |
| 视频或文件打不开 | 确认上传目录、本人权限、文件类型与浏览器编码支持。扫描件无文字时应人工检查原件 |
| 成绩为空 | 先看是否已发布、是否免考、是否计入权重，以及班级和题目是否有可追溯证据 |

## 验收资料

[接口文档](docs/API接口文档.md) · [课程大脑联调](docs/课程大脑联调.md) · [子项目二](docs/子项目二数据对接说明.md) · [教学 AI 部署与验收](delivery/教学AI.md) · [并发与 AI 实测](docs/并发与AI实测回归.md) · [验收记录](docs/TASK-08/TASK-08-最终验收报告.md)
