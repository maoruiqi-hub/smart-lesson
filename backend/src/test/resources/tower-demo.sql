-- Supplement study-demo.sql in an isolated H2 database. Never import into live courses.
INSERT INTO question(question_id,course_code,knowledge_point_id,type,stem,options,answer,difficulty,score) VALUES
 ('910','1','102','single','a = [3, 5, 7]，a[:1] 是？','["[3]","[3,5]","3"]','A',1,5),
 ('911','1','102','single','a = [2, 4, 6]，a[-1:] 的结果是？','["6","[6]","[2]"]','B',1,5),
 ('912','1','102','single','a = [1, 2, 3]，a[1:1] 的结果是？','["[2]","[1]","[]"]','C',1,5),
 ('913','1','104','single','for x in [4, 6, 8] 会循环几次？','["3","4","8"]','A',1,5),
 ('914','1','104','single','for i in range(3) 中最后一个 i 是？','["3","2","1"]','B',1,5),
 ('915','1','104','multi','哪些对象可直接用于 for 遍历？','["列表","字符串","整数"]','A,B',1,5),
 ('916','1','103','single','[x*x for x in range(3)] 的结果是？','["[1,4,9]","[0,1,4]","[0,1,2]"]','B',1,5),
 ('917','1','103','single','[i for i in range(4) if i%2] 的结果是？','["[1,3]","[0,2]","[2,4]"]','A',1,5),
 ('918','1','103','single','[x+1 for x in []] 的结果是？','["[1]","[0]","[]"]','C',1,5),
 ('919','1','101','single','a = [3, 5, 7]，a[0] 的值是？','["3","5","7"]','A',1,5),
 ('920','1','101','single','a = [3, 5, 7]，a[-1] 的值是？','["3","5","7"]','C',1,5),
 ('921','1','101','single','三个元素的列表，最大的非负下标是？','["1","2","3"]','B',1,5);
INSERT INTO t62_practice_question(course_code,question_id) SELECT '1',question_id FROM question WHERE question_id BETWEEN '910' AND '921';

-- Both copies are installed from the same sample file by the demo launcher.
UPDATE t62_study_material SET content_key='slice-intro' WHERE course_code='1' AND
 ((kind='lesson' AND resource_id='8') OR (kind='upload' AND resource_id='701'));

-- A short check from each lesson. These are separate from graded questions.
UPDATE knowledge_point SET description='下标从零开始，负数下标从末尾向前计数。想一想：a = [2, 5, 9]，a[-2] 取到谁？' WHERE knowledge_point_id='101';
UPDATE knowledge_point SET description='切片 a[start:stop:step] 包含起点，不含终点。想一想：a = [6, 7, 8, 9]，a[1:3] 会取到 9 吗？' WHERE knowledge_point_id='102';
UPDATE knowledge_point SET description='列表推导式可以把循环和筛选写在一起。想一想：[x*2 for x in [1, 2, 3] if x>1] 有几个元素？' WHERE knowledge_point_id='103';
UPDATE knowledge_point SET description='用 for 依次读取序列的元素。想一想：遍历 [5, 5, 7] 时，循环会遇到几次 5？' WHERE knowledge_point_id='104';

-- Completed coursework for the guide. These rows are loaded only by start-demo.ps1.
UPDATE learning_answer_evidence SET question_id='912',answer_content='A' WHERE evidence_id='e102';
UPDATE student SET name='林溪' WHERE student_no='7701';
UPDATE student SET name='周遥' WHERE student_no='7702';
UPDATE ability_point SET name='序列定位' WHERE ability_point_id='201';
INSERT INTO ability_point(ability_point_id,course_code,name) VALUES
 ('202','1','区间判断'),('203','1','循环控制'),('204','1','代码阅读'),('205','1','表达式构造');
INSERT INTO ability_knowledge_point(ability_point_id,knowledge_point_id) VALUES
 ('202','102'),('203','104'),('204','101'),('204','104'),('205','102'),('205','103');
INSERT INTO learning_task(task_no,course_code,task_name,task_type,knowledge_points,description,score,status,max_attempts,allow_late) VALUES
 ('491','1','下标与取值','作业','["101"]','用正负下标找到列表中的最后一个元素。',20,'published',1,0),
 ('492','1','切片的边界','作业','["102"]','解释切片的起点和终点。',20,'published',1,0),
 ('493','1','遍历与求和','作业','["104"]','写出遍历列表并求和的代码。',20,'published',1,0),
 ('494','1','序列综合练习','作业','["101","104"]','用不同的方式找出列表中所有偶数。',20,'published',1,0);
INSERT INTO task_assignment(task_no,course_code,student_no,assigned_at,status)
 SELECT task_no,'1','7701',DATEADD('DAY',-14,CURRENT_TIMESTAMP),'completed' FROM learning_task WHERE task_no IN ('491','492','493','494');
INSERT INTO task_submission(submission_id,task_no,student_no,attempt_number,content,submit_time,score,status,feedback) VALUES
 ('781','491','7701',1,'a[-1] 和 a[len(a)-1]',DATEADD('DAY',-12,CURRENT_TIMESTAMP),18,'graded','两种下标都写对了，再考虑空列表。'),
 ('782','492','7701',1,'从左侧下标开始取到右端。',DATEADD('DAY',-9,CURRENT_TIMESTAMP),11,'graded','右端下标本身不取，可以用 a[1:4] 验证。'),
 ('783','493','7701',1,'total = sum(a)',DATEADD('DAY',-6,CURRENT_TIMESTAMP),14,'graded','结果正确，试着再写一遍循环过程。'),
 ('784','494','7701',1,'[n for n in a if n % 2 == 0]',DATEADD('DAY',-3,CURRENT_TIMESTAMP),17,'graded','筛选条件正确，可以再补一种循环写法。');
