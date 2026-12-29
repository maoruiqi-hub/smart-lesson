-- Additional course content for the local H2 demo only. No fabricated scores.
UPDATE course SET course_name='Python 程序设计', description='从序列操作到函数设计、算法应用与边界测试' WHERE course_code='1';
UPDATE knowledge_point SET description='用整数下标定位元素。0 指向第一项。负下标先加上序列长度，所以 -1 对应长度减一，指向最后一项。
示例：
a = [2, 5, 9]
a[0]     # 2
a[-1]    # a[3 - 1] 即 a[2]，值为 9
a[-2]    # 5
易错点：长度为 n 的序列，最大正向下标是 n - 1。
自测：给定 a = [2, 5, 9]，a[-3] 和 a[-4] 分别会发生什么？' WHERE knowledge_point_id='101' AND course_code='1';
UPDATE knowledge_point SET description='在序列中取出一个区间。起点包含在内，终点不包含在内，第三个参数决定步长。
示例：
a = [6, 7, 8, 9]
a[1:3]   # [7, 8]
a[::-1]  # [9, 8, 7, 6]
易错点：步长不能为 0。步长为负时，从右往左读。
自测：给定 a = [6, 7, 8, 9]，把 a[1:3] 改为 a[1:4]，结果会多出哪一项？' WHERE knowledge_point_id='102' AND course_code='1';
UPDATE knowledge_point SET description='按顺序遍历数据，先用条件筛选，再把表达式的结果放进新列表。
示例：
xs = [1, 2, 3]
[x * 2 for x in xs if x > 1]
# [4, 6]
易错点：放在 for 后面的 if 负责过滤元素。
自测：把 [x * 2 for x in [1, 2, 3] if x > 1] 中的条件改成 x >= 1，结果怎么变？' WHERE knowledge_point_id='103' AND course_code='1';
UPDATE knowledge_point SET description='for 逐个取得序列中的值。需要同时保留位置时，可以用 enumerate 配对下标与元素。
示例：
for i, v in enumerate([5, 7]):
    print(i, v)
# 0 5
# 1 7
易错点：直接遍历列表得到元素值，不一定是下标。
自测：用 enumerate([5, 7], start=1) 遍历时，下标和值分别发生了什么变化？' WHERE knowledge_point_id='104' AND course_code='1';
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('105','1','变量与类型','语言基础','变量名指向对象，对象的类型决定它可以参与哪些运算。
示例：
x = "12"
int(x) + 3  # 15
易错点：input() 返回字符串，做数值运算前要先转换。
自测：比较 int("12") + 3 和 "12" + "3"，两次结果的类型分别是什么？','2');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('106','1','条件判断','流程控制','if、elif 和 else 按顺序检查条件，只执行第一条成立的分支。
示例：
x = 5
if 0 < x < 10:
    print("范围内")
易错点：用 == 比较值是否相等，单个等号用于赋值。
自测：给定判断条件 0 < x < 10，依次把 x 设为 0、1、10，哪几次会进入分支？','3');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('107','1','循环与退出','流程控制','循环会重复执行一段代码。break 提前结束循环，continue 跳过本轮剩余语句。
示例：
for x in [2, 0, 3]:
    if x == 0:
        break
    print(x)  # 只输出 2
易错点：while 循环要确保条件能发生变化。
自测：遍历 [2, 0, 3]，遇到 0 时分别执行 break 和 continue，之后能否打印 3？','2');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('108','1','字符串处理','序列','字符串是不可变的字符序列。可以拆分、拼接或用替换操作生成新字符串。
示例：
s = "a,b,c"
"-".join(s.split(","))
# "a-b-c"
易错点：replace 返回新字符串，原字符串保持不变。
自测：令 s = "a,b,c"，执行 s.replace(",", "-") 后直接打印 s，结果是什么？','2');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('109','1','字典查找','数据结构','字典按键存储值。可以直接按键读取，或用 get 为不存在的键指定默认值。
示例：
counts = {"a": 2}
counts.get("b", 0)  # 0
易错点：in 默认检查键，检查值要用 values()。
自测：给定 counts = {"a": 2}，分别预测 "a" in counts 和 2 in counts 的结果。','3');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('110','1','集合运算','数据结构','集合只保留互不相同的元素，适合去重、检查成员及计算交集和并集。
示例：
a = {1, 2}
b = {2, 3}
a & b    # {2}
易错点：空集合要用 set() 创建，{} 创建的是字典。
自测：对 {1, 2} 和 {2, 3} 分别使用 & 和 |，结果里各有哪些元素？','2');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('111','1','函数与参数','函数设计','用参数接收输入，用 return 把结果交还给调用者。默认参数可以省略。
示例：
def scale(x, k=2):
    return x * k
scale(3)  # 6
易错点：没有显式返回值的函数返回 None。
自测：定义 scale(x, k=2) 返回 x * k。比较 scale(3) 和 scale(3, 4) 的返回值。','3');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('112','1','作用域','函数设计','函数中的局部变量有自己的作用范围。读取名字时先找局部，再查外层与全局。
示例：
x = 2
def f():
    x = 7
    return x
f(), x  # (7, 2)
易错点：在函数内赋值通常会创建局部变量。
自测：函数外 x 为 2，函数内令 x = 7，调用结束后再读取外面的 x 会得到什么？','2');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('113','1','异常处理','调试与测试','将可能失败的操作放在 try 中，用 except 分别处理可预期的异常。
示例：
try:
    n = int("?")
except ValueError:
    n = 0
易错点：优先捕获明确的异常类型，避免掩盖其他错误。
自测：把 int("?") 改成 int("7")，这次还会进入 except ValueError 分支吗？','2');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('114','1','排序与键函数','算法应用','sorted 返回排好序的新列表。用 key 指定比较依据，相同键的元素保留原有顺序。
示例：
sorted(["aa", "b"], key=len)
# ["b", "aa"]
易错点：list.sort() 原地修改列表，返回 None。
自测：按长度对 ["abc", "ba", "ab"] 排序，两个等长字符串的相对顺序怎样？','2');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('115','1','二分查找','算法应用','在有序序列中比较中点与目标，每次排除一半候选区间。
示例：
from bisect import bisect_left
a = [1, 4, 4, 7]
bisect_left(a, 4)  # 1
易错点：插入位置可能等于序列长度，读取前要检查边界。
自测：在 [1, 4, 4, 7] 上用 bisect_left 查找 4 和 8，哪一个返回值不能直接用作下标？','3');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('116','1','引用与拷贝','数据结构','赋值让两个名字指向同一个对象。浅拷贝只新建外层容器，内部对象仍可能共享。
示例：
a = [[1]]
b = a.copy()
b[0].append(2)
a  # [[1, 2]]
易错点：嵌套列表需要完全独立时，可使用 deepcopy。
自测：令 a = [[1]]，b = a.copy()。对 b 追加元素和对 b[0] 追加元素，哪种会改变 a？','2');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('117','1','递归','函数设计','把问题拆成更小的同类问题，达到基本情况时直接返回，随后逐层合并答案。
示例：
def total(n):
    if n == 0:
        return 0
    return n + total(n - 1)
total(3)  # 6
易错点：每次调用都应向终止条件靠近。
自测：把递归求和 total(3) 逐层展开，哪一次调用最先返回？','2');
INSERT INTO knowledge_point(knowledge_point_id,course_code,name,chapter,description,importance) VALUES
 ('118','1','边界测试','调试与测试','选择空输入、最小值和临界值来检查程序在边界附近的行为。
示例：
def first(a):
    return a[0] if a else None
assert first([]) is None
易错点：除了正常输入，也要测试刚好越界和重复元素。
自测：设计三组输入，分别检验取首元素的函数能否处理空列表、单个元素和首元素为 0 的情况。','2');
INSERT INTO knowledge_relation(course_code,from_knowledge_point_id,to_knowledge_point_id,relation_type) VALUES
 ('1','105','101','prerequisite'),
 ('1','105','106','prerequisite'),
 ('1','105','109','prerequisite'),
 ('1','106','107','prerequisite'),
 ('1','104','107','prerequisite'),
 ('1','104','103','prerequisite'),
 ('1','106','103','prerequisite'),
 ('1','101','108','prerequisite'),
 ('1','109','110','prerequisite'),
 ('1','106','111','prerequisite'),
 ('1','111','112','prerequisite'),
 ('1','106','113','prerequisite'),
 ('1','111','114','prerequisite'),
 ('1','104','114','prerequisite'),
 ('1','114','115','prerequisite'),
 ('1','101','115','prerequisite'),
 ('1','101','116','prerequisite'),
 ('1','111','117','prerequisite'),
 ('1','106','117','prerequisite'),
 ('1','113','118','prerequisite'),
 ('1','102','118','prerequisite');
UPDATE ability_point SET name='数据建模' WHERE ability_point_id='201' AND course_code='1';
UPDATE ability_point SET name='逻辑推理' WHERE ability_point_id='202' AND course_code='1';
UPDATE ability_point SET name='算法设计' WHERE ability_point_id='203' AND course_code='1';
UPDATE ability_point SET name='程序阅读' WHERE ability_point_id='204' AND course_code='1';
UPDATE ability_point SET name='抽象表达' WHERE ability_point_id='205' AND course_code='1';
INSERT INTO ability_knowledge_point(ability_point_id,knowledge_point_id) VALUES
 ('201','105'),
 ('201','109'),
 ('201','110'),
 ('201','116'),
 ('202','106'),
 ('202','107'),
 ('202','115'),
 ('202','118'),
 ('203','103'),
 ('203','107'),
 ('203','114'),
 ('203','115'),
 ('203','117'),
 ('204','108'),
 ('204','112'),
 ('204','113'),
 ('204','116'),
 ('204','118'),
 ('205','111'),
 ('205','112'),
 ('205','117');
INSERT INTO question(question_id,course_code,knowledge_point_id,type,stem,options,answer,difficulty,score) VALUES
 ('3000','1','105','single','int("12") + 3 的值？','["15", "123", "报错"]','A','1','5'),
 ('3001','1','105','single','两段字符串 "1" + "2" 拼接后得到？','["3", "\"3\"", "\"12\""]','C','2','5'),
 ('3002','1','105','single','bool(0) 的值？','["True", "False", "None"]','B','2','5'),
 ('3003','1','105','single','表达式 5 / 2 的结果类型？','["int", "float", "str"]','B','3','5'),
 ('3004','1','105','single','len(str(120)) 的值是多少？','["3", "2", "120"]','A','4','5'),
 ('3005','1','105','single','字符串 "8" 转为整数要用哪个函数？','["list", "len", "int"]','C','5','5'),
 ('3006','1','106','single','0 < 5 < 10 的结果？','["False", "True", "None"]','B','1','5'),
 ('3007','1','106','single','哪个条件在 x 为偶数时成立？','["x % 2 == 0", "x % 2 == 1", "x == 2"]','A','2','5'),
 ('3008','1','106','single','if 和 elif 条件同时成立会执行哪段？','["两段都执行", "只有 elif", "只有 if"]','C','2','5'),
 ('3009','1','106','single','空列表在 if 条件中如何判断？','["真", "触发异常", "假"]','C','3','5'),
 ('3010','1','106','single','not (True and False) 的值？','["False", "True", "None"]','B','4','5'),
 ('3011','1','106','single','判断两个数是否相等的运算符？','["==", "=", "!="]','A','5','5'),
 ('3012','1','107','single','哪个语句立即结束本层循环？','["continue", "pass", "break"]','C','1','5'),
 ('3013','1','107','single','哪个语句跳到下一轮循环？','["break", "continue", "return"]','B','2','5'),
 ('3014','1','107','single','list(range(1, 6, 2)) 是？','["[1,3,5]", "[1,3,5,6]", "[2,4,6]"]','A','2','5'),
 ('3015','1','107','single','初始 i=0，每轮 i+=1，while i<4 执行几轮？','["4", "3", "5"]','A','3','5'),
 ('3016','1','107','single','for 遍历空列表会执行几轮？','["1", "报错", "0"]','C','4','5'),
 ('3017','1','107','single','循环中使用 break 后，循环的 else 块会执行吗？','["一定执行", "不会", "执行两次"]','B','5','5'),
 ('3018','1','108','single','"a,b".split(",") 的结果？','["[\"a\",\"b\"]", "\"ab\"", "[\"a,b\"]"]','A','1','5'),
 ('3019','1','108','single','"Py".lower() 的结果？','["\"PY\"", "\"Py\"", "\"py\""]','C','2','5'),
 ('3020','1','108','single','"abc".replace("b","x") 得到？','["\"abc\"", "\"axc\"", "\"xc\""]','B','2','5'),
 ('3021','1','108','single','"-".join(["a","b"]) 得到？','["\"ab-\"", "\"a-b\"", "\"-ab\""]','B','3','5'),
 ('3022','1','108','single','"abcd"[1:3] 是？','["\"bc\"", "\"bcd\"", "\"ab\""]','A','4','5'),
 ('3023','1','108','single','" a b ".strip() 是？','["\"ab\"", "\" a b \"", "\"a b\""]','C','5','5'),
 ('3024','1','109','single','d={"a":2} 时 d.get("b",0) 的值？','["2", "0", "None"]','B','1','5'),
 ('3025','1','109','single','对字典 d，x in d 默认检查什么？','["键", "值", "键值对"]','A','2','5'),
 ('3026','1','109','single','访问字典中不存在的键 d["x"] 会怎样？','["返回 0", "返回 None", "KeyError"]','C','2','5'),
 ('3027','1','109','single','字典里同一键再次赋值会怎样？','["保留两个条目", "一定报错", "替换旧值"]','C','3','5'),
 ('3028','1','109','single','哪个类型可以作为字典的键？','["列表", "字符串", "字典"]','B','4','5'),
 ('3029','1','109','single','遍历键值对应该调用哪个方法？','["items()", "values()", "keys()"]','A','5','5'),
 ('3030','1','110','single','怎样建立空集合？','["{}", "[]", "set()"]','C','1','5'),
 ('3031','1','110','single','len(set([1,1,2])) 等于？','["3", "2", "1"]','B','2','5'),
 ('3032','1','110','single','{1,2} & {2,3} 是？','["{2}", "{1,3}", "{1,2,3}"]','A','2','5'),
 ('3033','1','110','single','{1,2} - {2,3} 是？','["{1}", "{3}", "{1,3}"]','A','3','5'),
 ('3034','1','110','single','向已有元素的集合重复添加该元素，长度如何变化？','["加一", "减一", "不变"]','C','4','5'),
 ('3035','1','110','single','{1,2}.union({2,3}) 的长度？','["4", "3", "2"]','B','5','5'),
 ('3036','1','111','single','定义普通函数的关键字？','["def", "func", "class"]','A','1','5'),
 ('3037','1','111','single','函数没有显式 return 时返回什么？','["0", "False", "None"]','C','2','5'),
 ('3038','1','111','single','def f(x,y=3): return x+y，f(2) 的结果？','["2", "5", "报错"]','B','2','5'),
 ('3039','1','111','single','哪种语句会立即返回调用者？','["pass", "return", "continue"]','B','3','5'),
 ('3040','1','111','single','def f(*args): return len(args)，f(3,4) 的结果？','["2", "7", "1"]','A','4','5'),
 ('3041','1','111','single','执行 def f(x=2): return x*x 后，f(3) 的值？','["4", "6", "9"]','C','5','5'),
 ('3042','1','112','single','函数内新定义的普通变量通常属于哪个作用域？','["全局", "局部", "内置"]','B','1','5'),
 ('3043','1','112','single','函数内声明要修改模块级变量用什么关键字？','["global", "local", "extern"]','A','2','5'),
 ('3044','1','112','single','内层函数重绑定外层函数已有的局部变量用？','["global", "public", "nonlocal"]','C','2','5'),
 ('3045','1','112','single','同名变量同时在局部和全局存在时优先读哪个？','["全局", "随机", "局部"]','C','3','5'),
 ('3046','1','112','single','读取从未定义过的名字通常出现什么异常？','["KeyError", "NameError", "IndexError"]','B','4','5'),
 ('3047','1','112','single','x=1，函数内部仅执行 x=2，调用后外部 x 是？','["1", "2", "None"]','A','5','5'),
 ('3048','1','113','single','int("abc") 会抛出什么异常？','["KeyError", "IndexError", "ValueError"]','C','1','5'),
 ('3049','1','113','single','用于捕获异常的关键字？','["raise", "except", "return"]','B','2','5'),
 ('3050','1','113','single','哪个块可用于无论是否抛出异常都执行清理？','["finally", "else", "if"]','A','2','5'),
 ('3051','1','113','single','读取空列表的第一个元素通常触发？','["IndexError", "ValueError", "KeyError"]','A','3','5'),
 ('3052','1','113','single','主动抛出异常使用？','["pass", "try", "raise"]','C','4','5'),
 ('3053','1','113','single','try 正常执行结束且未抛出异常时可进入哪个分支？','["except", "else", "raise"]','B','5','5'),
 ('3054','1','114','single','sorted([3,1,2]) 的结果？','["[1,2,3]", "[3,2,1]", "None"]','A','1','5'),
 ('3055','1','114','single','列表 a 调用 a.sort() 的返回值？','["新列表", "True", "None"]','C','2','5'),
 ('3056','1','114','single','按字符串长度排序要传哪个参数？','["reverse=len", "key=len", "key=len()"]','B','2','5'),
 ('3057','1','114','single','降序排序应指定？','["reverse=False", "reverse=True", "key=True"]','B','3','5'),
 ('3058','1','114','single','sorted(["aa","b","cc"],key=len) 的首项？','["\"b\"", "\"aa\"", "\"cc\""]','A','4','5'),
 ('3059','1','114','single','稳定排序遇到键值相同的元素时会怎样？','["逆转相对次序", "删除重复项", "保留相对次序"]','C','5','5'),
 ('3060','1','115','single','普通二分查找对序列的前提？','["无重复值", "有序", "长度为偶数"]','B','1','5'),
 ('3061','1','115','single','二分查找的典型时间复杂度？','["O(log n)", "O(n²)", "O(n)"]','A','2','5'),
 ('3062','1','115','single','闭区间 [2,6] 的中间下标？','["3", "5", "4"]','C','2','5'),
 ('3063','1','115','single','bisect_left([1,4,4],4) 返回？','["2", "3", "1"]','C','3','5'),
 ('3064','1','115','single','bisect_left([1,3],5) 返回？','["1", "2", "-1"]','B','4','5'),
 ('3065','1','115','single','在递增序列中目标小于中间元素，应继续查哪半边？','["左侧", "右侧", "两侧都查"]','A','5','5'),
 ('3066','1','116','single','a=[1]，b=a，b.append(2) 后 a 是？','["[1]", "[2]", "[1,2]"]','C','1','5'),
 ('3067','1','116','single','a.copy() 对列表进行哪种复制？','["深拷贝", "浅拷贝", "直接赋值"]','B','2','5'),
 ('3068','1','116','single','深拷贝嵌套列表通常使用？','["copy.deepcopy", "list.sort", "str.copy"]','A','2','5'),
 ('3069','1','116','single','a=[1]，b=a[:]，b.append(2) 后 a 的长度？','["1", "2", "0"]','A','3','5'),
 ('3070','1','116','single','a=[[1]]，b=a.copy()，a[0] is b[0] 的值？','["False", "None", "True"]','C','4','5'),
 ('3071','1','116','single','比较两个名字是否指向同一对象用什么？','["==", "is", "in"]','B','5','5'),
 ('3072','1','117','single','递归必须能到达什么条件？','["终止条件", "无限循环", "异常分支"]','A','1','5'),
 ('3073','1','117','single','计算非负整数阶乘时 0! 是多少？','["0", "-1", "1"]','C','2','5'),
 ('3074','1','117','single','递归层数超过限制通常抛出？','["IndexError", "RecursionError", "TypeError"]','B','2','5'),
 ('3075','1','117','single','递归计算 n! 时分解到哪个更小的问题？','["(n+1)!", "(n-1)!", "n!"]','B','3','5'),
 ('3076','1','117','single','每次 n 减一，到 0 停止，从 3 开始包含初次共调用几次？','["4", "3", "2"]','A','4','5'),
 ('3077','1','117','single','递归调用返回时的顺序通常是什么？','["先调用先返回", "同时返回", "后调用先返回"]','C','5','5'),
 ('3078','1','118','single','测试取列表首项的函数，哪种输入最能暴露越界？','["含两个数的列表", "空列表", "含四个数的列表"]','B','1','5'),
 ('3079','1','118','single','有效下标范围为 0 到 9，哪个刚好越过上界？','["10", "9", "8"]','A','2','5'),
 ('3080','1','118','single','assert False 会触发什么异常？','["IndexError", "无异常", "AssertionError"]','C','2','5'),
 ('3081','1','118','single','验证能否正确去重应重点加入哪种输入？','["全是不同值", "只有一个值", "重复元素"]','C','3','5'),
 ('3082','1','118','single','测试条件 x >= 18 的邻近边界用哪组？','["20、21、22", "17、18、19", "1、2、3"]','B','4','5'),
 ('3083','1','118','single','查找第一个匹配位置时，哪类数据可以验证重复项处理？','["[2,2,3]", "[1,2,3]", "[1,3,5]"]','A','5','5');
INSERT INTO t62_practice_question(course_code, question_id) SELECT '1',question_id FROM question WHERE course_code='1' AND question_id BETWEEN '3000' AND '3083';
