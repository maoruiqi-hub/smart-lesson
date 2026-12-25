-- Fictional records for an EMPTY local H2 database only.
INSERT INTO student(student_no,name,username,password) VALUES
 ('7701','演示同学','study7701','StudyDemo7701'), ('7702','第二位同学','study7702','StudyDemo7702');
INSERT INTO course(course_code,course_name,teacher,description) VALUES ('1','Python 序列基础','示例教师','从索引到切片');
INSERT INTO lesson(lesson_no,course_code,lesson_title,resource_type,resource_url) VALUES
 ('8','1','索引与切片','video','resource/study-demo/slice.mp4');
INSERT INTO knowledge_point(knowledge_point_id,course_code,lesson_no,name,chapter,description,importance) VALUES
 ('101','1','8','索引','序列','下标从零开始，负数下标从末尾向前计数。',3),
 ('102','1','8','列表切片','序列','切片 a[start:stop:step] 包含起点，不含终点。注意负步长的方向。',3),
 ('103','1',NULL,'列表推导式','列表变换','把循环和筛选写为一条表达式。',2),
 ('104','1',NULL,'序列遍历','列表变换','用 for 依次读取序列的元素。',1);
INSERT INTO knowledge_relation(course_code,from_knowledge_point_id,to_knowledge_point_id,relation_type) VALUES
 ('1','101','102','prerequisite'), ('1','102','103','prerequisite'),('1','101','104','prerequisite');
INSERT INTO knowledge_mastery(mastery_id,student_no,course_code,knowledge_point_id,mastery_score,source_type,updated_at) VALUES
 ('m1','7701','1','101',90,'assessment',CURRENT_TIMESTAMP),('m2','7701','1','102',55,'assessment',CURRENT_TIMESTAMP),
 ('m3','7701','1','104',73,'assessment',CURRENT_TIMESTAMP);
INSERT INTO ability_point(ability_point_id,course_code,name) VALUES ('201','1','序列操作');
INSERT INTO ability_knowledge_point(ability_point_id,knowledge_point_id) VALUES ('201','101'),('201','102');
INSERT INTO course_resource(resource_id,course_code,title,resource_type,file_url,original_filename,knowledge_point_id,uploaded_at) VALUES
 ('701','1','切片右边界','video','private-resource/study-demo/slice.mp4','slice.mp4','102',CURRENT_TIMESTAMP),
 ('702','1','切片速查笔记','text','private-resource/study-demo/notes.txt','notes.txt','102',CURRENT_TIMESTAMP);
INSERT INTO t62_study_material(course_code,kind,resource_id,duration_sec,segments) VALUES
 ('1','upload','701',180,'[{"kpId":"102","startSec":120,"endSec":150,"title":"右边界"}]'),
 ('1','lesson','8',180,'[{"kpId":"101","startSec":0,"endSec":30},{"kpId":"102","startSec":120,"endSec":150}]');
INSERT INTO learning_task(task_no,course_code,task_name,task_type,knowledge_points,description,score,status,max_attempts,allow_late) VALUES
 ('501','1','切片概念小测','quiz','["102"]','选择正确结果',20,'published',3,0),
 ('502','1','切片练习报告','实验报告','["102"]','用例子解释为什么 a[1:4] 只取三个元素。',20,'published',3,0),
 ('503','1','视频学习','video','["102"]','观看切片教学视频',0,'published',3,0),
 ('504','1','阅读笔记','reading','["102"]','阅读后确认完成',0,'published',3,0);
INSERT INTO task_assignment(task_no,course_code,student_no,assigned_at,status)
 SELECT task_no,'1','7701',CURRENT_TIMESTAMP,'assigned' FROM learning_task WHERE course_code='1';
INSERT INTO t62_study_binding VALUES ('1','503','upload','701'),('1','504','upload','702');
INSERT INTO question(question_id,course_code,knowledge_point_id,type,stem,options,answer,difficulty,score) VALUES
 ('901','1','102','single','a = [0,1,2,3,4]，a[1:4] 的结果是？','["[1,2,3]","[1,2,3,4]","[0,1,2]"]','A',1,5),
 ('902','1','102','single','a[::2] 的步长是？','["1","2","3"]','B',1,5),
 ('903','1','102','fill','a=[1,2,3]，len(a[:2]) 等于几？请填数字。',NULL,'2',1,5),
 ('904','1','102','fill','a=[0,1,2,3]，len(a[1:]) 是多少？',NULL,'3',1,5),
 ('905','1','102','single','哪个表达式可以反转序列？','["a[1:]","a[::-1]","a[:1]"]','B',1,5),
 ('906','1','102','fill','a=[0,1,2]，len(a[2:2]) 等于几？',NULL,'0',1,5),
 ('907','1','102','single','a[:3] 最多返回几个元素？','["2","3","4"]','B',1,20);
INSERT INTO task_question(task_no,question_id) VALUES ('501','907');
INSERT INTO t62_practice_question(course_code,question_id) SELECT '1',question_id FROM question WHERE course_code='1' AND question_id<>'907';

-- Demo evidence keeps the existing migration from resetting unsupported mastery values.
INSERT INTO question(question_id,course_code,knowledge_point_id,type,stem,answer,difficulty,score) VALUES
 ('908','1','101','fill','序列的第一个下标是？','0',1,5),
 ('909','1','104','fill','遍历三个值会进行几次循环？','3',1,5);
INSERT INTO learning_answer_evidence(evidence_id,student_no,course_code,question_id,knowledge_point_id,difficulty,
 attempt_no,first_attempt,correct,answer_content,source_type,source_id,idempotency_key,formula_version,answered_at) VALUES
 ('e101','7701','1','908','101',1,1,true,true,'0','battle_room','prior1','demo:101','progressive-v1',CURRENT_TIMESTAMP),
 ('e102','7701','1','907','102',1,1,true,false,'A','battle_room','prior2','demo:102','progressive-v1',CURRENT_TIMESTAMP),
 ('e104','7701','1','909','104',1,1,true,true,'3','battle_room','prior3','demo:104','progressive-v1',CURRENT_TIMESTAMP);

-- Course-only practice events. These do not register anyone with an external organizer.
INSERT INTO t62_contest(course_code,contest_id,title,description,venue,opens_at,closes_at,starts_at,medal,medal_title,is_demo) VALUES
 ('1','python-sprint','星火杯 · Python 编程赛','用索引、切片与循环解决三道编程题，适合想练习序列操作的同学。','线上个人赛 · 60 分钟',
  DATEADD('DAY',-2,CURRENT_TIMESTAMP),DATEADD('HOUR',36,CURRENT_TIMESTAMP),DATEADD('HOUR',48,CURRENT_TIMESTAMP),'cup','星火杯先锋',TRUE),
 ('1','python-creative','算法创想赛 · 数据故事','用 Python 整理一组数据并制作可视化作品，展示你的分析思路。','线上作品赛 · 个人投稿',
  DATEADD('DAY',-1,CURRENT_TIMESTAMP),DATEADD('DAY',5,CURRENT_TIMESTAMP),DATEADD('DAY',6,CURRENT_TIMESTAMP),'quill','创想之羽',TRUE);
