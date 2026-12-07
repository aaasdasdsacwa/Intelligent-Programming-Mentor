package com.tutor.smart.model.enums;

import lombok.Data;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 测评语言枚举（5 种语言 × 各自主题，按语言出题/算分的唯一常量源）
 */
public enum AssessmentLanguage {

    JAVA("java", "Java", List.of(
            new Theme("java-basics", "Java基础"),
            new Theme("collection", "集合"),
            new Theme("exception", "异常"),
            new Theme("io", "IO"),
            new Theme("concurrency", "并发"),
            new Theme("jvm", "JVM"),
            new Theme("mysql", "MySQL"),
            new Theme("spring", "Spring")
    )),
    PYTHON("python", "Python", List.of(
            new Theme("python-basics", "基础语法"),
            new Theme("python-container", "内置类型与容器"),
            new Theme("python-function", "函数与模块"),
            new Theme("python-oop", "面向对象与异常")
    )),
    CPP("cpp", "C++", List.of(
            new Theme("cpp-basics", "基础语法"),
            new Theme("cpp-memory", "指针与内存"),
            new Theme("cpp-stl", "STL"),
            new Theme("cpp-oop", "类与继承")
    )),
    GO("go", "Go", List.of(
            new Theme("go-basics", "基础语法"),
            new Theme("go-container", "切片与Map"),
            new Theme("go-interface", "接口与错误处理"),
            new Theme("go-concurrency", "Goroutine并发")
    )),
    JAVASCRIPT("javascript", "JavaScript", List.of(
            new Theme("js-basics", "基础语法"),
            new Theme("js-function", "函数与作用域"),
            new Theme("js-prototype", "原型与对象"),
            new Theme("js-async", "异步与ES6")
    ));

    /** 每主题题数（选择 2 + 判断 1 + 简答 1） */
    public static final int QUESTIONS_PER_THEME = 4;

    /** 语言 tag（题库 language 字段值） */
    private final String tag;

    /** 语言展示名 */
    private final String name;

    /** 该语言的出题主题（固定轮换顺序） */
    private final List<Theme> themes;

    AssessmentLanguage(String tag, String name, List<Theme> themes) {
        this.tag = tag;
        this.name = name;
        this.themes = themes;
    }

    public String getTag() {
        return tag;
    }

    public String getName() {
        return name;
    }

    public List<Theme> getThemes() {
        return themes;
    }

    /**
     * 该语言一次测评的总题数（主题数 × 4）
     */
    public int totalQuestions() {
        return themes.size() * QUESTIONS_PER_THEME;
    }

    /**
     * 按 tag 查找语言，未知时回退 Java
     */
    public static AssessmentLanguage byTag(String tag) {
        return Arrays.stream(values())
                .filter(l -> l.tag.equals(tag))
                .findFirst()
                .orElse(JAVA);
    }

    /**
     * 按画像中的偏好语言映射测评语言，未知时回退 Java
     */
    public static AssessmentLanguage fromPreferredLanguage(String preferredLanguage) {
        return find(preferredLanguage).orElse(JAVA);
    }

    public static Optional<AssessmentLanguage> find(String value) {
        String language = value == null ? "" : value.trim();
        return Arrays.stream(values())
                .filter(l -> l.tag.equalsIgnoreCase(language) || l.name.equalsIgnoreCase(language))
                .findFirst();
    }

    /**
     * 语言下的测评主题
     */
    @Data
    public static class Theme {
        private final String tag;
        private final String name;

        public Theme(String tag, String name) {
            this.tag = tag;
            this.name = name;
        }
    }
}
