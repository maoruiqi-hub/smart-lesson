# TASK-06 Gemini 本地配置

## 在这台电脑启动

已将密钥保存在 Windows 当前用户的 `GEMINI_API_KEY` 中。用同一用户启动时无需再次输入。旧终端、IDE 或桌面应用可能没有继承新环境。项目提供的 PowerShell 启动器在进程变量为空时从用户环境补读。环境变量属于用户环境中的明文配置，同一用户的其他进程可以读取。不要截图或导出环境。

从项目根目录进入 backend，在配置好 JDK 的 PowerShell 中执行下列命令。Start 使用 Gemini 配置启动 Spring Boot，本身不发送探测请求。

```powershell
Set-Location backend
.\scripts\Gemini.ps1 -Mode Start
```

常规启动也可以设置 `SPRING_PROFILES_ACTIVE=gemini` 或 `AI_PROVIDER=GEMINI` 后运行 `.\mvnw.cmd spring-boot:run`。既有启动方式默认 LEGACY，避免仅因安装了凭据就改变已有部署的费用和数据流向。未设置密钥仍能启动。Docker 容器不会自动获得宿主机用户环境，部署时只给后端进程注入同名变量。

## 配置顺序与切换

标准 Spring Boot 配置机制保持不变。命令行参数优先于系统环境变量，环境变量优先于配置文件。从 backend 启动默认加载外部 config/application.properties，再用包内 application.properties 和激活的 profile 补充默认值。不要把密钥传给命令行。显式同名属性可覆盖占位符，避免同时设置多个来源。项目仅用 GEMINI_API_KEY 为 ai.gemini.api-key 提供默认值，忽略 GOOGLE_API_KEY。

| 目的 | 后端配置 | 注意 |
|---|---|---|
| Gemini | AI_PROVIDER=GEMINI | GEMINI_MODEL 默认 gemini-3.1-flash-lite，不自动试其他型号 |
| Dify | AI_PROVIDER=DIFY | 保留 SMART_COURSE_DIFY_BASE_URL、SMART_COURSE_DIFY_APP_KEY 与六个独立工作流槽。无聊天密钥时须先本地配置才能使用 Dify 聊天 |
| SiliconFlow | AI_PROVIDER=SILICONFLOW | 旧 ai.api-key 或 SILICONFLOW_API_KEY、ai.base-url、ai.model。仅文本及本地提取正文 |
| 原行为 | AI_PROVIDER=LEGACY | 聊天、图谱、目录按专用工作流、聊天应用、直连的可配置顺序选一个，其余四项使用 Dify。失败后不转发 |
| 关闭 | AI_PROVIDER=DISABLED 或 AI_ENABLED=false | 覆盖所有场景。手工功能和可用的历史建议仍可读 |

在被忽略的本地配置中可单独指定业务。更换提供方后，应同时检查各场景的模型覆盖值是否仍适用。更改配置后重启后端。

```properties
ai.scenes.chat.provider=GEMINI
ai.scenes.homework.provider=DIFY
ai.scenes.chat.max-input-chars=4000
ai.scenes.chat.max-output-tokens=512
ai.scenes.chat.timeout-seconds=55
ai.scenes.chat.stream=true
ai.scenes.homework.allow-files=true
ai.scenes.exam.structured=true
ai.scenes.exam.minimal=true
ai.per-user-minute=3
ai.daily-limit=40
```

| 场景键 | 输入字符上限 | 输出 Token 上限 | 默认秒数 |
|---|---:|---:|---:|
| chat | 6000 | 768 | 55 |
| graph | 14000 | 4096 | 85 |
| catalog | 14000 | 4096 | 85 |
| paper | 40000 | 3072 | 90 |
| recommendation | 18000 | 1200 | 65 |
| exam | 24000 | 3072 | 120 |
| homework | 24000 | 1536 | 120 |

输入字符数按业务文本统计，系统提示和二进制另计。图像和 PDF 也会消耗用量。Dify 工作流默认 180 秒。生成接口前端超时 195 秒，普通 Axios 请求仍为 30 秒。单场景替换模型用 `ai.scenes.chat.model` 等键。MINIMAL 只对代码明确支持的默认型号启用。修改模型后先做离线协议验证，尤其检查可用的结构化、文件和推理参数。

## 官方协议与连通性

使用 [Gemini 3.1 Flash-Lite 模型页](https://ai.google.dev/gemini-api/docs/models/gemini-3.1-flash-lite) 对应的型号，通过 [Google GenerateContent REST 接口](https://ai.google.dev/api/generate-content) 发送请求。主机固定为 generativelanguage.googleapis.com。鉴权使用 x-goog-api-key 请求头。路径为 `/v1beta/models/{model}:generateContent` 或 `:streamGenerateContent?alt=sse`。不使用第三方网关。结构化业务使用 [JSON Schema](https://ai.google.dev/gemini-api/docs/structured-output) 和本地规则双重验证。低推理参数参考 [Thinking](https://ai.google.dev/gemini-api/docs/thinking)。

密钥轮换请在 Windows 用户环境变量管理界面替换 GEMINI_API_KEY，再重启终端与后端。不要使用带明文值的 setx、Git、前端变量、配置示例或命令行参数。由于凭据曾通过对话传递，建议演示前轮换并在提供方设置适当限制。

独立检查从 backend 执行。JDK 21 已验证。Smoke 是 test 目录的手动 main，标准测试、打包和服务启动均不执行它。

```powershell
.\mvnw.cmd package
.\scripts\Gemini.ps1 -Mode Check
```

Check 仅验证用户变量和类路径。`.\scripts\Gemini.ps1 -Mode Once` 将通过项目 DirectModelClient 发起一次可能计费的官方请求。本阶段预算已使用，请勿再次运行 Once。每次手动执行 Once 都是一次新的请求。该模式固定为默认型号、单轮短句、无系统提示、无附件与工具、最多 64 个输出 Token，禁用连接重试与重定向。只输出安全状态、耗时和可用用量。若失败，先检查本地配置、区域与网络，勿批量探测。
