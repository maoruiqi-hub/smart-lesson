# 文枢与星火营地联合演示契约

## 入口与开关

联合演示在同一台 Windows 机器、同一浏览器标签页使用 127.0.0.1。统一入口 http://127.0.0.1:5173/ 由文枢提供。文枢后端 8080，星火营地前端 3000、后端 8081。端口隔离浏览器存储，同主机的 Cookie 可随两端代理请求传递。两个后端继续使用各自的库。

联合启动脚本向游戏后端提供 COURSEWEAVE_ENABLED=true、COURSEWEAVE_BASE_URL=http://127.0.0.1:8080 和 COURSEWEAVE_BINDINGS_FILE（本地 JSON 文件的绝对路径）。游戏前端的 VUE_APP_COURSEWEAVE_URL=http://127.0.0.1:5173，STUDENT_API_TARGET=http://127.0.0.1:8081。文枢前端的 VITE_CAMP_URL=http://127.0.0.1:3000，CAMP_API_TARGET=http://127.0.0.1:8081，COURSE_PROXY=http://127.0.0.1:8080。各前端以对方 URL 是否配置控制集成入口。默认关闭时继续各自登录和导航。

## 合成账号和课程

将下面的内容保存为本地绑定文件。启动前核对实际隔离库中的记录。文枢用户 ID、班级 ID 与课程 ID 分别取自 /api/auth/me 的 id、/api/classes/student 的 id 和 courseId。游戏端学号和课程编码为字符串。根据文枢 joint/delivery/database/03-demo.sql 以及游戏 backend/src/test/resources/study-demo.sql，两个教学班均属于 Python 课程 700，游戏端对应课程 1。两个班共享同一学生在该课程的游戏进度，正式作业和成绩始终按当前班级读取。

```json
{
  "bindings": [
    {"userId":700001,"classId":700,"courseId":700,"studentNo":"7701","courseCode":"1"},
    {"userId":42001,"classId":700,"courseId":700,"studentNo":"7702","courseCode":"1"},
    {"userId":42001,"classId":701,"courseId":700,"studentNo":"7702","courseCode":"1"}
  ]
}
```

演示学生 demo01、demo02 分别绑定 7701、7702。demo03 保留为未绑定样例。教学班由文枢现有 studentScope 管理，单班自动选中，多班沿用本人有效选择，首次无选择时先选班。绑定按 userId、classId、courseId 唯一确定，禁止将不同文枢用户映射到同一游戏学号。配置缺失、冲突或解析错误时仅停用联通。账号口令和令牌只在既有认证流程中处理。

## 游戏后端新增接口

完整前缀为 `/practical-training/api/integration`，Spring 控制器路径从 `/api/integration` 开始。文枢 Vite 将此前缀定向代理到 CAMP_API_TARGET，保留路径、原始 Origin 和 Set-Cookie。游戏端沿用 /practical-training 代理。两端都是浏览器同源调用，文枢使用独立客户端，集成错误与文枢现有账号状态分开处理。集成开启时游戏端使用 CAMP_SESSION Cookie，Path=/practical-training、HttpOnly、SameSite=Lax。本机 HTTP 演示允许 Secure=false。写请求校验 Origin 为上述两个前端来源之一，读取会话允许同源 GET 省略 Origin。响应禁止缓存。

| 方法与路径 | 请求 | 成功处理 |
| --- | --- | --- |
| POST /session | Authorization 为 Bearer 加文枢登录令牌，JSON 请求体仅含正整数 classId | 校验身份、班课及映射后轮换会话并建立学生登录态，返回下方 DTO |
| GET /session | 携带游戏会话 Cookie | 复核联通身份和绑定，返回同一 DTO |
| POST /logout | 携带游戏会话 Cookie，空请求体 | 幂等清除游戏会话，返回 code=200、data=null |

成功响应示例

```json
{"code":200,"message":"success","data":{"userId":700001,"studentNo":"7701","name":"演示同学","role":"student","courseCode":"1","courseName":"Python 序列基础","classId":700,"courseId":700}}
```

使用对应 HTTP 状态，业务 code 与 HTTP 状态一致，错误响应包含 message、data=null。400 参数错误，401 登录失效，403 非学生、非本班或来源不符，404 本班未绑定或目标记录缺失，503 上游或配置不可用。前端同时检查 HTTP 与业务 code，错误提示采用本地可读文字。仅上游明确失效时清除文枢登录，普通绑定错误保留文枢工作区。

游戏后端仅向固定 COURSEWEAVE_BASE_URL 的 GET /api/auth/me 和 GET /api/classes/student 转发本次 Bearer，验证 HTTP 2xx 且 code=200，要求 userType=STUDENT 且存在 id=classId、status=OPEN 的本人班级。使用其 courseId 查询映射，再校验游戏库学生与课程。忽略客户端声明的身份，以服务端验证值为准。请求设有限超时，禁止跨服务重定向和记录凭证。会话只保存最小学生信息、绑定标识及复核所需的临时服务端凭据。换号、切班时先使旧联通会话失效，校验失败保持退出状态。复用游戏原有 HttpSession 的 student 结构，清除旧角色。会话恢复及受保护游戏请求校验联通身份，失效时终止访问。上游短时不可用时提示可重试，保护原有存档。

## 页面和返回路径

1. 在文枢现有登录页提供学生与教师入口，按真实角色分流。教师进入原教师工作台并保留已有合法深链。已绑定学生正常登录后选定班级，即 POST /session，再从 VITE_CAMP_URL 打开 `/data-center?courseId=1&from=courseweave`，courseId 取返回的 courseCode。已有明确目标的文枢学生深链优先进入目标。无班、未绑定、游戏离线均留在文枢学生工作区，显示原因和重试入口。
2. 游戏路由守卫在读取旧 localStorage 之前恢复 GET /session，按服务端响应复用现有 user 与 rememberCourse。切换用户时清理旧用户导航、课程和临时状态，按用户隔离存档。首次进入、刷新、浏览器后退恢复、切回标签页时校验当前身份。身份失效返回文枢 `/login?camp=expired`，服务异常提供重试和文枢工作区入口。仅在已有明确联通上下文时应用联动退出。
3. 营地沿用现有界面，提供“正式作业与考试”“课程成绩”“文枢工作区”。整页同标签导航到 VUE_APP_COURSEWEAVE_URL 下的 `/student/tasks`、`/student/grades`、`/student/home`，附 `?from=camp&classId=700`。文枢先核验本人可选班级，调用 selectStudentClass 后再加载目标数据。这些路径保持在文枢，避免跳转循环。学生工作区提供“返回营地”，以当前班级重新交换会话。游戏练习、存档与正式考核独立，跳转本身不创建塔局或提交成绩。
4. 文枢退出、换号或切班时注销已有游戏会话，新学生按当前班级重新绑定。营地退出调用 POST /logout 后前往文枢固定路径 `/login?camp=logout`，文枢在普通登录跳转守卫之前完成原有退出流程并清理查询串。退出失败给出明确提示。页面仅使用配置的固定来源和上述目标，URL 不携带凭据或任意返回地址。

## 联合验收

使用合成数据核对学生登录落点、多班切换、未绑定、教师深链和双向退出。检查刷新与后退、跨账号、过期、游戏离线及上游失败。学生从营地进入文枢提交正式任务，教师批改发布，学生查阅已发布成绩后回营地继续原局。验证桌面、窄屏及独立模式。验收记录区分真实联调、模拟接口和待验证项。
