-- ==========================================
-- 第三阶段：知识点体系与掌握度模型（7 张表 + 种子数据 + 回填）
-- 说明：
--   1. 幂等设计：CREATE TABLE IF NOT EXISTS + 固定主键 INSERT IGNORE，可重复执行
--   2. 编码注意：文件为 UTF-8 无 BOM；Windows 下必须用 Git Bash 执行：
--      /d/mysql-8.0.24-winx64/bin/mysql.exe --default-character-set=utf8mb4 -uroot -p123456 smart_tutor < db/phase3_tables.sql
--      禁用 cmd/PowerShell 原生重定向（GBK 会损坏中文）
--   3. 字符串内单引号用 '' 双写（SQL 标准转义，mysql 客户端兼容）
--   4. 知识点树对齐测评题库：108 个 knowledge_tag 一一对应 knowledge_point.tag
--      （tag 前缀规则：Java 用主题名；cpp/js/python/go 用语言名，如 cpp:comment 属 cpp-basics）
-- ==========================================

SET NAMES utf8mb4;
USE smart_tutor;

-- ==========================================
-- 1. 知识分类（树形：虚拟根 → 5 语言 → 24 主题）
-- ==========================================
CREATE TABLE IF NOT EXISTS `knowledge_category` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`        VARCHAR(50)  NOT NULL COMMENT '分类名',
  `parent_id`   BIGINT       NOT NULL DEFAULT 0 COMMENT '父分类id，0为根',
  `sort`        INT          NOT NULL DEFAULT 0 COMMENT '排序权重',
  `icon`        VARCHAR(50)  DEFAULT NULL COMMENT '图标名（emoji）',
  `description` VARCHAR(255) DEFAULT NULL COMMENT '描述',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_parent_id` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识分类（树形）';

-- ==========================================
-- 2. 知识点（全系统掌握度计算最小单位，字段一次设计到位）
-- ==========================================
CREATE TABLE IF NOT EXISTS `knowledge_point` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `category_id` BIGINT       NOT NULL COMMENT '所属分类 -> knowledge_category.id',
  `tag`         VARCHAR(100) NOT NULL DEFAULT '' COMMENT '知识点tag（题库knowledge_tag原文，阶段4/5映射键）',
  `name`        VARCHAR(100) NOT NULL COMMENT '知识点名',
  `description` TEXT         DEFAULT NULL COMMENT '详细说明',
  `difficulty`  VARCHAR(20)  NOT NULL DEFAULT 'medium' COMMENT '难度 easy/medium/hard',
  `sort`        INT          NOT NULL DEFAULT 0 COMMENT '主题内学习顺序',
  `status`      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态 0草稿 1启用',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tag` (`tag`),
  KEY `idx_category_id` (`category_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识点';

-- ==========================================
-- 3. 知识点依赖关系
-- ==========================================
CREATE TABLE IF NOT EXISTS `knowledge_relation` (
  `id`               BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  `parent_point_id`  BIGINT      NOT NULL COMMENT '前置/父知识点 -> knowledge_point.id',
  `child_point_id`   BIGINT      NOT NULL COMMENT '后继/子知识点 -> knowledge_point.id',
  `relation_type`    VARCHAR(20) NOT NULL COMMENT '关系类型 prerequisite前置/contain包含/related相关',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_relation` (`parent_point_id`, `child_point_id`, `relation_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识点依赖关系';

-- ==========================================
-- 4. 课程
-- ==========================================
CREATE TABLE IF NOT EXISTS `course` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `title`              VARCHAR(100) NOT NULL COMMENT '课程名',
  `knowledge_point_id` BIGINT       DEFAULT NULL COMMENT '关联知识点（可空，面向综合课程）',
  `cover`              VARCHAR(255) DEFAULT NULL COMMENT '封面URL',
  `description`        TEXT         DEFAULT NULL COMMENT '简介',
  `difficulty`         VARCHAR(20)  NOT NULL DEFAULT 'easy' COMMENT '难度 easy/medium/hard',
  `status`             TINYINT      NOT NULL DEFAULT 1 COMMENT '状态 0未发布 1已发布',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_point_id` (`knowledge_point_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='课程';

-- ==========================================
-- 5. 课程章节（Markdown 讲义）
-- ==========================================
CREATE TABLE IF NOT EXISTS `course_chapter` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `course_id`   BIGINT       NOT NULL COMMENT '所属课程 -> course.id',
  `title`       VARCHAR(100) NOT NULL COMMENT '章节名',
  `content`     MEDIUMTEXT   DEFAULT NULL COMMENT '章节内容（Markdown）',
  `sequence`    INT          NOT NULL DEFAULT 0 COMMENT '章节顺序',
  `resource_id` BIGINT       DEFAULT NULL COMMENT '关联学习资源（可空）-> learning_resource.id',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_course_id` (`course_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='课程章节';

-- ==========================================
-- 6. 学习资源（视频/文章/PDF/外链）
-- ==========================================
CREATE TABLE IF NOT EXISTS `learning_resource` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `type`               VARCHAR(20)  NOT NULL COMMENT '类型 video/article/pdf/link',
  `title`              VARCHAR(100) NOT NULL COMMENT '资源标题',
  `url`                VARCHAR(255) NOT NULL COMMENT '资源地址',
  `knowledge_point_id` BIGINT       NOT NULL COMMENT '关联知识点（非空）-> knowledge_point.id',
  `description`        VARCHAR(255) DEFAULT NULL COMMENT '摘要',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  KEY `idx_point_id` (`knowledge_point_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学习资源';

-- ==========================================
-- 7. 用户知识点掌握度（系统核心表）
-- ==========================================
CREATE TABLE IF NOT EXISTS `user_knowledge_mastery` (
  `id`                 BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id`            BIGINT   NOT NULL COMMENT '用户 -> user.id',
  `knowledge_point_id` BIGINT   NOT NULL COMMENT '知识点 -> knowledge_point.id',
  `mastery_level`      TINYINT  NOT NULL DEFAULT 0 COMMENT '掌握度 0-100（最近一次测评折算；阶段5起行为增量重算）',
  `correct_count`      INT      NOT NULL DEFAULT 0 COMMENT '累计答对次数',
  `wrong_count`        INT      NOT NULL DEFAULT 0 COMMENT '累计答错次数',
  `last_learn_time`    DATETIME DEFAULT NULL COMMENT '最近学习时间',
  `last_practice_time` DATETIME DEFAULT NULL COMMENT '最近练习时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`  TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 0正常 1删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_point` (`user_id`, `knowledge_point_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户知识点掌握度';

-- ==========================================
-- 种子：知识分类（30 行）
-- 虚拟根 1 → 5 语言 101-105 → 24 主题
-- ==========================================
INSERT IGNORE INTO `knowledge_category` (`id`, `name`, `parent_id`, `sort`, `icon`, `description`) VALUES
(1,   '全部知识点',   0,   0, NULL, '虚拟根节点（API 不返回）'),
(101, 'Java',         1,   1, '☕', '面向对象后端开发主力语言'),
(102, 'Python',       1,   2, '🐍', '简洁易学的解释型语言'),
(103, 'C++',          1,   3, '⚙️', '高性能系统级语言'),
(104, 'Go',           1,   4, '🐹', '并发友好的现代语言'),
(105, 'JavaScript',   1,   5, '🟨', 'Web 前端的核心语言'),
(201, 'Java基础',     101, 1, NULL, 'Java 语法与语言基础'),
(202, '集合',         101, 2, NULL, '集合框架与容器原理'),
(203, '异常',         101, 3, NULL, '异常体系与处理规范'),
(204, 'IO',           101, 4, NULL, '输入输出与文件操作'),
(205, '并发',         101, 5, NULL, '多线程与并发编程'),
(206, 'JVM',          101, 6, NULL, '虚拟机内存与垃圾回收'),
(207, 'MySQL',        101, 7, NULL, '数据库原理与 SQL 优化'),
(208, 'Spring',       101, 8, NULL, 'Spring 框架核心机制'),
(211, '基础语法',     102, 1, NULL, 'Python 语法与类型基础'),
(212, '内置类型与容器', 102, 2, NULL, '字符串与内置容器'),
(213, '函数与模块',   102, 3, NULL, '函数、模块与装饰器'),
(214, '面向对象与异常', 102, 4, NULL, '类、继承与异常处理'),
(221, '基础语法',     103, 1, NULL, 'C++ 语法与编译基础'),
(222, '指针与内存',   103, 2, NULL, '内存模型与指针'),
(223, 'STL',          103, 3, NULL, '标准模板库'),
(224, '类与继承',     103, 4, NULL, '面向对象与多态'),
(231, '基础语法',     104, 1, NULL, 'Go 语法与类型基础'),
(232, '切片与Map',    104, 2, NULL, '切片与 Map 容器'),
(233, '接口与错误处理', 104, 3, NULL, '接口与错误处理机制'),
(234, 'Goroutine并发', 104, 4, NULL, '协程与通道并发模型'),
(241, '基础语法',     105, 1, NULL, 'JavaScript 语法基础'),
(242, '函数与作用域', 105, 2, NULL, '函数、闭包与作用域'),
(243, '原型与对象',   105, 3, NULL, '原型链与 class 语法'),
(244, '异步与ES6',    105, 4, NULL, '异步编程与 ES6 特性');

-- ==========================================
-- 种子：知识点（108 行）
-- id 规则 = 主题分类 id × 100 + 主题内序号（学习顺序）
-- tag = assessment_question.knowledge_tag 原文（一一对应，用于回填 JOIN）
-- difficulty = 该 tag 名下题目难度众数
-- ==========================================
INSERT IGNORE INTO `knowledge_point` (`id`, `category_id`, `tag`, `name`, `description`, `difficulty`, `sort`, `status`) VALUES
-- Java基础（201，7 个）
(20101, 201, 'java-basics:type',     '基本类型与变量',   'Java 八种基本类型、自动装箱拆箱与变量作用域。', 'easy',   1, 1),
(20102, 201, 'java-basics:operator', '运算符与表达式',   '算术/关系/逻辑/位运算符的优先级与运算规则。',   'medium', 2, 1),
(20103, 201, 'java-basics:string',   '字符串与常量池',   'String 不可变性、StringBuilder 与字符串常量池。', 'medium', 3, 1),
(20104, 201, 'java-basics:equals',   'equals 与 ==',     '== 与 equals 的区别及重写 equals/hashCode 约定。', 'medium', 4, 1),
(20105, 201, 'java-basics:lambda',   'Lambda 表达式',    '函数式接口、Lambda 语法与常用内置函数式接口。', 'hard',   5, 1),
(20106, 201, 'java-basics:jvm',      'JVM 运行机制',     '类加载、字节码执行与运行时数据区概览。',       'medium', 6, 1),
(20107, 201, 'java-basics:cache',    '包装类缓存',       '包装类缓存范围与 == 比较的边界情况。',         'hard',   7, 1),
-- 集合（202，6 个）
(20201, 202, 'collection:list',      'List 接口',        'ArrayList/LinkedList 结构差异与适用场景。',    'medium', 1, 1),
(20202, 202, 'collection:set',       'Set 接口',         'HashSet/LinkedHashSet/TreeSet 的去重与排序原理。', 'easy', 2, 1),
(20203, 202, 'collection:map',       'Map 接口',         'Map 常见实现与遍历方式。',                     'medium', 3, 1),
(20204, 202, 'collection:hashmap',   'HashMap 原理',     '哈希冲突、扩容与 JDK8 红黑树优化。',          'hard',   4, 1),
(20205, 202, 'collection:iterator',  '迭代器与 fail-fast', 'Iterator 遍历规则与 fail-fast 机制。',       'medium', 5, 1),
(20206, 202, 'collection:concurrent','并发集合',         'ConcurrentHashMap 与 CopyOnWriteArrayList 的并发设计。', 'hard', 6, 1),
-- 异常（203，4 个）
(20301, 203, 'exception:type',       '异常体系',         'Error/Exception 继承体系与检查性异常。',       'medium', 1, 1),
(20302, 203, 'exception:throws',     'throws 与 try-catch', '异常抛出声明与捕获处理规范。',               'medium', 2, 1),
(20303, 203, 'exception:custom',     '自定义异常',       '自定义异常类的设计与抛出时机。',               'hard',   3, 1),
(20304, 203, 'exception:finally',    'finally 语义',     'finally 执行时机与 return 交互的边界。',       'medium', 4, 1),
-- IO（204，5 个）
(20401, 204, 'io:stream',            '字节流与字符流',   'InputStream/OutputStream 与 Reader/Writer 体系。', 'easy', 1, 1),
(20402, 204, 'io:buffer',            '缓冲流',           'BufferedInputStream 等缓冲流的性能原理。',     'medium', 2, 1),
(20403, 204, 'io:nio',               'NIO 与 Channel',   'NIO 的 Buffer/Channel/Selector 模型。',        'medium', 3, 1),
(20404, 204, 'io:serialize',         '对象序列化',       'Serializable 机制与 serialVersionUID 的作用。', 'hard', 4, 1),
(20405, 204, 'io:tryresources',      'try-with-resources', '自动关闭资源的语法与实现原理。',             'hard',   5, 1),
-- 并发（205，7 个）
(20501, 205, 'concurrency:thread',   '线程与生命周期',   '线程创建方式与六种状态的转换。',               'easy',   1, 1),
(20502, 205, 'concurrency:sync',     'synchronized 同步','对象锁/类锁与同步块的锁升级。',               'easy',   2, 1),
(20503, 205, 'concurrency:volatile', 'volatile 关键字',  '可见性、有序性与禁止指令重排。',               'medium', 3, 1),
(20504, 205, 'concurrency:cas',      'CAS 与原子类',     'CAS 原理与 AtomicInteger 等原子类。',          'hard',   4, 1),
(20505, 205, 'concurrency:lock',     'Lock 与 AQS',      'ReentrantLock 与 AQS 同步框架。',              'medium', 5, 1),
(20506, 205, 'concurrency:pool',     '线程池',           'ThreadPoolExecutor 核心参数与拒绝策略。',      'medium', 6, 1),
(20507, 205, 'concurrency:deadlock', '死锁与排查',       '死锁产生条件与排查工具。',                     'hard',   7, 1),
-- JVM（206，3 个）
(20601, 206, 'jvm:memory',           '内存区域划分',     '堆/栈/方法区/程序计数器等运行时数据区。',      'easy',   1, 1),
(20602, 206, 'jvm:gc',               '垃圾回收',         'GC 算法、分代回收与常用收集器。',              'medium', 2, 1),
(20603, 206, 'jvm:param',            'JVM 参数调优',     '常用 JVM 参数与调优思路。',                    'hard',   3, 1),
-- MySQL（207，7 个）
(20701, 207, 'mysql:query',          'SQL 查询基础',     'SELECT 语句、条件过滤与排序分页。',            'easy',   1, 1),
(20702, 207, 'mysql:index',          '索引与 B+ 树',     '索引数据结构与最左前缀原则。',                 'medium', 2, 1),
(20703, 207, 'mysql:constraint',     '约束与完整性',     '主键/唯一/外键/检查约束的作用。',              'easy',   3, 1),
(20704, 207, 'mysql:engine',         '存储引擎',         'InnoDB 与 MyISAM 的差异与选型。',              'medium', 4, 1),
(20705, 207, 'mysql:transaction',    '事务与隔离级别',   '事务四大特性与四种隔离级别。',                 'medium', 5, 1),
(20706, 207, 'mysql:acid',           'ACID 与 MVCC',     '事务实现机制与 MVCC 版本链。',                 'hard',   6, 1),
(20707, 207, 'mysql:optimize',       'SQL 优化',         '执行计划分析与慢查询优化。',                   'hard',   7, 1),
-- Spring（208，5 个）
(20801, 208, 'spring:ioc',           'IoC 控制反转',     '容器管理对象创建与依赖注入思想。',             'easy',   1, 1),
(20802, 208, 'spring:bean',          'Bean 生命周期',    'Bean 的实例化、初始化与销毁流程。',            'medium', 2, 1),
(20803, 208, 'spring:config',        '配置与装配',       'XML/注解/JavaConfig 三种装配方式。',           'medium', 3, 1),
(20804, 208, 'spring:aop',           'AOP 面向切面',     '切面/通知/切点与动态代理实现。',               'medium', 4, 1),
(20805, 208, 'spring:transaction',   '事务管理',         '声明式事务与事务传播行为。',                   'hard',   5, 1),
-- Python 基础语法（211，4 个）
(21101, 211, 'python:basics',        '变量与动态类型',   'Python 动态类型、变量赋值与内存模型。',        'easy',   1, 1),
(21102, 211, 'python:operator',      '运算符',           '算术/比较/逻辑/成员运算符与优先级。',          'hard',   2, 1),
(21103, 211, 'python:string',        '字符串操作',       'str 的编码、切片与常用方法。',                 'medium', 3, 1),
(21104, 211, 'python:type',          '类型系统',         '可变/不可变类型与 isinstance 类型判断。',      'medium', 4, 1),
-- Python 内置类型与容器（212，6 个）
(21201, 212, 'python:list',          '列表',             'list 的增删改查与底层实现。',                  'easy',   1, 1),
(21202, 212, 'python:tuple',         '元组',             'tuple 不可变特性与打包解包。',                 'medium', 2, 1),
(21203, 212, 'python:dict',          '字典',             'dict 的键值约束与底层哈希实现。',              'easy',   3, 1),
(21204, 212, 'python:set',           '集合',             'set 去重、集合运算与 frozenset。',             'medium', 4, 1),
(21205, 212, 'python:slice',         '切片与索引',       '正负索引与切片步长规则。',                     'medium', 5, 1),
(21206, 212, 'python:comprehension', '推导式',           '列表/字典/集合推导式与生成器表达式。',        'hard',   6, 1),
-- Python 函数与模块（213，4 个）
(21301, 213, 'python:function',      '函数定义与参数',   '位置/关键字/默认/可变参数规则。',              'medium', 1, 1),
(21302, 213, 'python:module',        '模块与包',         'import 机制、包结构与 __name__。',             'easy',   2, 1),
(21303, 213, 'python:lambda',        'Lambda 函数',      '匿名函数语法与高阶函数配合。',                 'medium', 3, 1),
(21304, 213, 'python:decorator',     '装饰器',           '闭包原理与 @ 语法糖实现。',                    'hard',   4, 1),
-- Python 面向对象与异常（214，3 个）
(21401, 214, 'python:oop',           '类与实例',         'class 定义、self 与实例属性。',                'easy',   1, 1),
(21402, 214, 'python:inherit',       '继承与多态',       '单继承/多继承 MRO 与方法重写。',               'hard',   2, 1),
(21403, 214, 'python:exception',     '异常处理',         'try/except/else/finally 与自定义异常。',       'medium', 3, 1),
-- C++ 基础语法（221，8 个）
(22101, 221, 'cpp:comment',          '注释规范',         '单行/多行注释与文档注释约定。',                'easy',   1, 1),
(22102, 221, 'cpp:include',          '头文件与预编译',   '#include 与宏预处理机制。',                    'hard',   2, 1),
(22103, 221, 'cpp:compile',          '编译链接过程',     '预处理/编译/汇编/链接四阶段。',                'medium', 3, 1),
(22104, 221, 'cpp:type',             '数据类型',         '基本类型、指针与复合类型概览。',               'medium', 4, 1),
(22105, 221, 'cpp:const',            'const 限定符',     'const 变量、指针与成员函数。',                 'hard',   5, 1),
(22106, 221, 'cpp:reference',        '引用',             '左值引用与传引用的使用场景。',                 'medium', 6, 1),
(22107, 221, 'cpp:operator',         '运算符重载',       '类运算符重载与友元函数。',                     'medium', 7, 1),
(22108, 221, 'cpp:io',               '输入输出流',       'iostream 的 cin/cout 与格式化输出。',          'easy',   8, 1),
-- C++ 指针与内存（222，3 个）
(22201, 222, 'cpp:memory',           '内存模型',         '栈/堆/全局区的对象存储模型。',                 'medium', 1, 1),
(22202, 222, 'cpp:pointer',          '指针',             '指针运算、空指针与野指针防范。',               'easy',   2, 1),
(22203, 222, 'cpp:smartptr',         '智能指针',         'unique_ptr/shared_ptr 与 RAII。',              'hard',   3, 1),
-- C++ STL（223，5 个）
(22301, 223, 'cpp:stl',              'STL 概览',         '容器/迭代器/算法的组成体系。',                 'easy',   1, 1),
(22302, 223, 'cpp:vector',           'vector 容器',      '动态数组结构与扩容机制。',                     'medium', 2, 1),
(22303, 223, 'cpp:map',              'map 容器',         '红黑树实现与键值存储。',                       'medium', 3, 1),
(22304, 223, 'cpp:set',              'set 容器',         '有序去重集合与使用场景。',                     'medium', 4, 1),
(22305, 223, 'cpp:iterator',         '迭代器',           '迭代器分类与失效问题。',                       'hard',   5, 1),
-- C++ 类与继承（224，3 个）
(22401, 224, 'cpp:oop',              '类与对象',         '构造函数、析构函数与成员访问控制。',           'easy',   1, 1),
(22402, 224, 'cpp:inherit',          '继承与虚函数',     '继承体系与 virtual 函数表。',                  'medium', 2, 1),
(22403, 224, 'cpp:polymorphism',     '多态',             '静态/动态多态与纯虚函数。',                    'medium', 3, 1),
-- Go 基础语法（231，3 个）
(23101, 231, 'go:basics',            '语言基础与流程',   '变量声明、流程控制与命名规范。',               'medium', 1, 1),
(23102, 231, 'go:type',              '类型系统',         '值类型/引用类型与接口组合。',                  'hard',   2, 1),
(23103, 231, 'go:defer',             'defer 机制',       'defer 执行顺序与典型应用。',                   'hard',   3, 1),
-- Go 切片与Map（232，2 个）
(23201, 232, 'go:slice',             '切片',             'slice 底层数组、扩容与共享内存。',             'medium', 1, 1),
(23202, 232, 'go:map',               'Map',              'map 的哈希实现与并发安全。',                   'medium', 2, 1),
-- Go 接口与错误处理（233，3 个）
(23301, 233, 'go:interface',         '接口',             '隐式接口实现与空接口。',                       'easy',   1, 1),
(23302, 233, 'go:error',             '错误处理',         'error 接口与 panic/recover。',                 'medium', 2, 1),
(23303, 233, 'go:assert',            '类型断言',         '类型断言与类型 switch。',                      'hard',   3, 1),
-- Go Goroutine并发（234，4 个）
(23401, 234, 'go:goroutine',         'Goroutine',        '协程调度模型与 go 关键字。',                   'medium', 1, 1),
(23402, 234, 'go:channel',           'Channel',          '通道通信、缓冲与关闭规则。',                   'medium', 2, 1),
(23403, 234, 'go:select',            'select 多路复用',  'select 分支选择与超时控制。',                  'hard',   3, 1),
(23404, 234, 'go:mutex',             '互斥锁与同步',     'sync.Mutex 与 WaitGroup。',                    'medium', 4, 1),
-- JavaScript 基础语法（241，6 个）
(24101, 241, 'js:basics',            '语言基础',         '语法基础与脚本运行环境。',                     'medium', 1, 1),
(24102, 241, 'js:comment',           '注释规范',         '单行/多行注释约定。',                          'easy',   2, 1),
(24103, 241, 'js:type',              '数据类型',         '基本类型、null/undefined 与类型转换。',        'medium', 3, 1),
(24104, 241, 'js:operator',          '运算符',           '==/=== 差异与常用运算符。',                    'medium', 4, 1),
(24105, 241, 'js:hoisting',          '变量提升',         'var/let/const 声明与提升行为。',               'hard',   5, 1),
(24106, 241, 'js:runtime',           '运行时与作用域',   '执行上下文与作用域链。',                       'medium', 6, 1),
-- JavaScript 函数与作用域（242，3 个）
(24201, 242, 'js:function',          '函数与 this',      '函数声明方式与 this 绑定规则。',               'easy',   1, 1),
(24202, 242, 'js:closure',           '闭包',             '闭包原理与常见陷阱。',                         'medium', 2, 1),
(24203, 242, 'js:scope',             '作用域',           '词法作用域、块级作用域与 TDZ。',               'hard',   3, 1),
-- JavaScript 原型与对象（243，3 个）
(24301, 243, 'js:object',            '对象',             '对象创建、属性描述符与遍历。',                 'easy',   1, 1),
(24302, 243, 'js:prototype',         '原型链',           'prototype 与 __proto__ 机制。',                'medium', 2, 1),
(24303, 243, 'js:class',             'class 语法',       'class 继承与 super 实现。',                    'hard',   3, 1),
-- JavaScript 异步与ES6（244，4 个）
(24401, 244, 'js:promise',           'Promise',          'Promise 状态机与链式调用。',                   'medium', 1, 1),
(24402, 244, 'js:async',             'async/await',      '异步函数的语义与错误处理。',                   'medium', 2, 1),
(24403, 244, 'js:eventloop',         '事件循环',         '宏任务/微任务与执行顺序。',                    'hard',   3, 1),
(24404, 244, 'js:es6',               'ES6 新特性',       '解构/箭头函数/模板字符串等。',                 'hard',   4, 1);

-- ==========================================
-- 种子：知识点依赖关系（96 行）
-- 主题内 prerequisite 链 84 条 + 跨主题 4 条 + related 8 条
-- ==========================================
INSERT IGNORE INTO `knowledge_relation` (`parent_point_id`, `child_point_id`, `relation_type`) VALUES
-- Java基础
(20101, 20102, 'prerequisite'), (20102, 20103, 'prerequisite'), (20103, 20104, 'prerequisite'),
(20104, 20105, 'prerequisite'), (20105, 20106, 'prerequisite'), (20106, 20107, 'prerequisite'),
-- 集合
(20201, 20202, 'prerequisite'), (20202, 20203, 'prerequisite'), (20203, 20204, 'prerequisite'),
(20204, 20205, 'prerequisite'), (20205, 20206, 'prerequisite'),
-- 异常
(20301, 20302, 'prerequisite'), (20302, 20303, 'prerequisite'), (20303, 20304, 'prerequisite'),
-- IO
(20401, 20402, 'prerequisite'), (20402, 20403, 'prerequisite'), (20403, 20404, 'prerequisite'),
(20404, 20405, 'prerequisite'),
-- 并发
(20501, 20502, 'prerequisite'), (20502, 20503, 'prerequisite'), (20503, 20504, 'prerequisite'),
(20504, 20505, 'prerequisite'), (20505, 20506, 'prerequisite'), (20506, 20507, 'prerequisite'),
-- JVM
(20601, 20602, 'prerequisite'), (20602, 20603, 'prerequisite'),
-- MySQL
(20701, 20702, 'prerequisite'), (20702, 20703, 'prerequisite'), (20703, 20704, 'prerequisite'),
(20704, 20705, 'prerequisite'), (20705, 20706, 'prerequisite'), (20706, 20707, 'prerequisite'),
-- Spring
(20801, 20802, 'prerequisite'), (20802, 20803, 'prerequisite'), (20803, 20804, 'prerequisite'),
(20804, 20805, 'prerequisite'),
-- Python 基础语法
(21101, 21102, 'prerequisite'), (21102, 21103, 'prerequisite'), (21103, 21104, 'prerequisite'),
-- Python 内置类型与容器
(21201, 21202, 'prerequisite'), (21202, 21203, 'prerequisite'), (21203, 21204, 'prerequisite'),
(21204, 21205, 'prerequisite'), (21205, 21206, 'prerequisite'),
-- Python 函数与模块
(21301, 21302, 'prerequisite'), (21302, 21303, 'prerequisite'), (21303, 21304, 'prerequisite'),
-- Python 面向对象与异常
(21401, 21402, 'prerequisite'), (21402, 21403, 'prerequisite'),
-- C++ 基础语法
(22101, 22102, 'prerequisite'), (22102, 22103, 'prerequisite'), (22103, 22104, 'prerequisite'),
(22104, 22105, 'prerequisite'), (22105, 22106, 'prerequisite'), (22106, 22107, 'prerequisite'),
(22107, 22108, 'prerequisite'),
-- C++ 指针与内存
(22201, 22202, 'prerequisite'), (22202, 22203, 'prerequisite'),
-- C++ STL
(22301, 22302, 'prerequisite'), (22302, 22303, 'prerequisite'), (22303, 22304, 'prerequisite'),
(22304, 22305, 'prerequisite'),
-- C++ 类与继承
(22401, 22402, 'prerequisite'), (22402, 22403, 'prerequisite'),
-- Go 基础语法
(23101, 23102, 'prerequisite'), (23102, 23103, 'prerequisite'),
-- Go 切片与Map
(23201, 23202, 'prerequisite'),
-- Go 接口与错误处理
(23301, 23302, 'prerequisite'), (23302, 23303, 'prerequisite'),
-- Go Goroutine并发
(23401, 23402, 'prerequisite'), (23402, 23403, 'prerequisite'), (23403, 23404, 'prerequisite'),
-- JavaScript 基础语法
(24101, 24102, 'prerequisite'), (24102, 24103, 'prerequisite'), (24103, 24104, 'prerequisite'),
(24104, 24105, 'prerequisite'), (24105, 24106, 'prerequisite'),
-- JavaScript 函数与作用域
(24201, 24202, 'prerequisite'), (24202, 24203, 'prerequisite'),
-- JavaScript 原型与对象
(24301, 24302, 'prerequisite'), (24302, 24303, 'prerequisite'),
-- JavaScript 异步与ES6
(24401, 24402, 'prerequisite'), (24402, 24403, 'prerequisite'), (24403, 24404, 'prerequisite'),
-- 跨主题前置（4 条）
(20107, 20201, 'prerequisite'),
(20206, 20501, 'prerequisite'),
(20506, 20601, 'prerequisite'),
(20603, 20707, 'prerequisite'),
-- 相关关系（8 条）
(20103, 20104, 'related'),
(20705, 20805, 'related'),
(22201, 22202, 'related'), (22202, 22203, 'related'),
(23401, 23402, 'related'),
(24401, 24402, 'related'), (24401, 24403, 'related'),
(22302, 22303, 'related');

-- ==========================================
-- 种子：学习资源（10 条，先于章节——章节关联 resource_id）
-- 每条资源挂一个知识点：点详情「关联课程章节」经
-- course_chapter.resource_id -> learning_resource.knowledge_point_id 链条推导
-- ==========================================
INSERT IGNORE INTO `learning_resource` (`id`, `type`, `title`, `url`, `knowledge_point_id`, `description`) VALUES
(1,  'link',    'Oracle Java 官方教程',        'https://docs.oracle.com/javase/tutorial/',                          20106, 'Java 官方入门教程（英文）'),
(2,  'link',    '菜鸟教程 Java 基础',          'https://www.runoob.com/java/java-tutorial.html',                   20101, '中文入门教程，图文并茂'),
(3,  'article', '廖雪峰 Java 教程',            'https://www.liaoxuefeng.com/wiki/1252599548343744',                20103, '面向零基础的 Java 中文教程'),
(4,  'link',    'JDK 官方 Lambda 指南',        'https://docs.oracle.com/javase/tutorial/java/javaOO/lambdaexpressions.html', 20105, 'Lambda 表达式官方说明'),
(5,  'link',    'Python 官方教程（中文）',     'https://docs.python.org/zh-cn/3/tutorial/',                        21101, 'Python 官方中文教程'),
(6,  'article', 'Python 容器类型详解',         'https://docs.python.org/zh-cn/3/tutorial/datastructures.html',     21201, '官方数据结构章节'),
(7,  'article', 'Python 装饰器指南',           'https://realpython.com/primer-on-python-decorators/',              21304, '装饰器原理与实例（英文）'),
(8,  'link',    '廖雪峰 Python 面向对象',      'https://www.liaoxuefeng.com/wiki/1016959663602400/1017495723838528', 21403, '面向对象编程中文讲解'),
(9,  'video',   'Java 零基础入门视频',         'https://www.bilibili.com/video/BV1Rx411876f',                      20101, 'B 站 Java 入门视频'),
(10, 'video',   'Go 语言之旅（官方）',         'https://tour.go-zh.org/',                                         23101, 'Go 官方交互式教程');

-- ==========================================
-- 种子：课程（5 门综合课覆盖 5 语言，knowledge_point_id 置 NULL）
-- Java/Python 两门见下，C++/Go/JavaScript 三门在章节种子之后追加
-- ==========================================
INSERT IGNORE INTO `course` (`id`, `title`, `knowledge_point_id`, `cover`, `description`, `difficulty`, `status`) VALUES
(1, 'Java 核心基础', NULL, NULL, '面向零基础入门：从环境搭建到集合与并发的系统梳理。', 'easy', 1),
(2, 'Python 基础入门', NULL, NULL, '从解释器到面向对象：语法、内置容器、函数与异常的完整入门。', 'easy', 1);

-- ==========================================
-- 种子：课程章节（Java/Python 共 8 章，Markdown 讲义；其余 3 语言 12 章见文件后半追加段）
-- 注意：内容内单引号已按 SQL 标准 '' 双写
-- ==========================================
INSERT IGNORE INTO `course_chapter` (`id`, `course_id`, `title`, `content`, `sequence`, `resource_id`) VALUES
(1, 1, '认识 Java：环境、编译与运行', '# 认识 Java：环境、编译与运行

## 1. Java 语言简介

Java 是由 Sun 公司于 1995 年发布的面向对象编程语言，三大核心特性：

- **跨平台**：一次编译，到处运行（Write Once, Run Anywhere）
- **面向对象**：封装、继承、多态
- **自动内存管理**：垃圾回收机制（GC）解放开发者

## 2. 环境搭建

| 组件 | 作用 |
|---|---|
| JDK | 开发工具包，包含编译器 javac 与运行时 JRE |
| JRE | 运行时环境，包含 JVM 与核心类库 |
| IDE | 集成开发环境，推荐 IDEA / Eclipse |

配置要点：安装 JDK 后设置 `JAVA_HOME` 环境变量，并将 `%JAVA_HOME%\bin` 加入 `PATH`。

## 3. 第一个程序

```java
public class HelloWorld {
    public static void main(String[] args) {
        System.out.println("Hello, Java!");
    }
}
```

**编译与运行**：

```bash
javac HelloWorld.java   # 编译生成 HelloWorld.class 字节码
java HelloWorld          # JVM 加载字节码并执行
```

## 4. 程序结构约定

1. 一个源文件只能有一个 public 类，且类名必须与文件名一致
2. 程序入口是 `main` 方法，签名固定为 `public static void main(String[] args)`
3. 每条语句以分号结尾，代码块用花括号包裹

## 5. 小结

- Java 程序先编译为字节码，再由 JVM 解释执行，实现跨平台
- 环境搭建的核心是 JDK 与 JAVA_HOME 配置
- 理解 `javac` 与 `java` 两个命令的职责

> 提示：遇到「找不到或无法加载主类」错误时，先检查类名大小写与 classpath 配置。
', 1, 1),
(2, 1, '变量、数据类型与运算符', '# 变量、数据类型与运算符

## 1. 八种基本类型

Java 基本类型分为四类八种：

| 类型 | 字节 | 范围 | 默认值 |
|---|---|---|---|
| byte | 1 | -128 ~ 127 | 0 |
| short | 2 | -32768 ~ 32767 | 0 |
| int | 4 | 约 ±21 亿 | 0 |
| long | 8 | 极大 | 0L |
| float | 4 | 单精度浮点 | 0.0f |
| double | 8 | 双精度浮点 | 0.0 |
| char | 2 | 0 ~ 65535 | \\u0000 |
| boolean | 1 | true / false | false |

## 2. 变量声明与命名

```java
int age = 18;              // 基本类型变量
String name = "小明";       // 引用类型变量
final double PI = 3.14;    // 常量
```

命名规范：类名大驼峰、变量名小驼峰、常量全大写加下划线。

## 3. 自动装箱与拆箱

```java
Integer a = 100;      // 自动装箱：int → Integer
int b = a;            // 自动拆箱：Integer → int
```

**包装类缓存**：`Integer` 默认缓存 -128 ~ 127 之间的对象，超出范围会新建对象，比较相等性时优先使用 `equals` 而不是 `==`。

## 4. 运算符

| 分类 | 运算符 | 注意点 |
|---|---|---|
| 算术 | + - * / % | 整数除法直接截断小数 |
| 关系 | > < >= <= == != | 结果为 boolean |
| 逻辑 | && || ! | 短路运算 |
| 位运算 | & | ^ ~ << >> | 按二进制位操作 |
| 三元 | 条件 ? 值1 : 值2 | 可读性优先 |

```java
int x = 7 / 2;                    // 结果为 3，不是 3.5
boolean ok = (x > 0) && (x < 10); // 短路：左边为 false 时右边不执行
String s = x > 5 ? "大" : "小";
```

## 5. 小结

- 基本类型存储在栈中，直接存值；引用类型存对象的地址
- 整数运算注意截断与溢出
- 包装类与基本类型的转换由编译器自动完成，注意缓存边界
', 2, 2),
(3, 1, '字符串与对象相等性', '# 字符串与对象相等性

## 1. String 的不可变性

```java
String s = "hello";
s = s + " world";   // 不是在原对象上修改，而是创建了新对象
```

字符串一旦创建内容不可改变。频繁拼接应使用 `StringBuilder`：

```java
StringBuilder sb = new StringBuilder();
for (int i = 0; i < 100; i++) {
    sb.append(i);
}
String result = sb.toString();
```

## 2. 字符串常量池

```java
String a = "java";              // 字面量：放入常量池
String b = "java";              // 复用常量池中的同一对象
String c = new String("java");  // 强制在堆上新建对象

System.out.println(a == b);      // true，同一对象
System.out.println(a == c);      // false，不同对象
System.out.println(a.equals(c)); // true，内容相同
```

## 3. == 与 equals

| 比较方式 | 基本类型 | 引用类型 |
|---|---|---|
| == | 比较值 | 比较地址 |
| equals | 不支持 | 默认比较地址，可重写为比较内容 |

**重写约定**：重写 `equals` 必须同时重写 `hashCode`，否则 `HashSet`、`HashMap` 等容器会出现行为异常。

```java
@Override
public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    User user = (User) o;
    return Objects.equals(id, user.id);
}

@Override
public int hashCode() {
    return Objects.hash(id);
}
```

## 4. 常用方法

| 方法 | 作用 |
|---|---|
| length / charAt | 长度与按位置取字符 |
| substring | 截取子串（注意左闭右开） |
| indexOf / contains | 查找 |
| split / trim / replace | 切分、去空白、替换 |
| toUpperCase / toLowerCase | 大小写转换 |

## 5. 小结

- 字符串比较内容永远用 `equals`，比较身份才用 `==`
- 拼接频繁时使用 `StringBuilder`，线程安全场景可用 `StringBuffer`
- 重写 `equals` 必须重写 `hashCode`
', 3, 3),
(4, 1, 'Lambda 表达式入门', '# Lambda 表达式入门

## 1. 为什么需要 Lambda

传统匿名内部类写法：

```java
Runnable r1 = new Runnable() {
    @Override
    public void run() {
        System.out.println("旧写法");
    }
};
```

Lambda 写法：

```java
Runnable r2 = () -> System.out.println("Lambda 写法");
```

## 2. 语法形式

| 形式 | 示例 |
|---|---|
| 无参 | () -> System.out.println("hi") |
| 单参 | x -> x * 2 |
| 多参 | (x, y) -> x + y |
| 带类型 | (String s) -> s.length() |
| 代码块 | (x, y) -> { int z = x + y; return z; } |

## 3. 函数式接口

只有一个抽象方法的接口称为函数式接口，可用 `@FunctionalInterface` 标注：

```java
@FunctionalInterface
interface Calculator {
    int calc(int a, int b);
}

Calculator add = (a, b) -> a + b;
System.out.println(add.calc(1, 2));   // 3
```

## 4. 常用内置函数式接口

| 接口 | 方法 | 用途 |
|---|---|---|
| Consumer<T> | accept | 消费一个值无返回 |
| Function<T,R> | apply | 转换 |
| Predicate<T> | test | 判断 |
| Supplier<T> | get | 提供值 |

```java
List<String> names = Arrays.asList("java", "python", "go");
names.stream()
     .filter(s -> s.length() > 2)   // Predicate
     .map(String::toUpperCase)      // Function（方法引用）
     .forEach(System.out::println); // Consumer
```

## 5. 方法引用

| 类型 | 示例 |
|---|---|
| 静态方法 | Math::max |
| 实例方法 | System.out::println |
| 构造方法 | ArrayList::new |

## 6. 小结

- Lambda 的本质是函数式接口的匿名实现
- 与 Stream API 配合可写出声明式集合处理代码
- 复杂逻辑仍建议使用具名方法，保证可读性
', 4, 4),
(5, 2, 'Python 入门与数据类型', '# Python 入门与数据类型

## 1. 认识 Python

Python 是解释型、动态类型的高级编程语言，以简洁易读著称：

- 语法简洁：用缩进表示代码块
- 动态类型：变量无需声明类型
- 生态丰富：数据处理、AI 领域应用广泛

## 2. 运行方式

```python
# 交互式：命令行输入 python 进入 REPL
>>> print("Hello, Python!")
Hello, Python!

# 脚本式：保存为 .py 文件后执行
# python hello.py
```

## 3. 变量与动态类型

```python
x = 10          # int
x = "hello"     # 同一变量可重新绑定为 str
name = "小明"
```

变量只是名字，指向内存中的对象。同一变量先后可以指向不同类型的对象。

## 4. 常用内置类型

| 类型 | 示例 | 特性 |
|---|---|---|
| int | 10 | 任意精度，无溢出 |
| float | 3.14 | 双精度浮点 |
| str | "abc" | 不可变 |
| bool | True / False | int 子类 |
| NoneType | None | 空值 |

```python
a = 2 ** 100            # 大整数运算，不会溢出
s = "hello" + " world"  # 字符串拼接
b = 5 > 3               # True
```

## 5. 类型判断与转换

```python
print(type(10))           # <class ''int''>
print(isinstance(10, int))  # True
n = int("42")             # 字符串转整数
f = float("3.14")         # 字符串转浮点
```

## 6. 小结

- Python 无需编译，解释器直接执行
- 变量动态绑定类型，类型由对象决定
- 常用类型转换函数：int()、float()、str()、bool()
', 1, 5),
(6, 2, '字符串与内置容器', '# 字符串与内置容器

## 1. 字符串操作

```python
s = "hello world"
print(len(s))            # 长度：11
print(s[0])              # 索引：h
print(s[-1])             # 负索引：d
print(s[0:5])            # 切片：hello（左闭右开）
print("hello" in s)      # 成员判断：True
print(s.upper())         # 转大写
print(s.split())         # 切分：[''hello'', ''world'']
```

## 2. 列表 list

可变有序容器：

```python
nums = [1, 2, 3]
nums.append(4)           # 尾部追加
nums.insert(0, 0)        # 指定位置插入
nums.remove(3)           # 按值删除
last = nums.pop()        # 弹出尾部元素
print(nums)              # [0, 1, 2]
print(nums[1:3])         # 切片
print(max(nums), min(nums), sum(nums))
```

## 3. 元组 tuple

不可变有序容器，适合存储固定数据：

```python
point = (10, 20)
x, y = point             # 打包与解包
print(x, y)              # 10 20
```

## 4. 字典 dict

键值对映射，键必须不可变且唯一：

```python
stu = {"name": "小明", "age": 20}
stu["age"] = 21          # 更新
stu["grade"] = "A"       # 新增
print(stu.get("name"))   # 取值（键不存在返回 None）
for k, v in stu.items(): # 遍历
    print(k, v)
```

## 5. 集合 set

去重与集合运算：

```python
a = {1, 2, 3, 3}
print(a)                 # {1, 2, 3} 自动去重
b = {3, 4}
print(a | b)             # 并集 {1, 2, 3, 4}
print(a & b)             # 交集 {3}
print(a - b)             # 差集 {1, 2}
```

## 6. 可变与不可变

| 类型 | 可变性 | 能否作字典键 |
|---|---|---|
| list / dict / set | 可变 | 否 |
| str / tuple / int | 不可变 | 是 |

## 7. 小结

- 切片语法 `[start:stop:step]` 同时适用于 str/list/tuple
- list 是最常用的可变容器，dict 是键值查询首选
- 理解可变与不可变是掌握 Python 内存模型的关键
', 2, 6),
(7, 2, '函数、模块与装饰器', '# 函数、模块与装饰器

## 1. 函数定义与参数

```python
def greet(name, greeting="你好"):
    """返回问候语"""
    return f"{greeting}，{name}"

print(greet("小明"))              # 你好，小明
print(greet("小红", "早上好"))     # 早上好，小红
```

| 参数类型 | 示例 | 说明 |
|---|---|---|
| 位置参数 | f(a, b) | 按顺序传入 |
| 默认参数 | f(a, b=1) | 可省略 |
| 可变参数 | f(*args) | 收集为元组 |
| 关键字参数 | f(**kwargs) | 收集为字典 |

```python
def total(*nums):
    return sum(nums)

print(total(1, 2, 3))    # 6
```

## 2. 模块与包

```python
# mymath.py
def add(a, b):
    return a + b

# main.py
import mymath
print(mymath.add(1, 2))

from mymath import add
print(add(1, 2))

print(__name__)   # 直接运行脚本时为 __main__，被导入时为模块名
```

## 3. Lambda 函数

匿名函数，适合简单逻辑：

```python
nums = [1, 2, 3, 4]
squares = list(map(lambda x: x * x, nums))
print(squares)   # [1, 4, 9, 16]
```

## 4. 装饰器

在不修改原函数代码的前提下增强其功能，本质是闭包 + 高阶函数：

```python
import time

def timer(func):
    def wrapper(*args, **kwargs):
        start = time.time()
        result = func(*args, **kwargs)
        print(f"耗时 {time.time() - start:.3f} 秒")
        return result
    return wrapper

@timer
def slow_func():
    time.sleep(0.1)
    return "done"

print(slow_func())   # 自动打印耗时
```

## 5. 小结

- 函数是一等公民：可作参数、返回值，可赋值给变量
- 模块是 .py 文件，包是带 __init__.py 的目录
- 装饰器的本质：把原函数替换为包装后的函数
', 3, 7),
(8, 2, '面向对象与异常处理', '# 面向对象与异常处理

## 1. 类与实例

```python
class Student:
    def __init__(self, name, age):
        self.name = name
        self.age = age

    def intro(self):
        return f"{self.name}，{self.age} 岁"

s1 = Student("小明", 20)
print(s1.intro())     # 小明，20 岁
```

`self` 代表当前实例；`__init__` 是构造函数，创建对象时自动调用。

## 2. 继承与多态

```python
class Animal:
    def speak(self):
        return "动物叫声"

class Dog(Animal):
    def speak(self):
        return "汪汪"

class Cat(Animal):
    def speak(self):
        return "喵喵"

animals = [Dog(), Cat(), Animal()]
for a in animals:
    print(a.speak())   # 不同对象执行各自的方法
```

多态：同一方法名在不同子类中表现不同行为。

## 3. 异常处理

```python
try:
    n = int("abc")
except ValueError as e:
    print(f"转换失败：{e}")
else:
    print("没有异常时执行")
finally:
    print("无论如何都会执行")
```

| 关键字 | 作用 |
|---|---|
| try | 包裹可能出错的代码 |
| except | 捕获并处理指定异常 |
| else | 无异常时执行 |
| finally | 收尾清理，必定执行 |

## 4. 自定义异常

```python
class ScoreError(Exception):
    """成绩越界异常"""
    pass

def check_score(score):
    if not 0 <= score <= 100:
        raise ScoreError(f"成绩越界：{score}")
    return score

try:
    check_score(150)
except ScoreError as e:
    print(e)   # 成绩越界：150
```

## 5. 小结

- 类是对象的模板，实例是类的具体化
- 继承复用父类代码，重写实现多态
- 异常让错误处理与业务逻辑分离，先捕获具体异常再捕获通用异常
', 4, 8);

-- ==========================================
-- 种子：课程补全（C++ / Go / JavaScript 三门，2026-09-18 追加）
-- 每门 4 章 + 4 条资源，章节与资源对齐各语言主题体系
-- ==========================================
INSERT IGNORE INTO `learning_resource` (`id`, `type`, `title`, `url`, `knowledge_point_id`, `description`) VALUES
(11, 'link',    'C++ 教程（菜鸟）',        'https://www.runoob.com/cplusplus/cpp-tutorial.html',  22103, 'C++ 中文入门教程'),
(12, 'link',    'C++ 参考手册',            'https://zh.cppreference.com/w/cpp',                  22104, 'C++ 语言与标准库权威参考'),
(13, 'article', 'C++ 指针详解',            'https://zh.cppreference.com/w/cpp/language/pointer', 22201, '指针语法与语义详解'),
(14, 'link',    'C++ 容器参考',            'https://zh.cppreference.com/w/cpp/container',        22301, 'STL 容器官方参考'),
(15, 'link',    'Go 官方文档',             'https://go.dev/doc/',                                23101, 'Go 语言官方文档与教程'),
(16, 'article', 'Go 切片使用指南',         'https://go.dev/blog/slices-intro',                    23201, '官方博客：切片底层机制'),
(17, 'article', 'Effective Go（官方）',    'https://go.dev/doc/effective_go',                     23301, 'Go 官方编码风格与最佳实践'),
(18, 'link',    'Go 并发之旅',             'https://go.dev/tour/concurrency/1',                   23401, '官方交互式并发教程'),
(19, 'link',    'MDN JavaScript 指南（中文）', 'https://developer.mozilla.org/zh-CN/docs/Web/JavaScript', 24101, 'Web 权威参考（中文）'),
(20, 'article', 'MDN 函数与闭包',          'https://developer.mozilla.org/zh-CN/docs/Web/JavaScript/Guide/Functions', 24202, '函数定义与闭包详解'),
(21, 'article', 'MDN 对象与原型',          'https://developer.mozilla.org/zh-CN/docs/Web/JavaScript/Guide/Working_with_objects', 24302, '对象与原型链详解'),
(22, 'link',    'MDN Promise 使用指南',    'https://developer.mozilla.org/zh-CN/docs/Web/JavaScript/Guide/Using_promises', 24401, 'Promise 使用指南（中文）');

INSERT IGNORE INTO `course` (`id`, `title`, `knowledge_point_id`, `cover`, `description`, `difficulty`, `status`) VALUES
(3, 'C++ 基础入门', NULL, NULL, '从编译原理到 STL：数据类型、指针内存与标准模板库的入门路线。', 'easy', 1),
(4, 'Go 基础入门', NULL, NULL, '从环境搭建到并发：切片与 Map、接口错误处理与 Goroutine 通道。', 'easy', 1),
(5, 'JavaScript 基础入门', NULL, NULL, '从语法到异步：数据类型、闭包作用域、原型与 Promise 事件循环。', 'easy', 1);

INSERT IGNORE INTO `course_chapter` (`id`, `course_id`, `title`, `content`, `sequence`, `resource_id`) VALUES
(9, 3, 'C++ 入门：编译与运行', '# C++ 入门：编译与运行

## 1. C++ 语言简介

C++ 是 C 语言的超集，支持面向对象与泛型编程，广泛应用于游戏引擎、操作系统、高性能计算等领域：

- 高性能：接近硬件的内存与运算控制
- 多范式：面向过程 / 面向对象 / 泛型编程
- 标准库丰富：STL 提供容器与算法

## 2. 编译与运行流程

C++ 是编译型语言，源码经过四个阶段：

| 阶段 | 产出 | 说明 |
|---|---|---|
| 预处理 | .i 文件 | 展开宏与头文件 |
| 编译 | .s 汇编 | 生成汇编代码 |
| 汇编 | .o 目标文件 | 生成机器码 |
| 链接 | 可执行文件 | 合并目标文件与库 |

```cpp
// hello.cpp
#include <iostream>

int main() {
    std::cout << "Hello, C++!" << std::endl;
    return 0;
}
```

编译运行：

```bash
g++ hello.cpp -o hello
./hello          # 输出 Hello, C++!
```

## 3. 头文件与命名空间

```cpp
#include <iostream>   // 标准库头文件
#include "mymath.h"   // 自定义头文件

int main() {
    std::cout << "使用 std 命名空间" << std::endl;
    return 0;
}
```

> 生产代码建议显式写 std:: 前缀，避免全局 using namespace std。

## 4. 注释规范

```cpp
// 单行注释

/* 多行注释
   用于说明复杂逻辑 */

/// 文档注释，配合 Doxygen 生成文档
```

## 5. 小结

- 编译四阶段：预处理 → 编译 → 汇编 → 链接
- 头文件负责声明，源文件负责实现
- 优先使用 <iostream> 与 std:: 前缀

> 提示：链接阶段报 undefined reference 通常表示函数只有声明没有定义。
', 1, 11),
(10, 3, '数据类型、const 与引用', '# 数据类型、const 与引用

## 1. 基本数据类型

| 类型 | 大小（常见平台） | 示例 |
|---|---|---|
| int | 4 字节 | 42 |
| long long | 8 字节 | 100000000000LL |
| double | 8 字节 | 3.14 |
| char | 1 字节 | 字符或小整数 |
| bool | 1 字节 | true / false |

```cpp
#include <iostream>

int main() {
    int age = 20;
    double pi = 3.14159;
    bool ok = true;
    std::cout << "age=" << age << ", pi=" << pi << std::endl;
    return 0;
}
```

## 2. const 限定符

const 表示只读约束，防止误修改：

```cpp
const int MAX_SIZE = 100;       // 常量变量
const double PI = 3.14159;

// 常量引用：只读访问，避免拷贝
void print(const std::string& s) {
    std::cout << s << std::endl;
}
```

指针与 const 的组合是重点：

```cpp
int x = 10;
const int* p1 = &x;   // 指向常量的指针：不能通过 p1 修改 x
int* const p2 = &x;   // 常量指针：p2 不能再指向别处
```

## 3. 引用

引用是变量的别名，必须初始化且不能更换目标：

```cpp
int a = 10;
int& ref = a;      // ref 是 a 的别名
ref = 20;          // 等价于 a = 20
std::cout << a;    // 20

// 函数参数传引用：避免拷贝，支持修改
void swap(int& x, int& y) {
    int tmp = x;
    x = y;
    y = tmp;
}
```

## 4. 输入输出

```cpp
#include <iostream>
#include <string>

int main() {
    std::string name;
    int age;
    std::cout << "请输入姓名与年龄：";
    std::cin >> name >> age;
    std::cout << name << " 今年 " << age << " 岁" << std::endl;
    return 0;
}
```

## 5. 小结

- 引用与指针的区别：引用是别名，指针存地址
- const 增强代码安全性：能 const 就 const
- 大对象传参优先用常量引用，避免拷贝开销
', 2, 12),
(11, 3, '指针与智能指针', '# 指针与智能指针

## 1. 指针基础

指针存储变量的内存地址：

```cpp
int x = 42;
int* p = &x;        // p 指向 x
std::cout << *p;    // 解引用：42
*p = 100;           // 通过指针修改
std::cout << x;     // 100
```

## 2. 堆内存分配

```cpp
int* arr = new int[10];   // 堆上分配数组
arr[0] = 1;
delete[] arr;             // 必须手动释放，否则内存泄漏

int* p = new int(5);
delete p;                 // 释放单个对象
```

**new/delete 三大隐患**：
- 忘记 delete：内存泄漏
- 重复 delete：未定义行为
- 悬空指针：delete 后继续使用

## 3. 智能指针（RAII）

智能指针在析构时自动释放内存，是现代 C++ 的推荐用法：

```cpp
#include <memory>

int main() {
    // unique_ptr：独占所有权，不可拷贝
    std::unique_ptr<int> up = std::make_unique<int>(42);
    std::cout << *up << std::endl;

    // shared_ptr：共享所有权，引用计数归零时释放
    std::shared_ptr<int> sp1 = std::make_shared<int>(10);
    std::shared_ptr<int> sp2 = sp1;   // 引用计数变为 2
    std::cout << *sp1 << ", " << *sp2 << std::endl;

    // weak_ptr：不增加引用计数的旁观者
    std::weak_ptr<int> wp = sp1;
    return 0;
}
```

| 智能指针 | 所有权 | 使用场景 |
|---|---|---|
| unique_ptr | 独占 | 默认首选 |
| shared_ptr | 共享 | 多个对象共享资源 |
| weak_ptr | 弱引用 | 打破 shared_ptr 循环引用 |

## 4. 小结

- 原始指针需手动管理内存，容易出错
- 智能指针将资源生命周期绑定到对象生命周期（RAII）
- 优先使用 unique_ptr，共享场景才用 shared_ptr
', 3, 13),
(12, 3, 'STL 容器入门', '# STL 容器入门

## 1. STL 三大组件

STL（Standard Template Library）由三部分组成：

| 组件 | 作用 | 示例 |
|---|---|---|
| 容器 | 存储数据 | vector / map / set |
| 迭代器 | 遍历容器 | begin / end |
| 算法 | 通用操作 | sort / find / accumulate |

## 2. vector 动态数组

```cpp
#include <iostream>
#include <vector>

int main() {
    std::vector<int> v = {3, 1, 2};

    v.push_back(4);           // 尾部追加
    v.pop_back();             // 尾部删除
    std::cout << v.size();    // 3
    std::cout << v[0];        // 下标访问：3

    for (int x : v) {         // 范围 for 遍历
        std::cout << x << " ";
    }
    return 0;
}
```

## 3. map 键值存储

```cpp
#include <iostream>
#include <map>
#include <string>

int main() {
    std::map<std::string, int> scores;
    scores["zhangsan"] = 95;
    scores["lisi"] = 88;

    // 遍历：按键升序输出
    for (const auto& kv : scores) {
        std::cout << kv.first << ": " << kv.second << std::endl;
    }
    return 0;
}
```

## 4. 常用算法

```cpp
#include <algorithm>
#include <iostream>
#include <vector>

int main() {
    std::vector<int> v = {5, 2, 8, 1};

    std::sort(v.begin(), v.end());      // 排序
    int max = *std::max_element(v.begin(), v.end());
    auto it = std::find(v.begin(), v.end(), 5);

    std::cout << "max=" << max << ", found=" << (it != v.end()) << std::endl;
    return 0;
}
```

## 5. 小结

- 容器负责存储，算法负责操作，迭代器是两者之间的桥梁
- 动态集合首选 vector；键值查询首选 map
- 注意迭代器失效问题：插入/删除可能使迭代器失效
', 4, 14),
(13, 4, 'Go 入门与开发环境', '# Go 入门与开发环境

## 1. Go 语言简介

Go 是由 Google 于 2009 年发布的开源语言，三大特点：

- 简单：语法精简，关键字仅 25 个
- 并发：goroutine 轻量级协程，天然支持高并发
- 工程化：自带格式化、测试与依赖管理工具链

## 2. 环境搭建

- 下载安装 Go SDK，配置 GOROOT（SDK 路径）与 GOPATH（工作区）
- 使用 go mod 管理依赖：`go mod init myproject`
- 常用命令：`go run`（直接运行）、`go build`（编译）、`go test`（测试）

## 3. 第一个程序

```go
// main.go
package main

import "fmt"

func main() {
    fmt.Println("Hello, Go!")
}
```

运行：

```bash
go run main.go    # 输出 Hello, Go!
```

## 4. 变量与流程控制

```go
package main

import "fmt"

func main() {
    // 变量声明三种方式
    var a int = 10
    b := 20              // 短变量声明（函数内常用）
    var name = "gopher"

    // 循环：Go 只有 for
    for i := 0; i < 3; i++ {
        fmt.Println(i)
    }

    // 条件：不需要括号
    if a < b {
        fmt.Println(name, "a 小于 b")
    }
}
```

## 5. 小结

- Go 编译为单一可执行文件，部署简单
- := 短声明只能用于函数内部
- 代码格式化统一使用 gofmt，无需争论风格
', 1, 15),
(14, 4, '切片与 Map', '# 切片与 Map

## 1. 切片 slice

切片是对底层数组的引用视图，是 Go 中最常用的数据结构：

```go
package main

import "fmt"

func main() {
    s := []int{1, 2, 3}      // 字面量创建
    s = append(s, 4)         // 追加（可能触发扩容）
    fmt.Println(s, len(s))   // [1 2 3 4] 4

    // make 创建：指定长度与容量
    nums := make([]int, 3, 5)
    fmt.Println(len(nums), cap(nums))  // 3 5

    // 切片操作（左闭右开）
    sub := s[1:3]
    fmt.Println(sub)         // [2 3]
}
```

## 2. 扩容机制

- 追加元素超出容量时，Go 自动分配更大的底层数组
- 旧数组数据拷贝到新数组
- 结论：append 后必须接收返回值，旧切片可能指向旧数组

```go
var a []int            // nil 切片，可以直接 append
a = append(a, 1)
fmt.Println(a)         // [1]
```

## 3. Map

```go
package main

import "fmt"

func main() {
    scores := map[string]int{
        "zhangsan": 95,
        "lisi":     88,
    }
    scores["wangwu"] = 90       // 新增
    delete(scores, "lisi")      // 删除

    // 查询：第二返回值表示键是否存在
    v, ok := scores["zhangsan"]
    fmt.Println(v, ok)          // 95 true

    // 遍历：顺序随机
    for k, v := range scores {
        fmt.Println(k, v)
    }
}
```

**注意**：map 不是并发安全的，多协程读写需加锁或使用 sync.Map。

## 4. 小结

- 切片三要素：指针、长度、容量
- append 必须接收返回值
- 查询 map 用双返回值判断键是否存在
', 2, 16),
(15, 4, '接口与错误处理', '# 接口与错误处理

## 1. 接口 interface

Go 的接口是隐式实现的：只要类型实现了接口的所有方法，就自动满足该接口：

```go
package main

import "fmt"

type Speaker interface {
    Speak() string
}

type Dog struct{}

func (d Dog) Speak() string { return "汪汪" }

type Cat struct{}

func (c Cat) Speak() string { return "喵喵" }

func main() {
    var s Speaker
    s = Dog{}            // 隐式实现，无需声明
    fmt.Println(s.Speak())

    animals := []Speaker{Dog{}, Cat{}}
    for _, a := range animals {
        fmt.Println(a.Speak())
    }
}
```

## 2. 错误处理

Go 通过返回值传递错误，而不是抛异常：

```go
package main

import (
    "errors"
    "fmt"
)

func divide(a, b int) (int, error) {
    if b == 0 {
        return 0, errors.New("除数不能为 0")
    }
    return a / b, nil
}

func main() {
    result, err := divide(10, 0)
    if err != nil {
        fmt.Println("出错：", err)
        return
    }
    fmt.Println(result)
}
```

**习惯**：错误总是最后一个返回值；调用后先检查 `if err != nil`。

## 3. 类型断言

接口值还原为具体类型：

```go
var s Speaker = Dog{}
d, ok := s.(Dog)      // 类型断言，ok 表示是否成功
if ok {
    fmt.Println("是 Dog：", d.Speak())
}

// 类型 switch
switch v := s.(type) {
case Dog:
    fmt.Println("Dog", v.Speak())
case Cat:
    fmt.Println("Cat", v.Speak())
}
```

## 4. 小结

- 接口隐式实现是 Go 设计哲学：先有类型，后有接口
- 错误处理显式而啰嗦，但流程清晰
- 断言与类型 switch 用于恢复具体类型
', 3, 17),
(16, 4, 'Goroutine 与 Channel', '# Goroutine 与 Channel

## 1. Goroutine 协程

goroutine 是 Go 的轻量级线程，用 go 关键字启动：

```go
package main

import (
    "fmt"
    "time"
)

func say(name string) {
    for i := 0; i < 3; i++ {
        fmt.Println(name, i)
        time.Sleep(100 * time.Millisecond)
    }
}

func main() {
    go say("A")      // 新协程，与 main 并发执行
    go say("B")
    time.Sleep(time.Second)   // 等待协程执行完毕
    fmt.Println("结束")
}
```

## 2. Channel 通道

协程之间通过 channel 通信：

```go
package main

import "fmt"

func main() {
    ch := make(chan int)      // 无缓冲通道：发送与接收必须同步

    go func() {
        ch <- 42              // 发送
    }()

    v := <-ch                 // 接收（阻塞直到有值）
    fmt.Println(v)            // 42
}
```

- 发送 `ch <- v`，接收 `v := <-ch`
- 无缓冲通道：同步的，收发双方必须同时就绪
- 关闭通道 `close(ch)`；从已关闭通道接收返回零值

## 3. select 多路复用

```go
package main

import (
    "fmt"
    "time"
)

func main() {
    ch1 := make(chan string)
    ch2 := make(chan string)

    go func() {
        time.Sleep(100 * time.Millisecond)
        ch1 <- "来自 ch1"
    }()
    go func() {
        time.Sleep(50 * time.Millisecond)
        ch2 <- "来自 ch2"
    }()

    for i := 0; i < 2; i++ {
        select {
        case msg := <-ch1:
            fmt.Println(msg)
        case msg := <-ch2:
            fmt.Println(msg)
        }
    }
}
```

## 4. 同步工具

```go
var mu sync.Mutex       // 互斥锁：保护共享变量
mu.Lock()
// 临界区
mu.Unlock()

var wg sync.WaitGroup   // 等待一组协程完成
wg.Add(1)
go func() {
    defer wg.Done()
    // 任务
}()
wg.Wait()
```

## 5. 小结

- 并发哲学：不要通过共享内存通信，而要通过通信共享内存
- channel 是协程间通信的首选
- 用 sync.Mutex 保护共享数据，用 WaitGroup 等待协程
', 4, 18),
(17, 5, 'JavaScript 入门与数据类型', '# JavaScript 入门与数据类型

## 1. JavaScript 简介

JavaScript 是浏览器原生支持的解释型语言，也是 Web 前端的核心：

- 运行环境：浏览器、Node.js
- 动态类型：变量类型由值决定
- 单线程 + 事件循环：通过异步实现非阻塞

## 2. 变量声明

```js
// 推荐使用 let 与 const
let age = 20;          // 可变变量
const PI = 3.14;       // 常量，不可重新赋值

var old = 10;          // 旧语法：有变量提升，避免使用
```

## 3. 数据类型

| 类型 | 示例 | 说明 |
|---|---|---|
| number | 42 / 3.14 | 整数与浮点统一 |
| string | "hello" | 支持模板字符串 |
| boolean | true / false | |
| null | null | 空值 |
| undefined | undefined | 未定义 |
| object | { name: "js" } | 对象与数组 |

```js
const name = "小明";
const score = 95;
const message = `${name} 考了 ${score} 分`;   // 模板字符串
console.log(message);

const nums = [1, 2, 3];              // 数组
const student = { name: "小明", age: 20 };   // 对象
console.log(nums.length, student.name);
```

## 4. 类型转换与判断

```js
const n = Number("42");       // 字符串转数字
const s = String(42);         // 数字转字符串

console.log(typeof n);        // number
console.log(typeof s);        // string

// 严格相等 === 不进行类型转换，推荐使用
console.log(1 === 1);         // true
console.log(1 === "1");       // false
console.log(1 == "1");        // true（宽松相等，避免使用）
```

## 5. 小结

- 优先使用 const，需要修改再改 let
- 比较永远用 === 与 !==
- null 与 undefined 语义不同：null 是空值，undefined 是未定义
', 1, 19),
(18, 5, '函数、闭包与作用域', '# 函数、闭包与作用域

## 1. 函数声明

```js
// 函数声明
function add(a, b) {
    return a + b;
}

// 函数表达式
const multiply = function (a, b) {
    return a * b;
};

// 箭头函数（简洁写法）
const subtract = (a, b) => a - b;

console.log(add(1, 2), multiply(2, 3), subtract(5, 1));
```

## 2. this 绑定

- 普通函数：this 取决于调用方式
- 箭头函数：this 继承定义时的外层作用域

```js
const counter = {
    count: 0,
    // 箭头函数：this 指向 counter 对象
    add: function () {
        setTimeout(() => {
            this.count++;
            console.log(this.count);
        }, 100);
    }
};
counter.add();    // 1
```

## 3. 作用域与闭包

闭包：函数可以访问其定义时外层作用域的变量，即使外层函数已执行完毕：

```js
function makeCounter() {
    let count = 0;
    return function () {
        count++;
        return count;
    };
}

const counter = makeCounter();
console.log(counter());   // 1
console.log(counter());   // 2
console.log(counter());   // 3
```

**典型用途**：私有变量、缓存、事件回调携带状态。

## 4. 变量提升与暂时性死区

```js
console.log(a);          // undefined（var 提升但不赋值）
var a = 1;

// console.log(b);       // 报错：let 存在暂时性死区
let b = 2;

// 函数声明整体提升，可以先调用后声明
hello();
function hello() {
    console.log("你好");
}
```

## 5. 小结

- 箭头函数简洁且 this 语义稳定，回调场景优先使用
- 闭包让函数携带私有状态
- let/const 块级作用域 + 暂时性死区，避免 var 提升的坑
', 2, 20),
(19, 5, '原型与 class', '# 原型与 class

## 1. 对象创建

```js
// 对象字面量
const student = {
    name: "小明",
    age: 20,
    intro() {
        return `${this.name}，${this.age} 岁`;
    }
};
console.log(student.intro());

// 属性访问
console.log(student.name);        // 点语法
console.log(student["age"]);      // 方括号语法
```

## 2. 原型链

每个对象都有原型，访问不存在的属性时沿原型链向上查找：

```js
function Person(name) {
    this.name = name;
}

Person.prototype.intro = function () {
    return `我是 ${this.name}`;
};

const p = new Person("小明");
console.log(p.intro());                          // 我是 小明
console.log(p.__proto__ === Person.prototype);   // true

// 原型链：p -> Person.prototype -> Object.prototype -> null
```

## 3. class 语法

ES6 的 class 是原型继承的语法糖：

```js
class Animal {
    constructor(name) {
        this.name = name;
    }

    speak() {
        return `${this.name} 发出叫声`;
    }
}

class Dog extends Animal {
    speak() {
        return `${this.name} 汪汪`;
    }
}

const dog = new Dog("旺财");
console.log(dog.speak());              // 旺财 汪汪
console.log(dog instanceof Animal);    // true
```

## 4. super 关键字

```js
class Cat extends Animal {
    constructor(name, color) {
        super(name);          // 调用父类构造函数（必须最先执行）
        this.color = color;
    }

    speak() {
        return super.speak() + "，其实是喵喵";   // 调用父类方法
    }
}

const cat = new Cat("咪咪", "白色");
console.log(cat.speak());
```

## 5. 小结

- 原型链是 JS 继承的底层机制
- class 让面向对象写法更清晰，底层仍是原型
- 子类构造函数必须调用 super 才能使用 this
', 3, 21),
(20, 5, 'Promise 与异步编程', '# Promise 与异步编程

## 1. 异步的必要性

JavaScript 是单线程的，耗时操作（网络请求、定时器）通过事件循环异步执行，避免阻塞界面：

```js
console.log("开始");
setTimeout(() => {
    console.log("定时器回调");
}, 1000);
console.log("结束");
// 输出顺序：开始 → 结束 → 定时器回调
```

## 2. Promise

Promise 表示一个异步操作的最终结果，有三种状态：pending → fulfilled / rejected：

```js
function fetchData(id) {
    return new Promise((resolve, reject) => {
        setTimeout(() => {
            if (id > 0) {
                resolve({ id, name: "数据" + id });
            } else {
                reject(new Error("id 必须大于 0"));
            }
        }, 100);
    });
}

fetchData(1)
    .then(data => console.log("成功：", data))
    .catch(err => console.error("失败：", err.message));
```

## 3. 链式调用

```js
fetchData(1)
    .then(data => fetchData(data.id + 1))   // 返回新 Promise
    .then(data => console.log(data))        // { id: 2, ... }
    .catch(err => console.error(err.message));
```

## 4. async / await

async/await 让异步代码看起来像同步代码：

```js
async function main() {
    try {
        const data1 = await fetchData(1);
        const data2 = await fetchData(data1.id + 1);
        console.log(data1, data2);
    } catch (err) {
        console.error(err.message);
    }
}

main();
```

## 5. 事件循环与任务队列

- 宏任务：setTimeout、setInterval、I/O
- 微任务：Promise.then、queueMicrotask
- 每轮事件循环：先执行一个宏任务，再清空全部微任务

```js
console.log("1");
setTimeout(() => console.log("2"), 0);         // 宏任务
Promise.resolve().then(() => console.log("3")); // 微任务
console.log("4");
// 输出：1 → 4 → 3 → 2
```

## 6. 小结

- Promise 解决回调地狱，then/catch 链式处理
- async/await 是 Promise 的语法糖，配合 try/catch 处理错误
- 理解宏任务/微任务的执行顺序是面试与调试的关键
', 4, 22);

-- ==========================================
-- 回填：assessment_question.knowledge_point_id（按 tag JOIN，幂等）
-- ==========================================
UPDATE `assessment_question` a
JOIN `knowledge_point` p ON a.knowledge_tag = p.tag
SET a.knowledge_point_id = p.id
WHERE a.is_deleted = 0 AND a.knowledge_point_id IS NULL;

-- ==========================================
-- 验证查询（执行后应分别得到：30 / 108 / 96 / 0）
-- ==========================================
SELECT COUNT(*) AS category_count FROM `knowledge_category` WHERE is_deleted = 0;
SELECT COUNT(*) AS point_count FROM `knowledge_point` WHERE is_deleted = 0;
SELECT COUNT(*) AS relation_count FROM `knowledge_relation` WHERE is_deleted = 0;
SELECT COUNT(*) AS unmatched FROM `assessment_question` WHERE is_deleted = 0 AND knowledge_tag IS NOT NULL AND knowledge_point_id IS NULL;
