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
