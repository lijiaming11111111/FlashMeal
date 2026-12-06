package com.school.flashmeal.agent.prompt;

import com.school.flashmeal.config.AiProperties;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 系统提示词管理器。
 *
 * 【它在整个 AI 对话里负责什么？】
 * 一次对话发给大模型的内容，通常由两部分组成：
 *   1. system（系统提示词）：告诉模型“你是谁、能做什么、不能做什么”；
 *   2. user（用户消息）：用户这一轮说的话。
 *
 * 这个类只负责第 1 部分：从 resources/prompts/ordering-system.st 读取提示词模板，
 * 把里面的 {currentTime} 换成真实时间，生成最终要发给模型的 system 文本。
 *
 * 【为什么不在 ChatHandler 里直接写字符串？】
 * - 提示词会经常改，写在 Java 里每次都要重新编译；
 * - 文件可以单独版本管理、对比效果；
 * - 在 Java 字符串里写多行中文、引号、换行很容易出错。
 *
 * 【名词解释】
 * - 模板（template）：带占位符的文本，例如“当前时间：{currentTime}”；
 * - 渲染（render）：把占位符替换成真实值，得到最终文本；
 * - classpath：项目打包后资源文件的根目录，src/main/resources 下的文件就在里面。
 */
@Component
public class PromptManager {

    /** 时区固定为上海，避免服务器时区不同导致提示词里的时间不对。 */
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    /** 时间格式：2026-12-03 14:30:00。 */
    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 模板里占位符的名字，必须和 ordering-system.st 里的 {currentTime} 完全一致。 */
    private static final String VAR_CURRENT_TIME = "currentTime";

    /**
     * 已经加载好的提示词模板。
     *
     * 注意：这里存的是“模板”，不是“最终文本”。
     * 模板在构造器里读一次；每次请求再调用 render() 生成最终文本。
     * final 表示这个引用创建后不再改变。
     */
    private final PromptTemplate systemPromptTemplate;

    /**
     * 构造器注入。
     *
     * Spring 创建 PromptManager 时，会自动把两个对象传进来：
     * - AiProperties：我们自己的配置类，里面有 promptLocation 等配置；
     * - ResourceLoader：Spring 内置工具，用来按 classpath: 前缀读取资源文件。
     *
     * 为什么用构造器注入而不是 @Autowired 字段？
     * 1. 依赖是 final，创建后不能偷偷换掉；
     * 2. 缺 Bean 时启动就报错，而不是运行到一半空指针；
     * 3. 写单元测试时可以直接 new，不用启动 Spring。
     */
    public PromptManager(AiProperties aiProperties, ResourceLoader resourceLoader) {

        // 1. 根据配置拿到资源对象。
        //    aiProperties.promptLocation() 默认是 "classpath:prompts/ordering-system.st"。
        //    Resource 不是文件内容，而是“资源的句柄”，可以理解成文件路径的对象表示。
        Resource resource = resourceLoader.getResource(aiProperties.promptLocation());

        // 2. 把文件内容读成字符串。
        String templateText;
        try {
            // 这里显式指定 UTF-8，而不是用默认字符集。
            // 原因：Windows 中文环境的默认字符集可能是 GBK，
            // 而我们的 .st 文件是 UTF-8，直接读会导致中文乱码。
            templateText = resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            // 文件不存在、没有权限、打包漏了资源，都会走到这里。
            // 主动抛异常，让应用启动失败，而不是带着坏配置继续跑。
            throw new IllegalStateException(
                    "无法读取系统提示词文件: " + aiProperties.promptLocation(), e);
        }

        // 3. 用模板文本创建 PromptTemplate。
        //    PromptTemplate 是 Spring AI 提供的工具，默认把 {name} 当作占位符。
        //    例如 "当前时间：{currentTime}" 里的 {currentTime} 就是占位符。
        this.systemPromptTemplate = new PromptTemplate(templateText);

        // 4. 启动时先试渲染一次，做自检。
        //    - 如果模板里有 {xxx} 但我们没传 xxx，这里会抛异常；
        //    - 如果花括号不配对，这里也会抛异常。
        //    好处：配置错误在启动阶段暴露，而不是等第一个用户请求才报错。
        //    Map.<String, Object>of(...) 是 Java 9+ 创建不可变小 Map 的写法。
        this.systemPromptTemplate.render(
                Map.<String, Object>of(VAR_CURRENT_TIME, "启动校验"));
    }

    /**
     * 生成这一轮对话要用的系统提示词。
     *
     * 每次调用都会重新取当前时间，然后渲染模板。
     * 所以模型看到的“当前时间”是真实的请求时间，而不是应用启动时间。
     */
    public String renderSystemPrompt() {
        // 取当前时间并格式化成字符串。
        String currentTime = ZonedDateTime.now(ZONE).format(TIME_FORMATTER);

        // 把 {currentTime} 替换成真实时间，返回最终文本。
        return this.systemPromptTemplate.render(
                Map.<String, Object>of(VAR_CURRENT_TIME, currentTime));
    }
}
