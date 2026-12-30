# TASK-04 数据库变更说明

本次在本机 **MySQL 8.0.41、端口 13317、隔离库 `task04_lab`** 验证。基线来自 `task03_lab` 的独立副本。三个增量脚本均按顺序执行两遍，测试数据生成器也运行两遍。未迁移业务库，未在 KingbaseES 上执行。

## 1. 核对目标与备份

项目 [Docker Compose](../../backend/docker-compose.yml) 将 MySQL 容器的 3306 映射到宿主机 3307，将 KingbaseES 的 54321 映射到 15432。上述端口均不同于本次独立 MySQL 的 13317。通过端口映射连接时，`@@port` 返回数据库进程的监听端口，还应核对客户端连接目标、实例标识和当前库名。

1. 保留 TASK-03 应用版本、数据库完整结构和数据、索引、视图、触发器及文件附件。暂停相关写入，记录备份时间和一致性位置。在独立实例或新库还原，检查行数、主键和代表性答卷，确认备份可用。
2. 先在还原副本做下列只读预检。发现当前库错误、缺少前置表、同名结构定义不一致或重复成绩时，先保全记录并核实来源。不要覆盖业务库或自动合并成绩。
3. 应用默认使用 Hibernate `validate`。先执行 SQL，再启动匹配的后端。无需将环境配置改成自动建表或重建模式。

### 只读预检 SQL

以下查询适用于 MySQL 8，既可在 TASK-03 副本执行，也可在迁移后复查。查询只返回结构、计数和异常记录标识。

```sql
START TRANSACTION READ ONLY;
SELECT VERSION() AS server_version, @@hostname AS server_host,
       @@port AS server_port, @@server_uuid AS instance_id, DATABASE() AS current_db;

SELECT table_name, engine, table_collation
FROM information_schema.tables
WHERE table_schema = DATABASE()
  AND table_name IN ('teaching_class','class_student','student_profile','user',
                     'learning_task','task_submission','exam_publication','exam_attempt',
                     'grade_item','grade_weight_change','grade_correction')
ORDER BY table_name;

SELECT table_name, column_name, column_type, is_nullable, extra
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name IN ('teaching_class','class_student','student_profile','learning_task',
                     'task_submission','exam_attempt','grade_item',
                     'grade_weight_change','grade_correction')
ORDER BY table_name, ordinal_position;

SELECT table_name, index_name, non_unique,
       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS indexed_columns
FROM information_schema.statistics
WHERE table_schema = DATABASE()
  AND table_name IN ('grade_item','class_student','student_profile','learning_task',
                     'task_submission','exam_attempt','grade_weight_change','grade_correction')
GROUP BY table_name, index_name, non_unique
ORDER BY table_name, index_name;

SELECT 'grade_item' AS table_name, COUNT(*) AS rows_exact FROM grade_item
UNION ALL SELECT 'class_student', COUNT(*) FROM class_student
UNION ALL SELECT 'learning_task', COUNT(*) FROM learning_task
UNION ALL SELECT 'task_submission', COUNT(*) FROM task_submission
UNION ALL SELECT 'exam_attempt', COUNT(*) FROM exam_attempt
UNION ALL SELECT 'exam_publication', COUNT(*) FROM exam_publication;

SELECT task_id, student_id, COUNT(*) AS duplicate_count
FROM grade_item WHERE task_id IS NOT NULL
GROUP BY task_id, student_id HAVING COUNT(*) > 1;

SELECT g.id, g.task_id, g.class_id, t.class_id AS task_class
FROM grade_item g LEFT JOIN learning_task t ON t.id = g.task_id
WHERE (g.task_id IS NOT NULL AND (t.id IS NULL OR g.class_id <> t.class_id))
   OR g.total_score IS NULL OR g.total_score <= 0
   OR g.score IS NULL OR g.score < 0 OR g.score > g.total_score;

SELECT id FROM teaching_class
WHERE course_info_json IS NOT NULL AND TRIM(course_info_json) <> ''
  AND JSON_VALID(course_info_json) = 0;
COMMIT;
```

未迁移时两张审计表和四个新增字段可以不存在。JSON 语法检查不等于权重校验，还需通过班级成绩接口核对组成、合计和关联任务。若预检在某条语句中断，结束只读事务后再操作。

## 2. 迁移顺序和结构

在已核实的目标副本上，使用同一 MySQL 会话按下表顺序执行各文件的完整内容。DDL 会隐式提交，脚本报错后须先确认已生效的结构。脚本不会删除旧记录或批量回填业务值。

| 顺序 | 变更 | 作用 |
|---|---|---|
| [01-weights.sql](sql/01-weights.sql) | 新建 `grade_weight_change`，自增主键 `id`、`class_id`、`teacher_id`、`revision`、`before_weights`、`after_weights`、`changed_at`。唯一键 `uk_grade_weight_version(class_id,revision)` | 保存教师确认修改前后的权重及班级版本。当前配置仍在 `teaching_class.course_info_json` 内 |
| [02-publication.sql](sql/02-publication.sql) | 为 `grade_item` 增加四个可空字段，尝试建立唯一键 `uk_grade_task_student(task_id,student_id)`，新建 `grade_correction` | 区分缺交、缺考与免计入，保留首次发布时间、更正时间、版本及变更历史 |
| [03-lookup.sql](sql/03-lookup.sql) | 为成绩、班籍、提交、答卷、学籍增加五组查询索引，遇已有相同前导列的索引则跳过 | 按班级或任务批量读取，支持个人详情 |

### 正式成绩与更正历史

| `grade_item` 字段 | MySQL 类型 | 含义 |
|---|---|---|
| `outcome` | `VARCHAR(16)` | `SCORED` 表示正常给分，包含真实零分。`ABSENT`、`MISSING` 分别表示确认缺考、缺交。`EXEMPT` 表示免计入，分数字段因旧表非空约束存 0，统计排除该行 |
| `published_at` | `DATETIME(6)` | 发布时刻。旧记录可为空 |
| `corrected_at` | `DATETIME(6)` | 最近一次正式更正的时刻 |
| `audit_version` | `INT` | 乐观并发校验版本。旧记录空值读作 0，更正后增加 |

`grade_correction` 以自增 `id` 为主键，记录 `task_id`、`student_id`、`teacher_id`、`grade_id`、`question_id`、`old_score/new_score`、`old_total/new_total`、`old_comment/comment_text`、`reason` 和 `changed_at`。四个分值均为 `DECIMAL(6,2)`。发布前复核允许 `grade_id` 为空，非逐题变更允许 `question_id` 为空。按 `ix_correction_task_student(task_id,student_id,id)` 查询历史。更正接口同时维护答卷或作业提交、正式分和审计行，详见[发布与更正接口](发布与更正接口.md)。

**重复成绩处理。** 02 首先报告非空任务的重复组。发现冲突时，脚本会提示 `duplicate grades, unique index deferred` 并跳过唯一索引，其他变更仍可执行。此时迁移尚未完整通过，须比对原始提交、答卷、来源编号、历史发布时间及批改人，完成经确认的修复并重跑 02。不得仅取最高分或按编号批量删除。旧表允许 `task_id` 为空，MySQL 唯一键不能约束这些行，需单独核查用途。

**复查。** 重跑只读预检，确认字段类型、索引列序、唯一性与审计表结构。重复组应为零，导入测试数据前旧表行数应与基线一致。按主键抽查旧分数、作答和快照内容。脚本按已有字段、表或索引判断是否跳过，不会自动修正同名异构对象。启动后复核旧班读取、未发布分数隔离、权重保存与版本冲突、重复发布、更正及导出。

## 3. 旧数据读取规则

- [GradeWeights](../../backend/src/main/java/com/smartcourse/backend/service/GradeWeights.java) 按教学班读取 `gradeWeights` 和 `gradeVersion`，支持旧的 JSON 对象与外层字符串编码。缺少版本时按 0 处理。未配置时按已关联组成均分权重，无关联时默认作业 40%、考试 60%。已有配置遗漏的关联组成以 0 权重补入。查询不写回，保存时保留其他配置字段并追加审计。原配置无法解析时阻止覆盖。
- [GradeSource](../../backend/src/main/java/com/smartcourse/backend/service/GradeSource.java) 以同班、未删除且状态为 `GRADED` 的教学任务判定成绩已发布。旧行没有发布时间时不猜测具体时刻，也不把空的 `outcome` 自动标记为缺考。历史重复组按批改时间、主键由新到旧取一条供读取，仍需按上节排查约束问题。
- [GradebookService](../../backend/src/main/java/com/smartcourse/backend/service/GradebookService.java) 优先读取正式行。旧考试确无正式行时，仅在任务已发布、班籍匹配、存在唯一已提交且已批改的答卷、卷号一致且分数有效时兼容读取。不会同时计入两份分数，也不会由 GET 生成正式行。历史快照不足时不拿现题库补造知识点证据。

## 4. 索引与执行计划

以下为隔离库班级 700 的 `EXPLAIN` 对照，列出访问类型与优化器估计扫描行数。行数随数据规模和统计信息改变，不能直接解释为耗时或接口返回条数。

| 表与过滤条件 | 03 的索引及列序 | 变更前 | 变更后 |
|---|---|---|---|
| `grade_item`，班级 700 | `ix_book_grade_item(class_id,student_id)` | ALL 2526 | ref 150 |
| `class_student`，班级 700 且未删除 | `ix_book_class_student(class_id,deleted,status)` | ALL 529 | ref 30 |
| `task_submission`，任务 18、20、23、24 且未删除 | `ix_book_task_submission(task_id,deleted,student_id)` | ALL 2016 | range 118 |
| `exam_attempt`，任务 19、21、22 | `ix_book_exam_attempt(task_id,student_id)` | ALL 731 | range 87 |
| `student_profile`，学员编号集合且未删除 | `ix_book_student_profile(user_id,deleted)` | 未记录 | 未记录 |

`learning_task` 当时只有 57 行，本次未新增索引。复查时先确认任务实际归属，再套用相应 ID。下列语句只读取执行计划，可在索引变更前后的同一份测试样本上比较。

```sql
EXPLAIN SELECT * FROM grade_item WHERE class_id = 700;
EXPLAIN SELECT * FROM class_student WHERE class_id = 700 AND deleted = 0;
EXPLAIN SELECT * FROM task_submission WHERE task_id IN (18,20,23,24) AND deleted = 0;
EXPLAIN SELECT * FROM exam_attempt WHERE task_id IN (19,21,22);
```

## 5. 隔离测试数据与清理

[fixtures/lab.py](fixtures/lab.py) 提供 `populate(db, groups)`，仅供本次 TASK-03 测试副本使用，无应用启动钩子。先完成迁移，另存**尚未生成测试数据的迁移后基线**。核对隔离库内已有课程 700、教师 41001 与 41002、学生 42001、任务 13 和 16 对应的两份发布快照。不同部署的编号可能不同，不满足前提时停止，不要放宽脚本中的保护条件。

在项目根目录使用已安装 PyMySQL 的 Python 3 交互环境，保留断言，使用仅可访问隔离库的账号。脚本依赖默认元组游标，提交或回滚由生成器管理。

```python
import getpass
import pymysql
import runpy

populate = runpy.run_path("docs/TASK-04/fixtures/lab.py")["populate"]
groups = [(700, 30), (701, 32), (702, 30), (710, 30), (711, 100), (712, 300)]
db = pymysql.connect(host="127.0.0.1", port=13317, database="task04_lab",
                     user=input("隔离库账号 "), password=getpass.getpass(),
                     charset="utf8mb4", autocommit=False)
try:
    populate(db, groups)
finally:
    db.close()
```

生成器检查库名、服务器端口与快照数量。班级编号用作固定随机种子。班 700、701 用于同教师跨班和同一学生跨班，702 用于同名班级的教师隔离，710、711、712 用于不同规模性能检查。作答、批改、发布记录和逐题分数均写入测试副本。未发布和待批记录保留原状态，页面按正常接口查询。

再次运行时，已存在且班名、教师一致的班级会输出 `already present` 并跳过。脚本不会重置已批改的成绩，也不负责修复残缺班级。可用以下只读查询复核名册。若某班缺行，先检查副本来源。

```sql
SELECT class_id, COUNT(DISTINCT student_id) AS active_students
FROM class_student
WHERE class_id IN (700,701,702,710,711,712) AND deleted = 0 AND status = 'ACTIVE'
GROUP BY class_id ORDER BY class_id;
```

**仅清理测试数据。** 停止指向本轮副本的测试应用，保存验收记录，将迁移后、造数前的基线恢复到另一个独立测试实例或新副本，验证原有数据并切换测试应用。若要重跑生成器，使用满足其库名及端口检查的独立实例，并先停止占用该端口的本轮测试实例。旧测试副本保留待核验。不要按用户、班级或任务编号范围删除记录，学生 42001 和旧试卷快照会被测试班复用。

## 6. 回退与数据库兼容性

- **未发生新写入**时，停止新版本应用，核实原备份可读，切回迁移前副本和匹配的 TASK-03 应用。验证旧成绩、附件和答卷，保留迁移失败的副本便于排查。单次事务回滚无法撤销已提交的 DDL。
- **已有新写入**时，先停写并另存现库。对照基线保全新增提交、答卷、正式成绩、班级配置、两张审计表及附件，先在独立副本演练增量核对与兼容转换。旧版本不能完整表达免计入及更正历史，核对完成前不直接切回旧库。优先在现有结构上修复，禁止通过删列、清表或覆盖整库回退。
- **KingbaseES 未实测。** 本次脚本使用 MySQL 的 `AUTO_INCREMENT`、`DATETIME(6)`、InnoDB、动态预处理语句和元数据目录。KingbaseES 需按目标版本与兼容模式另行处理自增主键、时间精度、布尔过滤、唯一约束和索引检测，再在独立副本验证驱动、JPA 映射、锁、事务和查询计划。请勿直接执行本目录的 MySQL 脚本或测试生成器。
