# 文枢 CLI · 单课程联合版

Python 3.10 或以上。从本目录运行。已有旧工具、离线练习和连接器可继续用于原环境。联合版默认连接回环地址 18138，教师网页 15438。用 WENSHU_BASE_URL 和 WENSHU_WEB_PORT 切换到别的本机端口。切库后需要重新授权并重新生成预览。

## Agent 桌面接入

可选的 Agent 包括 WorkBuddy、豆包工作、Kimi Code、DSH 等。课程实测与演示仅使用 WorkBuddy，其他客户端需核对本地 MCP（stdio）支持情况。

1. 打开教师头像菜单 → 外部 Agent。先点「复制安装说明」交给助手，或下载 CLI 并解压至固定目录。安装说明只含本机下载地址和操作步骤。首次运行 `python3 -B agent.py config`，将生成的配置添加到 Agent 的本地 MCP 连接器中。配置只含程序和路径。
2. 在教师端新建密钥。查课表选「只读课表和图谱」，要预览组卷或补练则选「允许提交预览」。完整密钥只出现一次。在 CLI 目录运行 `python3 -B wenshu.py login`，亲自在终端提示处输入。Windows 包内可直接双击 AGENT.cmd。不要把密钥发给助手或写进命令行。
3. 运行 `python3 -B wenshu.py status` 核对连接。关闭配置终端后，Agent 会按需调用同一用户的 CLI。需要保留文枢教学服务。Windows 按当前用户用 DPAPI 加密，macOS 和 Linux 保存在本人家目录 .wenshu 下，目录权限 0700，文件权限 0600。按本机服务端口分开保存。环境变量 WENSHU_API_KEY 和兼容的 WENSHU_TOKEN 优先。
4. 在 Agent 中启用工具，按实际班号尝试下方请求。默认提供脱敏练习样例，未授予预览权限时只能查课表。只有教师能送审或发布。

> 请只使用 wenshu。先查未来两周课次和预选题源，用返回的 requestId 给 700、701 两班各出 2 题，每班 10 分，限时 15 分钟。返回重题数和教师预览链接，不送审、不发布。

在批改页选择「批量批改与统计 · 补练」，调整知识点与目标，点「复制给 Agent」。请助手调用 preview_practice 生成补练。教师在预览页送审后，可以带回任务编辑页，核对复测和班级再自行发布。此工具不读取学生作答。

教师打开链接后可核对来源、题面与答案。只允许 lesson_agenda、prepared_plans、preview_quizzes、draft_status、preview_practice 五个工具。助手看不到登录口令、API 密钥、成绩和学生答卷。课次、班号和预选摘要会进入外部助手上下文，只用已获准材料。实际选题、分值和去重由文枢工具完成。运行 `python3 -B wenshu.py logout` 移除本机凭据。教师可在头像菜单里停用、恢复或撤销密钥。新密钥长期有效，预览链接自最后提交起有效七天。旧的短期凭据仍按原到期时间处理。

## 通用 CLI 与 stdio

1. 按上文登录 CLI。不要把 API 密钥放入源文件、项目配置或命令历史。
2. 用 `python3 -B wenshu.py context` 核对班级与图谱，或用 `python3 -B wenshu.py --help` 查看本地盘点、比较、录题和组卷命令。context 含 topicInput=names 时，预选题源的知识点栏须用本课已确认的唯一名称，不能复用旧库编号。旧材料中的节点 4 可能是左连接，在新库却是切片。
3. 教师先检查下方题源。示例需要“复合键、左连接、一对多匹配、结果核验”四个正式点，未建立时请先审阅课件，或使用与本课已有点相符的题源。原示例目录下含编号的题源只供原离线环境。
4. 生成本地连接器。命令不安装宿主，不上传文件，输出目录须不存在。

```sh
python3 -B 生成连接器.py --allow-drafts --question-file 示例/联合版练习.csv
python3 -B wenshu.py mcp --allow-drafts --question-file 示例/联合版练习.csv
```

第二行是 stdio 服务，供 MCP 宿主调用。用生成器可把题源指纹固定在连接器中。调用顺序为 course_context、prepared_plans、preview_quizzes。示例参数为两个开放班的 classIds、count=2、total=10、minutes=15、title 和预选题源 requestId。学生名单、答案与成绩不通过授权读取。外部助手返回教师链接，由教师在网页核对题面、来源及答案，确认送审后才有回执。另选“存为试卷草稿”才写题库和试卷，发布始终在原任务流程操作。draft_status 仅回读本授权的回执。

## 终端直接发起预览

以下两种方式任选其一。stage 接受 1 到 10 份已有的本地方案 JSON。quiz 使用本次预选的 CSV 题源为同一门课的两个教学班生成预览。请按 context 返回的班号和实际知识点替换示例值。

```sh
python3 -B wenshu.py stage one.json two.json
python3 -B wenshu.py quiz --question-file 示例/联合版练习.csv --class-id 700 --class-id 701 --count 2 --total 10 --minutes 15 --title '订单核对 · 双班课堂练习'
```

需在教师网页勾选「允许提交预览」。打开返回的链接核对各班题目、答案与分值，确认整批送审后在备课审阅查看回执。不要转发带批次信息的链接。命令行和 MCP 使用同一套预览及教师确认流程，MCP 的 stdio 验证不代表特定宿主已完成接入。

本服务 canDraft=false，旧版 submit --send、batch --send 直写入口不可用。使用 [网页确认协议](../docs/课程大脑联调.md)。停用或撤销请在「外部 Agent」页操作。离线自测运行 `python3 -B -m unittest discover -s tests`。
