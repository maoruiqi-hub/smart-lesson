# 文枢教学 AI 限时授权

教师电脑运行文枢，课程数据库保存在本机。内置 AI 仅按任务发送所需材料，演示只用合成数据。模型使用 DeepSeek Flash。Windows 授权包不含模型密钥，外部 Agent 的授权另行管理。

## 本次演示

服务运行在已有组织下的独立 [Supabase 免费项目](supabase/README.md)，区域为新加坡。教师解压后双击 START.cmd，看到「AI 已连接」即可生成。开放至北京时间 2027 年 1 月 12 日 13:58，所有副本共享每分钟 3 次、北京时间每天 50 次、累计 100 次生成的限制。先预占再请求，失败也可能占一次。连接检查不占生成次数。到期后拒绝新的请求，已发出的请求仍可能完成。手动操作和本地数据保留。

包内 course-access.json 是可复制的临时授权，取得压缩包的人可以使用剩余额度。只发给指定教师，不加入爱从游源码或公开下载区。普通包不带授权，无法自动访问课程服务。Windows 上的本地演示账号不提供云端实名身份验证。

教师电脑需要能通过 HTTPS 访问该项目的 supabase.co 子域名。无需额外设置代理，启动器会沿用电脑已有网络设置。免费项目连续一周无活动后可能暂停，演示前请在目标网络复核。服务不可用时可继续手动评分、规则组卷和本地提取。

## 当前授权管理

按[部署说明](supabase/README.md)管理函数、Vault 和用量账本。旧 Vercel 预览部署已恢复身份保护，旧版压缩包不能再直接调用。迁移时已将旧账本的 3 条生成时间转入同一份额度记录，累计上限仍为 100 次。所有版本只允许课程模板规定的请求。禁止通过删除账本重置计数。

## 历史 Vercel 方案（已停用）

1. 部署目录只放 api、public、course.mjs、ledger.mjs、templates.json、package.json、vercel.json 和 .vercelignore。使用单独的项目和私有 Blob 存储，预览环境连接该存储。服务只保存用量时间戳，凭证由服务端环境管理，不把课程正文、回复或账号写入用量记录。
2. 将 DEEPSEEK_API_KEY、GRANT_SHA256、EXPIRES_AT 和 ENABLED 设为服务端预览环境的 Secret。生成授权文件的命令只输出授权摘要。EXPIRES_AT 使用带时区的固定时间，ENABLED 设为 true 才接受请求。每份授权都要限制有效期。前端和仓库不保存真实配置。
3. 使用独立部署的 HTTPS 地址构建下方授权包。只开放 GET /v1/models/deepseek-flash 与 POST /v1/responses。每次按预设的教学模板重建请求，禁用远程文件、工具和重定向。使用 13 个模板覆盖 7 类教学任务，最多输出 4096 个 token，应用不自动重试付费请求。
4. Blob 使用条件写入，额度冲突时先拒绝调用。网关不接受来自客户端的模型设定或额外工具。自然语言仍可能被滥用。需要提前撤销时，立即停用该部署或恢复项目的 Vercel 身份保护。只修改环境变量不会更新已部署的实例。到期检查会阻止新请求，服务端密钥仍需由管理员按需移除。切勿为重置计数删除账本。
5. 备用的 worker.mjs 只供独立测试。当前演示不需要启动 Cloudflare、Docker 或学校 Dify。

## 构建授权包

在联合版目录执行。以下地址和目录均为占位示例。

```sh
python3.11 delivery/windows/course_access.py https://abcdefghijklmnopqrst.supabase.co/functions/v1/wenshu/v1 /private/path/course-access.json
python3.11 -B delivery/windows/build.py /path/to/cache /path/to/h2.jar /path/to/output --course-access /private/path/course-access.json
```

## 验证

在 backend 运行 mvn test 对比请求模板。变更结构后可用 mvn -Dtest=CourseGatewayTest -Dwenshu.exportTemplates=true test 重新生成并复核模板。在本目录运行 node --test *.test.mjs 验证拒绝非法授权、过期、并发冲突、文本及图片边界。仅有在线状态不足以证明实际生成可用。
