# Dify 导入说明

请先阅读 [部署状态与逐步导入说明](../TASK-07-Dify工作流说明.md)。两份 YAML 均为独立应用草案，只经过本地结构和逻辑检查。教师复核与成绩发布始终在 Java 平台完成。

简答题使用 grading_context，报告使用 homework_context，均需 system_prompt。报告额外保留 homework_file 和 homework_file_word。统一返回 result JSON 字符串。
