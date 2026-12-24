-- Dedicated H2 fixture, applied after the test schema and legacy migrations.
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,importance)
VALUES ('102','1','列表切片',3),('103','1','列表索引',2);

INSERT INTO student_tower_run(run_id,student_no,course_code,version,status,current_node_id,route_source,ai_snapshot_json)
VALUES ('R7','7701','1',7,'active','N3','t62','{
 "graphVersion":"D5","rulesVersion":"0.2","focusKpId":"102","remaining":[],"warnings":[],
 "nodes":[
 {"nodeId":"N3","kpId":"102","kpName":"列表切片","roomType":"event","row":1,"col":1,"requires":[],"boundEliteId":"N4","reason":"专项练习或直接挑战","mastery":70},
 {"nodeId":"N4","kpId":"102","kpName":"列表切片","roomType":"elite","row":2,"col":1,"requires":["N3"],"reason":"在事件房选择打法","mastery":70,"total":6,"enemyHp":42},
 {"nodeId":"N5","kpId":"103","kpName":"列表索引","roomType":"battle","row":3,"col":1,"requires":["N4"],"reason":"完成精英战后解锁","mastery":65,"total":5,"enemyHp":30}
 ]}');
INSERT INTO student_tower_node(node_id,run_id,node_order,row_no,col_no,room_type,status,knowledge_point_id)
VALUES ('N3','R7',1,1,1,'event','available','102'),
       ('N4','R7',2,2,1,'elite','locked','102'),
       ('N5','R7',3,3,1,'battle','locked','103');

INSERT INTO question(question_id,course_code,knowledge_point_id,type,stem,options,answer) VALUES
('S01','1','102','single','a = [2, 4, 6, 8]，a[1:3] 的结果是？','["[2, 4]","[4, 6]","[4, 6, 8]","[6, 8]"]','B'),
('S02','1','102','multi','a = [1, 2, 3]，哪些切片可以取出完整列表？','["a[:]","a[1:]","a[0:3]","a[:-1]"]','A,C'),
('S03','1','102','single','a = [3, 5, 7]，a[:2] 包含几个元素？','["0","1","2","3"]','C'),
('S04','1','102','single','a = [1, 3, 5, 7]，a[::2] 的结果是？','["[1, 5]","[3, 7]","[1, 3]","[5, 7]"]','A'),
('S05','1','102','single','哪个切片能把列表 a 逆序？','["a[:1]","a[-1:]","a[::-1]","a[::1]"]','C'),
('S06','1','102','multi','a = [2, 4, 6]，哪些切片返回空列表？','["a[1:1]","a[-1:]","a[:1]","a[3:]"]','A,D'),
('S07','1','102','single','a = [4, 6, 8]，a[-2:] 的结果是？','["[4, 6]","[6, 8]","[8]","[]"]','B'),
('S08','1','102','single','a = [1, 2]，a[:10] 的结果是？','["报错","[]","[1]","[1, 2]"]','D'),
('S09','1','102','single','a = [2, 3, 4]，a[1:] 的首个元素是？','["2","3","4","1"]','B'),
('I01','1','103','single','Python 列表的首个索引是？','["0","1","2","3"]','A'),
('I02','1','103','multi','a = [3, 5, 7]，哪些表达式可得到 7？','["a[2]","a[1]","a[-1]","a[0]"]','A,C'),
('I03','1','103','single','a = [1, 4]，a[-1] 是？','["0","1","4","报错"]','C'),
('I04','1','103','single','a = [3, 5]，哪个索引越界？','["0","1","-1","2"]','D'),
('I05','1','103','single','a = [1, 3, 6]，a.index(3) 是？','["1","2","3","0"]','A');
