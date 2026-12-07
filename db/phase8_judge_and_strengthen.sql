-- 判题与强化训练验收修复。先执行阶段 7 和 expand_coding_problems.sql。
USE smart_tutor;

CREATE TABLE IF NOT EXISTS `problem_test_case` (
  `id`              BIGINT NOT NULL AUTO_INCREMENT,
  `problem_id`      BIGINT NOT NULL,
  `case_order`      INT NOT NULL COMMENT '隐藏用例的相对顺序',
  `input_case`      TEXT NOT NULL,
  `expected_output` TEXT NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_problem_case_order` (`problem_id`, `case_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='编程题隐藏测试点';

CREATE TABLE IF NOT EXISTS `strengthen_batch` (
  `id`             BIGINT NOT NULL AUTO_INCREMENT,
  `user_id`        BIGINT NOT NULL,
  `questions_json` MEDIUMTEXT NOT NULL COMMENT '组题时的题面和判分依据快照',
  `answers_json`   MEDIUMTEXT NULL COMMENT '第一次提交的答案，按组题顺序保存',
  `result_json`    MEDIUMTEXT NULL COMMENT '第一次提交的判分与掌握度变化',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_strengthen_user_time` (`user_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='强化训练题组及幂等结果';

SET @has_hidden := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'judge_record' AND COLUMN_NAME = 'is_hidden');
SET @add_hidden := IF(@has_hidden = 0,
    'ALTER TABLE `judge_record` ADD COLUMN `is_hidden` TINYINT(1) NOT NULL DEFAULT 0 AFTER `testcase_total`',
    'SELECT 1');
PREPARE judge_stmt FROM @add_hidden;
EXECUTE judge_stmt;
DEALLOCATE PREPARE judge_stmt;

-- 扩题脚本曾假定已有 4–15 号题。为新库补齐这些题，保留已有环境的题面和记录。
INSERT IGNORE INTO `problem` (`id`, `title`, `description`, `input_case`, `output_case`, `difficulty`, `tags`) VALUES
(4, '数组元素反转', '第一行输入长度 N，第二行输入 N 个整数。逆序输出这些整数，元素间用一个空格分隔。', '5\n12 45 2 99 18', '18 99 2 45 12', 'easy', 'java,java-basics,type,python,list,cpp,type,algorithm'),
(5, '寻找最大元素', '第一行输入正整数 N，第二行输入 N 个整数。输出其中的最大值。', '4\n15 -2 88 12', '88', 'easy', 'java,java-basics,type,python,list,cpp,vector,algorithm'),
(6, '字符串长度计数', '输入一行由英文字母和空格组成的字符串，输出字符个数。空格也计入长度。', 'Hello World', '11', 'easy', 'java,java-basics,string,python,string,go,basics'),
(7, '面向对象 - 学生类创建', '设计 Student 类，包含姓名和年龄。输入一行姓名与年龄，实例化 Student 并调用成员方法，输出形如 `Name: ZhangSan, Age: 20` 的学生信息。', 'ZhangSan 20', 'Name: ZhangSan, Age: 20', 'easy', 'java,oop'),
(8, '两数之和判定', '第一行输入数组长度 N，第二行输入 N 个整数，第三行输入目标值。判断是否存在两个下标不同、元素之和等于目标值的位置，输出 true 或 false。', '4\n2 7 11 15\n9', 'true', 'medium', 'java,collection,map,list,python,dict,algorithm'),
(9, '有序数组二分查找', '第一行输入数组长度 N，第二行输入 N 个互不相同的升序整数，第三行输入目标值。找到则输出从 0 开始的下标，否则输出 -1。', '6\n1 3 5 7 9 11\n5', '2', 'medium', 'cpp,vector,python,list,algorithm'),
(10, 'Spring Boot 路由分发模拟', '输入一行请求路径。`/user` 对应 `Dispatch to UserController`，`/order` 对应 `Dispatch to OrderController`，其余路径输出 `404 Not Found`。', '/user', 'Dispatch to UserController', 'medium', 'java,spring,web'),
(11, '并发计数器模拟', '输入一个正整数 N。让 N 个线程或协程各把共享计数器加一，等全部结束后输出 `Count: [最终计数]`。', '10', 'Count: 10', 'medium', 'go,goroutine,channel,java,concurrency'),
(12, '简单 JSON 解析提取', '给定 JSON 对象 `{"name":"Ada","role":"student"}`。输入一行键名，输出对应字符串。不存在时输出 `undefined`。', 'name', 'Ada', 'medium', 'javascript,js,object,es6,web'),
(13, '爬楼梯问题', '楼梯有 N 级，每次可爬 1 级或 2 级。输入一个整数 N（1 ≤ N ≤ 35），输出到达楼顶的不同方法数。', '5', '8', 'medium', 'java,algorithm'),
(14, 'C++ 字符指针求和', '输入整数 N（1 ≤ N ≤ 100）。分配 N 字节连续空间，存入 1 到 N，再通过字符指针读取并输出整数和。', '5', '15', 'medium', 'cpp,pointer,type,algorithm'),
(15, '经典冒泡排序', '第一行输入长度 N，第二行输入 N 个整数。用冒泡排序按升序排列，然后输出排序结果，元素间用一个空格分隔。', '5\n5 3 1 4 2', '1 2 3 4 5', 'easy', 'java,collection,list,python,list,cpp,vector,algorithm');

-- 只为仓库自带且标题相符的题目补用例。每题保留原有公开样例。
INSERT IGNORE INTO `problem_test_case` (`problem_id`, `case_order`, `input_case`, `expected_output`)
SELECT p.id, number.case_order,
       IF(number.case_order = 1, seed.input_one, seed.input_two),
       IF(number.case_order = 1, seed.output_one, seed.output_two)
FROM (
  SELECT 1 AS problem_id, 'A + B 经典计算' AS title, '-8 3' AS input_one, '-5' AS output_one, '0 0' AS input_two, '0' AS output_two
  UNION ALL SELECT 2, '回文字符串检测', 'a', 'true', 'ab', 'false'
  UNION ALL SELECT 3, '斐波那契数列第 N 项', '0', '0', '30', '832040'
  UNION ALL SELECT 4, '数组元素反转', '1\n-7', '-7', '4\n0 -3 -3 8', '8 -3 -3 0'
  UNION ALL SELECT 5, '寻找最大元素', '1\n-7', '-7', '4\n-8 -3 -5 -3', '-3'
  UNION ALL SELECT 6, '字符串长度计数', 'x', '1', 'go to school', '12'
  UNION ALL SELECT 7, '面向对象 - 学生类创建', 'Ada 18', 'Name: Ada, Age: 18', 'Lin 99', 'Name: Lin, Age: 99'
  UNION ALL SELECT 8, '两数之和判定', '3\n-3 0 4\n1', 'true', '4\n1 3 5 7\n2', 'false'
  UNION ALL SELECT 9, '有序数组二分查找', '1\n-4\n-4', '0', '5\n-8 -3 0 4 9\n1', '-1'
  UNION ALL SELECT 10, 'Spring Boot 路由分发模拟', '/order', 'Dispatch to OrderController', '/missing', '404 Not Found'
  UNION ALL SELECT 11, '并发计数器模拟', '1', 'Count: 1', '64', 'Count: 64'
  UNION ALL SELECT 12, '简单 JSON 解析提取', 'role', 'student', 'missing_key', 'undefined'
  UNION ALL SELECT 13, '爬楼梯问题', '1', '1', '35', '14930352'
  UNION ALL SELECT 14, 'C++ 字符指针求和', '1', '1', '32', '528'
  UNION ALL SELECT 15, '经典冒泡排序', '1\n-7', '-7', '6\n4 -2 0 4 -2 3', '-2 -2 0 3 4 4'
  UNION ALL SELECT 16, '两数最大值', '-5 -5', '-5', '-9 -2', '-2'
  UNION ALL SELECT 17, '奇偶判断', '0', 'even', '-3', 'odd'
  UNION ALL SELECT 18, '字符串反转', 'a', 'a', 'ab cd', 'dc ba'
  UNION ALL SELECT 19, '整数阶乘', '0', '1', '12', '479001600'
  UNION ALL SELECT 20, '数组元素求和', '1\n-7', '-7', '4\n-2 7 0 -5', '0'
  UNION ALL SELECT 21, '单词出现次数', 'a\nA aa a b', '1', 'word\nword word word', '3'
  UNION ALL SELECT 22, '去重后的个数', '5\n-1 -1 0 1 0', '3', '1\n5', '1'
  UNION ALL SELECT 23, 'equals 还是 ==', 'abc\nABC', 'not equal', 'x x\nx x', 'equal'
  UNION ALL SELECT 24, 'Python 列表求和', '1\n-9', '-9', '4\n-4 5 -1 0', '0'
  UNION ALL SELECT 25, 'Python 字典取值', 'name', 'Ada', 'missing_key', 'missing'
  UNION ALL SELECT 26, 'Python 字符串切片', 'Hi', 'Hi', 'abcdef', 'abc'
  UNION ALL SELECT 27, 'Python 元组求和', '-3 0 3', '0', '-3 -2 -1', '-6'
  UNION ALL SELECT 28, 'C++ 两数之差', '3 10', '-7', '-8 -8', '0'
  UNION ALL SELECT 29, 'C++ vector 求和', '1\n-8', '-8', '5\n-4 -1 0 4 1', '0'
  UNION ALL SELECT 30, 'C++ 指针取值输出', '0', '0', '-15', '-15'
  UNION ALL SELECT 31, 'Go 切片求和', '1\n-16', '-16', '4\n-6 3 6 -3', '0'
  UNION ALL SELECT 32, 'Go 字符串长度', 'a b', '3', 'ab', '2'
  UNION ALL SELECT 33, 'Go map 计数', 'one one one', '1', 'alpha beta gamma', '3'
  UNION ALL SELECT 34, 'JS 数组求和', '1\n-12', '-12', '4\n-6 2 6 -2', '0'
  UNION ALL SELECT 35, 'JS 严格相等', '1\n01', 'no', 'same\nsame', 'yes'
  UNION ALL SELECT 36, 'JS 对象属性', 'lang', 'JS', 'unknown_property', 'none'
  UNION ALL SELECT 37, '绝对值', '0', '0', '23', '23'
  UNION ALL SELECT 38, '1 到 N 求和', '1', '1', '10000', '50005000'
  UNION ALL SELECT 39, '统计元音字母', 'bcdf', '0', 'aeiouaeiou', '10'
  UNION ALL SELECT 40, '列表最大值', '1\n-6', '-6', '5\n-7 -2 -9 -2 -4', '-2'
  UNION ALL SELECT 41, 'Python 集合去重个数', '-2 -2 0 0 -2', '2', '6', '1'
  UNION ALL SELECT 42, 'C++ const 与输出', '0', '0', '-14', '-14'
  UNION ALL SELECT 43, 'Go 类型转换输出', '0', '0', '-7', '-14'
  UNION ALL SELECT 44, 'JS 函数求和', '0 0', '0', '-7 2', '-5'
  UNION ALL SELECT 45, '判断闰年', '1900', '0', '2024', '1'
) seed
JOIN `problem` p ON p.id = seed.problem_id AND p.title = seed.title AND p.is_deleted = 0
CROSS JOIN (SELECT 1 AS case_order UNION ALL SELECT 2) number;
