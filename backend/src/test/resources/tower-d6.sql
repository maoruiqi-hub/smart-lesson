-- Isolated D6 fixture after tower-d5.sql. N5 cleared, N3/N4 still open.
UPDATE student_tower_run SET current_node_id='S', ai_snapshot_json='{
 "graphVersion":"D6","rulesVersion":"0.2","focusKpId":"103","remaining":[],"warnings":[],
 "nodes":[
 {"nodeId":"N5","kpId":"103","kpName":"列表索引","roomType":"battle","row":1,"col":1,"requires":[],"reason":"起始关卡","total":5,"enemyHp":30},
 {"nodeId":"S","kpId":"103","kpName":"列表索引","roomType":"shop","row":2,"col":1,"requires":["N5"],"optional":true,"reason":"可选支路"},
 {"nodeId":"N3","kpId":"102","kpName":"列表切片","roomType":"event","row":2,"col":2,"requires":["N5"],"boundEliteId":"N4","reason":"专项练习或直接挑战"},
 {"nodeId":"R","kpId":"103","kpName":"列表索引","roomType":"rest","row":2,"col":3,"requires":["N5"],"optional":true,"reason":"可选支路"},
 {"nodeId":"N4","kpId":"102","kpName":"列表切片","roomType":"elite","row":3,"col":1,"requires":["N3"],"reason":"在事件房选择打法","total":6,"enemyHp":42},
 {"nodeId":"B","kpId":"102","kpName":"综合试炼","roomType":"boss","row":4,"col":1,"requires":["N4"],"total":8,"enemyHp":54,"reason":"击败最终守卫"}
 ]}' WHERE run_id='R7';
UPDATE student_tower_node SET status='cleared' WHERE node_id='N5';
INSERT INTO student_tower_node(node_id,run_id,node_order,row_no,col_no,room_type,status,knowledge_point_id)
VALUES ('S','R7',4,2,1,'shop','locked','103'),('R','R7',5,2,3,'rest','locked','103'),('B','R7',6,4,1,'boss','locked','102');
INSERT INTO tower_v2_action(run_id,revision,action_id,request_json,snapshot_json)
VALUES ('R7',1,'fixture','{}','{"phase":"map","revision":1,"life":50,"coins":55,"winStreak":2}');
