# 直连部署配置

供管理员在独立的免费 Supabase 项目中部署。此目录没有真实授权或密钥。Windows 只接收限时课程授权，DeepSeek 密钥保存在服务端 Vault 中。服务只保留请求时间和状态检查标志。

1. 确认免费项目额度、目标网络和数据使用范围。启用 Vault，在独立项目运行 ledger.sql。仅服务端可以访问计数表，普通客户端不连接数据库。
2. 在 Vault 中将模型密钥命名为 wenshu_deepseek。将 example.json 复制到隔离打包目录并命名为 demo.json，配置授权摘要、固定截止时间、剩余次数和开关。迁移时先停用旧授权，核实并导入旧生成时间，再按总额度配置。若仅扣减总次数，还须处理迁移当日已用次数，不能重复放行。
3. 在该目录一并放入 index.ts 和上级目录的 course.mjs、templates.json。函数名为 wenshu。内置课程授权验证在读取数据库之前完成，入口使用自有的 Bearer 凭证。匿名请求、错误授权和过期授权均应被拒绝。
4. Windows 服务地址为项目 HTTPS 域名加 /functions/v1/wenshu/v1。用隔离的合成数据验证登录、组卷、初评与学生答疑，检查失败请求未触发模型。切换期间只在隔离验收环境打开新授权，完成旧账核对后再交付。
5. 免费项目可能因长期不活跃而暂停。到期后服务拒绝新调用。需要提前撤销时，停用教学函数并移除 Vault 中的专用凭证。授权包只供指定教师试用。

[免费方案说明](https://supabase.com/pricing) · [函数环境变量](https://supabase.com/docs/guides/functions/secrets) · [Vault](https://supabase.com/docs/guides/database/vault)
