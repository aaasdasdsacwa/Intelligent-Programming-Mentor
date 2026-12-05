-- ============================================================
-- 第二阶段：用户能力评估体系
-- 5 张表：user_profile / assessment / assessment_question /
--         assessment_record / user_skill_profile
-- 种子数据：1 条初始测评卷 + 72 道题目（选择48/判断16/简答8）
-- 幂等：CREATE TABLE IF NOT EXISTS + 固定主键 INSERT IGNORE，可重复执行
-- 注意：必须保证客户端连接字符集为 utf8mb4，否则中文种子数据会乱码
-- ============================================================
SET NAMES utf8mb4;
USE `smart_tutor`;

-- 1. 用户学习画像表（与 user 1:1）
CREATE TABLE IF NOT EXISTS `user_profile` (
    `id`                  BIGINT AUTO_INCREMENT COMMENT '主键ID',
    `user_id`             BIGINT NOT NULL COMMENT '关联用户ID',
    `target_direction`    VARCHAR(50) DEFAULT NULL COMMENT '目标方向，如 Java后端',
    `current_level`       VARCHAR(20) NOT NULL DEFAULT 'beginner' COMMENT '当前水平：beginner/intermediate/advanced',
    `preferred_language`  VARCHAR(50) DEFAULT NULL COMMENT '偏好语言',
    `learning_goal`       VARCHAR(255) DEFAULT NULL COMMENT '学习目标描述',
    `weekly_study_hours`  INT DEFAULT NULL COMMENT '每周可学习时长（小时）',
    `bio`                 VARCHAR(500) DEFAULT NULL COMMENT '个人简介',
    `create_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`          TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 (0-未删, 1-已删)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户学习画像表';

-- 2. 能力测评试卷表
CREATE TABLE IF NOT EXISTS `assessment` (
    `id`           BIGINT AUTO_INCREMENT COMMENT '试卷ID',
    `title`        VARCHAR(100) NOT NULL COMMENT '试卷名称',
    `type`         VARCHAR(20) NOT NULL DEFAULT 'initial' COMMENT '类型：initial 初始测评 / phase 阶段测评',
    `total_score`  INT NOT NULL DEFAULT 100 COMMENT '总分',
    `duration`     INT DEFAULT NULL COMMENT '限时（分钟）',
    `status`       TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0 未发布 / 1 已发布 / 2 已下线',
    `create_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`   TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 (0-未删, 1-已删)',
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='能力测评试卷表';

-- 3. 测评题库表（自带题目内容：选择/判断/简答，不复用 problem 表）
CREATE TABLE IF NOT EXISTS `assessment_question` (
    `id`                  BIGINT AUTO_INCREMENT COMMENT '题目ID',
    `assessment_id`       BIGINT NOT NULL DEFAULT 1 COMMENT '所属试卷(阶段2固定=1初始测评卷)',
    `type`                VARCHAR(20) NOT NULL COMMENT '题型：choice 选择 / judge 判断 / short_answer 简答',
    `theme`               VARCHAR(50) NOT NULL COMMENT '主题tag：java-basics/collection/exception/io/concurrency/jvm/mysql/spring',
    `theme_name`          VARCHAR(50) NOT NULL COMMENT '主题展示名',
    `language`            VARCHAR(20) NOT NULL DEFAULT 'java' COMMENT '题目所属语言：java/python/cpp/go/javascript',
    `difficulty`          VARCHAR(20) NOT NULL COMMENT '难度：easy/medium/hard（判断与简答固定 medium）',
    `stem`                TEXT NOT NULL COMMENT '题干',
    `option_a`            VARCHAR(500) DEFAULT NULL COMMENT '选项A（判断/简答为 NULL）',
    `option_b`            VARCHAR(500) DEFAULT NULL COMMENT '选项B',
    `option_c`            VARCHAR(500) DEFAULT NULL COMMENT '选项C',
    `option_d`            VARCHAR(500) DEFAULT NULL COMMENT '选项D',
    `correct_answer`      VARCHAR(500) NOT NULL COMMENT '正确答案：选择 A-D / 判断 T-F / 简答为参考答案要点',
    `reference_keywords`  VARCHAR(500) DEFAULT NULL COMMENT '简答降级判分关键词（分号分隔，与参考答案要点一一对应）',
    `analysis`            TEXT COMMENT '答案解析',
    `knowledge_tag`       VARCHAR(50) DEFAULT NULL COMMENT '知识点tag（阶段3建 knowledge_point 前的过渡字段）',
    `knowledge_point_id`  BIGINT DEFAULT NULL COMMENT '知识点ID（阶段3追加）',
    `create_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`         DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`          TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 (0-未删, 1-已删)',
    PRIMARY KEY (`id`),
    KEY `idx_assessment_id` (`assessment_id`),
    KEY `idx_theme_diff` (`theme`, `difficulty`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='测评题库表';

-- 4. 测评作答记录表（answer_json 渐进追加，支持中断恢复；version 乐观锁）
CREATE TABLE IF NOT EXISTS `assessment_record` (
    `id`             BIGINT AUTO_INCREMENT COMMENT '记录ID',
    `assessment_id`  BIGINT NOT NULL COMMENT '关联试卷ID',
    `user_id`        BIGINT NOT NULL COMMENT '作答用户ID',
    `score`          INT DEFAULT NULL COMMENT '总分（0-100，完成时写入）',
    `answer_json`    TEXT COMMENT '作答明细 JSON（渐进追加）',
    `result_json`    TEXT COMMENT '测评结果明细 JSON（各主题得分）',
    `duration`       INT DEFAULT NULL COMMENT '用时（秒）',
    `status`         TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0 进行中 / 1 已完成 / 2 已放弃',
    `version`        INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `start_level`    VARCHAR(20) DEFAULT NULL COMMENT '起始难度快照：easy/medium/hard',
    `language`       VARCHAR(20) DEFAULT NULL COMMENT '测评语言快照：java/python/cpp/go/javascript',
    `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`     TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 (0-未删, 1-已删)',
    PRIMARY KEY (`id`),
    KEY `idx_user_status` (`user_id`, `status`),
    KEY `idx_assessment_id` (`assessment_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='测评作答记录表';

-- 5. 用户能力画像表（与 user 1:1）
CREATE TABLE IF NOT EXISTS `user_skill_profile` (
    `id`           BIGINT AUTO_INCREMENT COMMENT '主键ID',
    `user_id`      BIGINT NOT NULL COMMENT '关联用户ID',
    `skills_json`  JSON DEFAULT NULL COMMENT '技能标签与等级数组 JSON',
    `radar_json`   JSON DEFAULT NULL COMMENT '雷达图维度分值 JSON',
    `summary`      TEXT COMMENT 'AI 生成的能力评价摘要',
    `create_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `is_deleted`   TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除 (0-未删, 1-已删)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户能力画像表';

-- ============================================================
-- 幂等列迁移：为已存在的库补充 language 列（CREATE TABLE IF NOT EXISTS 不会修改已有表）
-- ============================================================
SET @col_q := (SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'assessment_question' AND COLUMN_NAME = 'language');
SET @sql_q := IF(@col_q = 0, 'ALTER TABLE `assessment_question` ADD COLUMN `language` VARCHAR(20) NOT NULL DEFAULT ''java'' COMMENT ''题目所属语言'' AFTER `theme_name`', 'SELECT 1');
PREPARE stmt_q FROM @sql_q; EXECUTE stmt_q; DEALLOCATE PREPARE stmt_q;

SET @col_r := (SELECT COUNT(*) FROM information_schema.COLUMNS
               WHERE TABLE_SCHEMA = 'smart_tutor' AND TABLE_NAME = 'assessment_record' AND COLUMN_NAME = 'language');
SET @sql_r := IF(@col_r = 0, 'ALTER TABLE `assessment_record` ADD COLUMN `language` VARCHAR(20) DEFAULT NULL COMMENT ''测评语言快照'' AFTER `start_level`', 'SELECT 1');
PREPARE stmt_r FROM @sql_r; EXECUTE stmt_r; DEALLOCATE PREPARE stmt_r;

-- ============================================================
-- 种子数据
-- ============================================================

-- 试卷种子（1 条初始测评卷）
INSERT IGNORE INTO `assessment` (`id`, `title`, `type`, `total_score`, `duration`, `status`)
VALUES (1, 'Java 核心能力初始测评', 'initial', 100, 45, 1);

-- 题目种子（216 条，固定 id）
-- id 布局：Java 选择题 1-48（8 主题 × 6：easy 2 / medium 2 / hard 2）
--          Java 判断题 49-64（8 主题 × 2，正误各半）
--          Java 简答题 65-72（8 主题 × 1）
--          Python 73-108（4 主题 × 9：选择 6 + 判断 2 + 简答 1）
--          C++ 109-144、Go 145-180、JavaScript 181-216（同上）
INSERT IGNORE INTO `assessment_question`
(`id`,`assessment_id`,`type`,`theme`,`theme_name`,`difficulty`,`stem`,
 `option_a`,`option_b`,`option_c`,`option_d`,`correct_answer`,`reference_keywords`,`analysis`,`knowledge_tag`)
VALUES
-- ============ Java基础 选择题 ============
(1,1,'choice','java-basics','Java基础','easy','Java 中 int 类型的默认值是？',
 '0','null','0.0','未定义','A',NULL,'int 是基本类型，默认值为 0。','java-basics:type'),
(2,1,'choice','java-basics','Java基础','easy','下列哪个是 Java 的基本数据类型？',
 'String','Integer','boolean','ArrayList','C',NULL,'boolean 是基本类型；String 是引用类型，Integer 是包装类，ArrayList 是集合类。','java-basics:type'),
(3,1,'choice','java-basics','Java基础','medium','以下代码输出是什么？ int x = 5; System.out.println(x++ + ++x);',
 '10','11','12','13','C',NULL,'x++ 返回 5 后 x 变为 6；++x 返回 7；5+7=12。','java-basics:operator'),
(4,1,'choice','java-basics','Java基础','medium','关于 == 与 equals() 的说法，正确的是？',
 '== 比较引用地址，equals 比较内容且不能被重写','String 重写了 equals 用于比较内容','== 永远比较内容','equals 默认比较哈希值','B',NULL,'== 比较基本类型的值或引用地址；equals 默认等同 ==；String 重写了 equals 按内容比较。','java-basics:equals'),
(5,1,'choice','java-basics','Java基础','hard','以下代码输出什么？ Integer a = 128, b = 128; System.out.println(a == b);',
 'true','false','编译错误','运行时异常','B',NULL,'Integer 缓存范围 -128~127，128 超出缓存，== 比较的是两个不同对象的引用地址，故为 false。','java-basics:cache'),
(6,1,'choice','java-basics','Java基础','hard','Java 8 中，下列哪个接口可以直接用 Lambda 表达式实现？',
 '有多个抽象方法的接口','函数式接口','抽象类','所有接口','B',NULL,'Lambda 只能实现仅有一个抽象方法的函数式接口（可含 default 方法）。','java-basics:lambda'),

-- ============ 集合 选择题 ============
(7,1,'choice','collection','集合','easy','关于 ArrayList 与 LinkedList 的区别，正确的是？',
 'ArrayList 基于链表','LinkedList 随机访问更快','ArrayList 基于数组，随机访问快','两者都是线程安全的','C',NULL,'ArrayList 基于动态数组，随机访问 O(1)；LinkedList 基于双向链表，增删快。','collection:list'),
(8,1,'choice','collection','集合','easy','下列哪个集合不允许存储重复元素？',
 'ArrayList','HashSet','LinkedList','Vector','B',NULL,'HashSet 基于哈希表，通过 hashCode 与 equals 保证元素唯一。','collection:set'),
(9,1,'choice','collection','集合','medium','关于 HashMap 的 null 键，说法正确的是？',
 '可以，且最多只能有一个 null 键','可以，可以有任意多个 null 键','不可以，会抛异常','编译错误','A',NULL,'HashMap 允许一个 null 键和多个 null 值；Hashtable 不允许 null。','collection:map'),
(10,1,'choice','collection','集合','medium','遍历集合的同时删除元素，下列安全做法是？',
 'for-each 中直接调用 remove','使用 Iterator 的 remove 方法','先 remove 再继续 for-each 遍历','集合遍历时无法删除元素','B',NULL,'for-each 中直接 remove 会抛 ConcurrentModificationException；应使用 Iterator.remove。','collection:iterator'),
(11,1,'choice','collection','集合','hard','JDK 8 中 HashMap 链表树化需要同时满足的两个条件是？',
 '链表长度达到 8 且数组容量达到 64','链表长度达到 8 且数组容量达到 16','链表长度达到 6 且数组容量达到 64','链表长度达到 10 且数组容量达到 32','A',NULL,'链表长度 ≥8 且 table 容量 ≥64 时树化为红黑树；低于 6 时退化回链表。','collection:hashmap'),
(12,1,'choice','collection','集合','hard','JDK 8 的 ConcurrentHashMap 相比 Hashtable 的主要优化是？',
 '使用 synchronized 锁住整张表','CAS + 部分桶加锁，减少锁粒度','完全无锁实现','使用读写锁','B',NULL,'JDK8 采用 CAS 与 synchronized 仅锁头节点，锁粒度远小于 Hashtable 的表级锁。','collection:concurrent'),

-- ============ 异常 选择题 ============
(13,1,'choice','exception','异常','easy','NullPointerException 属于哪一类异常？',
 '受检异常（Checked）','运行时异常（RuntimeException）','Error','编译错误','B',NULL,'NullPointerException 继承 RuntimeException，属于非受检异常。','exception:type'),
(14,1,'choice','exception','异常','easy','关于 finally 块的执行时机，正确的是？',
 '仅方法正常返回时执行','仅发生异常时执行','无论是否异常都会执行（除非 System.exit）','永远不执行','C',NULL,'finally 保证执行，只有 JVM 退出（System.exit）或线程被杀死等极端情况才不执行。','exception:finally'),
(15,1,'choice','exception','异常','medium','以下代码：try { return 1; } finally { System.out.println("f"); } 的输出是？',
 '只输出 1','先输出 f 再返回 1','只输出 f','编译错误','B',NULL,'return 前会先执行 finally 块，所以先打印 f 再返回 1。','exception:finally'),
(16,1,'choice','exception','异常','medium','关于 throw 与 throws 的说法，正确的是？',
 'throw 声明异常，throws 抛出异常','throws 用于方法签名声明可能抛出的异常','二者完全等价','throws 只能用于 main 方法','B',NULL,'throw 抛出异常实例；throws 在方法签名声明可能抛出的异常类型。','exception:throws'),
(17,1,'choice','exception','异常','hard','自定义业务异常类通常应该继承哪个类？',
 'Exception 或 RuntimeException','Error','Throwable 的直接子类','Object','A',NULL,'业务异常一般继承 RuntimeException（非受检）或 Exception（受检），不建议直接继承 Throwable。','exception:custom'),
(18,1,'choice','exception','异常','hard','下列哪种情况下 finally 块不会执行？',
 'try 块中有 return','异常被 catch 捕获','调用 System.exit(0)','抛出了 RuntimeException','C',NULL,'System.exit 会终止 JVM，finally 不会执行；其余情况 finally 都会执行。','exception:finally'),

-- ============ IO 选择题 ============
(19,1,'choice','io','IO','easy','下列哪个类用于按字节读取文件？',
 'FileReader','FileInputStream','BufferedReader','Scanner','B',NULL,'FileInputStream 按字节读取；FileReader/BufferedReader 按字符读取。','io:stream'),
(20,1,'choice','io','IO','easy','读取包含中文的文本文件，应优先使用？',
 'FileInputStream','DataInputStream','FileReader 或 InputStreamReader','ObjectInputStream','C',NULL,'字符流内部处理编码，适合文本文件；字节流读取中文需手动解码。','io:stream'),
(21,1,'choice','io','IO','medium','BufferedInputStream 的主要作用是？',
 '通过缓冲减少底层 IO 次数，提升性能','改变文件编码','使流线程安全','压缩数据','A',NULL,'缓冲流在内存中缓存数据，减少磁盘 IO 次数，从而提升读写性能。','io:buffer'),
(22,1,'choice','io','IO','medium','Java NIO 相比传统 IO 的核心特点是？',
 '基于 Buffer 缓冲区和 Channel 通道模型','只能同步阻塞','不支持文件操作','只能单线程使用','A',NULL,'NIO 面向缓冲区与通道，支持非阻塞与 Selector 多路复用。','io:nio'),
(23,1,'choice','io','IO','hard','try-with-resources 中资源类必须实现哪个接口？',
 'Closeable 或 AutoCloseable','Serializable','Cloneable','Comparable','A',NULL,'try-with-resources 要求资源实现 AutoCloseable（或其子接口 Closeable），结束时自动 close。','io:tryresources'),
(24,1,'choice','io','IO','hard','关于 Java 对象序列化，说法错误的是？',
 '需要实现 Serializable 接口','transient 字段不参与序列化','static 字段会参与序列化','serialVersionUID 用于版本校验','C',NULL,'static 字段属于类而不属于对象，不参与序列化。','io:serialize'),

-- ============ 并发 选择题 ============
(25,1,'choice','concurrency','并发','easy','创建并启动线程的正确方式是？',
 'new Thread().start()','继承 Thread 或实现 Runnable，然后调用 start()','调用 run() 方法启动线程','new Runnable() 即可启动','B',NULL,'直接调用 run() 只是普通方法调用；必须通过 start() 启动线程。','concurrency:thread'),
(26,1,'choice','concurrency','并发','easy','synchronized 关键字的作用是？',
 '保证同一时刻只有一个线程进入同步块','提升程序运行速度','只能修饰方法','只能修饰代码块','A',NULL,'synchronized 提供互斥同步，同一时刻仅一个线程可持有锁。','concurrency:sync'),
(27,1,'choice','concurrency','并发','medium','volatile 关键字的作用是？',
 '保证可见性并禁止指令重排序','保证复合操作的原子性','使所有代码线程安全','完全等同于 synchronized','A',NULL,'volatile 保证可见性与有序性，但不保证原子性（如 i++）。','concurrency:volatile'),
(28,1,'choice','concurrency','并发','medium','下列哪个不是 ThreadPoolExecutor 的核心参数？',
 'corePoolSize','maximumPoolSize','keepAliveTime','threadPriority','D',NULL,'核心参数包括 corePoolSize/maximumPoolSize/keepAliveTime/workQueue/threadFactory/handler。','concurrency:pool'),
(29,1,'choice','concurrency','并发','hard','CAS（Compare And Swap）的核心思想是？',
 '比较并交换，无锁的乐观并发策略','加悲观锁','复制数据后合并','串行执行任务','A',NULL,'CAS 通过比较内存值与预期值是否一致来决定是否更新，是无锁乐观策略。','concurrency:cas'),
(30,1,'choice','concurrency','并发','hard','下列哪个不属于死锁产生的必要条件？',
 '互斥条件','请求与保持条件','循环等待条件','优先级抢占条件','D',NULL,'死锁四条件：互斥、请求与保持、不可剥夺、循环等待；优先级抢占不属于。','concurrency:deadlock'),

-- ============ JVM 选择题 ============
(31,1,'choice','jvm','JVM','easy','JVM 内存区域中，对象实例存放在哪里？',
 '堆（Heap）','虚拟机栈（Stack）','方法区','程序计数器','A',NULL,'所有对象实例（包括数组）都在堆上分配。','jvm:memory'),
(32,1,'choice','jvm','JVM','easy','下列哪个内存区域是线程私有的？',
 '堆','方法区','虚拟机栈','元空间','C',NULL,'虚拟机栈、本地方法栈、程序计数器线程私有；堆与方法区线程共享。','jvm:memory'),
(33,1,'choice','jvm','JVM','medium','垃圾回收（GC）主要回收哪块内存？',
 '堆内存','虚拟机栈','程序计数器','寄存器','A',NULL,'GC 主要针对堆内存中的无用对象；栈随方法结束自动释放。','jvm:gc'),
(34,1,'choice','jvm','JVM','medium','下列哪个不是常见的垃圾回收算法？',
 '标记-清除','复制算法','标记-整理','冒泡回收','D',NULL,'常见 GC 算法：标记-清除、复制、标记-整理、分代收集；没有冒泡回收。','jvm:gc'),
(35,1,'choice','jvm','JVM','hard','新生代通常采用哪种垃圾回收算法？',
 '标记-整理','复制算法','仅引用计数','分代不重要，随便用','B',NULL,'新生代对象朝生夕死，采用复制算法（Eden 与两个 Survivor 区）。','jvm:gc'),
(36,1,'choice','jvm','JVM','hard','下列哪个 JVM 参数用于设置堆初始大小？',
 '-Xms','-Xmx','-Xss','-XX:MetaspaceSize','A',NULL,'-Xms 初始堆大小、-Xmx 最大堆大小、-Xss 线程栈大小。','jvm:param'),

-- ============ MySQL 选择题 ============
(37,1,'choice','mysql','MySQL','easy','MySQL 查询结果去重使用哪个关键字？',
 'DISTINCT','UNIQUE','GROUP BY','ORDER BY','A',NULL,'SELECT DISTINCT 去重；UNIQUE 是约束，GROUP BY 分组，ORDER BY 排序。','mysql:query'),
(38,1,'choice','mysql','MySQL','easy','创建表时保证某列值不重复，应使用？',
 'PRIMARY KEY','UNIQUE 约束','FOREIGN KEY','INDEX','B',NULL,'UNIQUE 约束保证列值唯一（可为 null，多个 null 允许）。','mysql:constraint'),
(39,1,'choice','mysql','MySQL','medium','InnoDB 存储引擎的默认事务隔离级别是？',
 '读未提交','读已提交','可重复读（REPEATABLE READ）','串行化','C',NULL,'InnoDB 默认隔离级别为可重复读，通过 MVCC 实现。','mysql:transaction'),
(40,1,'choice','mysql','MySQL','medium','索引的最左前缀原则适用于？',
 '联合索引','主键索引','全文索引','唯一索引','A',NULL,'联合索引按列顺序生效，查询须从最左列开始才能命中。','mysql:index'),
(41,1,'choice','mysql','MySQL','hard','事务 ACID 特性中，字母 I 代表什么？',
 'Isolation 隔离性','Integrity 完整性','Index 索引','Idempotent 幂等','A',NULL,'ACID = 原子性 Atomicity、一致性 Consistency、隔离性 Isolation、持久性 Durability。','mysql:acid'),
(42,1,'choice','mysql','MySQL','hard','定位慢查询并优化的第一步通常是？',
 '使用 EXPLAIN 分析执行计划','盲目增加更多索引','删除部分数据','直接更换数据库','A',NULL,'EXPLAIN 可查看访问类型/是否走索引/扫描行数，是慢查询分析的第一步。','mysql:optimize'),

-- ============ Spring 选择题 ============
(43,1,'choice','spring','Spring','easy','Spring 框架的核心容器模块是？',
 'Spring MVC','IoC 容器（BeanFactory / ApplicationContext）','Spring Security','MyBatis','B',NULL,'IoC 容器是 Spring 的核心，负责 Bean 的创建、装配与生命周期管理。','spring:ioc'),
(44,1,'choice','spring','Spring','easy','@Autowired 注解的作用是？',
 '按类型自动注入依赖 Bean','声明组件','配置请求映射','定义切面','A',NULL,'@Autowired 按类型自动装配依赖；声明组件用 @Component，映射用 @RequestMapping，切面用 @Aspect。','spring:ioc'),
(45,1,'choice','spring','Spring','medium','Spring Bean 的默认作用域是？',
 'prototype','singleton','request','session','B',NULL,'默认单例 singleton；prototype 每次获取新实例；request/session 用于 Web 环境。','spring:bean'),
(46,1,'choice','spring','Spring','medium','下列哪个不是 Spring AOP 的通知类型？',
 '@Before','@After','@Around','@Inject','D',NULL,'AOP 通知类型：@Before/@After/@Around/@AfterReturning/@AfterThrowing；@Inject 是依赖注入注解。','spring:aop'),
(47,1,'choice','spring','Spring','hard','Spring 声明式事务默认在哪种异常下回滚？',
 'RuntimeException 和 Error','所有异常（含受检异常）','仅受检异常','仅 SQLException','A',NULL,'默认对 RuntimeException 与 Error 回滚；受检异常需 rollbackFor 显式指定。','spring:transaction'),
(48,1,'choice','spring','Spring','hard','Bean 初始化完成时的回调接口是？',
 'InitializingBean','DisposableBean','BeanPostProcessor','BeanFactory','A',NULL,'InitializingBean.afterPropertiesSet 在属性设置完成后回调；DisposableBean 用于销毁。','spring:bean'),

-- ============ 判断题（每主题 2 条，正误各半） ============
(49,1,'judge','java-basics','Java基础','medium','Java 是跨平台语言，一次编译的字节码可以在不同平台的 JVM 上运行。',
 NULL,NULL,NULL,NULL,'T',NULL,'字节码与 JVM 分离，实现 Write Once Run Anywhere。','java-basics:jvm'),
(50,1,'judge','java-basics','Java基础','medium','String 是 Java 的基本数据类型。',
 NULL,NULL,NULL,NULL,'F',NULL,'String 是 java.lang 包下的引用类型（final 类）。','java-basics:string'),
(51,1,'judge','collection','集合','medium','ArrayList 是线程安全的集合类。',
 NULL,NULL,NULL,NULL,'F',NULL,'ArrayList 非线程安全；线程安全可用 Vector 或 Collections.synchronizedList、CopyOnWriteArrayList。','collection:list'),
(52,1,'judge','collection','集合','medium','HashMap 允许一个 null 键和多个 null 值。',
 NULL,NULL,NULL,NULL,'T',NULL,'HashMap 允许 null 键（最多一个）与 null 值；Hashtable 不允许。','collection:map'),
(53,1,'judge','exception','异常','medium','try-catch-finally 中，finally 块一定会在方法返回前执行（除非 JVM 退出）。',
 NULL,NULL,NULL,NULL,'T',NULL,'finally 保证执行；仅 System.exit 等终止 JVM 的情况例外。','exception:finally'),
(54,1,'judge','exception','异常','medium','Java 中所有异常都必须显式捕获或在方法上声明。',
 NULL,NULL,NULL,NULL,'F',NULL,'仅受检异常需要显式处理；运行时异常（RuntimeException）可不处理。','exception:type'),
(55,1,'judge','io','IO','medium','FileReader 是按字节读取文件的流。',
 NULL,NULL,NULL,NULL,'F',NULL,'FileReader 是字符流，按字符读取；按字节读取用 FileInputStream。','io:stream'),
(56,1,'judge','io','IO','medium','Java NIO 基于 Buffer（缓冲区）和 Channel（通道）模型。',
 NULL,NULL,NULL,NULL,'T',NULL,'NIO 三大核心：Buffer、Channel、Selector。','io:nio'),
(57,1,'judge','concurrency','并发','medium','synchronized 既可以修饰方法，也可以修饰代码块。',
 NULL,NULL,NULL,NULL,'T',NULL,'两种用法均可，修饰代码块时可指定锁对象。','concurrency:sync'),
(58,1,'judge','concurrency','并发','medium','volatile 关键字可以保证 i++ 操作的原子性。',
 NULL,NULL,NULL,NULL,'F',NULL,'i++ 是读-改-写复合操作，volatile 只保证可见性不保证原子性，需 synchronized 或 AtomicInteger。','concurrency:volatile'),
(59,1,'judge','jvm','JVM','medium','Java 对象实例分配在堆内存中。',
 NULL,NULL,NULL,NULL,'T',NULL,'对象实例在堆上分配；引用变量存放在栈中。','jvm:memory'),
(60,1,'judge','jvm','JVM','medium','虚拟机栈是线程共享的内存区域。',
 NULL,NULL,NULL,NULL,'F',NULL,'虚拟机栈线程私有；堆和方法区线程共享。','jvm:memory'),
(61,1,'judge','mysql','MySQL','medium','InnoDB 存储引擎支持事务和外键约束。',
 NULL,NULL,NULL,NULL,'T',NULL,'InnoDB 支持事务、行级锁与外键，是 MySQL 默认引擎。','mysql:engine'),
(62,1,'judge','mysql','MySQL','medium','MySQL 5.5 之后的默认存储引擎是 MyISAM。',
 NULL,NULL,NULL,NULL,'F',NULL,'5.5 之后默认引擎是 InnoDB。','mysql:engine'),
(63,1,'judge','spring','Spring','medium','Spring IoC 容器负责管理 Bean 的创建与生命周期。',
 NULL,NULL,NULL,NULL,'T',NULL,'IoC 容器管理 Bean 的实例化、装配与销毁全生命周期。','spring:ioc'),
(64,1,'judge','spring','Spring','medium','Spring Boot 完全不支持使用 XML 进行配置。',
 NULL,NULL,NULL,NULL,'F',NULL,'Spring Boot 支持 XML 配置（@ImportResource），只是推荐注解配置。','spring:config'),

-- ============ 简答题（每主题 1 条，reference_keywords 与参考答案要点对应） ============
(65,1,'short_answer','java-basics','Java基础','medium','简述 == 与 equals() 方法的区别。',
 NULL,NULL,NULL,NULL,
 '== 比较基本类型的值或对象的引用地址；equals 默认实现等同 ==；String 等类重写了 equals 用于比较对象内容。',
 '引用地址;重写;内容;基本类型','考查对值比较与引用比较的理解。','java-basics:equals'),
(66,1,'short_answer','collection','集合','medium','简述 ArrayList 与 LinkedList 的区别及各自适用场景。',
 NULL,NULL,NULL,NULL,
 'ArrayList 基于动态数组，随机访问快，增删中间元素慢；LinkedList 基于双向链表，头尾增删快，随机访问慢。',
 '数组;链表;随机访问;增删','考查对两种 List 底层结构的理解。','collection:list'),
(67,1,'short_answer','exception','异常','medium','简述 Java 异常体系的结构。',
 NULL,NULL,NULL,NULL,
 'Throwable 分为 Error 和 Exception；Exception 分为受检异常和运行时异常；受检异常必须显式处理，运行时异常可不处理。',
 'Throwable;Error;受检;运行时','考查对异常体系整体结构的把握。','exception:type'),
(68,1,'short_answer','io','IO','medium','简述字节流与字符流的区别及适用场景。',
 NULL,NULL,NULL,NULL,
 '字节流按字节读写，适用于所有文件类型；字符流按字符读写，内部处理编码，适用于文本文件。',
 '字节;字符;编码;文本','考查对流分类与编码处理的理解。','io:stream'),
(69,1,'short_answer','concurrency','并发','medium','简述 synchronized 与 ReentrantLock 的主要区别。',
 NULL,NULL,NULL,NULL,
 'synchronized 是 JVM 内置锁，自动加锁释放，不可中断；ReentrantLock 是 API 级锁，需手动释放，支持公平锁、可中断和 tryLock。',
 '自动释放;手动释放;公平锁;可中断','考查对两种锁机制差异的理解。','concurrency:lock'),
(70,1,'short_answer','jvm','JVM','medium','简述 JVM 堆的分代结构及各区域用途。',
 NULL,NULL,NULL,NULL,
 '堆分为新生代和老年代；新生代含 Eden 和两个 Survivor 区，存放新对象，采用复制算法；老年代存放长期存活对象，采用标记-整理或标记-清除算法。',
 '新生代;老年代;Eden;复制','考查对分代收集模型的理解。','jvm:gc'),
(71,1,'short_answer','mysql','MySQL','medium','简述 InnoDB 与 MyISAM 存储引擎的主要区别。',
 NULL,NULL,NULL,NULL,
 'InnoDB 支持事务、行级锁和外键，崩溃恢复能力强，是默认引擎；MyISAM 不支持事务和外键，使用表级锁，适合只读场景。',
 '事务;行级锁;外键;表级锁','考查对两大存储引擎特性的理解。','mysql:engine'),
(72,1,'short_answer','spring','Spring','medium','简述 Spring IoC 与 DI 的概念及二者关系。',
 NULL,NULL,NULL,NULL,
 'IoC 控制反转，将对象的创建与依赖管理交给容器；DI 依赖注入是 IoC 的实现方式，通过构造器、setter 或字段注入依赖。',
 '控制反转;容器;依赖注入;构造器','考查对 Spring 核心思想的理解。','spring:ioc');

-- ============================================================
-- Python（id 73-108，4 主题 × 9 题）
-- ============================================================
INSERT IGNORE INTO `assessment_question`
(`id`,`assessment_id`,`type`,`theme`,`theme_name`,`language`,`difficulty`,`stem`,
 `option_a`,`option_b`,`option_c`,`option_d`,`correct_answer`,`reference_keywords`,`analysis`,`knowledge_tag`)
VALUES
-- ---- python-basics 基础语法 (73-81) ----
(73,1,'choice','python-basics','基础语法','python','easy','Python 中定义变量需要使用哪个关键字？',
 'var','无需关键字，直接赋值','let','const','B',NULL,'Python 是动态类型语言，变量通过赋值直接创建。','python:basics'),
(74,1,'choice','python-basics','基础语法','python','easy','Python 中单行注释使用什么符号？',
 '//','<!-- -->','#','/* */','C',NULL,'Python 单行注释用 #，多行注释用三引号。','python:basics'),
(75,1,'choice','python-basics','基础语法','python','medium','print(type(3.14)) 的输出是？',
 '<class ''int''>','<class ''float''>','<class ''double''>','<class ''str''>','B',NULL,'3.14 是浮点数字面量，类型为 float。','python:type'),
(76,1,'choice','python-basics','基础语法','python','medium','f"1+2={1+2}" 的输出是？',
 '1+2=1+2','1+2=3','报错','1+2={1+2}','B',NULL,'f-string 会把大括号内的表达式求值后替换。','python:string'),
(77,1,'choice','python-basics','基础语法','python','hard','下列哪个是 Python 的不可变类型？',
 'list','dict','tuple','set','C',NULL,'tuple 不可变；list/dict/set 均可变。','python:type'),
(78,1,'choice','python-basics','基础语法','python','hard','关于 is 与 == 的说法，正确的是？',
 'is 比较值是否相等','== 比较对象身份是否相同','is 比较对象身份，== 比较值','两者完全等价','C',NULL,'is 比较身份（id），== 比较值（__eq__）。','python:operator'),
(79,1,'judge','python-basics','基础语法','python','medium','Python 是解释型语言，代码逐行解释执行。',
 NULL,NULL,NULL,NULL,'T',NULL,'Python 通过解释器执行字节码，属于解释型语言。','python:basics'),
(80,1,'judge','python-basics','基础语法','python','medium','Python 变量在使用前必须先声明类型。',
 NULL,NULL,NULL,NULL,'F',NULL,'Python 是动态类型语言，变量无需声明类型。','python:basics'),
(81,1,'short_answer','python-basics','基础语法','python','medium','简述 Python 中可变类型与不可变类型的区别，并各举一例。',
 NULL,NULL,NULL,NULL,
 '可变类型内容可修改，如 list、dict；不可变类型内容不可修改，如 int、str、tuple。修改不可变对象会创建新对象。',
 '可变;不可变;列表;元组','考查对 Python 类型可变性的理解。','python:type'),

-- ---- python-container 内置类型与容器 (82-90) ----
(82,1,'choice','python-container','内置类型与容器','python','easy','下列哪个是有序且可变的序列类型？',
 'tuple','list','set','frozenset','B',NULL,'list 有序可变；tuple 有序不可变；set 无序。','python:list'),
(83,1,'choice','python-container','内置类型与容器','python','easy','从字典 d 中安全取值（键不存在返回 None），应使用？',
 'd[0]','d[''key'']','d.get(''key'')','d.value(''key'')','C',NULL,'get 在键不存在时返回默认值 None，不会抛 KeyError。','python:dict'),
(84,1,'choice','python-container','内置类型与容器','python','medium','[1,2,3,4][1:3] 的结果是？',
 '[1,2]','[2,3]','[2,3,4]','[1,2,3]','B',NULL,'切片左闭右开，取下标 1、2 的元素。','python:slice'),
(85,1,'choice','python-container','内置类型与容器','python','medium','关于 set 集合，说法正确的是？',
 '元素有序排列','允许重复元素','元素唯一且无序','可用下标访问元素','C',NULL,'set 元素唯一、无序，不可下标访问。','python:set'),
(86,1,'choice','python-container','内置类型与容器','python','hard','[x*x for x in range(3)] 的结果是？',
 '[0,1,4]','[1,4,9]','[0,1,2]','报错','A',NULL,'range(3) 为 0/1/2，平方后为 0/1/4。','python:comprehension'),
(87,1,'choice','python-container','内置类型与容器','python','hard','for k, v in d.items() 遍历字典时得到的是？',
 '键','值','(键, 值) 元组对','索引','C',NULL,'items() 返回键值对视图，解包为 (k, v)。','python:dict'),
(88,1,'judge','python-container','内置类型与容器','python','medium','元组 tuple 是不可变类型，创建后内容不能修改。',
 NULL,NULL,NULL,NULL,'T',NULL,'tuple 不可变，但元组内的可变对象（如 list）自身可修改。','python:tuple'),
(89,1,'judge','python-container','内置类型与容器','python','medium','列表和元组都支持 append 方法添加元素。',
 NULL,NULL,NULL,NULL,'F',NULL,'只有 list 有 append；tuple 不可变没有该方法。','python:tuple'),
(90,1,'short_answer','python-container','内置类型与容器','python','medium','简述列表 list 与元组 tuple 的区别及各自适用场景。',
 NULL,NULL,NULL,NULL,
 '列表可变，支持增删改，适合需要动态修改的数据；元组不可变，内存占用小、可作字典键，适合固定数据与函数多返回值。',
 '可变;不可变;动态;字典键','考查对两种序列类型选择的判断。','python:list'),

-- ---- python-function 函数与模块 (91-99) ----
(91,1,'choice','python-function','函数与模块','python','easy','Python 中定义函数使用的关键字是？',
 'class','def','var','import','B',NULL,'def 定义函数；class 定义类；import 导入模块。','python:function'),
(92,1,'choice','python-function','函数与模块','python','easy','import 语句的作用是？',
 '定义新函数','导入模块','定义类','抛出异常','B',NULL,'import 用于导入模块或模块中的对象。','python:module'),
(93,1,'choice','python-function','函数与模块','python','medium','关于默认参数，正确的是？',
 '默认参数可以放在非默认参数之前','默认参数必须放在非默认参数之后','函数不能有默认参数','默认参数只能有一个','B',NULL,'默认参数必须位于非默认参数之后，否则语法错误。','python:function'),
(94,1,'choice','python-function','函数与模块','python','medium','Python 中匿名函数使用的关键字是？',
 'fn','lambda','def','func','B',NULL,'lambda 定义匿名函数，常用于短小回调。','python:lambda'),
(95,1,'choice','python-function','函数与模块','python','hard','函数定义 def f(*args) 中的 *args 表示？',
 '关键字参数','接收任意数量位置参数的元组','默认参数','装饰器','B',NULL,'*args 把多余位置参数打包成元组。','python:function'),
(96,1,'choice','python-function','函数与模块','python','hard','装饰器的本质是？',
 '一个类','接收函数并返回新函数的高阶函数','一个模块','一种异常','B',NULL,'装饰器是接收函数、返回包装后新函数的高阶函数。','python:decorator'),
(97,1,'judge','python-function','函数与模块','python','medium','Python 函数可以同时返回多个值（本质是返回元组）。',
 NULL,NULL,NULL,NULL,'T',NULL,'return a, b 实际返回 (a, b) 元组。','python:function'),
(98,1,'judge','python-function','函数与模块','python','medium','lambda 函数体内可以包含多行循环语句。',
 NULL,NULL,NULL,NULL,'F',NULL,'lambda 只能是单表达式，不能包含语句。','python:lambda'),
(99,1,'short_answer','python-function','函数与模块','python','medium','简述 *args 与 **kwargs 的区别。',
 NULL,NULL,NULL,NULL,
 '*args 接收多余的位置参数，打包为元组；**kwargs 接收多余的关键字参数，打包为字典；两者可同时使用。',
 '位置参数;关键字参数;元组;字典','考查对可变参数机制的理解。','python:function'),

-- ---- python-oop 面向对象与异常 (100-108) ----
(100,1,'choice','python-oop','面向对象与异常','python','easy','Python 中定义类使用的关键字是？',
 'class','def','struct','object','A',NULL,'class 定义类；class 后跟类名。','python:oop'),
(101,1,'choice','python-oop','面向对象与异常','python','easy','__init__ 方法的作用是？',
 '析构对象','初始化实例属性','定义静态方法','定义类变量','B',NULL,'__init__ 在实例创建时自动调用，用于初始化属性。','python:oop'),
(102,1,'choice','python-oop','面向对象与异常','python','medium','类方法中的 self 指代的是？',
 '类本身','当前实例对象','父类','模块','B',NULL,'self 指代调用方法的当前实例对象。','python:oop'),
(103,1,'choice','python-oop','面向对象与异常','python','medium','Python 捕获异常的语法是？',
 'try-catch','try-except','try-finally','catch-except','B',NULL,'Python 用 try-except(-finally) 捕获异常。','python:exception'),
(104,1,'choice','python-oop','面向对象与异常','python','hard','class B(A) 表示？',
 '类 B 继承类 A','类 A 继承类 B','Python 禁止单继承','语法错误','A',NULL,'括号内为父类，B 继承 A 的属性和方法。','python:inherit'),
(105,1,'choice','python-oop','面向对象与异常','python','hard','raise 关键字的作用是？',
 '捕获异常','主动抛出异常','忽略异常','定义异常类','B',NULL,'raise 主动抛出指定异常实例。','python:exception'),
(106,1,'judge','python-oop','面向对象与异常','python','medium','Python 支持多重继承，一个类可以继承多个父类。',
 NULL,NULL,NULL,NULL,'T',NULL,'Python 支持多继承，查找顺序遵循 MRO。','python:inherit'),
(107,1,'judge','python-oop','面向对象与异常','python','medium','except 子句必须指定异常类型才能捕获异常。',
 NULL,NULL,NULL,NULL,'F',NULL,'裸 except 可捕获所有异常，但不推荐使用。','python:exception'),
(108,1,'short_answer','python-oop','面向对象与异常','python','medium','简述 try-except-finally 的执行流程。',
 NULL,NULL,NULL,NULL,
 '先执行 try 块；发生异常时匹配 except 并处理；无论是否异常，finally 块都会执行，常用于释放资源。',
 'try;except;finally;释放资源','考查对异常处理流程的理解。','python:exception');

-- ============================================================
-- C++（id 109-144，4 主题 × 9 题）
-- ============================================================
INSERT IGNORE INTO `assessment_question`
(`id`,`assessment_id`,`type`,`theme`,`theme_name`,`language`,`difficulty`,`stem`,
 `option_a`,`option_b`,`option_c`,`option_d`,`correct_answer`,`reference_keywords`,`analysis`,`knowledge_tag`)
VALUES
-- ---- cpp-basics 基础语法 (109-117) ----
(109,1,'choice','cpp-basics','基础语法','cpp','easy','C++ 中向标准输出打印内容通常使用？',
 'print','cout','System.out.println','echo','B',NULL,'cout 是 C++ 标准输出流对象。','cpp:io'),
(110,1,'choice','cpp-basics','基础语法','cpp','easy','C++ 中 // 开头的注释属于？',
 '多行注释','单行注释','文档注释','预处理指令','B',NULL,'// 为单行注释；/* */ 为多行注释。','cpp:comment'),
(111,1,'choice','cpp-basics','基础语法','cpp','medium','int x = 5; 执行 x++; 后 x 的值是？',
 '5','6','4','报错','B',NULL,'x++ 自增 1，执行后 x 为 6。','cpp:operator'),
(112,1,'choice','cpp-basics','基础语法','cpp','medium','C++ 中定义引用类型使用的符号是？',
 '*','&','#','@','B',NULL,'& 声明引用（别名）；* 声明指针。','cpp:reference'),
(113,1,'choice','cpp-basics','基础语法','cpp','hard','关于 const 变量，正确的是？',
 '初始化之后可以随意修改','定义时必须初始化且之后不可修改','不能作为函数参数','自动成为全局变量','B',NULL,'const 变量定义时必须初始化，此后不可修改。','cpp:const'),
(114,1,'choice','cpp-basics','基础语法','cpp','hard','C++ 中包含头文件使用的预处理指令是？',
 'import','#include','using','#import','B',NULL,'#include 在预处理阶段把头文件内容插入源文件。','cpp:include'),
(115,1,'judge','cpp-basics','基础语法','cpp','medium','C++ 是编译型语言，源代码需要编译成机器码后运行。',
 NULL,NULL,NULL,NULL,'T',NULL,'C++ 经编译、链接生成可执行文件。','cpp:compile'),
(116,1,'judge','cpp-basics','基础语法','cpp','medium','C++ 标准规定 int 类型固定占 2 字节。',
 NULL,NULL,NULL,NULL,'F',NULL,'int 至少 16 位，具体大小由实现决定（通常 4 字节）。','cpp:type'),
(117,1,'short_answer','cpp-basics','基础语法','cpp','medium','简述 C++ 中引用与指针的区别。',
 NULL,NULL,NULL,NULL,
 '引用是变量的别名，定义时必须初始化且不能重新绑定；指针是独立变量，可指向不同对象、可为空，需要解引用使用。',
 '别名;初始化;指针;解引用','考查对引用与指针的理解。','cpp:reference'),

-- ---- cpp-memory 指针与内存 (118-126) ----
(118,1,'choice','cpp-memory','指针与内存','cpp','easy','C++ 中取变量地址使用的运算符是？',
 '*','&','%','@','B',NULL,'& 取地址；* 解引用。','cpp:pointer'),
(119,1,'choice','cpp-memory','指针与内存','cpp','easy','通过指针访问其所指对象使用的运算符是？',
 '&','*','->','.','B',NULL,'* 解引用获取对象本身；-> 通过指针访问成员。','cpp:pointer'),
(120,1,'choice','cpp-memory','指针与内存','cpp','medium','使用 new 动态分配的内存应该用什么释放？',
 'delete','free','自动回收','无需释放','A',NULL,'new 与 delete 配对；malloc 与 free 配对。','cpp:memory'),
(121,1,'choice','cpp-memory','指针与内存','cpp','medium','下列哪个属于空指针的表示方式？',
 '0','nullptr','NULL','以上都可以','D',NULL,'0、NULL、nullptr 均表示空指针，现代 C++ 推荐 nullptr。','cpp:pointer'),
(122,1,'choice','cpp-memory','指针与内存','cpp','hard','内存泄漏是指？',
 '栈空间溢出','动态分配的内存未释放且无法再访问','数组越界访问','野指针被多次释放','B',NULL,'内存泄漏指 new 出的内存失去指针引用而无法释放。','cpp:memory'),
(123,1,'choice','cpp-memory','指针与内存','cpp','hard','智能指针（unique_ptr 等）的主要作用是？',
 '手动管理内存','自动管理动态内存的生命周期','加快运算速度','防止编译错误','B',NULL,'智能指针利用 RAII 自动释放内存，避免泄漏。','cpp:smartptr'),
(124,1,'judge','cpp-memory','指针与内存','cpp','medium','使用 new 分配的内存必须用 delete 释放，否则会造成内存泄漏。',
 NULL,NULL,NULL,NULL,'T',NULL,'new/delete 必须配对使用。','cpp:memory'),
(125,1,'judge','cpp-memory','指针与内存','cpp','medium','指针与引用完全相同，没有任何区别。',
 NULL,NULL,NULL,NULL,'F',NULL,'引用是别名不能为空且不可重绑，指针是变量可为空。','cpp:pointer'),
(126,1,'short_answer','cpp-memory','指针与内存','cpp','medium','简述动态内存分配 new/delete 的使用原则与注意事项。',
 NULL,NULL,NULL,NULL,
 'new 分配的内存必须与 delete 配对释放；释放后指针置 nullptr 防止野指针；避免重复释放；推荐使用智能指针自动管理。',
 'new;delete;野指针;智能指针','考查对动态内存管理的理解。','cpp:memory'),

-- ---- cpp-stl STL (127-135) ----
(127,1,'choice','cpp-stl','STL','cpp','easy','使用 std::vector 需要包含的头文件是？',
 '<vector>','<list>','<array>','<map>','A',NULL,'vector 定义在 <vector> 头文件中。','cpp:stl'),
(128,1,'choice','cpp-stl','STL','cpp','easy','下列哪个是 STL 中的栈适配器？',
 'stack','queue','deque','list','A',NULL,'stack 是后进先出的容器适配器。','cpp:stl'),
(129,1,'choice','cpp-stl','STL','cpp','medium','关于 std::map，说法正确的是？',
 '元素无序存储','键唯一且按序排列的键值对','允许重复键','只能存储整数','B',NULL,'map 是红黑树实现的按键有序、键唯一的关联容器。','cpp:map'),
(130,1,'choice','cpp-stl','STL','cpp','medium','vector 的 push_back 方法作用是？',
 '在头部插入元素','在尾部插入元素','删除尾部元素','随机访问元素','B',NULL,'push_back 在尾部追加元素。','cpp:vector'),
(131,1,'choice','cpp-stl','STL','cpp','hard','迭代器失效最常见的原因是？',
 '修改元素的值','增删元素导致容器重新分配或结构变化','读取元素','比较两个迭代器','B',NULL,'插入删除可能触发内存重分配，使原迭代器失效。','cpp:iterator'),
(132,1,'choice','cpp-stl','STL','cpp','hard','STL 中对区间排序使用的算法是？',
 'std::sort','std::order','std::rank','std::arrange','A',NULL,'std::sort 定义于 <algorithm>，默认升序。','cpp:stl'),
(133,1,'judge','cpp-stl','STL','cpp','medium','vector 支持随机访问，下标访问的时间复杂度为 O(1)。',
 NULL,NULL,NULL,NULL,'T',NULL,'vector 底层是连续数组，下标访问 O(1)。','cpp:vector'),
(134,1,'judge','cpp-stl','STL','cpp','medium','std::set 允许存储重复的元素。',
 NULL,NULL,NULL,NULL,'F',NULL,'set 元素唯一；重复元素用 multiset。','cpp:set'),
(135,1,'short_answer','cpp-stl','STL','cpp','medium','简述 vector 与 list 的区别及各自适用场景。',
 NULL,NULL,NULL,NULL,
 'vector 底层连续数组，随机访问快、尾部增删快，中间增删需移动元素；list 底层双向链表，任意位置增删快，随机访问慢。',
 '数组;链表;随机访问;增删','考查对两种容器底层结构的理解。','cpp:stl'),

-- ---- cpp-oop 类与继承 (136-144) ----
(136,1,'choice','cpp-oop','类与继承','cpp','easy','C++ 类中成员的默认访问权限是？',
 'public','private','protected','无访问限制','B',NULL,'class 默认 private；struct 默认 public。','cpp:oop'),
(137,1,'choice','cpp-oop','类与继承','cpp','easy','关于构造函数，正确的是？',
 '有返回值','与类同名且没有返回值','每个类只能有一个','必须手动调用','B',NULL,'构造函数与类同名、无返回值，创建对象时自动调用，可重载。','cpp:oop'),
(138,1,'choice','cpp-oop','类与继承','cpp','medium','public 继承基类后，基类的 public 成员在派生类中？',
 '变为 private','仍为 public','变为 protected','不可访问','B',NULL,'public 继承保持基类成员的访问级别不变。','cpp:inherit'),
(139,1,'choice','cpp-oop','类与继承','cpp','medium','声明虚函数使用的关键字是？',
 'virtual','abstract','override','interface','A',NULL,'virtual 声明虚函数，支持动态多态。','cpp:polymorphism'),
(140,1,'choice','cpp-oop','类与继承','cpp','hard','C++ 动态多态的实现依赖？',
 '虚函数 + 基类指针或引用调用','对象值传递','宏定义','模板','A',NULL,'通过虚函数表和基类指针/引用实现运行时多态。','cpp:polymorphism'),
(141,1,'choice','cpp-oop','类与继承','cpp','hard','析构函数在什么时候被调用？',
 '对象创建时','对象销毁时','类加载时','需要手动调用','B',NULL,'对象生命周期结束时自动调用析构函数释放资源。','cpp:oop'),
(142,1,'judge','cpp-oop','类与继承','cpp','medium','派生类对象销毁时，先调用派生类析构函数，再调用基类析构函数。',
 NULL,NULL,NULL,NULL,'T',NULL,'析构顺序与构造顺序相反：先派生类后基类。','cpp:inherit'),
(143,1,'judge','cpp-oop','类与继承','cpp','medium','C++ 中所有成员函数默认都是虚函数。',
 NULL,NULL,NULL,NULL,'F',NULL,'C++ 默认非虚（静态绑定），需要 virtual 显式声明。','cpp:polymorphism'),
(144,1,'short_answer','cpp-oop','类与继承','cpp','medium','简述虚函数实现多态的机制。',
 NULL,NULL,NULL,NULL,
 '含虚函数的类有虚函数表（vtable）存储虚函数地址；通过基类指针/引用调用虚函数时，运行时根据对象实际类型查表调用对应实现。',
 '虚函数表;基类指针;运行时;实际类型','考查对动态多态机制的理解。','cpp:polymorphism');

-- ============================================================
-- Go（id 145-180，4 主题 × 9 题）
-- ============================================================
INSERT IGNORE INTO `assessment_question`
(`id`,`assessment_id`,`type`,`theme`,`theme_name`,`language`,`difficulty`,`stem`,
 `option_a`,`option_b`,`option_c`,`option_d`,`correct_answer`,`reference_keywords`,`analysis`,`knowledge_tag`)
VALUES
-- ---- go-basics 基础语法 (145-153) ----
(145,1,'choice','go-basics','基础语法','go','easy','Go 中声明变量的标准关键字是？',
 'var','let','const','dim','A',NULL,'var 声明变量；const 声明常量；:= 为简短声明。','go:basics'),
(146,1,'choice','go-basics','基础语法','go','easy','Go 中变量简短声明使用的符号是？',
 ':=','=','::','=>','A',NULL,':= 同时完成类型推断与赋值，仅用于函数内。','go:basics'),
(147,1,'choice','go-basics','基础语法','go','medium','Go 程序的入口函数是？',
 'main 包中的 func main()','start()','init()','run()','A',NULL,'程序从 main 包的 main 函数开始执行。','go:basics'),
(148,1,'choice','go-basics','基础语法','go','medium','Go 中声明了但未使用的局部变量会导致？',
 '编译警告','编译错误','运行时错误','自动忽略','B',NULL,'Go 编译器强制要求局部变量被使用，否则编译失败。','go:basics'),
(149,1,'choice','go-basics','基础语法','go','hard','Go 语言的类型系统属于？',
 '静态强类型','动态弱类型','无类型','仅支持基本类型','A',NULL,'Go 是编译型静态强类型语言，支持类型推断。','go:type'),
(150,1,'choice','go-basics','基础语法','go','hard','defer 语句的执行时机是？',
 '立即执行','所在函数返回前执行','程序启动时执行','随机执行','B',NULL,'defer 延迟到函数返回前按 LIFO 顺序执行，常用于资源释放。','go:defer'),
(151,1,'judge','go-basics','基础语法','go','medium','Go 是编译型静态类型语言。',
 NULL,NULL,NULL,NULL,'T',NULL,'Go 编译为本地可执行文件，静态类型。','go:basics'),
(152,1,'judge','go-basics','基础语法','go','medium','Go 中所有变量都必须显式写出类型声明。',
 NULL,NULL,NULL,NULL,'F',NULL,'使用 := 或 var 时可依赖类型推断。','go:basics'),
(153,1,'short_answer','go-basics','基础语法','go','medium','简述 := 与 var 声明的区别及适用场景。',
 NULL,NULL,NULL,NULL,
 ':= 简短声明，自动类型推断，只能在函数内使用；var 可显式指定类型，可用于包级别与函数内，适合声明零值变量。',
 '简短声明;类型推断;函数内;包级别','考查对两种声明方式的理解。','go:basics'),

-- ---- go-container 切片与Map (154-162) ----
(154,1,'choice','go-container','切片与Map','go','easy','Go 中声明整数切片的语法是？',
 '[]int','int[]','list<int>','array(int)','A',NULL,'[]T 声明 T 类型切片。','go:slice'),
(155,1,'choice','go-container','切片与Map','go','easy','Go 中声明字符串到整数的 map 的语法是？',
 'map[string]int','{string:int}','dict<string,int>','hash[string]int','A',NULL,'map[K]V 声明键为 K 值为 V 的映射。','go:map'),
(156,1,'choice','go-container','切片与Map','go','medium','内置函数 append 的作用是？',
 '向切片追加元素','删除切片元素','截取切片','排序','A',NULL,'append 追加元素并返回新切片，可能触发扩容。','go:slice'),
(157,1,'choice','go-container','切片与Map','go','medium','从 map 中安全取值的惯用写法是？',
 'value, ok := m[key]','value, err := m[key]','err, value := m[key]','只能 value := m[key]','A',NULL,'双返回值中 ok 表示键是否存在。','go:map'),
(158,1,'choice','go-container','切片与Map','go','hard','Go 切片的底层结构包含？',
 '指向底层数组的指针、len、cap','独立的完整数组','链表节点','平衡树节点','A',NULL,'切片是底层数组的视图：指针 + 长度 + 容量。','go:slice'),
(159,1,'choice','go-container','切片与Map','go','hard','切片的 cap 表示？',
 '当前元素个数','底层数组可用容量','最大索引','内存地址','B',NULL,'cap 是切片底层数组从起始位置到末尾的容量。','go:slice'),
(160,1,'judge','go-container','切片与Map','go','medium','切片是对底层数组的引用，修改切片元素会影响底层数组。',
 NULL,NULL,NULL,NULL,'T',NULL,'切片共享底层数组，修改会互相影响。','go:slice'),
(161,1,'judge','go-container','切片与Map','go','medium','Go 中 map 的遍历顺序是固定的。',
 NULL,NULL,NULL,NULL,'F',NULL,'map 遍历顺序随机，不能依赖顺序。','go:map'),
(162,1,'short_answer','go-container','切片与Map','go','medium','简述 Go 中切片与数组的区别。',
 NULL,NULL,NULL,NULL,
 '数组长度固定且是值类型；切片长度可变，是底层数组的视图（指针+len+cap），作为参数传递时共享底层数组。',
 '长度固定;长度可变;底层数组;值类型','考查对切片与数组的理解。','go:slice'),

-- ---- go-interface 接口与错误处理 (163-171) ----
(163,1,'choice','go-interface','接口与错误处理','go','easy','Go 中定义接口使用的关键字是？',
 'interface','class','trait','abstract','A',NULL,'type X interface { ... } 定义接口。','go:interface'),
(164,1,'choice','go-interface','接口与错误处理','go','easy','Go 中表示错误的内置接口类型是？',
 'error','exception','throw','errno','A',NULL,'error 接口只有 Error() string 一个方法。','go:error'),
(165,1,'choice','go-interface','接口与错误处理','go','medium','Go 中类型实现接口的方式是？',
 '隐式实现（实现全部方法即实现接口）','显式 implements 声明','通过继承','通过泛型','A',NULL,'Go 接口是隐式实现：方法集匹配即实现，无需声明。','go:interface'),
(166,1,'choice','go-interface','接口与错误处理','go','medium','Go 中处理错误的惯用方式是？',
 '返回 error 并由调用方检查','try-catch 捕获','抛出异常','直接忽略','A',NULL,'Go 习惯将 error 作为返回值逐层传递检查。','go:error'),
(167,1,'choice','go-interface','接口与错误处理','go','hard','空接口 interface{} 可以？',
 '接受任意类型的值','只接受 int 类型','只接受指针类型','不能使用','A',NULL,'空接口没有方法约束，任何类型都实现了它。','go:interface'),
(168,1,'choice','go-interface','接口与错误处理','go','hard','Go 中类型断言的语法是？',
 'x.(T)','(T)x','x as T','cast(x, T)','A',NULL,'x.(T) 断言 x 为类型 T，可用双返回值避免 panic。','go:assert'),
(169,1,'judge','go-interface','接口与错误处理','go','medium','Go 中错误通过函数返回值传递，而不是异常机制。',
 NULL,NULL,NULL,NULL,'T',NULL,'Go 没有 try-catch，错误作为返回值处理。','go:error'),
(170,1,'judge','go-interface','接口与错误处理','go','medium','Go 语言提供了 try-catch 异常处理机制。',
 NULL,NULL,NULL,NULL,'F',NULL,'Go 无异常机制，用 error 返回值与 panic/recover。','go:error'),
(171,1,'short_answer','go-interface','接口与错误处理','go','medium','简述 Go 语言错误处理的惯用模式。',
 NULL,NULL,NULL,NULL,
 '函数返回 (result, error)；调用方检查 err 是否为 nil，非 nil 则处理或向上返回；用 errors.New/fmt.Errorf 创建错误。',
 '返回值;检查;errors.New;向上返回','考查对 Go 错误处理习惯的理解。','go:error'),

-- ---- go-concurrency Goroutine并发 (172-180) ----
(172,1,'choice','go-concurrency','Goroutine并发','go','easy','Go 中启动一个 goroutine 使用的关键字是？',
 'go','async','spawn','thread','A',NULL,'go 关键字启动轻量级并发执行单元 goroutine。','go:goroutine'),
(173,1,'choice','go-concurrency','Goroutine并发','go','easy','Go 中用于 goroutine 间通信的通道类型是？',
 'chan','pipe','queue','socket','A',NULL,'chan 是 Go 内置通道类型，用于并发通信。','go:channel'),
(174,1,'choice','go-concurrency','Goroutine并发','go','medium','向通道 ch 发送值 v 并接收值的写法是？',
 'ch <- v 与 <-ch','ch <- v 与 ch -> v','v <- ch 与 <-ch','send(ch, v)','B',NULL,'ch <- v 发送；<-ch 接收。','go:channel'),
(175,1,'choice','go-concurrency','Goroutine并发','go','medium','sync 包中 Mutex 的作用是？',
 '互斥锁，保护临界区','读写文件','网络通信','定时器','A',NULL,'Mutex 保证同一时刻只有一个 goroutine 进入临界区。','go:mutex'),
(176,1,'choice','go-concurrency','Goroutine并发','go','hard','无缓冲 channel 的特性是？',
 '同步的：发送必须等接收，接收必须等发送','异步的，可以无限缓存','自动扩容','只能关闭不能发送','A',NULL,'无缓冲通道收发成对发生，天然同步。','go:channel'),
(177,1,'choice','go-concurrency','Goroutine并发','go','hard','select 语句的作用是？',
 '多路复用多个 channel 操作','选择数据类型','排序','类型转换','A',NULL,'select 监听多个通道，哪个就绪执行哪个分支。','go:select'),
(178,1,'judge','go-concurrency','Goroutine并发','go','medium','goroutine 是 Go 的轻量级并发执行单元，比线程开销小。',
 NULL,NULL,NULL,NULL,'T',NULL,'goroutine 由运行时调度，栈可动态伸缩，开销远小于系统线程。','go:goroutine'),
(179,1,'judge','go-concurrency','Goroutine并发','go','medium','channel 可以无限发送数据而无需接收或缓冲。',
 NULL,NULL,NULL,NULL,'F',NULL,'无缓冲通道发送会阻塞直到有接收者；有缓冲通道满后同样阻塞。','go:channel'),
(180,1,'short_answer','go-concurrency','Goroutine并发','go','medium','简述 goroutine 与线程的区别及 channel 的用途。',
 NULL,NULL,NULL,NULL,
 'goroutine 由 Go 运行时调度，轻量、栈动态增长，可大量创建；channel 用于 goroutine 间安全传递数据，通过通信共享内存。',
 '轻量;运行时调度;通道;共享内存','考查对 Go 并发模型的理解。','go:goroutine');

-- ============================================================
-- JavaScript（id 181-216，4 主题 × 9 题）
-- ============================================================
INSERT IGNORE INTO `assessment_question`
(`id`,`assessment_id`,`type`,`theme`,`theme_name`,`language`,`difficulty`,`stem`,
 `option_a`,`option_b`,`option_c`,`option_d`,`correct_answer`,`reference_keywords`,`analysis`,`knowledge_tag`)
VALUES
-- ---- js-basics 基础语法 (181-189) ----
(181,1,'choice','js-basics','基础语法','javascript','easy','现代 JavaScript 中声明变量的推荐关键字是？',
 'let/const','仅 var','dim','int','A',NULL,'ES6 起推荐 let/const，作用域更清晰。','js:basics'),
(182,1,'choice','js-basics','基础语法','javascript','easy','JavaScript 的单行注释符号是？',
 '//','#','<!-- -->','--','A',NULL,'// 单行注释；/* */ 多行注释。','js:comment'),
(183,1,'choice','js-basics','基础语法','javascript','medium','typeof null 的结果是？',
 '"null"','"object"','"undefined"','"string"','B',NULL,'历史遗留问题：typeof null 返回 "object"。','js:type'),
(184,1,'choice','js-basics','基础语法','javascript','medium','"1" + 1 的运算结果是？',
 '2','"11"','报错','NaN','B',NULL,'+ 遇到字符串时执行字符串拼接。','js:operator'),
(185,1,'choice','js-basics','基础语法','javascript','hard','== 与 === 的区别是？',
 '完全相同','=== 比较时不做类型转换','== 比较引用','没有区别','B',NULL,'=== 严格相等，类型不同直接不等；== 会隐式类型转换。','js:operator'),
(186,1,'choice','js-basics','基础语法','javascript','hard','变量提升（Hoisting）是指？',
 'var 声明的变量声明被提升到作用域顶部','常量被提升','函数不能被提升','赋值操作被提升','A',NULL,'var 声明提升，赋值不提升；函数声明整体提升。','js:hoisting'),
(187,1,'judge','js-basics','基础语法','javascript','medium','JavaScript 是解释执行的脚本语言。',
 NULL,NULL,NULL,NULL,'T',NULL,'JS 由引擎解释执行（含 JIT），无需编译。','js:basics'),
(188,1,'judge','js-basics','基础语法','javascript','medium','JavaScript 只能在浏览器中运行。',
 NULL,NULL,NULL,NULL,'F',NULL,'Node.js 等运行时让 JS 可以在服务端运行。','js:runtime'),
(189,1,'short_answer','js-basics','基础语法','javascript','medium','简述 let、const、var 三种声明方式的区别。',
 NULL,NULL,NULL,NULL,
 'var 函数作用域且声明提升，可重复声明；let 块级作用域不可重复声明；const 块级作用域声明常量，必须初始化且不可重新赋值。',
 '函数作用域;块级作用域;提升;常量','考查对三种变量声明的理解。','js:basics'),

-- ---- js-function 函数与作用域 (190-198) ----
(190,1,'choice','js-function','函数与作用域','javascript','easy','JavaScript 中箭头函数的符号是？',
 '=>','->','::','==','A',NULL,'(a, b) => a + b 是箭头函数。','js:function'),
(191,1,'choice','js-function','函数与作用域','javascript','easy','JavaScript 声明函数使用的关键字是？',
 'function','def','fn','func','A',NULL,'function 关键字声明普通函数。','js:function'),
(192,1,'choice','js-function','函数与作用域','javascript','medium','闭包是指？',
 '函数可以访问其定义时外部作用域的变量','函数的递归调用','异步回调','立即执行的函数','A',NULL,'闭包 = 函数 + 其词法作用域，可记住外部变量。','js:closure'),
(193,1,'choice','js-function','函数与作用域','javascript','medium','定义默认参数的写法是？',
 'function f(a = 1) {}','function f(a := 1) {}','function f(a => 1) {}','JS 不支持默认参数','A',NULL,'ES6 支持在参数列表直接写默认值。','js:function'),
(194,1,'choice','js-function','函数与作用域','javascript','hard','JavaScript 变量查找的作用域链方向是？',
 '由内向外逐层查找','由外向内查找','只在全局查找','随机查找','A',NULL,'作用域链从当前作用域向外层逐级查找变量。','js:scope'),
(195,1,'choice','js-function','函数与作用域','javascript','hard','IIFE 是指？',
 '立即执行函数表达式','箭头函数','生成器函数','类','A',NULL,'IIFE 定义后立即执行，常用于隔离作用域。','js:function'),
(196,1,'judge','js-function','函数与作用域','javascript','medium','闭包可以让函数记住并访问其定义时的词法作用域。',
 NULL,NULL,NULL,NULL,'T',NULL,'闭包保留外部变量引用，即使外部函数已返回。','js:closure'),
(197,1,'judge','js-function','函数与作用域','javascript','medium','箭头函数拥有自己的 this 绑定，且可以被 call/apply 改变。',
 NULL,NULL,NULL,NULL,'F',NULL,'箭头函数没有自己的 this，this 继承自外层作用域且不可改变。','js:function'),
(198,1,'short_answer','js-function','函数与作用域','javascript','medium','简述闭包的概念及其常见用途。',
 NULL,NULL,NULL,NULL,
 '闭包是函数与其词法作用域的组合，可访问外部函数变量；常用于封装私有变量、柯里化、防抖节流、回调保留上下文。',
 '词法作用域;私有变量;防抖;回调','考查对闭包机制与应用的理解。','js:closure'),

-- ---- js-prototype 原型与对象 (199-207) ----
(199,1,'choice','js-prototype','原型与对象','javascript','easy','JavaScript 中创建对象字面量的写法是？',
 '{}','[]','()','<>','A',NULL,'{} 直接创建对象字面量。','js:object'),
(200,1,'choice','js-prototype','原型与对象','javascript','easy','访问对象属性的正确写法是？',
 'obj.key','obj->key','obj::key','obj@key','A',NULL,'点号或方括号 obj[''key''] 访问属性。','js:object'),
(201,1,'choice','js-prototype','原型与对象','javascript','medium','原型链的作用是？',
 '实现属性与方法的继承查找','类型检查','垃圾回收','事件循环','A',NULL,'属性查找沿原型链逐级向上，实现继承。','js:prototype'),
(202,1,'choice','js-prototype','原型与对象','javascript','medium','Object.create(proto) 的作用是？',
 '以 proto 为原型创建新对象','深拷贝对象','序列化对象','冻结对象','A',NULL,'Object.create 创建指定原型的新对象。','js:prototype'),
(203,1,'choice','js-prototype','原型与对象','javascript','hard','ES6 中定义类的关键字是？',
 'class','struct','interface','type','A',NULL,'class 是原型继承的语法糖。','js:class'),
(204,1,'choice','js-prototype','原型与对象','javascript','hard','instanceof 运算符判断的是？',
 '构造函数的 prototype 是否出现在对象的原型链上','两个值是否相等','类型是否相同','引用是否相同','A',NULL,'instanceof 沿原型链检查构造函数的 prototype。','js:prototype'),
(205,1,'judge','js-prototype','原型与对象','javascript','medium','普通函数默认都有 prototype 属性。',
 NULL,NULL,NULL,NULL,'T',NULL,'普通函数自带 prototype 对象；箭头函数没有。','js:prototype'),
(206,1,'judge','js-prototype','原型与对象','javascript','medium','所有对象都直接拥有 hasOwnProperty 方法。',
 NULL,NULL,NULL,NULL,'F',NULL,'hasOwnProperty 来自 Object.prototype，Object.create(null) 创建的对象就没有。','js:prototype'),
(207,1,'short_answer','js-prototype','原型与对象','javascript','medium','简述 JavaScript 原型链的属性查找机制。',
 NULL,NULL,NULL,NULL,
 '访问属性时先在对象自身查找；找不到则沿 __proto__ 指向的原型对象逐级向上查找，直到 Object.prototype，最终找不到返回 undefined。',
 '__proto__;逐级向上;Object.prototype;undefined','考查对原型链查找过程的理解。','js:prototype'),

-- ---- js-async 异步与ES6 (208-216) ----
(208,1,'choice','js-async','异步与ES6','javascript','easy','Promise 的三种状态是？',
 'pending/fulfilled/rejected','start/run/end','on/off/idle','没有状态','A',NULL,'Promise 状态：等待、成功、失败，且状态不可逆。','js:promise'),
(209,1,'choice','js-async','异步与ES6','javascript','easy','async 函数的返回值类型是？',
 'Promise','同步原始值','undefined','报错','A',NULL,'async 函数总是返回 Promise。','js:async'),
(210,1,'choice','js-async','异步与ES6','javascript','medium','await 关键字的作用是？',
 '等待 Promise 完成并取其结果','等待线程休眠','暂停定时器','终止函数执行','A',NULL,'await 只能在 async 函数中使用，等待 Promise 结果。','js:async'),
(211,1,'choice','js-async','异步与ES6','javascript','medium','回调地狱（Callback Hell）是指？',
 '多层嵌套回调导致代码难以维护','函数递归','死循环','事件冒泡','A',NULL,'多层回调嵌套使代码可读性差，可用 Promise/async 解决。','js:promise'),
(212,1,'choice','js-async','异步与ES6','javascript','hard','关于微任务，正确的是？',
 'Promise.then 的回调属于微任务','Promise.then 属于宏任务','微任务与宏任务无区别','微任务是同步执行的','A',NULL,'微任务（Promise.then 等）先于下一轮宏任务执行。','js:eventloop'),
(213,1,'choice','js-async','异步与ES6','javascript','hard','const { a } = obj 的语义是？',
 '解构赋值，把 obj.a 提取到变量 a','报错','定义一个新类','导入模块','A',NULL,'ES6 解构赋值从对象中提取属性到变量。','js:es6'),
(214,1,'judge','js-async','异步与ES6','javascript','medium','async/await 让异步代码可以按同步风格编写。',
 NULL,NULL,NULL,NULL,'T',NULL,'async/await 是 Promise 的语法糖，代码更直观。','js:async'),
(215,1,'judge','js-async','异步与ES6','javascript','medium','Promise 状态 resolve 之后还可以再次改变为 rejected。',
 NULL,NULL,NULL,NULL,'F',NULL,'Promise 状态一旦确定就不可再改变。','js:promise'),
(216,1,'short_answer','js-async','异步与ES6','javascript','medium','简述 Promise 与 async/await 的关系。',
 NULL,NULL,NULL,NULL,
 'Promise 是异步编程的基石，表示异步操作的结果；async/await 是 Promise 的语法糖，await 等待 Promise 完成，用 try-catch 捕获错误，代码更接近同步写法。',
 '异步;语法糖;等待;try-catch','考查对现代异步写法的理解。','js:async');
