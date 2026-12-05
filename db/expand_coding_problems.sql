-- 扩充编程题库（可重复执行）
-- 1. 给已有 1-15 题补上与路线 matchedTag / 知识点 tag 对齐的标签
-- 2. 新增 16-45 共 30 道（Java/Python/C++/Go/JavaScript），覆盖更多知识点
-- 3. 为新题写入 problem_knowledge

USE smart_tutor;

-- ==========================================
-- 1. 已有题目标签对齐（路线「去练习」按 matchedTag LIKE 筛选）
-- ==========================================
UPDATE `problem` SET `tags` = 'java,java-basics,type,operator,python,basics,math' WHERE `id` = 1;
UPDATE `problem` SET `tags` = 'java,java-basics,string,python,string' WHERE `id` = 2;
UPDATE `problem` SET `tags` = 'java,java-basics,type,python,basics,algorithm' WHERE `id` = 3;
UPDATE `problem` SET `tags` = 'java,java-basics,type,python,list,cpp,type,algorithm' WHERE `id` = 4;
UPDATE `problem` SET `tags` = 'java,java-basics,type,python,list,cpp,vector,algorithm' WHERE `id` = 5;
UPDATE `problem` SET `tags` = 'java,java-basics,string,python,string,go,basics' WHERE `id` = 6;
UPDATE `problem` SET `tags` = 'java,oop' WHERE `id` = 7;
UPDATE `problem` SET `tags` = 'java,collection,map,list,python,dict,algorithm' WHERE `id` = 8;
UPDATE `problem` SET `tags` = 'cpp,vector,python,list,algorithm' WHERE `id` = 9;
UPDATE `problem` SET `tags` = 'java,spring,web' WHERE `id` = 10;
UPDATE `problem` SET `tags` = 'go,goroutine,channel,java,concurrency' WHERE `id` = 11;
UPDATE `problem` SET `tags` = 'javascript,js,object,es6,web' WHERE `id` = 12;
UPDATE `problem` SET `tags` = 'java,algorithm' WHERE `id` = 13;
UPDATE `problem` SET `tags` = 'cpp,pointer,type,algorithm' WHERE `id` = 14;
UPDATE `problem` SET `tags` = 'java,collection,list,python,list,cpp,vector,algorithm' WHERE `id` = 15;

-- ==========================================
-- 2. 新增 30 道编程题（固定 id，INSERT IGNORE 幂等）
-- ==========================================
INSERT IGNORE INTO `problem`
  (`id`, `title`, `description`, `input_case`, `output_case`, `difficulty`, `tags`)
VALUES
(16, '两数最大值',
 '输入两个整数 A 和 B，输出其中较大的一个。\n\n【输入格式】\n一行两个整数 A B。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n3 8\n\n【输出样例】\n8',
 '3 8', '8', 'easy', 'java,java-basics,operator,algorithm'),

(17, '奇偶判断',
 '输入一个整数 N，若为偶数输出 even，否则输出 odd。\n\n【输入格式】\n一个整数 N。\n\n【输出格式】\neven 或 odd。\n\n【输入样例】\n7\n\n【输出样例】\nodd',
 '7', 'odd', 'easy', 'java,java-basics,operator'),

(18, '字符串反转',
 '将输入的一行字符串反转后输出。\n\n【输入格式】\n一行字符串。\n\n【输出格式】\n反转后的字符串。\n\n【输入样例】\nhello\n\n【输出样例】\nolleh',
 'hello', 'olleh', 'easy', 'java,java-basics,string,algorithm'),

(19, '整数阶乘',
 '计算 N 的阶乘。保证 0 <= N <= 12。约定 0! = 1。\n\n【输入格式】\n一个整数 N。\n\n【输出格式】\nN 的阶乘。\n\n【输入样例】\n5\n\n【输出样例】\n120',
 '5', '120', 'medium', 'java,java-basics,type,algorithm'),

(20, '数组元素求和',
 '第一行一个整数 N，第二行 N 个整数，输出它们的和。\n\n【输入格式】\n第一行 N，第二行 N 个整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n3\n1 2 3\n\n【输出样例】\n6',
 '3\n1 2 3', '6', 'easy', 'java,collection,list,algorithm'),

(21, '单词出现次数',
 '输入一个单词和一个句子（一行，空格分隔）。输出该单词在句子中出现的次数（区分大小写）。\n\n【输入格式】\n第一行目标单词，第二行句子。\n\n【输出格式】\n一个整数。\n\n【输入样例】\na\na b a c a\n\n【输出样例】\n3',
 'a\na b a c a', '3', 'medium', 'java,collection,map,string,algorithm'),

(22, '去重后的个数',
 '第一行 N，第二行 N 个整数，输出不同整数的个数。\n\n【输入格式】\n第一行 N，第二行 N 个整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n5\n1 2 2 3 1\n\n【输出样例】\n3',
 '5\n1 2 2 3 1', '3', 'easy', 'java,collection,set,algorithm'),

(23, 'equals 还是 ==',
 '输入两个字符串。若内容相同输出 equal，否则输出 not equal。请使用内容比较而不是引用比较。\n\n【输入格式】\n两行字符串。\n\n【输出格式】\nequal 或 not equal。\n\n【输入样例】\nabc\nabc\n\n【输出样例】\nequal',
 'abc\nabc', 'equal', 'easy', 'java,java-basics,equals,string'),

(24, 'Python 列表求和',
 '第一行 N，第二行 N 个整数，输出它们的和。\n\n【输入格式】\n第一行 N，第二行 N 个整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n4\n10 20 30 40\n\n【输出样例】\n100',
 '4\n10 20 30 40', '100', 'easy', 'python,list,algorithm'),

(25, 'Python 字典取值',
 '输入一个键。预置字典 name=Ada, lang=Python, year=1991。若键存在输出对应值，否则输出 missing。\n\n【输入格式】\n一个字符串键。\n\n【输出格式】\n值或 missing。\n\n【输入样例】\nlang\n\n【输出样例】\nPython',
 'lang', 'Python', 'easy', 'python,dict'),

(26, 'Python 字符串切片',
 '输入一个字符串，输出它的前 3 个字符（不足 3 个则全部输出）。\n\n【输入格式】\n一行字符串。\n\n【输出格式】\n切片结果。\n\n【输入样例】\nPython\n\n【输出样例】\nPyt',
 'Python', 'Pyt', 'easy', 'python,string,slice'),

(27, 'Python 元组求和',
 '输入三个整数，把它们看作一个元组并输出三者之和。\n\n【输入格式】\n一行三个整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n1 2 3\n\n【输出样例】\n6',
 '1 2 3', '6', 'easy', 'python,tuple'),

(28, 'C++ 两数之差',
 '从标准输入读入两个整数 A 和 B，输出 A-B。\n\n【输入格式】\n一行两个整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n10 3\n\n【输出样例】\n7',
 '10 3', '7', 'easy', 'cpp,io,type'),

(29, 'C++ vector 求和',
 '第一行 N，第二行 N 个整数，使用 vector 存储并输出总和。\n\n【输入格式】\n第一行 N，第二行 N 个整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n3\n4 5 6\n\n【输出样例】\n15',
 '3\n4 5 6', '15', 'easy', 'cpp,vector,stl,algorithm'),

(30, 'C++ 指针取值输出',
 '输入一个整数 N，用指针保存它的地址并输出该整数本身（用于熟悉取址与解引用）。\n\n【输入格式】\n一个整数。\n\n【输出格式】\n该整数。\n\n【输入样例】\n42\n\n【输出样例】\n42',
 '42', '42', 'easy', 'cpp,pointer,type'),

(31, 'Go 切片求和',
 '第一行 N，第二行 N 个整数，输出它们的和。\n\n【输入格式】\n第一行 N，第二行 N 个整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n3\n2 2 2\n\n【输出样例】\n6',
 '3\n2 2 2', '6', 'easy', 'go,slice,algorithm'),

(32, 'Go 字符串长度',
 '输入一行字符串，输出其字符数（按字节长度即可）。\n\n【输入格式】\n一行字符串。\n\n【输出格式】\n一个整数。\n\n【输入样例】\nhello\n\n【输出样例】\n5',
 'hello', '5', 'easy', 'go,basics,string'),

(33, 'Go map 计数',
 '输入若干个单词（一行，空格分隔），输出不同单词的个数。\n\n【输入格式】\n一行单词。\n\n【输出格式】\n一个整数。\n\n【输入样例】\na b a c b\n\n【输出样例】\n3',
 'a b a c b', '3', 'medium', 'go,map,algorithm'),

(34, 'JS 数组求和',
 '第一行 N，第二行 N 个整数，输出它们的和。\n\n【输入格式】\n第一行 N，第二行 N 个整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n4\n1 1 1 1\n\n【输出样例】\n4',
 '4\n1 1 1 1', '4', 'easy', 'javascript,js,basics,algorithm'),

(35, 'JS 严格相等',
 '输入两个字符串。仅当完全相同输出 yes，否则输出 no。\n\n【输入格式】\n两行字符串。\n\n【输出格式】\nyes 或 no。\n\n【输入样例】\n1\n1\n\n【输出样例】\nyes',
 '1\n1', 'yes', 'easy', 'javascript,js,operator,type'),

(36, 'JS 对象属性',
 '输入一个属性名。预置对象 {name:Ada, lang:JS}。存在则输出属性值，否则输出 none。\n\n【输入格式】\n一个字符串。\n\n【输出格式】\n属性值或 none。\n\n【输入样例】\nname\n\n【输出样例】\nAda',
 'name', 'Ada', 'easy', 'javascript,js,object,es6'),

(37, '绝对值',
 '输入一个整数，输出其绝对值。\n\n【输入格式】\n一个整数。\n\n【输出格式】\n一个非负整数。\n\n【输入样例】\n-9\n\n【输出样例】\n9',
 '-9', '9', 'easy', 'java,java-basics,operator,math'),

(38, '1 到 N 求和',
 '输入正整数 N（N <= 10000），输出 1+2+...+N。\n\n【输入格式】\n一个整数 N。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n10\n\n【输出样例】\n55',
 '10', '55', 'easy', 'java,java-basics,type,algorithm'),

(39, '统计元音字母',
 '输入一行只含小写字母的字符串，统计 a/e/i/o/u 出现次数之和。\n\n【输入格式】\n一行字符串。\n\n【输出格式】\n一个整数。\n\n【输入样例】\nbanana\n\n【输出样例】\n3',
 'banana', '3', 'easy', 'java,java-basics,string,algorithm'),

(40, '列表最大值',
 '第一行 N，第二行 N 个整数，输出最大值。\n\n【输入格式】\n第一行 N，第二行 N 个整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n4\n-1 8 3 8\n\n【输出样例】\n8',
 '4\n-1 8 3 8', '8', 'easy', 'python,list,algorithm'),

(41, 'Python 集合去重个数',
 '输入一行整数（空格分隔），输出去重后的个数。\n\n【输入格式】\n一行整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n1 1 2 3 3\n\n【输出样例】\n3',
 '1 1 2 3 3', '3', 'easy', 'python,set,algorithm'),

(42, 'C++ const 与输出',
 '输入一个整数 N，将其视为不可变量并原样输出。\n\n【输入格式】\n一个整数。\n\n【输出格式】\n该整数。\n\n【输入样例】\n17\n\n【输出样例】\n17',
 '17', '17', 'easy', 'cpp,const,io'),

(43, 'Go 类型转换输出',
 '输入一个整数，输出它乘以 2 的结果。\n\n【输入格式】\n一个整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n21\n\n【输出样例】\n42',
 '21', '42', 'easy', 'go,type,basics'),

(44, 'JS 函数求和',
 '输入两个整数 A B，使用函数计算并输出 A+B。\n\n【输入格式】\n一行两个整数。\n\n【输出格式】\n一个整数。\n\n【输入样例】\n4 6\n\n【输出样例】\n10',
 '4 6', '10', 'easy', 'javascript,js,function,basics'),

(45, '判断闰年',
 '输入一个年份 Y，若是闰年输出 1，否则输出 0。闰年规则：能被 400 整除，或能被 4 整除但不能被 100 整除。\n\n【输入格式】\n一个整数年份。\n\n【输出格式】\n0 或 1。\n\n【输入样例】\n2000\n\n【输出样例】\n1',
 '2000', '1', 'medium', 'java,java-basics,operator,algorithm');

-- ==========================================
-- 3. 新题知识点挂载（id 从 34 起，避免覆盖 phase5 的 1-33）
-- ==========================================
INSERT IGNORE INTO `problem_knowledge` (`id`, `problem_id`, `knowledge_point_id`) VALUES
  (34, 16, 20102),
  (35, 17, 20102),
  (36, 18, 20103),
  (37, 19, 20101),
  (38, 20, 20201),
  (39, 21, 20203), (40, 21, 20103),
  (41, 22, 20202),
  (42, 23, 20104), (43, 23, 20103),
  (44, 24, 21201),
  (45, 25, 21203),
  (46, 26, 21103), (47, 26, 21205),
  (48, 27, 21202),
  (49, 28, 22108), (50, 28, 22104),
  (51, 29, 22302), (52, 29, 22301),
  (53, 30, 22202),
  (54, 31, 23201),
  (55, 32, 23101),
  (56, 33, 23202),
  (57, 34, 24101), (58, 34, 24103),
  (59, 35, 24104),
  (60, 36, 24301), (61, 36, 24404),
  (62, 37, 20102),
  (63, 38, 20101),
  (64, 39, 20103),
  (65, 40, 21201),
  (66, 41, 21204),
  (67, 42, 22105), (68, 42, 22108),
  (69, 43, 23102),
  (70, 44, 24201),
  (71, 45, 20102);

-- 给原先未挂点的 P7 / P13 补一刀（有则忽略）
INSERT IGNORE INTO `problem_knowledge` (`id`, `problem_id`, `knowledge_point_id`) VALUES
  (72, 7, 20101),
  (73, 13, 20101);

SELECT CONCAT('problem_total=', COUNT(*)) AS t FROM `problem` WHERE is_deleted = 0;
SELECT CONCAT('pk_total=', COUNT(*)) AS t FROM `problem_knowledge` WHERE is_deleted = 0;
