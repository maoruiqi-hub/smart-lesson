# 文枢 Windows 单机教师版

[启动与课堂操作](../../../README.md) · [随包图文说明](README.html) · [可选的 Agent 组卷](../../cli/README.md)

## 统一服务与费用

Mac 和 Windows 共用[教学 AI](../教学AI.md)。课程后端提供 DeepSeek Flash 时，教师直接使用，费用计入课程账户。[课程授权包](../gateway/README.md)启动时自动连接，教师无需输入密钥。普通包未配置服务时显示「AI 暂不可用」。可以继续手动批改和规则组卷。教师与学生都不需要选择供应商。

受控机器上可在启动前将课程专用 WENSHU_DEEPSEEK_API_KEY 注入后台环境。请勿在陌生电脑上设置自己的长期密钥，勿转发已运行的目录。单机服务只监听 127.0.0.1:18438。启动地址单次有效，过期后用窗口中的账号、密码登录，进度在 data 中。

## 学校 Dify 接入（可选）

仅在学校使用 Dify 时需要以下步骤。课程 AI 不依赖 Dify。

1. 将 [teaching.yml](teaching.yml) 导入学校 Dify，设置保密变量 DEEPSEEK_API_KEY。模板调用 DeepSeek Flash，有模型用量费用。使用合成材料验证后再发布。
2. 创建应用密钥，在受控后端设置 WENSHU_AI_PROVIDER=school、WENSHU_SCHOOL_DIFY_KEY 和 WENSHU_DIFY_URL。服务地址以 /v1 结尾，非回环须使用 HTTPS。不要混用 DeepSeek、Dify 和文枢外部助手的密钥。
3. 重启受控后端后，使用隔离的师生账号分别验证。连接检查核对 system_prompt 和 chat_context 两个字段，运行时返回 result 文本。该配置供平台统一使用。不可把学校应用密钥放入分发包。

## 与 smart-course 的数据关系

以 [smart-course 的 ffa6841](https://github.com/ideology-s/smart-course/tree/ffa68416a02cf5af1738dd8abd7bea199339efc1) 为基线。按原始合成数据和已筛选的课堂内容重新建库。保留复合键、左连接、一对多匹配、结果核验四个知识点和两条先修关系，新增一道订单退款简答题、两套练习、两个班共四次课。课次从首次启动次日排起。「列表正数求和」含两份待批改作答，不计入总评。未带入联调记录、临时评分、助手会话或运行过的数据库。

| 项目 | 原始演示数据 | 新解压的教师包 |
|---|---:|---:|
| 课程 / 班级 / 学生 | 1 / 2 / 61 | 1 / 2 / 61 |
| 章节 / 知识点 / 关系 | 14 / 128 / 255 | 14 / 132 / 257 |
| 题目 / 试卷 | 306 / 2 | 307 / 4 |
| 任务 / 作业提交 / 考试记录 | 9 / 118 / 87 | 10 / 120 / 87 |

## 构建与检查

1. 以 joint 为工作目录。使用 JDK 21、Maven、Node 和 Python 3.11。在干净工作目录将 backend/config/application-defaults.properties.example 原样复制为 backend/src/main/resources/application.properties。不要覆盖个人配置。在 backend 运行 mvn clean package，在 frontend 运行 npm ci 和 npm run build，不带私有 .env 文件。
2. 按 [dependencies.json](dependencies.json) 中的地址准备 jdk.zip（Zulu JRE 21 x64）和 python.zip（CPython 嵌入版 x64），放在外部缓存。另准备 H2 2.4.240。构建器核对三项 SHA-256，校验配置及 ZIP 完整性。
3. 在 joint 运行下方命令。输出到仓库外的空目录，交付原始 ZIP、先读我.html 和 SHA256SUMS.txt。

```sh
(cd delivery/windows && python3 -B -m unittest test_delivery)
python3 -B delivery/windows/build.py /path/to/cache /path/to/h2.jar /path/to/output
```

## 验收范围

Windows 包在 macOS 的 Wine 中启动核对，不能替代原生 Windows 终验。学校 Dify 模板测试覆盖输入组装与输出解析，未替学校发布应用。
